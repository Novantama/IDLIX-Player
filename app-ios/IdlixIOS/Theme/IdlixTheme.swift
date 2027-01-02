import SwiftUI
import UIKit

enum IdlixTheme {
    static let idlixRed = Color(hex: 0xE50914)
    static let idlixRedDark = Color(hex: 0xB81D24)
    static let idlixCyan = Color(hex: 0x00ADB5)

    static let backgroundDark = Color(hex: 0x0E0E12)
    static let surfaceDark = Color(hex: 0x16161E)
    static let surfaceVariantDark = Color(hex: 0x22222D)
    static let borderDark = Color(hex: 0x2A2A38)

    static let textWhite = Color.white
    static let textMuted = Color(hex: 0xAAAAAA)
    static let textDim = Color(hex: 0x6E6E7A)

    static let ratingGold = Color(hex: 0xFFB800)
    static let successGreen = Color(hex: 0x4ADE80)
    static let warningAmber = Color(hex: 0xFCD34D)
    static let errorRed = Color(hex: 0xF87171)

    static let backgroundUIColor = UIColor(red: 14.0/255.0, green: 14.0/255.0, blue: 18.0/255.0, alpha: 1.0)
}

extension Color {
    init(hex: UInt32, alpha: Double = 1.0) {
        let r = Double((hex >> 16) & 0xFF) / 255.0
        let g = Double((hex >> 8) & 0xFF) / 255.0
        let b = Double(hex & 0xFF) / 255.0
        self.init(.sRGB, red: r, green: g, blue: b, opacity: alpha)
    }

    init(argb: UInt32) {
        let a = Double((argb >> 24) & 0xFF) / 255.0
        let r = Double((argb >> 16) & 0xFF) / 255.0
        let g = Double((argb >> 8) & 0xFF) / 255.0
        let b = Double(argb & 0xFF) / 255.0
        self.init(.sRGB, red: r, green: g, blue: b, opacity: a)
    }
}

extension KeyedDecodingContainer {
    func decodeFlexibleString(forKey key: Key) -> String? {
        guard contains(key) else { return nil }
        if (try? decodeNil(forKey: key)) == true { return nil }
        if let str = try? decode(String.self, forKey: key) { return str }
        if let intVal = try? decode(Int.self, forKey: key) { return String(intVal) }
        if let doubleVal = try? decode(Double.self, forKey: key) { return String(doubleVal) }
        if let boolVal = try? decode(Bool.self, forKey: key) { return String(boolVal) }
        return nil
    }
}
