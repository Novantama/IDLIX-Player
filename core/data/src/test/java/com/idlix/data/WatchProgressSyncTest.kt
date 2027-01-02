package com.idlix.data

import com.idlix.data.api.IdlixApiService
import com.idlix.data.api.MajorplayApiService
import com.idlix.data.local.WatchHistoryStore
import com.idlix.data.model.AuthMeResponse
import com.idlix.data.model.AuthSessionsResponse
import com.idlix.data.model.ClaimRequest
import com.idlix.data.model.ClaimResponse
import com.idlix.data.model.EpisodeResponse
import com.idlix.data.model.GenreListResponse
import com.idlix.data.model.HomepageResponse
import com.idlix.data.model.LoginRequest
import com.idlix.data.model.LogoutRequest
import com.idlix.data.model.MovieDetail
import com.idlix.data.model.MovieListResponse
import com.idlix.data.model.NotificationsListResponse
import com.idlix.data.model.PlayInfoResponse
import com.idlix.data.model.RedeemRequest
import com.idlix.data.model.RedeemResponse
import com.idlix.data.model.RefreshClaimRequest
import com.idlix.data.model.RemoteWatchProgressItem
import com.idlix.data.model.RemoteWatchProgressSeason
import com.idlix.data.model.RemoteWatchProgressSeries
import com.idlix.data.model.RevokeSessionRequest
import com.idlix.data.model.SearchResponse
import com.idlix.data.model.SelectViewingProfileRequest
import com.idlix.data.model.SeriesDetail
import com.idlix.data.model.SeriesListResponse
import com.idlix.data.model.TrendingRanksResponse
import com.idlix.data.model.UserSignalsResponse
import com.idlix.data.model.ViewingProfilesResponse
import com.idlix.data.model.WatchProgressListResponse
import com.idlix.data.model.WatchProgressSingleResponse
import com.idlix.data.model.WatchProgressUpdateRequest
import com.idlix.data.model.WatchProgressUpdateResponse
import com.idlix.data.model.WatchRecommendationsResponse
import com.idlix.data.model.WatchlistMutationRequest
import com.idlix.data.model.WatchlistMutationResponse
import com.idlix.data.model.WatchlistPageResponse
import com.idlix.data.repository.IdlixRepository
import com.idlix.data.repository.WatchProgressSyncRepository
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import okhttp3.Request
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import retrofit2.Response

private class FakeWatchProgressApi(
    var listHandler: () -> Response<WatchProgressListResponse> = { Response.success(WatchProgressListResponse()) },
    var itemHandler: (String, String) -> Response<WatchProgressSingleResponse> = { _, _ ->
        Response.success(WatchProgressSingleResponse())
    },
    var updateHandler: (WatchProgressUpdateRequest) -> Response<WatchProgressUpdateResponse> = { req ->
        Response.success(
            WatchProgressUpdateResponse(
                progress = req.progress.toLong(),
                duration = req.duration.toLong(),
                completed = false,
                playbackSessionId = req.playbackSessionId,
                sequence = req.sequence
            )
        )
    },
    var claimHandler: () -> Response<ClaimResponse> = { Response.success(ClaimResponse()) },
    var playInfoHandler: () -> Response<PlayInfoResponse> = { Response.success(PlayInfoResponse()) }
) : IdlixApiService {
    val sentUpdates = mutableListOf<WatchProgressUpdateRequest>()

    override suspend fun getMovies(page: Int, limit: Int, sort: String?, genre: String?) = MovieListResponse()
    override suspend fun getSeries(page: Int, limit: Int, sort: String?, genre: String?) = SeriesListResponse()
    override suspend fun getMovieDetail(slug: String) = MovieDetail()
    override suspend fun getSeriesDetail(slug: String) = SeriesDetail()
    override suspend fun getEpisodeDetail(slug: String, season: Int, episode: Int) = EpisodeResponse()
    override suspend fun getGenres() = GenreListResponse()
    override suspend fun search(query: String) = SearchResponse()
    override suspend fun getMoviePlayInfo(movieId: String) = playInfoHandler()
    override suspend fun getEpisodePlayInfo(episodeId: String) = playInfoHandler()
    override suspend fun claimSession(url: String, request: ClaimRequest, origin: String, referer: String) = claimHandler()
    override suspend fun resolvePlayback(contentType: String, contentId: String, contentTitle: String?) =
        throw IllegalStateException("skip one-shot")
    override suspend fun login(request: LoginRequest, fingerprint: String): Response<AuthMeResponse> = Response.success(AuthMeResponse())
    override suspend fun getMe(): Response<AuthMeResponse> = Response.success(AuthMeResponse())
    override suspend fun refreshSession(bootstrap: Int): Response<AuthMeResponse> = Response.success(AuthMeResponse())
    override suspend fun logout(request: LogoutRequest): Response<Unit> = Response.success(Unit)
    override suspend fun getSessions(): Response<AuthSessionsResponse> = Response.success(AuthSessionsResponse())
    override suspend fun revokeSession(request: RevokeSessionRequest): Response<Unit> = Response.success(Unit)
    override suspend fun logoutOtherSessions(): Response<Unit> = Response.success(Unit)
    override suspend fun getWatchProgress(): Response<WatchProgressListResponse> = listHandler()
    override suspend fun getItemWatchProgress(contentType: String, contentId: String): Response<WatchProgressSingleResponse> =
        itemHandler(contentType, contentId)
    override suspend fun updateWatchProgress(request: WatchProgressUpdateRequest): Response<WatchProgressUpdateResponse> {
        sentUpdates.add(request)
        return updateHandler(request)
    }
    override suspend fun dismissWatchProgress(contentType: String, contentId: String): Response<Unit> = Response.success(Unit)
    override suspend fun clearWatchHistory(): Response<Unit> = Response.success(Unit)
    override suspend fun refreshClaim(url: String, request: RefreshClaimRequest, origin: String, referer: String): Response<ClaimResponse> = Response.success(ClaimResponse())
    override suspend fun getWatchRecommendations(): Response<WatchRecommendationsResponse> = Response.success(WatchRecommendationsResponse())
    override suspend fun getUserWatchlist(username: String, page: Int, limit: Int): Response<WatchlistPageResponse> = Response.success(WatchlistPageResponse())
    override suspend fun addToWatchlist(request: WatchlistMutationRequest): Response<WatchlistMutationResponse> = Response.success(WatchlistMutationResponse(inWatchlist = true))
    override suspend fun removeFromWatchlist(request: WatchlistMutationRequest): Response<WatchlistMutationResponse> = Response.success(WatchlistMutationResponse(inWatchlist = false))
    override suspend fun getHomepage(view: String): Response<HomepageResponse> = Response.success(HomepageResponse())
    override suspend fun getTrendingRanks(): Response<TrendingRanksResponse> = Response.success(TrendingRanksResponse())
    override suspend fun getViewingProfiles(): Response<ViewingProfilesResponse> = Response.success(ViewingProfilesResponse())
    override suspend fun selectViewingProfile(request: SelectViewingProfileRequest): Response<Unit> = Response.success(Unit)
    override suspend fun getUserSignals(): Response<UserSignalsResponse> = Response.success(UserSignalsResponse())
    override suspend fun getNotifications(limit: Int, filter: String): Response<NotificationsListResponse> = Response.success(NotificationsListResponse())
    override suspend fun markNotificationRead(id: String): Response<Unit> = Response.success(Unit)
    override suspend fun markAllNotificationsRead(): Response<Unit> = Response.success(Unit)
    override suspend fun dismissNotification(id: String): Response<Unit> = Response.success(Unit)
}

private class FakeProgressMajorplayApi : MajorplayApiService {
    override suspend fun redeemPlay(url: String, referer: String, origin: String, request: RedeemRequest): RedeemResponse {
        return RedeemResponse(url = "https://cdn.example.com/master.m3u8", code = "ok")
    }
}

class WatchProgressSyncTest {

    @Test
    fun movieRemoteItemNormalizesRelativeBackdropAndSecondsToMs() {
        val remote = RemoteWatchProgressItem(
            id = "03e9f9f7-caa0-4fdd-8fbe-410fe16b5c74",
            title = "Avengers: Doomsday",
            slug = "avengers-doomsday-2026",
            posterPath = "https://image.tmdb.org/t/p/original/poster.jpg",
            backdropPath = "/9N21RJNwDuYJP5M0Of3mN4xG3IA.jpg",
            contentType = "movie",
            progress = 6150,
            duration = 8977
        )

        val item = remote.toWatchHistoryItem(orderIndex = 0, baseTimestampMs = 100_000L)
        assertEquals("movie", item.contentType)
        assertEquals("Avengers: Doomsday", item.title)
        assertEquals("avengers-doomsday-2026", item.slug)
        assertEquals("https://image.tmdb.org/t/p/original/poster.jpg", item.posterUrl)
        assertEquals("https://image.tmdb.org/t/p/w780/9N21RJNwDuYJP5M0Of3mN4xG3IA.jpg", item.backdropUrl)
        assertEquals(6_150_000L, item.positionMs)
        assertEquals(8_977_000L, item.durationMs)
        assertTrue(item.syncedToAccount)
        assertTrue(item.isUnfinished)
    }

    @Test
    fun episodeRemoteItemFormatsSeriesTitleSlugAndSeasonEpisode() {
        val remote = RemoteWatchProgressItem(
            id = "11111111-2222-4333-8444-555555555555",
            title = "Pilot",
            contentType = "episode",
            progress = 900,
            duration = 2700,
            episodeNumber = 2,
            stillPath = "/ep-still.jpg",
            season = RemoteWatchProgressSeason(seasonNumber = 1),
            series = RemoteWatchProgressSeries(
                id = "s-1",
                title = "The Show",
                slug = "the-show-2026",
                posterPath = "/series-poster.jpg",
                backdropPath = "/series-bg.jpg"
            )
        )

        val item = remote.toWatchHistoryItem(orderIndex = 1, baseTimestampMs = 100_000L)
        assertEquals("episode", item.contentType)
        assertEquals("The Show - S1E2: Pilot", item.title)
        assertEquals("the-show-2026", item.slug)
        assertEquals(1, item.seasonNumber)
        assertEquals(2, item.episodeNumber)
        assertEquals("Pilot", item.episodeTitle)
        assertEquals("https://image.tmdb.org/t/p/w342/series-poster.jpg", item.posterUrl)
        assertEquals("https://image.tmdb.org/t/p/w780/ep-still.jpg", item.backdropUrl)
        assertEquals(99_000L, item.lastWatchedTime)
    }

    @Test
    fun fetchResumePositionMsHandlesServerStateAndFallback() = runBlocking {
        val contentId = "03e9f9f7-caa0-4fdd-8fbe-410fe16b5c74"
        val api = FakeWatchProgressApi(
            itemHandler = { _, _ ->
                Response.success(WatchProgressSingleResponse(progress = 6150, duration = 8977, completed = false, nearEnd = false))
            }
        )
        val repo = WatchProgressSyncRepository(
            idlixApiProvider = { api },
            isAuthenticatedProvider = { true }
        )

        assertEquals(6_150_000L, repo.fetchResumePositionMs("movie", contentId, localFallbackMs = 1_000L))

        api.itemHandler = { _, _ ->
            Response.success(WatchProgressSingleResponse(progress = 8900, duration = 8977, completed = true, nearEnd = true))
        }
        assertEquals(0L, repo.fetchResumePositionMs("movie", contentId, localFallbackMs = 12_000L))

        val guestRepo = WatchProgressSyncRepository(
            idlixApiProvider = { api },
            isAuthenticatedProvider = { false }
        )
        assertEquals(12_000L, guestRepo.fetchResumePositionMs("movie", contentId, localFallbackMs = 12_000L))
    }

    @Test
    fun resolveStreamForwardsProgressAndRenewalTokens() = runBlocking {
        IdlixRepository.clearPlaybackCache()
        val rawOk = okhttp3.Response.Builder()
            .request(Request.Builder().url("https://z4.idlixku.com/api/watch/play-info/movie/m-tok").build())
            .protocol(okhttp3.Protocol.HTTP_1_1)
            .code(200)
            .message("OK")
            .build()
        val api = FakeWatchProgressApi(
            playInfoHandler = {
                Response.success(
                    PlayInfoResponse(kind = "gate", gateToken = "p0.p1.p2", serverNow = 1000L, unlockAt = 1000L),
                    rawOk
                )
            },
            claimHandler = {
                Response.success(
                    ClaimResponse(
                        kind = "pentos",
                        claim = "claim-jwt",
                        redeemUrl = "/api/watch/session/redeem",
                        title = "Token Movie",
                        renewalToken = "renew-abc",
                        progressToken = "x".repeat(120),
                        playbackSessionId = "aaaaaaaa-bbbb-4ccc-8ddd-eeeeeeeeeeee"
                    )
                )
            }
        )

        val repo = IdlixRepository(idlixApi = api, majorplayApi = FakeProgressMajorplayApi())
        val resolved = repo.resolveStream("movie", "m-tok", "Token Movie").getOrThrow()
        assertEquals("renew-abc", resolved.renewalToken)
        assertEquals(120, resolved.progressToken.length)
        assertEquals("aaaaaaaa-bbbb-4ccc-8ddd-eeeeeeeeeeee", resolved.playbackSessionId)
    }

    @Test
    fun uuidAndContentTypeValidationMatchesUpstreamContract() {
        assertTrue(WatchProgressSyncRepository.isValidContentType("movie"))
        assertTrue(WatchProgressSyncRepository.isValidContentType("episode"))
        assertFalse(WatchProgressSyncRepository.isValidContentType("tv_series"))

        assertTrue(WatchProgressSyncRepository.isUuid("03e9f9f7-caa0-4fdd-8fbe-410fe16b5c74"))
        assertFalse(WatchProgressSyncRepository.isUuid("not-a-uuid"))
    }
}
