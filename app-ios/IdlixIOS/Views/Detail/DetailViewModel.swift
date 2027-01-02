import Foundation
import Combine

struct NextEpisodeInfo: Equatable {
    let episode: EpisodeItem
    let seasonNumber: Int
    let seriesTitle: String
    let seriesSlug: String
}

@MainActor
final class DetailViewModel: ObservableObject {
    @Published var isLoadingDetail = true
    @Published var detailError: String?
    @Published var movie: MovieDetail?
    @Published var series: SeriesDetail?
    @Published var selectedSeason: Season?
    @Published var episodes: [EpisodeItem] = []
    @Published var selectedEpisode: EpisodeItem?
    @Published var playingEpisode: EpisodeItem?
    @Published var playingSeasonNumber: Int?

    @Published var isBookmarked = false
    @Published var isPlayerPresented = false

    // Stream state
    @Published var isStreamLoading = false
    @Published var countdownSeconds = 0
    @Published var streamError: String?
    @Published var resolvedStream: ResolvedPlayback?
    @Published var initialPositionMs: Int64 = 0
    @Published var pendingVerificationChallenge: PlaybackVerificationChallenge?

    // Subtitles & SubDL
    @Published var selectedSubtitle: SubtitleTrack?
    @Published var isSubtitleEnabled = false
    @Published var subdlSubtitles: [SubdlSubtitle] = []
    @Published var isSearchingSubdl = false
    @Published var subdlErrorMessage: String?
    @Published var manualSubdlTitle = ""

    // Next Episode
    @Published var nextEpisode: NextEpisodeInfo?
    @Published var isNextEpisodeDismissed = false

    private let repo = IdlixRepository.shared
    private let history = WatchHistoryStore.shared
    private let watchlist = WatchlistStore.shared

    private var currentContentId = ""
    private var currentContentType = "movie"
    private var currentContentTitle = ""
    private var currentSlug = ""
    private var currentPosterUrl: String?
    private var currentBackdropUrl: String?
    private var currentSeasonNumber: Int?
    private var currentEpisodeNumber: Int?
    private var activeProgressToken = ""
    private var activePlaybackSessionId = ""

    private var playbackTask: Task<Void, Never>?
    private var verificationContinuation: CheckedContinuation<String?, Never>?
    private var claimRefreshWindowStart = Date()
    private var claimRefreshAttempts = 0

    var activePlayerTitle: String {
        if let movie { return movie.title }
        if let series { return series.title }
        return currentContentTitle
    }

    var activePlayerSubtitle: String? {
        guard let ep = playingEpisode, let s = playingSeasonNumber else { return nil }
        return "S\(s)E\(ep.episodeNumber) • \(ep.displayTitle)"
    }

    func loadDetail(contentType: String, slug: String, autoPlay: Bool = false, resumeContentId: String? = nil, resumeSeason: Int? = nil, resumeEpisode: Int? = nil) async {
        isLoadingDetail = true
        detailError = nil
        let isSeriesType = (contentType == "tv_series" || contentType == "series" || contentType == "episode")

        if isSeriesType {
            guard let detail = await repo.getSeriesDetail(slug: slug) else {
                detailError = "Gagal memuat detail serial TV."
                isLoadingDetail = false
                return
            }
            series = detail
            movie = nil
            currentContentType = "episode"
            currentContentTitle = detail.title
            currentSlug = detail.slug
            currentPosterUrl = detail.fullPosterURL
            currentBackdropUrl = detail.fullBackdropURL
            isBookmarked = watchlist.contains(contentId: detail.id, slug: detail.slug)
            manualSubdlTitle = SubdlTitleCleaner.clean(detail.title).title

            let allSeasons = detail.seasons
            let targetSeason = resumeSeason.flatMap { num in allSeasons.first(where: { $0.seasonNumber == num }) }
                ?? allSeasons.first(where: { $0.seasonNumber == detail.defaultSeason?.seasonNumber })
                ?? allSeasons.first
                ?? Season(seasonNumber: 1, name: "Season 1")
            selectedSeason = targetSeason

            var loadedEps: [EpisodeItem] = []
            if let def = detail.defaultSeason, def.seasonNumber == targetSeason.seasonNumber, !def.episodes.isEmpty {
                loadedEps = def.episodes
            } else if let epResp = await repo.getEpisodeDetail(slug: detail.slug, season: targetSeason.seasonNumber, episode: resumeEpisode ?? 1) {
                loadedEps = epResp.season?.episodes ?? []
            }
            episodes = loadedEps

            let matchedEp = loadedEps.first(where: { resumeContentId != nil && $0.id == resumeContentId })
                ?? loadedEps.first(where: { resumeEpisode != nil && $0.episodeNumber == resumeEpisode })
                ?? loadedEps.first
            selectedEpisode = matchedEp
            isLoadingDetail = false

            if autoPlay, let matchedEp {
                playEpisode(series: detail, seasonNumber: targetSeason.seasonNumber, episode: matchedEp)
            }
        } else {
            guard let detail = await repo.getMovieDetail(slug: slug) else {
                detailError = "Gagal memuat detail film."
                isLoadingDetail = false
                return
            }
            movie = detail
            series = nil
            currentContentType = "movie"
            currentContentTitle = detail.title
            currentSlug = detail.slug
            currentPosterUrl = detail.fullPosterURL
            currentBackdropUrl = detail.fullBackdropURL
            isBookmarked = watchlist.contains(contentId: detail.id, slug: detail.slug)
            manualSubdlTitle = SubdlTitleCleaner.clean(detail.title).title
            isLoadingDetail = false

            if autoPlay {
                playMovie(detail)
            }
        }
    }

    func selectSeason(_ season: Season) async {
        guard let series else { return }
        selectedSeason = season
        if let def = series.defaultSeason, def.seasonNumber == season.seasonNumber, !def.episodes.isEmpty {
            episodes = def.episodes
            selectedEpisode = episodes.first
            return
        }
        episodes = []
        if let epResp = await repo.getEpisodeDetail(slug: series.slug, season: season.seasonNumber, episode: 1) {
            episodes = epResp.season?.episodes ?? []
            selectedEpisode = episodes.first
        }
    }

    func toggleBookmark() {
        if let movie {
            let item = WatchlistItem(
                contentId: movie.id,
                contentType: "movie",
                title: movie.title,
                slug: movie.slug,
                posterUrl: movie.fullPosterURL,
                backdropUrl: movie.fullBackdropURL,
                voteAverage: movie.voteAverage,
                year: movie.yearText,
                addedAt: Int64(Date().timeIntervalSince1970 * 1000),
                syncedToAccount: false
            )
            isBookmarked = watchlist.toggle(item)
        } else if let series {
            let item = WatchlistItem(
                contentId: series.id,
                contentType: "tv_series",
                title: series.title,
                slug: series.slug,
                posterUrl: series.fullPosterURL,
                backdropUrl: series.fullBackdropURL,
                voteAverage: series.voteAverage,
                year: series.yearText,
                addedAt: Int64(Date().timeIntervalSince1970 * 1000),
                syncedToAccount: false
            )
            isBookmarked = watchlist.toggle(item)
        }
    }

    func playCurrentMedia() {
        if let movie {
            playMovie(movie)
        } else if let series {
            let seasonNum = selectedSeason?.seasonNumber ?? 1
            if let ep = selectedEpisode ?? episodes.first {
                playEpisode(series: series, seasonNumber: seasonNum, episode: ep)
            }
        }
    }

    func playMovie(_ movie: MovieDetail) {
        currentContentId = movie.id
        currentContentType = "movie"
        currentContentTitle = movie.title
        currentSlug = movie.slug
        currentPosterUrl = movie.fullPosterURL
        currentBackdropUrl = movie.fullBackdropURL
        currentSeasonNumber = nil
        currentEpisodeNumber = nil
        nextEpisode = nil
        isNextEpisodeDismissed = false
        startPlayback(contentType: "movie", contentId: movie.id, title: movie.title)
    }

    func playEpisode(series: SeriesDetail, seasonNumber: Int, episode: EpisodeItem) {
        selectedEpisode = episode
        playingEpisode = episode
        playingSeasonNumber = seasonNumber
        currentContentId = episode.id
        currentContentType = "episode"
        currentContentTitle = "\(series.title) - S\(seasonNumber)E\(episode.episodeNumber)"
        currentSlug = series.slug
        currentPosterUrl = episode.fullStillURL.isEmpty ? series.fullPosterURL : episode.fullStillURL
        currentBackdropUrl = series.fullBackdropURL
        currentSeasonNumber = seasonNumber
        currentEpisodeNumber = episode.episodeNumber
        isNextEpisodeDismissed = false
        resolveNextEpisode(series: series, seasonNumber: seasonNumber, currentEpisode: episode)
        startPlayback(contentType: "episode", contentId: episode.id, title: currentContentTitle)
    }

    func playNextEpisode() {
        guard let next = nextEpisode, let series else { return }
        playEpisode(series: series, seasonNumber: next.seasonNumber, episode: next.episode)
    }

    func dismissNextEpisode() {
        isNextEpisodeDismissed = true
    }

    private func resolveNextEpisode(series: SeriesDetail, seasonNumber: Int, currentEpisode: EpisodeItem) {
        if let idx = episodes.firstIndex(where: { $0.id == currentEpisode.id }), idx + 1 < episodes.count {
            nextEpisode = NextEpisodeInfo(
                episode: episodes[idx + 1],
                seasonNumber: seasonNumber,
                seriesTitle: series.title,
                seriesSlug: series.slug
            )
            return
        }
        nextEpisode = nil
        Task {
            let sorted = series.seasons.sorted { $0.seasonNumber < $1.seasonNumber }
            if let nextSeason = sorted.first(where: { $0.seasonNumber > seasonNumber }),
               let epResp = await repo.getEpisodeDetail(slug: series.slug, season: nextSeason.seasonNumber, episode: 1),
               let firstEp = epResp.season?.episodes.first ?? epResp.episode {
                self.nextEpisode = NextEpisodeInfo(
                    episode: firstEp,
                    seasonNumber: nextSeason.seasonNumber,
                    seriesTitle: series.title,
                    seriesSlug: series.slug
                )
            }
        }
    }

    private func startPlayback(contentType: String, contentId: String, title: String) {
        playbackTask?.cancel()
        isStreamLoading = true
        streamError = nil
        countdownSeconds = 0
        resolvedStream = nil
        isPlayerPresented = true

        playbackTask = Task {
            let localSaved = history.find(contentId: contentId)?.positionMs ?? 0
            let resumeMs = await history.fetchResumePositionMs(
                contentType: contentType,
                contentId: contentId,
                localFallbackMs: localSaved
            )
            initialPositionMs = resumeMs

            let result = await repo.resolveStream(
                contentType: contentType,
                contentId: contentId,
                contentTitle: title,
                onCountdown: { [weak self] secs in
                    Task { @MainActor in
                        self?.countdownSeconds = secs
                    }
                },
                onVerificationRequired: { [weak self] challenge in
                    guard let self else { return nil }
                    return await self.awaitTurnstileVerification(challenge)
                }
            )

            guard !Task.isCancelled else { return }

            switch result {
            case .success(let stream):
                activeProgressToken = stream.progressToken
                activePlaybackSessionId = stream.playbackSessionId
                resolvedStream = stream
                let defaultSub = stream.subtitles.first(where: { $0.lang.lowercased() == "id" || $0.lang.lowercased() == "in" })
                    ?? stream.subtitles.first(where: { $0.lang.lowercased() == "en" })
                    ?? stream.subtitles.first
                selectedSubtitle = defaultSub
                isSubtitleEnabled = (defaultSub != nil)
                isStreamLoading = false
                countdownSeconds = 0
            case .failure(let err):
                isStreamLoading = false
                countdownSeconds = 0
                streamError = err.localizedDescription
            }
        }
    }

    private func awaitTurnstileVerification(_ challenge: PlaybackVerificationChallenge) async -> String? {
        await withCheckedContinuation { cont in
            verificationContinuation = cont
            pendingVerificationChallenge = challenge
        }
    }

    func submitVerificationToken(_ token: String?) {
        pendingVerificationChallenge = nil
        verificationContinuation?.resume(returning: token)
        verificationContinuation = nil
    }

    func refreshExpiredStream(resumePosMs: Int64) {
        guard let current = resolvedStream, !current.renewalToken.isEmpty else { return }
        if Date().timeIntervalSince(claimRefreshWindowStart) > 60 {
            claimRefreshWindowStart = Date()
            claimRefreshAttempts = 0
        }
        guard claimRefreshAttempts < 2 else { return }
        claimRefreshAttempts += 1

        Task {
            let res = await repo.refreshStreamClaim(
                current: current,
                contentType: currentContentType,
                contentId: currentContentId,
                contentTitle: currentContentTitle
            )
            if case .success(let refreshed) = res {
                activeProgressToken = refreshed.progressToken
                activePlaybackSessionId = refreshed.playbackSessionId
                initialPositionMs = max(0, resumePosMs)
                resolvedStream = refreshed
                streamError = nil
            }
        }
    }

    func saveProgress(positionMs: Int64, durationMs: Int64, forceFlush: Bool) {
        guard !currentContentId.isEmpty && durationMs > 0 else { return }
        history.updateProgress(
            contentId: currentContentId,
            contentType: currentContentType,
            title: currentContentTitle,
            slug: currentSlug,
            posterUrl: currentPosterUrl,
            backdropUrl: currentBackdropUrl,
            seasonNumber: currentSeasonNumber,
            episodeNumber: currentEpisodeNumber,
            positionMs: positionMs,
            durationMs: durationMs
        )
        history.reportPlaybackProgress(
            contentType: currentContentType,
            contentId: currentContentId,
            positionMs: positionMs,
            durationMs: durationMs,
            progressToken: activeProgressToken,
            playbackSessionId: activePlaybackSessionId,
            forceFlush: forceFlush
        )
    }

    // MARK: - Subtitles & SubDL

    func selectSubtitleTrack(_ track: SubtitleTrack?) {
        selectedSubtitle = track
        isSubtitleEnabled = (track != nil)
    }

    func searchSubdlSubtitles(overrideTitle: String? = nil) {
        let baseTitle = overrideTitle ?? (movie?.title ?? series?.title ?? currentContentTitle)
        let cleaned = SubdlTitleCleaner.clean(baseTitle)
        guard !cleaned.title.isEmpty else { return }
        isSearchingSubdl = true
        subdlErrorMessage = nil

        let query = SubdlQuery(
            filmName: cleaned.title,
            year: overrideTitle == nil ? cleaned.year : nil,
            type: currentContentType == "episode" ? "tv" : "movie",
            season: currentSeasonNumber,
            episode: currentEpisodeNumber,
            languages: "ID,EN"
        )
        Task {
            let result = await SubdlRepository.shared.search(query)
            isSearchingSubdl = false
            switch result {
            case .found(let subs, _):
                subdlSubtitles = subs
            case .notFound:
                subdlSubtitles = []
                subdlErrorMessage = "Subtitle tidak ditemukan di SubDL."
            case .error(_, let msg):
                subdlSubtitles = []
                subdlErrorMessage = msg
            }
        }
    }

    func submitManualSubdlSearch() {
        let q = manualSubdlTitle.trimmingCharacters(in: .whitespacesAndNewlines)
        guard q.count >= 2 else { return }
        searchSubdlSubtitles(overrideTitle: q)
    }

    func selectSubdlSubtitle(_ sub: SubdlSubtitle) async -> Bool {
        isSearchingSubdl = true
        let track = await SubdlRepository.shared.downloadSubtitle(sub)
        isSearchingSubdl = false
        guard let track else {
            subdlErrorMessage = "Gagal mengunduh subtitle SubDL."
            return false
        }
        if var stream = resolvedStream {
            stream.subtitles.removeAll { $0.path == track.path }
            stream.subtitles.insert(track, at: 0)
            resolvedStream = stream
        }
        selectedSubtitle = track
        isSubtitleEnabled = true
        return true
    }
}
