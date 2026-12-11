package com.quriva.app.ui

import android.app.Activity
import android.net.Uri
import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.AnimatedContentTransitionScope.SlideDirection
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.navigation.NamedNavArgument
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.quriva.app.R
import com.quriva.app.data.AppPreferences
import com.quriva.app.data.AppUpdateInfo
import com.quriva.app.data.SurahAudioPlayer
import com.quriva.app.data.UpdateCheckResult
import com.quriva.app.data.UpdateRepository
import com.quriva.app.ui.components.GlassBottomDock
import com.quriva.app.ui.components.GlassDockItem
import com.quriva.app.ui.components.LocalDockPadding
import com.quriva.app.ui.components.LocalPageVisibility
import com.quriva.app.ui.components.LocalReduceTransparency
import com.quriva.app.ui.components.MiniAudioPlayer
import com.quriva.app.ui.components.QurivaBackdrop
import com.quriva.app.ui.components.ReciterPortraitTransitions
import com.quriva.app.ui.screens.AllQariScreen
import com.quriva.app.ui.screens.AudioDownloadsScreen
import com.quriva.app.ui.screens.BacaScreen
import com.quriva.app.ui.screens.BookmarksScreen
import com.quriva.app.ui.screens.FridayScreen
import com.quriva.app.ui.screens.HomeScreen
import com.quriva.app.ui.screens.IslamicCalendarScreen
import com.quriva.app.ui.screens.IslamicContentScreen
import com.quriva.app.ui.screens.JuzScreen
import com.quriva.app.ui.screens.KhatamScreen
import com.quriva.app.ui.screens.MemorizationScreen
import com.quriva.app.ui.screens.NotesScreen
import com.quriva.app.ui.screens.PageDetailScreen
import com.quriva.app.ui.screens.PagesScreen
import com.quriva.app.ui.screens.PrayerScreen
import com.quriva.app.ui.screens.ProgressScreen
import com.quriva.app.ui.screens.QariDetailScreen
import com.quriva.app.ui.screens.QuranNavigationScreen
import com.quriva.app.ui.screens.SearchScreen
import com.quriva.app.ui.screens.SettingsScreen
import com.quriva.app.ui.screens.SurahPlayerScreen
import com.quriva.app.ui.screens.TajweedGuideScreen
import com.quriva.app.ui.theme.QurivaTheme

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun QurivaApp(
    prefs: AppPreferences,
    updateRequestKey: Int = 0,
    openRoute: String? = null,
    onOpenRouteHandled: () -> Unit = {}
) {
    val context = LocalContext.current
    var pendingUpdate by remember { mutableStateOf<AppUpdateInfo?>(null) }
    LaunchedEffect(updateRequestKey) {
        when (val result = UpdateRepository.checkForUpdate(context, english = prefs.uiLanguage == "en")) {
            is UpdateCheckResult.Available -> {
                prefs.markUpdateChecked()
                if (result.info.tagName != prefs.dismissedUpdateTag) {
                    pendingUpdate = result.info
                }
            }
            is UpdateCheckResult.UpToDate -> prefs.markUpdateChecked()
            is UpdateCheckResult.Error -> Unit
        }
    }
    val audioPlayer = remember { SurahAudioPlayer(context) }
    DisposableEffect(audioPlayer, prefs) {
        audioPlayer.onAyahPlayed = { _, _ -> prefs.recordPlayActivity(1) }
        onDispose {
            audioPlayer.onAyahPlayed = null
            audioPlayer.release()
        }
    }
    LaunchedEffect(
        audioPlayer.isPlaying,
        audioPlayer.activeSurahNumber,
        audioPlayer.activeAyahNumber,
        audioPlayer.activeReciterId
    ) {
        while (audioPlayer.isPlaying &&
            audioPlayer.activeSurahNumber in 1..114 &&
            audioPlayer.activeReciterId > 0
        ) {
            audioPlayer.syncPosition()
            prefs.saveLastAudio(
                audioPlayer.activeSurahNumber,
                audioPlayer.activeAyahNumber.coerceAtLeast(1),
                audioPlayer.activeReciterId,
                audioPlayer.positionMs,
                reciterName = audioPlayer.activeReciterName.orEmpty(),
                source = audioPlayer.activeSource ?: "quran.com",
                surahName = audioPlayer.activeSurahName.orEmpty()
            )
            kotlinx.coroutines.delay(3_000)
        }
        if (audioPlayer.activeSurahNumber in 1..114 && audioPlayer.activeReciterId > 0) {
            audioPlayer.syncPosition()
            prefs.saveLastAudio(
                audioPlayer.activeSurahNumber,
                audioPlayer.activeAyahNumber.coerceAtLeast(1),
                audioPlayer.activeReciterId,
                audioPlayer.positionMs,
                reciterName = audioPlayer.activeReciterName.orEmpty(),
                source = audioPlayer.activeSource ?: "quran.com",
                surahName = audioPlayer.activeSurahName.orEmpty()
            )
        }
    }
    val darkTheme = when (prefs.themeMode) {
        "light" -> false
        "dark" -> true
        else -> isSystemInDarkTheme()
    }

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window ?: return@SideEffect
            val controller = WindowCompat.getInsetsController(window, view)
            controller.isAppearanceLightStatusBars = !darkTheme
            controller.isAppearanceLightNavigationBars = !darkTheme
            view.keepScreenOn = prefs.keepScreenOn
        }
    }

    QurivaTheme(darkTheme = darkTheme, highContrast = prefs.highContrast, largeText = prefs.largeControls) {
        val appText = remember(prefs.uiLanguage) {
            AppText(resolveEnglishUi(prefs.uiLanguage))
        }
        var showMenu by rememberSaveable { mutableStateOf(false) }
        val density = LocalDensity.current
        val navigationBarPadding = with(density) {
            WindowInsets.navigationBars.getBottom(density).toDp()
        }
        val baseDockPadding = navigationBarPadding + 68.dp + 12.dp + 16.dp

        val navController = rememberNavController()
        LaunchedEffect(openRoute) {
            if (openRoute.isNullOrBlank()) return@LaunchedEffect
            navController.navigate(openRoute) { launchSingleTop = true }
            onOpenRouteHandled()
        }
        fun openActivePlayer() {
            val surah = audioPlayer.activeSurahNumber
            val ayah = audioPlayer.activeAyahNumber.coerceAtLeast(1)
            if (surah in 1..114) {
                navController.navigate("reader/$surah?ayah=$ayah") { launchSingleTop = true }
            }
        }
        val navBackStackEntry by navController.currentBackStackEntryAsState()
        val currentRoute = navBackStackEntry?.destination?.route
        val onReader = currentRoute?.startsWith("reader") == true
        val onPlayer = currentRoute?.startsWith("player") == true || onReader
        val miniPlayerVisible = audioPlayer.activeSurahNumber in 1..114 &&
            audioPlayer.activeReciterId > 0 &&
            !onReader && !onPlayer
        val dockPadding = baseDockPadding + if (miniPlayerVisible) 76.dp else 0.dp

        CompositionLocalProvider(
            LocalAppText provides appText,
            LocalReduceMotion provides prefs.reduceMotion,
            LocalReduceTransparency provides prefs.highContrast,
            LocalOpenAppMenu provides { showMenu = true },
            LocalDockPadding provides dockPadding
        ) {
            val selectedIndex = when (currentRoute) {
                "home" -> 0
                "search" -> 1
                "bookmarks" -> 2
                else -> null
            }
            fun openTab(route: String) {
                when (route) {
                    "home" -> navController.popBackStack("home", inclusive = false)
                    "search" -> navController.navigate("search") {
                        popUpTo("home")
                        launchSingleTop = true
                    }
                    "bookmarks" -> navController.navigate("bookmarks") {
                        popUpTo("home")
                        launchSingleTop = true
                    }
                    else -> navController.navigate(route) { launchSingleTop = true }
                }
            }

            QurivaBackdrop(
                bottomBar = { backdrop ->
                    // The full-screen player is immersive: no dock or mini
                    // player. Every other route keeps the dock geometry.
                    if (!onPlayer) {
                        Column(
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .fillMaxWidth()
                                .windowInsetsPadding(WindowInsets.navigationBars.union(WindowInsets.ime))
                                .padding(start = 16.dp, end = 16.dp, bottom = 12.dp)
                        ) {
                            SectionVisibility(miniPlayerVisible) {
                                MiniAudioPlayer(
                                    audioPlayer = audioPlayer,
                                    backdrop = backdrop,
                                    modifier = Modifier.padding(bottom = 8.dp),
                                    onOpen = ::openActivePlayer
                                )
                            }
                            GlassBottomDock(
                                backdrop = backdrop,
                                selectedIndex = selectedIndex,
                                items = listOf(
                                    GlassDockItem(
                                        icon = R.drawable.ic_book_open,
                                        label = appText.s("Beranda", "Home"),
                                        selected = selectedIndex == 0,
                                        onClick = { openTab("home") }
                                    ),
                                    GlassDockItem(
                                        icon = R.drawable.ic_search,
                                        label = appText.s("Cari", "Search"),
                                        selected = selectedIndex == 1,
                                        onClick = { openTab("search") }
                                    ),
                                    GlassDockItem(
                                        icon = R.drawable.ic_bookmark,
                                        label = appText.s("Simpan", "Saved"),
                                        selected = selectedIndex == 2,
                                        onClick = { openTab("bookmarks") }
                                    ),
                                    GlassDockItem(
                                        icon = R.drawable.ic_menu,
                                        label = appText.s("Menu", "Menu"),
                                        onClick = { showMenu = true }
                                    )
                                )
                            )
                        }
                    }
                }
            ) {
                ReciterPortraitTransitions {
                    NavHost(
                        navController = navController,
                        modifier = Modifier.fillMaxSize().imePadding().clipToBounds(),
                        startDestination = "home",
                        enterTransition = { pageEnter(prefs.reduceMotion, back = false) },
                        exitTransition = { pageExit(prefs.reduceMotion, back = false) },
                        popEnterTransition = { pageEnter(prefs.reduceMotion, back = true) },
                        popExitTransition = { pageExit(prefs.reduceMotion, back = true) }
                    ) {
                        page("home") {
                            HomeScreen(
                                prefs = prefs,
                                onOpenReading = { number, ayah -> navController.navigate("reader/$number?ayah=$ayah") },
                                onOpenBaca = { navController.navigate("baca") },
                                onOpenQari = { qariId ->
                                    navController.navigate("qari/" + Uri.encode(qariId))
                                },
                                onOpenAllQari = { navController.navigate("all-qari") },
                                onOpenPrayer = { navController.navigate("prayer") },
                                onOpenCalendar = { navController.navigate("islamic-calendar") },
                                onOpenKhatam = { navController.navigate("khatam") },
                                onOpenBookmarks = { navController.navigate("bookmarks") },
                                onOpenProgress = { navController.navigate("progress") },
                                onOpenAudioDownloads = { navController.navigate("audio-downloads") },
                                onOpenSettings = { navController.navigate("settings") }
                            )
                        }
                        page("baca") {
                            BacaScreen(
                                prefs = prefs,
                                onOpenJuz = { navController.navigate("juz") },
                                onOpenPages = { navController.navigate("pages") },
                                onOpenDivisions = { navController.navigate("quran-navigation") },
                                onOpenSurah = { number, ayah ->
                                    navController.navigate("reader/" + number + "?ayah=" + ayah)
                                },
                                onBack = { navController.popBackStack() }
                            )
                        }
                        page("all-qari") {
                            AllQariScreen(
                                onBack = { navController.popBackStack() },
                                onOpenQari = { qariId ->
                                    navController.navigate("qari/" + Uri.encode(qariId))
                                }
                            )
                        }
                        page(
                            route = "qari/{qariId}",
                            arguments = listOf(navArgument("qariId") { type = NavType.StringType })
                        ) { entry ->
                            val qariId = Uri.decode(entry.arguments?.getString("qariId") ?: "")
                            val portraitOrigin = rememberSaveable {
                                navController.previousBackStackEntry?.destination?.route.orEmpty()
                            }
                            QariDetailScreen(
                                qariId = qariId,
                                portraitKey = when (portraitOrigin) {
                                    "home", "all-qari" -> "$portraitOrigin/$qariId"
                                    else -> null
                                },
                                audioPlayer = audioPlayer,
                                onBack = { navController.popBackStack() },
                                onOpenPlayer = { surah, ayah, edition ->
                                    navController.navigate(
                                        "player?requestedSurah=$surah&requestedAyah=$ayah&qariId=${Uri.encode(qariId)}" +
                                            (edition?.let { "&editionId=${Uri.encode(it)}" } ?: "")
                                    )
                                }
                            )
                        }
                        page(
                            route = "player?requestedSurah={requestedSurah}&requestedAyah={requestedAyah}&qariId={qariId}&editionId={editionId}",
                            arguments = listOf(
                                navArgument("requestedSurah") {
                                    type = NavType.IntType
                                    defaultValue = 0
                                },
                                navArgument("requestedAyah") {
                                    type = NavType.IntType
                                    defaultValue = 0
                                },
                                navArgument("qariId") { type = NavType.StringType; nullable = true; defaultValue = null },
                                navArgument("editionId") { type = NavType.StringType; nullable = true; defaultValue = null }
                            )
                        ) { entry ->
                            SurahPlayerScreen(
                                requestedSurah = entry.arguments?.getInt("requestedSurah") ?: 0,
                                requestedAyah = entry.arguments?.getInt("requestedAyah") ?: 0,
                                requestedQariId = entry.arguments?.getString("qariId"),
                                requestedEditionId = entry.arguments?.getString("editionId"),
                                prefs = prefs,
                                audioPlayer = audioPlayer,
                                onBack = { navController.popBackStack() },
                                onOpenQari = { qariId ->
                                    navController.navigate("qari/" + Uri.encode(qariId))
                                }
                            )
                        }
                        page("search") {
                            SearchScreen(
                                onBack = { navController.popBackStack() },
                                onOpenAyah = { surah, ayah ->
                                    navController.navigate("reader/" + surah + "?ayah=" + ayah)
                                }
                            )
                        }
                        page("bookmarks") {
                            BookmarksScreen(
                                prefs = prefs,
                                onBack = { navController.popBackStack() },
                                onOpenAyah = { surah, ayah ->
                                    navController.navigate("reader/" + surah + "?ayah=" + ayah)
                                }
                            )
                        }
                        page("juz") {
                            JuzScreen(
                                lastRead = prefs.lastRead,
                                onBack = { navController.popBackStack() },
                                onOpenAyah = { surah, ayah ->
                                    navController.navigate("reader/" + surah + "?ayah=" + ayah)
                                }
                            )
                        }
                        page("progress") {
                            ProgressScreen(
                                prefs = prefs,
                                onBack = { navController.popBackStack() }
                            )
                        }
                        page("notes") {
                            NotesScreen(
                                prefs = prefs,
                                onBack = { navController.popBackStack() },
                                onOpenAyah = { surah, ayah ->
                                    navController.navigate("reader/" + surah + "?ayah=" + ayah)
                                }
                            )
                        }
                        page("pages") {
                            PagesScreen(
                                onBack = { navController.popBackStack() },
                                onOpenPage = { page -> navController.navigate("page/" + page) }
                            )
                        }
                        page("memorization") { MemorizationScreen(prefs, audioPlayer) { navController.popBackStack() } }
                        page("islamic-content") { IslamicContentScreen(prefs) { navController.popBackStack() } }
                        page("quran-navigation") {
                            QuranNavigationScreen(
                                onBack = { navController.popBackStack() },
                                onOpenAyah = { s, a -> navController.navigate("reader/" + s + "?ayah=" + a) },
                                onOpenPages = { navController.navigate("pages") }
                            )
                        }
                        page("tajweed-guide") { TajweedGuideScreen { navController.popBackStack() } }
                        page("audio-downloads") { AudioDownloadsScreen(prefs) { navController.popBackStack() } }
                        page("islamic-calendar") { IslamicCalendarScreen(prefs) { navController.popBackStack() } }
                        page("friday") { FridayScreen(prefs, { navController.popBackStack() }, { navController.navigate("reader/18?ayah=1") }) }
                        page("prayer") { PrayerScreen(prefs) { navController.popBackStack() } }
                        page("khatam") {
                            KhatamScreen(
                                prefs = prefs,
                                onBack = { navController.popBackStack() },
                                onOpenReading = { surah, ayah ->
                                    navController.navigate("reader/" + surah + "?ayah=" + ayah)
                                }
                            )
                        }
                        page(
                            route = "page/{page}",
                            arguments = listOf(navArgument("page") { type = NavType.IntType })
                        ) { entry ->
                            val page = entry.arguments?.getInt("page") ?: 1
                            PageDetailScreen(
                                page = page,
                                prefs = prefs,
                                onChangePage = { number ->
                                    navController.navigate("page/$number") {
                                        popUpTo(entry.destination.id) { inclusive = true }
                                    }
                                },
                                onBack = { navController.popBackStack() },
                                onOpenAyah = { surah, ayah -> navController.navigate("reader/" + surah + "?ayah=" + ayah) }
                            )
                        }
                        page("settings") {
                            SettingsScreen(
                                prefs = prefs,
                                onUpdateFound = { pendingUpdate = it },
                                onBack = { navController.popBackStack() }
                            )
                        }
                        page(
                            route = "reader/{number}?ayah={ayah}",
                            arguments = listOf(
                                navArgument("number") { type = NavType.IntType },
                                navArgument("ayah") {
                                    type = NavType.IntType
                                    defaultValue = 1
                                }
                            )
                        ) { entry ->
                            val number = entry.arguments?.getInt("number") ?: 1
                            val ayah = entry.arguments?.getInt("ayah") ?: 1
                            // Reading lives in the player now, so listening and
                            // reading share one surface and one highlight.
                            SurahPlayerScreen(
                                requestedSurah = number,
                                requestedAyah = ayah,
                                prefs = prefs,
                                audioPlayer = audioPlayer,
                                onBack = { navController.popBackStack() },
                                onOpenQari = { qariId ->
                                    navController.navigate("qari/" + Uri.encode(qariId))
                                }
                            )
                        }
                    }
                }
            }

            if (showMenu) {
                AppMenuSheet(
                    text = appText,
                    prefs = prefs,
                    onDismiss = { showMenu = false },
                    onNavigate = { route ->
                        val current = navController.currentBackStackEntry?.destination?.route
                        if (route == "home") {
                            navController.popBackStack("home", inclusive = false)
                        } else if (current != route) {
                            navController.navigate(route) { launchSingleTop = true }
                        }
                    }
                )
            }

            val update = pendingUpdate
            if (update != null) {
                UpdateAvailableDialog(
                    info = update,
                    currentVersion = UpdateRepository.currentVersionName(context),
                    onDismiss = { pendingUpdate = null },
                    onSkipVersion = {
                        prefs.dismissUpdateTag(update.tagName)
                        pendingUpdate = null
                    },
                    onOpenRelease = { UpdateRepository.openUrl(context, update.htmlUrl) }
                )
            }
        }
    }
}

/** The background belongs to the moving destination, including its inset and loading regions. */
private fun NavGraphBuilder.page(
    route: String,
    arguments: List<NamedNavArgument> = emptyList(),
    content: @Composable (NavBackStackEntry) -> Unit
) {
    composable(route, arguments) { entry ->
        CompositionLocalProvider(LocalPageVisibility provides this) {
            Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) { content(entry) }
        }
    }
}

private val tabRoutes = setOf("home", "search", "bookmarks")

private fun AnimatedContentTransitionScope<NavBackStackEntry>.betweenTabs() =
    initialState.destination.route in tabRoutes && targetState.destination.route in tabRoutes

private fun AnimatedContentTransitionScope<NavBackStackEntry>.pageDirection(back: Boolean): SlideDirection {
    val topRoute = (if (back) initialState else targetState).destination.route.orEmpty()
    return if (topRoute.startsWith("player?") || topRoute.startsWith("reader/")) {
        if (back) SlideDirection.Down else SlideDirection.Up
    } else {
        if (back) SlideDirection.End else SlideDirection.Start
    }
}

private fun AnimatedContentTransitionScope<NavBackStackEntry>.pageEnter(reduceMotion: Boolean, back: Boolean): EnterTransition {
    if (reduceMotion) return EnterTransition.None
    if (betweenTabs()) return fadeIn(tween(170, delayMillis = 90, easing = PageEasing))
    return slideIntoContainer(pageDirection(back), tween(350, easing = PageEasing)) { distance ->
        if (back) distance / 5 else distance
    }
}

private fun AnimatedContentTransitionScope<NavBackStackEntry>.pageExit(reduceMotion: Boolean, back: Boolean): ExitTransition {
    if (reduceMotion) return ExitTransition.None
    if (betweenTabs()) return fadeOut(tween(90))
    return slideOutOfContainer(pageDirection(back), tween(350, easing = PageEasing)) { distance ->
        if (back) distance else distance / 5
    }
}
