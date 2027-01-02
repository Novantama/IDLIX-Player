import Foundation

final class SubdlRepository {
    static let shared = SubdlRepository()

    private let defaultAPIKey = "subdl__VuGBV3ExlH8tW68l4wVEIsk6Mfnaxq1_FiONFN8Yg0"
    private let baseURL = "https://api.subdl.com/api/v1/subtitles"
    private let customKeyStorage = "idlix_subdl_custom_key_v1"
    private let useDefaultStorage = "idlix_subdl_use_default_v1"

    var customAPIKey: String {
        let raw = UserDefaults.standard.string(forKey: customKeyStorage)?.trimmingCharacters(in: .whitespacesAndNewlines) ?? ""
        return raw == defaultAPIKey ? "" : raw
    }

    var isUsingDefaultKey: Bool {
        if UserDefaults.standard.object(forKey: useDefaultStorage) != nil {
            return UserDefaults.standard.bool(forKey: useDefaultStorage) || customAPIKey.isEmpty
        }
        return customAPIKey.isEmpty
    }

    private var activeAPIKey: String {
        isUsingDefaultKey ? defaultAPIKey : (customAPIKey.isEmpty ? defaultAPIKey : customAPIKey)
    }

    func saveConfig(useDefault: Bool, customKey: String) {
        let sanitized = customKey.trimmingCharacters(in: .whitespacesAndNewlines)
        let clean = (sanitized == defaultAPIKey) ? "" : sanitized
        let effectiveDefault = useDefault || clean.isEmpty
        UserDefaults.standard.set(effectiveDefault, forKey: useDefaultStorage)
        UserDefaults.standard.set(clean, forKey: customKeyStorage)
    }

    func testConnection(useDefault: Bool, customKey: String) async -> SubdlTestResult {
        let targetKey = useDefault ? defaultAPIKey : customKey.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !targetKey.isEmpty else { return .emptyKey }
        guard var comps = URLComponents(string: baseURL) else { return .networkError("URL SubDL tidak valid") }
        comps.queryItems = [
            URLQueryItem(name: "api_key", value: targetKey),
            URLQueryItem(name: "film_name", value: "Avatar")
        ]
        guard let url = comps.url else { return .networkError("URL SubDL tidak valid") }

        var req = URLRequest(url: url)
        req.timeoutInterval = 12
        req.setValue("Mozilla/5.0 (iPhone; Idlix)", forHTTPHeaderField: "User-Agent")
        do {
            let (data, resp) = try await URLSession.shared.data(for: req)
            guard let http = resp as? HTTPURLResponse else { return .networkError("Respons tidak valid") }
            guard (200...299).contains(http.statusCode) else { return .httpError(http.statusCode) }
            if let decoded = try? JSONDecoder().decode(SubdlResponse.self, from: data), decoded.status {
                return .success(count: decoded.subtitles.count)
            }
            return .quotaOrInvalid
        } catch {
            return .networkError(error.localizedDescription)
        }
    }

    func search(_ query: SubdlQuery) async -> SubdlSearchResult {
        guard var comps = URLComponents(string: baseURL) else {
            return .error(reason: .network, message: "URL SubDL tidak valid")
        }
        var items: [URLQueryItem] = [
            URLQueryItem(name: "api_key", value: activeAPIKey),
            URLQueryItem(name: "languages", value: query.languages.replacingOccurrences(of: " ", with: ""))
        ]

        if let sdId = query.sdId, sdId > 0 {
            items.append(URLQueryItem(name: "sd_id", value: String(sdId)))
        } else if let tmdbId = query.tmdbId, tmdbId > 0 {
            items.append(URLQueryItem(name: "tmdb_id", value: String(tmdbId)))
        } else if let imdb = query.imdbId, !imdb.trimmingCharacters(in: .whitespaces).isEmpty {
            items.append(URLQueryItem(name: "imdb_id", value: imdb.trimmingCharacters(in: .whitespaces)))
        } else if let film = query.filmName, !film.trimmingCharacters(in: .whitespaces).isEmpty {
            items.append(URLQueryItem(name: "film_name", value: film.trimmingCharacters(in: .whitespaces)))
        }

        if let year = query.year, year > 0 {
            items.append(URLQueryItem(name: "year", value: String(year)))
        }

        let effectiveType = (query.type == "tv" || query.season != nil) ? "tv" : "movie"
        items.append(URLQueryItem(name: "type", value: effectiveType))
        if effectiveType == "tv" {
            if let s = query.season { items.append(URLQueryItem(name: "season_number", value: String(s))) }
            if let e = query.episode { items.append(URLQueryItem(name: "episode_number", value: String(e))) }
        }

        comps.queryItems = items
        guard let url = comps.url else {
            return .error(reason: .network, message: "URL SubDL tidak valid")
        }

        var req = URLRequest(url: url)
        req.timeoutInterval = 15
        req.setValue("Mozilla/5.0 (iPhone; Idlix)", forHTTPHeaderField: "User-Agent")

        do {
            let (data, resp) = try await URLSession.shared.data(for: req)
            guard let http = resp as? HTTPURLResponse else {
                return .error(reason: .network, message: "Respons tidak valid")
            }
            guard (200...299).contains(http.statusCode) else {
                let reason: SubdlSearchResult.Reason = (http.statusCode == 401 || http.statusCode == 403) ? .invalidKey : (http.statusCode == 429 ? .quota : .http)
                return .error(reason: reason, message: "HTTP \(http.statusCode)")
            }
            guard let res = try? JSONDecoder().decode(SubdlResponse.self, from: data) else {
                return .error(reason: .parse, message: "Gagal membaca respons SubDL")
            }
            if !res.subtitles.isEmpty {
                return .found(subtitles: res.subtitles, candidates: res.results)
            }
            if !res.status, let err = res.error, !err.isEmpty {
                let lower = err.lowercased()
                if lower.contains("key") || lower.contains("auth") {
                    return .error(reason: .invalidKey, message: err)
                }
                if lower.contains("limit") || lower.contains("quota") {
                    return .error(reason: .quota, message: err)
                }
            }
            return .notFound(candidates: res.results)
        } catch {
            return .error(reason: .network, message: error.localizedDescription)
        }
    }

    func fetchSubtitleForLanguage(title: String, type: String, season: Int? = nil, episode: Int? = nil, targetLang: String) async -> SubtitleTrack? {
        let cleaned = SubdlTitleCleaner.clean(title)
        let langParam = targetLang.lowercased() == "id" ? "ID" : "EN"
        let query = SubdlQuery(
            filmName: cleaned.title,
            year: cleaned.year,
            type: type,
            season: season,
            episode: episode,
            languages: langParam
        )
        guard case .found(let subs, _) = await search(query) else { return nil }
        let chosen = subs.first(where: { langParam == "ID" ? $0.isIndonesian : !$0.isIndonesian }) ?? subs.first
        guard let chosen else { return nil }
        return await downloadSubtitle(chosen)
    }

    func downloadSubtitle(_ sub: SubdlSubtitle) async -> SubtitleTrack? {
        let isIndo = sub.isIndonesian
        let langCode = isIndo ? "id" : (sub.language?.lowercased() ?? "en")
        let prefix = "subdl_\(langCode)_\(Int(Date().timeIntervalSince1970 * 1000))"

        let primaryURL = sub.cleanDownloadURL
        let fallbackURL = sub.url.hasPrefix("http") ? sub.url : "https://dl.subdl.com\(sub.url)"

        var fileURL = await tryDownloadAndExtract(urlString: primaryURL, filePrefix: prefix, isIndo: isIndo)
        if fileURL == nil && fallbackURL != primaryURL {
            fileURL = await tryDownloadAndExtract(urlString: fallbackURL, filePrefix: prefix, isIndo: isIndo)
        }
        guard let fileURL else { return nil }

        let authorTag = sub.author.map { " (\($0))" } ?? ""
        let label = isIndo ? "Indonesian [SubDL]\(authorTag)" : "English [SubDL]\(authorTag)"
        return SubtitleTrack(lang: langCode, label: label, path: fileURL.absoluteString)
    }

    private func tryDownloadAndExtract(urlString: String, filePrefix: String, isIndo: Bool) async -> URL? {
        guard let url = URL(string: urlString) else { return nil }
        var req = URLRequest(url: url)
        req.timeoutInterval = 20
        req.setValue("Mozilla/5.0 (iPhone; CPU iPhone OS 17_0 like Mac OS X) AppleWebKit/605.1.15", forHTTPHeaderField: "User-Agent")
        req.setValue("https://subdl.com/", forHTTPHeaderField: "Referer")

        guard let (data, resp) = try? await URLSession.shared.data(for: req),
              let http = resp as? HTTPURLResponse,
              (200...299).contains(http.statusCode),
              !data.isEmpty else { return nil }

        let subDir = FileManager.default.temporaryDirectory.appendingPathComponent("subtitles", isDirectory: true)
        try? FileManager.default.createDirectory(at: subDir, withIntermediateDirectories: true)

        if let extracted = ZipSubtitleExtractor.extractSubtitle(from: data, preferIndonesian: isIndo) {
            let outURL = subDir.appendingPathComponent("\(filePrefix).\(extracted.ext)")
            do {
                try extracted.data.write(to: outURL, options: .atomic)
                return outURL
            } catch {
                return nil
            }
        }

        // Check if raw subtitle text
        if data.count >= 4 {
            let head = Array(data.prefix(2))
            if head != [0x50, 0x4B] {
                let ext = urlString.lowercased().contains(".vtt") ? "vtt" : "srt"
                let outURL = subDir.appendingPathComponent("\(filePrefix).\(ext)")
                do {
                    try data.write(to: outURL, options: .atomic)
                    return outURL
                } catch {
                    return nil
                }
            }
        }
        return nil
    }
}
