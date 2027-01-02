import Foundation
import Combine

@MainActor
final class WatchHistoryStore: ObservableObject {
    static let shared = WatchHistoryStore()

    @Published private(set) var items: [WatchHistoryItem] = []

    var unfinishedItems: [WatchHistoryItem] {
        items.filter { $0.isUnfinished }.sorted { $0.lastWatchedTime > $1.lastWatchedTime }
    }

    private let storageKey = "idlix_watch_history_v1"
    private let api = IdlixAPIClient.shared
    private let syncCooldown: TimeInterval = 15
    private let pushThrottle: TimeInterval = 15
    private let gracePeriod: TimeInterval = 10

    private var lastSyncAt: Date?
    private var recentlyPushed: [String: Date] = [:]

    private struct SessionTracker {
        var sequence: Int = 0
        var watchedSecondsAccum: Int = 0
        var lastTick: Date?
        var lastPush: Date?
        var lastPushedProgressSec: Int = -1
    }
    private var trackers: [String: SessionTracker] = [:]

    private init() {
        load()
    }

    private func load() {
        guard let data = UserDefaults.standard.data(forKey: storageKey),
              let decoded = try? JSONDecoder().decode([WatchHistoryItem].self, from: data) else { return }
        items = decoded.sorted { $0.lastWatchedTime > $1.lastWatchedTime }
    }

    private func persist() {
        let trimmed = Array(items.sorted { $0.lastWatchedTime > $1.lastWatchedTime }.prefix(60))
        items = trimmed
        if let data = try? JSONEncoder().encode(trimmed) {
            UserDefaults.standard.set(data, forKey: storageKey)
        }
    }

    func find(contentId: String) -> WatchHistoryItem? {
        items.first { $0.contentId == contentId }
    }

    func saveOrUpdate(_ entry: WatchHistoryItem) {
        if let idx = items.firstIndex(where: { $0.contentId == entry.contentId }) {
            items[idx] = entry
        } else {
            items.insert(entry, at: 0)
        }
        persist()
    }

    func updateProgress(contentId: String, contentType: String, title: String, slug: String?, posterUrl: String?, backdropUrl: String?, seasonNumber: Int?, episodeNumber: Int?, positionMs: Int64, durationMs: Int64) {
        guard !contentId.isEmpty && durationMs > 0 else { return }
        let nowMs = Int64(Date().timeIntervalSince1970 * 1000)
        if let idx = items.firstIndex(where: { $0.contentId == contentId }) {
            items[idx].positionMs = max(0, positionMs)
            items[idx].durationMs = durationMs
            items[idx].lastWatchedTime = nowMs
            if let slug, !slug.isEmpty { items[idx].slug = slug }
            if let posterUrl, !posterUrl.isEmpty { items[idx].posterUrl = posterUrl }
            if let backdropUrl, !backdropUrl.isEmpty { items[idx].backdropUrl = backdropUrl }
        } else {
            items.insert(WatchHistoryItem(
                contentId: contentId,
                contentType: contentType,
                title: title,
                posterUrl: posterUrl,
                backdropUrl: backdropUrl,
                slug: slug,
                episodeTitle: contentType == "episode" ? title : nil,
                seasonNumber: seasonNumber,
                episodeNumber: episodeNumber,
                positionMs: max(0, positionMs),
                durationMs: durationMs,
                lastWatchedTime: nowMs,
                syncedToAccount: false
            ), at: 0)
        }
        persist()
    }

    func clearSyncedItems() {
        items.removeAll { $0.syncedToAccount }
        persist()
    }

    func resetCacheAndSynced() {
        lastSyncAt = nil
        recentlyPushed.removeAll()
        trackers.removeAll()
        clearSyncedItems()
    }

    func syncFromServer(force: Bool = false) async {
        guard AuthRepository.shared.isAuthenticated else { return }
        if !force, let lastSyncAt, Date().timeIntervalSince(lastSyncAt) < syncCooldown {
            return
        }
        guard let resp = try? await api.requestJSON(WatchProgressListResponse.self, path: "api/watch-progress") else { return }
        let now = Date()
        let baseMs = Int64(now.timeIntervalSince1970 * 1000)
        let remoteItems = resp.items
            .filter { !$0.id.isEmpty }
            .enumerated()
            .map { idx, item in item.toWatchHistoryItem(orderIndex: idx, baseTimestampMs: baseMs) }

        recentlyPushed = recentlyPushed.filter { now.timeIntervalSince($0.value) <= gracePeriod }

        var mergedById: [String: WatchHistoryItem] = [:]
        // Keep local unsynced or recently pushed items
        for local in items where !local.syncedToAccount || recentlyPushed[local.contentId] != nil {
            mergedById[local.contentId] = local
        }
        for remote in remoteItems {
            if mergedById[remote.contentId] == nil {
                mergedById[remote.contentId] = remote
            }
        }
        items = Array(mergedById.values).sorted { $0.lastWatchedTime > $1.lastWatchedTime }
        lastSyncAt = now
        persist()
    }

    func fetchResumePositionMs(contentType: String, contentId: String, localFallbackMs: Int64) async -> Int64 {
        guard AuthRepository.shared.isAuthenticated,
              (contentType == "movie" || contentType == "episode"),
              FormatHelper.isUUID(contentId) else {
            return localFallbackMs
        }
        guard let remote = try? await api.requestJSON(
            WatchProgressSingleResponse.self,
            path: "api/watch-progress/\(contentType)/\(contentId)"
        ) else {
            return localFallbackMs
        }
        if remote.completed || remote.nearEnd { return 0 }
        if remote.progress > 0 { return remote.progress * 1000 }
        return localFallbackMs
    }

    func reportPlaybackProgress(
        contentType: String,
        contentId: String,
        positionMs: Int64,
        durationMs: Int64,
        progressToken: String,
        playbackSessionId: String,
        forceFlush: Bool = false
    ) {
        guard AuthRepository.shared.isAuthenticated else { return }
        guard contentType == "movie" || contentType == "episode" else { return }
        guard FormatHelper.isUUID(contentId), FormatHelper.isUUID(playbackSessionId) else { return }
        guard (80...2048).contains(progressToken.count) else { return }

        let durationSec = Int(durationMs / 1000)
        guard (1...86400).contains(durationSec) else { return }
        let progressSec = min(max(Int(positionMs / 1000), 0), durationSec)

        let now = Date()
        var tracker = trackers[playbackSessionId] ?? SessionTracker(lastTick: now)
        if let lastTick = tracker.lastTick {
            let delta = min(max(Int(now.timeIntervalSince(lastTick)), 0), 10)
            tracker.watchedSecondsAccum = min(tracker.watchedSecondsAccum + delta, 86400)
        }
        tracker.lastTick = now

        if !forceFlush && tracker.sequence > 0,
           let lastPush = tracker.lastPush,
           now.timeIntervalSince(lastPush) < pushThrottle {
            trackers[playbackSessionId] = tracker
            return
        }
        if tracker.sequence > 0 && progressSec == tracker.lastPushedProgressSec {
            trackers[playbackSessionId] = tracker
            return
        }

        tracker.sequence += 1
        tracker.lastPush = now
        tracker.lastPushedProgressSec = progressSec
        trackers[playbackSessionId] = tracker

        let payload = WatchProgressUpdateRequest(
            contentType: contentType,
            contentId: contentId,
            progress: progressSec,
            duration: durationSec,
            progressToken: progressToken,
            playbackSessionId: playbackSessionId,
            sequence: tracker.sequence,
            watchedSeconds: tracker.watchedSecondsAccum
        )

        Task {
            if let body = try? api.encoder.encode(payload),
               let (_, http) = try? await api.rawRequest(path: "api/watch-progress", method: "PATCH", body: body),
               (200...299).contains(http.statusCode) {
                self.recentlyPushed[contentId] = Date()
                if let idx = self.items.firstIndex(where: { $0.contentId == contentId }) {
                    self.items[idx].syncedToAccount = true
                    self.persist()
                }
            }
        }
    }

    func dismissItem(_ item: WatchHistoryItem) {
        items.removeAll { $0.contentId == item.contentId }
        recentlyPushed.removeValue(forKey: item.contentId)
        persist()
        guard AuthRepository.shared.isAuthenticated,
              (item.contentType == "movie" || item.contentType == "episode"),
              FormatHelper.isUUID(item.contentId) else { return }
        Task {
            _ = try? await api.rawRequest(
                path: "api/watch-progress/\(item.contentType)/\(item.contentId)",
                method: "DELETE"
            )
        }
    }

    func clearAllHistory() {
        items.removeAll()
        recentlyPushed.removeAll()
        trackers.removeAll()
        persist()
        guard AuthRepository.shared.isAuthenticated else { return }
        Task {
            _ = try? await api.rawRequest(path: "api/auth/me/watch-history", method: "DELETE")
        }
    }

    func fetchRecommendations() async -> [MovieItem] {
        guard AuthRepository.shared.isAuthenticated else { return [] }
        guard let resp = try? await api.requestJSON(WatchRecommendationsResponse.self, path: "api/watch-progress/recommendations") else {
            return []
        }
        return resp.items
            .filter { !$0.id.isEmpty && !$0.slug.isEmpty }
            .map { $0.toMovieItem() }
    }
}
