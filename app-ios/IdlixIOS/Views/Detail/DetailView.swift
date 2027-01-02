import SwiftUI

struct DetailView: View {
    let contentType: String
    let slug: String
    var autoPlay: Bool = false
    var resumeContentId: String? = nil
    var resumeSeason: Int? = nil
    var resumeEpisode: Int? = nil

    @StateObject private var vm = DetailViewModel()
    @Environment(\.horizontalSizeClass) private var sizeClass

    var body: some View {
        ScrollView {
            if vm.isLoadingDetail {
                ProgressView("Memuat detail...")
                    .tint(IdlixTheme.idlixRed)
                    .foregroundColor(IdlixTheme.textMuted)
                    .frame(maxWidth: .infinity, minHeight: 360)
            } else if let err = vm.detailError {
                VStack(spacing: 12) {
                    Image(systemName: "exclamationmark.triangle")
                        .font(.system(size: 36))
                        .foregroundColor(IdlixTheme.errorRed)
                    Text(err).foregroundColor(IdlixTheme.textMuted)
                }
                .frame(maxWidth: .infinity, minHeight: 320)
            } else if let movie = vm.movie {
                movieContent(movie)
            } else if let series = vm.series {
                seriesContent(series)
            }
        }
        .background(IdlixTheme.backgroundDark.ignoresSafeArea())
        .navigationBarTitleDisplayMode(.inline)
        .fullScreenCover(isPresented: $vm.isPlayerPresented) {
            NativePlayerView(viewModel: vm)
        }
        .task {
            await vm.loadDetail(
                contentType: contentType,
                slug: slug,
                autoPlay: autoPlay,
                resumeContentId: resumeContentId,
                resumeSeason: resumeSeason,
                resumeEpisode: resumeEpisode
            )
        }
    }

    private func movieContent(_ movie: MovieDetail) -> some View {
        VStack(alignment: .leading, spacing: 18) {
            headerSection(
                backdropURL: movie.fullBackdropURL,
                posterURL: movie.fullPosterURL,
                title: movie.title,
                rating: movie.formattedRating,
                year: movie.yearText,
                extraBadge: movie.quality ?? (movie.displayRuntime.map { "\($0)m" }),
                genres: movie.genres.map { $0.name },
                overview: movie.overview
            )
            castSection(movie.cast)
        }
        .padding(.bottom, 32)
    }

    private func seriesContent(_ series: SeriesDetail) -> some View {
        VStack(alignment: .leading, spacing: 18) {
            headerSection(
                backdropURL: series.fullBackdropURL,
                posterURL: series.fullPosterURL,
                title: series.title,
                rating: series.formattedRating,
                year: series.yearText,
                extraBadge: "\(series.numberOfSeasons) Season",
                genres: series.genres.map { $0.name },
                overview: series.overview
            )

            // Season Picker
            if !series.seasons.isEmpty {
                VStack(alignment: .leading, spacing: 10) {
                    Text("Episode")
                        .font(.headline.weight(.bold))
                        .foregroundColor(.white)
                        .padding(.horizontal, 16)

                    ScrollView(.horizontal, showsIndicators: false) {
                        HStack(spacing: 8) {
                            ForEach(series.seasons) { season in
                                let active = vm.selectedSeason?.seasonNumber == season.seasonNumber
                                Button {
                                    Task { await vm.selectSeason(season) }
                                } label: {
                                    Text(season.displayName)
                                        .font(.caption.weight(.bold))
                                        .padding(.horizontal, 14)
                                        .padding(.vertical, 8)
                                        .background(active ? IdlixTheme.idlixRed : IdlixTheme.surfaceVariantDark)
                                        .foregroundColor(.white)
                                        .clipShape(Capsule())
                                }
                            }
                        }
                        .padding(.horizontal, 16)
                    }

                    // Episodes list
                    if vm.episodes.isEmpty {
                        ProgressView().tint(IdlixTheme.idlixRed)
                            .frame(maxWidth: .infinity)
                            .padding(.vertical, 20)
                    } else {
                        LazyVStack(spacing: 10) {
                            ForEach(vm.episodes) { ep in
                                Button {
                                    vm.playEpisode(
                                        series: series,
                                        seasonNumber: vm.selectedSeason?.seasonNumber ?? 1,
                                        episode: ep
                                    )
                                } label: {
                                    HStack(spacing: 12) {
                                        ZStack {
                                            AsyncImage(url: URL(string: ep.fullStillURL.isEmpty ? series.fullPosterURL : ep.fullStillURL)) { phase in
                                                switch phase {
                                                case .success(let image): image.resizable().scaledToFill()
                                                default: IdlixTheme.surfaceVariantDark
                                                }
                                            }
                                            .frame(width: 112, height: 64)
                                            .clipped()
                                            Image(systemName: "play.circle.fill")
                                                .font(.title2)
                                                .foregroundColor(.white.opacity(0.9))
                                        }
                                        .clipShape(RoundedRectangle(cornerRadius: 8))

                                        VStack(alignment: .leading, spacing: 3) {
                                            Text("E\(ep.episodeNumber) • \(ep.displayTitle)")
                                                .font(.subheadline.weight(.semibold))
                                                .foregroundColor(.white)
                                                .lineLimit(1)
                                            if let overview = ep.overview, !overview.isEmpty {
                                                Text(overview)
                                                    .font(.caption)
                                                    .foregroundColor(IdlixTheme.textMuted)
                                                    .lineLimit(2)
                                            }
                                        }
                                        Spacer()
                                    }
                                    .padding(10)
                                    .background(IdlixTheme.surfaceDark)
                                    .clipShape(RoundedRectangle(cornerRadius: 10))
                                }
                                .buttonStyle(.plain)
                            }
                        }
                        .padding(.horizontal, 16)
                    }
                }
            }

            castSection(series.cast)
        }
        .padding(.bottom, 32)
    }

    private func headerSection(
        backdropURL: String,
        posterURL: String,
        title: String,
        rating: String,
        year: String,
        extraBadge: String?,
        genres: [String],
        overview: String?
    ) -> some View {
        VStack(alignment: .leading, spacing: 14) {
            ZStack(alignment: .bottomLeading) {
                AsyncImage(url: URL(string: backdropURL)) { phase in
                    switch phase {
                    case .success(let image): image.resizable().scaledToFill()
                    default: IdlixTheme.surfaceDark
                    }
                }
                .frame(maxWidth: .infinity)
                .frame(height: sizeClass == .regular ? 340 : 230)
                .clipped()

                LinearGradient(
                    colors: [.clear, IdlixTheme.backgroundDark],
                    startPoint: .top,
                    endPoint: .bottom
                )
            }

            HStack(alignment: .top, spacing: 14) {
                if sizeClass == .regular {
                    AsyncImage(url: URL(string: posterURL)) { phase in
                        switch phase {
                        case .success(let image): image.resizable().scaledToFill()
                        default: IdlixTheme.surfaceVariantDark
                        }
                    }
                    .frame(width: 140, height: 210)
                    .clipShape(RoundedRectangle(cornerRadius: 12))
                }

                VStack(alignment: .leading, spacing: 10) {
                    Text(title)
                        .font(sizeClass == .regular ? .title.weight(.black) : .title2.weight(.black))
                        .foregroundColor(.white)

                    HStack(spacing: 10) {
                        if rating != "N/A" {
                            HStack(spacing: 3) {
                                Image(systemName: "star.fill").foregroundColor(IdlixTheme.ratingGold)
                                Text(rating).fontWeight(.bold)
                            }
                            .font(.caption)
                            .foregroundColor(.white)
                        }
                        if !year.isEmpty {
                            Text(year).font(.caption).foregroundColor(IdlixTheme.textMuted)
                        }
                        if let extraBadge, !extraBadge.isEmpty {
                            Text(extraBadge)
                                .font(.caption2.weight(.bold))
                                .padding(.horizontal, 7)
                                .padding(.vertical, 3)
                                .background(IdlixTheme.surfaceVariantDark)
                                .foregroundColor(.white)
                                .clipShape(RoundedRectangle(cornerRadius: 4))
                        }
                    }

                    if !genres.isEmpty {
                        Text(genres.joined(separator: " • "))
                            .font(.caption)
                            .foregroundColor(IdlixTheme.textMuted)
                    }

                    HStack(spacing: 12) {
                        Button {
                            vm.playCurrentMedia()
                        } label: {
                            Label("Putar", systemImage: "play.fill")
                                .font(.subheadline.weight(.bold))
                                .padding(.horizontal, 26)
                                .padding(.vertical, 12)
                                .background(IdlixTheme.idlixRed)
                                .foregroundColor(.white)
                                .clipShape(RoundedRectangle(cornerRadius: 10))
                        }

                        Button {
                            vm.toggleBookmark()
                        } label: {
                            Label(vm.isBookmarked ? "Tersimpan" : "Daftar Saya", systemImage: vm.isBookmarked ? "checkmark" : "plus")
                                .font(.subheadline.weight(.semibold))
                                .padding(.horizontal, 18)
                                .padding(.vertical, 12)
                                .background(IdlixTheme.surfaceVariantDark)
                                .foregroundColor(.white)
                                .clipShape(RoundedRectangle(cornerRadius: 10))
                        }
                    }
                    .padding(.top, 4)

                    if let overview, !overview.isEmpty {
                        Text(overview)
                            .font(.subheadline)
                            .foregroundColor(IdlixTheme.textMuted)
                            .lineSpacing(3)
                            .padding(.top, 4)
                    }
                }
            }
            .padding(.horizontal, 16)
        }
    }

    @ViewBuilder
    private func castSection(_ cast: [CastMember]) -> some View {
        if !cast.isEmpty {
            VStack(alignment: .leading, spacing: 10) {
                Text("Pemeran")
                    .font(.headline.weight(.bold))
                    .foregroundColor(.white)
                    .padding(.horizontal, 16)

                ScrollView(.horizontal, showsIndicators: false) {
                    LazyHStack(spacing: 12) {
                        ForEach(cast.prefix(15)) { member in
                            VStack(spacing: 6) {
                                AsyncImage(url: URL(string: member.fullProfileURL)) { phase in
                                    switch phase {
                                    case .success(let image): image.resizable().scaledToFill()
                                    default:
                                        ZStack {
                                            IdlixTheme.surfaceVariantDark
                                            Image(systemName: "person.fill").foregroundColor(IdlixTheme.textDim)
                                        }
                                    }
                                }
                                .frame(width: 72, height: 72)
                                .clipShape(Circle())

                                Text(member.name)
                                    .font(.caption2.weight(.semibold))
                                    .foregroundColor(.white)
                                    .lineLimit(1)
                                    .frame(width: 82)
                                if let ch = member.character, !ch.isEmpty {
                                    Text(ch)
                                        .font(.system(size: 10))
                                        .foregroundColor(IdlixTheme.textDim)
                                        .lineLimit(1)
                                        .frame(width: 82)
                                }
                            }
                        }
                    }
                    .padding(.horizontal, 16)
                }
            }
        }
    }
}
