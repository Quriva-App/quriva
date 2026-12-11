package com.quriva.app.data

import android.content.ComponentName
import android.content.Context
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.google.common.util.concurrent.ListenableFuture
import com.quriva.app.model.SurahMeta
import java.io.File

/**
 * UI-side connection to [PlaybackService]. Supports ayah-level playlists,
 * repeat modes, speed, sleep timer, auto-next surah, and background playback.
 */
@Stable
class SurahAudioPlayer(context: Context) {

    private val appContext = context.applicationContext
    private val mainHandler = Handler(Looper.getMainLooper())

    private val controllerFuture: ListenableFuture<MediaController> =
        MediaController.Builder(
            appContext,
            SessionToken(
                appContext,
                ComponentName(appContext, PlaybackService::class.java)
            )
        ).buildAsync()

    private var controller: MediaController? = null
    private var pendingAction: ((MediaController) -> Unit)? = null

    var onAyahPlayed: ((surah: Int, ayah: Int) -> Unit)? = null

    var isPlaying by mutableStateOf(false)
        private set
    var isBuffering by mutableStateOf(false)
        private set
    var durationMs by mutableLongStateOf(0L)
        private set
    var positionMs by mutableLongStateOf(0L)
        private set
    var errorMessage by mutableStateOf<String?>(null)
        private set
    var currentTitle by mutableStateOf<String?>(null)
        private set

    var activeSurahNumber by mutableIntStateOf(0)
        private set
    var activeSurahName by mutableStateOf<String?>(null)
        private set
    var activeReciterId by mutableIntStateOf(0)
        private set
    var activeReciterName by mutableStateOf<String?>(null)
        private set
    var activeSource by mutableStateOf<String?>(null)
        private set
    var activeEditionId by mutableStateOf<String?>(null)
        private set
    var activeAyahNumber by mutableIntStateOf(0)
        private set
    var hasAyahTracks by mutableStateOf(false)
        private set
    var ayahTimings by mutableStateOf<List<AyahTiming>>(emptyList())
        private set
    private var timedChapter: Pair<String, List<AyahTiming>>? = null

    var repeatMode by mutableStateOf(RepeatMode.OFF)
        private set
    var playbackSpeed by mutableFloatStateOf(1.0f)
        private set
    var sleepTimerRemainingMs by mutableLongStateOf(0L)
        private set

    private var sleepAtElapsed: Long = 0L
    private val sleepTicker = object : Runnable {
        override fun run() {
            val remaining = sleepAtElapsed - android.os.SystemClock.elapsedRealtime()
            if (remaining <= 0L) {
                sleepTimerRemainingMs = 0L
                sleepAtElapsed = 0L
                controller?.pause()
            } else {
                sleepTimerRemainingMs = remaining
                mainHandler.postDelayed(this, 1000L)
            }
        }
    }

    private val listener = object : Player.Listener {
        override fun onEvents(player: Player, events: Player.Events) {
            syncState()
        }

        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            val prev = activeAyahNumber
            syncState()
            val ayah = activeAyahNumber
            val surah = activeSurahNumber
            if (ayah > 0 && surah > 0 && ayah != prev) {
                onAyahPlayed?.invoke(surah, ayah)
            }
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            syncState()
        }

        override fun onPlayerError(error: PlaybackException) {
            val english = AppPreferences(appContext).uiLanguage == "en"
            errorMessage = when (error.errorCode) {
                PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED,
                PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT ->
                    if (english) "Cannot reach the audio server. Check your internet connection."
                    else "Tidak dapat terhubung ke server audio. Periksa koneksi internet."
                PlaybackException.ERROR_CODE_IO_FILE_NOT_FOUND,
                PlaybackException.ERROR_CODE_IO_NO_PERMISSION ->
                    if (english) "Audio file not found." else "File audio tidak ditemukan."
                else -> if (english) "Audio playback failed. Try again." else "Audio gagal diputar. Coba lagi."
            }
            isBuffering = false
        }
    }

    init {
        controllerFuture.addListener(
            {
                try {
                    val connected = controllerFuture.get()
                    controller = connected
                    connected.addListener(listener)
                    syncState()
                    pendingAction?.invoke(connected)
                    pendingAction = null
                } catch (_: Throwable) {
                    errorMessage = if (AppPreferences(appContext).uiLanguage == "en") {
                        "The audio player could not be prepared."
                    } else {
                        "Pemutar audio tidak dapat disiapkan."
                    }
                }
            },
            ContextCompat.getMainExecutor(appContext)
        )
    }

    /** Play a full surah as per-ayah playlist (preferred for highlight/repeat). */
    fun playSurah(
        surahNumber: Int,
        surahName: String,
        reciterId: Int,
        reciterName: String,
        ayahs: List<AyahAudio>,
        startAyah: Int = 1,
        startPositionMs: Long = 0L,
        useVerifiedDownload: Boolean = false,
        source: String = "quran.com"
    ) {
        if (ayahs.isEmpty()) return
        val items = ayahs.map { ayah ->
            buildAyahItem(surahNumber, surahName, reciterId, reciterName, ayah, useVerifiedDownload, source)
        }
        val startIndex = ayahs.indexOfFirst { it.ayahNumber == startAyah }.coerceAtLeast(0)
        startQueue(items, startIndex, startPositionMs)
    }

    /** Fallback: play a single chapter audio URL. */
    fun playChapterUrl(
        surahNumber: Int,
        surahName: String,
        reciterId: Int,
        reciterName: String,
        url: String,
        startPositionMs: Long = 0L,
        source: String = "quran.com",
        editionId: String? = null,
        timings: List<AyahTiming> = emptyList()
    ) {
        val item = buildChapterItem(surahNumber, surahName, reciterId, reciterName, url, source, editionId)
        startQueue(listOf(item), 0, startPositionMs, timings)
    }

    /** Queue the published recordings in Quran order. Media3 can advance without the UI or a catalog fetch. */
    fun playEdition(collection: QariCollection, edition: Recitation, surahs: List<SurahMeta>, number: Int): Boolean {
        val items = collection.recordingQueue(edition, surahs)
        val index = items.indexOfFirst { it.mediaMetadata.extras?.getInt(EXTRA_SURAH) == number }
        if (index < 0) return false
        startQueue(items, index, 0L)
        return true
    }

    /** Move within the playing edition without replacing its queue or resuming a paused player. */
    fun seekToRecording(number: Int): Boolean {
        val c = controller ?: return false
        if (!c.currentMediaItem.isEditionRecording()) return false
        val index = (0 until c.mediaItemCount).firstOrNull {
            c.getMediaItemAt(it).mediaMetadata.extras?.getInt(EXTRA_SURAH) == number
        } ?: return false
        c.seekToQueuedItem(index)
        return true
    }

    /** Clears the queue and returns the floating player to its idle state. */
    fun stop() {
        pendingAction = null
        val c = controller ?: return
        c.stop()
        c.clearMediaItems()
        isPlaying = false
        isBuffering = false
        positionMs = 0L
        durationMs = 0L
        currentTitle = null
        activeSurahNumber = 0
        activeEditionId = null
        activeAyahNumber = 0
        hasAyahTracks = false
        timedChapter = null
        ayahTimings = emptyList()
    }

    fun toggle() {
        val c = controller ?: return
        if (c.mediaItemCount == 0) return
        if (c.isPlaying) {
            c.pause()
            return
        }
        errorMessage = null
        when (c.playbackState) {
            Player.STATE_IDLE -> c.prepare()
            Player.STATE_ENDED -> c.seekToDefaultPosition(if (c.currentMediaItem.isEditionRecording()) c.currentMediaItemIndex else 0)
        }
        c.play()
    }

    fun seekToAyah(ayahNumber: Int) {
        val c = controller ?: return
        val count = c.mediaItemCount
        for (i in 0 until count) {
            val item = c.getMediaItemAt(i)
            val ayah = item.mediaMetadata.extras?.getInt(EXTRA_AYAH, 0) ?: 0
            if (ayah == ayahNumber) {
                c.seekToDefaultPosition(i)
                if (!c.isPlaying) c.play()
                return
            }
        }
    }

    fun next() { controller?.seekToNextMediaItem() }
    fun previous() { controller?.seekToPreviousMediaItem() }

    fun pause() {
        controller?.pause()
    }

    fun seekToMs(positionMs: Long) {
        val c = controller ?: return
        c.seekTo(positionMs.coerceAtLeast(0L))
        syncPosition()
    }

    fun seekToFraction(fraction: Float) {
        val c = controller ?: return
        val duration = c.duration
        if (duration > 0) {
            c.seekTo((duration * fraction.coerceIn(0f, 1f)).toLong())
            syncPosition()
        }
    }

    fun setRepeat(mode: RepeatMode) {
        repeatMode = mode
        controller?.let { applyRepeat(it, mode) }
    }

    fun setSpeed(speed: Float) {
        playbackSpeed = speed.coerceIn(0.5f, 2.0f)
        controller?.setPlaybackSpeed(playbackSpeed)
    }

    fun setSleepTimer(minutes: Int) {
        mainHandler.removeCallbacks(sleepTicker)
        val mins = minutes.coerceIn(0, 120)
        if (mins <= 0) {
            sleepAtElapsed = 0L
            sleepTimerRemainingMs = 0L
        } else {
            val ms = mins * 60_000L
            sleepAtElapsed = android.os.SystemClock.elapsedRealtime() + ms
            sleepTimerRemainingMs = ms
            mainHandler.postDelayed(sleepTicker, 1000L)
        }
    }

    fun cancelSleepTimer() = setSleepTimer(0)

    fun syncPosition() {
        val c = controller ?: return
        positionMs = c.currentPosition.coerceAtLeast(0L)
        durationMs = c.duration.coerceAtLeast(0L)
        updateTimedAyah()
    }

    fun release() {
        mainHandler.removeCallbacks(sleepTicker)
        controller?.removeListener(listener)
        controller = null
        pendingAction = null
        MediaController.releaseFuture(controllerFuture)
    }

    private fun startQueue(items: List<MediaItem>, index: Int, positionMs: Long, timings: List<AyahTiming> = emptyList()) {
        val start: (MediaController) -> Unit = { c ->
            // Replacing the queue can synchronously notify listeners about the old native repeat mode.
            val repeat = repeatMode
            errorMessage = null
            timedChapter = if (timings.isEmpty()) null else items[index].mediaId to timings
            c.setMediaItems(items, index, positionMs.coerceAtLeast(0L))
            applyRepeat(c, repeat)
            c.setPlaybackSpeed(playbackSpeed)
            c.prepare()
            c.play()
        }
        val c = controller
        if (c == null) pendingAction = start else start(c)
    }

    private fun applyRepeat(c: MediaController, mode: RepeatMode) {
        c.repeatMode = when (mode) {
            RepeatMode.OFF -> Player.REPEAT_MODE_OFF
            RepeatMode.SURAH -> if (c.currentMediaItem.isEditionRecording()) Player.REPEAT_MODE_ONE else Player.REPEAT_MODE_ALL
            RepeatMode.AYAH -> Player.REPEAT_MODE_ONE
        }
    }

    private fun syncState() {
        val c = controller ?: return
        isPlaying = c.isPlaying
        isBuffering = c.playbackState == Player.STATE_BUFFERING
        if (c.playerError == null) errorMessage = null
        durationMs = c.duration.coerceAtLeast(0L)
        positionMs = c.currentPosition.coerceAtLeast(0L)
        val item = c.currentMediaItem
        repeatMode = when (c.repeatMode) {
            Player.REPEAT_MODE_ONE -> if (item.isEditionRecording()) RepeatMode.SURAH else RepeatMode.AYAH
            Player.REPEAT_MODE_ALL -> RepeatMode.SURAH
            else -> RepeatMode.OFF
        }
        playbackSpeed = c.playbackParameters.speed

        ayahTimings = timedChapter?.takeIf { it.first == item?.mediaId }?.second.orEmpty()
        currentTitle = item?.mediaMetadata?.title?.toString()
        val extras = item?.mediaMetadata?.extras
        activeSurahNumber = extras?.getInt(EXTRA_SURAH, 0) ?: 0
        activeSurahName = extras?.getString(EXTRA_SURAH_NAME)
        activeReciterId = extras?.getInt(EXTRA_RECITER, 0) ?: 0
        activeReciterName = extras?.getString(EXTRA_RECITER_NAME)
        activeSource = extras?.getString(EXTRA_SOURCE) ?: "quran.com"
        activeEditionId = extras?.getString(EXTRA_EDITION)
        activeAyahNumber = extras?.getInt(EXTRA_AYAH, 0) ?: 0
        hasAyahTracks = activeAyahNumber > 0
        updateTimedAyah()
    }

    /**
     * Chapter audio carries verse timings instead of one media item per ayah.
     * Derive the highlighted ayah from the playback position. Per-ayah
     * playlists already expose the ayah through their media item extras.
     */
    private fun updateTimedAyah() {
        if (ayahTimings.isEmpty()) return
        val pos = positionMs
        val match = ayahTimings.firstOrNull { pos >= it.startMs && pos < it.endMs }
            ?: ayahTimings.lastOrNull { pos >= it.startMs }
            ?: return
        val previous = activeAyahNumber
        activeAyahNumber = match.ayahNumber
        if (match.ayahNumber != previous && previous > 0 && activeSurahNumber in 1..114) {
            onAyahPlayed?.invoke(activeSurahNumber, match.ayahNumber)
        }
    }

    private fun buildAyahItem(
        surahNumber: Int,
        surahName: String,
        reciterId: Int,
        reciterName: String,
        audio: AyahAudio,
        useVerifiedDownload: Boolean,
        source: String
    ): MediaItem {
        val extras = Bundle().apply {
            putInt(EXTRA_SURAH, surahNumber)
            putString(EXTRA_SURAH_NAME, surahName)
            putInt(EXTRA_RECITER, reciterId)
            putString(EXTRA_RECITER_NAME, reciterName)
            putString(EXTRA_SOURCE, source)
            putInt(EXTRA_AYAH, audio.ayahNumber)
            putString(EXTRA_VERSE_KEY, audio.verseKey)
        }
        val local = File(audioDir(appContext), "${reciterId}_${surahNumber}_${audio.ayahNumber}.mp3")
        val uri = if (useVerifiedDownload && local.exists() && local.length() > 1024) {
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

    companion object {
        const val EXTRA_SURAH = "surah_number"
        const val EXTRA_SURAH_NAME = "surah_name"
        const val EXTRA_RECITER = "reciter_id"
        const val EXTRA_RECITER_NAME = "reciter_name"
        const val EXTRA_SOURCE = "audio_source"
        const val EXTRA_EDITION = "recitation_edition"
        const val EXTRA_AYAH = "ayah_number"
        const val EXTRA_VERSE_KEY = "verse_key"

        fun audioDir(context: Context): File =
            File(context.filesDir, "audio").apply { mkdirs() }

        fun downloadMarker(context: Context, surah: Int, reciter: Int): File =
            File(audioDir(context), "${reciter}_${surah}.complete")

        fun isSurahDownloaded(context: Context, surah: Int, reciter: Int, ayahCount: Int): Boolean {
            if (ayahCount <= 0) return false
            val dir = audioDir(context)
            val marker = downloadMarker(context, surah, reciter)
            val markedAyahCount = runCatching {
                marker.takeIf { it.exists() }?.readText()?.trim()?.toIntOrNull()
            }.getOrNull()
            if (markedAyahCount != ayahCount) return false
            var count = 0
            for (a in 1..ayahCount) {
                val f = File(dir, "${reciter}_${surah}_${a}.mp3")
                if (f.exists() && f.length() > 1024) count++
            }
            return count >= ayahCount
        }

        fun deleteSurahDownload(context: Context, surah: Int, reciter: Int) {
            val dir = audioDir(context)
            dir.listFiles { _, name ->
                name.startsWith("${reciter}_${surah}_") &&
                    (name.endsWith(".mp3") || name.endsWith(".part") || name.endsWith(".ok"))
            }?.forEach { it.delete() }
            val marker = downloadMarker(context, surah, reciter)
            marker.delete()
            File(marker.absolutePath + ".part").delete()
        }
    }
}

internal fun QariCollection.recordingQueue(edition: Recitation, surahs: List<SurahMeta>): List<MediaItem> =
    surahs.mapNotNull { surah ->
        val asset = edition.audioAsset(surah.number) ?: return@mapNotNull null
        buildChapterItem(surah.number, surah.latinName, playbackReciterId, qari.name, asset.url, asset.provider, edition.id)
    }

internal fun Player.seekToQueuedItem(index: Int) {
    seekToDefaultPosition(index)
    if (playerError != null) prepare()
}

internal fun MediaItem?.isEditionRecording(): Boolean {
    val extras = this?.mediaMetadata?.extras ?: return false
    return extras.getString(SurahAudioPlayer.EXTRA_EDITION) != null && extras.getString(SurahAudioPlayer.EXTRA_SOURCE) != "quran.com"
}

/** Direct editions already queue every recording. Quran.com loads one chapter (or its ayahs) at a time. */
internal fun MediaItem?.adjacentUnqueuedSurah(forward: Boolean): Int? {
    val extras = this?.mediaMetadata?.extras ?: return null
    if (isEditionRecording() || extras.getInt(SurahAudioPlayer.EXTRA_RECITER) <= 0) return null
    val number = extras.getInt(SurahAudioPlayer.EXTRA_SURAH)
    if (number !in 1..114) return null
    return (if (forward) number + 1 else number - 1).takeIf { it in 1..114 }
}

internal fun buildChapterItem(
    surahNumber: Int,
    surahName: String,
    reciterId: Int,
    reciterName: String,
    url: String,
    source: String = "quran.com",
    editionId: String? = null
): MediaItem {
    val extras = Bundle().apply {
        putInt(SurahAudioPlayer.EXTRA_SURAH, surahNumber)
        putString(SurahAudioPlayer.EXTRA_SURAH_NAME, surahName)
        putInt(SurahAudioPlayer.EXTRA_RECITER, reciterId)
        putString(SurahAudioPlayer.EXTRA_RECITER_NAME, reciterName)
        putString(SurahAudioPlayer.EXTRA_SOURCE, source)
        putString(SurahAudioPlayer.EXTRA_EDITION, editionId)
        putInt(SurahAudioPlayer.EXTRA_AYAH, 0)
    }
    return MediaItem.Builder()
        .setUri(url)
        .setMediaId(if (editionId == null) "$surahNumber:$reciterId:0" else "$editionId/$surahNumber")
        .setMediaMetadata(
            MediaMetadata.Builder()
                .setTitle("$surahName · $reciterName")
                .setArtist("Quriva · Murottal")
                .setAlbumTitle("Surah $surahName")
                .setExtras(extras)
                .build()
        )
        .build()
}

fun formatDuration(ms: Long): String {
    if (ms <= 0) return "0:00"
    val totalSeconds = ms / 1000
    val minutes = totalSeconds / 60
    val seconds = totalSeconds % 60
    val hours = minutes / 60
    return if (hours > 0) "%d:%02d:%02d".format(hours, minutes % 60, seconds)
    else "%d:%02d".format(minutes, seconds)
}
