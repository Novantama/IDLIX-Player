import Foundation

struct LoginRequest: Codable {
    let identifier: String
    let password: String
    var replaceExistingSessions: Bool? = nil
}

struct LogoutRequest: Codable {
    var scope: String = "local"
}

struct RevokeSessionRequest: Codable {
    let sessionHandle: String
}

struct UserSubscription: Codable, Equatable {
    var tier: String?
    var status: String?
    var planName: String?
    var expiresAt: String?
}

struct UserPlan: Codable, Equatable {
    var id: String = ""
    var name: String = ""
    var slug: String = ""
    var type: String = ""
    var quality: String = ""
    var maxStreams: Int?

    init(id: String = "", name: String = "", slug: String = "", type: String = "", quality: String = "", maxStreams: Int? = nil) {
        self.id = id
        self.name = name
        self.slug = slug
        self.type = type
        self.quality = quality
        self.maxStreams = maxStreams
    }

    init(from decoder: Decoder) throws {
        let c = try decoder.container(keyedBy: CodingKeys.self)
        id = c.decodeFlexibleString(forKey: .id) ?? ""
        name = (try? c.decode(String.self, forKey: .name)) ?? ""
        slug = (try? c.decode(String.self, forKey: .slug)) ?? ""
        type = (try? c.decode(String.self, forKey: .type)) ?? ""
        quality = (try? c.decode(String.self, forKey: .quality)) ?? ""
        maxStreams = try? c.decode(Int.self, forKey: .maxStreams)
    }
}

struct IdlixUser: Codable, Equatable {
    var id: String = ""
    var username: String = ""
    var email: String?
    var displayName: String?
    var avatar: String?
    var role: String = "user"
    var emailVerified: Bool = false
    var isPremium: Bool?
    var tier: String?
    var planId: String?
    var planExpiresAt: String?
    var plan: UserPlan?
    var subscription: UserSubscription?

    var effectiveName: String {
        if let d = displayName?.trimmingCharacters(in: .whitespaces), !d.isEmpty { return d }
        if !username.trimmingCharacters(in: .whitespaces).isEmpty { return username }
        if let email = email, let prefix = email.split(separator: "@").first, !prefix.isEmpty {
            return String(prefix)
        }
        return "IDLIX User"
    }

    var isSubscriberOrPremium: Bool {
        if isPremium == true { return true }
        let r = role.lowercased()
        if r == "admin" || r == "moderator" { return true }
        if subscription?.status?.lowercased() == "active" { return true }
        if let p = plan, !p.type.isEmpty, p.type.lowercased() != "free" { return true }
        let t = tier?.lowercased() ?? ""
        return t == "premium" || t == "plus" || t == "subscriber"
    }

    var planDisplayLabel: String? {
        if let plan, !plan.name.trimmingCharacters(in: .whitespaces).isEmpty {
            let quality = plan.quality.trimmingCharacters(in: .whitespaces)
            return quality.isEmpty ? plan.name : "\(plan.name) • \(quality)"
        }
        if let planName = subscription?.planName?.trimmingCharacters(in: .whitespaces), !planName.isEmpty {
            return planName
        }
        if let tier = tier?.trimmingCharacters(in: .whitespaces), !tier.isEmpty {
            return tier.capitalized
        }
        return nil
    }

    init(
        id: String = "",
        username: String = "",
        email: String? = nil,
        displayName: String? = nil,
        avatar: String? = nil,
        role: String = "user",
        isPremium: Bool? = nil,
        tier: String? = nil,
        plan: UserPlan? = nil,
        subscription: UserSubscription? = nil
    ) {
        self.id = id
        self.username = username
        self.email = email
        self.displayName = displayName
        self.avatar = avatar
        self.role = role
        self.isPremium = isPremium
        self.tier = tier
        self.plan = plan
        self.subscription = subscription
    }

    init(from decoder: Decoder) throws {
        let c = try decoder.container(keyedBy: CodingKeys.self)
        id = c.decodeFlexibleString(forKey: .id) ?? ""
        username = (try? c.decode(String.self, forKey: .username)) ?? ""
        email = try? c.decode(String.self, forKey: .email)
        displayName = try? c.decode(String.self, forKey: .displayName)
        avatar = try? c.decode(String.self, forKey: .avatar)
        role = (try? c.decode(String.self, forKey: .role)) ?? "user"
        emailVerified = (try? c.decode(Bool.self, forKey: .emailVerified)) ?? false
        isPremium = try? c.decode(Bool.self, forKey: .isPremium)
        tier = try? c.decode(String.self, forKey: .tier)
        planId = c.decodeFlexibleString(forKey: .planId)
        planExpiresAt = try? c.decode(String.self, forKey: .planExpiresAt)
        plan = try? c.decode(UserPlan.self, forKey: .plan)
        subscription = try? c.decode(UserSubscription.self, forKey: .subscription)
    }
}

struct AuthMeResponse: Codable {
    var user: IdlixUser?
    var watchlistIds: [String] = []

    init(from decoder: Decoder) throws {
        let c = try decoder.container(keyedBy: CodingKeys.self)
        user = try? c.decode(IdlixUser.self, forKey: .user)
        watchlistIds = (try? c.decode([String].self, forKey: .watchlistIds)) ?? []
    }
}

struct AuthSessionClient: Codable, Equatable {
    var os: String?
    var browser: String?
    var surface: String?
    var osVersion: String?
    var appVersion: String?
    var appVersionCode: String?
    var browserVersion: String?
}

struct AuthSessionItem: Codable, Identifiable, Equatable {
    var id: String { sessionHandle }
    var sessionHandle: String = ""
    var client: AuthSessionClient?
    var status: String = "active"
    var isCurrent: Bool = false
    var firstSeenAt: String?
    var lastRefreshedAt: String?
    var expiresAt: String?
    var endedAt: String?

    var displayLabel: String {
        var parts: [String] = []
        if let s = client?.surface?.trimmingCharacters(in: .whitespaces), !s.isEmpty {
            parts.append(s.prefix(1).uppercased() + s.dropFirst())
        }
        if let os = client?.os?.trimmingCharacters(in: .whitespaces), !os.isEmpty {
            parts.append(os)
        }
        if let b = client?.browser?.trimmingCharacters(in: .whitespaces), !b.isEmpty {
            parts.append(b)
        }
        if let v = client?.appVersion?.trimmingCharacters(in: .whitespaces), !v.isEmpty {
            parts.append("v\(v)")
        }
        return parts.isEmpty ? "Device Session" : parts.joined(separator: " • ")
    }

    init(from decoder: Decoder) throws {
        let c = try decoder.container(keyedBy: CodingKeys.self)
        sessionHandle = (try? c.decode(String.self, forKey: .sessionHandle)) ?? ""
        client = try? c.decode(AuthSessionClient.self, forKey: .client)
        status = (try? c.decode(String.self, forKey: .status)) ?? "active"
        isCurrent = (try? c.decode(Bool.self, forKey: .isCurrent)) ?? false
        firstSeenAt = try? c.decode(String.self, forKey: .firstSeenAt)
        lastRefreshedAt = try? c.decode(String.self, forKey: .lastRefreshedAt)
        expiresAt = try? c.decode(String.self, forKey: .expiresAt)
        endedAt = try? c.decode(String.self, forKey: .endedAt)
    }
}

struct AuthSessionsResponse: Codable {
    var sessions: [AuthSessionItem] = []
    var activeCount: Int = 0
    var maxActiveSessions: Int = 0

    init(from decoder: Decoder) throws {
        let c = try decoder.container(keyedBy: CodingKeys.self)
        sessions = (try? c.decode([AuthSessionItem].self, forKey: .sessions)) ?? []
        activeCount = (try? c.decode(Int.self, forKey: .activeCount)) ?? 0
        maxActiveSessions = (try? c.decode(Int.self, forKey: .maxActiveSessions)) ?? 0
    }
}

enum AuthState: Equatable {
    case guest
    case authenticated(IdlixUser)

    var isAuthenticated: Bool {
        if case .authenticated = self { return true }
        return false
    }

    var user: IdlixUser? {
        if case .authenticated(let u) = self { return u }
        return nil
    }
}

enum AuthLoginResult {
    case success(IdlixUser)
    case deviceLimitReached(limit: Int, currentCount: Int)
    case error(message: String, code: String? = nil, retryAfter: Int64? = nil)
}

// MARK: - Multi-Viewing Profiles

struct ViewingProfile: Codable, Identifiable, Equatable {
    var id: String = ""
    var name: String = ""
    var avatar: String?
    var isPrimary: Bool = false
    var isKids: Bool = false
    var locked: Bool = false
    var pinProtected: Bool = false

    var requiresPin: Bool { locked || pinProtected }

    init(id: String = "", name: String = "", avatar: String? = nil, isPrimary: Bool = false, isKids: Bool = false, locked: Bool = false, pinProtected: Bool = false) {
        self.id = id
        self.name = name
        self.avatar = avatar
        self.isPrimary = isPrimary
        self.isKids = isKids
        self.locked = locked
        self.pinProtected = pinProtected
    }

    init(from decoder: Decoder) throws {
        let c = try decoder.container(keyedBy: CodingKeys.self)
        id = c.decodeFlexibleString(forKey: .id) ?? ""
        name = (try? c.decode(String.self, forKey: .name)) ?? ""
        avatar = try? c.decode(String.self, forKey: .avatar)
        isPrimary = (try? c.decode(Bool.self, forKey: .isPrimary)) ?? false
        isKids = (try? c.decode(Bool.self, forKey: .isKids)) ?? false
        locked = (try? c.decode(Bool.self, forKey: .locked)) ?? false
        pinProtected = (try? c.decode(Bool.self, forKey: .pinProtected)) ?? false
    }
}

struct ViewingProfilesResponse: Codable {
    var enabled: Bool = false
    var activeId: String?
    var profiles: [ViewingProfile] = []

    init(enabled: Bool = false, activeId: String? = nil, profiles: [ViewingProfile] = []) {
        self.enabled = enabled
        self.activeId = activeId
        self.profiles = profiles
    }

    init(from decoder: Decoder) throws {
        let c = try decoder.container(keyedBy: CodingKeys.self)
        enabled = (try? c.decode(Bool.self, forKey: .enabled)) ?? false
        activeId = c.decodeFlexibleString(forKey: .activeId)
        profiles = (try? c.decode([ViewingProfile].self, forKey: .profiles)) ?? []
    }
}

struct SelectViewingProfileRequest: Codable {
    let id: String
    var pin: String? = nil
}

// MARK: - Signals & Notifications

struct SignalNotificationCount: Codable {
    var unread: Int = 0
}

struct UserSignalsResponse: Codable {
    var notifications: SignalNotificationCount = SignalNotificationCount()

    init(from decoder: Decoder) throws {
        let c = try decoder.container(keyedBy: CodingKeys.self)
        notifications = (try? c.decode(SignalNotificationCount.self, forKey: .notifications)) ?? SignalNotificationCount()
    }
}

struct AccountNotificationItem: Codable, Identifiable, Equatable {
    var id: String = ""
    var type: String = ""
    var title: String?
    var message: String?
    var body: String?
    var link: String?
    var isRead: Bool = false
    var read: Bool = false
    var createdAt: String?

    var effectiveRead: Bool { isRead || read }

    var displayTitle: String {
        if let t = title?.trimmingCharacters(in: .whitespaces), !t.isEmpty { return t }
        switch type.lowercased() {
        case "new_release", "release": return "Rilis Baru"
        case "new_episode", "episode": return "Episode Baru"
        case "announcement": return "Pengumuman"
        case "subscription": return "Langganan"
        default: return "Notifikasi"
        }
    }

    var displayBody: String {
        if let m = message?.trimmingCharacters(in: .whitespaces), !m.isEmpty { return m }
        if let b = body?.trimmingCharacters(in: .whitespaces), !b.isEmpty { return b }
        return ""
    }

    func extractTargetNav() -> (contentType: String, slug: String)? {
        guard let raw = link?.trimmingCharacters(in: .whitespaces), !raw.isEmpty else { return nil }
        let path = raw.components(separatedBy: "?").first?.components(separatedBy: "#").first ?? raw
        if let regex = try? NSRegularExpression(pattern: "(?:^|/)movie/([^/]+)"),
           let match = regex.firstMatch(in: path, range: NSRange(path.startIndex..., in: path)),
           let range = Range(match.range(at: 1), in: path) {
            return ("movie", String(path[range]))
        }
        if let regex = try? NSRegularExpression(pattern: "(?:^|/)series/([^/]+)"),
           let match = regex.firstMatch(in: path, range: NSRange(path.startIndex..., in: path)),
           let range = Range(match.range(at: 1), in: path) {
            return ("tv_series", String(path[range]))
        }
        return nil
    }

    init(
        id: String = "",
        type: String = "",
        title: String? = nil,
        message: String? = nil,
        body: String? = nil,
        link: String? = nil,
        isRead: Bool = false,
        read: Bool = false,
        createdAt: String? = nil
    ) {
        self.id = id
        self.type = type
        self.title = title
        self.message = message
        self.body = body
        self.link = link
        self.isRead = isRead
        self.read = read
        self.createdAt = createdAt
    }

    init(from decoder: Decoder) throws {
        let c = try decoder.container(keyedBy: CodingKeys.self)
        id = c.decodeFlexibleString(forKey: .id) ?? UUID().uuidString
        type = (try? c.decode(String.self, forKey: .type)) ?? ""
        title = try? c.decode(String.self, forKey: .title)
        message = try? c.decode(String.self, forKey: .message)
        body = try? c.decode(String.self, forKey: .body)
        link = try? c.decode(String.self, forKey: .link)
        isRead = (try? c.decode(Bool.self, forKey: .isRead)) ?? false
        read = (try? c.decode(Bool.self, forKey: .read)) ?? false
        createdAt = try? c.decode(String.self, forKey: .createdAt)
    }
}

struct NotificationsListResponse: Codable {
    var items: [AccountNotificationItem] = []
    var notifications: [AccountNotificationItem] = []
    var data: [AccountNotificationItem] = []

    func allItems() -> [AccountNotificationItem] {
        if !items.isEmpty { return items }
        if !notifications.isEmpty { return notifications }
        return data
    }

    init(from decoder: Decoder) throws {
        let c = try decoder.container(keyedBy: CodingKeys.self)
        items = (try? c.decode([AccountNotificationItem].self, forKey: .items)) ?? []
        notifications = (try? c.decode([AccountNotificationItem].self, forKey: .notifications)) ?? []
        data = (try? c.decode([AccountNotificationItem].self, forKey: .data)) ?? []
    }
}
