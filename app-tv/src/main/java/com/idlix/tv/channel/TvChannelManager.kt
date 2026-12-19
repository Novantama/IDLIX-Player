package com.idlix.tv.channel

import android.annotation.SuppressLint
import android.content.ContentResolver
import android.content.ContentUris
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.net.Uri
import android.provider.BaseColumns
import android.util.Log
import androidx.core.content.ContextCompat
import androidx.tvprovider.media.tv.Channel
import androidx.tvprovider.media.tv.ChannelLogoUtils
import androidx.tvprovider.media.tv.PreviewProgram
import androidx.tvprovider.media.tv.TvContractCompat
import androidx.tvprovider.media.tv.WatchNextProgram
import com.idlix.data.model.MovieItem
import com.idlix.data.model.SeriesItem
import com.idlix.data.model.WatchHistoryItem
import com.idlix.tv.R
import kotlin.math.roundToInt

/**
 * Publishes Android TV Home Screen Preview Channels and Watch Next programs
 * to [TvContractCompat] so the Android TV launcher and third-party launchers
 * (such as Plume) can discover and launch IDLIX content.
 */
@SuppressLint("RestrictedApi")
object TvChannelManager {

    private const val TAG = "TvChannelManager"

    const val CHANNEL_TRENDING = "idlix_trending"
    const val CHANNEL_MOVIES = "idlix_popular_movies"
    const val CHANNEL_SERIES = "idlix_popular_series"

    private const val MAX_CHANNEL_PROGRAMS = 15
    private const val MAX_WATCH_NEXT_PROGRAMS = 10

    private val lock = Any()

    fun publishCatalogChannels(
        context: Context,
        trending: List<MovieItem>,
        popularMovies: List<MovieItem>,
        popularSeries: List<SeriesItem>
    ) = synchronized(lock) {
        val appCtx = context.applicationContext
        runSafely("publishCatalogChannels") {
            if (trending.isNotEmpty()) {
                val chId = ensureChannel(
                    context = appCtx,
                    internalProviderId = CHANNEL_TRENDING,
                    displayName = appCtx.getString(R.string.tv_channel_trending),
                    appLinkUri = TvDeepLink.homeUri(),
                    requestBrowsable = true
                )
                if (chId > 0L) {
                    syncMoviePrograms(appCtx, chId, trending.take(MAX_CHANNEL_PROGRAMS))
                }
            }

            if (popularMovies.isNotEmpty()) {
                val chId = ensureChannel(
                    context = appCtx,
                    internalProviderId = CHANNEL_MOVIES,
                    displayName = appCtx.getString(R.string.tv_channel_movies),
                    appLinkUri = TvDeepLink.moviesUri(),
                    requestBrowsable = false
                )
                if (chId > 0L) {
                    syncMoviePrograms(appCtx, chId, popularMovies.take(MAX_CHANNEL_PROGRAMS))
                }
            }

            if (popularSeries.isNotEmpty()) {
                val chId = ensureChannel(
                    context = appCtx,
                    internalProviderId = CHANNEL_SERIES,
                    displayName = appCtx.getString(R.string.tv_channel_series),
                    appLinkUri = TvDeepLink.seriesUri(),
                    requestBrowsable = false
                )
                if (chId > 0L) {
                    syncSeriesPrograms(appCtx, chId, popularSeries.take(MAX_CHANNEL_PROGRAMS))
                }
            }
        }
    }

    fun syncWatchNext(
        context: Context,
        unfinishedItems: List<WatchHistoryItem>
    ) = synchronized(lock) {
        val appCtx = context.applicationContext
        runSafely("syncWatchNext") {
            val resolver = appCtx.contentResolver
            val existing = queryWatchNextIdsByProvider(appCtx)
            val activeItems = unfinishedItems
                .filter { it.isUnfinished && it.resolvedThumbnail.isNotBlank() }
                .take(MAX_WATCH_NEXT_PROGRAMS)

            val activeProviderIds = HashSet<String>(activeItems.size)
            val logoUri = buildWatchNextLogoUri(appCtx)

            for (item in activeItems) {
                val providerId = "watch_next:${item.contentId}"
                activeProviderIds.add(providerId)

                val program = buildWatchNextProgram(item, providerId, logoUri)
                val existingId = existing[providerId]
                if (existingId != null) {
                    resolver.update(
                        TvContractCompat.buildWatchNextProgramUri(existingId),
                        program.toContentValues(),
                        null,
                        null
                    )
                } else {
                    resolver.insert(
                        TvContractCompat.WatchNextPrograms.CONTENT_URI,
                        program.toContentValues()
                    )
                }
            }

            for ((providerId, systemId) in existing) {
                if (providerId !in activeProviderIds) {
                    resolver.delete(TvContractCompat.buildWatchNextProgramUri(systemId), null, null)
                }
            }
        }
    }

    fun removeWatchNextProgramBySystemId(context: Context, watchNextProgramId: Long) = synchronized(lock) {
        if (watchNextProgramId <= 0L) return@synchronized
        val appCtx = context.applicationContext
        runSafely("removeWatchNextProgramBySystemId") {
            appCtx.contentResolver.delete(
                TvContractCompat.buildWatchNextProgramUri(watchNextProgramId),
                null,
                null
            )
        }
    }

    private fun ensureChannel(
        context: Context,
        internalProviderId: String,
        displayName: String,
        appLinkUri: Uri,
        requestBrowsable: Boolean
    ): Long {
        val resolver = context.contentResolver
        val existingId = findChannelId(context, internalProviderId)

        val channel = Channel.Builder()
            .setType(TvContractCompat.Channels.TYPE_PREVIEW)
            .setDisplayName(displayName)
            .setAppLinkIntentUri(appLinkUri)
            .setInternalProviderId(internalProviderId)
            .build()

        val channelId = if (existingId > 0L) {
            resolver.update(
                TvContractCompat.buildChannelUri(existingId),
                channel.toContentValues(),
                null,
                null
            )
            existingId
        } else {
            val insertedUri = resolver.insert(TvContractCompat.Channels.CONTENT_URI, channel.toContentValues())
                ?: return -1L
            val newId = ContentUris.parseId(insertedUri)
            if (requestBrowsable && newId > 0L) {
                runSafely("requestChannelBrowsable") {
                    TvContractCompat.requestChannelBrowsable(context, newId)
                }
            }
            newId
        }

        if (channelId > 0L) {
            loadChannelLogoBitmap(context)?.let { logo ->
                runSafely("storeChannelLogo") {
                    ChannelLogoUtils.storeChannelLogo(context, channelId, logo)
                }
            }
        }

        return channelId
    }

    private fun findChannelId(context: Context, internalProviderId: String): Long {
        val projection = arrayOf(
            BaseColumns._ID,
            TvContractCompat.Channels.COLUMN_INTERNAL_PROVIDER_ID
        )
        context.contentResolver.query(
            TvContractCompat.Channels.CONTENT_URI,
            projection,
            null,
            null,
            null
        )?.use { cursor ->
            val idIdx = cursor.getColumnIndex(BaseColumns._ID)
            val providerIdx = cursor.getColumnIndex(TvContractCompat.Channels.COLUMN_INTERNAL_PROVIDER_ID)
            if (idIdx < 0 || providerIdx < 0) return -1L
            while (cursor.moveToNext()) {
                if (cursor.getString(providerIdx) == internalProviderId) {
                    return cursor.getLong(idIdx)
                }
            }
        }
        return -1L
    }

    private fun syncMoviePrograms(context: Context, channelId: Long, movies: List<MovieItem>) {
        val resolver = context.contentResolver
        val existing = queryChannelProgramsByProvider(context, channelId)
        val activeIds = HashSet<String>(movies.size)
        val logoUri = buildWatchNextLogoUri(context)

        movies.forEachIndexed { index, item ->
            if (item.slug.isBlank()) return@forEachIndexed
            val posterUri = item.posterPath?.takeIf { it.isNotBlank() }?.let { "https://image.tmdb.org/t/p/w500$it" }
            val backdropUri = item.backdropPath?.takeIf { it.isNotBlank() }?.let { "https://image.tmdb.org/t/p/w780$it" }
            val primaryArt = posterUri ?: backdropUri ?: return@forEachIndexed
            val aspect = if (posterUri != null) {
                TvContractCompat.PreviewPrograms.ASPECT_RATIO_2_3
            } else {
                TvContractCompat.PreviewPrograms.ASPECT_RATIO_16_9
            }

            val providerId = "movie:${item.id.ifBlank { item.slug }}"
            activeIds.add(providerId)

            val year = item.releaseDate?.take(4)?.takeIf { it.length == 4 }
            val ratingDouble = item.voteAverage?.toDoubleOrNull()?.takeIf { it > 0.0 }
            val ratingLabel = ratingDouble?.let { "★ ${String.format("%.1f", it)}" }
            val description = listOfNotNull(
                item.quality?.takeIf { it.isNotBlank() },
                year,
                ratingLabel
            ).joinToString(" • ")

            val builder = PreviewProgram.Builder()
                .setChannelId(channelId)
                .setType(TvContractCompat.PreviewPrograms.TYPE_MOVIE)
                .setTitle(item.title)
                .setPosterArtUri(Uri.parse(primaryArt))
                .setPosterArtAspectRatio(aspect)
                .setLogoUri(logoUri)
                .setLogoContentDescription("IDLIX TV")
                .setIntentUri(TvDeepLink.detailUri("movie", item.slug))
                .setInternalProviderId(providerId)
                .setWeight(movies.size - index)

            if (description.isNotBlank()) builder.setDescription(description)
            if (backdropUri != null) builder.setThumbnailUri(Uri.parse(backdropUri))
            if (year != null) builder.setReleaseDate(year)
            if (ratingDouble != null) {
                val pct = (ratingDouble * 10.0).roundToInt().coerceIn(0, 100)
                builder.setReviewRatingStyle(TvContractCompat.PreviewPrograms.REVIEW_RATING_STYLE_PERCENTAGE)
                builder.setReviewRating("$pct%")
            }

            val program = builder.build()
            val existingId = existing[providerId]
            if (existingId != null) {
                resolver.update(
                    TvContractCompat.buildPreviewProgramUri(existingId),
                    program.toContentValues(),
                    null,
                    null
                )
            } else {
                resolver.insert(TvContractCompat.PreviewPrograms.CONTENT_URI, program.toContentValues())
            }
        }

        for ((providerId, systemId) in existing) {
            if (providerId !in activeIds) {
                resolver.delete(TvContractCompat.buildPreviewProgramUri(systemId), null, null)
            }
        }
    }

    private fun syncSeriesPrograms(context: Context, channelId: Long, seriesList: List<SeriesItem>) {
        val resolver = context.contentResolver
        val existing = queryChannelProgramsByProvider(context, channelId)
        val activeIds = HashSet<String>(seriesList.size)
        val logoUri = buildWatchNextLogoUri(context)

        seriesList.forEachIndexed { index, item ->
            if (item.slug.isBlank()) return@forEachIndexed
            val posterUri = item.posterPath?.takeIf { it.isNotBlank() }?.let { "https://image.tmdb.org/t/p/w500$it" }
            val backdropUri = item.backdropPath?.takeIf { it.isNotBlank() }?.let { "https://image.tmdb.org/t/p/w780$it" }
            val primaryArt = posterUri ?: backdropUri ?: return@forEachIndexed
            val aspect = if (posterUri != null) {
                TvContractCompat.PreviewPrograms.ASPECT_RATIO_2_3
            } else {
                TvContractCompat.PreviewPrograms.ASPECT_RATIO_16_9
            }

            val providerId = "series:${item.id.ifBlank { item.slug }}"
            activeIds.add(providerId)

            val year = item.firstAirDate?.take(4)?.takeIf { it.length == 4 }
            val ratingDouble = item.voteAverage?.toDoubleOrNull()?.takeIf { it > 0.0 }
            val ratingLabel = ratingDouble?.let { "★ ${String.format("%.1f", it)}" }
            val seasonsLabel = item.numberOfSeasons?.takeIf { it > 0 }?.let { "${it} Season" }
            val description = listOfNotNull(seasonsLabel, year, ratingLabel).joinToString(" • ")

            val builder = PreviewProgram.Builder()
                .setChannelId(channelId)
                .setType(TvContractCompat.PreviewPrograms.TYPE_TV_SERIES)
                .setTitle(item.title)
                .setPosterArtUri(Uri.parse(primaryArt))
                .setPosterArtAspectRatio(aspect)
                .setLogoUri(logoUri)
                .setLogoContentDescription("IDLIX TV")
                .setIntentUri(TvDeepLink.detailUri("tv_series", item.slug))
                .setInternalProviderId(providerId)
                .setWeight(seriesList.size - index)

            if (description.isNotBlank()) builder.setDescription(description)
            if (backdropUri != null) builder.setThumbnailUri(Uri.parse(backdropUri))
            if (year != null) builder.setReleaseDate(year)
            if (ratingDouble != null) {
                val pct = (ratingDouble * 10.0).roundToInt().coerceIn(0, 100)
                builder.setReviewRatingStyle(TvContractCompat.PreviewPrograms.REVIEW_RATING_STYLE_PERCENTAGE)
                builder.setReviewRating("$pct%")
            }

            val program = builder.build()
            val existingId = existing[providerId]
            if (existingId != null) {
                resolver.update(
                    TvContractCompat.buildPreviewProgramUri(existingId),
                    program.toContentValues(),
                    null,
                    null
                )
            } else {
                resolver.insert(TvContractCompat.PreviewPrograms.CONTENT_URI, program.toContentValues())
            }
        }

        for ((providerId, systemId) in existing) {
            if (providerId !in activeIds) {
                resolver.delete(TvContractCompat.buildPreviewProgramUri(systemId), null, null)
            }
        }
    }

    private fun queryChannelProgramsByProvider(context: Context, channelId: Long): Map<String, Long> {
        val result = LinkedHashMap<String, Long>()
        val projection = arrayOf(
            BaseColumns._ID,
            TvContractCompat.PreviewPrograms.COLUMN_CHANNEL_ID,
            TvContractCompat.PreviewPrograms.COLUMN_INTERNAL_PROVIDER_ID
        )
        context.contentResolver.query(
            TvContractCompat.buildPreviewProgramsUriForChannel(channelId),
            projection,
            null,
            null,
            null
        )?.use { cursor ->
            val idIdx = cursor.getColumnIndex(BaseColumns._ID)
            val providerIdx = cursor.getColumnIndex(TvContractCompat.PreviewPrograms.COLUMN_INTERNAL_PROVIDER_ID)
            if (idIdx < 0 || providerIdx < 0) return result
            while (cursor.moveToNext()) {
                val providerId = cursor.getString(providerIdx)
                if (!providerId.isNullOrBlank()) {
                    result[providerId] = cursor.getLong(idIdx)
                }
            }
        }
        return result
    }

    private fun queryWatchNextIdsByProvider(context: Context): Map<String, Long> {
        val result = LinkedHashMap<String, Long>()
        val projection = arrayOf(
            BaseColumns._ID,
            TvContractCompat.WatchNextPrograms.COLUMN_INTERNAL_PROVIDER_ID
        )
        context.contentResolver.query(
            TvContractCompat.WatchNextPrograms.CONTENT_URI,
            projection,
            null,
            null,
            null
        )?.use { cursor ->
            val idIdx = cursor.getColumnIndex(BaseColumns._ID)
            val providerIdx = cursor.getColumnIndex(TvContractCompat.WatchNextPrograms.COLUMN_INTERNAL_PROVIDER_ID)
            if (idIdx < 0 || providerIdx < 0) return result
            while (cursor.moveToNext()) {
                val providerId = cursor.getString(providerIdx)
                if (!providerId.isNullOrBlank()) {
                    result[providerId] = cursor.getLong(idIdx)
                }
            }
        }
        return result
    }

    private fun buildWatchNextLogoUri(context: Context): Uri {
        return Uri.parse(
            "${ContentResolver.SCHEME_ANDROID_RESOURCE}://${context.packageName}/${R.drawable.ic_idlix_watch_next_badge}"
        )
    }

    private fun buildWatchNextProgram(item: WatchHistoryItem, providerId: String, logoUri: Uri): WatchNextProgram {
        val isEpisode = item.contentType == "episode"
        val builder = WatchNextProgram.Builder()
            .setType(
                if (isEpisode) TvContractCompat.WatchNextPrograms.TYPE_TV_EPISODE
                else TvContractCompat.WatchNextPrograms.TYPE_MOVIE
            )
            .setWatchNextType(TvContractCompat.WatchNextPrograms.WATCH_NEXT_TYPE_CONTINUE)
            .setLastEngagementTimeUtcMillis(item.lastWatchedTime)
            .setTitle(item.title)
            .setPosterArtUri(Uri.parse(item.resolvedThumbnail))
            .setPosterArtAspectRatio(TvContractCompat.WatchNextPrograms.ASPECT_RATIO_16_9)
            .setLogoUri(logoUri)
            .setLogoContentDescription("IDLIX TV")
            .setIntentUri(TvDeepLink.playUri(item))
            .setInternalProviderId(providerId)

        if (item.positionMs > 0L) {
            builder.setLastPlaybackPositionMillis(item.positionMs.coerceAtMost(Int.MAX_VALUE.toLong()).toInt())
        }
        if (item.durationMs > 0L) {
            builder.setDurationMillis(item.durationMs.coerceAtMost(Int.MAX_VALUE.toLong()).toInt())
        }

        if (isEpisode) {
            item.seasonNumber?.let { builder.setSeasonNumber(it) }
            item.episodeNumber?.let { builder.setEpisodeNumber(it) }
            item.episodeTitle?.takeIf { it.isNotBlank() }?.let { builder.setEpisodeTitle(it) }
            val epDesc = buildString {
                if (item.seasonNumber != null && item.episodeNumber != null) {
                    append("S${item.seasonNumber} E${item.episodeNumber}")
                }
                if (!item.episodeTitle.isNullOrBlank()) {
                    if (isNotEmpty()) append(" • ")
                    append(item.episodeTitle)
                }
                if (item.remainingMinutes > 0L) {
                    if (isNotEmpty()) append(" • ")
                    append("${item.remainingMinutes} min left")
                }
            }
            if (epDesc.isNotBlank()) builder.setDescription(epDesc)
        } else if (item.remainingMinutes > 0L) {
            builder.setDescription("${item.remainingMinutes} min left")
        }

        return builder.build()
    }

    private fun loadChannelLogoBitmap(context: Context): Bitmap? {
        val drawable = ContextCompat.getDrawable(context, R.drawable.idlix_logo)
            ?: ContextCompat.getDrawable(context, R.mipmap.ic_launcher)
            ?: return null

        val size = 160
        val intrinsicW = drawable.intrinsicWidth.takeIf { it > 0 } ?: size
        val intrinsicH = drawable.intrinsicHeight.takeIf { it > 0 } ?: size
        val padding = 16
        val avail = size - padding * 2
        val scale = minOf(avail.toFloat() / intrinsicW, avail.toFloat() / intrinsicH)
        val drawW = (intrinsicW * scale).roundToInt().coerceAtLeast(1)
        val drawH = (intrinsicH * scale).roundToInt().coerceAtLeast(1)
        val left = (size - drawW) / 2
        val top = (size - drawH) / 2

        return Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888).also { bitmap ->
            val canvas = Canvas(bitmap)
            canvas.drawColor(Color.parseColor("#141414"))
            drawable.setBounds(left, top, left + drawW, top + drawH)
            drawable.draw(canvas)
        }
    }

    private inline fun runSafely(action: String, block: () -> Unit) {
        try {
            block()
        } catch (e: SecurityException) {
            Log.w(TAG, "$action skipped (TvProvider permission/device restriction): ${e.message}")
        } catch (e: IllegalArgumentException) {
            Log.w(TAG, "$action skipped (TvProvider unavailable on device): ${e.message}")
        } catch (e: UnsupportedOperationException) {
            Log.w(TAG, "$action skipped (TvProvider unsupported): ${e.message}")
        } catch (e: Exception) {
            Log.e(TAG, "$action failed: ${e.message}", e)
        }
    }
}
