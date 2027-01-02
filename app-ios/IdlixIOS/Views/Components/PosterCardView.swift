import SwiftUI

struct PosterCardView: View {
    let item: MovieItem
    var width: CGFloat = 124
    var showSeriesBadge: Bool = true

    var body: some View {
        VStack(alignment: .leading, spacing: 6) {
            ZStack(alignment: .topTrailing) {
                AsyncImage(url: URL(string: item.fullPosterURL)) { phase in
                    switch phase {
                    case .success(let image):
                        image
                            .resizable()
                            .scaledToFill()
                    default:
                        ZStack {
                            IdlixTheme.surfaceVariantDark
                            Image(systemName: "film")
                                .foregroundColor(IdlixTheme.textDim)
                        }
                    }
                }
                .frame(width: width, height: width * 1.5)
                .clipShape(RoundedRectangle(cornerRadius: 10))
                .overlay(RoundedRectangle(cornerRadius: 10).stroke(IdlixTheme.borderDark.opacity(0.6), lineWidth: 0.5))

                HStack(spacing: 4) {
                    if let q = item.quality, !q.isEmpty {
                        Text(q)
                            .font(.system(size: 9, weight: .bold))
                            .padding(.horizontal, 5)
                            .padding(.vertical, 2)
                            .background(Color.black.opacity(0.72))
                            .foregroundColor(.white)
                            .clipShape(RoundedRectangle(cornerRadius: 4))
                    } else if showSeriesBadge && item.isSeries {
                        Text("SERIAL")
                            .font(.system(size: 9, weight: .bold))
                            .padding(.horizontal, 5)
                            .padding(.vertical, 2)
                            .background(IdlixTheme.idlixRed.opacity(0.9))
                            .foregroundColor(.white)
                            .clipShape(RoundedRectangle(cornerRadius: 4))
                    }
                }
                .padding(6)
            }

            Text(item.title)
                .font(.caption.weight(.semibold))
                .foregroundColor(.white)
                .lineLimit(1)
                .frame(width: width, alignment: .leading)

            HStack(spacing: 6) {
                if item.formattedRating != "N/A" {
                    HStack(spacing: 2) {
                        Image(systemName: "star.fill")
                            .font(.system(size: 9))
                            .foregroundColor(IdlixTheme.ratingGold)
                        Text(item.formattedRating)
                            .font(.caption2)
                            .foregroundColor(IdlixTheme.textMuted)
                    }
                }
                if !item.yearText.isEmpty {
                    Text(item.yearText)
                        .font(.caption2)
                        .foregroundColor(IdlixTheme.textDim)
                }
            }
            .frame(width: width, alignment: .leading)
        }
    }
}

struct Top10PosterCardView: View {
    let entry: Top10Item
    var width: CGFloat = 122

    var body: some View {
        HStack(alignment: .bottom, spacing: -14) {
            Text("\(entry.rank)")
                .font(.system(size: entry.rank >= 10 ? 58 : 74, weight: .black, design: .rounded))
                .foregroundColor(.white.opacity(0.92))
                .shadow(color: .black.opacity(0.8), radius: 3, x: 0, y: 2)
                .overlay(
                    Text("\(entry.rank)")
                        .font(.system(size: entry.rank >= 10 ? 58 : 74, weight: .black, design: .rounded))
                        .foregroundStyle(
                            LinearGradient(colors: [.white, IdlixTheme.idlixRed.opacity(0.85)], startPoint: .top, endPoint: .bottom)
                        )
                )
                .padding(.bottom, 18)
                .zIndex(1)

            PosterCardView(item: entry.item, width: width, showSeriesBadge: false)
                .zIndex(0)
        }
    }
}

struct ContinueWatchingCardView: View {
    let item: WatchHistoryItem
    let onTap: () -> Void
    let onDismiss: () -> Void

    var body: some View {
        VStack(alignment: .leading, spacing: 6) {
            ZStack(alignment: .topTrailing) {
                Button(action: onTap) {
                    ZStack(alignment: .bottom) {
                        AsyncImage(url: URL(string: item.backdropUrl ?? item.posterUrl ?? "")) { phase in
                            switch phase {
                            case .success(let image):
                                image.resizable().scaledToFill()
                            default:
                                ZStack {
                                    IdlixTheme.surfaceVariantDark
                                    Image(systemName: "play.rectangle.fill")
                                        .font(.title2)
                                        .foregroundColor(IdlixTheme.textDim)
                                }
                            }
                        }
                        .frame(width: 220, height: 124)
                        .clipped()

                        LinearGradient(colors: [.clear, .black.opacity(0.85)], startPoint: .center, endPoint: .bottom)
                            .frame(height: 54)

                        VStack(spacing: 4) {
                            HStack {
                                Image(systemName: "play.fill")
                                    .font(.caption2)
                                    .foregroundColor(.white)
                                Text(FormatHelper.time(seconds: TimeInterval(item.positionMs) / 1000.0))
                                    .font(.caption2.monospacedDigit())
                                    .foregroundColor(.white)
                                Spacer()
                            }
                            .padding(.horizontal, 8)

                            GeometryReader { geo in
                                ZStack(alignment: .leading) {
                                    Rectangle().fill(Color.white.opacity(0.25))
                                    Rectangle()
                                        .fill(IdlixTheme.idlixRed)
                                        .frame(width: geo.size.width * item.progressFraction)
                                }
                            }
                            .frame(height: 3)
                        }
                    }
                    .clipShape(RoundedRectangle(cornerRadius: 10))
                }
                .buttonStyle(.plain)

                Button(action: onDismiss) {
                    Image(systemName: "xmark")
                        .font(.system(size: 10, weight: .bold))
                        .foregroundColor(.white)
                        .frame(width: 24, height: 24)
                        .background(Color.black.opacity(0.72))
                        .clipShape(Circle())
                }
                .padding(6)
            }

            Text(item.title)
                .font(.caption.weight(.semibold))
                .foregroundColor(.white)
                .lineLimit(1)
                .frame(width: 220, alignment: .leading)
        }
    }
}
