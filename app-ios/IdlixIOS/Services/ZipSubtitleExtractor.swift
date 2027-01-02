import Foundation
import Compression

enum ZipSubtitleExtractor {
    struct Entry {
        let name: String
        let data: Data
    }

    static func extractSubtitle(from archiveData: Data, preferIndonesian: Bool) -> (ext: String, data: Data)? {
        let bytes = [UInt8](archiveData)
        guard bytes.count >= 4, bytes[0] == 0x50, bytes[1] == 0x4B else {
            return nil
        }

        let entries = parseCentralDirectory(bytes: bytes)
        let valid = entries.filter { entry in
            let lower = entry.name.lowercased()
            let baseName = (entry.name as NSString).lastPathComponent
            return !entry.name.contains("__MACOSX") &&
                !baseName.hasPrefix(".") &&
                (lower.hasSuffix(".srt") || lower.hasSuffix(".vtt"))
        }

        guard !valid.isEmpty else { return nil }

        let chosen: Entry
        if preferIndonesian, let regex = try? NSRegularExpression(pattern: "(?:^|[^a-z])(id|ind|indo|indonesian|bahasa)(?:[^a-z]|$)") {
            chosen = valid.first(where: { entry in
                let lower = entry.name.lowercased()
                return regex.firstMatch(in: lower, range: NSRange(lower.startIndex..., in: lower)) != nil
            }) ?? valid[0]
        } else {
            chosen = valid[0]
        }

        let ext = chosen.name.lowercased().hasSuffix(".vtt") ? "vtt" : "srt"
        return (ext, chosen.data)
    }

    private static func parseCentralDirectory(bytes: [UInt8]) -> [Entry] {
        // Locate End of Central Directory (PK\x05\x06)
        guard let eocdOffset = findEOCD(bytes: bytes) else {
            return parseLocalHeaders(bytes: bytes)
        }
        let cdOffset = Int(readUInt32(bytes, at: eocdOffset + 16))
        let totalEntries = Int(readUInt16(bytes, at: eocdOffset + 10))
        guard cdOffset < bytes.count else { return parseLocalHeaders(bytes: bytes) }

        var results: [Entry] = []
        var offset = cdOffset
        for _ in 0..<totalEntries {
            guard offset + 46 <= bytes.count,
                  bytes[offset] == 0x50, bytes[offset + 1] == 0x4B,
                  bytes[offset + 2] == 0x01, bytes[offset + 3] == 0x02 else { break }

            let method = readUInt16(bytes, at: offset + 10)
            let compSize = Int(readUInt32(bytes, at: offset + 20))
            let uncompSize = Int(readUInt32(bytes, at: offset + 24))
            let nameLen = Int(readUInt16(bytes, at: offset + 28))
            let extraLen = Int(readUInt16(bytes, at: offset + 30))
            let commentLen = Int(readUInt16(bytes, at: offset + 32))
            let localOffset = Int(readUInt32(bytes, at: offset + 42))

            guard offset + 46 + nameLen <= bytes.count else { break }
            let nameData = Data(bytes[(offset + 46)..<(offset + 46 + nameLen)])
            let name = String(data: nameData, encoding: .utf8) ?? String(data: nameData, encoding: .isoLatin1) ?? ""
            offset += 46 + nameLen + extraLen + commentLen

            if name.hasSuffix("/") { continue }
            guard localOffset + 30 <= bytes.count,
                  bytes[localOffset] == 0x50, bytes[localOffset + 1] == 0x4B,
                  bytes[localOffset + 2] == 0x03, bytes[localOffset + 3] == 0x04 else { continue }

            let localNameLen = Int(readUInt16(bytes, at: localOffset + 26))
            let localExtraLen = Int(readUInt16(bytes, at: localOffset + 28))
            let dataStart = localOffset + 30 + localNameLen + localExtraLen
            let dataEnd = dataStart + compSize
            guard dataStart >= 0 && dataEnd <= bytes.count else { continue }

            if let extracted = decompress(bytes: bytes, start: dataStart, count: compSize, method: method, expectedSize: uncompSize) {
                results.append(Entry(name: name, data: extracted))
            }
        }
        return results
    }

    private static func parseLocalHeaders(bytes: [UInt8]) -> [Entry] {
        var results: [Entry] = []
        var offset = 0
        while offset + 30 <= bytes.count {
            guard bytes[offset] == 0x50, bytes[offset + 1] == 0x4B,
                  bytes[offset + 2] == 0x03, bytes[offset + 3] == 0x04 else { break }
            let method = readUInt16(bytes, at: offset + 8)
            let compSize = Int(readUInt32(bytes, at: offset + 18))
            let uncompSize = Int(readUInt32(bytes, at: offset + 22))
            let nameLen = Int(readUInt16(bytes, at: offset + 26))
            let extraLen = Int(readUInt16(bytes, at: offset + 28))
            let dataStart = offset + 30 + nameLen + extraLen
            let dataEnd = dataStart + compSize
            guard compSize > 0, dataEnd <= bytes.count else { break }

            let nameData = Data(bytes[(offset + 30)..<(offset + 30 + nameLen)])
            let name = String(data: nameData, encoding: .utf8) ?? ""
            if !name.hasSuffix("/"), let data = decompress(bytes: bytes, start: dataStart, count: compSize, method: method, expectedSize: uncompSize) {
                results.append(Entry(name: name, data: data))
            }
            offset = dataEnd
        }
        return results
    }

    private static func decompress(bytes: [UInt8], start: Int, count: Int, method: UInt16, expectedSize: Int) -> Data? {
        if method == 0 {
            return Data(bytes[start..<(start + count)])
        }
        guard method == 8 else { return nil }
        let src = Array(bytes[start..<(start + count)])
        var dstSize = max(expectedSize, count * 4, 4096)
        for _ in 0..<6 {
            var dst = [UInt8](repeating: 0, count: dstSize)
            let decoded = src.withUnsafeBufferPointer { srcPtr in
                dst.withUnsafeMutableBufferPointer { dstPtr in
                    compression_decode_buffer(
                        dstPtr.baseAddress!,
                        dstSize,
                        srcPtr.baseAddress!,
                        srcPtr.count,
                        nil,
                        COMPRESSION_ZLIB
                    )
                }
            }
            if decoded > 0 && decoded < dstSize {
                return Data(dst[0..<decoded])
            }
            if decoded == dstSize {
                dstSize *= 2
                continue
            }
            break
        }
        return nil
    }

    private static func findEOCD(bytes: [UInt8]) -> Int? {
        let minOffset = max(0, bytes.count - 65557)
        if bytes.count < 22 { return nil }
        for i in stride(from: bytes.count - 22, through: minOffset, by: -1) {
            if bytes[i] == 0x50 && bytes[i + 1] == 0x4B && bytes[i + 2] == 0x05 && bytes[i + 3] == 0x06 {
                return i
            }
        }
        return nil
    }

    private static func readUInt16(_ bytes: [UInt8], at offset: Int) -> UInt16 {
        UInt16(bytes[offset]) | (UInt16(bytes[offset + 1]) << 8)
    }

    private static func readUInt32(_ bytes: [UInt8], at offset: Int) -> UInt32 {
        UInt32(bytes[offset]) |
        (UInt32(bytes[offset + 1]) << 8) |
        (UInt32(bytes[offset + 2]) << 16) |
        (UInt32(bytes[offset + 3]) << 24)
    }
}
