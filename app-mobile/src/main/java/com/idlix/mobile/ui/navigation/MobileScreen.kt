package com.idlix.mobile.ui.navigation

import android.net.Uri
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Tv
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.ui.graphics.vector.ImageVector
import com.idlix.mobile.R

sealed class MobileScreen(val route: String) {
    object Home : MobileScreen("home")
    object Movies : MobileScreen("movies")
    object Series : MobileScreen("series")
    object Search : MobileScreen("search")
    object Library : MobileScreen("library?tab={tab}") {
        const val BASE_ROUTE = "library"
        fun createRoute(tab: String = "history"): String = "library?tab=$tab"
    }
    object Settings : MobileScreen("settings")
    object SubtitlePositionEditor : MobileScreen("settings/subtitle_position")
    object OfflinePlayer : MobileScreen("offline_player/{contentId}") {
        fun createRoute(contentId: String): String = "offline_player/${android.net.Uri.encode(contentId)}"
    }

    object Detail : MobileScreen("detail/{contentType}/{slug}") {
        fun createRoute(contentType: String, slug: String): String {
            val encodedSlug = Uri.encode(slug)
            return "detail/$contentType/$encodedSlug"
        }
    }
}

sealed class BottomNavItem(
    val route: String,
    val labelRes: Int,
    val icon: ImageVector
) {
    object Home : BottomNavItem(MobileScreen.Home.route, R.string.home, Icons.Filled.Home)
    object Movies : BottomNavItem(MobileScreen.Movies.route, R.string.movies, Icons.Filled.Movie)
    object Series : BottomNavItem(MobileScreen.Series.route, R.string.series, Icons.Filled.Tv)
    object Search : BottomNavItem(MobileScreen.Search.route, R.string.search, Icons.Filled.Search)
    object Library : BottomNavItem(MobileScreen.Library.BASE_ROUTE, R.string.library, Icons.Filled.VideoLibrary)

    companion object {
        val items = listOf(Home, Movies, Series, Search, Library)
    }
}
