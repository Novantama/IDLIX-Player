import SwiftUI

struct CatalogView: View {
    let kind: CatalogKind
    let onNavigate: (AppRoute) -> Void

    @StateObject private var vm: CatalogViewModel
    @Environment(\.horizontalSizeClass) private var sizeClass

    init(kind: CatalogKind, onNavigate: @escaping (AppRoute) -> Void) {
        self.kind = kind
        self.onNavigate = onNavigate
        _vm = StateObject(wrappedValue: CatalogViewModel(kind: kind))
    }

    private var columns: [GridItem] {
        let minWidth: CGFloat = sizeClass == .regular ? 150 : 108
        return [GridItem(.adaptive(minimum: minWidth), spacing: 12)]
    }

    private let sortOptions: [(id: String, label: String)] = [
        ("popularity", "Populer"),
        ("createdAt", "Terbaru"),
        ("voteAverage", "Rating Tertinggi")
    ]

    var body: some View {
        ScrollView {
            VStack(alignment: .leading, spacing: 14) {
                // Sort chips
                ScrollView(.horizontal, showsIndicators: false) {
                    HStack(spacing: 8) {
                        ForEach(sortOptions, id: \.id) { opt in
                            chipButton(title: opt.label, active: vm.selectedSort == opt.id) {
                                vm.selectedSort = opt.id
                                Task { await vm.reload() }
                            }
                        }
                    }
                    .padding(.horizontal, 16)
                }

                // Genre chips
                if !vm.genres.isEmpty {
                    ScrollView(.horizontal, showsIndicators: false) {
                        HStack(spacing: 8) {
                            chipButton(title: "Semua Genre", active: vm.selectedGenreSlug.isEmpty) {
                                vm.selectedGenreSlug = ""
                                Task { await vm.reload() }
                            }
                            ForEach(vm.genres) { genre in
                                chipButton(title: genre.name, active: vm.selectedGenreSlug == genre.slug) {
                                    vm.selectedGenreSlug = genre.slug
                                    Task { await vm.reload() }
                                }
                            }
                        }
                        .padding(.horizontal, 16)
                    }
                }

                if vm.isLoading && vm.items.isEmpty {
                    ProgressView().tint(IdlixTheme.idlixRed)
                        .frame(maxWidth: .infinity, minHeight: 280)
                } else if let err = vm.errorMessage, vm.items.isEmpty {
                    VStack(spacing: 10) {
                        Text(err).foregroundColor(IdlixTheme.errorRed).multilineTextAlignment(.center)
                        Button("Coba Lagi") { Task { await vm.reload() } }
                            .padding(.horizontal, 16).padding(.vertical, 8)
                            .background(IdlixTheme.idlixRed).foregroundColor(.white)
                            .clipShape(Capsule())
                    }
                    .frame(maxWidth: .infinity, minHeight: 260)
                } else {
                    LazyVGrid(columns: columns, spacing: 16) {
                        ForEach(vm.items) { item in
                            Button {
                                onNavigate(.detail(contentType: kind.navContentType, slug: item.slug))
                            } label: {
                                PosterCardView(item: item, width: sizeClass == .regular ? 148 : 110, showSeriesBadge: false)
                            }
                            .buttonStyle(.plain)
                            .onAppear {
                                Task { await vm.loadMoreIfNeeded(currentItem: item) }
                            }
                        }
                    }
                    .padding(.horizontal, 16)

                    if vm.isLoadingMore {
                        ProgressView().tint(IdlixTheme.idlixRed)
                            .frame(maxWidth: .infinity)
                            .padding(.vertical, 16)
                    }
                }
            }
            .padding(.vertical, 12)
        }
        .background(IdlixTheme.backgroundDark.ignoresSafeArea())
        .navigationTitle(kind.title)
        .refreshable {
            await vm.reload()
        }
        .task {
            if vm.items.isEmpty {
                await vm.loadInitial()
            }
        }
    }

    private func chipButton(title: String, active: Bool, action: @escaping () -> Void) -> some View {
        Button(action: action) {
            Text(title)
                .font(.caption.weight(.semibold))
                .padding(.horizontal, 14)
                .padding(.vertical, 7)
                .background(active ? IdlixTheme.idlixRed : IdlixTheme.surfaceVariantDark)
                .foregroundColor(.white)
                .clipShape(Capsule())
        }
    }
}
