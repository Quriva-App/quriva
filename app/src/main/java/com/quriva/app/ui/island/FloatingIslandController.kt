package com.quriva.app.ui.island

import android.content.Context
import android.content.Intent
import androidx.media3.common.C
import androidx.media3.common.Player
import androidx.work.WorkInfo
import androidx.work.WorkManager
import com.quriva.app.MainActivity
import com.quriva.app.data.AppPreferences
import com.quriva.app.data.AudioDownloadWorker
import com.quriva.app.data.QuranRepository
import com.quriva.app.data.Reciters
import com.quriva.app.data.SurahAudioPlayer
import com.quriva.app.data.adjacentUnqueuedSurah
import com.quriva.app.data.seekToQueuedItem
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Bridges the single Quriva player to the floating overlay.
 *
 * The controller never owns a player: it reads the one managed by
 * [com.quriva.app.data.PlaybackService] and sends commands straight to it, so
 * the floating island, the in-app island, the media notification, and the audio
 * service all reflect the same playback session.
 */
internal class FloatingIslandController(
    private val context: Context,
    private val scope: CoroutineScope,
    private val player: Player,
    private val changeChapter: (Int) -> Unit
) : FloatingIslandActions {

    private val window = FloatingIslandWindow(context, this)
    private val shared = context.getSharedPreferences(AppPreferences.PREFS_NAME, Context.MODE_PRIVATE)
    private val prefs = AppPreferences(context)

    private val _state = MutableStateFlow(FloatingIslandState())
    val state: StateFlow<FloatingIslandState> = _state.asStateFlow()

    private val surahNames = mutableMapOf<Int, String>()
    private val surahArabicNames = mutableMapOf<Int, String>()
    private var lastWorkInfos: List<WorkInfo> = emptyList()
    private var download: IslandActivity.Downloading? = null
    private var expanded = false
    private var showing = false
    private var appForeground = AppPresence.isForeground
    private var pendingShow: Job? = null
    private var ticker: Job? = null
    private var renderJob: Job? = null

    private val playerListener = object : Player.Listener {
        override fun onEvents(player: Player, events: Player.Events) {
            evaluate()
        }
    }

    private val presenceListener: (Boolean) -> Unit = { foreground ->
        appForeground = foreground
        pendingShow?.cancel()
        if (foreground) {
            hide()
        } else {
            pendingShow = scope.launch {
                delay(350)
                evaluate()
            }
        }
    }

    fun start() {
        player.addListener(playerListener)
        AppPresence.addListener(presenceListener)
        scope.launch {
            val names = withContext(Dispatchers.IO) {
                runCatching { QuranRepository.getSurahs(context) }.getOrDefault(emptyList())
            }
            names.forEach {
                surahNames[it.number] = it.latinName
                surahArabicNames[it.number] = it.nameArabic
            }
            download = lastWorkInfos.toDownloadActivity()
            evaluate()
        }
        scope.launch {
            WorkManager.getInstance(context)
                .getWorkInfosForUniqueWorkFlow(AudioDownloadWorker.WORK_NAME)
                .collect { infos ->
                    lastWorkInfos = infos
                    download = infos.toDownloadActivity()
                    evaluate()
                }
        }
        ticker = scope.launch {
            while (isActive) {
                delay(1_000)
                if (showing) {
                    if (!OverlayPermission.canDraw(context)) {
                        hide()
                    } else if (player.isPlaying) {
                        publish()
                    }
                }
            }
        }
        evaluate()
    }

    fun stop() {
        player.removeListener(playerListener)
        AppPresence.removeListener(presenceListener)
        pendingShow?.cancel()
        pendingShow = null
        ticker?.cancel()
        ticker = null
        hide()
    }

    private fun evaluate() {
        if (appForeground) {
            hide()
            publish()
            return
        }
        val playback = playbackActivity()
        val playbackEligible = playback != null && (
            player.isPlaying ||
                (showWhenPaused() &&
                    player.playbackState != Player.STATE_IDLE &&
                    player.playbackState != Player.STATE_ENDED)
            )
        val activity = if (playbackEligible) playback else download
        _state.update { it.copy(activity = activity, expanded = expanded && activity != null) }
        if (activity == null || !isEnabled() || !OverlayPermission.canDraw(context)) {
            hide()
            return
        }
        if (activity is IslandActivity.NowPlaying && !playbackEligible) hide() else show()
    }

    private fun show() {
        if (showing) return
        if (!OverlayPermission.canDraw(context)) return
        showing = window.show(appearance = prefs.toAppearance())
        if (!showing) return
        window.render(_state.value)
        renderJob = scope.launch {
            _state.collect { window.render(it) }
        }
    }

    private fun hide() {
        renderJob?.cancel()
        renderJob = null
        if (!showing) {
            expanded = false
            _state.update { it.copy(expanded = false) }
            return
        }
        window.hide()
        showing = false
        expanded = false
        _state.update { it.copy(expanded = false) }
    }

    private fun publish() {
        val activity: IslandActivity? = playbackActivity() ?: download
        _state.update { it.copy(activity = activity) }
    }

    private fun playbackActivity(): IslandActivity.NowPlaying? {
        if (player.mediaItemCount == 0) return null
        val extras = player.currentMediaItem?.mediaMetadata?.extras ?: return null
        val surah = extras.getInt(SurahAudioPlayer.EXTRA_SURAH, 0)
        if (surah !in 1..114) return null
        val reciterId = extras.getInt(SurahAudioPlayer.EXTRA_RECITER, 0)
        val duration = player.duration.takeIf { it != C.TIME_UNSET && it > 0L } ?: 0L
        return IslandActivity.NowPlaying(
            surahName = extras.getString(SurahAudioPlayer.EXTRA_SURAH_NAME)
                ?: surahNames[surah]
                ?: "Surah $surah",
            reciterName = extras.getString(SurahAudioPlayer.EXTRA_RECITER_NAME)
                ?: if (reciterId > 0) Reciters.byId(reciterId).name else "Quriva",
            playing = player.isPlaying,
            buffering = player.playbackState == Player.STATE_BUFFERING,
            positionMs = player.currentPosition.coerceAtLeast(0L),
            durationMs = duration,
            ayahNumber = extras.getInt(SurahAudioPlayer.EXTRA_AYAH, 0),
            ayahCount = if (extras.getInt(SurahAudioPlayer.EXTRA_AYAH) > 0) player.mediaItemCount else 0,
            reciterId = reciterId,
            surahArabicName = surahArabicNames[surah].orEmpty(),
            canPrevious = canSkip(forward = false),
            canNext = canSkip(forward = true)
        )
    }

    private fun List<WorkInfo>.toDownloadActivity(): IslandActivity.Downloading? {
        val info = firstOrNull {
            it.state == WorkInfo.State.RUNNING ||
                it.state == WorkInfo.State.ENQUEUED ||
                it.state == WorkInfo.State.BLOCKED
        } ?: return null
        val surah = AudioDownloadWorker.surahFromTags(info.tags)
        if (surah !in 1..114) return null
        return IslandActivity.Downloading(
            surahNumber = surah,
            surahName = surahNames[surah] ?: "Surah $surah",
            progress = info.progress.getInt("progress", 0)
        )
    }

    private fun isEnabled(): Boolean =
        shared.getBoolean(AppPreferences.KEY_FLOATING_ISLAND, false)

    private fun showWhenPaused(): Boolean =
        shared.getBoolean(AppPreferences.KEY_FLOATING_ISLAND_PAUSED, true)

    override fun onEmptyTap() {
        if (_state.value.activity == null) return
        // Tapping the compact pill expands it; tapping the expanded panel
        // keeps it open so buttons are not dismissed by accident.
        if (!expanded) {
            expanded = true
            _state.update { it.copy(expanded = true) }
        }
    }

    override fun onCollapse() {
        expanded = false
        _state.update { it.copy(expanded = false) }
    }

    override fun onPlayPause() {
        if (player.isPlaying) player.pause() else player.play()
        publish()
    }

    private fun queuedNeighbor(forward: Boolean): Int? {
        val index = if (forward) player.nextMediaItemIndex else player.previousMediaItemIndex
        return index.takeIf { it != C.INDEX_UNSET && it != player.currentMediaItemIndex }
    }

    private fun canSkip(forward: Boolean): Boolean =
        queuedNeighbor(forward) != null || player.currentMediaItem.adjacentUnqueuedSurah(forward) != null

    private fun skip(forward: Boolean) {
        val index = queuedNeighbor(forward)
        if (index != null) {
            player.seekToQueuedItem(index)
        } else {
            player.currentMediaItem.adjacentUnqueuedSurah(forward)?.let(changeChapter)
        }
    }

    override fun onPrevious() = skip(forward = false)

    override fun onNext() = skip(forward = true)

    override fun onSeekTo(fraction: Float) {
        val duration = player.duration
        if (duration != C.TIME_UNSET && duration > 0L) {
            player.seekTo((duration * fraction.coerceIn(0f, 1f)).toLong())
        }
        publish()
    }

    override fun onOpenApp() {
        val extras = player.currentMediaItem?.mediaMetadata?.extras
        val surah = extras?.getInt(SurahAudioPlayer.EXTRA_SURAH, 0) ?: 0
        val ayah = extras?.getInt(SurahAudioPlayer.EXTRA_AYAH, 0) ?: 0
        val route = if (surah in 1..114) {
            "player?requestedSurah=$surah&requestedAyah=${ayah.coerceAtLeast(0)}"
        } else {
            null
        }
        openApp(route = route)
    }

    override fun onOpenDownloads() = openApp(route = "audio-downloads")

    override fun onCancelDownload() {
        AudioDownloadWorker.cancelAll(context)
    }

    private fun openApp(route: String?) {
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
            if (route != null) putExtra(MainActivity.EXTRA_OPEN_ROUTE, route)
        }
        runCatching { context.startActivity(intent) }
    }
}

private fun AppPreferences.toAppearance(): FloatingIslandAppearance =
    FloatingIslandAppearance(
        english = uiLanguage == "en",
        reduceMotion = reduceMotion,
        highContrast = highContrast,
        largeText = largeControls
    )
