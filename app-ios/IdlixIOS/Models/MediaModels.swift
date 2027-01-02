import Foundation

struct Pagination: Codable, Equatable {
    var page: Int = 1
    var limit: Int = 20
    var total: Int64 = 0
    var totalPages: Int = 1

    init(page: Int = 1, limit: Int = 20, total: Int64 = 0, totalPages: Int = 1) {
        self.page = page
        self.limit = limit
        self.total = total
        self.totalPages = totalPages
    }

    init(from decoder: Decoder) throws {
        let c = try decoder.container(keyedBy: CodingKeys.self)
        page = (try? c.decode(Int.self, forKey: .page)) ?? 1
        limit = (try? c.decode(Int.self, forKey: .limit)) ?? 20
        total = (try? c.decode(Int64.self, forKey: .total)) ?? 0
        totalPages = (try? c.decode(Int.self, forKey: .totalPages)) ?? 1
    }
}

struct Genre: Codable, Identifiable, Equatable, Hashable {
    var id: String = ""
    var name: String = ""
    var slug: String = ""

    init(id: String = "", name: String = "", slug: String = "") {
        self.id = id
        self.name = name
        self.slug = slug
    }

    init(from decoder: Decoder) throws {
        let c = try decoder.container(keyedBy: CodingKeys.self)
        id = c.decodeFlexibleString(forKey: .id) ?? ""
        name = (try? c.decode(String.self, forKey: .name)) ?? ""
        slug = (try? c.decode(String.self, forKey: .slug)) ?? ""
    }
}

struct GenreListResponse: Codable {
    var data: [Genre] = []

    init(from decoder: Decoder) throws {
        let c = try decoder.container(keyedBy: CodingKeys.self)
        data = (try? c.decode([Genre].self, forKey: .data)) ?? []
    }
}

struct CastMember: Codable, Identifiable, Equatable {
    var id: String = ""
    var name: String = ""
    var character: String?
    var profilePath: String?

    var fullProfileURL: String { TMDBImageHelper.profileURL(profilePath) }

    init(id: String = "", name: String = "", character: String? = nil, profilePath: String? = nil) {
        self.id = id
        self.name = name
        self.character = character
        self.profilePath = profilePath
    }

    init(from decoder: Decoder) throws {
        let c = try decoder.container(keyedBy: CodingKeys.self)
        id = c.decodeFlexibleString(forKey: .id) ?? UUID().uuidString
        name = (try? c.decode(String.self, forKey: .name)) ?? ""
        character = try? c.decode(String.self, forKey: .character)
        profilePath = try? c.decode(String.self, forKey: .profilePath)
    }
}

struct MovieListResponse: Codable {
    var data: [MovieItem] = []
    var pagination: Pagination?

    init(data: [MovieItem] = [], pagination: Pagination? = nil) {
        self.data = data
        self.pagination = pagination
    }

    init(from decoder: Decoder) throws {
        let c = try decoder.container(keyedBy: CodingKeys.self)
        data = (try? c.decode([MovieItem].self, forKey: .data)) ?? []
        pagination = try? c.decode(Pagination.self, forKey: .pagination)
    }
}

struct MovieItem: Codable, Identifiable, Equatable, Hashable {
    var id: String = ""
    var title: String = ""
    var slug: String = ""
    var posterPath: String?
    var backdropPath: String?
    var releaseDate: String?
    var voteAverage: String?
    var viewCount: Int64 = 0
    var quality: String?
    var country: String?
    var runtime: Int?
    var originalLanguage: String?
    var contentType: String = "movie"
    var genres: [Genre] = []
    var hasVideo: Bool = true

    var fullPosterURL: String { TMDBImageHelper.posterURL(posterPath) }
    var fullBackdropURL: String { TMDBImageHelper.backdropURL(backdropPath ?? posterPath) }
    var formattedRating: String { FormatHelper.rating(voteAverage) }
    var yearText: String { FormatHelper.year(from: releaseDate) }
    var isSeries: Bool {
        let t = contentType.lowercased()
        return t == "tv_series" || t == "series" || t == "episode"
    }

    init(
        id: String = "",
        title: String = "",
        slug: String = "",
        posterPath: String? = nil,
        backdropPath: String? = nil,
        releaseDate: String? = nil,
        voteAverage: String? = nil,
        viewCount: Int64 = 0,
        quality: String? = nil,
        country: String? = nil,
        runtime: Int? = nil,
        originalLanguage: String? = nil,
        contentType: String = "movie",
        genres: [Genre] = [],
        hasVideo: Bool = true
    ) {
        self.id = id
        self.title = title
        self.slug = slug
        self.posterPath = posterPath
        self.backdropPath = backdropPath
        self.releaseDate = releaseDate
        self.voteAverage = voteAverage
        self.viewCount = viewCount
        self.quality = quality
        self.country = country
        self.runtime = runtime
        self.originalLanguage = originalLanguage
        self.contentType = contentType
        self.genres = genres
        self.hasVideo = hasVideo
    }

    init(from decoder: Decoder) throws {
        let c = try decoder.container(keyedBy: CodingKeys.self)
        id = c.decodeFlexibleString(forKey: .id) ?? ""
        title = (try? c.decode(String.self, forKey: .title)) ?? ""
        slug = (try? c.decode(String.self, forKey: .slug)) ?? ""
        posterPath = try? c.decode(String.self, forKey: .posterPath)
        backdropPath = try? c.decode(String.self, forKey: .backdropPath)
        releaseDate = try? c.decode(String.self, forKey: .releaseDate)
        voteAverage = c.decodeFlexibleString(forKey: .voteAverage)
        viewCount = (try? c.decode(Int64.self, forKey: .viewCount)) ?? 0
        quality = try? c.decode(String.self, forKey: .quality)
        country = try? c.decode(String.self, forKey: .country)
        runtime = try? c.decode(Int.self, forKey: .runtime)
        originalLanguage = try? c.decode(String.self, forKey: .originalLanguage)
        contentType = (try? c.decode(String.self, forKey: .contentType)) ?? "movie"
        genres = (try? c.decode([Genre].self, forKey: .genres)) ?? []
        hasVideo = (try? c.decode(Bool.self, forKey: .hasVideo)) ?? true
    }

    static func == (lhs: MovieItem, rhs: MovieItem) -> Bool {
        lhs.id == rhs.id && lhs.slug == rhs.slug && lhs.contentType == rhs.contentType
    }

    func hash(into hasher: inout Hasher) {
        hasher.combine(id)
        hasher.combine(slug)
        hasher.combine(contentType)
    }
}

struct MovieDetail: Codable, Identifiable, Equatable {
    var id: String = ""
    var tmdbId: Int64?
    var imdbId: String?
    var title: String = ""
    var slug: String = ""
    var originalTitle: String?
    var overview: String?
    var tagline: String?
    var posterPath: String?
    var backdropPath: String?
    var releaseDate: String?
    var duration: Int?
    var runtime: Int?
    var voteAverage: String?
    var viewCount: Int64 = 0
    var quality: String?
    var country: String?
    var genres: [Genre] = []
    var cast: [CastMember] = []
    var trailerUrl: String?

    var fullPosterURL: String { TMDBImageHelper.posterURL(posterPath) }
    var fullBackdropURL: String { TMDBImageHelper.backdropURL(backdropPath ?? posterPath) }
    var formattedRating: String { FormatHelper.rating(voteAverage) }
    var yearText: String { FormatHelper.year(from: releaseDate) }
    var displayRuntime: Int? { runtime ?? duration }

    init(from decoder: Decoder) throws {
        let c = try decoder.container(keyedBy: CodingKeys.self)
        id = c.decodeFlexibleString(forKey: .id) ?? ""
        tmdbId = try? c.decode(Int64.self, forKey: .tmdbId)
        imdbId = try? c.decode(String.self, forKey: .imdbId)
        title = (try? c.decode(String.self, forKey: .title)) ?? ""
        slug = (try? c.decode(String.self, forKey: .slug)) ?? ""
        originalTitle = try? c.decode(String.self, forKey: .originalTitle)
        overview = try? c.decode(String.self, forKey: .overview)
        tagline = try? c.decode(String.self, forKey: .tagline)
        posterPath = try? c.decode(String.self, forKey: .posterPath)
        backdropPath = try? c.decode(String.self, forKey: .backdropPath)
        releaseDate = try? c.decode(String.self, forKey: .releaseDate)
        duration = try? c.decode(Int.self, forKey: .duration)
        runtime = try? c.decode(Int.self, forKey: .runtime)
        voteAverage = c.decodeFlexibleString(forKey: .voteAverage)
        viewCount = (try? c.decode(Int64.self, forKey: .viewCount)) ?? 0
        quality = try? c.decode(String.self, forKey: .quality)
        country = try? c.decode(String.self, forKey: .country)
        genres = (try? c.decode([Genre].self, forKey: .genres)) ?? []
        cast = (try? c.decode([CastMember].self, forKey: .cast)) ?? []
        trailerUrl = try? c.decode(String.self, forKey: .trailerUrl)
    }
}

struct SeriesListResponse: Codable {
    var data: [SeriesItem] = []
    var pagination: Pagination?

    init(data: [SeriesItem] = [], pagination: Pagination? = nil) {
        self.data = data
        self.pagination = pagination
    }

    init(from decoder: Decoder) throws {
        let c = try decoder.container(keyedBy: CodingKeys.self)
        data = (try? c.decode([SeriesItem].self, forKey: .data)) ?? []
        pagination = try? c.decode(Pagination.self, forKey: .pagination)
    }
}

struct SeriesItem: Codable, Identifiable, Equatable {
    var id: String = ""
    var title: String = ""
    var slug: String = ""
    var posterPath: String?
    var backdropPath: String?
    var firstAirDate: String?
    var voteAverage: String?
    var viewCount: Int64 = 0
    var numberOfSeasons: Int?
    var country: String?
    var contentType: String = "tv_series"
    var genres: [Genre] = []
    var hasVideo: Bool = true

    var fullPosterURL: String { TMDBImageHelper.posterURL(posterPath) }
    var fullBackdropURL: String { TMDBImageHelper.backdropURL(backdropPath ?? posterPath) }
    var formattedRating: String { FormatHelper.rating(voteAverage) }

    func toMovieItem() -> MovieItem {
        MovieItem(
            id: id,
            title: title,
            slug: slug,
            posterPath: posterPath,
            backdropPath: backdropPath,
            releaseDate: firstAirDate,
            voteAverage: voteAverage,
            viewCount: viewCount,
            contentType: "tv_series",
            genres: genres,
            hasVideo: hasVideo
        )
    }

    init(from decoder: Decoder) throws {
        let c = try decoder.container(keyedBy: CodingKeys.self)
        id = c.decodeFlexibleString(forKey: .id) ?? ""
        title = (try? c.decode(String.self, forKey: .title)) ?? ""
        slug = (try? c.decode(String.self, forKey: .slug)) ?? ""
        posterPath = try? c.decode(String.self, forKey: .posterPath)
        backdropPath = try? c.decode(String.self, forKey: .backdropPath)
        firstAirDate = try? c.decode(String.self, forKey: .firstAirDate)
        voteAverage = c.decodeFlexibleString(forKey: .voteAverage)
        viewCount = (try? c.decode(Int64.self, forKey: .viewCount)) ?? 0
        numberOfSeasons = try? c.decode(Int.self, forKey: .numberOfSeasons)
        country = try? c.decode(String.self, forKey: .country)
        contentType = (try? c.decode(String.self, forKey: .contentType)) ?? "tv_series"
        genres = (try? c.decode([Genre].self, forKey: .genres)) ?? []
        hasVideo = (try? c.decode(Bool.self, forKey: .hasVideo)) ?? true
    }
}

struct Season: Codable, Identifiable, Equatable, Hashable {
    var id: String = ""
    var seasonNumber: Int = 1
    var name: String = ""
    var overview: String?
    var posterPath: String?
    var airDate: String?
    var episodeCount: Int = 0

    var displayName: String {
        name.trimmingCharacters(in: .whitespaces).isEmpty ? "Season \(seasonNumber)" : name
    }

    init(id: String = "", seasonNumber: Int = 1, name: String = "", overview: String? = nil, posterPath: String? = nil, airDate: String? = nil, episodeCount: Int = 0) {
        self.id = id.isEmpty ? "season-\(seasonNumber)" : id
        self.seasonNumber = seasonNumber
        self.name = name
        self.overview = overview
        self.posterPath = posterPath
        self.airDate = airDate
        self.episodeCount = episodeCount
    }

    init(from decoder: Decoder) throws {
        let c = try decoder.container(keyedBy: CodingKeys.self)
        let sNum = (try? c.decode(Int.self, forKey: .seasonNumber)) ?? 1
        seasonNumber = sNum
        id = c.decodeFlexibleString(forKey: .id) ?? "season-\(sNum)"
        name = (try? c.decode(String.self, forKey: .name)) ?? "Season \(sNum)"
        overview = try? c.decode(String.self, forKey: .overview)
        posterPath = try? c.decode(String.self, forKey: .posterPath)
        airDate = try? c.decode(String.self, forKey: .airDate)
        episodeCount = (try? c.decode(Int.self, forKey: .episodeCount)) ?? 0
    }
}

struct EpisodeItem: Codable, Identifiable, Equatable, Hashable {
    var id: String = ""
    var seasonId: String = ""
    var tvSeriesId: String = ""
    var episodeNumber: Int = 1
    var name: String = ""
    var overview: String?
    var stillPath: String?
    var airDate: String?
    var runtime: Int?
    var voteAverage: String?
    var hasVideo: Bool = true

    var fullStillURL: String { TMDBImageHelper.stillURL(stillPath) }
    var displayTitle: String {
        name.trimmingCharacters(in: .whitespaces).isEmpty ? "Episode \(episodeNumber)" : name
    }

    init(id: String = "", episodeNumber: Int = 1, name: String = "", overview: String? = nil, stillPath: String? = nil, runtime: Int? = nil) {
        self.id = id
        self.episodeNumber = episodeNumber
        self.name = name
        self.overview = overview
        self.stillPath = stillPath
        self.runtime = runtime
    }

    init(from decoder: Decoder) throws {
        let c = try decoder.container(keyedBy: CodingKeys.self)
        id = c.decodeFlexibleString(forKey: .id) ?? ""
        seasonId = c.decodeFlexibleString(forKey: .seasonId) ?? ""
        tvSeriesId = c.decodeFlexibleString(forKey: .tvSeriesId) ?? ""
        episodeNumber = (try? c.decode(Int.self, forKey: .episodeNumber)) ?? 1
        name = (try? c.decode(String.self, forKey: .name)) ?? ""
        overview = try? c.decode(String.self, forKey: .overview)
        stillPath = try? c.decode(String.self, forKey: .stillPath)
        airDate = try? c.decode(String.self, forKey: .airDate)
        runtime = try? c.decode(Int.self, forKey: .runtime)
        voteAverage = c.decodeFlexibleString(forKey: .voteAverage)
        hasVideo = (try? c.decode(Bool.self, forKey: .hasVideo)) ?? true
    }
}

struct SeasonDetail: Codable, Equatable {
    var id: String = ""
    var seasonNumber: Int = 1
    var name: String = ""
    var overview: String?
    var posterPath: String?
    var episodes: [EpisodeItem] = []

    init(from decoder: Decoder) throws {
        let c = try decoder.container(keyedBy: CodingKeys.self)
        id = c.decodeFlexibleString(forKey: .id) ?? ""
        seasonNumber = (try? c.decode(Int.self, forKey: .seasonNumber)) ?? 1
        name = (try? c.decode(String.self, forKey: .name)) ?? ""
        overview = try? c.decode(String.self, forKey: .overview)
        posterPath = try? c.decode(String.self, forKey: .posterPath)
        episodes = (try? c.decode([EpisodeItem].self, forKey: .episodes)) ?? []
    }
}

struct SeriesDetail: Codable, Identifiable, Equatable {
    var id: String = ""
    var tmdbId: Int64?
    var imdbId: String?
    var title: String = ""
    var slug: String = ""
    var originalTitle: String?
    var overview: String?
    var tagline: String?
    var posterPath: String?
    var backdropPath: String?
    var firstAirDate: String?
    var numberOfSeasons: Int = 1
    var numberOfEpisodes: Int = 1
    var voteAverage: String?
    var viewCount: Int64 = 0
    var country: String?
    var status: String?
    var genres: [Genre] = []
    var seasons: [Season] = []
    var cast: [CastMember] = []
    var defaultSeason: SeasonDetail?

    var fullPosterURL: String { TMDBImageHelper.posterURL(posterPath) }
    var fullBackdropURL: String { TMDBImageHelper.backdropURL(backdropPath ?? posterPath) }
    var formattedRating: String { FormatHelper.rating(voteAverage) }
    var yearText: String { FormatHelper.year(from: firstAirDate) }

    init(from decoder: Decoder) throws {
        let c = try decoder.container(keyedBy: CodingKeys.self)
        id = c.decodeFlexibleString(forKey: .id) ?? ""
        tmdbId = try? c.decode(Int64.self, forKey: .tmdbId)
        imdbId = try? c.decode(String.self, forKey: .imdbId)
        title = (try? c.decode(String.self, forKey: .title)) ?? ""
        slug = (try? c.decode(String.self, forKey: .slug)) ?? ""
        originalTitle = try? c.decode(String.self, forKey: .originalTitle)
        overview = try? c.decode(String.self, forKey: .overview)
        tagline = try? c.decode(String.self, forKey: .tagline)
        posterPath = try? c.decode(String.self, forKey: .posterPath)
        backdropPath = try? c.decode(String.self, forKey: .backdropPath)
        firstAirDate = try? c.decode(String.self, forKey: .firstAirDate)
        numberOfSeasons = (try? c.decode(Int.self, forKey: .numberOfSeasons)) ?? 1
        numberOfEpisodes = (try? c.decode(Int.self, forKey: .numberOfEpisodes)) ?? 1
        voteAverage = c.decodeFlexibleString(forKey: .voteAverage)
        viewCount = (try? c.decode(Int64.self, forKey: .viewCount)) ?? 0
        country = try? c.decode(String.self, forKey: .country)
        status = try? c.decode(String.self, forKey: .status)
        genres = (try? c.decode([Genre].self, forKey: .genres)) ?? []
        seasons = (try? c.decode([Season].self, forKey: .seasons)) ?? []
        cast = (try? c.decode([CastMember].self, forKey: .cast)) ?? []
        defaultSeason = try? c.decode(SeasonDetail.self, forKey: .defaultSeason)
    }
}

struct EpisodeResponse: Codable {
    var series: SeriesDetail?
    var season: SeasonDetail?
    var episode: EpisodeItem?
    var allSeasons: [Season] = []

    init(from decoder: Decoder) throws {
        let c = try decoder.container(keyedBy: CodingKeys.self)
        series = try? c.decode(SeriesDetail.self, forKey: .series)
        season = try? c.decode(SeasonDetail.self, forKey: .season)
        episode = try? c.decode(EpisodeItem.self, forKey: .episode)
        allSeasons = (try? c.decode([Season].self, forKey: .allSeasons)) ?? []
    }
}

struct SearchResponse: Codable {
    var results: [SearchResultItem] = []
    var total: Int64 = 0

    init(from decoder: Decoder) throws {
        let c = try decoder.container(keyedBy: CodingKeys.self)
        results = (try? c.decode([SearchResultItem].self, forKey: .results)) ?? []
        total = (try? c.decode(Int64.self, forKey: .total)) ?? 0
    }
}

struct SearchResultItem: Codable, Identifiable, Equatable {
    var id: String = ""
    var contentType: String = "movie"
    var title: String = ""
    var originalTitle: String?
    var overview: String?
    var releaseDate: String?
    var firstAirDate: String?
    var voteAverage: String?
    var viewCount: Int64 = 0
    var posterPath: String?
    var backdropPath: String?
    var quality: String?
    var slug: String = ""
    var numberOfSeasons: Int?

    var isSeries: Bool {
        let t = contentType.lowercased()
        return t == "tv_series" || t == "series"
    }

    func toMovieItem() -> MovieItem {
        MovieItem(
            id: id,
            title: title,
            slug: slug,
            posterPath: posterPath,
            backdropPath: backdropPath,
            releaseDate: releaseDate ?? firstAirDate,
            voteAverage: voteAverage,
            viewCount: viewCount,
            quality: quality,
            contentType: isSeries ? "tv_series" : "movie"
        )
    }

    init(from decoder: Decoder) throws {
        let c = try decoder.container(keyedBy: CodingKeys.self)
        id = c.decodeFlexibleString(forKey: .id) ?? ""
        contentType = (try? c.decode(String.self, forKey: .contentType)) ?? "movie"
        title = (try? c.decode(String.self, forKey: .title)) ?? ""
        originalTitle = try? c.decode(String.self, forKey: .originalTitle)
        overview = try? c.decode(String.self, forKey: .overview)
        releaseDate = try? c.decode(String.self, forKey: .releaseDate)
        firstAirDate = try? c.decode(String.self, forKey: .firstAirDate)
        voteAverage = c.decodeFlexibleString(forKey: .voteAverage)
        viewCount = (try? c.decode(Int64.self, forKey: .viewCount)) ?? 0
        posterPath = try? c.decode(String.self, forKey: .posterPath)
        backdropPath = try? c.decode(String.self, forKey: .backdropPath)
        quality = try? c.decode(String.self, forKey: .quality)
        slug = (try? c.decode(String.self, forKey: .slug)) ?? ""
        numberOfSeasons = try? c.decode(Int.self, forKey: .numberOfSeasons)
    }
}
