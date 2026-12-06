package com.idlix.tv.channel

import android.net.Uri
import com.idlix.data.model.WatchHistoryItem
import java.net.URI
import java.net.URLDecoder

sealed class TvDeepLinkTarget {
    data object Home : TvDeepLinkTarget()
    data object Movies : TvDeepLinkTarget()
    data object Series : TvDeepLinkTarget()
    data object ContinueWatching : TvDeepLinkTarget()

    data class Detail(
        val contentType: String,
        val slug: String
    ) : TvDeepLinkTarget()

    data class Play(
        val contentType: String,
        val contentId: String,
        val title: String,
        val poster: String? = null,
        val backdrop: String? = null,
        val slug: String? = null,
        val season: Int? = null,
        val episode: Int? = null
    ) : TvDeepLinkTarget()
}

object TvDeepLink {
    const val SCHEME = "idlix"
    const val HOST = "tv"

    fun homeUri(): Uri = Uri.Builder()
        .scheme(SCHEME)
        .authority(HOST)
        .appendPath("home")
        .build()

    fun moviesUri(): Uri = Uri.Builder()
        .scheme(SCHEME)
        .authority(HOST)
        .appendPath("movies")
        .build()

    fun seriesUri(): Uri = Uri.Builder()
        .scheme(SCHEME)
        .authority(HOST)
        .appendPath("series")
        .build()

    fun continueWatchingUri(): Uri = Uri.Builder()
        .scheme(SCHEME)
        .authority(HOST)
        .appendPath("continue_watching")
        .build()

    fun detailUri(contentType: String, slug: String): Uri = Uri.Builder()
        .scheme(SCHEME)
        .authority(HOST)
        .appendPath("detail")
        .appendQueryParameter("type", contentType)
        .appendQueryParameter("slug", slug)
        .build()

    fun playUri(item: WatchHistoryItem): Uri {
        val builder = Uri.Builder()
            .scheme(SCHEME)
            .authority(HOST)
            .appendPath("play")
            .appendQueryParameter("type", item.contentType)
            .appendQueryParameter("id", item.contentId)
            .appendQueryParameter("title", item.title)

        item.posterUrl?.takeIf { it.isNotBlank() }?.let { builder.appendQueryParameter("poster", it) }
        item.backdropUrl?.takeIf { it.isNotBlank() }?.let { builder.appendQueryParameter("backdrop", it) }
        item.slug?.takeIf { it.isNotBlank() }?.let { builder.appendQueryParameter("slug", it) }
        item.seasonNumber?.let { builder.appendQueryParameter("season", it.toString()) }
        item.episodeNumber?.let { builder.appendQueryParameter("episode", it.toString()) }

        return builder.build()
    }

    fun parse(uri: Uri?): TvDeepLinkTarget? {
        if (uri == null) return null
        return parseRaw(uri.toString())
    }

    /**
     * Pure JVM-safe URI parser so both Android runtime and unit tests share identical parsing logic.
     */
    fun parseRaw(uriString: String?): TvDeepLinkTarget? {
        if (uriString.isNullOrBlank()) return null
        val parsed = try {
            URI(uriString)
        } catch (_: Exception) {
            return null
        }

        if (!SCHEME.equals(parsed.scheme, ignoreCase = true) ||
            !HOST.equals(parsed.host, ignoreCase = true)
        ) {
            return null
        }

        val path = parsed.path?.trim('/')?.lowercase() ?: return null
        val query = parseQuery(parsed.rawQuery)

        return when (path) {
            "home" -> TvDeepLinkTarget.Home
            "movies" -> TvDeepLinkTarget.Movies
            "series" -> TvDeepLinkTarget.Series
            "continue_watching" -> TvDeepLinkTarget.ContinueWatching
            "detail" -> {
                val type = query["type"]?.takeIf { it.isNotBlank() } ?: "movie"
                val slug = query["slug"]?.takeIf { it.isNotBlank() } ?: return null
                TvDeepLinkTarget.Detail(contentType = type, slug = slug)
            }
            "play" -> {
                val id = query["id"]?.takeIf { it.isNotBlank() } ?: return null
                val type = query["type"]?.takeIf { it.isNotBlank() } ?: "movie"
                val title = query["title"]?.takeIf { it.isNotBlank() } ?: "Video"
                TvDeepLinkTarget.Play(
                    contentType = type,
                    contentId = id,
                    title = title,
                    poster = query["poster"]?.takeIf { it.isNotBlank() },
                    backdrop = query["backdrop"]?.takeIf { it.isNotBlank() },
                    slug = query["slug"]?.takeIf { it.isNotBlank() },
                    season = query["season"]?.toIntOrNull(),
                    episode = query["episode"]?.toIntOrNull()
                )
            }
            else -> null
        }
    }

    private fun parseQuery(rawQuery: String?): Map<String, String> {
        if (rawQuery.isNullOrBlank()) return emptyMap()
        val result = LinkedHashMap<String, String>()
        for (pair in rawQuery.split('&')) {
            if (pair.isBlank()) continue
            val idx = pair.indexOf('=')
            val key = if (idx >= 0) pair.substring(0, idx) else pair
            val value = if (idx >= 0) pair.substring(idx + 1) else ""
            val decodedKey = URLDecoder.decode(key, Charsets.UTF_8.name())
            val decodedValue = URLDecoder.decode(value, Charsets.UTF_8.name())
            result[decodedKey] = decodedValue
        }
        return result
    }
}
