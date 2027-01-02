package com.idlix.data.repository

import com.idlix.data.api.ApiClient
import com.idlix.data.api.IdlixApiService
import com.idlix.data.api.UpstreamResolver
import com.idlix.data.local.AuthSessionStore
import com.idlix.data.local.PersistentCookieJar
import com.idlix.data.local.WatchHistoryStore
import com.idlix.data.local.WatchlistStore
import com.idlix.data.model.AccountNotificationItem
import com.idlix.data.model.ApiErrorResponse
import com.idlix.data.model.AuthLoginResult
import com.idlix.data.model.AuthSessionItem
import com.idlix.data.model.AuthState
import com.idlix.data.model.IdlixUser
import com.idlix.data.model.LoginRequest
import com.idlix.data.model.LogoutRequest
import com.idlix.data.model.RevokeSessionRequest
import com.idlix.data.model.SelectViewingProfileRequest
import com.idlix.data.model.ViewingProfilesResponse
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

class AuthRepository(
    private val idlixApiProvider: () -> IdlixApiService = { ApiClient.idlixApi },
    private val fingerprintProvider: () -> String = { ApiClient.getClientFingerprint() },
    private val cookieJar: PersistentCookieJar = ApiClient.cookieJar,
    private val baseUrlProvider: () -> String = { ApiClient.getBaseUrl() },
    private val onBaseUrlResolved: (String) -> Unit = { resolved ->
        // Only auto-migrate when in auto upstream mode; never overwrite a local or custom-locked Backend API URL
        if (ApiClient.isAutoUpstreamMode()) {
            ApiClient.setAutoDetectedUpstreamUrl(resolved)
        }
    },
    private val onSessionChanged: () -> Unit = { IdlixRepository.clearPlaybackCache() },
    private val onAuthenticated: () -> Unit = {
        ApiClient.applicationContext?.let { ctx ->
            WatchProgressSyncRepository.default.syncFromServerAsync(ctx, force = true)
            WatchlistSyncRepository.default.syncFromServerAsync(ctx, force = true)
        }
    },
    private val onClearedSession: () -> Unit = {
        WatchProgressSyncRepository.default.resetCache()
        WatchlistSyncRepository.default.resetCache()
        ApiClient.applicationContext?.let { ctx ->
            WatchHistoryStore.getInstance(ctx).clearSyncedItems()
            WatchlistStore.getInstance(ctx).clearSyncedItems()
        }
    }
) {
    private val idlixApi: IdlixApiService get() = idlixApiProvider()

    val authState: StateFlow<AuthState> = AuthSessionStore.authState

    companion object {
        private val bootstrapMutex = Mutex()
    }

    suspend fun bootstrapSession() = withContext(Dispatchers.IO) {
        bootstrapMutex.withLock {
            val baseHttpUrl = baseUrlProvider().toHttpUrlOrNull()
            val hasCookies = baseHttpUrl != null && cookieJar.hasAuthCookies(baseHttpUrl)
            val isDirectIdlixHost = baseHttpUrl != null &&
                !UpstreamResolver.isLocalOrPrivateHost(baseHttpUrl.host) &&
                baseHttpUrl.port != 5376
            if (!AuthSessionStore.isAuthenticated() && !hasCookies && isDirectIdlixHost) {
                return@withLock
            }
            try {
                val resp = idlixApi.getMe()
                if (resp.isSuccessful) {
                    val user = resp.body()?.user
                    if (user != null) {
                        AuthSessionStore.setAuthenticated(user)
                        onAuthenticated()
                    }
                } else if (resp.code() == 401) {
                    cookieJar.clearAuthCookies()
                    AuthSessionStore.setGuest()
                    onSessionChanged()
                    onClearedSession()
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // Keep cached AuthSessionStore state on transient network/timeout errors
            }
        }
    }

    suspend fun login(
        identifier: String,
        password: String,
        replaceExistingSessions: Boolean = false
    ): AuthLoginResult = withContext(Dispatchers.IO) {
        val cleanIdentifier = identifier.trim()
        if (cleanIdentifier.isBlank() || password.isEmpty()) {
            return@withContext AuthLoginResult.Error(
                message = "Email/username dan password wajib diisi."
            )
        }

        try {
            var resp = idlixApi.login(
                request = LoginRequest(
                    identifier = cleanIdentifier,
                    password = password,
                    replaceExistingSessions = if (replaceExistingSessions) true else null
                ),
                fingerprint = fingerprintProvider()
            )

            // If a legacy mirror (e.g. z2.idlixku.com) 301-redirected POST->GET into 404 on z4.idlixku.com,
            // update baseUrl to the resolved origin and retry the POST directly once.
            if (resp.code() == 404 && migrateBaseUrlIfRedirected(resp.raw().request.url)) {
                resp = idlixApi.login(
                    request = LoginRequest(
                        identifier = cleanIdentifier,
                        password = password,
                        replaceExistingSessions = if (replaceExistingSessions) true else null
                    ),
                    fingerprint = fingerprintProvider()
                )
            }

            if (resp.isSuccessful) {
                val userFromLogin = resp.body()?.user
                val resolvedUser = userFromLogin ?: run {
                    val meResp = idlixApi.getMe()
                    if (meResp.isSuccessful) meResp.body()?.user else null
                }
                if (resolvedUser != null) {
                    AuthSessionStore.setAuthenticated(resolvedUser)
                    onSessionChanged()
                    onAuthenticated()
                    return@withContext AuthLoginResult.Success(resolvedUser)
                }
                return@withContext AuthLoginResult.Error(
                    message = "Gagal memuat data akun setelah masuk."
                )
            }

            val err = parseApiError(resp.errorBody()?.string())
            if (err?.code == "AUTH_DEVICE_LIMIT_REACHED") {
                val limit = (err.limit ?: 1).coerceAtLeast(1)
                val currentCount = (err.currentCount ?: limit).coerceAtLeast(limit)
                return@withContext AuthLoginResult.DeviceLimitReached(
                    limit = limit,
                    currentCount = currentCount
                )
            }

            val msg = err?.effectiveMessage?.ifBlank { null }
                ?: when (resp.code()) {
                    401 -> "Email/username atau password salah."
                    429 -> "Terlalu banyak percobaan login. Silakan coba lagi nanti."
                    else -> "Gagal masuk (HTTP ${resp.code()})."
                }

            AuthLoginResult.Error(
                message = msg,
                code = err?.code?.ifBlank { null },
                retryAfter = err?.retryAfter
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            AuthLoginResult.Error(
                message = e.localizedMessage?.takeIf { it.isNotBlank() }
                    ?: "Gagal terhubung ke server IDLIX."
            )
        }
    }

    suspend fun refreshUser(): Result<IdlixUser> = withContext(Dispatchers.IO) {
        try {
            val resp = idlixApi.getMe()
            if (resp.isSuccessful) {
                val user = resp.body()?.user
                if (user != null) {
                    AuthSessionStore.setAuthenticated(user)
                    return@withContext Result.success(user)
                }
                return@withContext Result.failure(Exception("Data akun kosong"))
            }
            if (resp.code() == 401) {
                cookieJar.clearAuthCookies()
                AuthSessionStore.setGuest()
                onSessionChanged()
                onClearedSession()
                return@withContext Result.failure(Exception("Sesi akun telah berakhir"))
            }
            val err = parseApiError(resp.errorBody()?.string())
            Result.failure(Exception(err?.effectiveMessage?.ifBlank { null } ?: "HTTP ${resp.code()}"))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun logout(everywhere: Boolean = false): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            val req = LogoutRequest(scope = if (everywhere) "everywhere" else "local")
            var resp = idlixApi.logout(req)
            if (resp.code() == 404 && migrateBaseUrlIfRedirected(resp.raw().request.url)) {
                resp = idlixApi.logout(req)
            }
            if (resp.isSuccessful || resp.code() == 401) {
                clearLocalSession()
                Result.success(Unit)
            } else {
                val err = parseApiError(resp.errorBody()?.string())
                if (!everywhere) {
                    clearLocalSession()
                    Result.success(Unit)
                } else {
                    Result.failure(Exception(err?.effectiveMessage?.ifBlank { null } ?: "HTTP ${resp.code()}"))
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!everywhere) {
                clearLocalSession()
                Result.success(Unit)
            } else {
                Result.failure(e)
            }
        }
    }

    suspend fun getSessions(): Result<List<AuthSessionItem>> = withContext(Dispatchers.IO) {
        try {
            val resp = idlixApi.getSessions()
            if (resp.isSuccessful) {
                val active = resp.body()?.sessions
                    ?.filter { it.status.equals("active", ignoreCase = true) }
                    ?: emptyList()
                Result.success(active)
            } else {
                val err = parseApiError(resp.errorBody()?.string())
                Result.failure(Exception(err?.effectiveMessage?.ifBlank { null } ?: "HTTP ${resp.code()}"))
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun revokeSession(sessionHandle: String): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            val req = RevokeSessionRequest(sessionHandle)
            var resp = idlixApi.revokeSession(req)
            if (resp.code() == 404 && migrateBaseUrlIfRedirected(resp.raw().request.url)) {
                resp = idlixApi.revokeSession(req)
            }
            if (resp.isSuccessful) Result.success(Unit)
            else {
                val err = parseApiError(resp.errorBody()?.string())
                Result.failure(Exception(err?.effectiveMessage?.ifBlank { null } ?: "HTTP ${resp.code()}"))
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun logoutOtherSessions(): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            var resp = idlixApi.logoutOtherSessions()
            if (resp.code() == 404 && migrateBaseUrlIfRedirected(resp.raw().request.url)) {
                resp = idlixApi.logoutOtherSessions()
            }
            if (resp.isSuccessful) Result.success(Unit)
            else {
                val err = parseApiError(resp.errorBody()?.string())
                Result.failure(Exception(err?.effectiveMessage?.ifBlank { null } ?: "HTTP ${resp.code()}"))
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun getViewingProfiles(): Result<ViewingProfilesResponse> = withContext(Dispatchers.IO) {
        if (!AuthSessionStore.isAuthenticated()) {
            return@withContext Result.success(ViewingProfilesResponse(enabled = false))
        }
        try {
            val resp = idlixApi.getViewingProfiles()
            if (resp.isSuccessful) {
                Result.success(resp.body() ?: ViewingProfilesResponse(enabled = false))
            } else {
                val err = parseApiError(resp.errorBody()?.string())
                Result.failure(Exception(err?.effectiveMessage?.ifBlank { null } ?: "HTTP ${resp.code()}"))
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun selectViewingProfile(profileId: String, pin: String? = null): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            val resp = idlixApi.selectViewingProfile(
                SelectViewingProfileRequest(id = profileId, pin = pin?.takeIf { it.isNotBlank() })
            )
            if (resp.isSuccessful) {
                onSessionChanged()
                onAuthenticated()
                Result.success(Unit)
            } else {
                val err = parseApiError(resp.errorBody()?.string())
                Result.failure(Exception(err?.effectiveMessage?.ifBlank { null } ?: "HTTP ${resp.code()}"))
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun getUnreadNotificationCount(): Int = withContext(Dispatchers.IO) {
        if (!AuthSessionStore.isAuthenticated()) return@withContext 0
        try {
            val resp = idlixApi.getUserSignals()
            if (resp.isSuccessful) resp.body()?.notifications?.unread ?: 0 else 0
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            0
        }
    }

    suspend fun getNotifications(limit: Int = 25): Result<List<AccountNotificationItem>> = withContext(Dispatchers.IO) {
        if (!AuthSessionStore.isAuthenticated()) return@withContext Result.success(emptyList())
        try {
            val resp = idlixApi.getNotifications(limit = limit, filter = "all")
            if (resp.isSuccessful) {
                Result.success(resp.body()?.allItems() ?: emptyList())
            } else {
                val err = parseApiError(resp.errorBody()?.string())
                Result.failure(Exception(err?.effectiveMessage?.ifBlank { null } ?: "HTTP ${resp.code()}"))
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun markNotificationRead(id: String): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            val resp = idlixApi.markNotificationRead(id)
            if (resp.isSuccessful) Result.success(Unit) else Result.failure(Exception("HTTP ${resp.code()}"))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun markAllNotificationsRead(): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            val resp = idlixApi.markAllNotificationsRead()
            if (resp.isSuccessful) Result.success(Unit) else Result.failure(Exception("HTTP ${resp.code()}"))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun dismissNotification(id: String): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            val resp = idlixApi.dismissNotification(id)
            if (resp.isSuccessful) Result.success(Unit) else Result.failure(Exception("HTTP ${resp.code()}"))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private fun migrateBaseUrlIfRedirected(finalUrl: okhttp3.HttpUrl): Boolean {
        val currentBase = baseUrlProvider().toHttpUrlOrNull() ?: return false
        if (UpstreamResolver.isLocalOrPrivateHost(currentBase.host) || currentBase.port == 5376) {
            return false
        }
        if (UpstreamResolver.isLocalOrPrivateHost(finalUrl.host) ||
            UpstreamResolver.isBlockedHost(finalUrl.host) ||
            currentBase.host.equals(finalUrl.host, ignoreCase = true)
        ) {
            return false
        }
        val defaultPort = if (finalUrl.scheme == "https") 443 else 80
        val portSuffix = if (finalUrl.port != defaultPort) ":${finalUrl.port}" else ""
        val resolvedBase = "${finalUrl.scheme}://${finalUrl.host}$portSuffix/"
        onBaseUrlResolved(resolvedBase)
        return true
    }

    fun clearLocalSession() {
        cookieJar.clearAuthCookies()
        AuthSessionStore.setGuest()
        onSessionChanged()
        onClearedSession()
    }

    private fun parseApiError(rawBody: String?): ApiErrorResponse? {
        if (rawBody.isNullOrBlank()) return null
        return try {
            ApiClient.json.decodeFromString<ApiErrorResponse>(rawBody)
        } catch (_: Exception) {
            null
        }
    }
}
