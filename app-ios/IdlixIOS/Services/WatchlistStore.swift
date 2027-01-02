import Foundation
import Combine

@MainActor
final class WatchlistStore: ObservableObject {
    static let shared = WatchlistStore()

    @Published private(set) var items: [WatchlistItem] = []

    private let storageKey = "idlix_watchlist_v1"
    private let api = IdlixAPIClient.shared
    private let syncCooldown: TimeInterval = 15
    private let gracePeriod: TimeInterval = 10

    private var lastSyncAt: Date?
    private var recentlyMutated: [String: Date] = [:]

    private init() {
        load()
    }

    private func load() {
        guard let data = UserDefaults.standard.data(forKey: storageKey),
              let decoded = try? JSONDecoder().decode([WatchlistItem].self, from: data) else { return }
        items = decoded.sorted { $0.addedAt > $1.addedAt }
    }

    private func persist() {
        items.sort { $0.addedAt > $1.addedAt }
        if let data = try? JSONEncoder().encode(items) {
            UserDefaults.standard.set(data, forKey: storageKey)
        }
    }

    func contains(contentId: String, slug: String? = nil) -> Bool {
        items.contains { item in
            (!contentId.isEmpty && item.contentId == contentId) ||
            (slug?.isEmpty == false && item.slug == slug)
        }
    }

    @discardableResult
    func toggle(_ item: WatchlistItem) -> Bool {
        let exists = contains(contentId: item.contentId, slug: item.slug)
        recentlyMutated[item.contentId] = Date()

        if exists {
            items.removeAll { $0.contentId == item.contentId || (!item.slug.isEmpty && $0.slug == item.slug) }
            persist()
            pushRemove(contentType: item.contentType, contentId: item.contentId)
            return false
        } else {
            var newItem = item
            newItem.addedAt = Int64(Date().timeIntervalSince1970 * 1000)
            newItem.syncedToAccount = false
            items.removeAll { $0.contentId == item.contentId }
            items.insert(newItem, at: 0)
            persist()
            pushAdd(contentType: item.contentType, contentId: item.contentId)
            return true
        }
    }

    func remove(contentId: String, contentType: String, slug: String? = nil) {
        recentlyMutated[contentId] = Date()
        items.removeAll { $0.contentId == contentId || (slug?.isEmpty == false && $0.slug == slug) }
        persist()
        pushRemove(contentType: contentType, contentId: contentId)
    }

    func clearSyncedItems() {
        items.removeAll { $0.syncedToAccount }
        persist()
    }

    func resetCacheAndSynced() {
        lastSyncAt = nil
        recentlyMutated.removeAll()
        clearSyncedItems()
    }

    func syncFromServer(force: Bool = false) async {
        guard AuthRepository.shared.isAuthenticated,
              let username = AuthRepository.shared.currentUser?.username.trimmingCharacters(in: .whitespaces).lowercased(),
              !username.isEmpty else { return }

        if !force, let lastSyncAt, Date().timeIntervalSince(lastSyncAt) < syncCooldown {
            return
        }

        guard let resp = try? await api.requestJSON(
            WatchlistPageResponse.self,
            path: "api/users/\(username)/watchlist",
            queryItems: [
                URLQueryItem(name: "page", value: "1"),
                URLQueryItem(name: "limit", value: "40")
            ]
        ) else { return }

        let now = Date()
        let baseMs = Int64(now.timeIntervalSince1970 * 1000)
        let remoteItems = resp.data.enumerated().compactMap { idx, entry in
            entry.toWatchlistItem(orderIndex: idx, baseTimestampMs: baseMs)
        }

        recentlyMutated = recentlyMutated.filter { now.timeIntervalSince($0.value) <= gracePeriod }

        var merged: [String: WatchlistItem] = [:]
        for local in items where !local.syncedToAccount || recentlyMutated[local.contentId] != nil {
            merged[local.contentId] = local
        }
        for remote in remoteItems {
            if merged[remote.contentId] == nil && recentlyMutated[remote.contentId] == nil {
                merged[remote.contentId] = remote
            }
        }
        items = Array(merged.values).sorted { $0.addedAt > $1.addedAt }
        lastSyncAt = now
        persist()
    }

    private func pushAdd(contentType: String, contentId: String) {
        guard AuthRepository.shared.isAuthenticated, FormatHelper.isUUID(contentId) else { return }
        Task {
            let req = WatchlistMutationRequest.forItem(contentType: contentType, contentId: contentId)
            if let body = try? api.encoder.encode(req),
               let (_, http) = try? await api.rawRequest(path: "api/watchlist", method: "POST", body: body),
               (200...299).contains(http.statusCode) {
                self.recentlyMutated[contentId] = Date()
                if let idx = self.items.firstIndex(where: { $0.contentId == contentId }) {
                    self.items[idx].syncedToAccount = true
                    self.persist()
                }
            }
        }
    }

    private func pushRemove(contentType: String, contentId: String) {
        guard AuthRepository.shared.isAuthenticated, FormatHelper.isUUID(contentId) else { return }
        Task {
            let req = WatchlistMutationRequest.forItem(contentType: contentType, contentId: contentId)
            if let body = try? api.encoder.encode(req),
               let (_, http) = try? await api.rawRequest(path: "api/watchlist", method: "DELETE", body: body),
               (200...299).contains(http.statusCode) {
                self.recentlyMutated[contentId] = Date()
            }
        }
    }
}
