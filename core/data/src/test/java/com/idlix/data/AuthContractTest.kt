package com.idlix.data

import com.idlix.data.api.IdlixApiService
import com.idlix.data.local.AuthSessionStore
import com.idlix.data.local.PersistentCookieJar
import com.idlix.data.model.AuthLoginResult
import com.idlix.data.model.AuthMeResponse
import com.idlix.data.model.AuthSessionClient
import com.idlix.data.model.AuthSessionItem
import com.idlix.data.model.AuthSessionsResponse
import com.idlix.data.model.ClaimRequest
import com.idlix.data.model.ClaimResponse
import com.idlix.data.model.EpisodeResponse
import com.idlix.data.model.GenreListResponse
import com.idlix.data.model.HomepageResponse
import com.idlix.data.model.IdlixUser
import com.idlix.data.model.LoginRequest
import com.idlix.data.model.LogoutRequest
import com.idlix.data.model.MovieDetail
import com.idlix.data.model.MovieListResponse
import com.idlix.data.model.NotificationsListResponse
import com.idlix.data.model.PlayInfoResponse
import com.idlix.data.model.RefreshClaimRequest
import com.idlix.data.model.ResolvedPlayback
import com.idlix.data.model.RevokeSessionRequest
import com.idlix.data.model.SearchResponse
import com.idlix.data.model.SelectViewingProfileRequest
import com.idlix.data.model.SeriesDetail
import com.idlix.data.model.SeriesListResponse
import com.idlix.data.model.TrendingRanksResponse
import com.idlix.data.model.UserPlan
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
import com.idlix.data.repository.AuthRepository
import kotlinx.coroutines.runBlocking
import okhttp3.Cookie
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Request
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import retrofit2.Response

private class FakeAuthApi(
    var loginHandler: (LoginRequest, String) -> Response<AuthMeResponse> = { _, _ ->
        Response.success(
            AuthMeResponse(
                user = IdlixUser(
                    id = "u-1",
                    username = "tester",
                    email = "tester@example.com",
                    isPremium = true,
                    plan = UserPlan(id = "p-1", name = "VIP", type = "vip", quality = "1080p")
                )
            )
        )
    },
    var meHandler: () -> Response<AuthMeResponse> = { Response.success(AuthMeResponse(null)) },
    var logoutHandler: (LogoutRequest) -> Response<Unit> = { Response.success(Unit) },
    var sessionsHandler: () -> Response<AuthSessionsResponse> = {
        Response.success(AuthSessionsResponse())
    },
    var revokeHandler: (RevokeSessionRequest) -> Response<Unit> = { Response.success(Unit) },
    var logoutOthersHandler: () -> Response<Unit> = { Response.success(Unit) }
) : IdlixApiService {
    override suspend fun getMovies(page: Int, limit: Int, sort: String?, genre: String?) = MovieListResponse()
    override suspend fun getSeries(page: Int, limit: Int, sort: String?, genre: String?) = SeriesListResponse()
    override suspend fun getMovieDetail(slug: String) = MovieDetail()
    override suspend fun getSeriesDetail(slug: String) = SeriesDetail()
    override suspend fun getEpisodeDetail(slug: String, season: Int, episode: Int) = EpisodeResponse()
    override suspend fun getGenres() = GenreListResponse()
    override suspend fun search(query: String) = SearchResponse()
    override suspend fun getMoviePlayInfo(movieId: String): Response<PlayInfoResponse> = Response.success(PlayInfoResponse())
    override suspend fun getEpisodePlayInfo(episodeId: String): Response<PlayInfoResponse> = Response.success(PlayInfoResponse())
    override suspend fun claimSession(url: String, request: ClaimRequest, origin: String, referer: String): Response<ClaimResponse> = Response.success(ClaimResponse())
    override suspend fun resolvePlayback(contentType: String, contentId: String, contentTitle: String?) = ResolvedPlayback()
    override suspend fun login(request: LoginRequest, fingerprint: String) = loginHandler(request, fingerprint)
    override suspend fun getMe() = meHandler()
    override suspend fun refreshSession(bootstrap: Int) = meHandler()
    override suspend fun logout(request: LogoutRequest) = logoutHandler(request)
    override suspend fun getSessions() = sessionsHandler()
    override suspend fun revokeSession(request: RevokeSessionRequest) = revokeHandler(request)
    override suspend fun logoutOtherSessions() = logoutOthersHandler()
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

class AuthContractTest {

    @After
    fun tearDown() {
        AuthSessionStore.setGuest()
    }

    @Test
    fun loginSuccessPopulatesAuthSessionAndPlanLabel() = runBlocking {
        var sessionChangedCount = 0
        val api = FakeAuthApi()
        val repo = AuthRepository(
            idlixApiProvider = { api },
            fingerprintProvider = { "fp-123" },
            cookieJar = PersistentCookieJar(),
            baseUrlProvider = { "https://z4.idlixku.com/" },
            onSessionChanged = { sessionChangedCount++ }
        )

        val res = repo.login("tester@example.com", "secret")
        assertTrue(res is AuthLoginResult.Success)
        val user = (res as AuthLoginResult.Success).user
        assertTrue(user.isSubscriberOrPremium)
        assertEquals("VIP • 1080p", user.planDisplayLabel)
        assertEquals(1, sessionChangedCount)
        assertTrue(AuthSessionStore.isAuthenticated())
    }

    @Test
    fun loginReturnsDeviceLimitReachedOn409() = runBlocking {
        val errorJson = """{"code":"AUTH_DEVICE_LIMIT_REACHED","error":"Device limit reached","limit":2,"currentCount":2}"""
        val api = FakeAuthApi(
            loginHandler = { _, _ ->
                Response.error(409, errorJson.toResponseBody("application/json".toMediaType()))
            }
        )
        val repo = AuthRepository(
            idlixApiProvider = { api },
            fingerprintProvider = { "fp-123" },
            cookieJar = PersistentCookieJar(),
            baseUrlProvider = { "https://z4.idlixku.com/" }
        )

        val res = repo.login("tester@example.com", "secret")
        assertTrue(res is AuthLoginResult.DeviceLimitReached)
        val limit = res as AuthLoginResult.DeviceLimitReached
        assertEquals(2, limit.limit)
        assertEquals(2, limit.currentCount)
    }

    @Test
    fun getSessionsFiltersActiveAndFormatsDisplayLabel() = runBlocking {
        val api = FakeAuthApi(
            sessionsHandler = {
                Response.success(
                    AuthSessionsResponse(
                        sessions = listOf(
                            AuthSessionItem(
                                sessionHandle = "s1",
                                status = "active",
                                isCurrent = true,
                                client = AuthSessionClient(surface = "tv", os = "Android", appVersion = "1.0.15")
                            ),
                            AuthSessionItem(
                                sessionHandle = "s2",
                                status = "revoked"
                            )
                        )
                    )
                )
            }
        )
        val repo = AuthRepository(
            idlixApiProvider = { api },
            fingerprintProvider = { "fp-123" },
            cookieJar = PersistentCookieJar(),
            baseUrlProvider = { "https://z4.idlixku.com/" }
        )

        val res = repo.getSessions()
        assertTrue(res.isSuccess)
        val active = res.getOrThrow()
        assertEquals(1, active.size)
        assertEquals("Tv • Android • v1.0.15", active[0].displayLabel)
    }

    @Test
    fun persistentCookieJarPreservesDidAndClearsAuthCookies() {
        val jar = PersistentCookieJar()
        val url = "https://z4.idlixku.com/api/auth/me".toHttpUrl()
        jar.saveFromResponse(
            url,
            listOf(
                Cookie.Builder().hostOnlyDomain("z4.idlixku.com").path("/").name("did").value("abc123").secure().build(),
                Cookie.Builder().hostOnlyDomain("z4.idlixku.com").path("/").name("session").value("tok999").secure().build()
            )
        )
        assertTrue(jar.hasAuthCookies(url))
        jar.clearAuthCookies()
        assertFalse(jar.hasAuthCookies(url))
        val remaining = jar.loadForRequest(url)
        assertEquals(1, remaining.size)
        assertEquals("did", remaining[0].name)
    }

    @Test
    fun redirectMigrationNeverOverwritesLocalLanBackendUrl() = runBlocking {
        var migratedTo: String? = null
        val lanUrl = "http://192.168.1.100:5376/"
        val rawOkHttpResp = okhttp3.Response.Builder()
            .request(Request.Builder().url("https://z4.idlixku.com/api/auth/login").build())
            .protocol(okhttp3.Protocol.HTTP_1_1)
            .code(404)
            .message("Not Found")
            .build()
        val api = FakeAuthApi(
            loginHandler = { _, _ ->
                Response.error("{}".toResponseBody("application/json".toMediaType()), rawOkHttpResp)
            }
        )
        val repo = AuthRepository(
            idlixApiProvider = { api },
            fingerprintProvider = { "fp-123" },
            cookieJar = PersistentCookieJar(),
            baseUrlProvider = { lanUrl },
            onBaseUrlResolved = { migratedTo = it }
        )

        val res = repo.login("u", "p")
        assertTrue(res is AuthLoginResult.Error)
        assertEquals(null, migratedTo)
    }
}
