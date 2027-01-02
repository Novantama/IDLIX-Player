package com.idlix.data.model

import kotlinx.serialization.Serializable

@Serializable
data class RemoteWatchProgressSeries(
    val id: String = "",
    val title: String = "",
    val slug: String = "",
    val posterPath: String? = null,
    val backdropPath: String? = null
)

@Serializable
data class RemoteWatchProgressSeason(
    val seasonNumber: Int = 1
)

@Serializable
data class RemoteWatchProgressItem(
    val id: String = "",
    val title: String = "",
    val slug: String? = null,
    val posterPath: String? = null,
    val backdropPath: String? = null,
    val stillPath: String? = null,
    val contentType: String = "movie",
    val progress: Long = 0L,
    val duration: Long = 0L,
    val episodeNumber: Int? = null,
    val season: RemoteWatchProgressSeason? = null,
    val series: RemoteWatchProgressSeries? = null
) {
    fun toWatchHistoryItem(orderIndex: Int, baseTimestampMs: Long): WatchHistoryItem {
        val normalizedType = if (contentType.equals("episode", ignoreCase = true)) "episode" else "movie"
        val isEpisode = normalizedType == "episode"
        val seasonNum = if (isEpisode) season?.seasonNumber else null
        val epNum = if (isEpisode) episodeNumber else null

        val resolvedSlug = if (isEpisode) {
            series?.slug?.takeIf { it.isNotBlank() } ?: slug?.takeIf { it.isNotBlank() }
        } else {
            slug?.takeIf { it.isNotBlank() }
        }

        val displayTitle = if (isEpisode) {
            val seriesTitle = series?.title?.takeIf { it.isNotBlank() }
            val epTitle = title.takeIf { it.isNotBlank() }
            val code = buildString {
                if (seasonNum != null) append("S$seasonNum")
                if (epNum != null) append("E$epNum")
            }
            when {
                seriesTitle != null && code.isNotBlank() && epTitle != null -> "$seriesTitle - $code: $epTitle"
                seriesTitle != null && code.isNotBlank() -> "$seriesTitle - $code"
                seriesTitle != null -> seriesTitle
                else -> epTitle ?: "Untitled"
            }
        } else {
            title.ifBlank { "Untitled" }
        }

        val resolvedPoster = if (isEpisode) {
            resolveImageUrl(series?.posterPath, "w342")
                ?: resolveImageUrl(stillPath, "w780")
                ?: resolveImageUrl(posterPath, "w342")
        } else {
            resolveImageUrl(posterPath, "w342")
        }

        val resolvedBackdrop = if (isEpisode) {
            resolveImageUrl(stillPath, "w780")
                ?: resolveImageUrl(series?.backdropPath, "w780")
                ?: resolveImageUrl(backdropPath, "w780")
                ?: resolvedPoster
        } else {
            resolveImageUrl(backdropPath, "w780") ?: resolvedPoster
        }

        return WatchHistoryItem(
            contentId = id,
            contentType = normalizedType,
            title = displayTitle,
            posterUrl = resolvedPoster,
            backdropUrl = resolvedBackdrop,
            slug = resolvedSlug,
            episodeTitle = if (isEpisode) title.takeIf { it.isNotBlank() } else null,
            seasonNumber = seasonNum,
            episodeNumber = epNum,
            positionMs = (progress.coerceAtLeast(0L)) * 1000L,
            durationMs = (duration.coerceAtLeast(0L)) * 1000L,
            lastWatchedTime = (baseTimestampMs - orderIndex * 1000L).coerceAtLeast(0L),
            syncedToAccount = true
        )
    }

    companion object {
        private fun resolveImageUrl(raw: String?, tmdbSize: String): String? {
            val trimmed = raw?.trim().orEmpty()
            if (trimmed.isBlank()) return null
            if (trimmed.startsWith("http://", ignoreCase = true) ||
                trimmed.startsWith("https://", ignoreCase = true)
            ) {
                return trimmed
            }
            val path = if (trimmed.startsWith("/")) trimmed else "/$trimmed"
            return "https://image.tmdb.org/t/p/$tmdbSize$path"
        }
    }
}

@Serializable
data class WatchProgressListResponse(
    val items: List<RemoteWatchProgressItem> = emptyList(),
    val limit: Int = 20
)

@Serializable
data class WatchProgressSingleResponse(
    val progress: Long = 0L,
    val duration: Long = 0L,
    val completed: Boolean = false,
    val nearEnd: Boolean = false,
    val belowMin: Boolean = false
)

@Serializable
data class WatchProgressUpdateRequest(
    val contentType: String,
    val contentId: String,
    val progress: Int,
    val duration: Int,
    val progressToken: String,
    val playbackSessionId: String,
    val sequence: Int,
    val watchedSeconds: Int
)

@Serializable
data class WatchProgressUpdateResponse(
    val progress: Long = 0L,
    val duration: Long = 0L,
    val completed: Boolean = false,
    val playbackSessionId: String? = null,
    val sequence: Int? = null
)

@Serializable
data class RecommendationItem(
    val id: String = "",
    val contentType: String = "movie",
    val title: String = "",
    val slug: String = "",
    val posterPath: String? = null,
    val backdropPath: String? = null,
    val releaseDate: String? = null,
    val firstAirDate: String? = null,
    val voteAverage: String? = null,
    val quality: String? = null,
    val numberOfSeasons: Int? = null
) {
    fun toMovieItem(): MovieItem {
        val normalizedType = if (contentType.equals("tv_series", ignoreCase = true) ||
            contentType.equals("series", ignoreCase = true)
        ) "tv_series" else "movie"
        return MovieItem(
            id = id,
            title = title.ifBlank { "Untitled" },
            slug = slug,
            posterPath = posterPath,
            backdropPath = backdropPath,
            releaseDate = releaseDate ?: firstAirDate,
            voteAverage = voteAverage,
            quality = quality,
            contentType = normalizedType
        )
    }
}

@Serializable
data class WatchRecommendationsResponse(
    val items: List<RecommendationItem> = emptyList()
)
