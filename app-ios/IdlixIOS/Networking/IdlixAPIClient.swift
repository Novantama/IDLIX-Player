import Foundation
import CryptoKit

#if canImport(Darwin)
import Darwin
#endif

enum IdlixAPIError: LocalizedError {
    case invalidURL
    case httpError(statusCode: Int, message: String, errorResponse: ApiErrorResponse?)
    case decodingError(String)
    case networkError(String)

    var errorDescription: String? {
        switch self {
        case .invalidURL:
            return "URL server tidak valid."
        case .httpError(_, let message, _):
            return message
        case .decodingError(let msg):
            return "Gagal memproses respons server: \(msg)"
        case .networkError(let msg):
            return msg
        }
    }
}

final class IdlixAPIClient {
    static let shared = IdlixAPIClient()

    static let defaultUpstream = "https://z4.idlixku.com/"
    static let clientVersionHeader = "1.9.0"
    static let defaultUserAgent = "Mozilla/5.0 (iPhone; CPU iPhone OS 17_0 like Mac OS X) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/17.0 Mobile/15E148 Safari/604.1"

    private let serverURLKey = "idlix_custom_backend_url"
    private let customLockedKey = "idlix_custom_server_locked"
    private let lastUpstreamKey = "idlix_last_known_upstream_origin"
    private let deviceIdKey = "idlix_device_session_id"
    private let refreshRecoveryKey = "idlix_auth_refresh_recovery"

    let upstreamResolver = UpstreamResolver()
    let cookieStore = PersistentCookieStore.shared
    let decoder: JSONDecoder = {
        let d = JSONDecoder()
        return d
    }()
    let encoder = JSONEncoder()

    private let lock = NSLock()
    private var cachedBaseURL: String?
    private var cachedDeviceId: String?
    private var cachedRefreshRecovery: String?
    private var activeRefreshTask: Task<Bool, Never>?

    let session: URLSession = {
        let config = URLSessionConfiguration.default
        config.httpCookieStorage = HTTPCookieStorage.shared
        config.httpShouldSetCookies = true
        config.httpCookieAcceptPolicy = .always
        config.timeoutIntervalForRequest = 30
        config.timeoutIntervalForResource = 45
        return URLSession(configuration: config)
    }()

    private init() {
        if isAutoUpstreamMode {
            upstreamResolver.warmUpRemoteConfig()
        }
    }

    // MARK: - Device & Fingerprint

    var deviceId: String {
        lock.lock()
        defer { lock.unlock() }
        if let cached = cachedDeviceId { return cached }
        if let saved = UserDefaults.standard.string(forKey: deviceIdKey)?.trimmingCharacters(in: .whitespaces), !saved.isEmpty {
            cachedDeviceId = saved
            return saved
        }
        let generated = UUID().uuidString.replacingOccurrences(of: "-", with: "").lowercased()
        cachedDeviceId = generated
        UserDefaults.standard.set(generated, forKey: deviceIdKey)
        return generated
    }

    func setDeviceId(_ newId: String) {
        let trimmed = newId.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !trimmed.isEmpty else { return }
        lock.lock()
        cachedDeviceId = trimmed
        lock.unlock()
        UserDefaults.standard.set(trimmed, forKey: deviceIdKey)
    }

    var clientFingerprint: String {
        var sysInfo = utsname()
        uname(&sysInfo)
        let model = withUnsafePointer(to: &sysInfo.machine) {
            $0.withMemoryRebound(to: CChar.self, capacity: 1) { String(cString: $0) }
        }
        let sysVer = ProcessInfo.processInfo.operatingSystemVersionString
        let raw = "\(deviceId)|Apple|\(model)|\(sysVer)"
        let digest = SHA256.hash(data: Data(raw.utf8))
        return digest.map { String(format: "%02x", $0) }.joined()
    }

    var refreshRecoveryToken: String {
        lock.lock()
        defer { lock.unlock() }
        if let cached = cachedRefreshRecovery { return cached }
        if let saved = UserDefaults.standard.string(forKey: refreshRecoveryKey)?.trimmingCharacters(in: .whitespaces),
           (32...128).contains(saved.count) {
            cachedRefreshRecovery = saved
            return saved
        }
        let generated = UUID().uuidString.replacingOccurrences(of: "-", with: "").lowercased() +
            String(UUID().uuidString.replacingOccurrences(of: "-", with: "").lowercased().prefix(16))
        cachedRefreshRecovery = generated
        UserDefaults.standard.set(generated, forKey: refreshRecoveryKey)
        return generated
    }

    // MARK: - Hybrid Base URL Management

    func normalizeValidURL(_ raw: String) -> String? {
        let trimmed = raw.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !trimmed.isEmpty else { return nil }
        let withScheme = trimmed.contains("://") ? trimmed : "http://\(trimmed)"
        let formatted = withScheme.hasSuffix("/") ? withScheme : "\(withScheme)/"
        guard let url = URL(string: formatted), url.host != nil else { return nil }
        return formatted
    }

    var baseURLString: String {
        lock.lock()
        defer { lock.unlock() }
        if let cached = cachedBaseURL { return cached }
        let saved = UserDefaults.standard.string(forKey: serverURLKey)
        let resolved = saved.flatMap { normalizeValidURL($0) } ?? Self.defaultUpstream
        cachedBaseURL = resolved
        return resolved
    }

    var originString: String {
        guard let url = URL(string: baseURLString) else { return "https://z4.idlixku.com" }
        let origin = UpstreamResolver.originOf(url)
        return origin.isEmpty ? "https://z4.idlixku.com" : origin
    }

    var isCustomServerLocked: Bool {
        UserDefaults.standard.bool(forKey: customLockedKey)
    }

    var isAutoUpstreamMode: Bool {
        if isCustomServerLocked { return false }
        guard let url = URL(string: baseURLString), let host = url.host else { return true }
        return !UpstreamResolver.isLocalOrPrivateHost(host) && url.port != 5376
    }

    var isBackendMode: Bool {
        !isAutoUpstreamMode
    }

    var upstreamOrigin: String {
        if let url = URL(string: baseURLString),
           let host = url.host,
           !UpstreamResolver.isLocalOrPrivateHost(host),
           url.port != 5376,
           !UpstreamResolver.isBlockedHost(host) {
            return UpstreamResolver.originOf(url)
        }
        if let last = UserDefaults.standard.string(forKey: lastUpstreamKey),
           let norm = UpstreamResolver.normalizeOrigin(last) {
            return norm
        }
        return "https://z4.idlixku.com"
    }

    func setBaseURL(_ raw: String, userInitiated: Bool = true) {
        guard let formatted = normalizeValidURL(raw), let url = URL(string: formatted), let host = url.host else { return }
        let shouldLock: Bool
        if userInitiated {
            shouldLock = UpstreamResolver.isLocalOrPrivateHost(host) ||
                url.port == 5376 ||
                !isKnownOrIdlixHost(host)
        } else {
            shouldLock = false
        }

        lock.lock()
        cachedBaseURL = formatted
        lock.unlock()

        UserDefaults.standard.set(formatted, forKey: serverURLKey)
        UserDefaults.standard.set(shouldLock, forKey: customLockedKey)

        if !shouldLock && !UpstreamResolver.isLocalOrPrivateHost(host) && url.port != 5376 && !UpstreamResolver.isBlockedHost(host) {
            UserDefaults.standard.set(UpstreamResolver.originOf(url), forKey: lastUpstreamKey)
        }
    }

    func setAutoDetectedUpstreamURL(_ raw: String) {
        guard let formatted = normalizeValidURL(raw),
              let url = URL(string: formatted),
              let host = url.host,
              !UpstreamResolver.isLocalOrPrivateHost(host),
              !UpstreamResolver.isBlockedHost(host) else { return }
        let origin = UpstreamResolver.originOf(url)
        lock.lock()
        cachedBaseURL = formatted
        lock.unlock()
        UserDefaults.standard.set(formatted, forKey: serverURLKey)
        UserDefaults.standard.set(origin, forKey: lastUpstreamKey)
        UserDefaults.standard.set(false, forKey: customLockedKey)
    }

    func resetToDirectMode() {
        UserDefaults.standard.set(false, forKey: customLockedKey)
        setBaseURL(Self.defaultUpstream, userInitiated: false)
    }

    func promoteResolvedUpstream(_ finalURL: URL) {
        guard isAutoUpstreamMode,
              let host = finalURL.host,
              !UpstreamResolver.isLocalOrPrivateHost(host),
              !UpstreamResolver.isBlockedHost(host) else { return }
        let currentHost = URL(string: baseURLString)?.host
        if currentHost?.lowercased() == host.lowercased() { return }
        setAutoDetectedUpstreamURL("\(UpstreamResolver.originOf(finalURL))/")
    }

    private func isKnownOrIdlixHost(_ host: String) -> Bool {
        let lower = host.lowercased()
        if lower.contains("idlix") { return true }
        return upstreamResolver.readCachedMirrors().contains { mirror in
            URL(string: mirror)?.host?.lowercased() == lower
        }
    }

    // MARK: - Proxied URLs (Backend API Mode)

    func proxiedHLSURL(for rawURL: String) -> URL? {
        guard isBackendMode else { return URL(string: rawURL) }
        var comps = URLComponents(string: "\(originString)/api/proxy/hls")
        comps?.queryItems = [URLQueryItem(name: "url", value: rawURL)]
        return comps?.url
    }

    func proxiedSubtitleURL(for rawURL: String) -> URL? {
        if rawURL.hasPrefix("file://") { return URL(string: rawURL) }
        guard isBackendMode else { return URL(string: rawURL) }
        var comps = URLComponents(string: "\(originString)/api/proxy/subtitle")
        comps?.queryItems = [URLQueryItem(name: "url", value: rawURL)]
        return comps?.url
    }

    // MARK: - Request Execution

    func rawRequest(
        path: String,
        method: String = "GET",
        queryItems: [URLQueryItem]? = nil,
        body: Data? = nil,
        extraHeaders: [String: String] = [:],
        absoluteURL: URL? = nil,
        allowAuthRetry: Bool = true,
        allowFailover: Bool = true
    ) async throws -> (Data, HTTPURLResponse) {
        let targetURL: URL
        if let absoluteURL {
            targetURL = absoluteURL
        } else {
            let trimmed = path.hasPrefix("/") ? String(path.dropFirst()) : path
            guard var comps = URLComponents(string: "\(baseURLString)\(trimmed)") else {
                throw IdlixAPIError.invalidURL
            }
            if let queryItems, !queryItems.isEmpty {
                comps.queryItems = queryItems
            }
            guard let built = comps.url else { throw IdlixAPIError.invalidURL }
            targetURL = built
        }

        let req = buildURLRequest(url: targetURL, method: method, body: body, extraHeaders: extraHeaders)

        var data: Data
        var httpResponse: HTTPURLResponse

        do {
            let (d, r) = try await session.data(for: req)
            guard let http = r as? HTTPURLResponse else {
                throw IdlixAPIError.networkError("Respons server tidak valid.")
            }
            data = d
            httpResponse = http
        } catch {
            if allowFailover && isAutoUpstreamMode && targetURL.path.hasPrefix("/api/") {
                let reqOrigin = UpstreamResolver.originOf(targetURL)
                if let newOrigin = await upstreamResolver.discoverWorkingUpstream(currentOrigin: upstreamOrigin, excludeOrigin: reqOrigin) {
                    setAutoDetectedUpstreamURL(newOrigin)
                    if let rebuilt = rebuildURL(targetURL, withOrigin: newOrigin) {
                        return try await rawRequest(
                            path: path,
                            method: method,
                            queryItems: queryItems,
                            body: body,
                            extraHeaders: extraHeaders,
                            absoluteURL: rebuilt,
                            allowAuthRetry: allowAuthRetry,
                            allowFailover: false
                        )
                    }
                }
            }
            throw IdlixAPIError.networkError(error.localizedDescription)
        }

        let finalURL = httpResponse.url ?? targetURL
        cookieStore.captureSetCookieDid(from: httpResponse, requestURL: finalURL) { serverDid in
            self.setDeviceId(serverDid)
        }

        let contentType = httpResponse.value(forHTTPHeaderField: "Content-Type")
        let isHTML = UpstreamResolver.isHTMLContentType(contentType)

        // Promote redirected origin if healthy
        if (200...299).contains(httpResponse.statusCode) && !isHTML && isAutoUpstreamMode {
            promoteResolvedUpstream(finalURL)
        }

        // Handle 301 redirect POST->GET into 404/405
        if method.uppercased() != "GET" &&
            (httpResponse.statusCode == 404 || httpResponse.statusCode == 405) &&
            isAutoUpstreamMode &&
            finalURL.host?.lowercased() != targetURL.host?.lowercased() &&
            allowFailover {
            promoteResolvedUpstream(finalURL)
            let redirectedOrigin = UpstreamResolver.originOf(finalURL)
            if let rebuilt = rebuildURL(targetURL, withOrigin: redirectedOrigin) {
                return try await rawRequest(
                    path: path,
                    method: method,
                    queryItems: queryItems,
                    body: body,
                    extraHeaders: extraHeaders,
                    absoluteURL: rebuilt,
                    allowAuthRetry: allowAuthRetry,
                    allowFailover: false
                )
            }
        }

        // Auto failover on 5xx or HTML block page
        if allowFailover && isAutoUpstreamMode && targetURL.path.hasPrefix("/api/") &&
            ((500...599).contains(httpResponse.statusCode) || isHTML) {
            let reqOrigin = UpstreamResolver.originOf(targetURL)
            if let newOrigin = await upstreamResolver.discoverWorkingUpstream(currentOrigin: upstreamOrigin, excludeOrigin: reqOrigin) {
                setAutoDetectedUpstreamURL(newOrigin)
                if let rebuilt = rebuildURL(targetURL, withOrigin: newOrigin) {
                    return try await rawRequest(
                        path: path,
                        method: method,
                        queryItems: queryItems,
                        body: body,
                        extraHeaders: extraHeaders,
                        absoluteURL: rebuilt,
                        allowAuthRetry: allowAuthRetry,
                        allowFailover: false
                    )
                }
            }
        }

        // Automatic 401 token refresh
        let reqPath = targetURL.path
        let canRefresh = allowAuthRetry &&
            httpResponse.statusCode == 401 &&
            !reqPath.hasSuffix("/api/auth/login") &&
            !reqPath.hasSuffix("/api/auth/register") &&
            !reqPath.hasSuffix("/api/auth/refresh") &&
            !reqPath.hasSuffix("/api/auth/logout") &&
            cookieStore.hasAuthCookies(for: targetURL)

        if canRefresh {
            let refreshed = await refreshAuthToken(forOrigin: UpstreamResolver.originOf(finalURL))
            if refreshed {
                return try await rawRequest(
                    path: path,
                    method: method,
                    queryItems: queryItems,
                    body: body,
                    extraHeaders: extraHeaders,
                    absoluteURL: targetURL,
                    allowAuthRetry: false,
                    allowFailover: allowFailover
                )
            }
        }

        return (data, httpResponse)
    }

    func requestJSON<T: Decodable>(
        _ type: T.Type,
        path: String,
        method: String = "GET",
        queryItems: [URLQueryItem]? = nil,
        body: Encodable? = nil,
        extraHeaders: [String: String] = [:],
        absoluteURL: URL? = nil
    ) async throws -> T {
        let bodyData = try body.map { try encoder.encode($0) }
        let (data, http) = try await rawRequest(
            path: path,
            method: method,
            queryItems: queryItems,
            body: bodyData,
            extraHeaders: extraHeaders,
            absoluteURL: absoluteURL
        )
        guard (200...299).contains(http.statusCode) else {
            let apiErr = try? decoder.decode(ApiErrorResponse.self, from: data)
            let msg = apiErr?.effectiveMessage.isEmpty == false ? apiErr!.effectiveMessage : "HTTP \(http.statusCode)"
            throw IdlixAPIError.httpError(statusCode: http.statusCode, message: msg, errorResponse: apiErr)
        }
        do {
            return try decoder.decode(T.self, from: data)
        } catch {
            throw IdlixAPIError.decodingError(error.localizedDescription)
        }
    }

    private func buildURLRequest(url: URL, method: String, body: Data?, extraHeaders: [String: String]) -> URLRequest {
        var req = URLRequest(url: url)
        req.httpMethod = method
        req.httpBody = body

        let hostOrigin = UpstreamResolver.originOf(url)
        req.setValue("application/json, text/plain, */*", forHTTPHeaderField: "Accept")
        if body != nil {
            req.setValue("application/json", forHTTPHeaderField: "Content-Type")
        }
        req.setValue(Self.defaultUserAgent, forHTTPHeaderField: "User-Agent")
        req.setValue("\(hostOrigin)/", forHTTPHeaderField: "Referer")
        req.setValue(hostOrigin, forHTTPHeaderField: "Origin")

        let path = url.path
        if path.contains("/api/auth/") {
            req.setValue(Self.clientVersionHeader, forHTTPHeaderField: "X-Client-Version")
        }
        if path.hasSuffix("/api/auth/login") || path.hasSuffix("/api/auth/register") {
            req.setValue(clientFingerprint, forHTTPHeaderField: "X-Client-Fp")
        }

        for (k, v) in extraHeaders {
            req.setValue(v, forHTTPHeaderField: k)
        }

        let activeHost = URL(string: baseURLString)?.host?.lowercased()
        let urlHost = url.host?.lowercased() ?? ""
        if urlHost == activeHost || urlHost.contains("idlix") || path.contains("/api/watch/") || path.contains("/api/auth/") {
            cookieStore.ensureCookieIfMissing(for: url, name: "did", value: deviceId)
        }

        return req
    }

    private func rebuildURL(_ url: URL, withOrigin origin: String) -> URL? {
        guard let originURL = URL(string: origin),
              var comps = URLComponents(url: url, resolvingAgainstBaseURL: false) else { return nil }
        comps.scheme = originURL.scheme
        comps.host = originURL.host
        comps.port = originURL.port
        return comps.url
    }

    private func refreshAuthToken(forOrigin origin: String) async -> Bool {
        lock.lock()
        if let existing = activeRefreshTask {
            lock.unlock()
            return await existing.value
        }
        let task = Task<Bool, Never> {
            guard let refreshURL = URL(string: "\(origin)/api/auth/refresh?bootstrap=0") else { return false }
            var req = URLRequest(url: refreshURL)
            req.httpMethod = "POST"
            req.httpBody = "{}".data(using: .utf8)
            req.setValue("application/json", forHTTPHeaderField: "Content-Type")
            req.setValue(Self.defaultUserAgent, forHTTPHeaderField: "User-Agent")
            req.setValue("\(origin)/", forHTTPHeaderField: "Referer")
            req.setValue(origin, forHTTPHeaderField: "Origin")
            req.setValue(Self.clientVersionHeader, forHTTPHeaderField: "X-Client-Version")
            req.setValue(self.refreshRecoveryToken, forHTTPHeaderField: "X-Refresh-Recovery")

            do {
                let (data, resp) = try await self.session.data(for: req)
                guard let http = resp as? HTTPURLResponse else { return false }
                if (200...299).contains(http.statusCode) {
                    self.cookieStore.persistCookies()
                    return true
                }
                let apiErr = try? self.decoder.decode(ApiErrorResponse.self, from: data)
                if http.statusCode == 409 && apiErr?.code == "REFRESH_RACE" {
                    try? await Task.sleep(nanoseconds: 150_000_000)
                    if let meURL = URL(string: "\(origin)/api/auth/me") {
                        var meReq = URLRequest(url: meURL)
                        meReq.setValue(Self.clientVersionHeader, forHTTPHeaderField: "X-Client-Version")
                        if let (_, meResp) = try? await self.session.data(for: meReq),
                           let meHttp = meResp as? HTTPURLResponse,
                           (200...299).contains(meHttp.statusCode) {
                            return true
                        }
                    }
                }
                if http.statusCode == 401 {
                    self.cookieStore.clearAuthCookies()
                }
            } catch {
                return false
            }
            return false
        }
        activeRefreshTask = task
        lock.unlock()

        let result = await task.value
        lock.lock()
        activeRefreshTask = nil
        lock.unlock()
        return result
    }

    // MARK: - Connection Test & LAN Auto-Detection

    func testConnection(targetURL: String) async -> Result<String, Error> {
        guard let formatted = normalizeValidURL(targetURL),
              let url = URL(string: "\(formatted)api/movies?page=1&limit=1") else {
            return .failure(IdlixAPIError.invalidURL)
        }
        let start = Date()
        do {
            var req = URLRequest(url: url)
            req.timeoutInterval = 8
            req.setValue(Self.defaultUserAgent, forHTTPHeaderField: "User-Agent")
            req.setValue("application/json", forHTTPHeaderField: "Accept")
            let (data, resp) = try await session.data(for: req)
            let elapsedMs = Int(Date().timeIntervalSince(start) * 1000)
            guard let http = resp as? HTTPURLResponse else {
                return .failure(IdlixAPIError.networkError("Respons tidak valid"))
            }
            guard (200...299).contains(http.statusCode) else {
                return .failure(IdlixAPIError.networkError("HTTP \(http.statusCode)"))
            }
            let count = (try? decoder.decode(MovieListResponse.self, from: data))?.data.count ?? 0
            return .success("Terhubung (\(elapsedMs)ms, \(count) item)")
        } catch {
            return .failure(error)
        }
    }

    func autoDetectServer() async -> Result<String, Error> {
        let localCandidates = ["http://127.0.0.1:5376", "http://localhost:5376"]
        for c in localCandidates {
            if await probeHealth(c) { return .success(c) }
        }

        let subnets = activeIPv4Subnets()
        var scanList: [String] = []
        for subnet in subnets {
            for i in 1...254 {
                scanList.append("http://\(subnet).\(i):5376")
            }
        }

        if !scanList.isEmpty {
            let found = await withTaskGroup(of: String?.self) { group -> String? in
                for chunkStart in stride(from: 0, to: scanList.count, by: 32) {
                    let end = min(chunkStart + 32, scanList.count)
                    for idx in chunkStart..<end {
                        let candidate = scanList[idx]
                        group.addTask {
                            await self.probeHealth(candidate) ? candidate : nil
                        }
                    }
                    for await res in group {
                        if let res {
                            group.cancelAll()
                            return res
                        }
                    }
                }
                return nil
            }
            if let found { return .success(found) }
        }

        if let mirror = await upstreamResolver.discoverWorkingUpstream(currentOrigin: upstreamOrigin, forceRefreshRemote: true) {
            return .success(mirror)
        }

        return .failure(IdlixAPIError.networkError("Server lokal (:5376) maupun mirror IDLIX aktif tidak ditemukan."))
    }

    private func probeHealth(_ base: String) async -> Bool {
        let clean = base.hasSuffix("/") ? base : "\(base)/"
        guard let url = URL(string: "\(clean)health") else { return false }
        let config = URLSessionConfiguration.ephemeral
        config.timeoutIntervalForRequest = 0.6
        config.timeoutIntervalForResource = 0.8
        let s = URLSession(configuration: config)
        guard let (data, resp) = try? await s.data(from: url),
              let http = resp as? HTTPURLResponse,
              (200...299).contains(http.statusCode),
              let text = String(data: data, encoding: .utf8) else { return false }
        return text.contains("\"status\":\"ok\"") || text.contains("targetUrl") || text.contains("idlix")
    }

    private func activeIPv4Subnets() -> [String] {
        var subnets: Set<String> = []
        var ifaddr: UnsafeMutablePointer<ifaddrs>?
        guard getifaddrs(&ifaddr) == 0, let firstAddr = ifaddr else { return [] }
        defer { freeifaddrs(ifaddr) }

        var ptr: UnsafeMutablePointer<ifaddrs>? = firstAddr
        while let current = ptr {
            let addr = current.pointee.ifa_addr
            if addr?.pointee.sa_family == UInt8(AF_INET) {
                var hostname = [CChar](repeating: 0, count: Int(NI_MAXHOST))
                getnameinfo(addr, socklen_t(addr!.pointee.sa_len), &hostname, socklen_t(hostname.count), nil, 0, NI_NUMERICHOST)
                let ip = String(cString: hostname)
                if !ip.hasPrefix("127.") && !ip.hasPrefix("169.254.") {
                    let parts = ip.split(separator: ".")
                    if parts.count == 4 {
                        subnets.insert("\(parts[0]).\(parts[1]).\(parts[2])")
                    }
                }
            }
            ptr = current.pointee.ifa_next
        }
        return Array(subnets)
    }
}
