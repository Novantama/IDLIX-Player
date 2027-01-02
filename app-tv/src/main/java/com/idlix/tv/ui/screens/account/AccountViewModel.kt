package com.idlix.tv.ui.screens.account

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.idlix.data.local.AuthSessionStore
import com.idlix.data.model.AccountNotificationItem
import com.idlix.data.model.AuthLoginResult
import com.idlix.data.model.AuthSessionItem
import com.idlix.data.model.AuthState
import com.idlix.data.model.ViewingProfile
import com.idlix.data.repository.AuthRepository
import com.idlix.tv.R
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class DeviceLimitPrompt(
    val limit: Int,
    val currentCount: Int
)

data class TvAccountUiState(
    val authState: AuthState = AuthSessionStore.authState.value,
    val identifier: String = "",
    val password: String = "",
    val isPasswordVisible: Boolean = false,
    val isSigningIn: Boolean = false,
    val isRefreshing: Boolean = false,
    val isSigningOut: Boolean = false,
    val isLoadingSessions: Boolean = false,
    val sessions: List<AuthSessionItem> = emptyList(),
    val viewingProfiles: List<ViewingProfile> = emptyList(),
    val activeProfileId: String? = null,
    val isSwitchingProfile: Boolean = false,
    val notifications: List<AccountNotificationItem> = emptyList(),
    val unreadNotifications: Int = 0,
    val errorMessage: String? = null,
    val statusMessage: String? = null,
    val deviceLimitPrompt: DeviceLimitPrompt? = null
)

class AccountViewModel(
    application: Application
) : AndroidViewModel(application) {

    private val authRepository = AuthRepository()

    private val _uiState = MutableStateFlow(
        TvAccountUiState(authState = AuthSessionStore.authState.value)
    )
    val uiState: StateFlow<TvAccountUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            AuthSessionStore.authState.collect { state ->
                _uiState.value = _uiState.value.copy(authState = state)
                if (state is AuthState.Guest) {
                    _uiState.value = _uiState.value.copy(
                        sessions = emptyList(),
                        viewingProfiles = emptyList(),
                        activeProfileId = null,
                        notifications = emptyList(),
                        unreadNotifications = 0
                    )
                } else {
                    loadViewingProfiles()
                    loadNotifications()
                }
            }
        }
    }

    fun updateIdentifier(value: String) {
        _uiState.value = _uiState.value.copy(
            identifier = value,
            errorMessage = null,
            statusMessage = null
        )
    }

    fun updatePassword(value: String) {
        _uiState.value = _uiState.value.copy(
            password = value,
            errorMessage = null,
            statusMessage = null
        )
    }

    fun togglePasswordVisibility() {
        _uiState.value = _uiState.value.copy(
            isPasswordVisible = !_uiState.value.isPasswordVisible
        )
    }

    fun signIn(replaceExistingSessions: Boolean = false) {
        val current = _uiState.value
        if (current.isSigningIn) return
        val app = getApplication<Application>()

        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(
                isSigningIn = true,
                errorMessage = null,
                statusMessage = null,
                deviceLimitPrompt = null
            )

            when (
                val result = authRepository.login(
                    identifier = current.identifier,
                    password = current.password,
                    replaceExistingSessions = replaceExistingSessions
                )
            ) {
                is AuthLoginResult.Success -> {
                    _uiState.value = _uiState.value.copy(
                        isSigningIn = false,
                        password = "",
                        errorMessage = null,
                        statusMessage = app.getString(R.string.account_sign_in_success, result.user.effectiveName),
                        deviceLimitPrompt = null
                    )
                    loadSessions()
                }
                is AuthLoginResult.DeviceLimitReached -> {
                    _uiState.value = _uiState.value.copy(
                        isSigningIn = false,
                        deviceLimitPrompt = DeviceLimitPrompt(
                            limit = result.limit,
                            currentCount = result.currentCount
                        )
                    )
                }
                is AuthLoginResult.Error -> {
                    _uiState.value = _uiState.value.copy(
                        isSigningIn = false,
                        errorMessage = result.message
                    )
                }
            }
        }
    }

    fun confirmReplaceSessions() {
        signIn(replaceExistingSessions = true)
    }

    fun dismissDeviceLimitPrompt() {
        _uiState.value = _uiState.value.copy(deviceLimitPrompt = null)
    }

    fun refreshAccount() {
        if (_uiState.value.isRefreshing) return
        val app = getApplication<Application>()
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(
                isRefreshing = true,
                errorMessage = null,
                statusMessage = null
            )
            val result = authRepository.refreshUser()
            result.fold(
                onSuccess = {
                    _uiState.value = _uiState.value.copy(
                        isRefreshing = false,
                        statusMessage = app.getString(R.string.account_refreshed_success)
                    )
                },
                onFailure = { err ->
                    _uiState.value = _uiState.value.copy(
                        isRefreshing = false,
                        errorMessage = err.localizedMessage ?: "Failed to refresh account"
                    )
                }
            )
        }
    }

    fun signOut(everywhere: Boolean = false) {
        if (_uiState.value.isSigningOut) return
        val app = getApplication<Application>()
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(
                isSigningOut = true,
                errorMessage = null,
                statusMessage = null
            )
            val result = authRepository.logout(everywhere = everywhere)
            result.fold(
                onSuccess = {
                    _uiState.value = _uiState.value.copy(
                        isSigningOut = false,
                        sessions = emptyList(),
                        statusMessage = app.getString(R.string.account_signed_out_success)
                    )
                },
                onFailure = { err ->
                    _uiState.value = _uiState.value.copy(
                        isSigningOut = false,
                        errorMessage = err.localizedMessage ?: "Sign out failed"
                    )
                }
            )
        }
    }

    fun loadSessions() {
        if (_uiState.value.isLoadingSessions) return
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isLoadingSessions = true, errorMessage = null)
            val result = authRepository.getSessions()
            result.fold(
                onSuccess = { list ->
                    _uiState.value = _uiState.value.copy(
                        isLoadingSessions = false,
                        sessions = list
                    )
                },
                onFailure = { err ->
                    _uiState.value = _uiState.value.copy(
                        isLoadingSessions = false,
                        errorMessage = err.localizedMessage
                    )
                }
            )
        }
    }

    fun revokeSession(sessionHandle: String) {
        viewModelScope.launch {
            val result = authRepository.revokeSession(sessionHandle)
            result.onSuccess { loadSessions() }
                .onFailure { err ->
                    _uiState.value = _uiState.value.copy(errorMessage = err.localizedMessage)
                }
        }
    }

    fun logoutOtherSessions() {
        viewModelScope.launch {
            val result = authRepository.logoutOtherSessions()
            result.onSuccess { loadSessions() }
                .onFailure { err ->
                    _uiState.value = _uiState.value.copy(errorMessage = err.localizedMessage)
                }
        }
    }

    fun loadViewingProfiles() {
        viewModelScope.launch {
            authRepository.getViewingProfiles().onSuccess { resp ->
                if (resp.enabled && resp.profiles.isNotEmpty()) {
                    _uiState.value = _uiState.value.copy(
                        viewingProfiles = resp.profiles,
                        activeProfileId = resp.activeId
                    )
                } else {
                    _uiState.value = _uiState.value.copy(viewingProfiles = emptyList(), activeProfileId = null)
                }
            }
        }
    }

    fun selectViewingProfile(profile: ViewingProfile, pin: String? = null) {
        if (_uiState.value.isSwitchingProfile) return
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isSwitchingProfile = true, errorMessage = null)
            authRepository.selectViewingProfile(profile.id, pin).fold(
                onSuccess = {
                    _uiState.value = _uiState.value.copy(
                        isSwitchingProfile = false,
                        activeProfileId = profile.id,
                        statusMessage = "Profil diubah ke ${profile.name}"
                    )
                },
                onFailure = { err ->
                    _uiState.value = _uiState.value.copy(
                        isSwitchingProfile = false,
                        errorMessage = err.localizedMessage ?: "Gagal mengganti profil"
                    )
                }
            )
        }
    }

    fun loadNotifications() {
        viewModelScope.launch {
            val list = authRepository.getNotifications(limit = 15).getOrDefault(emptyList())
            _uiState.value = _uiState.value.copy(
                notifications = list,
                unreadNotifications = list.count { !it.effectiveRead }
            )
        }
    }

    fun markNotificationRead(id: String) {
        viewModelScope.launch {
            authRepository.markNotificationRead(id)
            val updated = _uiState.value.notifications.map {
                if (it.id == id) it.copy(isRead = true, read = true) else it
            }
            _uiState.value = _uiState.value.copy(
                notifications = updated,
                unreadNotifications = updated.count { !it.effectiveRead }
            )
        }
    }

    fun markAllNotificationsRead() {
        viewModelScope.launch {
            authRepository.markAllNotificationsRead()
            val updated = _uiState.value.notifications.map { it.copy(isRead = true, read = true) }
            _uiState.value = _uiState.value.copy(notifications = updated, unreadNotifications = 0)
        }
    }
}
