import SwiftUI

struct HeroCarouselView: View {
    let items: [MovieItem]
    let onTap: (MovieItem) -> Void

    @State private var currentIndex = 0
    @Environment(\.horizontalSizeClass) private var sizeClass

    private var heroHeight: CGFloat {
        sizeClass == .regular ? 440 : 320
    }

    var body: some View {
        if !items.isEmpty {
            TabView(selection: $currentIndex) {
                ForEach(Array(items.enumerated()), id: \.offset) { idx, item in
                    ZStack(alignment: .bottomLeading) {
                        AsyncImage(url: URL(string: item.fullBackdropURL)) { phase in
                            switch phase {
                            case .success(let image):
                                image.resizable().scaledToFill()
                            default:
                                IdlixTheme.surfaceDark
                            }
                        }
                        .frame(maxWidth: .infinity)
                        .frame(height: heroHeight)
                        .clipped()

                        LinearGradient(
                            colors: [.clear, IdlixTheme.backgroundDark.opacity(0.65), IdlixTheme.backgroundDark],
                            startPoint: .top,
                            endPoint: .bottom
                        )

                        VStack(alignment: .leading, spacing: 8) {
                            HStack(spacing: 8) {
                                Text(item.isSeries ? "SERIAL" : "FILM")
                                    .font(.caption2.weight(.black))
                                    .padding(.horizontal, 8)
                                    .padding(.vertical, 3)
                                    .background(IdlixTheme.idlixRed)
                                    .foregroundColor(.white)
                                    .clipShape(Capsule())

                                if item.formattedRating != "N/A" {
                                    HStack(spacing: 3) {
                                        Image(systemName: "star.fill")
                                            .font(.caption2)
                                            .foregroundColor(IdlixTheme.ratingGold)
                                        Text(item.formattedRating)
                                            .font(.caption.weight(.semibold))
                                            .foregroundColor(.white)
                                    }
                                }
                                if !item.yearText.isEmpty {
                                    Text(item.yearText)
                                        .font(.caption)
                                        .foregroundColor(IdlixTheme.textMuted)
                                }
                            }

                            Text(item.title)
                                .font(sizeClass == .regular ? .largeTitle.weight(.black) : .title2.weight(.black))
                                .foregroundColor(.white)
                                .lineLimit(2)

                            Button {
                                onTap(item)
                            } label: {
                                Label("Tonton Sekarang", systemImage: "play.fill")
                                    .font(.subheadline.weight(.bold))
                                    .padding(.horizontal, 18)
                                    .padding(.vertical, 10)
                                    .background(IdlixTheme.idlixRed)
                                    .foregroundColor(.white)
                                    .clipShape(RoundedRectangle(cornerRadius: 8))
                            }
                            .padding(.top, 2)
                        }
                        .padding(.horizontal, 16)
                        .padding(.bottom, 30)
                    }
                    .tag(idx)
                    .contentShape(Rectangle())
                    .onTapGesture { onTap(item) }
                }
            }
            .tabViewStyle(.page(indexDisplayMode: .automatic))
            .frame(height: heroHeight)
        }
    }
}
