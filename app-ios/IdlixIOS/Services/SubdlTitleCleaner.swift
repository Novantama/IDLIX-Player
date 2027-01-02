import Foundation

struct CleanedTitle: Equatable {
    let title: String
    let year: Int?
}

enum SubdlTitleCleaner {
    private static let noisePatterns: [String] = [
        "(?i)\\bseason\\s*\\d+\\b",
        "(?i)\\bs\\d+\\s*e\\d+\\b",
        "(?i)\\bs\\d+\\b",
        "(?i)\\bepisode\\s*\\d+\\b",
        "(?i)\\beps?\\.?\\s*\\d+\\b",
        "(?i)\\bsub\\s*indo\\b",
        "(?i)\\bsubtitle\\s*indonesia\\b",
        "(?i)\\[\\s*(?:hd|cam|web-?dl|bluray|dvdrip|1080p|720p|480p)\\s*\\]",
        "(?i)\\(\\s*(?:hd|cam|web-?dl|bluray|dvdrip|1080p|720p|480p)\\s*\\)"
    ]

    static func clean(_ rawTitle: String) -> CleanedTitle {
        var text = rawTitle.trimmingCharacters(in: .whitespacesAndNewlines)
        var year: Int?

        if let parensRegex = try? NSRegularExpression(pattern: "\\s*[\\(\\[]\\s*(\\d{4})\\s*[\\)\\]]\\s*"),
           let match = parensRegex.firstMatch(in: text, range: NSRange(text.startIndex..., in: text)),
           let fullRange = Range(match.range, in: text),
           let yearRange = Range(match.range(at: 1), in: text) {
            year = Int(text[yearRange])
            text.replaceSubrange(fullRange, with: " ")
        } else if let endRegex = try? NSRegularExpression(pattern: "\\b(19\\d{2}|20\\d{2})\\b\\s*$"),
                  let match = endRegex.firstMatch(in: text, range: NSRange(text.startIndex..., in: text)),
                  let fullRange = Range(match.range, in: text),
                  let yearRange = Range(match.range(at: 1), in: text) {
            year = Int(text[yearRange])
            text.replaceSubrange(fullRange, with: " ")
        }

        for pattern in noisePatterns {
            if let regex = try? NSRegularExpression(pattern: pattern) {
                text = regex.stringByReplacingMatches(in: text, range: NSRange(text.startIndex..., in: text), withTemplate: " ")
            }
        }

        if let dashRegex = try? NSRegularExpression(pattern: "\\s*-\\s*(?:episode|season|eps)?\\s*\\d*\\s*$", options: .caseInsensitive) {
            text = dashRegex.stringByReplacingMatches(in: text, range: NSRange(text.startIndex..., in: text), withTemplate: "")
        }

        if let spaceRegex = try? NSRegularExpression(pattern: "\\s+") {
            text = spaceRegex.stringByReplacingMatches(in: text, range: NSRange(text.startIndex..., in: text), withTemplate: " ")
        }

        let trimmed = text.trimmingCharacters(in: CharacterSet(charactersIn: " -:_"))
        return CleanedTitle(title: trimmed.isEmpty ? rawTitle.trimmingCharacters(in: .whitespacesAndNewlines) : trimmed, year: year)
    }
}
