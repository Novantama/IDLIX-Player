import SwiftUI

struct SubtitleOverlayView: View {
    let text: String?
    let appearance: PlayerAppearance

    var body: some View {
        GeometryReader { geo in
            if let text, !text.isEmpty {
                let fontSize = max(13, min(38, geo.size.height * appearance.subtitleSize.fraction))
                let hasBox = ((appearance.subtitleBoxColor >> 24) & 0xFF) > 0
                let posX = min(max(appearance.subtitlePosX, PlayerAppearance.safeXRange.lowerBound), PlayerAppearance.safeXRange.upperBound)
                let posY = min(max(appearance.subtitlePosY, PlayerAppearance.safeYRange.lowerBound), PlayerAppearance.safeYRange.upperBound)

                Text(text)
                    .font(.system(size: fontSize, weight: .semibold))
                    .foregroundColor(Color(argb: appearance.subtitleTextColor))
                    .multilineTextAlignment(.center)
                    .padding(.horizontal, hasBox ? 12 : 6)
                    .padding(.vertical, hasBox ? 6 : 2)
                    .background(hasBox ? Color(argb: appearance.subtitleBoxColor) : Color.clear)
                    .clipShape(RoundedRectangle(cornerRadius: 6))
                    .shadow(color: hasBox ? .clear : .black.opacity(0.95), radius: 2, x: 1, y: 1)
                    .shadow(color: hasBox ? .clear : .black.opacity(0.85), radius: 4, x: 0, y: 0)
                    .frame(maxWidth: geo.size.width * 0.88)
                    .position(x: geo.size.width * posX, y: geo.size.height * posY)
                    .allowsHitTesting(false)
            }
        }
        .allowsHitTesting(false)
    }
}
