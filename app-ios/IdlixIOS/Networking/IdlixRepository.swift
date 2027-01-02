import Foundation

final class IdlixRepository {
    static let shared = IdlixRepository()

    private let api = IdlixAPIClient.shared
    private let cacheTTL: TimeInterval = 60 * 60
    private var playbackCache: [String: (ResolvedPlayback, Date)] = [:]
    private let lock = NSLock()

    func clearPlaybackCache() {
        lock.lock()
        playbackCache.removeAll()
        lock.unlock()
    }

    private func cacheKey(contentType: String, contentId: String) async -> String {
        let userId = await MainActor.run { AuthRepository.shared.currentUser?.id ?? "guest" }
        return "\(userId):\(contentType):\(contentId)"
    }

    // MARK: - Catalog & Discovery

    func getMovies(page: Int = 1, limit: Int = 20, sort: String? = nil, genre: String? = nil) async throws -> MovieListResponse {
        var items = [
            URLQueryItem(name: "page", value: String(page)),
            URLQueryItem(name: "limit", value: String(limit))
        ]
        if let sort, !sort.isEmpty { items.append(URLQueryItem(name: "sort", value: sort)) }
        if let genre, !genre.isEmpty { items.append(URLQueryItem(name: "genre", value: genre)) }
        return try await api.requestJSON(MovieListResponse.self, path: "api/movies", queryItems: items)
    }

    func getSeries(page: Int = 1, limit: Int = 20, sort: String? = nil, genre: String? = nil) async throws -> SeriesListResponse {
        var items = [
            URLQueryItem(name: "page", value: String(page)),
            URLQueryItem(name: "limit", value: String(limit))
        ]
        if let sort, !sort.isEmpty { items.append(URLQueryItem(name: "sort", value: sort)) }
        if let genre, !genre.isEmpty { items.append(URLQueryItem(name: "genre", value: genre)) }
        return try await api.requestJSON(SeriesListResponse.self, path: "api/series", queryItems: items)
    }

    func getGenres() async -> [Genre] {
        (try? await api.requestJSON(GenreListResponse.self, path: "api/genres").data) ?? []
    }

    func getMovieDetail(slug: String) async -> MovieDetail? {
        try? await api.requestJSON(MovieDetail.self, path: "api/movies/\(slug)")
    }

    func getSeriesDetail(slug: String) async -> SeriesDetail? {
        try? await api.requestJSON(SeriesDetail.self, path: "api/series/\(slug)")
    }

    func getEpisodeDetail(slug: String, season: Int, episode: Int) async -> EpisodeResponse? {
        try? await api.requestJSON(EpisodeResponse.self, path: "api/series/\(slug)/season/\(season)/episode/\(episode)")
    }

    func search(query: String) async -> [SearchResultItem] {
        let trimmed = query.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !trimmed.isEmpty else { return [] }
        return (try? await api.requestJSON(
            SearchResponse.self,
            path: "api/search",
            queryItems: [URLQueryItem(name: "q", value: trimmed)]
        ).results) ?? []
    }

    func getHomepageCurated() async -> (hero: [MovieItem], trendingPool: [MovieItem], rows: [CuratedRow]) {
        guard let body = try? await api.requestJSON(
            HomepageResponse.self,
            path: "api/homepage",
            queryItems: [URLQueryItem(name: "view", value: "web-v1")]
        ) else {
            return ([], [], [])
        }
        let allSections = body.above + body.below
        var heroItems: [MovieItem] = []
        var trendingPool: [MovieItem] = []
        var rows: [CuratedRow] = []
        let supportedTypes: Set<String> = ["latest_movies", "latest_series", "collection", "network", "latest_episodes"]

        for section in allSections {
            let mapped = section.data.compactMap { $0.toMovieItem() }
            if mapped.isEmpty { continue }
            let sType = section.type.lowercased()
            if sType.contains("featured") || sType.contains("hero") {
                heroItems.append(contentsOf: mapped)
            } else if sType == "trending" || sType == "tmdb_trending" {
                trendingPool.append(contentsOf: mapped)
            } else if supportedTypes.contains(sType) {
                let rowTitle: String = {
                    if let t = section.title?.trimmingCharacters(in: .whitespaces), !t.isEmpty { return t }
                    switch sType {
                    case "latest_movies": return "Film Baru Rilis"
                    case "latest_series": return "Serial Baru Rilis"
                    case "latest_episodes": return "Episode Terbaru"
                    case "collection": return "Koleksi Pilihan"
                    case "network": return "Original Network"
                    default: return ""
                    }
                }()
                if rowTitle.isEmpty { continue }
                var seen: Set<String> = []
                let deduped = mapped.filter { seen.insert("\($0.contentType):\($0.slug)").inserted }
                rows.append(CuratedRow(
                    id: section.id.isEmpty ? (section.slug ?? sType) : section.id,
                    title: rowTitle,
                    type: sType,
                    items: deduped
                ))
            }
        }
        var seenHero: Set<String> = []
        let dedupedHero = heroItems.filter { seenHero.insert("\($0.contentType):\($0.slug)").inserted }
        return (dedupedHero, trendingPool, rows)
    }

    func getTrendingRanks() async -> TrendingRanksResponse? {
        try? await api.requestJSON(TrendingRanksResponse.self, path: "api/trending/ranks")
    }

    // MARK: - Playback Resolution (Hybrid: Backend One-Shot + Direct Mode Gate/Claim/Redeem)

    func resolveStream(
        contentType: String,
        contentId: String,
        contentTitle: String,
        onCountdown: @escaping (Int) -> Void,
        onVerificationRequired: @escaping (PlaybackVerificationChallenge) async -> String?
    ) async -> Result<ResolvedPlayback, Error> {
        var targetType = contentType
        var targetId = contentId

        if contentType == "tv_series" || contentType == "series" {
            if let series = await getSeriesDetail(slug: contentId) {
                if let firstEp = series.defaultSeason?.episodes.first {
                    targetType = "episode"
                    targetId = firstEp.id
                } else if let firstSeason = series.seasons.first,
                          let epResp = await getEpisodeDetail(slug: series.slug, season: firstSeason.seasonNumber, episode: 1),
                          let ep = epResp.episode {
                    targetType = "episode"
                    targetId = ep.id
                } else {
                    return .failure(IdlixAPIError.networkError("Tidak ada episode yang tersedia untuk serial ini."))
                }
            }
        }

        let key = await cacheKey(contentType: targetType, contentId: targetId)
        lock.lock()
        if let cached = playbackCache[key], Date().timeIntervalSince(cached.1) < cacheTTL {
            lock.unlock()
            onCountdown(0)
            return .success(cached.0)
        }
        lock.unlock()

        // Backend API Mode fast path: try one-shot /api/playback/resolve first
        if api.isBackendMode {
            if let resolved = try? await api.requestJSON(
                ResolvedPlayback.self,
                path: "api/playback/resolve",
                queryItems: [
                    URLQueryItem(name: "contentType", value: targetType),
                    URLQueryItem(name: "contentId", value: targetId),
                    URLQueryItem(name: "contentTitle", value: contentTitle)
                ]
            ), !resolved.hlsMasterUrl.isEmpty {
                lock.lock()
                playbackCache[key] = (resolved, Date())
                lock.unlock()
                onCountdown(0)
                return .success(resolved)
            }
        }

        // Direct Mode (or Backend fallback): play-info -> countdown -> optional Turnstile -> claim -> redeem
        do {
            let playInfoPath = targetType == "episode"
                ? "api/watch/play-info/episode/\(targetId)"
                : "api/watch/play-info/movie/\(targetId)"

            let (playData, playHTTP) = try await api.rawRequest(path: playInfoPath)
            guard (200...299).contains(playHTTP.statusCode) else {
                let err = try? api.decoder.decode(ApiErrorResponse.self, from: playData)
                let msg = err?.effectiveMessage.isEmpty == false ? err!.effectiveMessage : "Gagal memperoleh info pemutaran (HTTP \(playHTTP.statusCode))"
                return .failure(IdlixAPIError.httpError(statusCode: playHTTP.statusCode, message: msg, errorResponse: err))
            }

            let playInfo = try api.decoder.decode(PlayInfoResponse.self, from: playData)
            guard !playInfo.gateToken.isEmpty else {
                return .failure(IdlixAPIError.networkError("Token pemutaran kosong."))
            }

            let finalPlayURL = playHTTP.url ?? URL(string: "\(api.baseURLString)\(playInfoPath)")!
            let resolvedOrigin = api.isBackendMode ? api.originString : UpstreamResolver.originOf(finalPlayURL)
            if api.isAutoUpstreamMode {
                api.promoteResolvedUpstream(finalPlayURL)
            }

            if let did = extractDidFromGateToken(playInfo.gateToken), let originURL = URL(string: resolvedOrigin) {
                api.cookieStore.upsertCookie(for: originURL, name: "did", value: did)
                api.setDeviceId(did)
            }

            // Server-synced countdown
            let diffMs: Int64 = (playInfo.serverNow > 0 && playInfo.unlockAt > playInfo.serverNow)
                ? (playInfo.unlockAt - playInfo.serverNow)
                : 15000
            var secondsLeft = Int(diffMs / 1000)
            while secondsLeft > 1 {
                if Task.isCancelled { return .failure(CancellationError()) }
                onCountdown(secondsLeft)
                try await Task.sleep(nanoseconds: 1_000_000_000)
                secondsLeft -= 1
            }
            if secondsLeft > 0 {
                onCountdown(1)
                try await Task.sleep(nanoseconds: 1_000_000_000)
            }
            onCountdown(0)

            var verificationToken: String? = nil
            var verificationPrompts = 0
            if let v = playInfo.verification, !v.siteKey.isEmpty {
                verificationPrompts += 1
                verificationToken = await onVerificationRequired(
                    PlaybackVerificationChallenge(
                        siteKey: v.siteKey,
                        action: v.action.isEmpty ? "play" : v.action,
                        originUrl: "\(resolvedOrigin)/"
                    )
                )
                guard let verificationToken, !verificationToken.isEmpty else {
                    return .failure(IdlixAPIError.networkError("Verifikasi keamanan dibatalkan."))
                }
            }

            guard let claimURL = URL(string: "\(resolvedOrigin)/api/watch/session/claim") else {
                return .failure(IdlixAPIError.invalidURL)
            }

            var validClaim: ClaimResponse?
            var transientFailures = 0

            for _ in 1...12 {
                if Task.isCancelled { return .failure(CancellationError()) }
                let reqBody = try api.encoder.encode(ClaimRequest(gateToken: playInfo.gateToken, verificationToken: verificationToken))
                let claimResult: (Data, HTTPURLResponse)
                do {
                    claimResult = try await api.rawRequest(
                        path: "",
                        method: "POST",
                        body: reqBody,
                        extraHeaders: [
                            "Origin": resolvedOrigin,
                            "Referer": "\(resolvedOrigin)/"
                        ],
                        absoluteURL: claimURL,
                        allowFailover: false
                    )
                } catch {
                    transientFailures += 1
                    if transientFailures >= 3 {
                        return .failure(IdlixAPIError.networkError("Gagal menghubungi server klaim: \(error.localizedDescription)"))
                    }
                    try await Task.sleep(nanoseconds: 600_000_000)
                    continue
                }

                let (cData, cHTTP) = claimResult
                if (200...299).contains(cHTTP.statusCode) {
                    if let res = try? api.decoder.decode(ClaimResponse.self, from: cData) {
                        if res.kind == "pentos" && !res.claim.isEmpty {
                            validClaim = res
                            break
                        }
                        if res.kind == "pending" {
                            let waitMs = min(max(res.remainingMs + 125, 250), 5000)
                            try await Task.sleep(nanoseconds: UInt64(waitMs) * 1_000_000)
                            continue
                        }
                    }
                    try await Task.sleep(nanoseconds: 600_000_000)
                    continue
                }

                let err = try? api.decoder.decode(ApiErrorResponse.self, from: cData)
                if err?.code == "VERIFICATION_REQUIRED" {
                    verificationToken = nil
                    let siteKey = (playInfo.verification?.siteKey.isEmpty == false ? playInfo.verification?.siteKey : nil) ?? err?.siteKey ?? ""
                    if !siteKey.isEmpty && verificationPrompts < 2 {
                        verificationPrompts += 1
                        let action = (playInfo.verification?.action.isEmpty == false ? playInfo.verification?.action : nil) ?? "play"
                        verificationToken = await onVerificationRequired(
                            PlaybackVerificationChallenge(siteKey: siteKey, action: action, originUrl: "\(resolvedOrigin)/")
                        )
                        guard let verificationToken, !verificationToken.isEmpty else {
                            return .failure(IdlixAPIError.networkError("Verifikasi keamanan dibatalkan."))
                        }
                        continue
                    }
                    return .failure(IdlixAPIError.networkError(err?.effectiveMessage.isEmpty == false ? err!.effectiveMessage : "Verifikasi keamanan diperlukan."))
                }
                if err?.code == "PLAYBACK_TITLE_LIMIT" {
                    return .failure(IdlixAPIError.networkError(formatLimitError(err!)))
                }

                if (400...499).contains(cHTTP.statusCode) && cHTTP.statusCode != 429 {
                    let msg = err?.effectiveMessage.isEmpty == false ? err!.effectiveMessage : "Gagal mengklaim sesi (HTTP \(cHTTP.statusCode))."
                    return .failure(IdlixAPIError.networkError(msg))
                }

                transientFailures += 1
                if transientFailures >= 4 {
                    let msg = err?.effectiveMessage.isEmpty == false ? err!.effectiveMessage : "Gagal mengklaim sesi (HTTP \(cHTTP.statusCode))."
                    return .failure(IdlixAPIError.networkError(msg))
                }
                try await Task.sleep(nanoseconds: 600_000_000)
            }

            guard let claimRes = validClaim else {
                return .failure(IdlixAPIError.networkError("Gagal mengklaim sesi pemutaran. Silakan coba lagi."))
            }

            guard let redeemRes = await redeemClaim(claimRes, resolvedOrigin: resolvedOrigin) else {
                return .failure(IdlixAPIError.networkError("Gagal mengambil master playlist HLS."))
            }

            var finalSubtitles = redeemRes.subtitles
            let prefLang = Locale.preferredLanguages.first?.lowercased().hasPrefix("en") == true ? "en" : "id"
            let hasPrefSub = finalSubtitles.contains { $0.lang.lowercased() == prefLang }
            if !hasPrefSub {
                if let subdlTrack = await SubdlRepository.shared.fetchSubtitleForLanguage(
                    title: contentTitle,
                    type: targetType == "episode" ? "tv" : "movie",
                    targetLang: prefLang
                ) {
                    finalSubtitles.append(subdlTrack)
                }
            }

            let resolved = ResolvedPlayback(
                title: claimRes.title.isEmpty ? contentTitle : claimRes.title,
                hlsMasterUrl: redeemRes.url,
                subtitles: finalSubtitles,
                durationSec: claimRes.durationSec,
                videoId: claimRes.videoId,
                viewerTier: claimRes.viewerTier,
                maxHeight: claimRes.maxHeight,
                renewalToken: claimRes.renewalToken,
                progressToken: claimRes.progressToken,
                playbackSessionId: claimRes.playbackSessionId,
                claimExpiresAt: claimRes.claimExpiresAt
            )

            lock.lock()
            playbackCache[key] = (resolved, Date())
            lock.unlock()
            return .success(resolved)
        } catch {
            return .failure(error)
        }
    }

    func refreshStreamClaim(
        current: ResolvedPlayback,
        contentType: String,
        contentId: String,
        contentTitle: String
    ) async -> Result<ResolvedPlayback, Error> {
        let renewal = current.renewalToken.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !renewal.isEmpty else {
            return .failure(IdlixAPIError.networkError("Token pembaruan sesi tidak tersedia."))
        }

        let resolvedOrigin = api.isBackendMode ? api.originString : api.upstreamOrigin
        guard let url = URL(string: "\(resolvedOrigin)/api/watch/session/refresh-claim") else {
            return .failure(IdlixAPIError.invalidURL)
        }

        do {
            let body = try api.encoder.encode(
                RefreshClaimRequest(
                    renewalToken: renewal,
                    progressToken: current.progressToken.isEmpty ? nil : current.progressToken
                )
            )
            let (data, http) = try await api.rawRequest(
                path: "",
                method: "POST",
                body: body,
                extraHeaders: ["Origin": resolvedOrigin, "Referer": "\(resolvedOrigin)/"],
                absoluteURL: url,
                allowFailover: false
            )
            guard (200...299).contains(http.statusCode) else {
                let err = try? api.decoder.decode(ApiErrorResponse.self, from: data)
                let msg = err?.effectiveMessage.isEmpty == false ? err!.effectiveMessage : "Gagal memperbarui sesi (HTTP \(http.statusCode))"
                return .failure(IdlixAPIError.networkError(msg))
            }
            let claimRes = try api.decoder.decode(ClaimResponse.self, from: data)
            guard claimRes.kind == "pentos" && !claimRes.claim.isEmpty else {
                return .failure(IdlixAPIError.networkError("Respons pembaruan sesi tidak valid."))
            }
            guard let redeemRes = await redeemClaim(claimRes, resolvedOrigin: resolvedOrigin) else {
                return .failure(IdlixAPIError.networkError("Gagal mengambil URL HLS baru."))
            }

            var merged = current.subtitles
            var existingPaths = Set(merged.map { $0.path })
            for sub in redeemRes.subtitles where existingPaths.insert(sub.path).inserted {
                merged.append(sub)
            }

            let refreshed = ResolvedPlayback(
                title: claimRes.title.isEmpty ? (current.title.isEmpty ? contentTitle : current.title) : claimRes.title,
                hlsMasterUrl: redeemRes.url,
                subtitles: merged,
                durationSec: claimRes.durationSec > 0 ? claimRes.durationSec : current.durationSec,
                videoId: claimRes.videoId.isEmpty ? current.videoId : claimRes.videoId,
                viewerTier: claimRes.viewerTier.isEmpty ? current.viewerTier : claimRes.viewerTier,
                maxHeight: claimRes.maxHeight > 0 ? claimRes.maxHeight : current.maxHeight,
                renewalToken: claimRes.renewalToken.isEmpty ? renewal : claimRes.renewalToken,
                progressToken: claimRes.progressToken.isEmpty ? current.progressToken : claimRes.progressToken,
                playbackSessionId: claimRes.playbackSessionId.isEmpty ? current.playbackSessionId : claimRes.playbackSessionId,
                claimExpiresAt: claimRes.claimExpiresAt
            )

            let key = await cacheKey(contentType: contentType, contentId: contentId)
            lock.lock()
            playbackCache[key] = (refreshed, Date())
            lock.unlock()
            return .success(refreshed)
        } catch {
            return .failure(error)
        }
    }

    private func redeemClaim(_ claimRes: ClaimResponse, resolvedOrigin: String) async -> RedeemResponse? {
        let candidates = buildRedeemCandidateURLs(rawRedeemURL: claimRes.redeemUrl, baseURL: resolvedOrigin)
        guard let body = try? api.encoder.encode(RedeemRequest(claim: claimRes.claim, mode: "browser")) else { return nil }

        for candidate in candidates {
            guard let url = URL(string: candidate) else { continue }
            var req = URLRequest(url: url)
            req.httpMethod = "POST"
            req.httpBody = body
            req.setValue("application/json", forHTTPHeaderField: "Content-Type")
            req.setValue("application/json, */*", forHTTPHeaderField: "Accept")
            req.setValue(IdlixAPIClient.defaultUserAgent, forHTTPHeaderField: "User-Agent")
            req.setValue(resolvedOrigin, forHTTPHeaderField: "Origin")
            req.setValue("\(resolvedOrigin)/", forHTTPHeaderField: "Referer")

            if let (data, resp) = try? await api.session.data(for: req),
               let http = resp as? HTTPURLResponse,
               (200...299).contains(http.statusCode),
               let decoded = try? api.decoder.decode(RedeemResponse.self, from: data),
               !decoded.url.isEmpty {
                return decoded
            }
        }
        return nil
    }

    func buildRedeemCandidateURLs(rawRedeemURL: String, baseURL: String) -> [String] {
        let cleanBase = baseURL.trimmingCharacters(in: .whitespacesAndNewlines).trimmingCharacters(in: CharacterSet(charactersIn: "/"))
        let trimmed = rawRedeemURL.trimmingCharacters(in: .whitespacesAndNewlines)
        var candidates: [String] = []
        func add(_ s: String) {
            if !candidates.contains(s) { candidates.append(s) }
        }

        if !trimmed.isEmpty {
            if trimmed.lowercased().hasPrefix("http://") || trimmed.lowercased().hasPrefix("https://") {
                if trimmed.contains("idlix") && trimmed.contains("/watch/") && !trimmed.contains("/api/watch/") {
                    add(trimmed.replacingOccurrences(of: "/watch/", with: "/api/watch/"))
                }
                add(trimmed)
            } else if trimmed.hasPrefix("/api/") {
                add("\(cleanBase)\(trimmed)")
            } else if trimmed.hasPrefix("api/") {
                add("\(cleanBase)/\(trimmed)")
            } else if trimmed.hasPrefix("/") {
                add("\(cleanBase)/api\(trimmed)")
                add("\(cleanBase)\(trimmed)")
            } else {
                add("\(cleanBase)/api/\(trimmed)")
                add("\(cleanBase)/\(trimmed)")
            }
        }

        add("\(cleanBase)/api/watch/session/redeem")
        add("https://e2e.majorplay.net/api/play")
        return candidates
    }

    private func extractDidFromGateToken(_ gateToken: String) -> String? {
        let parts = gateToken.split(separator: ".")
        guard let rawP0 = parts.first else { return nil }
        var base64 = String(rawP0)
            .replacingOccurrences(of: "-", with: "+")
            .replacingOccurrences(of: "_", with: "/")
        let remainder = base64.count % 4
        if remainder > 0 { base64 += String(repeating: "=", count: 4 - remainder) }
        guard let data = Data(base64Encoded: base64),
              let json = String(data: data, encoding: .utf8),
              let regex = try? NSRegularExpression(pattern: "\"owner\":\"d:([^\"]+)\""),
              let match = regex.firstMatch(in: json, range: NSRange(json.startIndex..., in: json)),
              let range = Range(match.range(at: 1), in: json) else { return nil }
        return String(json[range])
    }

    private func formatLimitError(_ err: ApiErrorResponse) -> String {
        if !err.effectiveMessage.isEmpty { return err.effectiveMessage }
        let waitSec = err.retryAfter ?? 60
        switch err.scope {
        case "guest": return "Batas tontonan tamu tercapai. Coba lagi dalam \(waitSec)d."
        case "network": return "Batas pemutaran jaringan tercapai. Coba lagi dalam \(waitSec)d."
        case "account_daily": return "Batas pemutaran harian akun tercapai."
        default: return "Batas pemutaran tercapai. Silakan coba lagi nanti."
        }
    }
}
