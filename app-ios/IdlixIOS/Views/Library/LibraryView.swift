import SwiftUI

struct LibraryView: View {
    @EnvironmentObject private var watchlist: WatchlistStore
    @EnvironmentObject private var history: WatchHistoryStore
    @Environment(\.horizontalSizeClass) private var sizeClass
    let onNavigate: (AppRoute) -> Void

    @State private var selectedSegment = 0
    @State private var showClearConfirm = false

    private var columns: [GridItem] {
        [GridItem(.adaptive(minimum: sizeClass == .regular ? 150 : 108), spacing: 12)]
    }

    var body: some View {
        VStack(spacing: 0) {
            Picker("Koleksi", selection: $selectedSegment) {
                Text("Daftar Saya").tag(0)
                Text("Riwayat").tag(1)
            }
            .pickerStyle(.segmented)
            .padding(.horizontal, 16)
            .padding(.vertical, 10)

            ScrollView {
                if selectedSegment == 0 {
                    if watchlist.items.isEmpty {
                        emptyState(icon: "bookmark", text: "Daftar Saya masih kosong.")
                    } else {
                        LazyVGrid(columns: columns, spacing: 16) {
                            ForEach(watchlist.items) { item in
                                let movie = item.toMovieItem()
                                Button {
                                    onNavigate(.detail(contentType: movie.isSeries ? "tv_series" : "movie", slug: movie.slug))
                                } label: {
                                    PosterCardView(item: movie, width: sizeClass == .regular ? 148 : 110)
                                }
                                .buttonStyle(.plain)
                                .contextMenu {
                                    Button(role: .destructive) {
                                        watchlist.remove(contentId: item.contentId, contentType: item.contentType, slug: item.slug)
                                    } label: {
                                        Label("Hapus dari Daftar Saya", systemImage: "trash")
                                    }
                                }
                            }
                        }
                        .padding(16)
                    }
                } else {
                    if history.items.isEmpty {
                        emptyState(icon: "clock", text: "Riwayat tontonan masih kosong.")
                    } else {
                        LazyVStack(spacing: 10) {
                            ForEach(history.items) { item in
                                HStack(spacing: 12) {
                                    Button {
                                        onNavigate(.detail(
                                            contentType: item.navContentType,
                                            slug: item.resolvedSlug,
                                            autoPlay: true,
                                            resumeContentId: item.contentId,
                                            season: item.seasonNumber,
                                            episode: item.episodeNumber
                                        ))
                                    } label: {
                                        HStack(spacing: 12) {
                                            AsyncImage(url: URL(string: item.backdropUrl ?? item.posterUrl ?? "")) { phase in
                                                switch phase {
                                                case .success(let image): image.resizable().scaledToFill()
                                                default: IdlixTheme.surfaceVariantDark
                                                }
                                            }
                                            .frame(width: 96, height: 54)
                                            .clipShape(RoundedRectangle(cornerRadius: 8))

                                            VStack(alignment: .leading, spacing: 4) {
                                                Text(item.title)
                                                    .font(.subheadline.weight(.semibold))
                                                    .foregroundColor(.white)
                                                    .lineLimit(1)
                                                ProgressView(value: item.progressFraction)
                                                    .tint(IdlixTheme.idlixRed)
                                                Text("\(FormatHelper.time(seconds: TimeInterval(item.positionMs)/1000)) / \(FormatHelper.time(seconds: TimeInterval(item.durationMs)/1000))")
                                                    .font(.caption2.monospacedDigit())
                                                    .foregroundColor(IdlixTheme.textMuted)
                                            }
                                            Spacer()
                                        }
                                    }
                                    .buttonStyle(.plain)

                                    Button {
                                        history.dismissItem(item)
                                    } label: {
                                        Image(systemName: "trash")
                                            .font(.caption)
                                            .foregroundColor(IdlixTheme.textDim)
                                            .padding(8)
                                    }
                                }
                                .padding(10)
                                .background(IdlixTheme.surfaceDark)
                                .clipShape(RoundedRectangle(cornerRadius: 10))
                            }
                        }
                        .padding(16)
                    }
                }
            }
            .refreshable {
                await watchlist.syncFromServer(force: true)
                await history.syncFromServer(force: true)
            }
        }
        .background(IdlixTheme.backgroundDark.ignoresSafeArea())
        .navigationTitle("Koleksi")
        .toolbar {
            if selectedSegment == 1 && !history.items.isEmpty {
                ToolbarItem(placement: .navigationBarTrailing) {
                    Button("Bersihkan") { showClearConfirm = true }
                        .foregroundColor(IdlixTheme.idlixRed)
                }
            }
        }
        .alert("Hapus Semua Riwayat?", isPresented: $showClearConfirm) {
            Button("Batal", role: .cancel) {}
            Button("Hapus", role: .destructive) { history.clearAllHistory() }
        }
    }

    private func emptyState(icon: String, text: String) -> some View {
        VStack(spacing: 10) {
            Image(systemName: icon)
                .font(.system(size: 38))
                .foregroundColor(IdlixTheme.textDim)
            Text(text)
                .font(.subheadline)
                .foregroundColor(IdlixTheme.textMuted)
        }
        .frame(maxWidth: .infinity, minHeight: 280)
    }
}
