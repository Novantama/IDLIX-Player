import Foundation

struct ParsedUpstreamConfig: Equatable {
    let primary: String?
    let mirrors: [String]
}

enum ReleaseIniParser {
    static func parseUpstream(_ content: String) -> ParsedUpstreamConfig? {
        var inUpstream = false
        var primary: String?
        var mirrors: [String] = []

        let lines = content.components(separatedBy: .newlines)
        for rawLine in lines {
            let line = rawLine.trimmingCharacters(in: .whitespacesAndNewlines)
            if line.isEmpty || line.hasPrefix("#") || line.hasPrefix(";") {
                continue
            }
            if line.hasPrefix("[") && line.hasSuffix("]") {
                let section = line.dropFirst().dropLast().trimmingCharacters(in: .whitespaces).lowercased()
                inUpstream = (section == "upstream")
                continue
            }
            guard inUpstream, let eqIndex = line.firstIndex(of: "=") else { continue }
            let key = line[..<eqIndex].trimmingCharacters(in: .whitespaces).lowercased()
            let value = line[line.index(after: eqIndex)...].trimmingCharacters(in: .whitespaces)
            if key == "primary" {
                primary = UpstreamResolver.normalizeOrigin(value)
            } else if key == "mirrors" {
                let parsed = value
                    .split(separator: ",")
                    .compactMap { UpstreamResolver.normalizeOrigin(String($0)) }
                mirrors.append(contentsOf: parsed)
            }
        }

        var ordered: [String] = []
        if let primary, !ordered.contains(primary) {
            ordered.append(primary)
        }
        for m in mirrors where !ordered.contains(m) {
            ordered.append(m)
        }

        guard !ordered.isEmpty else { return nil }
        return ParsedUpstreamConfig(primary: primary ?? ordered.first, mirrors: ordered)
    }
}

final class UpstreamResolver {
    static let defaultUpstreamCandidates: [String] = [
        "https://z4.idlixku.com",
        "https://z3.idlixku.com",
        "https://z5.idlixku.com",
        "https://z2.idlixku.com",
        "https://z6.idlixku.com",
        "https://z1.idlixku.com",
        "https://idlixku.com"
    ]

    static let blockKeywords: [String] = [
        "internet-positif",
        "internetpositif",
        "trustpositif",
        "kominfo",
        "nawala",
        "uzone",
        "blockpage",
        "lamanlabuh",
        "mercusuar",
        "positif.telkomsel",
        "aduankonten"
    ]

    private let mirrorsKey = "idlix_cached_upstream_mirrors"
    private let remoteTTL: TimeInterval = 30 * 60
    private let failureCooldown: TimeInterval = 20
    private var lastRemoteFetch: Date?
    private var lastFailedAt: Date?
    private var inMemoryMirrors: [String] = []
    private let lock = NSLock()

    static func originOf(_ url: URL) -> String {
        guard let scheme = url.scheme?.lowercased(), let host = url.host else { return "" }
        let defaultPort = (scheme == "https") ? 443 : 80
        let portSuffix: String
        if let port = url.port, port != defaultPort {
            portSuffix = ":\(port)"
        } else {
            portSuffix = ""
        }
        return "\(scheme)://\(host)\(portSuffix)"
    }

    static func normalizeOrigin(_ raw: String) -> String? {
        let trimmed = raw.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !trimmed.isEmpty else { return nil }
        let withScheme = trimmed.contains("://") ? trimmed : "https://\(trimmed)"
        guard let url = URL(string: withScheme), url.host != nil else { return nil }
        let origin = originOf(url)
        return origin.isEmpty ? nil : origin
    }

    static func isBlockedHost(_ host: String) -> Bool {
        let lower = host.lowercased()
        return blockKeywords.contains { lower.contains($0) }
    }

    static func isLocalOrPrivateHost(_ host: String) -> Bool {
        let lower = host
            .trimmingCharacters(in: .whitespacesAndNewlines)
            .lowercased()
            .trimmingCharacters(in: CharacterSet(charactersIn: "[]"))
        guard !lower.isEmpty else { return false }
        if lower == "localhost" || lower == "::1" || lower == "0.0.0.0" { return true }
        if lower.hasSuffix(".local") || lower.hasSuffix(".lan") || lower.hasSuffix(".home") { return true }
        if !lower.contains(".") && !lower.contains(":") { return true }

        let parts = lower.split(separator: ".").compactMap { Int($0) }
        if parts.count == 4 && parts.allSatisfy({ (0...255).contains($0) }) {
            let first = parts[0]
            let second = parts[1]
            if first == 127 { return true }
            if first == 10 { return true }
            if first == 192 && second == 168 { return true }
            if first == 169 && second == 254 { return true }
            if first == 172 && (16...31).contains(second) { return true }
        }
        return false
    }

    static func isHTMLContentType(_ contentType: String?) -> Bool {
        guard let contentType else { return false }
        return contentType.lowercased().contains("text/html")
    }

    static func generateSiblingOrigins(_ origin: String) -> [String] {
        guard let normalized = normalizeOrigin(origin),
              let url = URL(string: normalized),
              let scheme = url.scheme,
              let host = url.host else { return [] }

        guard let regex = try? NSRegularExpression(pattern: "^([a-z]+)(\\d+)\\.(.+)$", options: .caseInsensitive),
              let match = regex.firstMatch(in: host, range: NSRange(host.startIndex..., in: host)),
              let prefixRange = Range(match.range(at: 1), in: host),
              let numRange = Range(match.range(at: 2), in: host),
              let rootRange = Range(match.range(at: 3), in: host),
              let currentNum = Int(host[numRange]) else { return [] }

        let prefix = String(host[prefixRange])
        let rootDomain = String(host[rootRange])
        let defaultPort = (scheme.lowercased() == "https") ? 443 : 80
        let portSuffix: String
        if let port = url.port, port != defaultPort {
            portSuffix = ":\(port)"
        } else {
            portSuffix = ""
        }

        var nums: [Int] = []
        func appendUnique(_ n: Int) {
            if n >= 1 && n != currentNum && !nums.contains(n) {
                nums.append(n)
            }
        }
        appendUnique(currentNum + 1)
        appendUnique(currentNum - 1)
        for n in 1...6 { appendUnique(n) }

        var results = nums.map { "\(scheme)://\(prefix)\($0).\(rootDomain)\(portSuffix)" }
        results.append("\(scheme)://\(rootDomain)\(portSuffix)")
        return results
    }

    func readCachedMirrors() -> [String] {
        let raw = UserDefaults.standard.string(forKey: mirrorsKey) ?? ""
        return raw.split(separator: ",").compactMap { Self.normalizeOrigin(String($0)) }
    }

    private func saveCachedMirrors(_ mirrors: [String]) {
        UserDefaults.standard.set(mirrors.joined(separator: ","), forKey: mirrorsKey)
    }

    @discardableResult
    func ingestRemoteIni(_ iniContent: String) -> [String] {
        guard let parsed = ReleaseIniParser.parseUpstream(iniContent) else { return [] }
        var valid: [String] = []
        for m in parsed.mirrors {
            guard let norm = Self.normalizeOrigin(m),
                  let host = URL(string: norm)?.host,
                  !Self.isBlockedHost(host),
                  !Self.isLocalOrPrivateHost(host),
                  !valid.contains(norm) else { continue }
            valid.append(norm)
        }
        if !valid.isEmpty {
            lock.lock()
            inMemoryMirrors = valid
            lastRemoteFetch = Date()
            lock.unlock()
            saveCachedMirrors(valid)
        }
        return valid
    }

    func buildCandidateOrigins(currentOrigin: String? = nil, excludeOrigin: String? = nil) -> [String] {
        let excludedNorm = excludeOrigin.flatMap { Self.normalizeOrigin($0)?.lowercased() }
        var ordered: [String] = []
        var seen: Set<String> = []

        func addIfValid(_ raw: String?) {
            guard let raw, let norm = Self.normalizeOrigin(raw) else { return }
            let key = norm.lowercased()
            if let excludedNorm, key == excludedNorm { return }
            if seen.contains(key) { return }
            guard let host = URL(string: norm)?.host,
                  !Self.isBlockedHost(host),
                  !Self.isLocalOrPrivateHost(host) else { return }
            seen.insert(key)
            ordered.append(norm)
        }

        lock.lock()
        let remote = inMemoryMirrors
        lock.unlock()

        remote.forEach { addIfValid($0) }
        readCachedMirrors().forEach { addIfValid($0) }
        addIfValid(currentOrigin)
        Self.defaultUpstreamCandidates.forEach { addIfValid($0) }

        let seeds = [currentOrigin.flatMap { Self.normalizeOrigin($0) }, remote.first ?? readCachedMirrors().first].compactMap { $0 }
        for seed in seeds {
            Self.generateSiblingOrigins(seed).forEach { addIfValid($0) }
        }

        return ordered
    }

    func discoverWorkingUpstream(currentOrigin: String? = nil, excludeOrigin: String? = nil, forceRefreshRemote: Bool = false) async -> String? {
        lock.lock()
        if !forceRefreshRemote, let failed = lastFailedAt, Date().timeIntervalSince(failed) < failureCooldown {
            lock.unlock()
            return nil
        }
        let shouldFetchRemote = forceRefreshRemote || lastRemoteFetch == nil || Date().timeIntervalSince(lastRemoteFetch!) >= remoteTTL
        lock.unlock()

        let remoteTask: Task<[String], Never>? = shouldFetchRemote ? Task {
            await fetchRemoteMirrors()
        } : nil

        let stage1 = buildCandidateOrigins(currentOrigin: currentOrigin, excludeOrigin: excludeOrigin)
        if let winner = await raceCandidates(stage1) {
            remoteTask?.cancel()
            lock.lock()
            lastFailedAt = nil
            lock.unlock()
            return winner.hasSuffix("/") ? winner : "\(winner)/"
        }

        if let remoteTask {
            let fetched = await remoteTask.value
            if !fetched.isEmpty {
                let stage1Set = Set(stage1.map { $0.lowercased() })
                var stage2: [String] = []
                for m in fetched {
                    if !stage1Set.contains(m.lowercased()) && !stage2.contains(m) {
                        stage2.append(m)
                    }
                    for sib in Self.generateSiblingOrigins(m) {
                        if !stage1Set.contains(sib.lowercased()) && !stage2.contains(sib) {
                            stage2.append(sib)
                        }
                    }
                }
                if let winner = await raceCandidates(stage2) {
                    lock.lock()
                    lastFailedAt = nil
                    lock.unlock()
                    return winner.hasSuffix("/") ? winner : "\(winner)/"
                }
            }
        }

        lock.lock()
        lastFailedAt = Date()
        lock.unlock()
        return nil
    }

    func warmUpRemoteConfig() {
        lock.lock()
        let isStale = lastRemoteFetch == nil || Date().timeIntervalSince(lastRemoteFetch!) >= remoteTTL
        lock.unlock()
        guard isStale else { return }
        Task.detached(priority: .utility) { [weak self] in
            _ = await self?.fetchRemoteMirrors()
        }
    }

    private func fetchRemoteMirrors() async -> [String] {
        let ts = Int(Date().timeIntervalSince1970 * 1000)
        let endpoints = [
            "https://api.github.com/repos/Novantama/IDLIX-Player/contents/releases.ini",
            "https://raw.githubusercontent.com/Novantama/IDLIX-Player/main/releases.ini?nocache=\(ts)"
        ]
        let config = URLSessionConfiguration.ephemeral
        config.timeoutIntervalForRequest = 5
        config.timeoutIntervalForResource = 6
        let session = URLSession(configuration: config)

        for endpoint in endpoints {
            guard let url = URL(string: endpoint) else { continue }
            var req = URLRequest(url: url)
            if endpoint.contains("api.github.com") {
                req.setValue("application/vnd.github.v3.raw", forHTTPHeaderField: "Accept")
            }
            req.setValue("Idlix-iOS/2.0.4", forHTTPHeaderField: "User-Agent")
            if let (data, resp) = try? await session.data(for: req),
               let http = resp as? HTTPURLResponse,
               (200...299).contains(http.statusCode),
               let text = String(data: data, encoding: .utf8),
               text.lowercased().contains("[upstream]") || text.lowercased().contains("[mobile]") {
                let mirrors = ingestRemoteIni(text)
                if !mirrors.isEmpty { return mirrors }
            }
        }
        return []
    }

    private func raceCandidates(_ candidates: [String]) async -> String? {
        guard !candidates.isEmpty else { return nil }
        return await withTaskGroup(of: String?.self) { group in
            for candidate in candidates {
                group.addTask {
                    await self.probeOrigin(candidate)
                }
            }
            for await result in group {
                if let winner = result {
                    group.cancelAll()
                    return winner
                }
            }
            return nil
        }
    }

    private func probeOrigin(_ origin: String) async -> String? {
        guard let norm = Self.normalizeOrigin(origin),
              let url = URL(string: "\(norm)/api/movies?page=1&limit=1") else { return nil }
        let config = URLSessionConfiguration.ephemeral
        config.timeoutIntervalForRequest = 4.0
        config.timeoutIntervalForResource = 5.0
        let session = URLSession(configuration: config)
        var req = URLRequest(url: url)
        req.setValue("Mozilla/5.0 (iPhone; CPU iPhone OS 17_0 like Mac OS X) AppleWebKit/605.1.15", forHTTPHeaderField: "User-Agent")
        req.setValue("application/json, text/plain, */*", forHTTPHeaderField: "Accept")
        do {
            let (data, resp) = try await session.data(for: req)
            guard let http = resp as? HTTPURLResponse, (200...299).contains(http.statusCode) else { return nil }
            let finalURL = http.url ?? url
            guard let host = finalURL.host,
                  !Self.isBlockedHost(host),
                  !Self.isLocalOrPrivateHost(host),
                  !Self.isHTMLContentType(http.value(forHTTPHeaderField: "Content-Type")) else { return nil }
            if let parsed = try? JSONDecoder().decode(MovieListResponse.self, from: data), !parsed.data.isEmpty {
                return Self.originOf(finalURL)
            }
            return nil
        } catch {
            return nil
        }
    }
}
