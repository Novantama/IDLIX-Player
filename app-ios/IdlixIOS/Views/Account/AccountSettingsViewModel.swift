import Foundation
import Combine

@MainActor
final class AccountSettingsViewModel: ObservableObject {
    // Auth
    @Published var identifier = ""
    @Published var password = ""
    @Published var isLoggingIn = false
    @Published var authMessage: String?
    @Published var authIsError = false
    @Published var showDeviceLimitAlert = false
    @Published var deviceLimitInfo = (limit: 1, current: 1)

    // Sessions
    @Published var sessions: [AuthSessionItem] = []
    @Published var isLoadingSessions = false

    // Server hybrid settings
    @Published var serverURLInput = IdlixAPIClient.shared.baseURLString
    @Published var activeModeLabel = ""
    @Published var serverStatusMessage: String?
    @Published var serverStatusIsError = false
    @Published var isTestingServer = false

    // SubDL BYOK
    @Published var useDefaultSubdl = SubdlRepository.shared.isUsingDefaultKey
    @Published var customSubdlKey = SubdlRepository.shared.customAPIKey
    @Published var subdlStatusMessage: String?
    @Published var subdlStatusIsError = false
    @Published var isTestingSubdl = false

    private let auth = AuthRepository.shared
    private let api = IdlixAPIClient.shared

    init() {
        refreshServerState()
    }

    func refreshServerState() {
        serverURLInput = api.baseURLString
        activeModeLabel = api.isAutoUpstreamMode ? "Direct Mode (Auto Upstream)" : "Backend API Mode"
    }

    func login(replaceExisting: Bool = false) async {
        isLoggingIn = true
        authMessage = nil
        authIsError = false
        let res = await auth.login(identifier: identifier, password: password, replaceExistingSessions: replaceExisting)
        isLoggingIn = false
        switch res {
        case .success(let user):
            password = ""
            authMessage = "Masuk sebagai \(user.effectiveName)"
            authIsError = false
            await loadSessions()
        case .deviceLimitReached(let limit, let current):
            deviceLimitInfo = (limit, current)
            showDeviceLimitAlert = true
        case .error(let msg, _, _):
            authMessage = msg
            authIsError = true
        }
    }

    func logout(everywhere: Bool) async {
        _ = await auth.logout(everywhere: everywhere)
        sessions = []
        authMessage = everywhere ? "Semua sesi perangkat telah dikeluarkan." : "Berhasil keluar dari perangkat ini."
        authIsError = false
    }

    func refreshAccount() async {
        let res = await auth.refreshUser()
        switch res {
        case .success(let user):
            authMessage = "Status diperbarui: \(user.effectiveName)"
            authIsError = false
            await loadSessions()
        case .failure(let err):
            authMessage = err.localizedDescription
            authIsError = true
        }
    }

    func loadSessions() async {
        guard auth.isAuthenticated else {
            sessions = []
            return
        }
        isLoadingSessions = true
        if case .success(let list) = await auth.getSessions() {
            sessions = list
        }
        isLoadingSessions = false
    }

    func revokeSession(handle: String) async {
        let res = await auth.revokeSession(handle: handle)
        if case .success = res {
            await loadSessions()
        }
    }

    func logoutOtherSessions() async {
        let res = await auth.logoutOtherSessions()
        if case .success = res {
            await loadSessions()
            authMessage = "Semua perangkat lain berhasil dikeluarkan."
            authIsError = false
        }
    }

    // MARK: - Hybrid Server Actions

    func saveServerURL() {
        guard let normalized = api.normalizeValidURL(serverURLInput) else {
            serverStatusMessage = "URL server tidak valid."
            serverStatusIsError = true
            return
        }
        api.setBaseURL(normalized, userInitiated: true)
        IdlixRepository.shared.clearPlaybackCache()
        refreshServerState()
        serverStatusMessage = "URL disimpan: \(normalized)"
        serverStatusIsError = false
    }

    func resetToDirectMode() {
        api.resetToDirectMode()
        IdlixRepository.shared.clearPlaybackCache()
        refreshServerState()
        serverStatusMessage = "Kembali ke Direct Mode (\(api.baseURLString))."
        serverStatusIsError = false
    }

    func testServerConnection() async {
        isTestingServer = true
        serverStatusMessage = "Menguji koneksi..."
        serverStatusIsError = false
        let res = await api.testConnection(targetURL: serverURLInput)
        isTestingServer = false
        switch res {
        case .success(let msg):
            serverStatusMessage = msg
            serverStatusIsError = false
        case .failure(let err):
            serverStatusMessage = "Gagal: \(err.localizedDescription)"
            serverStatusIsError = true
        }
    }

    func autoDetectServer() async {
        isTestingServer = true
        serverStatusMessage = "Memindai server lokal (:5376) & mirror IDLIX..."
        serverStatusIsError = false
        let res = await api.autoDetectServer()
        isTestingServer = false
        switch res {
        case .success(let found):
            serverURLInput = found
            api.setBaseURL(found, userInitiated: found.contains(":5376"))
            refreshServerState()
            serverStatusMessage = "Ditemukan: \(found)"
            serverStatusIsError = false
        case .failure(let err):
            serverStatusMessage = err.localizedDescription
            serverStatusIsError = true
        }
    }

    // MARK: - SubDL BYOK Actions

    func saveSubdlConfig() {
        SubdlRepository.shared.saveConfig(useDefault: useDefaultSubdl, customKey: customSubdlKey)
        useDefaultSubdl = SubdlRepository.shared.isUsingDefaultKey
        subdlStatusMessage = useDefaultSubdl ? "Menggunakan API Key SubDL bawaan." : "API Key SubDL kustom disimpan."
        subdlStatusIsError = false
    }

    func testSubdlKey() async {
        isTestingSubdl = true
        subdlStatusMessage = "Menguji SubDL API..."
        subdlStatusIsError = false
        let res = await SubdlRepository.shared.testConnection(useDefault: useDefaultSubdl, customKey: customSubdlKey)
        isTestingSubdl = false
        switch res {
        case .success(let count):
            subdlStatusMessage = "Valid! Ditemukan \(count) subtitle uji coba."
            subdlStatusIsError = false
        case .emptyKey:
            subdlStatusMessage = "API Key kustom tidak boleh kosong."
            subdlStatusIsError = true
        case .quotaOrInvalid:
            subdlStatusMessage = "API Key tidak valid atau kuota habis."
            subdlStatusIsError = true
        case .httpError(let code):
            subdlStatusMessage = "Error HTTP \(code)"
            subdlStatusIsError = true
        case .networkError(let msg):
            subdlStatusMessage = "Error jaringan: \(msg)"
            subdlStatusIsError = true
        }
    }
}
