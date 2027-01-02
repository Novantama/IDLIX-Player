import Foundation

// MARK: - Curated Homepage & Top 10 Trending Ranks

struct TrendingRankEntry: Codable {
    var id: String = ""
    var rank: Int = 0
    var country: String?

    init(from decoder: Decoder) throws {
        let c = try decoder.container(keyedBy: CodingKeys.self)
        id = c.decodeFlexibleString(forKey: .id) ?? ""
        rank = (try? c.decode(Int.self, forKey: .rank)) ?? 0
        country = try? c.decode(String.self, forKey: .country)
    }
}

struct TrendingRanksResponse: Codable {
    var period: String?
    var movie: [TrendingRankEntry] = []
    var tvSeries: [TrendingRankEntry] = []

    enum CodingKeys: String, CodingKey {
        case period
        case movie
        case tvSeries = "tv_series"
    }

    var movieRankMap: [String: Int] {
        var map: [String: Int] = [:]
        for entry in movie where !entry.id.isEmpty && (1...10).contains(entry.rank) {
            map[entry.id] = entry.rank
        }
        return map
    }

    var seriesRankMap: [String: Int] {
        var map: [String: Int] = [:]
        for entry in tvSeries where !entry.id.isEmpty && (1...10).contains(entry.rank) {
            map[entry.id] = entry.rank
        }
        return map
    }

    init(from decoder: Decoder) throws {
        let c = try decoder.container(keyedBy: CodingKeys.self)
        period = try? c.decode(String.self, forKey: .period)
        movie = (try? c.decode([TrendingRankEntry].self, forKey: .movie)) ?? []
        tvSeries = (try? c.decode([TrendingRankEntry].self, forKey: .tvSeries)) ?? []
    }
}

struct HomepageEpisodeSeries: Codable {
    var id: String = ""
    var title: String = ""
    var slug: String = ""
    var posterPath: String?
    var backdropPath: String?
    var voteAverage: String?

    init(from decoder: Decoder) throws {
        let c = try decoder.container(keyedBy: CodingKeys.self)
        id = c.decodeFlexibleString(forKey: .id) ?? ""
        title = (try? c.decode(String.self, forKey: .title)) ?? ""
        slug = (try? c.decode(String.self, forKey: .slug)) ?? ""
        posterPath = try? c.decode(String.self, forKey: .posterPath)
        backdropPath = try? c.decode(String.self, forKey: .backdropPath)
        voteAverage = c.decodeFlexibleString(forKey: .voteAverage)
    }
}

struct HomepageEpisodeSeason: Codable {
    var seasonNumber: Int = 1
}

struct HomepageFeaturedContent: Codable {
    var id: String = ""
    var title: String = ""
    var name: String = ""
    var slug: String = ""
    var overview: String?
    var posterPath: String?
    var backdropPath: String?
    var voteAverage: String?
    var releaseDate: String?
    var firstAirDate: String?
    var quality: String?

    init(from decoder: Decoder) throws {
        let c = try decoder.container(keyedBy: CodingKeys.self)
        id = c.decodeFlexibleString(forKey: .id) ?? ""
        title = (try? c.decode(String.self, forKey: .title)) ?? ""
        name = (try? c.decode(String.self, forKey: .name)) ?? ""
        slug = (try? c.decode(String.self, forKey: .slug)) ?? ""
        overview = try? c.decode(String.self, forKey: .overview)
        posterPath = try? c.decode(String.self, forKey: .posterPath)
        backdropPath = try? c.decode(String.self, forKey: .backdropPath)
        voteAverage = c.decodeFlexibleString(forKey: .voteAverage)
        releaseDate = try? c.decode(String.self, forKey: .releaseDate)
        firstAirDate = try? c.decode(String.self, forKey: .firstAirDate)
        quality = try? c.decode(String.self, forKey: .quality)
    }
}

struct HomepageSectionItem: Codable {
    var id: String = ""
    var contentType: String = ""
    var title: String?
    var name: String?
    var slug: String?
    var overview: String?
    var posterPath: String?
    var backdropPath: String?
    var stillPath: String?
    var backdropOverride: String?
    var voteAverage: String?
    var releaseDate: String?
    var firstAirDate: String?
    var quality: String?
    var episodeNumber: Int?
    var season: HomepageEpisodeSeason?
    var series: HomepageEpisodeSeries?
    var content: HomepageFeaturedContent?

    init(from decoder: Decoder) throws {
        let c = try decoder.container(keyedBy: CodingKeys.self)
        id = c.decodeFlexibleString(forKey: .id) ?? ""
        contentType = (try? c.decode(String.self, forKey: .contentType)) ?? ""
        title = try? c.decode(String.self, forKey: .title)
        name = try? c.decode(String.self, forKey: .name)
        slug = try? c.decode(String.self, forKey: .slug)
        overview = try? c.decode(String.self, forKey: .overview)
        posterPath = try? c.decode(String.self, forKey: .posterPath)
        backdropPath = try? c.decode(String.self, forKey: .backdropPath)
        stillPath = try? c.decode(String.self, forKey: .stillPath)
        backdropOverride = try? c.decode(String.self, forKey: .backdropOverride)
        voteAverage = c.decodeFlexibleString(forKey: .voteAverage)
        releaseDate = try? c.decode(String.self, forKey: .releaseDate)
        firstAirDate = try? c.decode(String.self, forKey: .firstAirDate)
        quality = try? c.decode(String.self, forKey: .quality)
        episodeNumber = try? c.decode(Int.self, forKey: .episodeNumber)
        season = try? c.decode(HomepageEpisodeSeason.self, forKey: .season)
        series = try? c.decode(HomepageEpisodeSeries.self, forKey: .series)
        content = try? c.decode(HomepageFeaturedContent.self, forKey: .content)
    }

    func toMovieItem() -> MovieItem? {
        let rawType = contentType.lowercased()
        let isEpisode = rawType == "episode" && series != nil
        let isSeries = rawType == "tv_series" || rawType == "series" || isEpisode

        let resolvedId: String = {
            if let content, !content.id.isEmpty { return content.id }
            if isEpisode, let s = series, !s.id.isEmpty { return s.id }
            return id
        }().trimmingCharacters(in: .whitespaces)

        let resolvedSlug: String = {
            if let content, !content.slug.isEmpty { return content.slug }
            if isEpisode, let s = series, !s.slug.isEmpty { return s.slug }
            return slug ?? ""
        }().trimmingCharacters(in: .whitespaces)

        guard !resolvedId.isEmpty && !resolvedSlug.isEmpty else { return nil }

        let resolvedTitle: String = {
            if let content {
                return content.title.isEmpty ? content.name : content.title
            }
            if isEpisode {
                let sTitle = series?.title ?? ""
                var epCode = ""
                if let sNum = season?.seasonNumber { epCode += "S\(sNum)" }
                if let eNum = episodeNumber { epCode += "E\(eNum)" }
                if !sTitle.isEmpty && !epCode.isEmpty { return "\(sTitle) (\(epCode))" }
                return sTitle.isEmpty ? (name ?? title ?? "Untitled") : sTitle
            }
            if let t = title, !t.isEmpty { return t }
            return name ?? "Untitled"
        }()

        let resolvedPoster = content?.posterPath
            ?? (isEpisode ? series?.posterPath : nil)
            ?? posterPath
            ?? stillPath

        let resolvedBackdrop = (backdropOverride?.isEmpty == false ? backdropOverride : nil)
            ?? content?.backdropPath
            ?? (isEpisode ? (stillPath ?? series?.backdropPath) : nil)
            ?? backdropPath
            ?? resolvedPoster

        return MovieItem(
            id: resolvedId,
            title: resolvedTitle.isEmpty ? "Untitled" : resolvedTitle,
            slug: resolvedSlug,
            posterPath: resolvedPoster,
            backdropPath: resolvedBackdrop,
            releaseDate: content?.releaseDate ?? content?.firstAirDate ?? releaseDate ?? firstAirDate,
            voteAverage: content?.voteAverage ?? (isEpisode ? series?.voteAverage : nil) ?? voteAverage,
            quality: content?.quality ?? quality,
            contentType: isSeries ? "tv_series" : "movie"
        )
    }
}

struct HomepageSection: Codable {
    var id: String = ""
    var type: String = ""
    var title: String?
    var slug: String?
    var data: [HomepageSectionItem] = []

    init(from decoder: Decoder) throws {
        let c = try decoder.container(keyedBy: CodingKeys.self)
        id = c.decodeFlexibleString(forKey: .id) ?? ""
        type = (try? c.decode(String.self, forKey: .type)) ?? ""
        title = try? c.decode(String.self, forKey: .title)
        slug = try? c.decode(String.self, forKey: .slug)
        data = (try? c.decode([HomepageSectionItem].self, forKey: .data)) ?? []
    }
}

struct HomepageResponse: Codable {
    var above: [HomepageSection] = []
    var below: [HomepageSection] = []

    init(from decoder: Decoder) throws {
        let c = try decoder.container(keyedBy: CodingKeys.self)
        above = (try? c.decode([HomepageSection].self, forKey: .above)) ?? []
        below = (try? c.decode([HomepageSection].self, forKey: .below)) ?? []
    }
}

struct CuratedRow: Identifiable, Equatable {
    let id: String
    let title: String
    let type: String
    let items: [MovieItem]
}

struct Top10Item: Identifiable, Equatable {
    var id: String { "\(item.contentType):\(item.id):\(rank)" }
    let rank: Int
    let item: MovieItem
}

enum Top10Builder {
    static func build(
        pools: [[MovieItem]],
        isSeries: Bool,
        rankMap: [String: Int],
        limit: Int = 10
    ) -> [Top10Item] {
        var byId: [String: MovieItem] = [:]
        var orderedIds: [String] = []
        for pool in pools {
            for item in pool where !item.id.isEmpty {
                if item.isSeries != isSeries { continue }
                if byId[item.id] == nil {
                    byId[item.id] = item
                    orderedIds.append(item.id)
                }
            }
        }

        var ranked: [Top10Item] = []
        var usedRanks: Set<Int> = []
        var usedIds: Set<String> = []

        for id in orderedIds {
            guard let item = byId[id], let r = rankMap[id], (1...limit).contains(r), !usedRanks.contains(r) else {
                continue
            }
            usedRanks.insert(r)
            usedIds.insert(id)
            ranked.append(Top10Item(rank: r, item: item))
        }
        ranked.sort { $0.rank < $1.rank }

        if ranked.count < limit {
            for id in orderedIds where ranked.count < limit {
                if usedIds.contains(id) { continue }
                guard let item = byId[id] else { continue }
                usedIds.insert(id)
                ranked.append(Top10Item(rank: ranked.count + 1, item: item))
            }
        }

        return Array(ranked.prefix(limit))
    }
}

// MARK: - Watch History & Progress Sync

struct WatchHistoryItem: Codable, Identifiable, Equatable {
    var id: String { contentId }
    var contentId: String
    var contentType: String
    var title: String
    var posterUrl: String?
    var backdropUrl: String?
    var slug: String?
    var episodeTitle: String?
    var seasonNumber: Int?
    var episodeNumber: Int?
    var positionMs: Int64
    var durationMs: Int64
    var lastWatchedTime: Int64
    var syncedToAccount: Bool

    var progressFraction: Double {
        guard durationMs > 0 else { return 0 }
        return min(max(Double(positionMs) / Double(durationMs), 0.0), 1.0)
    }

    var isUnfinished: Bool {
        if positionMs <= 5000 { return false }
        if durationMs > 0 && Double(positionMs) / Double(durationMs) >= 0.95 { return false }
        return true
    }

    var resolvedSlug: String {
        if let slug, !slug.isEmpty { return slug }
        return contentId
    }

    var navContentType: String {
        contentType == "episode" ? "tv_series" : contentType
    }
}

struct RemoteWatchProgressSeries: Codable {
    var id: String = ""
    var title: String = ""
    var slug: String = ""
    var posterPath: String?
    var backdropPath: String?
}

struct RemoteWatchProgressSeason: Codable {
    var seasonNumber: Int = 1
}

struct RemoteWatchProgressItem: Codable {
    var id: String = ""
    var title: String = ""
    var slug: String?
    var posterPath: String?
    var backdropPath: String?
    var stillPath: String?
    var contentType: String = "movie"
    var progress: Int64 = 0
    var duration: Int64 = 0
    var episodeNumber: Int?
    var season: RemoteWatchProgressSeason?
    var series: RemoteWatchProgressSeries?

    init(from decoder: Decoder) throws {
        let c = try decoder.container(keyedBy: CodingKeys.self)
        id = c.decodeFlexibleString(forKey: .id) ?? ""
        title = (try? c.decode(String.self, forKey: .title)) ?? ""
        slug = try? c.decode(String.self, forKey: .slug)
        posterPath = try? c.decode(String.self, forKey: .posterPath)
        backdropPath = try? c.decode(String.self, forKey: .backdropPath)
        stillPath = try? c.decode(String.self, forKey: .stillPath)
        contentType = (try? c.decode(String.self, forKey: .contentType)) ?? "movie"
        progress = (try? c.decode(Int64.self, forKey: .progress)) ?? 0
        duration = (try? c.decode(Int64.self, forKey: .duration)) ?? 0
        episodeNumber = try? c.decode(Int.self, forKey: .episodeNumber)
        season = try? c.decode(RemoteWatchProgressSeason.self, forKey: .season)
        series = try? c.decode(RemoteWatchProgressSeries.self, forKey: .series)
    }

    func toWatchHistoryItem(orderIndex: Int, baseTimestampMs: Int64) -> WatchHistoryItem {
        let isEpisode = contentType.lowercased() == "episode"
        let normalizedType = isEpisode ? "episode" : "movie"
        let seasonNum = isEpisode ? season?.seasonNumber : nil
        let epNum = isEpisode ? episodeNumber : nil

        let resolvedSlug: String? = isEpisode
            ? ((series?.slug.isEmpty == false ? series?.slug : nil) ?? slug)
            : slug

        let displayTitle: String = {
            if isEpisode {
                let sTitle = series?.title.trimmingCharacters(in: .whitespaces) ?? ""
                let epTitle = title.trimmingCharacters(in: .whitespaces)
                var code = ""
                if let seasonNum { code += "S\(seasonNum)" }
                if let epNum { code += "E\(epNum)" }
                if !sTitle.isEmpty && !code.isEmpty && !epTitle.isEmpty {
                    return "\(sTitle) - \(code): \(epTitle)"
                } else if !sTitle.isEmpty && !code.isEmpty {
                    return "\(sTitle) - \(code)"
                } else if !sTitle.isEmpty {
                    return sTitle
                }
                return epTitle.isEmpty ? "Untitled" : epTitle
            }
            return title.isEmpty ? "Untitled" : title
        }()

        let resolvedPoster: String? = isEpisode
            ? [TMDBImageHelper.posterURL(series?.posterPath), TMDBImageHelper.backdropMediumURL(stillPath), TMDBImageHelper.posterURL(posterPath)].first(where: { !$0.isEmpty })
            : { let u = TMDBImageHelper.posterURL(posterPath); return u.isEmpty ? nil : u }()

        let resolvedBackdrop: String? = isEpisode
            ? [TMDBImageHelper.backdropMediumURL(stillPath), TMDBImageHelper.backdropMediumURL(series?.backdropPath), TMDBImageHelper.backdropMediumURL(backdropPath), resolvedPoster ?? ""].first(where: { !$0.isEmpty })
            : [TMDBImageHelper.backdropMediumURL(backdropPath), resolvedPoster ?? ""].first(where: { !$0.isEmpty })

        return WatchHistoryItem(
            contentId: id,
            contentType: normalizedType,
            title: displayTitle,
            posterUrl: resolvedPoster,
            backdropUrl: resolvedBackdrop,
            slug: resolvedSlug,
            episodeTitle: isEpisode && !title.isEmpty ? title : nil,
            seasonNumber: seasonNum,
            episodeNumber: epNum,
            positionMs: max(0, progress) * 1000,
            durationMs: max(0, duration) * 1000,
            lastWatchedTime: max(0, baseTimestampMs - Int64(orderIndex) * 1000),
            syncedToAccount: true
        )
    }
}

struct WatchProgressListResponse: Codable {
    var items: [RemoteWatchProgressItem] = []
    var limit: Int = 20

    init(from decoder: Decoder) throws {
        let c = try decoder.container(keyedBy: CodingKeys.self)
        items = (try? c.decode([RemoteWatchProgressItem].self, forKey: .items)) ?? []
        limit = (try? c.decode(Int.self, forKey: .limit)) ?? 20
    }
}

struct WatchProgressSingleResponse: Codable {
    var progress: Int64 = 0
    var duration: Int64 = 0
    var completed: Bool = false
    var nearEnd: Bool = false
    var belowMin: Bool = false

    init(from decoder: Decoder) throws {
        let c = try decoder.container(keyedBy: CodingKeys.self)
        progress = (try? c.decode(Int64.self, forKey: .progress)) ?? 0
        duration = (try? c.decode(Int64.self, forKey: .duration)) ?? 0
        completed = (try? c.decode(Bool.self, forKey: .completed)) ?? false
        nearEnd = (try? c.decode(Bool.self, forKey: .nearEnd)) ?? false
        belowMin = (try? c.decode(Bool.self, forKey: .belowMin)) ?? false
    }
}

struct WatchProgressUpdateRequest: Codable {
    let contentType: String
    let contentId: String
    let progress: Int
    let duration: Int
    let progressToken: String
    let playbackSessionId: String
    let sequence: Int
    let watchedSeconds: Int
}

struct WatchProgressUpdateResponse: Codable {
    var progress: Int64 = 0
    var duration: Int64 = 0
    var completed: Bool = false
}

struct RecommendationItem: Codable {
    var id: String = ""
    var contentType: String = "movie"
    var title: String = ""
    var slug: String = ""
    var posterPath: String?
    var backdropPath: String?
    var releaseDate: String?
    var firstAirDate: String?
    var voteAverage: String?
    var quality: String?
    var numberOfSeasons: Int?

    init(from decoder: Decoder) throws {
        let c = try decoder.container(keyedBy: CodingKeys.self)
        id = c.decodeFlexibleString(forKey: .id) ?? ""
        contentType = (try? c.decode(String.self, forKey: .contentType)) ?? "movie"
        title = (try? c.decode(String.self, forKey: .title)) ?? ""
        slug = (try? c.decode(String.self, forKey: .slug)) ?? ""
        posterPath = try? c.decode(String.self, forKey: .posterPath)
        backdropPath = try? c.decode(String.self, forKey: .backdropPath)
        releaseDate = try? c.decode(String.self, forKey: .releaseDate)
        firstAirDate = try? c.decode(String.self, forKey: .firstAirDate)
        voteAverage = c.decodeFlexibleString(forKey: .voteAverage)
        quality = try? c.decode(String.self, forKey: .quality)
        numberOfSeasons = try? c.decode(Int.self, forKey: .numberOfSeasons)
    }

    func toMovieItem() -> MovieItem {
        let lower = contentType.lowercased()
        let normalized = (lower == "tv_series" || lower == "series") ? "tv_series" : "movie"
        return MovieItem(
            id: id,
            title: title.isEmpty ? "Untitled" : title,
            slug: slug,
            posterPath: posterPath,
            backdropPath: backdropPath,
            releaseDate: releaseDate ?? firstAirDate,
            voteAverage: voteAverage,
            quality: quality,
            contentType: normalized
        )
    }
}

struct WatchRecommendationsResponse: Codable {
    var items: [RecommendationItem] = []

    init(from decoder: Decoder) throws {
        let c = try decoder.container(keyedBy: CodingKeys.self)
        items = (try? c.decode([RecommendationItem].self, forKey: .items)) ?? []
    }
}

// MARK: - Watchlist

struct WatchlistItem: Codable, Identifiable, Equatable {
    var id: String { contentId }
    var contentId: String
    var contentType: String
    var title: String
    var slug: String
    var posterUrl: String?
    var backdropUrl: String?
    var voteAverage: String?
    var year: String?
    var addedAt: Int64
    var syncedToAccount: Bool

    func toMovieItem() -> MovieItem {
        let lower = contentType.lowercased()
        let normalized = (lower == "tv_series" || lower == "series" || lower == "episode") ? "tv_series" : "movie"
        return MovieItem(
            id: contentId,
            title: title,
            slug: slug,
            posterPath: posterUrl,
            backdropPath: backdropUrl,
            releaseDate: year,
            voteAverage: voteAverage,
            contentType: normalized
        )
    }
}

struct WatchlistMutationRequest: Codable {
    let contentType: String
    var movieId: String? = nil
    var tvSeriesId: String? = nil

    static func forItem(contentType: String, contentId: String) -> WatchlistMutationRequest {
        let lower = contentType.lowercased()
        if lower == "tv_series" || lower == "series" || lower == "episode" {
            return WatchlistMutationRequest(contentType: "tv_series", tvSeriesId: contentId)
        }
        return WatchlistMutationRequest(contentType: "movie", movieId: contentId)
    }
}

struct WatchlistMutationResponse: Codable {
    var inWatchlist: Bool = false
    var watchlistCount: Int = 0
}

struct RemoteWatchlistNested: Codable {
    var id: String = ""
    var title: String = ""
    var name: String = ""
    var slug: String = ""
    var posterPath: String?
    var backdropPath: String?
    var voteAverage: String?
    var releaseDate: String?
    var firstAirDate: String?

    init(from decoder: Decoder) throws {
        let c = try decoder.container(keyedBy: CodingKeys.self)
        id = c.decodeFlexibleString(forKey: .id) ?? ""
        title = (try? c.decode(String.self, forKey: .title)) ?? ""
        name = (try? c.decode(String.self, forKey: .name)) ?? ""
        slug = (try? c.decode(String.self, forKey: .slug)) ?? ""
        posterPath = try? c.decode(String.self, forKey: .posterPath)
        backdropPath = try? c.decode(String.self, forKey: .backdropPath)
        voteAverage = c.decodeFlexibleString(forKey: .voteAverage)
        releaseDate = try? c.decode(String.self, forKey: .releaseDate)
        firstAirDate = try? c.decode(String.self, forKey: .firstAirDate)
    }
}

struct RemoteWatchlistEntry: Codable {
    var id: String = ""
    var contentType: String = ""
    var title: String = ""
    var name: String = ""
    var slug: String = ""
    var posterPath: String?
    var backdropPath: String?
    var voteAverage: String?
    var releaseDate: String?
    var firstAirDate: String?
    var movie: RemoteWatchlistNested?
    var tvSeries: RemoteWatchlistNested?

    init(from decoder: Decoder) throws {
        let c = try decoder.container(keyedBy: CodingKeys.self)
        id = c.decodeFlexibleString(forKey: .id) ?? ""
        contentType = (try? c.decode(String.self, forKey: .contentType)) ?? ""
        title = (try? c.decode(String.self, forKey: .title)) ?? ""
        name = (try? c.decode(String.self, forKey: .name)) ?? ""
        slug = (try? c.decode(String.self, forKey: .slug)) ?? ""
        posterPath = try? c.decode(String.self, forKey: .posterPath)
        backdropPath = try? c.decode(String.self, forKey: .backdropPath)
        voteAverage = c.decodeFlexibleString(forKey: .voteAverage)
        releaseDate = try? c.decode(String.self, forKey: .releaseDate)
        firstAirDate = try? c.decode(String.self, forKey: .firstAirDate)
        movie = try? c.decode(RemoteWatchlistNested.self, forKey: .movie)
        tvSeries = try? c.decode(RemoteWatchlistNested.self, forKey: .tvSeries)
    }

    func toWatchlistItem(orderIndex: Int, baseTimestampMs: Int64) -> WatchlistItem? {
        let nested = tvSeries ?? movie
        let resolvedType: String = {
            if tvSeries != nil { return "tv_series" }
            if movie != nil { return "movie" }
            let lower = contentType.lowercased()
            return (lower == "tv_series" || lower == "series") ? "tv_series" : "movie"
        }()

        let resolvedId = ((nested?.id.isEmpty == false ? nested?.id : nil) ?? id).trimmingCharacters(in: .whitespaces)
        let resolvedSlug = ((nested?.slug.isEmpty == false ? nested?.slug : nil) ?? slug).trimmingCharacters(in: .whitespaces)
        guard !resolvedId.isEmpty && !resolvedSlug.isEmpty else { return nil }

        let resolvedTitle = [nested?.title, nested?.name, title, name]
            .compactMap { $0?.trimmingCharacters(in: .whitespaces) }
            .first(where: { !$0.isEmpty }) ?? "Untitled"

        let rawPoster = nested?.posterPath ?? posterPath
        let rawBackdrop = nested?.backdropPath ?? backdropPath
        let rawDate = nested?.releaseDate ?? nested?.firstAirDate ?? releaseDate ?? firstAirDate
        let year = FormatHelper.year(from: rawDate)

        let poster = TMDBImageHelper.posterURL(rawPoster)
        let backdrop = TMDBImageHelper.backdropMediumURL(rawBackdrop)

        return WatchlistItem(
            contentId: resolvedId,
            contentType: resolvedType,
            title: resolvedTitle,
            slug: resolvedSlug,
            posterUrl: poster.isEmpty ? nil : poster,
            backdropUrl: backdrop.isEmpty ? (poster.isEmpty ? nil : poster) : backdrop,
            voteAverage: nested?.voteAverage ?? voteAverage,
            year: year.isEmpty ? nil : year,
            addedAt: max(0, baseTimestampMs - Int64(orderIndex) * 1000),
            syncedToAccount: true
        )
    }
}

struct WatchlistPageResponse: Codable {
    var data: [RemoteWatchlistEntry] = []
    var total: Int = 0
    var page: Int = 1
    var totalPages: Int = 0

    init(from decoder: Decoder) throws {
        let c = try decoder.container(keyedBy: CodingKeys.self)
        data = (try? c.decode([RemoteWatchlistEntry].self, forKey: .data)) ?? []
        total = (try? c.decode(Int.self, forKey: .total)) ?? 0
        page = (try? c.decode(Int.self, forKey: .page)) ?? 1
        totalPages = (try? c.decode(Int.self, forKey: .totalPages)) ?? 0
    }
}
