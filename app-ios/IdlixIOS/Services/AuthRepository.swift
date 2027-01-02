import Foundation
import Combine

@MainActor
final class AuthRepository: ObservableObject {
    static let shared = AuthRepository()

    @Published private(set) var authState: AuthState = .guest
    @Published private(set) var viewingProfiles: [ViewingProfile] = []
    @Published private(set) var activeProfileId: String?
    @Published private(set) var unreadNotifications: Int = 0

    private let cachedUserKey = "idlix_cached_auth_user_v1"
    private let api = IdlixAPIClient.shared
    private var isBootstrapping = false

    var currentUser: IdlixUser? { authState.user }
    var isAuthenticated: Bool { authState.isAuthenticated }

    var activeProfile: ViewingProfile? {
        guard let activeProfileId else { return viewingProfiles.first(where: { $0.isPrimary }) ?? viewingProfiles.first }
        return viewingProfiles.first(where: { $0.id == activeProfileId }) ?? viewingProfiles.first
    }

    private init() {
        if let data = UserDefaults.standard.data(forKey: cachedUserKey),
           let user = try? JSONDecoder().decode(IdlixUser.self, from: data) {
            authState = .authenticated(user)
        }
    }

    private func setAuthenticated(_ user: IdlixUser) {
        authState = .authenticated(user)
        if let data = try? JSONEncoder().encode(user) {
            UserDefaults.standard.set(data, forKey: cachedUserKey)
        }
    }

    private func setGuest() {
        authState = .guest
        viewingProfiles = []
        activeProfileId = nil
        unreadNotifications = 0
        UserDefaults.standard.removeObject(forKey: cachedUserKey)
    }

    func bootstrapSession() async {
        guard !isBootstrapping else { return }
        isBootstrapping = true
        defer { isBootstrapping = false }

        guard let baseURL = URL(string: api.baseURLString) else { return }
        let hasCookies = api.cookieStore.hasAuthCookies(for: baseURL)
        if !isAuthenticated && !hasCookies && api.isAutoUpstreamMode {
            return
        }

        do {
            let (data, http) = try await api.rawRequest(path: "api/auth/me")
            if (200...299).contains(http.statusCode),
               let me = try? api.decoder.decode(AuthMeResponse.self, from: data),
               let user = me.user {
                setAuthenticated(user)
                await syncAfterAuth()
            } else if http.statusCode == 401 {
                api.cookieStore.clearAuthCookies()
                setGuest()
                IdlixRepository.shared.clearPlaybackCache()
                WatchHistoryStore.shared.clearSyncedItems()
                WatchlistStore.shared.clearSyncedItems()
            }
        } catch {
            // Keep cached session on transient errors
        }
    }

    func login(identifier: String, password: String, replaceExistingSessions: Bool = false) async -> AuthLoginResult {
        let cleanId = identifier.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !cleanId.isEmpty && !password.isEmpty else {
            return .error(message: "Email/username dan password wajib diisi.")
        }

        do {
            let req = LoginRequest(
                identifier: cleanId,
                password: password,
                replaceExistingSessions: replaceExistingSessions ? true : nil
            )
            let body = try api.encoder.encode(req)
            let (data, http) = try await api.rawRequest(path: "api/auth/login", method: "POST", body: body)

            if (200...299).contains(http.statusCode) {
                let decodedUser = (try? api.decoder.decode(AuthMeResponse.self, from: data))?.user
                let user: IdlixUser?
                if let decodedUser {
                    user = decodedUser
                } else {
                    user = try? await api.requestJSON(AuthMeResponse.self, path: "api/auth/me").user
                }
                if let user {
                    setAuthenticated(user)
                    IdlixRepository.shared.clearPlaybackCache()
                    await syncAfterAuth()
                    return .success(user)
                }
                return .error(message: "Gagal memuat data akun setelah masuk.")
            }

            let err = try? api.decoder.decode(ApiErrorResponse.self, from: data)
            if err?.code == "AUTH_DEVICE_LIMIT_REACHED" {
                let limit = max(err?.limit ?? 1, 1)
                let current = max(err?.currentCount ?? limit, limit)
                return .deviceLimitReached(limit: limit, currentCount: current)
            }

            let msg: String = {
                if let m = err?.effectiveMessage, !m.isEmpty { return m }
                switch http.statusCode {
                case 401: return "Email/username atau password salah."
                case 429: return "Terlalu banyak percobaan login. Silakan coba lagi nanti."
                default: return "Gagal masuk (HTTP \(http.statusCode))."
                }
            }()
            return .error(message: msg, code: err?.code, retryAfter: err?.retryAfter)
        } catch {
            return .error(message: error.localizedDescription)
        }
    }

    func refreshUser() async -> Result<IdlixUser, Error> {
        do {
            let (data, http) = try await api.rawRequest(path: "api/auth/me")
            if (200...299).contains(http.statusCode),
               let user = (try? api.decoder.decode(AuthMeResponse.self, from: data))?.user {
                setAuthenticated(user)
                await syncAfterAuth()
                return .success(user)
            }
            if http.statusCode == 401 {
                clearLocalSession()
                return .failure(IdlixAPIError.networkError("Sesi akun telah berakhir."))
            }
            let err = try? api.decoder.decode(ApiErrorResponse.self, from: data)
            return .failure(IdlixAPIError.networkError(err?.effectiveMessage.isEmpty == false ? err!.effectiveMessage : "HTTP \(http.statusCode)"))
        } catch {
            return .failure(error)
        }
    }

    func logout(everywhere: Bool = false) async -> Result<Void, Error> {
        do {
            let body = try api.encoder.encode(LogoutRequest(scope: everywhere ? "everywhere" : "local"))
            let (_, http) = try await api.rawRequest(path: "api/auth/logout", method: "POST", body: body)
            if (200...299).contains(http.statusCode) || http.statusCode == 401 || !everywhere {
                clearLocalSession()
                return .success(())
            }
            return .failure(IdlixAPIError.networkError("HTTP \(http.statusCode)"))
        } catch {
            if !everywhere {
                clearLocalSession()
                return .success(())
            }
            return .failure(error)
        }
    }

    func clearLocalSession() {
        api.cookieStore.clearAuthCookies()
        setGuest()
        IdlixRepository.shared.clearPlaybackCache()
        WatchHistoryStore.shared.resetCacheAndSynced()
        WatchlistStore.shared.resetCacheAndSynced()
    }

    func getSessions() async -> Result<[AuthSessionItem], Error> {
        do {
            let resp = try await api.requestJSON(AuthSessionsResponse.self, path: "api/auth/sessions")
            let active = resp.sessions.filter { $0.status.lowercased() == "active" }
            return .success(active)
        } catch {
            return .failure(error)
        }
    }

    func revokeSession(handle: String) async -> Result<Void, Error> {
        do {
            let body = try api.encoder.encode(RevokeSessionRequest(sessionHandle: handle))
            let (data, http) = try await api.rawRequest(path: "api/auth/sessions/revoke", method: "POST", body: body)
            if (200...299).contains(http.statusCode) { return .success(()) }
            let err = try? api.decoder.decode(ApiErrorResponse.self, from: data)
            return .failure(IdlixAPIError.networkError(err?.effectiveMessage ?? "HTTP \(http.statusCode)"))
        } catch {
            return .failure(error)
        }
    }

    func logoutOtherSessions() async -> Result<Void, Error> {
        do {
            let (data, http) = try await api.rawRequest(path: "api/auth/sessions/logout-others", method: "POST")
            if (200...299).contains(http.statusCode) { return .success(()) }
            let err = try? api.decoder.decode(ApiErrorResponse.self, from: data)
            return .failure(IdlixAPIError.networkError(err?.effectiveMessage ?? "HTTP \(http.statusCode)"))
        } catch {
            return .failure(error)
        }
    }

    // MARK: - Multi-Viewing Profiles

    func fetchViewingProfiles() async -> Result<ViewingProfilesResponse, Error> {
        guard isAuthenticated else {
            viewingProfiles = []
            activeProfileId = nil
            return .success(ViewingProfilesResponse(enabled: false))
        }
        do {
            let resp = try await api.requestJSON(ViewingProfilesResponse.self, path: "api/viewing-profiles")
            if resp.enabled {
                viewingProfiles = resp.profiles
                activeProfileId = resp.activeId ?? resp.profiles.first?.id
            } else {
                viewingProfiles = []
                activeProfileId = nil
            }
            return .success(resp)
        } catch {
            return .failure(error)
        }
    }

    func selectViewingProfile(id: String, pin: String? = nil) async -> Result<Void, Error> {
        do {
            let cleanPin = pin?.trimmingCharacters(in: .whitespacesAndNewlines)
            let req = SelectViewingProfileRequest(id: id, pin: (cleanPin?.isEmpty == false ? cleanPin : nil))
            let body = try api.encoder.encode(req)
            let (data, http) = try await api.rawRequest(path: "api/viewing-profiles/select", method: "POST", body: body)
            if (200...299).contains(http.statusCode) {
                activeProfileId = id
                IdlixRepository.shared.clearPlaybackCache()
                await syncAfterAuth()
                return .success(())
            }
            let err = try? api.decoder.decode(ApiErrorResponse.self, from: data)
            let msg = err?.effectiveMessage.isEmpty == false ? err!.effectiveMessage : "PIN salah atau gagal ganti profil (HTTP \(http.statusCode))"
            return .failure(IdlixAPIError.networkError(msg))
        } catch {
            return .failure(error)
        }
    }

    // MARK: - Notifications

    func refreshUnreadNotifications() async {
        guard isAuthenticated else {
            unreadNotifications = 0
            return
        }
        if let signals = try? await api.requestJSON(UserSignalsResponse.self, path: "api/me/signals") {
            unreadNotifications = signals.notifications.unread
        }
    }

    func getNotifications(limit: Int = 25, filter: String = "all") async -> Result<[AccountNotificationItem], Error> {
        guard isAuthenticated else { return .success([]) }
        do {
            let resp = try await api.requestJSON(
                NotificationsListResponse.self,
                path: "api/notifications",
                queryItems: [
                    URLQueryItem(name: "limit", value: String(limit)),
                    URLQueryItem(name: "filter", value: filter)
                ]
            )
            let items = resp.allItems()
            unreadNotifications = items.filter { !$0.effectiveRead }.count
            return .success(items)
        } catch {
            return .failure(error)
        }
    }

    func markNotificationRead(id: String) async {
        _ = try? await api.rawRequest(path: "api/notifications/\(id)/read", method: "POST")
    }

    func markAllNotificationsRead() async {
        _ = try? await api.rawRequest(path: "api/notifications/read-all", method: "POST")
        unreadNotifications = 0
    }

    func dismissNotification(id: String) async {
        _ = try? await api.rawRequest(path: "api/notifications/\(id)", method: "DELETE")
    }

    private func syncAfterAuth() async {
        await WatchHistoryStore.shared.syncFromServer(force: true)
        await WatchlistStore.shared.syncFromServer(force: true)
        _ = await fetchViewingProfiles()
        await refreshUnreadNotifications()
    }
}
