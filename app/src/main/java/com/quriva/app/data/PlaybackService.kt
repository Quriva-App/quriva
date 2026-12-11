package com.quriva.app.data

import android.app.PendingIntent
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.session.DefaultMediaNotificationProvider
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import com.quriva.app.MainActivity
import com.quriva.app.R
import com.quriva.app.model.SurahMeta
import com.quriva.app.ui.island.FloatingIslandController
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Keeps murottal playing while Quriva is in the background or the screen is off.
 *
 * Media3 owns the ExoPlayer instance here, outside the Compose UI, and exposes
 * it through a MediaSession so the system notification, Bluetooth controls, and
 * headset buttons can control playback.
 */
@OptIn(markerClass = [UnstableApi::class])
class PlaybackService : MediaSessionService() {

    private var mediaSession: MediaSession? = null
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val preferences by lazy { AppPreferences(applicationContext) }
    private var chapterChange: Job? = null
    private var floatingIsland: FloatingIslandController? = null

    override fun onCreate() {
        super.onCreate()

        val player = ExoPlayer.Builder(this)
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setContentType(C.AUDIO_CONTENT_TYPE_SPEECH)
                    .setUsage(C.USAGE_MEDIA)
                    .build(),
                /* handleAudioFocus = */ true
            )
            .setHandleAudioBecomingNoisy(true)
            .build()
            .apply {
                setWakeMode(C.WAKE_MODE_NETWORK)
                setSeekBackIncrementMs(SEEK_INCREMENT_MS)
                setSeekForwardIncrementMs(SEEK_INCREMENT_MS)
                addListener(object : Player.Listener {
                    override fun onPlaybackStateChanged(playbackState: Int) {
                        if (playbackState == Player.STATE_ENDED && repeatMode == Player.REPEAT_MODE_OFF && playWhenReady) {
                            currentMediaItem.adjacentUnqueuedSurah(forward = true)?.let {
                                changeChapter(this@apply, it, automatic = true)
                            }
                        }
                    }

                    override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                        if (mediaItem.isEditionRecording() && (reason == Player.MEDIA_ITEM_TRANSITION_REASON_AUTO ||
                                reason == Player.MEDIA_ITEM_TRANSITION_REASON_SEEK)) {
                            mediaItem?.mediaMetadata?.extras?.let(::saveLastChapter)
                        }
                    }
                })
            }

        mediaSession = MediaSession.Builder(this, player)
            .setSessionActivity(openAppPendingIntent())
            .build()

        val notificationProvider = DefaultMediaNotificationProvider.Builder(this)
            .setChannelId(CHANNEL_ID)
            .setChannelName(R.string.playback_channel_name)
            .build()
            .apply { setSmallIcon(R.drawable.ic_notification) }
        setMediaNotificationProvider(notificationProvider)

        // The floating island shares this player: it never creates a second
        // ExoPlayer, MediaSession, or notification.
        floatingIsland = FloatingIslandController(this, serviceScope, player) { number ->
            changeChapter(player, number, automatic = false)
        }.also { it.start() }
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? =
        mediaSession

    override fun onTaskRemoved(rootIntent: Intent?) {
        val player = mediaSession?.player
        val shouldStop = player == null || (chapterChange?.isActive != true &&
            (!player.playWhenReady || player.mediaItemCount == 0 || player.playbackState == Player.STATE_ENDED))
        if (shouldStop) stopSelf()
    }

    override fun onDestroy() {
        floatingIsland?.stop()
        floatingIsland = null
        serviceScope.cancel()
        mediaSession?.run {
            player.release()
            release()
        }
        mediaSession = null
        super.onDestroy()
    }

    private fun changeChapter(player: Player, number: Int, automatic: Boolean) {
        val current = player.currentMediaItem ?: return
        val extras = current.mediaMetadata.extras ?: return
        val reciter = extras.getInt(SurahAudioPlayer.EXTRA_RECITER, 0)
        chapterChange?.cancel()
        chapterChange = serviceScope.launch {
            try {
                val items = chapterItems(number, reciter, extras)
                if (items.isEmpty() || player.currentMediaItem !== current) return@launch
                if (automatic && (!player.playWhenReady || player.playbackState != Player.STATE_ENDED ||
                        player.repeatMode != Player.REPEAT_MODE_OFF)) return@launch
                player.setMediaItems(items, true)
                player.prepare()
                items.first().mediaMetadata.extras?.let(::saveLastChapter)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                android.util.Log.w("PlaybackService", "Could not load surah $number for reciter $reciter", e)
            }
        }
    }

    private fun saveLastChapter(extras: Bundle) {
        preferences.saveLastAudio(
            surah = extras.getInt(SurahAudioPlayer.EXTRA_SURAH),
            ayah = 1,
            reciter = extras.getInt(SurahAudioPlayer.EXTRA_RECITER),
            positionMs = 0L,
            reciterName = extras.getString(SurahAudioPlayer.EXTRA_RECITER_NAME).orEmpty(),
            source = extras.getString(SurahAudioPlayer.EXTRA_SOURCE) ?: "quran.com",
            surahName = extras.getString(SurahAudioPlayer.EXTRA_SURAH_NAME).orEmpty()
        )
    }

    private suspend fun chapterItems(number: Int, reciter: Int, extras: Bundle): List<MediaItem> = withContext(Dispatchers.IO) {
        val meta = QuranRepository.getSurahs(this@PlaybackService).firstOrNull { it.number == number } ?: return@withContext emptyList()
        if (QariCollection.isCatalogReciterId(reciter)) {
            val collection = QariCatalogStore.findByPlaybackId(reciter)
                ?: QariCatalogRepository.get(this@PlaybackService).bundled().findByPlaybackId(reciter)
                ?: return@withContext emptyList()
            val editionId = extras.getString(SurahAudioPlayer.EXTRA_EDITION)
            val edition = collection.recitations.firstOrNull { it.id == editionId } ?: return@withContext emptyList()
            val timingId = collection.quranComReciterId(edition) ?: return@withContext emptyList()
            val url = QuranApi.chapterAudioUrl(timingId, number)
            return@withContext listOf(buildChapterItem(number, meta.latinName, reciter, collection.qari.name, url, "quran.com", edition.id))
        }
        nextQuranComItems(meta, reciter)
    }

    private suspend fun nextQuranComItems(next: SurahMeta, reciter: Int): List<MediaItem> {
        val name = Reciters.byId(reciter).name
        val downloaded = SurahAudioPlayer.isSurahDownloaded(this, next.number, reciter, next.ayahCount)
        val ayahs = if (downloaded) {
            (1..next.ayahCount).map { ayah -> AyahAudio(ayah, "${next.number}:$ayah", "") }
        } else {
            try {
                QuranApi.ayahAudioList(reciter, next.number)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                emptyList()
            }
        }
        if (ayahs.isEmpty()) {
            val url = QuranApi.chapterAudioUrl(reciter, next.number)
            return listOf(buildChapterItem(next.number, next.latinName, reciter, name, url))
        }
        return ayahs.map { buildAyahItem(next.number, next.latinName, reciter, name, it, downloaded) }
    }

    private fun buildAyahItem(
        surahNumber: Int,
        surahName: String,
        reciterId: Int,
        reciterName: String,
        audio: AyahAudio,
        useVerifiedDownload: Boolean
    ): MediaItem {
        val extras = Bundle().apply {
            putInt(SurahAudioPlayer.EXTRA_SURAH, surahNumber)
            putString(SurahAudioPlayer.EXTRA_SURAH_NAME, surahName)
            putInt(SurahAudioPlayer.EXTRA_RECITER, reciterId)
            putString(SurahAudioPlayer.EXTRA_RECITER_NAME, reciterName)
            putString(SurahAudioPlayer.EXTRA_SOURCE, "quran.com")
            putInt(SurahAudioPlayer.EXTRA_AYAH, audio.ayahNumber)
            putString(SurahAudioPlayer.EXTRA_VERSE_KEY, audio.verseKey)
        }
        val local = File(
            SurahAudioPlayer.audioDir(this),
            "${reciterId}_${surahNumber}_${audio.ayahNumber}.mp3"
        )
        val uri = if (useVerifiedDownload && local.exists() && local.length() > 1024L) {
            Uri.fromFile(local)
        } else {
            Uri.parse(audio.url)
        }
        return MediaItem.Builder()
            .setUri(uri)
            .setMediaId("$surahNumber:$reciterId:${audio.ayahNumber}")
            .setMediaMetadata(
                MediaMetadata.Builder()
                    .setTitle("$surahName $surahNumber:${audio.ayahNumber} · $reciterName")
                    .setArtist("Quriva · Murottal")
                    .setAlbumTitle("Surah $surahName")
                    .setExtras(extras)
                    .build()
            )
            .build()
    }

    private fun openAppPendingIntent(): PendingIntent {
        val intent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        return PendingIntent.getActivity(
            this,
            0,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    companion object {
        const val CHANNEL_ID = "quriva_playback"
        private const val SEEK_INCREMENT_MS = 10_000L
    }
}
