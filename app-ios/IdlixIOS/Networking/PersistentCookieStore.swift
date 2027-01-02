import Foundation
import WebKit

final class PersistentCookieStore {
    static let shared = PersistentCookieStore()

    private let storageKey = "idlix_persisted_cookies_v1"
    private let storage = HTTPCookieStorage.shared
    private let lock = NSLock()

    private init() {
        restoreCookies()
    }

    private func restoreCookies() {
        guard let raw = UserDefaults.standard.array(forKey: storageKey) as? [[String: Any]] else { return }
        for dict in raw {
            var props: [HTTPCookiePropertyKey: Any] = [:]
            for (k, v) in dict {
                props[HTTPCookiePropertyKey(k)] = v
            }
            if let cookie = HTTPCookie(properties: props) {
                storage.setCookie(cookie)
            }
        }
    }

    func persistCookies() {
        lock.lock()
        defer { lock.unlock() }
        let cookies = storage.cookies ?? []
        let serialized: [[String: Any]] = cookies.compactMap { cookie in
            guard let props = cookie.properties else { return nil }
            var dict: [String: Any] = [:]
            for (k, v) in props {
                if v is String || v is NSNumber || v is Date {
                    dict[k.rawValue] = v
                }
            }
            return dict
        }
        UserDefaults.standard.set(serialized, forKey: storageKey)
    }

    func upsertCookie(for url: URL, name: String, value: String) {
        guard let host = url.host, !value.isEmpty else { return }
        var props: [HTTPCookiePropertyKey: Any] = [
            .domain: host,
            .path: "/",
            .name: name,
            .value: value,
            .secure: (url.scheme?.lowercased() == "https") ? "TRUE" : "FALSE",
            .expires: Date().addingTimeInterval(60 * 60 * 24 * 365)
        ]
        if url.scheme?.lowercased() != "https" {
            props.removeValue(forKey: .secure)
        }
        if let cookie = HTTPCookie(properties: props) {
            storage.setCookie(cookie)
            persistCookies()
        }
    }

    func ensureCookieIfMissing(for url: URL, name: String, value: String) {
        guard !value.isEmpty else { return }
        let existing = storage.cookies(for: url)?.first(where: { $0.name == name })
        if existing == nil {
            upsertCookie(for: url, name: name, value: value)
        }
    }

    func hasAuthCookies(for url: URL) -> Bool {
        let cookies = storage.cookies(for: url) ?? []
        let authNames = ["access_token", "refresh_token", "session", "token", "auth", "sid", "idlix_session"]
        return cookies.contains { cookie in
            let lower = cookie.name.lowercased()
            return authNames.contains(where: { lower.contains($0) }) && !cookie.value.isEmpty
        }
    }

    func cookieSnapshot(for url: URL) -> String {
        let cookies = (storage.cookies(for: url) ?? []).sorted { $0.name < $1.name }
        return cookies.map { "\($0.name)=\($0.value)" }.joined(separator: ";")
    }

    func clearAuthCookies() {
        let cookies = storage.cookies ?? []
        for cookie in cookies where cookie.name.lowercased() != "did" {
            storage.deleteCookie(cookie)
        }
        persistCookies()
    }

    func captureSetCookieDid(from response: HTTPURLResponse, requestURL: URL, onDidFound: (String) -> Void) {
        for (key, value) in response.allHeaderFields {
            guard let k = key as? String, k.lowercased() == "set-cookie",
                  let v = value as? String else { continue }
            if let regex = try? NSRegularExpression(pattern: "did=([a-fA-F0-9]{20,64})"),
               let match = regex.firstMatch(in: v, range: NSRange(v.startIndex..., in: v)),
               let range = Range(match.range(at: 1), in: v) {
                let serverDid = String(v[range])
                if !serverDid.isEmpty {
                    onDidFound(serverDid)
                    upsertCookie(for: requestURL, name: "did", value: serverDid)
                }
            }
        }
        persistCookies()
    }

    @MainActor
    func syncCookiesToWKWebView(originURL: URL, deviceId: String) async {
        let wkStore = WKWebsiteDataStore.default().httpCookieStore
        let cookies = storage.cookies(for: originURL) ?? []
        for cookie in cookies {
            await wkStore.setCookie(cookie)
        }
        if let host = originURL.host, !deviceId.isEmpty {
            let props: [HTTPCookiePropertyKey: Any] = [
                .domain: host,
                .path: "/",
                .name: "did",
                .value: deviceId,
                .expires: Date().addingTimeInterval(60 * 60 * 24 * 365)
            ]
            if let didCookie = HTTPCookie(properties: props) {
                await wkStore.setCookie(didCookie)
            }
        }
    }
}
