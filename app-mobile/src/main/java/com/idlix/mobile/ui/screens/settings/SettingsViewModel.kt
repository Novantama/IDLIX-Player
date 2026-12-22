package com.idlix.mobile.ui.screens.settings

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import coil.imageLoader
import com.idlix.data.api.ApiClient
import com.idlix.data.local.AuthSessionStore
import com.idlix.data.model.AuthState
import com.idlix.data.repository.SubdlRepository
import com.idlix.data.repository.SubdlTestResult
import com.idlix.mobile.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class SettingsUiState(
    val activeBackendUrl: String = "",
    val backendUrl: String = "",
    val activeUseDefaultSubdl: Boolean = true,
    val useDefaultSubdl: Boolean = true,
    val activeCustomSubdlKey: String = "",
    val customSubdlKey: String = "",
    val activeDnsProvider: String = ApiClient.DEFAULT_DNS_PROVIDER,
    val selectedDnsProvider: String = ApiClient.DEFAULT_DNS_PROVIDER,
    val isTestingBackend: Boolean = false,
    val backendTestResult: String? = null,
    val isBackendTestSuccess: Boolean = false,
    val isTestingSubdl: Boolean = false,
    val subdlTestResult: String? = null,
    val isSubdlTestSuccess: Boolean = false,
    val isTestingDns: Boolean = false,
    val dnsTestResult: String? = null,
    val isDnsTestSuccess: Boolean = false,
    val cacheCleared: Boolean = false
)

class SettingsViewModel(
    application: Application
) : AndroidViewModel(application) {

    private val _uiState = MutableStateFlow(
        SettingsUiState(
            activeBackendUrl = ApiClient.getBaseUrl(),
            backendUrl = ApiClient.getBaseUrl(),
            activeUseDefaultSubdl = SubdlRepository.isUsingDefaultApiKey(),
            useDefaultSubdl = SubdlRepository.isUsingDefaultApiKey(),
            activeCustomSubdlKey = SubdlRepository.getCustomApiKey(),
            customSubdlKey = SubdlRepository.getCustomApiKey(),
            activeDnsProvider = ApiClient.getDnsProvider(),
            selectedDnsProvider = ApiClient.getDnsProvider()
        )
    )
    val uiState: StateFlow<SettingsUiState> = _uiState.asStateFlow()
    val authState: StateFlow<AuthState> = AuthSessionStore.authState

    fun updateBackendUrl(url: String) {
        _uiState.value = _uiState.value.copy(backendUrl = url, backendTestResult = null)
    }

    fun selectSubdlMode(useDefault: Boolean) {
        _uiState.value = _uiState.value.copy(useDefaultSubdl = useDefault, subdlTestResult = null)
    }

    fun updateCustomSubdlKey(key: String) {
        _uiState.value = _uiState.value.copy(customSubdlKey = key, subdlTestResult = null)
    }

    fun resetBackendUrl() {
        ApiClient.resetToDefaultUpstream()
        val defaultUrl = ApiClient.getBaseUrl()
        _uiState.value = _uiState.value.copy(
            activeBackendUrl = defaultUrl,
            backendUrl = defaultUrl,
            backendTestResult = null
        )
    }

    fun resetSubdlKey() {
        _uiState.value = _uiState.value.copy(
            useDefaultSubdl = true,
            subdlTestResult = null
        )
    }

    fun saveBackendUrl() {
        val app = getApplication<Application>()
        val targetUrl = _uiState.value.backendUrl.trim()
        if (targetUrl.isBlank()) {
            _uiState.value = _uiState.value.copy(
                backendTestResult = app.getString(R.string.url_empty_error),
                isBackendTestSuccess = false
            )
            return
        }
        ApiClient.setBaseUrl(targetUrl)
        val newActive = ApiClient.getBaseUrl()
        _uiState.value = _uiState.value.copy(
            activeBackendUrl = newActive,
            backendUrl = newActive,
            backendTestResult = app.getString(R.string.url_saved_success),
            isBackendTestSuccess = true
        )
    }

    fun saveSubdlKey() {
        val app = getApplication<Application>()
        val useDefault = _uiState.value.useDefaultSubdl
        val customKey = _uiState.value.customSubdlKey.trim()
        if (!useDefault && customKey.isBlank()) {
            _uiState.value = _uiState.value.copy(
                subdlTestResult = app.getString(R.string.subdl_key_empty_error),
                isSubdlTestSuccess = false
            )
            return
        }
        SubdlRepository.setSubdlConfig(useDefault = useDefault, customKey = customKey)
        _uiState.value = _uiState.value.copy(
            activeUseDefaultSubdl = SubdlRepository.isUsingDefaultApiKey(),
            useDefaultSubdl = SubdlRepository.isUsingDefaultApiKey(),
            activeCustomSubdlKey = SubdlRepository.getCustomApiKey(),
            customSubdlKey = SubdlRepository.getCustomApiKey(),
            subdlTestResult = app.getString(R.string.subdl_key_saved_success),
            isSubdlTestSuccess = true
        )
    }

    fun testBackend() {
        val app = getApplication<Application>()
        val targetUrl = _uiState.value.backendUrl.trim()
        if (targetUrl.isBlank()) {
            _uiState.value = _uiState.value.copy(
                isTestingBackend = false,
                backendTestResult = app.getString(R.string.url_empty_error),
                isBackendTestSuccess = false
            )
            return
        }
        if (!targetUrl.startsWith("http://", ignoreCase = true) && !targetUrl.startsWith("https://", ignoreCase = true)) {
            _uiState.value = _uiState.value.copy(
                isTestingBackend = false,
                backendTestResult = app.getString(R.string.url_invalid_protocol),
                isBackendTestSuccess = false
            )
            return
        }

        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isTestingBackend = true, backendTestResult = null, isBackendTestSuccess = false)
            val result = ApiClient.testBackendConnection(targetUrl)
            _uiState.value = _uiState.value.copy(
                isTestingBackend = false,
                isBackendTestSuccess = result.isSuccess,
                backendTestResult = result.fold(
                    onSuccess = { it },
                    onFailure = { "Failed: ${it.localizedMessage ?: "Unknown network error"}" }
                )
            )
        }
    }

    fun autoDetectServer() {
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(
                isTestingBackend = true,
                backendTestResult = "Mencari server lokal atau mirror IDLIX aktif...",
                isBackendTestSuccess = true
            )
            val result = ApiClient.autoDetectServer()
            result.fold(
                onSuccess = { detectedUrl ->
                    if (ApiClient.isLocalBackendUrl(detectedUrl)) {
                        ApiClient.setBaseUrl(detectedUrl)
                    } else {
                        ApiClient.setAutoDetectedUpstreamUrl(detectedUrl)
                    }
                    val activeUrl = ApiClient.getBaseUrl()
                    _uiState.value = _uiState.value.copy(
                        isTestingBackend = false,
                        backendUrl = activeUrl,
                        activeBackendUrl = activeUrl,
                        backendTestResult = "Server ditemukan & disimpan: $activeUrl",
                        isBackendTestSuccess = true
                    )
                },
                onFailure = { error ->
                    _uiState.value = _uiState.value.copy(
                        isTestingBackend = false,
                        backendTestResult = "Gagal: ${error.localizedMessage ?: "Server tidak ditemukan"}",
                        isBackendTestSuccess = false
                    )
                }
            )
        }
    }

    fun testSubdl() {
        val app = getApplication<Application>()
        val useDefault = _uiState.value.useDefaultSubdl
        val customKey = _uiState.value.customSubdlKey.trim()
        if (!useDefault && customKey.isBlank()) {
            _uiState.value = _uiState.value.copy(
                isTestingSubdl = false,
                subdlTestResult = app.getString(R.string.subdl_key_empty_error),
                isSubdlTestSuccess = false
            )
            return
        }

        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isTestingSubdl = true, subdlTestResult = null, isSubdlTestSuccess = false)
            val result = SubdlRepository.testSubdlConnection(useDefault = useDefault, customKey = customKey)
            val (isSuccess, msg) = when (result) {
                is SubdlTestResult.Success -> true to app.getString(R.string.subdl_test_success, result.subtitleCount)
                SubdlTestResult.EmptyKey -> false to app.getString(R.string.subdl_key_empty_error)
                SubdlTestResult.QuotaOrInvalidResponse -> false to app.getString(R.string.subdl_test_quota_error)
                is SubdlTestResult.HttpError -> false to app.getString(R.string.subdl_test_http_error, result.code)
                is SubdlTestResult.NetworkError -> false to app.getString(R.string.subdl_test_network_error, result.message ?: "Unknown")
            }
            _uiState.value = _uiState.value.copy(
                isTestingSubdl = false,
                isSubdlTestSuccess = isSuccess,
                subdlTestResult = msg
            )
        }
    }

    fun updateDnsProvider(provider: String) {
        _uiState.value = _uiState.value.copy(selectedDnsProvider = provider, dnsTestResult = null)
    }

    fun saveDnsProvider() {
        val app = getApplication<Application>()
        val target = _uiState.value.selectedDnsProvider
        ApiClient.setDnsProvider(target)
        val active = ApiClient.getDnsProvider()
        _uiState.value = _uiState.value.copy(
            activeDnsProvider = active,
            selectedDnsProvider = active,
            dnsTestResult = app.getString(R.string.dns_saved_success),
            isDnsTestSuccess = true
        )
    }

    fun resetDnsProvider() {
        val defaultProvider = ApiClient.DEFAULT_DNS_PROVIDER
        _uiState.value = _uiState.value.copy(selectedDnsProvider = defaultProvider, dnsTestResult = null)
    }

    fun testDns() {
        val target = _uiState.value.selectedDnsProvider
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isTestingDns = true, dnsTestResult = null, isDnsTestSuccess = false)
            val result = ApiClient.testDns(target)
            _uiState.value = _uiState.value.copy(
                isTestingDns = false,
                isDnsTestSuccess = result.isSuccess,
                dnsTestResult = result.fold(
                    onSuccess = { it },
                    onFailure = { "Failed: ${it.localizedMessage ?: "DNS resolution failed"}" }
                )
            )
        }
    }

    fun clearImageCache() {
        viewModelScope.launch(Dispatchers.IO) {
            val context = getApplication<Application>()
            try {
                context.imageLoader.diskCache?.clear()
                withContext(Dispatchers.Main) {
                    context.imageLoader.memoryCache?.clear()
                    _uiState.value = _uiState.value.copy(cacheCleared = true)
                }
            } catch (_: Exception) {}
        }
    }
}
