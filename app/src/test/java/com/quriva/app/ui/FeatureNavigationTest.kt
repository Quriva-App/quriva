package com.quriva.app.ui

import android.app.Application
import android.content.ComponentName
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.os.Looper
import android.os.SystemClock
import android.view.MotionEvent
import android.view.ViewGroup
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.InternalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.node.RootForTest
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getAllSemanticsNodes
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.core.view.descendants
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.SilenceMediaSource
import androidx.media3.session.MediaSessionService
import androidx.work.Configuration
import com.quriva.app.R
import com.quriva.app.data.AppPreferences
import com.quriva.app.data.PlaybackService
import com.quriva.app.data.QariCatalogRepository
import com.quriva.app.data.QariCatalogStore
import com.quriva.app.data.QuranNavigationRepository
import com.quriva.app.data.QuranRepository
import com.quriva.app.data.SurahAudioPlayer
import com.quriva.app.data.adjacentUnqueuedSurah
import com.quriva.app.data.buildChapterItem
import com.quriva.app.ui.island.AppPresence
import com.quriva.app.ui.screens.FridayCountdownHero
import com.quriva.app.ui.theme.QurivaTheme
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.android.util.concurrent.PausedExecutorService
import org.robolectric.annotation.Config
import org.robolectric.annotation.ConscryptMode
import org.robolectric.annotation.GraphicsMode
import org.robolectric.annotation.SQLiteMode
import org.robolectric.shadow.api.Shadow
import org.robolectric.shadows.ShadowDialog
import org.robolectric.shadows.ShadowSettings
import org.robolectric.shadows.ShadowToast
import org.robolectric.shadows.ShadowWindowManagerImpl
import java.io.IOException
import java.net.InetSocketAddress
import java.net.Proxy
import java.net.ProxySelector
import java.net.SocketAddress
import java.net.URI
import java.time.Duration

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "en-rUS-w411dp-h891dp-port-mdpi")
@GraphicsMode(GraphicsMode.Mode.LEGACY)
@SQLiteMode(SQLiteMode.Mode.LEGACY)
@ConscryptMode(ConscryptMode.Mode.OFF)
@OptIn(InternalComposeUiApi::class)
class FeatureNavigationTest {
    private lateinit var activity: ComponentActivity
    private lateinit var prefs: AppPreferences
    private val requestedRoute = mutableStateOf<String?>(null)
    private val originalProxySelector = ProxySelector.getDefault()

    @Before fun useOfflineProviders() {
        // Exercise the bundled catalog; a network update must not open a dialog during an unrelated test.
        ProxySelector.setDefault(object : ProxySelector() {
            override fun select(uri: URI): List<Proxy> = listOf(Proxy(Proxy.Type.HTTP, InetSocketAddress("127.0.0.1", 9)))
            override fun connectFailed(uri: URI, address: SocketAddress, error: IOException) = Unit
        })
    }

    @After fun restoreNetwork() = ProxySelector.setDefault(originalProxySelector)

    private fun start(
        route: String, language: String = "en", reduced: Boolean = true, playbackService: PlaybackService? = null
    ) {
        activity = Robolectric.buildActivity(ComponentActivity::class.java).setup().windowFocusChanged(true).get()
        val component = ComponentName(activity, PlaybackService::class.java)
        val app = shadowOf(activity.application)
        if (playbackService == null) {
            app.declareComponentUnbindable(component)
        } else {
            app.setComponentNameAndServiceForBindService(component, playbackService.onBind(Intent(MediaSessionService.SERVICE_INTERFACE)))
        }
        prefs = AppPreferences(activity)
        prefs.updateUiLanguage(language)
        prefs.updateAccessibility(reduceMotion = reduced, highContrast = true)
        requestedRoute.value = route
        activity.setContent {
            QurivaApp(prefs, openRoute = requestedRoute.value, onOpenRouteHandled = { requestedRoute.value = null })
        }
        advance(36)
    }

    private fun roots(): List<RootForTest> {
        val window = ShadowDialog.getLatestDialog()?.takeIf { it.isShowing }?.window ?: activity.window
        return (window.decorView as ViewGroup).descendants.filterIsInstance<RootForTest>().toList()
    }

    private fun advance(frames: Int = 3) = repeat(frames) {
        Snapshot.sendApplyNotifications()
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(17))
        roots().forEach { it.measureAndLayoutForTest() }
    }

    private fun nodes() = roots().flatMap { it.semanticsOwner.getAllSemanticsNodes(mergingEnabled = true) }

    private fun SemanticsNode.labels() = config.getOrNull(SemanticsProperties.Text).orEmpty().map { it.text } +
        config.getOrNull(SemanticsProperties.ContentDescription).orEmpty()

    private fun <T : Any> awaitResult(message: () -> String, find: () -> T?): T {
        // Repository IO and the Media3 playback thread run independently of the UI looper.
        val deadline = System.nanoTime() + Duration.ofSeconds(15).toNanos()
        do {
            find()?.let { return it }
            advance(2)
            Thread.sleep(10)
        } while (System.nanoTime() < deadline)
        error(message())
    }

    private fun expect(label: String, role: Role? = null): SemanticsNode = awaitResult(
        { "Missing '$label'. Visible labels: ${nodes().flatMap { it.labels() }.map { it.take(80) }}" }
    ) {
        nodes().firstOrNull { label in it.labels() && (role == null || it.config.getOrNull(SemanticsProperties.Role) == role) }
    }

    private fun click(label: String, role: Role? = null) {
        val node = expect(label, role)
        val action = generateSequence(node) { it.parent }.firstNotNullOf { it.config.getOrNull(SemanticsActions.OnClick)?.action }
        assertTrue("Click $label", action())
        advance(if (prefs.reduceMotion) 4 else 32)
    }

    private fun type(value: String) {
        val field = nodes().single { it.config.contains(SemanticsActions.SetText) }
        assertTrue(field.config[SemanticsActions.SetText].action!!.invoke(AnnotatedString(value)))
        advance()
    }

    private fun scrollTo(index: Int) {
        val list = nodes().single { it.config.contains(SemanticsActions.ScrollToIndex) && it.config.contains(SemanticsProperties.VerticalScrollAxisRange) }
        assertTrue(list.config[SemanticsActions.ScrollToIndex].action!!.invoke(index))
        advance(20)
    }

    private fun open(route: String) {
        requestedRoute.value = route
        advance(36)
    }

    // Keep the production media IDs, metadata and URLs, but drive ExoPlayer with deterministic local media.
    private fun ExoPlayer.prepareSilentQueue(items: List<MediaItem>, durationMs: (Int) -> Long = { 30_000L }) {
        trackSelectionParameters = trackSelectionParameters.buildUpon().setTrackTypeDisabled(C.TRACK_TYPE_AUDIO, true).build()
        setMediaSources(items.mapIndexed { index, item ->
            SilenceMediaSource(durationMs(index) * 1000L).apply { updateMediaItem(item) }
        })
        prepare()
    }

    @Test fun mushafJumpTracksVisibleVersesAndBackReturnsToIndex() {
        start("baca")
        click("Mushaf pages")
        type("605")
        assertTrue(expect("Open page").config.contains(SemanticsProperties.Disabled))
        type("604")
        click("Open page")
        expect("112:1 – 114:6")
        assertEquals(112, prefs.lastRead?.surahNumber)
        assertEquals(1, prefs.lastRead?.ayah)
        val read = prefs.readingProgress.daily.values.flatten()
        assertTrue("Verses from both visible surahs: $read", "112:1" in read && "113:1" in read)
        assertFalse("The off-screen final verse must not be counted", "114:6" in read)

        scrollTo(6) // metadata, 112:1–4, 113:1, then 113:2
        assertEquals(113, prefs.lastRead?.surahNumber)
        assertEquals(2, prefs.lastRead?.ayah)
        scrollTo(16)
        assertTrue(expect("Next page").config.contains(SemanticsProperties.Disabled))
        click("Previous page")
        expect("Page 603")
        val page603Size = QuranNavigationRepository.page(activity, 603).size
        scrollTo(page603Size + 1)
        click("Next page")
        expect("Page 604")
        click("Back")
        expect("Mushaf pages")
        assertEquals("604", nodes().single { it.config.contains(SemanticsActions.SetText) }.config[SemanticsProperties.EditableText].text)
    }

    @Test fun notesAndBookmarksReopenTheirVerseAndRecoverFromEmptyFilters() {
        start("notes")
        click("Open reader")
        click("Verse note")
        expect("Note · 1:1")
        type("A reflection on the opening verse")
        click("Save")
        click("Bookmark verse")
        click("Close player")
        expect("A reflection on the opening verse")
        assertEquals("A reflection on the opening verse", AppPreferences(activity).noteFor(1, 1))
        type("no such note")
        expect("No matching notes")
        click("Clear search")
        click("A reflection on the opening verse")
        expect("VERSE 1")
        click("Verse note")
        type("Unsaved draft")
        click("Cancel")
        assertEquals("A reflection on the opening verse", prefs.noteFor(1, 1))
        click("Close player")
        open("bookmarks")
        type("no such bookmark")
        expect("No matching bookmarks")
        click("Clear filters")
        click(QuranRepository.getSurahs(activity).first().latinName)
        expect("Remove bookmark")
    }

    @Test fun divisionAndJuzUseTheSameSavedVerseAsTheReader() {
        start("baca", language = "id")
        click("Pembagian ayat")
        click("Sajdah", Role.Tab)
        click("Sajdah 1")
        expect("AYAT 206")
        assertEquals(7, prefs.lastRead?.surahNumber)
        click("Tutup pemutar")
        assertEquals(true, expect("Sajdah", Role.Tab).config[SemanticsProperties.Selected])
        click("Kembali")
        click("Juz")
        click("LANJUTKAN BACAAN")
        expect("AYAT 206")
        assertEquals(7, prefs.lastRead?.surahNumber)
    }

    @Test fun independentScrollSurvivesCollectionSwitches() {
        start("islamic-content", reduced = false)
        expect("Before sleeping")
        click("99 Names", Role.Tab)
        expect("The Most Compassionate")
        scrollTo(41) // search and result heading precede the names
        val name = "Al Hasiib"
        val originalTop = expect(name).boundsInRoot.top
        click("Arbain", Role.Tab)
        expect("Nawawi Hadith 1")
        click("99 Names", Role.Tab)
        assertEquals(originalTop, expect(name).boundsInRoot.top, 1f)
    }

    @Test fun settingsChangeMotionAndLanguageWithoutLeavingTheCurrentSection() {
        start("settings", reduced = false)
        expect("Text size")
        click("Display", Role.Tab)
        click("Reduce motion", Role.Switch)
        assertTrue(prefs.reduceMotion)
        scrollTo(5)
        click("Bahasa Indonesia")
        assertEquals("id", prefs.uiLanguage)
        click("Bacaan", Role.Tab)
        expect("Ukuran teks")
        assertTrue(nodes().none { "Mode tampilan" in it.labels() })
    }

    @Test fun aboutOpensQurivasKofiPageInBothLanguages() {
        start("settings")
        click("App", Role.Tab)
        scrollTo(3) // About card
        val app = shadowOf(activity.application)
        val url = "https://ko-fi.com/quriva_official"
        assertNull(app.peekNextStartedActivity())

        fun checkLink(label: String) {
            click(label, Role.Button)
            val intent = requireNotNull(app.nextStartedActivity)
            assertEquals(Intent.ACTION_VIEW, intent.action)
            assertEquals(url, intent.dataString)
        }
        checkLink("Support Quriva on Ko-fi")
        prefs.updateUiLanguage("id")
        advance()
        checkLink("Dukung Quriva di Ko-fi")

        // No browser is installed in the test image. Enforce intent resolution for the failure path.
        app.checkActivities(true)
        try {
            click("Dukung Quriva di Ko-fi", Role.Button)
            assertEquals("Buka $url di browser.", ShadowToast.getTextOfLatestToast())
        } finally {
            app.checkActivities(false)
        }
    }

    @Test fun worshipSectionsAndFridayReading() {
        start("home")
        click("Open Islamic calendar")
        click("Fasting", Role.Tab)
        expect("Weekly fasts")
        click("Settings", Role.Tab)
        expect("Calendar adjustment")
        open("prayer")
        expect("Today's schedule")
        click("Qibla", Role.Tab)
        expect("Qibla direction")
        click("Settings", Role.Tab)
        expect("Location & method")
        open("friday")
        click("Reminders", Role.Tab)
        expect("Friday morning")
        click("Practices", Role.Tab)
        click("Recite Surah Al-Kahf")
        expect("VERSE 1")
        assertEquals(18, prefs.lastRead?.surahNumber)
    }

    @Test fun fridayCountdownCentersEachValueAndUnitAtNormalAndLargeTextSizes() {
        activity = Robolectric.buildActivity(ComponentActivity::class.java).setup().windowFocusChanged(true).get()
        val large = mutableStateOf(false)
        val english = mutableStateOf(true)
        activity.setContent {
            val density = LocalDensity.current.density
            CompositionLocalProvider(
                LocalAppText provides AppText(english.value),
                LocalDensity provides Density(density, if (large.value) 2f else 1f)
            ) {
                QurivaTheme(darkTheme = true, largeText = large.value) {
                    Box(Modifier.fillMaxSize()) {
                        // The Friday list has 18 dp margins on a 411 dp or 320 dp phone.
                        Box(Modifier.width(if (large.value) 284.dp else 375.dp)) {
                            if (large.value) FridayCountdownHero(0, 1, 1) else FridayCountdownHero(1, 11, 54)
                        }
                    }
                }
            }
        }

        fun checkTiles(vararg pairs: Pair<String, String>) = pairs.map { (value, unit) ->
            val tile = expect(unit)
            assertEquals(listOf(value, unit), tile.labels())
            val bounds = tile.boundsInRoot
            val parts = roots().flatMap { it.semanticsOwner.getAllSemanticsNodes(mergingEnabled = false) }
                .filter { it.config.contains(SemanticsActions.GetTextLayoutResult) && bounds.contains(it.boundsInRoot.center) }
            assertEquals(listOf(value, unit), parts.flatMap { it.labels() })
            for (part in parts) {
                val results = mutableListOf<TextLayoutResult>()
                assertTrue(part.config[SemanticsActions.GetTextLayoutResult].action!!.invoke(results))
                val layout = results.single()
                assertEquals("Lines of ${part.labels()} in $bounds", 1, layout.lineCount)
                assertFalse("${part.labels()} overflows ${part.boundsInRoot}", layout.hasVisualOverflow)
                val textCenter = part.positionInRoot.x + (layout.getLineLeft(0) + layout.getLineRight(0)) / 2f
                assertEquals("${part.labels()} in $bounds", bounds.center.x, textCenter, 1f)
            }
            bounds
        }

        advance()
        val (day, hour, minute) = checkTiles("1" to "day", "11" to "hours", "54" to "minutes")
        assertEquals(day.top, minute.top, 1f)
        assertEquals(day.width, hour.width, 1f)
        assertEquals(day.width, minute.width, 1f)
        assertTrue(day.right < hour.left && hour.right < minute.left)
        large.value = true
        advance()
        val compact = checkTiles("0" to "days", "01" to "hour", "01" to "minute")
        assertTrue("Tiles should wrap before their labels do", compact.last().top >= compact.first().bottom)
        english.value = false
        advance()
        checkTiles("0" to "hari", "01" to "jam", "01" to "menit")
    }

    @Test @Config(qualifiers = "en-rUS-w360dp-h740dp-port-night-mdpi", application = IdleDownloadsApplication::class)
    fun fridayPracticesStayAboveMiniPlayer() {
        val service = Robolectric.buildService(PlaybackService::class.java).create()
        try {
            start("friday", playbackService = service.get())
            prefs.updateAccessibility(highContrast = false)
            advance()
            fun listBottom() = nodes().single { it.config.contains(SemanticsProperties.VerticalScrollAxisRange) }.boundsInRoot.bottom
            val dockOnlyBottom = listBottom()
            // Queue metadata without preparing audio; the app shows its normal paused mini-player.
            val metadata = MediaMetadata.Builder().setExtras(Bundle().apply {
                putInt(SurahAudioPlayer.EXTRA_SURAH, 18)
                putInt(SurahAudioPlayer.EXTRA_RECITER, 1)
                putString(SurahAudioPlayer.EXTRA_SURAH_NAME, "Al-Kahf")
            }).build()
            service.get().sessions.single().player.setMediaItem(
                MediaItem.Builder().setUri(Uri.EMPTY).setMediaMetadata(metadata).build()
            )
            val playerTop = expect("Al-Kahf").boundsInRoot.top
            val viewportBottom = listBottom()
            val dp = activity.resources.displayMetrics.density
            assertTrue("List bottom $viewportBottom, mini-player top $playerTop", viewportBottom + 8 * dp <= playerTop)
            scrollTo(5)
            val practice = "Prepare for Friday prayer"
            val lastRow = expect(practice)
            assertEquals(lastRow.size.height.toFloat(), lastRow.boundsInRoot.height, 1f)
            assertTrue("Gap below last practice", viewportBottom - lastRow.boundsInRoot.bottom in 0f..16 * dp)
            click(practice)
            assertTrue("Done" in expect(practice).labels())
            click("Reminders", Role.Tab)
            expect("Friday morning")
            click("Practices", Role.Tab)
            assertTrue("Done" in expect(practice).labels())
            click(practice)
            assertTrue("Mark" in expect(practice).labels())
            click("Close player")
            assertEquals(dockOnlyBottom, listBottom(), 1f)
        } finally {
            service.destroy()
        }
    }

    // The navigation test inspects an idle download queue without running background jobs.
    class IdleDownloadsApplication : Application(), Configuration.Provider {
        override val workManagerConfiguration = Configuration.Builder()
            .setTaskExecutor(PausedExecutorService())
            .build()
    }

    @Test @Config(application = IdleDownloadsApplication::class)
    fun practiceLibraryAndActivitySections() {
        start("memorization")
        expect("BUILD A SESSION")
        click("Practice", Role.Tab)
        expect("Arabic text")
        click("Saved", Role.Tab)
        expect("No saved memorization yet")
        open("tajweed-guide")
        click("Quiz", Role.Tab)
        expect("QUESTION 1")
        expect("Pronounced when starting, dropped when joined to the preceding word.")
        click("Hamzat al-Wasl")
        expect("Score 1")
        open("audio-downloads")
        expect("Audio library")
        click("Downloads", Role.Tab)
        expect("Download one juz")
        open("progress")
        click("Weekly", Role.Tab)
        expect("8-week trend")
        click("Monthly", Role.Tab)
        expect("6-month summary")
        open("khatam")
        click("Start reading")
        expect("VERSE 1")
    }

    @Test fun searchReferenceAndDirectoryEmptyState() {
        start("search")
        click("2:255")
        val chapter = QuranRepository.getSurahs(activity).first { it.number == 2 }
        click("${chapter.latinName} · 2:255")
        expect("VERSE 255")
        click("Close player")
        expect("${chapter.latinName} · 2:255")
        type("1:7")
        val searchInput = nodes().single { it.config.contains(SemanticsActions.SetText) }
        assertTrue(searchInput.config[SemanticsActions.OnImeAction].action!!.invoke())
        expect("VERSE 7")
        click("Close player")
        open("all-qari")
        val directoryCount = "104 reciter profiles"
        expect(directoryCount)
        type("zzzz-no-such-reciter")
        expect("No matching reciters")
        click("Clear search")
        expect(directoryCount)
        assertEquals("", nodes().single { it.config.contains(SemanticsActions.SetText) }.config[SemanticsProperties.EditableText].text)
    }

    @Test @Config(application = IdleDownloadsApplication::class)
    fun quranifyProfilePlaysItsFirstRecordingAndSkipsUnrecordedSurahs() {
        val controller = Robolectric.buildService(PlaybackService::class.java).create()
        try {
            val service = controller.get()
            start("all-qari", language = "id", playbackService = service)
            expect("104 profil qari")
            type("Quranify")
            expect("92 profil qari")
            type("Jaber Al Qaytan")
            click("Jaber Al Qaytan")
            expect("18 / 114")
            click("Quranify ↗")
            assertEquals("https://quranify.pro/en/reciters/jaber-al-qaytan-kw", shadowOf(activity.application).nextStartedActivity.dataString)
            click("Putar tilawah")
            expect("Tutup pemutar")
            val player = service.sessions.single().player
            val item = requireNotNull(player.currentMediaItem)
            val base = "https://media.quranify.pro/audio/reciter_audios/21202/100005/"
            assertEquals(base + "17313.mp3", item.localConfiguration?.uri.toString())
            val extras = requireNotNull(item.mediaMetadata.extras)
            val reciter = extras.getInt(SurahAudioPlayer.EXTRA_RECITER)
            assertEquals(2, extras.getInt(SurahAudioPlayer.EXTRA_SURAH))
            assertEquals("quranify", extras.getString(SurahAudioPlayer.EXTRA_SOURCE))
            assertEquals("quranify:21202:100005", extras.getString(SurahAudioPlayer.EXTRA_EDITION))
            assertEquals(18, player.mediaItemCount)
            assertFalse(player.hasPreviousMediaItem())
            val next = player.getMediaItemAt(player.nextMediaItemIndex)
            assertEquals(base + "17261.mp3", next.localConfiguration?.uri.toString())
            assertEquals(8, next.mediaMetadata.extras?.getInt(SurahAudioPlayer.EXTRA_SURAH))
            assertEquals("quranify:21202:100005", next.mediaMetadata.extras?.getString(SurahAudioPlayer.EXTRA_EDITION))
            val last = player.getMediaItemAt(player.mediaItemCount - 1)
            assertEquals(96, last.mediaMetadata.extras?.getInt(SurahAudioPlayer.EXTRA_SURAH))
            assertEquals(reciter, last.mediaMetadata.extras?.getInt(SurahAudioPlayer.EXTRA_RECITER))
            assertNull(last.adjacentUnqueuedSurah(forward = true))
        } finally {
            controller.destroy()
        }
    }

    @Test @Config(application = IdleDownloadsApplication::class)
    fun mahdiReaderAndIslandStayInHisEditionAcrossRecordingGaps() {
        val settings = AppPreferences(RuntimeEnvironment.getApplication())
        settings.updateUiLanguage("en")
        settings.updateAccessibility(reduceMotion = true)
        settings.updateFloatingIslandEnabled(true)
        val foreground = AppPresence.isForeground
        AppPresence.update(true)
        ShadowSettings.setCanDrawOverlays(true)
        val service = Robolectric.buildService(PlaybackService::class.java).create()
        try {
            start("qari/quranify%3A1001", playbackService = service.get())
            expect("44 / 114")
            val chapters = QuranRepository.getSurahs(activity)
            val player = service.get().sessions.single().player as ExoPlayer
            fun selectOtherReciter(surah: Int) {
                player.setMediaItem(buildChapterItem(surah, chapters[surah - 1].latinName, 7, "Previous reciter", "file:///other.mp3"))
                player.playWhenReady = true
            }
            selectOtherReciter(1)
            scrollTo(4)
            click("Open reading for ${chapters[0].latinName}")
            expect("Mahdi ash-Shishani · Verse 1")
            assertFalse(player.playWhenReady)
            click("Play")
            val base = "https://media.quranify.pro/audio/reciter_audios/1001/1001/"
            fun checkRecording(surah: Int, id: String) {
                val item = requireNotNull(player.currentMediaItem)
                val extras = requireNotNull(item.mediaMetadata.extras)
                assertEquals(base + id + ".mp3", item.localConfiguration?.uri.toString())
                assertEquals(surah, extras.getInt(SurahAudioPlayer.EXTRA_SURAH))
                assertEquals("Mahdi ash-Shishani", extras.getString(SurahAudioPlayer.EXTRA_RECITER_NAME))
                assertEquals("quranify:1001:1001", extras.getString(SurahAudioPlayer.EXTRA_EDITION))
            }
            checkRecording(1, "11161")
            assertEquals(44, player.mediaItemCount)
            click("Repeat surah")
            assertEquals(Player.REPEAT_MODE_ONE, player.repeatMode)
            click("Turn off surah repeat")
            assertEquals(Player.REPEAT_MODE_OFF, player.repeatMode)
            player.pause()
            player.prepareSilentQueue(List(player.mediaItemCount, player::getMediaItemAt))
            AppPresence.update(false)
            val windows = Shadow.extract<ShadowWindowManagerImpl>(activity.windowManager)
            val island = awaitResult({ "No floating island, player state ${player.playbackState}, error ${player.playerError}" }) {
                windows.views.filterIsInstance<ViewGroup>().singleOrNull {
                    (it.layoutParams as? WindowManager.LayoutParams)?.type == WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
                }
            }
            assertTrue(island.getChildAt(0).performClick()) // Expand the compact island.
            advance()
            fun control(label: String) = island.descendants.single { it.contentDescription == label }
            assertFalse(control("Previous").isEnabled)
            assertTrue(control("Next").isShown && control("Next").isEnabled)
            assertTrue(control("Next").performClick())
            expect(chapters[8].latinName)
            checkRecording(9, "14352")
            assertFalse(player.playWhenReady)
            assertTrue(control("Previous").performClick())
            expect(chapters[0].latinName)
            checkRecording(1, "11161")
            player.seekToDefaultPosition(player.mediaItemCount - 1)
            advance()
            assertFalse(control("Next").isEnabled)
            checkRecording(114, "11201")
            AppPresence.update(true)
            player.seekToDefaultPosition(1)
            expect(chapters[8].latinName)
            click("Next")
            checkRecording(23, "14355")
            assertFalse(player.playWhenReady)
            click("Close player")
            selectOtherReciter(2)
            scrollTo(5)
            click("Open reading for ${chapters[1].latinName}")
            expect("This surah is not available for this reciter yet.")
            assertTrue(expect("Play").config.contains(SemanticsProperties.Disabled))
            assertEquals(7, player.currentMediaItem?.mediaMetadata?.extras?.getInt(SurahAudioPlayer.EXTRA_RECITER))
            assertFalse(player.playWhenReady)
            click("Next")
            checkRecording(9, "14352")
        } finally {
            service.destroy()
            AppPresence.update(foreground)
            ShadowSettings.setCanDrawOverlays(false)
        }
    }

    @Test @Config(application = IdleDownloadsApplication::class)
    fun finishedRecordingAdvancesPlayerAndReaderWithoutAPress() {
        val service = Robolectric.buildService(PlaybackService::class.java).create()
        val catalog = QariCatalogStore.current() ?: QariCatalogRepository.get(service.get()).bundled()
        try {
            start("friday", playbackService = service.get())
            // Open the reader directly, without a profile or a populated in-memory directory.
            QariCatalogStore.publish(catalog.copy(featured = emptyList(), all = emptyList()))
            val editionId = "quranify:21202:100005"
            open("player?requestedSurah=2&requestedAyah=1&qariId=${Uri.encode("quranify:21202")}&editionId=${Uri.encode(editionId)}")
            expect("Jaber Al Qaytan · Verse 1")
            click("Play")
            val player = service.get().sessions.single().player as ExoPlayer
            val queue = List(player.mediaItemCount, player::getMediaItemAt)
            assertEquals(18, queue.size)
            val transitions = mutableListOf<Int>()
            val repetitions = mutableListOf<Int>()
            player.addListener(object : Player.Listener {
                override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                    val number = mediaItem?.mediaMetadata?.extras?.getInt(SurahAudioPlayer.EXTRA_SURAH) ?: return
                    when (reason) {
                        Player.MEDIA_ITEM_TRANSITION_REASON_AUTO -> transitions += number
                        Player.MEDIA_ITEM_TRANSITION_REASON_REPEAT -> {
                            repetitions += number
                            player.repeatMode = Player.REPEAT_MODE_OFF
                        }
                    }
                }
            })
            click("Repeat surah")
            player.prepareSilentQueue(queue) { if (it == 0) 100L else 30_000L }
            player.play()
            val chapters = QuranRepository.getSurahs(activity)
            expect(chapters[7].latinName)
            assertEquals(listOf(2), repetitions)
            player.seekTo(queue.lastIndex, 29_990L)
            awaitResult({ "Edition queue did not end: state ${player.playbackState}" }) {
                player.playbackState.takeIf { it == Player.STATE_ENDED }
            }
            expect(chapters[95].latinName)
            assertEquals(listOf(8), transitions)
            assertEquals(queue.lastIndex, player.currentMediaItemIndex)
            assertEquals(editionId, player.currentMediaItem?.mediaMetadata?.extras?.getString(SurahAudioPlayer.EXTRA_EDITION))
        } finally {
            QariCatalogStore.publish(catalog)
            service.destroy()
        }
    }

    private fun readPastEnd(lastIndex: Int) {
        scrollTo(lastIndex)
        val list = nodes().single { it.config.contains(SemanticsProperties.VerticalScrollAxisRange) }.boundsInRoot
        val start = SystemClock.uptimeMillis()
        fun touch(action: Int, fraction: Float) {
            val event = MotionEvent.obtain(start, SystemClock.uptimeMillis(), action, list.center.x, list.top + list.height * fraction, 0)
            activity.dispatchTouchEvent(event)
            event.recycle()
            advance(1)
        }
        touch(MotionEvent.ACTION_DOWN, 0.85f)
        for (i in 1..7) touch(MotionEvent.ACTION_MOVE, 0.85f - i * 0.1f)
        touch(MotionEvent.ACTION_UP, 0.15f)
    }

    @Test @Config(application = IdleDownloadsApplication::class)
    fun finishedQuranComChapterLoadsTheNextDownloadedAyahPlaylistWithoutThePlayerScreen() {
        val service = Robolectric.buildService(PlaybackService::class.java).create()
        try {
            start("friday", playbackService = service.get())
            val player = service.get().sessions.single().player as ExoPlayer
            val chapters = QuranRepository.getSurahs(activity)
            val last = chapters.last()
            val reciter = 7
            val dir = SurahAudioPlayer.audioDir(activity)
            val localAudio = activity.resources.openRawResource(R.raw.adhan).use { it.readBytes() }
            for (ayah in 1..last.ayahCount) dir.resolve("${reciter}_114_$ayah.mp3").writeBytes(localAudio)
            SurahAudioPlayer.downloadMarker(activity, 114, reciter).writeText(last.ayahCount.toString())

            val chapter = buildChapterItem(113, chapters[112].latinName, reciter, "Mishary", "file:///chapter.mp3")
            player.prepareSilentQueue(listOf(chapter)) { 100L }
            player.play()
            awaitResult({ "Service did not continue from 113: ${player.playbackState}, ${player.playerError}" }) {
                player.currentMediaItem?.takeIf { it.mediaMetadata.extras?.getInt(SurahAudioPlayer.EXTRA_SURAH) == 114 }
            }
            assertTrue(player.playWhenReady)
            player.pause()
            assertEquals(last.ayahCount, player.mediaItemCount)
            assertEquals("file", player.currentMediaItem?.localConfiguration?.uri?.scheme)
            player.seekToNextMediaItem()
            val extras = requireNotNull(player.currentMediaItem?.mediaMetadata?.extras)
            assertEquals(2, extras.getInt(SurahAudioPlayer.EXTRA_AYAH))
            assertEquals(reciter, extras.getInt(SurahAudioPlayer.EXTRA_RECITER))
            assertFalse(player.playWhenReady)
        } finally {
            service.destroy()
        }
    }

    @Test @Config(application = IdleDownloadsApplication::class)
    fun scrollingPastTheFinalVerseContinuesReadingWithoutStartingAudio() {
        val service = Robolectric.buildService(PlaybackService::class.java).create()
        try {
            start("reader/1?ayah=7", playbackService = service.get())
            expect("VERSE 7")
            readPastEnd(6)
            val chapters = QuranRepository.getSurahs(activity)
            expect(chapters[1].latinName)
            expect("VERSE 1")
            assertEquals(0, service.get().sessions.single().player.mediaItemCount)
            open("reader/114?ayah=6")
            expect("VERSE 6")
            readPastEnd(5)
            expect(chapters.last().latinName)
        } finally {
            service.destroy()
        }
    }

    @Test fun fullDirectoryOpensReciterBiographyAndProviderSocialLink() {
        start("all-qari")
        type("Mishary Rashid Alafasy")
        click("Mishary Rashid Alafasy")
        click("About this reciter", Role.Button)
        expect("Biography")
        assertEquals(true, expect("English", Role.Tab).config[SemanticsProperties.Selected])
        click("Arabic", Role.Tab)
        assertEquals(true, expect("Arabic", Role.Tab).config[SemanticsProperties.Selected])
        assertTrue(nodes().any { node -> node.labels().any { it.startsWith("مشاري راشد العفاسي واحد") } })
        click("English", Role.Tab)
        click("instagram · @alafasy ↗", Role.Button)
        assertEquals("https://www.instagram.com/alafasy/?hl=ru", shadowOf(activity.application).nextStartedActivity.dataString)
        click("Hide reciter details", Role.Button)
        expect("About this reciter", Role.Button)
    }
}
