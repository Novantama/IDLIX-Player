import XCTest
@testable import IdlixIOS

final class IdlixIOSTests: XCTestCase {
    func testFlexibleStringDecoding() throws {
        struct Sample: Decodable {
            let rating: String?
            let count: String?
            let missing: String?

            enum CodingKeys: String, CodingKey { case rating, count, missing }

            init(from decoder: Decoder) throws {
                let c = try decoder.container(keyedBy: CodingKeys.self)
                rating = c.decodeFlexibleString(forKey: .rating)
                count = c.decodeFlexibleString(forKey: .count)
                missing = c.decodeFlexibleString(forKey: .missing)
            }
        }

        let json = #"{"rating": 8.4, "count": 42, "missing": null}"#.data(using: .utf8)!
        let decoded = try JSONDecoder().decode(Sample.self, from: json)
        XCTAssertEqual(decoded.rating, "8.4")
        XCTAssertEqual(decoded.count, "42")
        XCTAssertNil(decoded.missing)
    }

    func testUserPlanDisplayLabelAndNotificationTarget() {
        let user = IdlixUser(
            username: "budi",
            plan: UserPlan(name: "Premium", quality: "1080p")
        )
        XCTAssertEqual(user.planDisplayLabel, "Premium • 1080p")

        let movieNotif = AccountNotificationItem(link: "/movie/interstellar-2014?ref=bell")
        XCTAssertEqual(movieNotif.extractTargetNav()?.contentType, "movie")
        XCTAssertEqual(movieNotif.extractTargetNav()?.slug, "interstellar-2014")

        let seriesNotif = AccountNotificationItem(link: "https://z4.idlixku.com/series/breaking-bad#ep1")
        XCTAssertEqual(seriesNotif.extractTargetNav()?.contentType, "tv_series")
        XCTAssertEqual(seriesNotif.extractTargetNav()?.slug, "breaking-bad")
    }

    func testTop10BuilderOrderingAndFallback() {
        let m1 = MovieItem(id: "m1", title: "One", slug: "one", contentType: "movie")
        let m2 = MovieItem(id: "m2", title: "Two", slug: "two", contentType: "movie")
        let m3 = MovieItem(id: "m3", title: "Three", slug: "three", contentType: "movie")
        let s1 = MovieItem(id: "s1", title: "Series", slug: "series", contentType: "tv_series")

        let result = Top10Builder.build(
            pools: [[m1, m2, m3, s1]],
            isSeries: false,
            rankMap: ["m3": 1, "m1": 2],
            limit: 10
        )
        XCTAssertEqual(result.count, 3)
        XCTAssertEqual(result[0].item.id, "m3")
        XCTAssertEqual(result[0].rank, 1)
        XCTAssertEqual(result[1].item.id, "m1")
        XCTAssertEqual(result[1].rank, 2)
        XCTAssertEqual(result[2].item.id, "m2")
    }

    func testUpstreamResolverHelpers() {
        XCTAssertEqual(UpstreamResolver.normalizeOrigin("z4.idlixku.com/api"), "https://z4.idlixku.com")
        XCTAssertTrue(UpstreamResolver.isBlockedHost("internetpositif.id"))
        XCTAssertTrue(UpstreamResolver.isLocalOrPrivateHost("192.168.1.10"))
        XCTAssertFalse(UpstreamResolver.isLocalOrPrivateHost("z4.idlixku.com"))

        let siblings = UpstreamResolver.generateSiblingOrigins("https://z4.idlixku.com")
        XCTAssertTrue(siblings.contains("https://z5.idlixku.com"))
        XCTAssertTrue(siblings.contains("https://z3.idlixku.com"))
        XCTAssertTrue(siblings.contains("https://idlixku.com"))

        let ini = """
        [Upstream]
        Primary=https://z4.idlixku.com
        Mirrors=https://z4.idlixku.com,https://z5.idlixku.com
        """
        let parsed = ReleaseIniParser.parseUpstream(ini)
        XCTAssertEqual(parsed?.primary, "https://z4.idlixku.com")
        XCTAssertEqual(parsed?.mirrors, ["https://z4.idlixku.com", "https://z5.idlixku.com"])
    }

    func testSubdlTitleCleaner() {
        let cleaned = SubdlTitleCleaner.clean("Stranger Things Season 4 (2022) [1080p] Sub Indo")
        XCTAssertEqual(cleaned.title, "Stranger Things")
        XCTAssertEqual(cleaned.year, 2022)
    }

    func testSubtitleParserSRTAndVTT() {
        let srt = """
        1
        00:00:01,000 --> 00:00:03,500
        <i>Halo</i> dunia &amp; semesta!

        2
        00:00:05,000 --> 00:00:07,000
        Baris kedua
        """
        let cues = SubtitleParser.parse(srt)
        XCTAssertEqual(cues.count, 2)
        XCTAssertEqual(SubtitleParser.cueText(in: cues, at: 2.0), "Halo dunia & semesta!")
        XCTAssertNil(SubtitleParser.cueText(in: cues, at: 4.0))

        let vtt = """
        WEBVTT

        00:10.000 --> 00:12.500 align:center
        Testing VTT
        """
        let vttCues = SubtitleParser.parse(vtt)
        XCTAssertEqual(vttCues.count, 1)
        XCTAssertEqual(vttCues[0].text, "Testing VTT")
    }

    func testHLSPlaylistRewriterPreservesQuery() {
        let masterURL = URL(string: "https://cdn.example.com/v1/master.m3u8?t=abc123")!
        let playlist = """
        #EXTM3U
        #EXT-X-MEDIA:TYPE=AUDIO,URI="audio.m3u8"
        720p/index.m3u8
        seg001.ts
        """
        let rewritten = HLSPlaylistRewriter.rewrite(playlist: playlist, finalURL: masterURL, masterQuery: "t=abc123")
        XCTAssertTrue(rewritten.contains("idlix-hlss://cdn.example.com/v1/audio.m3u8?t=abc123"))
        XCTAssertTrue(rewritten.contains("idlix-hlss://cdn.example.com/v1/720p/index.m3u8?t=abc123"))
        XCTAssertTrue(rewritten.contains("https://cdn.example.com/v1/seg001.ts?t=abc123"))
    }

    func testZipSubtitleExtractorStoredEntry() {
        // Minimal valid ZIP archive containing one stored file "movie.id.srt"
        let fileName = Array("movie.id.srt".utf8)
        let content = Array("1\n00:00:01,000 --> 00:00:02,000\nHalo".utf8)

        func u16(_ v: UInt16) -> [UInt8] { [UInt8(v & 0xFF), UInt8((v >> 8) & 0xFF)] }
        func u32(_ v: UInt32) -> [UInt8] { [UInt8(v & 0xFF), UInt8((v >> 8) & 0xFF), UInt8((v >> 16) & 0xFF), UInt8((v >> 24) & 0xFF)] }

        var zip: [UInt8] = []
        // Local file header
        zip += [0x50, 0x4B, 0x03, 0x04] + u16(20) + u16(0) + u16(0) + u16(0) + u16(0) + u32(0)
        zip += u32(UInt32(content.count)) + u32(UInt32(content.count))
        zip += u16(UInt16(fileName.count)) + u16(0) + fileName + content

        let cdStart = UInt32(zip.count)
        // Central directory header
        zip += [0x50, 0x4B, 0x01, 0x02] + u16(20) + u16(20) + u16(0) + u16(0) + u16(0) + u16(0) + u32(0)
        zip += u32(UInt32(content.count)) + u32(UInt32(content.count))
        zip += u16(UInt16(fileName.count)) + u16(0) + u16(0) + u16(0) + u16(0) + u32(0) + u32(0) + fileName

        let cdSize = UInt32(zip.count) - cdStart
        // End of Central Directory
        zip += [0x50, 0x4B, 0x05, 0x06] + u16(0) + u16(0) + u16(1) + u16(1) + u32(cdSize) + u32(cdStart) + u16(0)

        let extracted = ZipSubtitleExtractor.extractSubtitle(from: Data(zip), preferIndonesian: true)
        XCTAssertNotNil(extracted)
        XCTAssertEqual(extracted?.ext, "srt")
        XCTAssertTrue(String(data: extracted!.data, encoding: .utf8)!.contains("Halo"))
    }

    func testPlaybackSpeedMapping() {
        XCTAssertEqual(PlaybackSpeed.fromSpeed(0.25), .x0_25)
        XCTAssertEqual(PlaybackSpeed.fromSpeed(1.5), .x1_5)
        XCTAssertEqual(PlaybackSpeed.fromSpeed(5.0), .x5_0)
        XCTAssertEqual(PlaybackSpeed.fromSpeed(9.9), .normal)
    }
}
