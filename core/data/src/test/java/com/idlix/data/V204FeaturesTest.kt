package com.idlix.data

import com.idlix.data.api.IdlixApiService
import com.idlix.data.api.MajorplayApiService
import com.idlix.data.model.AccountNotificationItem
import com.idlix.data.model.AuthMeResponse
import com.idlix.data.model.AuthSessionsResponse
import com.idlix.data.model.ClaimRequest
import com.idlix.data.model.ClaimResponse
import com.idlix.data.model.EpisodeResponse
import com.idlix.data.model.GenreListResponse
import com.idlix.data.model.HomepageEpisodeSeason
import com.idlix.data.model.HomepageEpisodeSeries
import com.idlix.data.model.HomepageFeaturedContent
import com.idlix.data.model.HomepageResponse
import com.idlix.data.model.HomepageSectionItem
import com.idlix.data.model.LoginRequest
import com.idlix.data.model.LogoutRequest
import com.idlix.data.model.MovieDetail
import com.idlix.data.model.MovieListResponse
import com.idlix.data.model.NotificationsListResponse
import com.idlix.data.model.PlayInfoResponse
import com.idlix.data.model.RecommendationItem
import com.idlix.data.model.RedeemRequest
import com.idlix.data.model.RedeemResponse
import com.idlix.data.model.RefreshClaimRequest
import com.idlix.data.model.RemoteWatchlistEntry
import com.idlix.data.model.RemoteWatchlistNested
import com.idlix.data.model.ResolvedPlayback
import com.idlix.data.model.RevokeSessionRequest
import com.idlix.data.model.SearchResponse
import com.idlix.data.model.SelectViewingProfileRequest
import com.idlix.data.model.SeriesDetail
import com.idlix.data.model.SeriesListResponse
import com.idlix.data.model.TrendingRankEntry
import com.idlix.data.model.TrendingRanksResponse
import com.idlix.data.model.UserSignalsResponse
import com.idlix.data.model.ViewingProfile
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
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import retrofit2.Response

private class FakeV204Api(
    var refreshHandler: (String, RefreshClaimRequest) -> Response<ClaimResponse> = { _, req ->
        Response.success(
            ClaimResponse(
                kind = "pentos",
                claim = "fresh-claim",
                redeemUrl = "/api/watch/session/redeem",
                renewalToken = "new-renewal-${req.renewalToken}",
                progressToken = "p".repeat(100),
                playbackSessionId = "11111111-2222-4333-8444-555555555555",
                claimExpiresAt = 999_999L
            )
        )
    },
    var recsHandler: () -> Response<WatchRecommendationsResponse> = {
        Response.success(
            WatchRecommendationsResponse(
                items = listOf(
                    RecommendationItem(id = "m-1", contentType = "movie", title = "Endgame", slug = "avengers-endgame-2019", posterPath = "/p.jpg"),
                    RecommendationItem(id = "s-1", contentType = "tv_series", title = "Loki", slug = "loki-2021", posterPath = "/l.jpg")
                )
            )
        )
    }
) : IdlixApiService {
    var lastRefreshUrl: String? = null
    var lastRefreshReq: RefreshClaimRequest? = null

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
    override suspend fun refreshClaim(url: String, request: RefreshClaimRequest, origin: String, referer: String): Response<ClaimResponse> {
        lastRefreshUrl = url
        lastRefreshReq = request
        return refreshHandler(url, request)
    }
    override suspend fun getWatchRecommendations(): Response<WatchRecommendationsResponse> = recsHandler()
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

private class FakeV204MajorplayApi : MajorplayApiService {
    override suspend fun redeemPlay(url: String, referer: String, origin: String, request: RedeemRequest): RedeemResponse {
        return RedeemResponse(url = "https://cdn.example.com/refreshed.m3u8", code = "ok")
    }
}

class V204FeaturesTest {

    @Test
    fun watchlistEntryParsesBothFlatAndNestedShapes() {
        val flatMovie = RemoteWatchlistEntry(
            id = "m-1",
            contentType = "movie",
            title = "Avengers: Doomsday",
            slug = "avengers-doomsday-2026",
            posterPath = "/poster.jpg",
            backdropPath = "/bg.jpg",
            releaseDate = "2026-12-15"
        ).toWatchlistItem(0, 100_000L)

        assertNotNull(flatMovie)
        assertEquals("movie", flatMovie!!.contentType)
        assertEquals("2026", flatMovie.year)
        assertEquals("https://image.tmdb.org/t/p/w342/poster.jpg", flatMovie.posterUrl)
        assertEquals("https://image.tmdb.org/t/p/w780/bg.jpg", flatMovie.backdropUrl)

        val nestedSeries = RemoteWatchlistEntry(
            id = "row-99",
            tvSeries = RemoteWatchlistNested(
                id = "s-42",
                title = "Loki",
                slug = "loki-2021",
                posterPath = "/loki.jpg",
                firstAirDate = "2021-06-09"
            )
        ).toWatchlistItem(1, 100_000L)

        assertNotNull(nestedSeries)
        assertEquals("tv_series", nestedSeries!!.contentType)
        assertEquals("s-42", nestedSeries.contentId)
        assertEquals("loki-2021", nestedSeries.slug)
        assertEquals("2021", nestedSeries.year)
    }

    @Test
    fun recommendationItemPreservesContentType() {
        val movie = RecommendationItem(id = "1", contentType = "movie", title = "A", slug = "a").toMovieItem()
        val series = RecommendationItem(id = "2", contentType = "tv_series", title = "B", slug = "b").toMovieItem()
        assertEquals("movie", movie.contentType)
        assertEquals("tv_series", series.contentType)
    }

    @Test
    fun refreshStreamClaimRefreshesUrlAndUpdatesTokens() = runBlocking {
        val api = FakeV204Api()
        val repo = IdlixRepository(idlixApi = api, majorplayApi = FakeV204MajorplayApi())
        val initial = ResolvedPlayback(
            title = "Long Movie",
            hlsMasterUrl = "https://cdn.example.com/old.m3u8",
            renewalToken = "old-renew",
            progressToken = "old-prog"
        )

        val res = repo.refreshStreamClaim(initial, "movie", "m-1", "Long Movie")
        assertTrue(res.isSuccess)
        assertTrue(api.lastRefreshUrl!!.endsWith("/api/watch/session/refresh-claim"))
        assertEquals("old-renew", api.lastRefreshReq?.renewalToken)
        assertEquals("old-prog", api.lastRefreshReq?.progressToken)

        val refreshed = res.getOrThrow()
        assertEquals("https://cdn.example.com/refreshed.m3u8", refreshed.hlsMasterUrl)
        assertEquals("new-renewal-old-renew", refreshed.renewalToken)
        assertEquals(100, refreshed.progressToken.length)
        assertEquals(999_999L, refreshed.claimExpiresAt)
    }

    @Test
    fun fetchRecommendationsReturnsEmptyForGuestAndItemsForMember() = runBlocking {
        val api = FakeV204Api()
        val guestRepo = WatchProgressSyncRepository(idlixApiProvider = { api }, isAuthenticatedProvider = { false })
        assertTrue(guestRepo.fetchRecommendations().isEmpty())

        val memberRepo = WatchProgressSyncRepository(idlixApiProvider = { api }, isAuthenticatedProvider = { true })
        val recs = memberRepo.fetchRecommendations()
        assertEquals(2, recs.size)
        assertEquals("tv_series", recs[1].contentType)
    }

    @Test
    fun homepageAndTrendingRanksMapProperly() {
        val featured = HomepageSectionItem(
            id = "wrap-1",
            contentType = "movie",
            content = HomepageFeaturedContent(
                id = "m-1",
                title = "Avengers: Doomsday",
                slug = "avengers-doomsday-2026",
                posterPath = "/p.jpg"
            )
        ).toMovieItem()
        assertNotNull(featured)
        assertEquals("m-1", featured!!.id)
        assertEquals("movie", featured.contentType)

        val ep = HomepageSectionItem(
            id = "ep-1",
            contentType = "episode",
            name = "Pilot",
            episodeNumber = 1,
            season = HomepageEpisodeSeason(seasonNumber = 2),
            series = HomepageEpisodeSeries(id = "s-1", title = "Loki", slug = "loki-2021", posterPath = "/sp.jpg")
        ).toMovieItem()
        assertNotNull(ep)
        assertEquals("tv_series", ep!!.contentType)
        assertEquals("Loki (S2E1)", ep.title)
        assertEquals("loki-2021", ep.slug)

        val ranks = TrendingRanksResponse(
            movie = listOf(TrendingRankEntry(id = "m-1", rank = 1)),
            tvSeries = listOf(TrendingRankEntry(id = "s-1", rank = 3), TrendingRankEntry(id = "x", rank = 12))
        ).toRankMap()
        assertEquals(1, ranks["m-1"])
        assertEquals(3, ranks["s-1"])
        assertEquals(2, ranks.size)
    }

    @Test
    fun notificationLinksAndProfilePinFlagsWork() {
        assertEquals("movie" to "avengers-doomsday-2026", AccountNotificationItem(link = "/movie/avengers-doomsday-2026?play=1").extractTargetNav())
        assertEquals("tv_series" to "loki-2021", AccountNotificationItem(link = "https://z4.idlixku.com/series/loki-2021").extractTargetNav())
        assertEquals(null, AccountNotificationItem(link = "/settings").extractTargetNav())

        assertTrue(ViewingProfile(id = "p1", name = "Kids", locked = true).requiresPin)
        assertTrue(ViewingProfile(id = "p2", name = "Main", pinProtected = true).requiresPin)
        assertEquals(false, ViewingProfile(id = "p3", name = "Guest").requiresPin)
    }
}
