import Foundation

struct SubtitleCue: Equatable, Identifiable {
    let id: Int
    let start: TimeInterval
    let end: TimeInterval
    let text: String
}

enum SubtitleParser {
    static func parse(_ raw: String) -> [SubtitleCue] {
        var text = raw
        if text.hasPrefix("\u{FEFF}") {
            text.removeFirst()
        }
        text = text
            .replacingOccurrences(of: "\r\n", with: "\n")
            .replacingOccurrences(of: "\r", with: "\n")

        let blocks = text.components(separatedBy: "\n\n")
        var cues: [SubtitleCue] = []
        var idx = 0

        for block in blocks {
            let lines = block
                .components(separatedBy: "\n")
                .map { $0.trimmingCharacters(in: .whitespaces) }
                .filter { !$0.isEmpty }
            guard !lines.isEmpty else { continue }
            if lines[0].uppercased().hasPrefix("WEBVTT") || lines[0].uppercased().hasPrefix("NOTE") || lines[0].uppercased().hasPrefix("STYLE") {
                continue
            }

            guard let timeLineIndex = lines.firstIndex(where: { $0.contains("-->") }) else { continue }
            let timeLine = lines[timeLineIndex]
            let parts = timeLine.components(separatedBy: "-->")
            guard parts.count >= 2 else { continue }

            let startRaw = parts[0].trimmingCharacters(in: .whitespaces)
            let endRaw = parts[1]
                .trimmingCharacters(in: .whitespaces)
                .components(separatedBy: .whitespaces)
                .first ?? ""

            guard let start = parseTimestamp(startRaw), let end = parseTimestamp(endRaw), end >= start else { continue }

            let textLines = lines[(timeLineIndex + 1)...]
            let joined = textLines.joined(separator: "\n")
            let cleaned = stripTagsAndDecodeEntities(joined).trimmingCharacters(in: .whitespacesAndNewlines)
            guard !cleaned.isEmpty else { continue }

            cues.append(SubtitleCue(id: idx, start: start, end: end, text: cleaned))
            idx += 1
        }

        return cues.sorted { $0.start < $1.start }
    }

    static func cueText(in cues: [SubtitleCue], at time: TimeInterval) -> String? {
        guard !cues.isEmpty else { return nil }
        var low = 0
        var high = cues.count - 1
        while low <= high {
            let mid = (low + high) / 2
            let cue = cues[mid]
            if time < cue.start {
                high = mid - 1
            } else if time > cue.end {
                low = mid + 1
            } else {
                return cue.text
            }
        }
        return nil
    }

    static func parseTimestamp(_ raw: String) -> TimeInterval? {
        let normalized = raw.replacingOccurrences(of: ",", with: ".").trimmingCharacters(in: .whitespaces)
        let components = normalized.components(separatedBy: ":")
        if components.count == 3 {
            guard let h = Double(components[0]), let m = Double(components[1]), let s = Double(components[2]) else { return nil }
            return h * 3600 + m * 60 + s
        } else if components.count == 2 {
            guard let m = Double(components[0]), let s = Double(components[1]) else { return nil }
            return m * 60 + s
        }
        return nil
    }

    private static func stripTagsAndDecodeEntities(_ input: String) -> String {
        var result = input
        if let tagRegex = try? NSRegularExpression(pattern: "<[^>]+>") {
            result = tagRegex.stringByReplacingMatches(in: result, range: NSRange(result.startIndex..., in: result), withTemplate: "")
        }
        if let assRegex = try? NSRegularExpression(pattern: "\\{\\\\[^}]+\\}") {
            result = assRegex.stringByReplacingMatches(in: result, range: NSRange(result.startIndex..., in: result), withTemplate: "")
        }
        result = result
            .replacingOccurrences(of: "&amp;", with: "&")
            .replacingOccurrences(of: "&lt;", with: "<")
            .replacingOccurrences(of: "&gt;", with: ">")
            .replacingOccurrences(of: "&quot;", with: "\"")
            .replacingOccurrences(of: "&#39;", with: "'")
            .replacingOccurrences(of: "&nbsp;", with: " ")
        return result
    }
}
