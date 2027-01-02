import Foundation

struct PlaybackVerification: Codable, Equatable {
    var siteKey: String = ""
    var action: String = "play"

    init(siteKey: String = "", action: String = "play") {
        self.siteKey = siteKey
        self.action = action
    }

    init(from decoder: Decoder) throws {
        let c = try decoder.container(keyedBy: CodingKeys.self)
        siteKey = (try? c.decode(String.self, forKey: .siteKey)) ?? ""
        action = (try? c.decode(String.self, forKey: .action)) ?? "play"
    }
}

struct PrerollInfo: Codable, Equatable {
    var countdownSec: Int = 0
}

struct PlayInfoResponse: Codable {
    var kind: String = ""
    var gateToken: String = ""
    var serverNow: Int64 = 0
    var unlockAt: Int64 = 0
    var viewerTier: String = "guest"
    var maxHeight: Int = 720
    var preroll: PrerollInfo?
    var verification: PlaybackVerification?

    init(from decoder: Decoder) throws {
        let c = try decoder.container(keyedBy: CodingKeys.self)
        kind = (try? c.decode(String.self, forKey: .kind)) ?? ""
        gateToken = (try? c.decode(String.self, forKey: .gateToken)) ?? ""
        serverNow = (try? c.decode(Int64.self, forKey: .serverNow)) ?? 0
        unlockAt = (try? c.decode(Int64.self, forKey: .unlockAt)) ?? 0
        viewerTier = (try? c.decode(String.self, forKey: .viewerTier)) ?? "guest"
        maxHeight = (try? c.decode(Int.self, forKey: .maxHeight)) ?? 720
        preroll = try? c.decode(PrerollInfo.self, forKey: .preroll)
        verification = try? c.decode(PlaybackVerification.self, forKey: .verification)
    }
}

struct ClaimRequest: Codable {
    let gateToken: String
    let verificationToken: String?
}

struct RefreshClaimRequest: Codable {
    let renewalToken: String
    let progressToken: String?
}

struct ClaimResponse: Codable {
    var kind: String = ""
    var claim: String = ""
    var claimExpiresAt: Int64 = 0
    var redeemUrl: String = ""
    var videoId: String = ""
    var title: String = ""
    var durationSec: Int64 = 0
    var viewerTier: String = "guest"
    var maxHeight: Int = 720
    var qualityLadder: [Int] = []
    var serverNow: Int64 = 0
    var unlockAt: Int64 = 0
    var remainingMs: Int64 = 0
    var renewalToken: String = ""
    var progressToken: String = ""
    var playbackSessionId: String = ""

    init(from decoder: Decoder) throws {
        let c = try decoder.container(keyedBy: CodingKeys.self)
        kind = (try? c.decode(String.self, forKey: .kind)) ?? ""
        claim = (try? c.decode(String.self, forKey: .claim)) ?? ""
        claimExpiresAt = (try? c.decode(Int64.self, forKey: .claimExpiresAt)) ?? 0
        redeemUrl = (try? c.decode(String.self, forKey: .redeemUrl)) ?? ""
        videoId = c.decodeFlexibleString(forKey: .videoId) ?? ""
        title = (try? c.decode(String.self, forKey: .title)) ?? ""
        durationSec = (try? c.decode(Int64.self, forKey: .durationSec)) ?? 0
        viewerTier = (try? c.decode(String.self, forKey: .viewerTier)) ?? "guest"
        maxHeight = (try? c.decode(Int.self, forKey: .maxHeight)) ?? 720
        qualityLadder = (try? c.decode([Int].self, forKey: .qualityLadder)) ?? []
        serverNow = (try? c.decode(Int64.self, forKey: .serverNow)) ?? 0
        unlockAt = (try? c.decode(Int64.self, forKey: .unlockAt)) ?? 0
        remainingMs = (try? c.decode(Int64.self, forKey: .remainingMs)) ?? 0
        renewalToken = (try? c.decode(String.self, forKey: .renewalToken)) ?? ""
        progressToken = (try? c.decode(String.self, forKey: .progressToken)) ?? ""
        playbackSessionId = (try? c.decode(String.self, forKey: .playbackSessionId)) ?? ""
    }
}

struct ApiErrorResponse: Codable {
    var error: String = ""
    var message: String = ""
    var code: String = ""
    var scope: String?
    var retryAfter: Int64?
    var siteKey: String?
    var limit: Int?
    var currentCount: Int?

    var effectiveMessage: String {
        let e = error.trimmingCharacters(in: .whitespacesAndNewlines)
        return e.isEmpty ? message.trimmingCharacters(in: .whitespacesAndNewlines) : e
    }

    init(from decoder: Decoder) throws {
        let c = try decoder.container(keyedBy: CodingKeys.self)
        error = (try? c.decode(String.self, forKey: .error)) ?? ""
        message = (try? c.decode(String.self, forKey: .message)) ?? ""
        code = (try? c.decode(String.self, forKey: .code)) ?? ""
        scope = try? c.decode(String.self, forKey: .scope)
        retryAfter = try? c.decode(Int64.self, forKey: .retryAfter)
        siteKey = try? c.decode(String.self, forKey: .siteKey)
        limit = try? c.decode(Int.self, forKey: .limit)
        currentCount = try? c.decode(Int.self, forKey: .currentCount)
    }
}

struct PlaybackVerificationChallenge: Identifiable, Equatable {
    let id = UUID()
    let siteKey: String
    let action: String
    let originUrl: String
}

struct RedeemRequest: Codable {
    let claim: String
    var mode: String = "browser"
}

struct RedeemResponse: Codable {
    var code: String = ""
    var url: String = ""
    var expiresAt: Int64 = 0
    var mode: String = "browser"
    var ttlSeconds: Int64 = 3600
    var subtitles: [SubtitleTrack] = []
    var videoId: String = ""

    init(from decoder: Decoder) throws {
        let c = try decoder.container(keyedBy: CodingKeys.self)
        code = (try? c.decode(String.self, forKey: .code)) ?? ""
        url = (try? c.decode(String.self, forKey: .url)) ?? ""
        expiresAt = (try? c.decode(Int64.self, forKey: .expiresAt)) ?? 0
        mode = (try? c.decode(String.self, forKey: .mode)) ?? "browser"
        ttlSeconds = (try? c.decode(Int64.self, forKey: .ttlSeconds)) ?? 3600
        subtitles = (try? c.decode([SubtitleTrack].self, forKey: .subtitles)) ?? []
        videoId = c.decodeFlexibleString(forKey: .videoId) ?? ""
    }
}

struct SubtitleTrack: Codable, Identifiable, Equatable, Hashable {
    var id: String { "\(lang)|\(path)" }
    var lang: String = "id"
    var label: String = "Indonesian"
    var path: String = ""

    init(lang: String = "id", label: String = "Indonesian", path: String = "") {
        self.lang = lang
        self.label = label
        self.path = path
    }

    init(from decoder: Decoder) throws {
        let c = try decoder.container(keyedBy: CodingKeys.self)
        lang = (try? c.decode(String.self, forKey: .lang)) ?? "id"
        label = (try? c.decode(String.self, forKey: .label)) ?? "Indonesian"
        path = (try? c.decode(String.self, forKey: .path)) ?? ""
    }
}

struct ResolvedPlayback: Codable, Equatable {
    var title: String = ""
    var hlsMasterUrl: String = ""
    var subtitles: [SubtitleTrack] = []
    var durationSec: Int64 = 0
    var videoId: String = ""
    var viewerTier: String = "guest"
    var maxHeight: Int = 720
    var renewalToken: String = ""
    var progressToken: String = ""
    var playbackSessionId: String = ""
    var claimExpiresAt: Int64 = 0

    init(
        title: String = "",
        hlsMasterUrl: String = "",
        subtitles: [SubtitleTrack] = [],
        durationSec: Int64 = 0,
        videoId: String = "",
        viewerTier: String = "guest",
        maxHeight: Int = 720,
        renewalToken: String = "",
        progressToken: String = "",
        playbackSessionId: String = "",
        claimExpiresAt: Int64 = 0
    ) {
        self.title = title
        self.hlsMasterUrl = hlsMasterUrl
        self.subtitles = subtitles
        self.durationSec = durationSec
        self.videoId = videoId
        self.viewerTier = viewerTier
        self.maxHeight = maxHeight
        self.renewalToken = renewalToken
        self.progressToken = progressToken
        self.playbackSessionId = playbackSessionId
        self.claimExpiresAt = claimExpiresAt
    }

    init(from decoder: Decoder) throws {
        let c = try decoder.container(keyedBy: CodingKeys.self)
        title = (try? c.decode(String.self, forKey: .title)) ?? ""
        hlsMasterUrl = (try? c.decode(String.self, forKey: .hlsMasterUrl)) ?? ""
        subtitles = (try? c.decode([SubtitleTrack].self, forKey: .subtitles)) ?? []
        durationSec = (try? c.decode(Int64.self, forKey: .durationSec)) ?? 0
        videoId = c.decodeFlexibleString(forKey: .videoId) ?? ""
        viewerTier = (try? c.decode(String.self, forKey: .viewerTier)) ?? "guest"
        maxHeight = (try? c.decode(Int.self, forKey: .maxHeight)) ?? 720
        renewalToken = (try? c.decode(String.self, forKey: .renewalToken)) ?? ""
        progressToken = (try? c.decode(String.self, forKey: .progressToken)) ?? ""
        playbackSessionId = (try? c.decode(String.self, forKey: .playbackSessionId)) ?? ""
        claimExpiresAt = (try? c.decode(Int64.self, forKey: .claimExpiresAt)) ?? 0
    }
}

enum PlaybackSpeed: Float, CaseIterable, Identifiable {
    case x0_25 = 0.25
    case x0_5 = 0.5
    case x0_75 = 0.75
    case normal = 1.0
    case x1_25 = 1.25
    case x1_5 = 1.5
    case x2_0 = 2.0
    case x3_0 = 3.0
    case x5_0 = 5.0

    var id: Float { rawValue }

    var shortLabel: String {
        switch self {
        case .x0_25: return "0.25x"
        case .x0_5: return "0.5x"
        case .x0_75: return "0.75x"
        case .normal: return "1x"
        case .x1_25: return "1.25x"
        case .x1_5: return "1.5x"
        case .x2_0: return "2x"
        case .x3_0: return "3x"
        case .x5_0: return "5x"
        }
    }

    static func fromSpeed(_ speed: Float) -> PlaybackSpeed {
        guard speed.isFinite else { return .normal }
        let nearest = allCases.min(by: { abs($0.rawValue - speed) < abs($1.rawValue - speed) })
        if let nearest, abs(nearest.rawValue - speed) < 0.05 {
            return nearest
        }
        return .normal
    }
}

enum SubtitleSize: String, Codable, CaseIterable, Identifiable {
    case small = "SMALL"
    case medium = "MEDIUM"
    case large = "LARGE"
    case extraLarge = "EXTRA_LARGE"

    var id: String { rawValue }

    var label: String {
        switch self {
        case .small: return "Kecil"
        case .medium: return "Sedang"
        case .large: return "Besar"
        case .extraLarge: return "Sangat Besar"
        }
    }

    var fraction: CGFloat {
        switch self {
        case .small: return 0.040
        case .medium: return 0.0533
        case .large: return 0.065
        case .extraLarge: return 0.080
        }
    }
}

struct PlayerAppearance: Codable, Equatable {
    var backgroundColor: UInt32 = 0xFF000000
    var subtitleTextColor: UInt32 = 0xFFFFFFFF
    var subtitleBoxColor: UInt32 = 0x00000000
    var subtitleSize: SubtitleSize = .medium
    var subtitlePosX: Double = 0.50
    var subtitlePosY: Double = 0.90

    static let safeXRange: ClosedRange<Double> = 0.15...0.85
    static let safeYRange: ClosedRange<Double> = 0.08...0.95
}

enum PlayerAppearancePresets {
    static let backgroundColors: [UInt32] = [
        0xFF000000, // Pure Black
        0xFF121212, // Dark Charcoal
        0xFF0B192C, // Deep Navy
        0xFF0D2818, // Deep Forest Green
        0xFF1D1128, // Deep Purple
        0xFF1C130D  // Deep Espresso
    ]

    static let subtitleTextColors: [UInt32] = [
        0xFFFFFFFF, // White
        0xFFFFEB3B, // Yellow
        0xFF00E5FF, // Cyan
        0xFF69F0AE, // Mint
        0xFFFFAB40, // Amber
        0xFFE0E0E0  // Silver
    ]

    static let subtitleBoxColors: [(label: String, argb: UInt32)] = [
        ("Transparan", 0x00000000),
        ("50%", 0x80000000),
        ("75%", 0xC0000000),
        ("Solid", 0xFF000000)
    ]
}
