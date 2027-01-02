import Foundation

struct SubdlResponse: Codable {
    var status: Bool = false
    var error: String?
    var results: [SubdlItem] = []
    var subtitles: [SubdlSubtitle] = []

    init(from decoder: Decoder) throws {
        let c = try decoder.container(keyedBy: CodingKeys.self)
        status = (try? c.decode(Bool.self, forKey: .status)) ?? false
        error = try? c.decode(String.self, forKey: .error)
        results = (try? c.decode([SubdlItem].self, forKey: .results)) ?? []
        subtitles = (try? c.decode([SubdlSubtitle].self, forKey: .subtitles)) ?? []
    }
}

struct SubdlItem: Codable, Identifiable, Equatable {
    var id: String { "\(sd_id ?? 0)|\(name ?? "")|\(year ?? 0)" }
    var sd_id: Int64?
    var type: String?
    var name: String?
    var imdb_id: String?
    var tmdb_id: Int64?
    var year: Int?
}

struct SubdlSubtitle: Codable, Identifiable, Equatable {
    var id: String { url }
    var releaseName: String?
    var name: String?
    var lang: String?
    var author: String?
    var url: String = ""
    var language: String?
    var season: Int?
    var episode: Int?

    enum CodingKeys: String, CodingKey {
        case releaseName = "release_name"
        case name, lang, author, url, language, season, episode
    }

    var cleanDownloadURL: String {
        let cleanPath = url.components(separatedBy: "?").first ?? url
        return cleanPath.hasPrefix("http") ? cleanPath : "https://dl.subdl.com\(cleanPath)"
    }

    var isIndonesian: Bool {
        language?.lowercased() == "id" || lang?.lowercased() == "indonesian"
    }

    var displayName: String {
        if let rn = releaseName, !rn.isEmpty { return rn }
        if let n = name, !n.isEmpty { return n }
        return isIndonesian ? "Indonesian Subtitle" : "English Subtitle"
    }

    init(from decoder: Decoder) throws {
        let c = try decoder.container(keyedBy: CodingKeys.self)
        releaseName = try? c.decode(String.self, forKey: .releaseName)
        name = try? c.decode(String.self, forKey: .name)
        lang = try? c.decode(String.self, forKey: .lang)
        author = try? c.decode(String.self, forKey: .author)
        url = (try? c.decode(String.self, forKey: .url)) ?? ""
        language = try? c.decode(String.self, forKey: .language)
        season = try? c.decode(Int.self, forKey: .season)
        episode = try? c.decode(Int.self, forKey: .episode)
    }
}

struct SubdlQuery: Equatable {
    var filmName: String?
    var year: Int?
    var type: String = "movie"
    var sdId: Int64?
    var tmdbId: Int64?
    var imdbId: String?
    var season: Int?
    var episode: Int?
    var languages: String = "ID,EN"
}

enum SubdlSearchResult {
    case found(subtitles: [SubdlSubtitle], candidates: [SubdlItem])
    case notFound(candidates: [SubdlItem])
    case error(reason: Reason, message: String)

    enum Reason: String {
        case invalidKey
        case quota
        case http
        case parse
        case network
    }
}

enum SubdlTestResult {
    case success(count: Int)
    case emptyKey
    case quotaOrInvalid
    case httpError(Int)
    case networkError(String)
}
