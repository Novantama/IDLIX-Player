package com.idlix.data.api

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
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.HTTP
import retrofit2.http.Header
import retrofit2.http.PATCH
import retrofit2.http.POST
import retrofit2.http.Path
import retrofit2.http.Query
import retrofit2.http.Url

interface IdlixApiService {

    @GET("api/movies")
    suspend fun getMovies(
        @Query("page") page: Int = 1,
        @Query("limit") limit: Int = 20,
        @Query("sort") sort: String? = null,
        @Query("genre") genre: String? = null
    ): MovieListResponse

    @GET("api/series")
    suspend fun getSeries(
        @Query("page") page: Int = 1,
        @Query("limit") limit: Int = 20,
        @Query("sort") sort: String? = null,
        @Query("genre") genre: String? = null
    ): SeriesListResponse

    @GET("api/movies/{slug}")
    suspend fun getMovieDetail(
        @Path("slug") slug: String
    ): MovieDetail

    @GET("api/series/{slug}")
    suspend fun getSeriesDetail(
        @Path("slug") slug: String
    ): SeriesDetail

    @GET("api/series/{slug}/season/{season}/episode/{episode}")
    suspend fun getEpisodeDetail(
        @Path("slug") slug: String,
        @Path("season") season: Int,
        @Path("episode") episode: Int
    ): EpisodeResponse

    @GET("api/genres")
    suspend fun getGenres(): GenreListResponse

    @GET("api/search")
    suspend fun search(
        @Query("q") query: String
    ): SearchResponse

    @GET("api/watch/play-info/movie/{id}")
    suspend fun getMoviePlayInfo(
        @Path("id") movieId: String
    ): Response<PlayInfoResponse>

    @GET("api/watch/play-info/episode/{id}")
    suspend fun getEpisodePlayInfo(
        @Path("id") episodeId: String
    ): Response<PlayInfoResponse>

    @POST
    suspend fun claimSession(
        @Url url: String,
        @Body request: ClaimRequest,
        @Header("Origin") origin: String,
        @Header("Referer") referer: String
    ): Response<ClaimResponse>

    @GET("api/playback/resolve")
    suspend fun resolvePlayback(
        @Query("contentType") contentType: String,
        @Query("contentId") contentId: String,
        @Query("contentTitle") contentTitle: String? = null
    ): ResolvedPlayback

    @POST("api/auth/login")
    suspend fun login(
        @Body request: LoginRequest,
        @Header("X-Client-Fp") fingerprint: String
    ): Response<AuthMeResponse>

    @GET("api/auth/me")
    suspend fun getMe(): Response<AuthMeResponse>

    @POST("api/auth/refresh")
    suspend fun refreshSession(
        @Query("bootstrap") bootstrap: Int = 0
    ): Response<AuthMeResponse>

    @POST("api/auth/logout")
    suspend fun logout(
        @Body request: LogoutRequest = LogoutRequest()
    ): Response<Unit>

    @GET("api/auth/sessions")
    suspend fun getSessions(): Response<AuthSessionsResponse>

    @POST("api/auth/sessions/revoke")
    suspend fun revokeSession(
        @Body request: RevokeSessionRequest
    ): Response<Unit>

    @POST("api/auth/sessions/logout-others")
    suspend fun logoutOtherSessions(): Response<Unit>

    @GET("api/watch-progress")
    suspend fun getWatchProgress(): Response<WatchProgressListResponse>

    @GET("api/watch-progress/{contentType}/{contentId}")
    suspend fun getItemWatchProgress(
        @Path("contentType") contentType: String,
        @Path("contentId") contentId: String
    ): Response<WatchProgressSingleResponse>

    @PATCH("api/watch-progress")
    suspend fun updateWatchProgress(
        @Body request: WatchProgressUpdateRequest
    ): Response<WatchProgressUpdateResponse>

    @DELETE("api/watch-progress/{contentType}/{contentId}")
    suspend fun dismissWatchProgress(
        @Path("contentType") contentType: String,
        @Path("contentId") contentId: String
    ): Response<Unit>

    @DELETE("api/auth/me/watch-history")
    suspend fun clearWatchHistory(): Response<Unit>

    @POST
    suspend fun refreshClaim(
        @Url url: String,
        @Body request: RefreshClaimRequest,
        @Header("Origin") origin: String,
        @Header("Referer") referer: String
    ): Response<ClaimResponse>

    @GET("api/watch-progress/recommendations")
    suspend fun getWatchRecommendations(): Response<WatchRecommendationsResponse>

    @GET("api/users/{username}/watchlist")
    suspend fun getUserWatchlist(
        @Path("username") username: String,
        @Query("page") page: Int = 1,
        @Query("limit") limit: Int = 40
    ): Response<WatchlistPageResponse>

    @POST("api/watchlist")
    suspend fun addToWatchlist(
        @Body request: WatchlistMutationRequest
    ): Response<WatchlistMutationResponse>

    @HTTP(method = "DELETE", path = "api/watchlist", hasBody = true)
    suspend fun removeFromWatchlist(
        @Body request: WatchlistMutationRequest
    ): Response<WatchlistMutationResponse>

    @GET("api/homepage")
    suspend fun getHomepage(
        @Query("view") view: String = "web-v1"
    ): Response<HomepageResponse>

    @GET("api/trending/ranks")
    suspend fun getTrendingRanks(): Response<TrendingRanksResponse>

    @GET("api/viewing-profiles")
    suspend fun getViewingProfiles(): Response<ViewingProfilesResponse>

    @POST("api/viewing-profiles/select")
    suspend fun selectViewingProfile(
        @Body request: SelectViewingProfileRequest
    ): Response<Unit>

    @GET("api/me/signals")
    suspend fun getUserSignals(): Response<UserSignalsResponse>

    @GET("api/notifications")
    suspend fun getNotifications(
        @Query("limit") limit: Int = 25,
        @Query("filter") filter: String = "all"
    ): Response<NotificationsListResponse>

    @POST("api/notifications/{id}/read")
    suspend fun markNotificationRead(
        @Path("id") id: String
    ): Response<Unit>

    @POST("api/notifications/read-all")
    suspend fun markAllNotificationsRead(): Response<Unit>

    @DELETE("api/notifications/{id}")
    suspend fun dismissNotification(
        @Path("id") id: String
    ): Response<Unit>
}
