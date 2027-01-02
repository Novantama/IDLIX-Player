import Foundation

/// Decodes JSON strings, integers, doubles, booleans, or null safely into a String.
struct FlexibleString: Codable, Equatable, Hashable {
    let value: String

    init(_ value: String) {
        self.value = value
    }

    init(from decoder: Decoder) throws {
        let container = try decoder.singleValueContainer()
        if container.decodeNil() {
            value = ""
        } else if let str = try? container.decode(String.self) {
            value = str
        } else if let intVal = try? container.decode(Int.self) {
            value = String(intVal)
        } else if let doubleVal = try? container.decode(Double.self) {
            value = String(doubleVal)
        } else if let boolVal = try? container.decode(Bool.self) {
            value = String(boolVal)
        } else {
            value = ""
        }
    }

    func encode(to encoder: Encoder) throws {
        var container = encoder.singleValueContainer()
        try container.encode(value)
    }
}

enum TMDBImageHelper {
    static func resolve(_ raw: String?, size: String) -> String {
        let trimmed = raw?.trimmingCharacters(in: .whitespacesAndNewlines) ?? ""
        guard !trimmed.isEmpty else { return "" }
        if trimmed.lowercased().hasPrefix("http://") || trimmed.lowercased().hasPrefix("https://") {
            return trimmed
        }
        let path = trimmed.hasPrefix("/") ? trimmed : "/\(trimmed)"
        return "https://image.tmdb.org/t/p/\(size)\(path)"
    }

    static func posterURL(_ raw: String?) -> String { resolve(raw, size: "w342") }
    static func backdropURL(_ raw: String?) -> String { resolve(raw, size: "w1280") }
    static func backdropMediumURL(_ raw: String?) -> String { resolve(raw, size: "w780") }
    static func stillURL(_ raw: String?) -> String { resolve(raw, size: "w500") }
    static func profileURL(_ raw: String?) -> String { resolve(raw, size: "w342") }
}

enum FormatHelper {
    static func rating(_ raw: String?) -> String {
        guard let raw, let val = Double(raw), val > 0 else { return "N/A" }
        return String(format: "%.1f", val)
    }

    static func year(from dateStr: String?) -> String {
        guard let dateStr, dateStr.count >= 4 else { return "" }
        let prefix = String(dateStr.prefix(4))
        return prefix.allSatisfy({ $0.isNumber }) ? prefix : ""
    }

    static func time(seconds: TimeInterval) -> String {
        guard seconds.isFinite && seconds > 0 else { return "00:00" }
        let total = Int(seconds)
        let h = total / 3600
        let m = (total % 3600) / 60
        let s = total % 60
        if h > 0 {
            return String(format: "%d:%02d:%02d", h, m, s)
        }
        return String(format: "%02d:%02d", m, s)
    }

    static func isUUID(_ value: String) -> Bool {
        let pattern = "^[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[1-8][0-9a-fA-F]{3}-[89abAB][0-9a-fA-F]{3}-[0-9a-fA-F]{12}$"
        return value.range(of: pattern, options: .regularExpression) != nil
    }
}
