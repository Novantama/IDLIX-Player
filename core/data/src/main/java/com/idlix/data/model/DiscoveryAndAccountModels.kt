package com.idlix.data.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

// ==========================================
// #4 Curated Homepage & Top 10 Trending Ranks
// ==========================================

@Serializable
data class TrendingRankEntry(
    val id: String = "",
    val rank: Int = 0,
    val country: String? = null
)

@Serializable
data class TrendingRanksResponse(
    val period: String? = null,
    val movie: List<TrendingRankEntry> = emptyList(),
    @SerialName("tv_series")
    val tvSeries: List<TrendingRankEntry> = emptyList()
) {
    fun toRankMap(): Map<String, Int> {
        val map = LinkedHashMap<String, Int>()
        movie.forEach { if (it.id.isNotBlank() && it.rank in 1..10) map[it.id] = it.rank }
        tvSeries.forEach { if (it.id.isNotBlank() && it.rank in 1..10) map[it.id] = it.rank }
        return map
    }
}

@Serializable
data class HomepageEpisodeSeries(
    val id: String = "",
    val title: String = "",
    val slug: String = "",
    val posterPath: String? = null,
    val backdropPath: String? = null,
    val voteAverage: String? = null
)

@Serializable
data class HomepageEpisodeSeason(
    val seasonNumber: Int = 1
)

@Serializable
data class HomepageFeaturedContent(
    val id: String = "",
    val title: String = "",
    val name: String = "",
    val slug: String = "",
    val overview: String? = null,
    val posterPath: String? = null,
    val backdropPath: String? = null,
    val voteAverage: String? = null,
    val releaseDate: String? = null,
    val firstAirDate: String? = null,
    val quality: String? = null
)

@Serializable
data class HomepageSectionItem(
    val id: String = "",
    val contentType: String = "",
    val title: String? = null,
    val name: String? = null,
    val slug: String? = null,
    val overview: String? = null,
    val posterPath: String? = null,
    val backdropPath: String? = null,
    val stillPath: String? = null,
    val backdropOverride: String? = null,
    val voteAverage: String? = null,
    val releaseDate: String? = null,
    val firstAirDate: String? = null,
    val quality: String? = null,
    val episodeNumber: Int? = null,
    val season: HomepageEpisodeSeason? = null,
    val series: HomepageEpisodeSeries? = null,
    val content: HomepageFeaturedContent? = null
) {
    fun toMovieItem(): MovieItem? {
        val rawType = contentType.lowercase()
        val isEpisode = rawType == "episode" && series != null
        val isSeries = rawType == "tv_series" || rawType == "series" || isEpisode

        val resolvedId = when {
            content != null && content.id.isNotBlank() -> content.id
            isEpisode && !series?.id.isNullOrBlank() -> series!!.id
            else -> id
        }.trim()

        val resolvedSlug = when {
            content != null && content.slug.isNotBlank() -> content.slug
            isEpisode && !series?.slug.isNullOrBlank() -> series!!.slug
            else -> slug.orEmpty()
        }.trim()

        if (resolvedId.isBlank() || resolvedSlug.isBlank()) return null

        val resolvedTitle = when {
            content != null -> content.title.ifBlank { content.name }
            isEpisode -> {
                val sTitle = series?.title.orEmpty()
                val epCode = buildString {
                    season?.seasonNumber?.let { append("S$it") }
                    episodeNumber?.let { append("E$it") }
                }
                if (sTitle.isNotBlank() && epCode.isNotBlank()) "$sTitle ($epCode)"
                else sTitle.ifBlank { name ?: title.orEmpty() }
            }
            else -> title?.takeIf { it.isNotBlank() } ?: name.orEmpty()
        }.ifBlank { "Untitled" }

        val resolvedPoster = content?.posterPath
            ?: (if (isEpisode) series?.posterPath else null)
            ?: posterPath
            ?: stillPath

        val resolvedBackdrop = backdropOverride?.takeIf { it.isNotBlank() }
            ?: content?.backdropPath
            ?: (if (isEpisode) stillPath ?: series?.backdropPath else null)
            ?: backdropPath
            ?: resolvedPoster

        return MovieItem(
            id = resolvedId,
            title = resolvedTitle,
            slug = resolvedSlug,
            posterPath = resolvedPoster,
            backdropPath = resolvedBackdrop,
            releaseDate = content?.releaseDate ?: content?.firstAirDate ?: releaseDate ?: firstAirDate,
            voteAverage = content?.voteAverage ?: (if (isEpisode) series?.voteAverage else null) ?: voteAverage,
            quality = content?.quality ?: quality,
            contentType = if (isSeries) "tv_series" else "movie"
        )
    }
}

@Serializable
data class HomepageSection(
    val id: String = "",
    val type: String = "",
    val title: String? = null,
    val slug: String? = null,
    val data: List<HomepageSectionItem> = emptyList()
)

@Serializable
data class HomepageResponse(
    val above: List<HomepageSection> = emptyList(),
    val below: List<HomepageSection> = emptyList()
)

data class CuratedRow(
    val id: String,
    val title: String,
    val type: String,
    val items: List<MovieItem>
)

// ==========================================
// #5 Multi-Viewing Profiles
// ==========================================

@Serializable
data class ViewingProfile(
    val id: String = "",
    val name: String = "",
    val avatar: String? = null,
    val isPrimary: Boolean = false,
    val isKids: Boolean = false,
    val locked: Boolean = false,
    val pinProtected: Boolean = false
) {
    val requiresPin: Boolean
        get() = locked || pinProtected
}

@Serializable
data class ViewingProfilesResponse(
    val enabled: Boolean = false,
    val activeId: String? = null,
    val profiles: List<ViewingProfile> = emptyList()
)

@Serializable
data class SelectViewingProfileRequest(
    val id: String,
    val pin: String? = null
)

// ==========================================
// #6 Signals & Notifications (New Releases)
// ==========================================

@Serializable
data class SignalNotificationCount(
    val unread: Int = 0
)

@Serializable
data class UserSignalsResponse(
    val notifications: SignalNotificationCount = SignalNotificationCount()
)

@Serializable
data class AccountNotificationItem(
    val id: String = "",
    val type: String = "",
    val title: String? = null,
    val message: String? = null,
    val body: String? = null,
    val link: String? = null,
    val isRead: Boolean = false,
    val read: Boolean = false,
    val createdAt: String? = null
) {
    val effectiveRead: Boolean
        get() = isRead || read

    val displayTitle: String
        get() = title?.takeIf { it.isNotBlank() }
            ?: when (type.lowercase()) {
                "new_release", "release" -> "Rilis Baru"
                "new_episode", "episode" -> "Episode Baru"
                "announcement" -> "Pengumuman"
                "subscription" -> "Langganan"
                else -> "Notifikasi"
            }

    val displayBody: String
        get() = message?.takeIf { it.isNotBlank() }
            ?: body?.takeIf { it.isNotBlank() }
            ?: ""

    /**
     * Parses `/movie/{slug}` or `/series/{slug}` target links into `(contentType, slug)`.
     */
    fun extractTargetNav(): Pair<String, String>? {
        val raw = link?.trim().orEmpty()
        if (raw.isBlank()) return null
        val path = raw.substringBefore('?').substringBefore('#')
        val movieMatch = Regex("""(?:^|/)movie/([^/]+)""").find(path)
        if (movieMatch != null) return "movie" to movieMatch.groupValues[1]
        val seriesMatch = Regex("""(?:^|/)series/([^/]+)""").find(path)
        if (seriesMatch != null) return "tv_series" to seriesMatch.groupValues[1]
        return null
    }
}

@Serializable
data class NotificationsListResponse(
    val items: List<AccountNotificationItem> = emptyList(),
    val notifications: List<AccountNotificationItem> = emptyList(),
    val data: List<AccountNotificationItem> = emptyList()
) {
    fun allItems(): List<AccountNotificationItem> {
        return when {
            items.isNotEmpty() -> items
            notifications.isNotEmpty() -> notifications
            else -> data
        }
    }
}
