package com.idlix.data

import com.idlix.data.api.IdlixApiService
import com.idlix.data.api.MajorplayApiService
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
import com.idlix.data.model.PlaybackVerification
import com.idlix.data.model.PlaybackVerificationChallenge
import com.idlix.data.model.RedeemRequest
import com.idlix.data.model.RedeemResponse
import com.idlix.data.model.RefreshClaimRequest
import com.idlix.data.model.ResolvedPlayback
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
import kotlinx.coroutines.runBlocking
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Request
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import retrofit2.Response

private class FakePlaybackApi(
    private val playInfoResponse: Response<PlayInfoResponse>,
    private val claimHandler: (ClaimRequest) -> Response<ClaimResponse>
) : IdlixApiService {
    var capturedClaimUrl: String? = null
    var capturedVerificationToken: String? = null

    override suspend fun getMovies(page: Int, limit: Int, sort: String?, genre: String?) = MovieListResponse()
    override suspend fun getSeries(page: Int, limit: Int, sort: String?, genre: String?) = SeriesListResponse()
    override suspend fun getMovieDetail(slug: String) = MovieDetail()
    override suspend fun getSeriesDetail(slug: String) = SeriesDetail()
    override suspend fun getEpisodeDetail(slug: String, season: Int, episode: Int) = EpisodeResponse()
    override suspend fun getGenres() = GenreListResponse()
    override suspend fun search(query: String) = SearchResponse()
    override suspend fun getMoviePlayInfo(movieId: String) = playInfoResponse
    override suspend fun getEpisodePlayInfo(episodeId: String) = playInfoResponse
    override suspend fun claimSession(url: String, request: ClaimRequest, origin: String, referer: String): Response<ClaimResponse> {
        capturedClaimUrl = url
        capturedVerificationToken = request.verificationToken
        return claimHandler(request)
    }
    override suspend fun resolvePlayback(contentType: String, contentId: String, contentTitle: String?) =
        throw IllegalStateException("skip one-shot")
    override suspend fun login(request: LoginRequest, fingerprint: String): Response<AuthMeResponse> = Response.success(AuthMeResponse())
    override suspend fun getMe(): Response<AuthMeResponse> = Response.success(AuthMeResponse())
    override suspend fun refreshSession(bootstrap: Int): Response<AuthMeResponse> = Response.success(AuthMeResponse())
    override suspend fun logout(request: LogoutRequest): Response<Unit> = Response.success(Unit)
    override suspend fun getSessions(): Response<AuthSessionsResponse> = Response.success(AuthSessionsResponse())
    override suspend fun revokeSession(request: RevokeSessionRequest): Response<Unit> = Response.success(Unit)
    override suspend fun logoutOtherSessions(): Response<Unit> = Response.success(Unit)
    override suspend fun getWatchProgress(): Response<WatchProgressListResponse> = Response.success(WatchProgressListResponse())
    override suspend fun getItemWatchProgress(contentType: String, contentId: String): Response<WatchProgressSingleResponse> = Response.success(WatchProgressSingleResponse())
    override suspend fun updateWatchProgress(request: WatchProgressUpdateRequest): Response<WatchProgressUpdateResponse> = Response.success(WatchProgressUpdateResponse())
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

private class FakeMajorplayApi : MajorplayApiService {
    override suspend fun redeemPlay(url: String, referer: String, origin: String, request: RedeemRequest): RedeemResponse {
        return RedeemResponse(url = "https://cdn.example.com/master.m3u8", code = "ok")
    }
}

class Z3PlaybackContractTest {

    @Test
    fun buildRedeemCandidateUrlsNormalizesRelativePathsAndFallbacks() {
        val repo = IdlixRepository(
            idlixApi = FakePlaybackApi(Response.success(PlayInfoResponse())) { Response.success(ClaimResponse()) },
            majorplayApi = FakeMajorplayApi()
        )
        val candidates = repo.buildRedeemCandidateUrls("/watch/session/redeem", "https://z4.idlixku.com/")
        assertEquals("https://z4.idlixku.com/api/watch/session/redeem", candidates[0])
        assertTrue(candidates.contains("https://e2e.majorplay.net/api/play"))
    }

    @Test
    fun turnstileVerificationChallengeIsInvokedAndTokenForwarded() = runBlocking {
        IdlixRepository.clearPlaybackCache()
        val rawOk = okhttp3.Response.Builder()
            .request(Request.Builder().url("https://z4.idlixku.com/api/watch/play-info/movie/m-1").build())
            .protocol(okhttp3.Protocol.HTTP_1_1)
            .code(200)
            .message("OK")
            .build()
        val playInfo = PlayInfoResponse(
            kind = "gate",
            gateToken = "part0.part1.part2",
            serverNow = 1000L,
            unlockAt = 1000L,
            verification = PlaybackVerification(siteKey = "0xTESTKEY", action = "play")
        )
        val api = FakePlaybackApi(Response.success(playInfo, rawOk)) { req ->
            Response.success(
                ClaimResponse(
                    kind = "pentos",
                    claim = "claim-jwt",
                    redeemUrl = "/api/watch/session/redeem",
                    title = "Verified Movie",
                    viewerTier = "member",
                    maxHeight = 1080
                )
            )
        }
        val repo = IdlixRepository(idlixApi = api, majorplayApi = FakeMajorplayApi())
        var receivedChallenge: PlaybackVerificationChallenge? = null

        val res = repo.resolveStream(
            contentType = "movie",
            contentId = "m-1",
            contentTitle = "Verified Movie",
            onVerificationRequired = { challenge ->
                receivedChallenge = challenge
                "turnstile-token-xyz"
            }
        )

        assertTrue(res.isSuccess)
        assertEquals("0xTESTKEY", receivedChallenge?.siteKey)
        assertEquals("turnstile-token-xyz", api.capturedVerificationToken)
        assertEquals("https://z4.idlixku.com/api/watch/session/claim", api.capturedClaimUrl)
        assertEquals(1080, res.getOrThrow().maxHeight)
        assertEquals("member", res.getOrThrow().viewerTier)
    }

    @Test
    fun playbackTitleLimitErrorIsFormattedInIndonesian() = runBlocking {
        IdlixRepository.clearPlaybackCache()
        val rawOk = okhttp3.Response.Builder()
            .request(Request.Builder().url("https://z4.idlixku.com/api/watch/play-info/movie/m-2").build())
            .protocol(okhttp3.Protocol.HTTP_1_1)
            .code(200)
            .message("OK")
            .build()
        val playInfo = PlayInfoResponse(
            kind = "gate",
            gateToken = "part0.part1.part2",
            serverNow = 1000L,
            unlockAt = 1000L
        )
        val limitJson = """{"code":"PLAYBACK_TITLE_LIMIT","scope":"guest","retryAfter":45}"""
        val api = FakePlaybackApi(Response.success(playInfo, rawOk)) {
            Response.error(429, limitJson.toResponseBody("application/json".toMediaType()))
        }
        val repo = IdlixRepository(idlixApi = api, majorplayApi = FakeMajorplayApi())
        val res = repo.resolveStream("movie", "m-2", "Limited Movie")
        assertTrue(res.isFailure)
        val msg = res.exceptionOrNull()?.message.orEmpty()
        assertTrue("Expected Indonesian guest limit message, got: $msg", msg.contains("tamu") && msg.contains("45"))
    }
}
