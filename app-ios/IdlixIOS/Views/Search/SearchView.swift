import SwiftUI

struct SearchView: View {
    @StateObject private var vm = SearchViewModel()
    @Environment(\.horizontalSizeClass) private var sizeClass
    let onNavigate: (AppRoute) -> Void

    private var columns: [GridItem] {
        [GridItem(.adaptive(minimum: sizeClass == .regular ? 150 : 108), spacing: 12)]
    }

    var body: some View {
        ScrollView {
            VStack(alignment: .leading, spacing: 14) {
                if !vm.results.isEmpty {
                    Picker("Filter", selection: $vm.filter) {
                        Text("Semua").tag("all")
                        Text("Film").tag("movie")
                        Text("Serial").tag("tv_series")
                    }
                    .pickerStyle(.segmented)
                    .padding(.horizontal, 16)
                }

                if vm.isSearching {
                    ProgressView("Mencari...")
                        .tint(IdlixTheme.idlixRed)
                        .foregroundColor(IdlixTheme.textMuted)
                        .frame(maxWidth: .infinity, minHeight: 200)
                } else if vm.query.trimmingCharacters(in: .whitespaces).isEmpty {
                    if !vm.recentQueries.isEmpty {
                        VStack(alignment: .leading, spacing: 10) {
                            HStack {
                                Text("Pencarian Terakhir")
                                    .font(.headline)
                                    .foregroundColor(.white)
                                Spacer()
                                Button("Hapus") { vm.clearRecent() }
                                    .font(.caption)
                                    .foregroundColor(IdlixTheme.idlixRed)
                            }
                            .padding(.horizontal, 16)

                            ForEach(vm.recentQueries, id: \.self) { recent in
                                Button {
                                    vm.query = recent
                                    Task { await vm.executeSearch(recent) }
                                } label: {
                                    HStack {
                                        Image(systemName: "clock.arrow.circlepath")
                                            .foregroundColor(IdlixTheme.textDim)
                                        Text(recent).foregroundColor(.white)
                                        Spacer()
                                        Image(systemName: "arrow.up.left")
                                            .font(.caption)
                                            .foregroundColor(IdlixTheme.textDim)
                                    }
                                    .padding(.horizontal, 16)
                                    .padding(.vertical, 8)
                                }
                            }
                        }
                    } else {
                        VStack(spacing: 10) {
                            Image(systemName: "magnifyingglass")
                                .font(.system(size: 40))
                                .foregroundColor(IdlixTheme.textDim)
                            Text("Cari film atau serial TV favorit Anda.")
                                .font(.subheadline)
                                .foregroundColor(IdlixTheme.textMuted)
                        }
                        .frame(maxWidth: .infinity, minHeight: 260)
                    }
                } else if vm.filteredResults.isEmpty {
                    VStack(spacing: 10) {
                        Image(systemName: "film.stack")
                            .font(.system(size: 36))
                            .foregroundColor(IdlixTheme.textDim)
                        Text("Tidak ditemukan hasil untuk \"\(vm.query)\".")
                            .font(.subheadline)
                            .foregroundColor(IdlixTheme.textMuted)
                    }
                    .frame(maxWidth: .infinity, minHeight: 240)
                } else {
                    LazyVGrid(columns: columns, spacing: 16) {
                        ForEach(vm.filteredResults) { item in
                            Button {
                                onNavigate(.detail(contentType: item.isSeries ? "tv_series" : "movie", slug: item.slug))
                            } label: {
                                PosterCardView(item: item, width: sizeClass == .regular ? 148 : 110)
                            }
                            .buttonStyle(.plain)
                        }
                    }
                    .padding(.horizontal, 16)
                }
            }
            .padding(.vertical, 12)
        }
        .background(IdlixTheme.backgroundDark.ignoresSafeArea())
        .navigationTitle("Pencarian")
        .searchable(text: $vm.query, prompt: "Cari film atau serial...")
        .onChange(of: vm.query) { _ in
            vm.onQueryChanged()
        }
        .onSubmit(of: .search) {
            Task { await vm.executeSearch(vm.query) }
        }
    }
}
