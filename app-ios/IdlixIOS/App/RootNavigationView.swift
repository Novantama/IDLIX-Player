import SwiftUI

struct RootNavigationView: View {
    @EnvironmentObject private var appState: AppState
    @Environment(\.horizontalSizeClass) private var sizeClass

    @State private var homePath: [AppRoute] = []
    @State private var moviesPath: [AppRoute] = []
    @State private var seriesPath: [AppRoute] = []
    @State private var searchPath: [AppRoute] = []
    @State private var accountPath: [AppRoute] = []
    @State private var splitSelection: AppTab? = .home
    @State private var splitPath: [AppRoute] = []

    var body: some View {
        Group {
            if sizeClass == .regular {
                iPadLayout
            } else {
                iPhoneLayout
            }
        }
        .background(IdlixTheme.backgroundDark.ignoresSafeArea())
        .tint(IdlixTheme.idlixRed)
        .sheet(isPresented: $appState.isNotificationSheetOpen) {
            NotificationsSheetView { contentType, slug in
                appState.isNotificationSheetOpen = false
                pushRoute(.detail(contentType: contentType, slug: slug))
            }
        }
        .sheet(isPresented: $appState.isProfileSwitcherOpen) {
            ProfileSwitcherSheet()
        }
    }

    private var iPhoneLayout: some View {
        TabView(selection: $appState.selectedTab) {
            NavigationStack(path: $homePath) {
                HomeView(onNavigate: { pushRoute($0, into: &homePath) })
                    .navigationDestination(for: AppRoute.self) { destinationView(for: $0) }
            }
            .tabItem { Label("Beranda", systemImage: "house.fill") }
            .tag(AppTab.home)

            NavigationStack(path: $moviesPath) {
                CatalogView(kind: .movie, onNavigate: { pushRoute($0, into: &moviesPath) })
                    .navigationDestination(for: AppRoute.self) { destinationView(for: $0) }
            }
            .tabItem { Label("Film", systemImage: "film.fill") }
            .tag(AppTab.movies)

            NavigationStack(path: $seriesPath) {
                CatalogView(kind: .series, onNavigate: { pushRoute($0, into: &seriesPath) })
                    .navigationDestination(for: AppRoute.self) { destinationView(for: $0) }
            }
            .tabItem { Label("Serial", systemImage: "tv.fill") }
            .tag(AppTab.series)

            NavigationStack(path: $searchPath) {
                SearchView(onNavigate: { pushRoute($0, into: &searchPath) })
                    .navigationDestination(for: AppRoute.self) { destinationView(for: $0) }
            }
            .tabItem { Label("Cari", systemImage: "magnifyingglass") }
            .tag(AppTab.search)

            NavigationStack(path: $accountPath) {
                AccountSettingsView(onOpenLibrary: { pushRoute(.library, into: &accountPath) })
                    .navigationDestination(for: AppRoute.self) { destinationView(for: $0) }
            }
            .tabItem { Label("Akun", systemImage: "person.crop.circle.fill") }
            .tag(AppTab.account)
        }
    }

    private var iPadLayout: some View {
        NavigationSplitView {
            List(AppTab.allCases, selection: $splitSelection) { tab in
                Label(tab.title, systemImage: tab.systemImage)
                    .tag(tab)
            }
            .scrollContentBackground(.hidden)
            .background(IdlixTheme.surfaceDark)
            .navigationTitle("IDLIX")
        } detail: {
            NavigationStack(path: $splitPath) {
                Group {
                    switch splitSelection ?? .home {
                    case .home:
                        HomeView(onNavigate: { pushRoute($0, into: &splitPath) })
                    case .movies:
                        CatalogView(kind: .movie, onNavigate: { pushRoute($0, into: &splitPath) })
                    case .series:
                        CatalogView(kind: .series, onNavigate: { pushRoute($0, into: &splitPath) })
                    case .search:
                        SearchView(onNavigate: { pushRoute($0, into: &splitPath) })
                    case .library:
                        LibraryView(onNavigate: { pushRoute($0, into: &splitPath) })
                    case .account:
                        AccountSettingsView(onOpenLibrary: { splitSelection = .library })
                    }
                }
                .navigationDestination(for: AppRoute.self) { destinationView(for: $0) }
            }
            .background(IdlixTheme.backgroundDark)
        }
        .onChange(of: splitSelection) { _ in
            splitPath.removeAll()
        }
    }

    @ViewBuilder
    private func destinationView(for route: AppRoute) -> some View {
        switch route {
        case .detail(let contentType, let slug, let autoPlay, let resumeId, let season, let episode):
            DetailView(
                contentType: contentType,
                slug: slug,
                autoPlay: autoPlay,
                resumeContentId: resumeId,
                resumeSeason: season,
                resumeEpisode: episode
            )
        case .library:
            LibraryView(onNavigate: { pushRoute($0) })
        }
    }

    private func pushRoute(_ route: AppRoute, into path: inout [AppRoute]) {
        path.append(route)
    }

    private func pushRoute(_ route: AppRoute) {
        if sizeClass == .regular {
            splitPath.append(route)
        } else {
            switch appState.selectedTab {
            case .home: homePath.append(route)
            case .movies: moviesPath.append(route)
            case .series: seriesPath.append(route)
            case .search: searchPath.append(route)
            case .library, .account: accountPath.append(route)
            }
        }
    }
}
