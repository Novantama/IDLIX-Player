package com.idlix.data.model

import kotlinx.serialization.Serializable

@Serializable
data class WatchlistItem(
    val contentId: String,
    val contentType: String = "movie",
    val title: String,
    val slug: String,
    val posterUrl: String? = null,
    val backdropUrl: String? = null,
    val voteAverage: String? = null,
    val year: String? = null,
    val addedAt: Long = System.currentTimeMillis(),
    val syncedToAccount: Boolean = false
) {
    fun toMovieItem(): MovieItem = MovieItem(
        id = contentId,
        title = title,
        slug = slug,
        posterPath = posterUrl,
        backdropPath = backdropUrl,
        releaseDate = year,
        voteAverage = voteAverage,
        contentType = if (contentType.equals("tv_series", ignoreCase = true) ||
            contentType.equals("series", ignoreCase = true)
        ) "tv_series" else "movie"
    )
}

@Serializable
data class WatchlistMutationRequest(
    val contentType: String,
    val movieId: String? = null,
    val tvSeriesId: String? = null
) {
    companion object {
        fun forMovie(movieId: String) = WatchlistMutationRequest(
            contentType = "movie",
            movieId = movieId
        )

        fun forSeries(seriesId: String) = WatchlistMutationRequest(
            contentType = "tv_series",
            tvSeriesId = seriesId
        )

        fun forItem(contentType: String, contentId: String): WatchlistMutationRequest {
            return if (contentType.equals("tv_series", ignoreCase = true) ||
                contentType.equals("series", ignoreCase = true) ||
                contentType.equals("episode", ignoreCase = true)
            ) {
                forSeries(contentId)
            } else {
                forMovie(contentId)
            }
        }
    }
}

@Serializable
data class WatchlistMutationResponse(
    val inWatchlist: Boolean = false,
    val watchlistCount: Int = 0,
    val revision: String? = null
)

@Serializable
data class RemoteWatchlistNested(
    val id: String = "",
    val title: String = "",
    val name: String = "",
    val slug: String = "",
    val posterPath: String? = null,
    val backdropPath: String? = null,
    val voteAverage: String? = null,
    val releaseDate: String? = null,
    val firstAirDate: String? = null
)

@Serializable
data class RemoteWatchlistEntry(
    val id: String = "",
    val contentType: String = "",
    val title: String = "",
    val name: String = "",
    val slug: String = "",
    val posterPath: String? = null,
    val backdropPath: String? = null,
    val voteAverage: String? = null,
    val releaseDate: String? = null,
    val firstAirDate: String? = null,
    val createdAt: String? = null,
    val movie: RemoteWatchlistNested? = null,
    val tvSeries: RemoteWatchlistNested? = null
) {
    fun toWatchlistItem(orderIndex: Int, baseTimestampMs: Long): WatchlistItem? {
        val nested = tvSeries ?: movie
        val resolvedType = when {
            tvSeries != null -> "tv_series"
            movie != null -> "movie"
            contentType.equals("tv_series", ignoreCase = true) ||
                contentType.equals("series", ignoreCase = true) -> "tv_series"
            else -> "movie"
        }

        val resolvedId = (nested?.id?.takeIf { it.isNotBlank() } ?: id).trim()
        val resolvedSlug = (nested?.slug?.takeIf { it.isNotBlank() } ?: slug).trim()
        if (resolvedId.isBlank() || resolvedSlug.isBlank()) return null

        val resolvedTitle = (nested?.title?.takeIf { it.isNotBlank() }
            ?: nested?.name?.takeIf { it.isNotBlank() }
            ?: title.takeIf { it.isNotBlank() }
            ?: name.takeIf { it.isNotBlank() }
            ?: "Untitled").trim()

        val rawPoster = nested?.posterPath ?: posterPath
        val rawBackdrop = nested?.backdropPath ?: backdropPath
        val rawDate = nested?.releaseDate ?: nested?.firstAirDate ?: releaseDate ?: firstAirDate
        val resolvedYear = rawDate?.take(4)?.takeIf { it.length == 4 }

        return WatchlistItem(
            contentId = resolvedId,
            contentType = resolvedType,
            title = resolvedTitle,
            slug = resolvedSlug,
            posterUrl = resolveImageUrl(rawPoster, "w342"),
            backdropUrl = resolveImageUrl(rawBackdrop, "w780") ?: resolveImageUrl(rawPoster, "w342"),
            voteAverage = nested?.voteAverage ?: voteAverage,
            year = resolvedYear,
            addedAt = (baseTimestampMs - orderIndex * 1000L).coerceAtLeast(0L),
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
data class WatchlistPageResponse(
    val data: List<RemoteWatchlistEntry> = emptyList(),
    val total: Int = 0,
    val page: Int = 1,
    val totalPages: Int = 0
)
