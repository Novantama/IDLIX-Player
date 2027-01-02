import Foundation
import Combine

enum AppTab: String, CaseIterable, Identifiable, Hashable {
    case home
    case movies
    case series
    case search
    case library
    case account

    var id: String { rawValue }

    var title: String {
        switch self {
        case .home: return "Beranda"
        case .movies: return "Film"
        case .series: return "Serial"
        case .search: return "Cari"
        case .library: return "Daftar Saya"
        case .account: return "Akun"
        }
    }

    var systemImage: String {
        switch self {
        case .home: return "house.fill"
        case .movies: return "film.fill"
        case .series: return "tv.fill"
        case .search: return "magnifyingglass"
        case .library: return "bookmark.fill"
        case .account: return "person.crop.circle.fill"
        }
    }
}

enum AppRoute: Hashable {
    case detail(contentType: String, slug: String, autoPlay: Bool = false, resumeContentId: String? = nil, season: Int? = nil, episode: Int? = nil)
    case library
}

@MainActor
final class AppState: ObservableObject {
    @Published var selectedTab: AppTab = .home
    @Published var isNotificationSheetOpen = false
    @Published var isProfileSwitcherOpen = false
    @Published var pendingNavigationRoute: AppRoute?

    let auth = AuthRepository.shared
    let history = WatchHistoryStore.shared
    let watchlist = WatchlistStore.shared
    let appearance = PlayerAppearanceStore.shared

    func bootstrap() async {
        await auth.bootstrapSession()
    }
}
