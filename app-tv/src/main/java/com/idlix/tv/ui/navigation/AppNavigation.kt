package com.idlix.tv.ui.navigation

import android.net.Uri
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.idlix.data.update.AppPlatform
import com.idlix.data.update.AppUpdateManager
import com.idlix.data.update.AppUpdateState
import com.idlix.tv.BuildConfig
import com.idlix.tv.channel.TvDeepLink
import com.idlix.tv.channel.TvDeepLinkTarget
import com.idlix.tv.ui.components.NavItem
import com.idlix.tv.ui.components.TvNavDrawer
import com.idlix.tv.ui.components.TvUpdateDialog
import com.idlix.tv.ui.screens.account.AccountScreen
import com.idlix.tv.ui.screens.detail.DetailScreen
import com.idlix.tv.ui.screens.history.ContinueWatchingScreen
import com.idlix.tv.ui.screens.watchlist.WatchlistScreen
import com.idlix.tv.ui.screens.home.HomeScreen
import com.idlix.tv.ui.screens.movies.MoviesScreen
import com.idlix.tv.ui.screens.player.PlayerScreen
import com.idlix.tv.ui.screens.search.SearchScreen
import com.idlix.tv.ui.screens.series.SeriesScreen
import com.idlix.tv.ui.screens.settings.SettingsScreen
import com.idlix.tv.ui.screens.settings.SubtitlePositionEditorScreen

@Composable
fun AppNavigation(
    modifier: Modifier = Modifier,
    pendingDeepLinkUri: Uri? = null,
    onDeepLinkConsumed: () -> Unit = {}
) {
    val context = LocalContext.current
    val navController = rememberNavController()
    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = navBackStackEntry?.destination?.route ?: Screen.Home.route

    LaunchedEffect(pendingDeepLinkUri) {
        val uri = pendingDeepLinkUri ?: return@LaunchedEffect
        val target = TvDeepLink.parse(uri)
        onDeepLinkConsumed()
        when (target) {
            TvDeepLinkTarget.Home -> navController.navigate(Screen.Home.route) {
                popUpTo(Screen.Home.route) { inclusive = true }
                launchSingleTop = true
            }
            TvDeepLinkTarget.Movies -> navController.navigate(Screen.Movies.route) {
                popUpTo(Screen.Home.route)
                launchSingleTop = true
            }
            TvDeepLinkTarget.Series -> navController.navigate(Screen.Series.route) {
                popUpTo(Screen.Home.route)
                launchSingleTop = true
            }
            TvDeepLinkTarget.ContinueWatching -> navController.navigate(Screen.ContinueWatching.route) {
                popUpTo(Screen.Home.route)
                launchSingleTop = true
            }
            is TvDeepLinkTarget.Detail -> {
                navController.navigate(Screen.Detail.createRoute(target.contentType, target.slug)) {
                    launchSingleTop = true
                }
            }
            is TvDeepLinkTarget.Play -> {
                navController.navigate(
                    Screen.Player.createRoute(
                        contentType = target.contentType,
                        contentId = target.contentId,
                        title = target.title,
                        poster = target.poster,
                        backdrop = target.backdrop,
                        slug = target.slug,
                        season = target.season,
                        episode = target.episode
                    )
                ) {
                    launchSingleTop = true
                }
            }
            null -> Unit
        }
    }

    val updateState by AppUpdateManager.state.collectAsState()
    val showUpdatePrompt by AppUpdateManager.showUpdatePrompt.collectAsState()

    LaunchedEffect(Unit) {
        AppUpdateManager.checkOnStartup(
            context = context,
            platform = AppPlatform.TV,
            currentVersion = BuildConfig.VERSION_NAME
        )
    }

    LaunchedEffect(Unit) {
        com.idlix.data.repository.AuthRepository().bootstrapSession()
    }

    val readyState = updateState as? AppUpdateState.ReadyToInstall
    val downloadingState = updateState as? AppUpdateState.Downloading
    if (showUpdatePrompt && (readyState != null || downloadingState != null)) {
        TvUpdateDialog(
            latestVersion = when {
                readyState != null -> readyState.latestVersion
                downloadingState != null -> downloadingState.latestVersion
                else -> ""
            },
            currentVersion = BuildConfig.VERSION_NAME,
            downloadingState = downloadingState,
            onInstallNow = {
                readyState?.let { AppUpdateManager.installApk(context, it.apkFile) }
            },
            onDismiss = {
                AppUpdateManager.dismissUpdatePrompt()
            }
        )
    }

    val selectedNavItem = when {
        currentRoute.startsWith("search") -> NavItem.SEARCH
        currentRoute.startsWith("continue_watching") -> NavItem.CONTINUE_WATCHING
        currentRoute.startsWith("watchlist") -> NavItem.WATCHLIST
        currentRoute.startsWith("movies") -> NavItem.MOVIES
        currentRoute.startsWith("series") -> NavItem.SERIES
        currentRoute.startsWith("account") -> NavItem.ACCOUNT
        currentRoute.startsWith("settings") -> NavItem.SETTINGS
        else -> NavItem.HOME
    }

    val isFullScreenRoute = currentRoute.startsWith("player") || currentRoute.startsWith("detail") || currentRoute.startsWith("subtitle_position_editor")

    // Always keep a single NavHost in one stable composition slot so fullscreen transitions don't wipe NavGraph/backstack state
    TvNavDrawer(
        selectedItem = selectedNavItem,
        showDrawer = !isFullScreenRoute,
        onItemSelected = { item ->
            when (item) {
                NavItem.HOME -> navController.navigate(Screen.Home.route) {
                    popUpTo(Screen.Home.route) { inclusive = true }
                    launchSingleTop = true
                }
                NavItem.SEARCH -> navController.navigate(Screen.Search.route) {
                    popUpTo(Screen.Home.route)
                    launchSingleTop = true
                    restoreState = true
                }
                NavItem.CONTINUE_WATCHING -> navController.navigate(Screen.ContinueWatching.route) {
                    popUpTo(Screen.Home.route)
                    launchSingleTop = true
                    restoreState = true
                }
                NavItem.WATCHLIST -> navController.navigate(Screen.Watchlist.route) {
                    popUpTo(Screen.Home.route)
                    launchSingleTop = true
                    restoreState = true
                }
                NavItem.MOVIES -> navController.navigate(Screen.Movies.route) {
                    popUpTo(Screen.Home.route)
                    launchSingleTop = true
                    restoreState = true
                }
                NavItem.SERIES -> navController.navigate(Screen.Series.route) {
                    popUpTo(Screen.Home.route)
                    launchSingleTop = true
                    restoreState = true
                }
                NavItem.ACCOUNT -> navController.navigate(Screen.Account.route) {
                    popUpTo(Screen.Home.route)
                    launchSingleTop = true
                    restoreState = true
                }
                NavItem.SETTINGS -> navController.navigate(Screen.Settings.route) {
                    popUpTo(Screen.Home.route)
                    launchSingleTop = true
                    restoreState = true
                }
            }
        },
        modifier = modifier
    ) {
        NavHost(
            navController = navController,
            startDestination = Screen.Home.route
        ) {
            setupNavRoutes(navController)
        }
    }
}

private fun androidx.navigation.NavGraphBuilder.setupNavRoutes(
    navController: androidx.navigation.NavHostController
) {
    composable(Screen.Home.route) {
        HomeScreen(
            onNavigateToDetail = { type, slug ->
                navController.navigate(Screen.Detail.createRoute(type, slug))
            },
            onNavigateToPlayer = { type, id, title, poster, backdrop, slug, season, episode ->
                navController.navigate(Screen.Player.createRoute(type, id, title, poster, backdrop, slug, season, episode))
            }
        )
    }

    composable(Screen.ContinueWatching.route) {
        ContinueWatchingScreen(
            onNavigateToPlayer = { type, id, title, poster, backdrop, slug, season, episode ->
                navController.navigate(Screen.Player.createRoute(type, id, title, poster, backdrop, slug, season, episode))
            },
            onNavigateToHome = {
                navController.navigate(Screen.Home.route) {
                    popUpTo(Screen.Home.route) { inclusive = true }
                }
            }
        )
    }

    composable(Screen.Watchlist.route) {
        WatchlistScreen(
            onNavigateToDetail = { type, slug ->
                navController.navigate(Screen.Detail.createRoute(type, slug))
            },
            onNavigateToHome = {
                navController.navigate(Screen.Home.route) {
                    popUpTo(Screen.Home.route) { inclusive = true }
                }
            }
        )
    }

    composable(Screen.Movies.route) {
        MoviesScreen(
            onNavigateToDetail = { type, slug ->
                navController.navigate(Screen.Detail.createRoute(type, slug))
            },
            onNavigateToPlayer = { type, id, title, poster, backdrop, slug ->
                navController.navigate(Screen.Player.createRoute(type, id, title, poster, backdrop, slug))
            }
        )
    }

    composable(Screen.Series.route) {
        SeriesScreen(
            onNavigateToDetail = { type, slug ->
                navController.navigate(Screen.Detail.createRoute(type, slug))
            },
            onNavigateToPlayer = { type, id, title, poster, backdrop, slug ->
                navController.navigate(Screen.Player.createRoute(type, id, title, poster, backdrop, slug))
            }
        )
    }

    composable(Screen.Search.route) {
        SearchScreen(
            onNavigateToDetail = { type, slug ->
                navController.navigate(Screen.Detail.createRoute(type, slug))
            }
        )
    }

    composable(Screen.Account.route) {
        AccountScreen()
    }

    composable(Screen.Settings.route) {
        SettingsScreen(
            onOpenSubtitlePositionEditor = {
                navController.navigate(Screen.SubtitlePositionEditor.route)
            },
            onOpenAccount = {
                navController.navigate(Screen.Account.route)
            }
        )
    }

    composable(Screen.SubtitlePositionEditor.route) {
        SubtitlePositionEditorScreen(
            onBack = { navController.popBackStack() }
        )
    }

    composable(
        route = Screen.Detail.route,
        arguments = listOf(
            navArgument("contentType") { type = NavType.StringType },
            navArgument("slug") { type = NavType.StringType }
        )
    ) { backStackEntry ->
        val contentType = backStackEntry.arguments?.getString("contentType") ?: "movie"
        val slug = backStackEntry.arguments?.getString("slug") ?: ""

        DetailScreen(
            contentType = contentType,
            slug = slug,
            onNavigateToPlayer = { type, id, title, poster, backdrop, slugParam, season, episode ->
                navController.navigate(Screen.Player.createRoute(type, id, title, poster, backdrop, slugParam, season, episode))
            }
        )
    }

    composable(
        route = Screen.Player.route,
        arguments = listOf(
            navArgument("contentType") { type = NavType.StringType },
            navArgument("contentId") { type = NavType.StringType },
            navArgument("title") { type = NavType.StringType },
            navArgument("poster") {
                type = NavType.StringType
                nullable = true
                defaultValue = ""
            },
            navArgument("backdrop") {
                type = NavType.StringType
                nullable = true
                defaultValue = ""
            },
            navArgument("slug") {
                type = NavType.StringType
                nullable = true
                defaultValue = ""
            },
            navArgument("season") {
                type = NavType.StringType
                nullable = true
                defaultValue = ""
            },
            navArgument("episode") {
                type = NavType.StringType
                nullable = true
                defaultValue = ""
            }
        )
    ) { backStackEntry ->
        val contentType = backStackEntry.arguments?.getString("contentType") ?: "movie"
        val contentId = backStackEntry.arguments?.getString("contentId") ?: ""
        val title = backStackEntry.arguments?.getString("title") ?: ""
        val poster = backStackEntry.arguments?.getString("poster")?.takeIf { it.isNotBlank() }
        val backdrop = backStackEntry.arguments?.getString("backdrop")?.takeIf { it.isNotBlank() }
        val slug = backStackEntry.arguments?.getString("slug")?.takeIf { it.isNotBlank() }
        val season = backStackEntry.arguments?.getString("season")?.toIntOrNull()
        val episode = backStackEntry.arguments?.getString("episode")?.toIntOrNull()

        PlayerScreen(
            contentType = contentType,
            contentId = contentId,
            title = title,
            posterUrl = poster,
            backdropUrl = backdrop,
            slug = slug,
            seasonNumber = season,
            episodeNumber = episode,
            onBack = { navController.popBackStack() }
        )
    }
}
