import SwiftUI

struct HomeView: View {
    @StateObject private var vm = HomeViewModel()
    @EnvironmentObject private var appState: AppState
    @EnvironmentObject private var auth: AuthRepository
    @EnvironmentObject private var history: WatchHistoryStore
    @EnvironmentObject private var watchlist: WatchlistStore

    let onNavigate: (AppRoute) -> Void

    var body: some View {
        ScrollView {
            LazyVStack(alignment: .leading, spacing: 22) {
                if vm.isLoading && vm.heroItems.isEmpty {
                    ProgressView("Memuat Beranda...")
                        .tint(IdlixTheme.idlixRed)
                        .foregroundColor(IdlixTheme.textMuted)
                        .frame(maxWidth: .infinity, minHeight: 360)
                } else if let err = vm.errorMessage, vm.heroItems.isEmpty {
                    VStack(spacing: 12) {
                        Image(systemName: "wifi.exclamationmark")
                            .font(.system(size: 40))
                            .foregroundColor(IdlixTheme.errorRed)
                        Text(err)
                            .font(.subheadline)
                            .foregroundColor(IdlixTheme.textMuted)
                            .multilineTextAlignment(.center)
                            .padding(.horizontal, 28)
                        Button("Coba Lagi") {
                            Task { await vm.load(force: true) }
                        }
                        .font(.subheadline.weight(.bold))
                        .padding(.horizontal, 20)
                        .padding(.vertical, 10)
                        .background(IdlixTheme.idlixRed)
                        .foregroundColor(.white)
                        .clipShape(Capsule())
                    }
                    .frame(maxWidth: .infinity, minHeight: 360)
                } else {
                    HeroCarouselView(items: vm.heroItems) { item in
                        onNavigate(.detail(contentType: item.isSeries ? "tv_series" : "movie", slug: item.slug))
                    }

                    // Continue Watching online
                    let unfinished = history.unfinishedItems
                    if !unfinished.isEmpty {
                        VStack(alignment: .leading, spacing: 10) {
                            Text("Lanjutkan Menonton")
                                .font(.headline.weight(.bold))
                                .foregroundColor(.white)
                                .padding(.horizontal, 16)

                            ScrollView(.horizontal, showsIndicators: false) {
                                LazyHStack(spacing: 12) {
                                    ForEach(unfinished) { item in
                                        ContinueWatchingCardView(
                                            item: item,
                                            onTap: {
                                                onNavigate(.detail(
                                                    contentType: item.navContentType,
                                                    slug: item.resolvedSlug,
                                                    autoPlay: true,
                                                    resumeContentId: item.contentId,
                                                    season: item.seasonNumber,
                                                    episode: item.episodeNumber
                                                ))
                                            },
                                            onDismiss: {
                                                history.dismissItem(item)
                                            }
                                        )
                                    }
                                }
                                .padding(.horizontal, 16)
                            }
                        }
                    }

                    // Daftar Saya online
                    if !watchlist.items.isEmpty {
                        SwimlaneRowView(
                            title: "Daftar Saya",
                            items: watchlist.items.map { $0.toMovieItem() }
                        ) { item in
                            onNavigate(.detail(contentType: item.isSeries ? "tv_series" : "movie", slug: item.slug))
                        }
                    }

                    // Rekomendasi Untukmu
                    if !vm.recommendations.isEmpty {
                        SwimlaneRowView(title: "Rekomendasi Untukmu", items: vm.recommendations) { item in
                            onNavigate(.detail(contentType: item.isSeries ? "tv_series" : "movie", slug: item.slug))
                        }
                    }

                    // Top 10 Film & Serial
                    Top10RowView(title: "Top 10 Film Hari Ini", items: vm.top10Movies) { item in
                        onNavigate(.detail(contentType: "movie", slug: item.slug))
                    }

                    Top10RowView(title: "Top 10 Serial TV Hari Ini", items: vm.top10Series) { item in
                        onNavigate(.detail(contentType: "tv_series", slug: item.slug))
                    }

                    // Curated rows from /api/homepage?view=web-v1
                    ForEach(vm.curatedRows) { row in
                        SwimlaneRowView(title: row.title, items: row.items) { item in
                            onNavigate(.detail(contentType: item.isSeries ? "tv_series" : "movie", slug: item.slug))
                        }
                    }

                    if vm.curatedRows.isEmpty {
                        SwimlaneRowView(title: "Film Terbaru", items: vm.popularMovies) { item in
                            onNavigate(.detail(contentType: "movie", slug: item.slug))
                        }
                        SwimlaneRowView(title: "Serial TV Populer", items: vm.popularSeries) { item in
                            onNavigate(.detail(contentType: "tv_series", slug: item.slug))
                        }
                    }

                    SwimlaneRowView(title: "Film Aksi & Petualangan", items: vm.actionMovies) { item in
                        onNavigate(.detail(contentType: "movie", slug: item.slug))
                    }
                }
            }
            .padding(.bottom, 28)
        }
        .background(IdlixTheme.backgroundDark.ignoresSafeArea())
        .refreshable {
            await vm.load(force: true)
        }
        .navigationTitle("IDLIX")
        .navigationBarTitleDisplayMode(.inline)
        .toolbar {
            ToolbarItem(placement: .navigationBarLeading) {
                HStack(spacing: 6) {
                    Text("I")
                        .font(.system(size: 14, weight: .black))
                        .foregroundColor(.white)
                        .frame(width: 24, height: 24)
                        .background(IdlixTheme.idlixRed)
                        .clipShape(RoundedRectangle(cornerRadius: 5))
                    Text("IDLIX")
                        .font(.headline.weight(.black))
                        .foregroundColor(.white)
                }
            }
            ToolbarItem(placement: .navigationBarTrailing) {
                HStack(spacing: 12) {
                    if auth.isAuthenticated && !auth.viewingProfiles.isEmpty {
                        Button {
                            appState.isProfileSwitcherOpen = true
                        } label: {
                            Text(String((auth.activeProfile?.name ?? "P").prefix(1)).uppercased())
                                .font(.caption.weight(.bold))
                                .foregroundColor(.white)
                                .frame(width: 26, height: 26)
                                .background(IdlixTheme.surfaceVariantDark)
                                .overlay(Circle().stroke(IdlixTheme.idlixRed, lineWidth: 1))
                                .clipShape(Circle())
                        }
                    }

                    Button {
                        appState.isNotificationSheetOpen = true
                    } label: {
                        ZStack(alignment: .topTrailing) {
                            Image(systemName: "bell.fill")
                                .foregroundColor(.white)
                            if auth.unreadNotifications > 0 {
                                Text(auth.unreadNotifications > 9 ? "9+" : "\(auth.unreadNotifications)")
                                    .font(.system(size: 9, weight: .black))
                                    .foregroundColor(.white)
                                    .padding(.horizontal, 4)
                                    .padding(.vertical, 1)
                                    .background(IdlixTheme.idlixRed)
                                    .clipShape(Capsule())
                                    .offset(x: 6, y: -5)
                            }
                        }
                    }
                }
            }
        }
        .task {
            await vm.load()
        }
    }
}
