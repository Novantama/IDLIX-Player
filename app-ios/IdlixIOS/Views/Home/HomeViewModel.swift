import Foundation
import Combine

@MainActor
final class HomeViewModel: ObservableObject {
    @Published var isLoading = true
    @Published var errorMessage: String?
    @Published var heroItems: [MovieItem] = []
    @Published var recommendations: [MovieItem] = []
    @Published var top10Movies: [Top10Item] = []
    @Published var top10Series: [Top10Item] = []
    @Published var curatedRows: [CuratedRow] = []
    @Published var popularMovies: [MovieItem] = []
    @Published var popularSeries: [MovieItem] = []
    @Published var actionMovies: [MovieItem] = []

    private let repo = IdlixRepository.shared
    private var hasLoadedOnce = false

    func load(force: Bool = false) async {
        if hasLoadedOnce && !force { return }
        if heroItems.isEmpty { isLoading = true }
        errorMessage = nil

        async let homepageTask = repo.getHomepageCurated()
        async let ranksTask = repo.getTrendingRanks()
        async let trendingTask = try? repo.getMovies(page: 1, limit: 20, sort: "popularity")
        async let popularTask = try? repo.getMovies(page: 1, limit: 20)
        async let seriesTask = try? repo.getSeries(page: 1, limit: 20, sort: "popularity")
        async let actionTask = try? repo.getMovies(page: 1, limit: 20, genre: "action")

        let homepage = await homepageTask
        let ranks = await ranksTask
        let trending = (await trendingTask)?.data ?? []
        let popular = (await popularTask)?.data ?? []
        let series = (await seriesTask)?.data.map { $0.toMovieItem() } ?? []
        let action = (await actionTask)?.data ?? []

        if trending.isEmpty && popular.isEmpty && series.isEmpty && homepage.hero.isEmpty {
            errorMessage = "Gagal memuat katalog IDLIX. Periksa koneksi internet atau ganti server di Pengaturan."
            isLoading = false
            return
        }

        let mRanks = ranks?.movieRankMap ?? [:]
        let sRanks = ranks?.seriesRankMap ?? [:]

        heroItems = Array((homepage.hero.isEmpty ? (trending.isEmpty ? popular : trending) : homepage.hero).prefix(5))
        top10Movies = Top10Builder.build(pools: [homepage.trendingPool, trending, popular], isSeries: false, rankMap: mRanks)
        top10Series = Top10Builder.build(pools: [homepage.trendingPool, series], isSeries: true, rankMap: sRanks)
        curatedRows = homepage.rows
        popularMovies = popular
        popularSeries = series
        actionMovies = action

        if AuthRepository.shared.isAuthenticated {
            recommendations = await WatchHistoryStore.shared.fetchRecommendations()
            await AuthRepository.shared.refreshUnreadNotifications()
            await WatchHistoryStore.shared.syncFromServer(force: force)
            await WatchlistStore.shared.syncFromServer(force: force)
        } else {
            recommendations = []
        }

        hasLoadedOnce = true
        isLoading = false
    }
}
