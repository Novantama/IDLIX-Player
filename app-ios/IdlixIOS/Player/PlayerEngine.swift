import Foundation
import AVFoundation
import AVKit
import Combine

@MainActor
final class PlayerEngine: NSObject, ObservableObject {
    let player = AVPlayer()

    @Published var isPlaying: Bool = false
    @Published var isBuffering: Bool = true
    @Published var currentTime: TimeInterval = 0
    @Published var duration: TimeInterval = 0
    @Published var playbackError: String?
    @Published var playbackSpeed: PlaybackSpeed = .normal
    @Published var isPiPPossible: Bool = false
    @Published var isPiPActive: Bool = false
    @Published var activeSubtitleText: String?
    @Published var isAspectFill: Bool = false

    var onProgressTick: ((TimeInterval, TimeInterval, Bool) -> Void)?
    var onClaimRefreshNeeded: ((Int64) -> Void)?

    private var pipController: AVPictureInPictureController?
    private var timeObserver: Any?
    private var statusObservation: NSKeyValueObservation?
    private var bufferEmptyObservation: NSKeyValueObservation?
    private var likelyToKeepUpObservation: NSKeyValueObservation?
    private var rateObservation: NSKeyValueObservation?
    private var failureNotificationObserver: NSObjectProtocol?
    private var endNotificationObserver: NSObjectProtocol?

    private var resourceLoaderDelegate: HLSResourceLoaderDelegate?
    private var resourceLoaderQueue = DispatchQueue(label: "com.idlix.ios.hls-loader")
    private var subtitleCues: [SubtitleCue] = []
    private var claimRefreshTask: Task<Void, Never>?
    private var pendingSeekSeconds: TimeInterval?

    override init() {
        super.init()
        configureAudioSession()
        player.allowsExternalPlayback = true
        player.usesExternalPlaybackWhileExternalScreenIsActive = true
        setupPeriodicObserver()
    }

    private func configureAudioSession() {
        let session = AVAudioSession.sharedInstance()
        try? session.setCategory(.playback, mode: .moviePlayback, policy: .longFormVideo)
        try? session.setActive(true)
    }

    func attachPlayerLayer(_ layer: AVPlayerLayer) {
        layer.player = player
        guard AVPictureInPictureController.isPictureInPictureSupported() else {
            isPiPPossible = false
            return
        }
        if pipController?.playerLayer === layer { return }
        let pip = AVPictureInPictureController(playerLayer: layer)
        pip?.delegate = self
        if #available(iOS 14.2, *) {
            pip?.canStartPictureInPictureAutomaticallyFromInline = true
        }
        pipController = pip
        isPiPPossible = true
    }

    func togglePiP() {
        guard let pipController else { return }
        if pipController.isPictureInPictureActive {
            pipController.stopPictureInPicture()
        } else if pipController.isPictureInPicturePossible {
            pipController.startPictureInPicture()
        }
    }

    func loadStream(
        rawURLString: String,
        startPositionMs: Int64 = 0,
        claimExpiresAtMs: Int64 = 0
    ) {
        playbackError = nil
        isBuffering = true
        pendingSeekSeconds = startPositionMs > 0 ? TimeInterval(startPositionMs) / 1000.0 : nil

        let api = IdlixAPIClient.shared
        let item: AVPlayerItem

        if api.isBackendMode {
            guard let proxied = api.proxiedHLSURL(for: rawURLString) else {
                playbackError = "URL stream proxy tidak valid."
                return
            }
            item = AVPlayerItem(url: proxied)
            resourceLoaderDelegate = nil
        } else {
            guard let originalURL = URL(string: rawURLString) else {
                playbackError = "URL stream tidak valid."
                return
            }
            let upstreamOrigin = api.upstreamOrigin
            let referer = "\(upstreamOrigin)/"
            let userAgent = IdlixAPIClient.defaultUserAgent
            let headers = [
                "Referer": referer,
                "Origin": upstreamOrigin,
                "User-Agent": userAgent
            ]

            if let customURL = HLSPlaylistRewriter.customSchemeURL(from: originalURL) {
                let delegate = HLSResourceLoaderDelegate(
                    referer: referer,
                    origin: upstreamOrigin,
                    userAgent: userAgent,
                    masterQuery: originalURL.query
                )
                self.resourceLoaderDelegate = delegate
                let asset = AVURLAsset(url: customURL, options: ["AVURLAssetHTTPHeaderFieldsKey": headers])
                asset.resourceLoader.setDelegate(delegate, queue: resourceLoaderQueue)
                item = AVPlayerItem(asset: asset)
            } else {
                let asset = AVURLAsset(url: originalURL, options: ["AVURLAssetHTTPHeaderFieldsKey": headers])
                item = AVPlayerItem(asset: asset)
            }
        }

        observeItem(item)
        player.replaceCurrentItem(with: item)
        player.defaultRate = playbackSpeed.rawValue
        player.play()
        player.rate = playbackSpeed.rawValue
        scheduleClaimRefresh(claimExpiresAtMs: claimExpiresAtMs)
    }

    func loadSubtitle(track: SubtitleTrack?, enabled: Bool) {
        subtitleCues = []
        activeSubtitleText = nil
        guard enabled, let track, !track.path.isEmpty else { return }

        Task {
            let text = await fetchSubtitleText(path: track.path)
            guard let text, !text.isEmpty else { return }
            let parsed = SubtitleParser.parse(text)
            self.subtitleCues = parsed
            self.activeSubtitleText = SubtitleParser.cueText(in: parsed, at: self.currentTime)
        }
    }

    private func fetchSubtitleText(path: String) async -> String? {
        if path.lowercased().hasPrefix("file://"), let url = URL(string: path) {
            return (try? String(contentsOf: url, encoding: .utf8)) ?? (try? String(contentsOf: url, encoding: .isoLatin1))
        }
        guard let url = IdlixAPIClient.shared.proxiedSubtitleURL(for: path) else { return nil }
        var req = URLRequest(url: url)
        req.timeoutInterval = 15
        req.setValue(IdlixAPIClient.defaultUserAgent, forHTTPHeaderField: "User-Agent")
        guard let (data, resp) = try? await URLSession.shared.data(for: req),
              let http = resp as? HTTPURLResponse,
              (200...299).contains(http.statusCode) else { return nil }
        return String(data: data, encoding: .utf8) ?? String(data: data, encoding: .isoLatin1)
    }

    func togglePlayPause() {
        if isPlaying {
            player.pause()
            onProgressTick?(currentTime, duration, true)
        } else {
            player.play()
            player.rate = playbackSpeed.rawValue
        }
    }

    func seek(to seconds: TimeInterval) {
        let clamped = max(0, min(seconds, max(duration, seconds)))
        let cm = CMTime(seconds: clamped, preferredTimescale: 600)
        player.seek(to: cm, toleranceBefore: .zero, toleranceAfter: .zero)
        currentTime = clamped
        activeSubtitleText = SubtitleParser.cueText(in: subtitleCues, at: clamped)
    }

    func skip(by delta: TimeInterval) {
        seek(to: currentTime + delta)
    }

    func setSpeed(_ speed: PlaybackSpeed) {
        playbackSpeed = speed
        player.defaultRate = speed.rawValue
        if isPlaying {
            player.rate = speed.rawValue
        }
    }

    func stop() {
        claimRefreshTask?.cancel()
        claimRefreshTask = nil
        onProgressTick?(currentTime, duration, true)
        player.pause()
        player.replaceCurrentItem(with: nil)
        cleanupItemObservers()
        if let obs = timeObserver {
            player.removeTimeObserver(obs)
            timeObserver = nil
        }
        rateObservation?.invalidate()
        rateObservation = nil
        subtitleCues = []
        activeSubtitleText = nil
        isPlaying = false
    }

    private func scheduleClaimRefresh(claimExpiresAtMs: Int64) {
        claimRefreshTask?.cancel()
        guard claimExpiresAtMs > 0 else { return }
        let nowMs = Int64(Date().timeIntervalSince1970 * 1000)
        let waitMs = claimExpiresAtMs - nowMs - 90_000
        guard waitMs > 5_000 else { return }
        claimRefreshTask = Task { [weak self] in
            try? await Task.sleep(nanoseconds: UInt64(waitMs) * 1_000_000)
            guard !Task.isCancelled, let self else { return }
            self.onClaimRefreshNeeded?(Int64(self.currentTime * 1000))
        }
    }

    private func setupPeriodicObserver() {
        let interval = CMTime(seconds: 0.25, preferredTimescale: 600)
        timeObserver = player.addPeriodicTimeObserver(forInterval: interval, queue: .main) { [weak self] time in
            guard let self else { return }
            let sec = time.seconds
            if sec.isFinite && sec >= 0 {
                self.currentTime = sec
                self.activeSubtitleText = SubtitleParser.cueText(in: self.subtitleCues, at: sec)
            }
            if let itemDuration = self.player.currentItem?.duration.seconds, itemDuration.isFinite && itemDuration > 0 {
                self.duration = itemDuration
            }
            self.isPlaying = (self.player.rate > 0 && self.player.timeControlStatus == .playing)
            self.onProgressTick?(self.currentTime, self.duration, false)
        }

        rateObservation = player.observe(\.timeControlStatus, options: [.new]) { [weak self] p, _ in
            Task { @MainActor in
                guard let self else { return }
                self.isPlaying = (p.timeControlStatus == .playing)
                self.isBuffering = (p.timeControlStatus == .waitingToPlayAtSpecifiedRate)
            }
        }
    }

    private func observeItem(_ item: AVPlayerItem) {
        cleanupItemObservers()

        statusObservation = item.observe(\.status, options: [.new]) { [weak self] it, _ in
            Task { @MainActor in
                guard let self else { return }
                switch it.status {
                case .readyToPlay:
                    self.isBuffering = false
                    if it.duration.seconds.isFinite && it.duration.seconds > 0 {
                        self.duration = it.duration.seconds
                    }
                    if let seekPos = self.pendingSeekSeconds {
                        self.pendingSeekSeconds = nil
                        self.seek(to: seekPos)
                    }
                case .failed:
                    self.isBuffering = false
                    let msg = it.error?.localizedDescription ?? "Gagal memutar video HLS."
                    self.playbackError = msg
                    self.onClaimRefreshNeeded?(Int64(self.currentTime * 1000))
                default:
                    break
                }
            }
        }

        bufferEmptyObservation = item.observe(\.isPlaybackBufferEmpty, options: [.new]) { [weak self] it, _ in
            Task { @MainActor in
                if it.isPlaybackBufferEmpty { self?.isBuffering = true }
            }
        }

        likelyToKeepUpObservation = item.observe(\.isPlaybackLikelyToKeepUp, options: [.new]) { [weak self] it, _ in
            Task { @MainActor in
                if it.isPlaybackLikelyToKeepUp { self?.isBuffering = false }
            }
        }

        failureNotificationObserver = NotificationCenter.default.addObserver(
            forName: .AVPlayerItemFailedToPlayToEndTime,
            object: item,
            queue: .main
        ) { [weak self] _ in
            Task { @MainActor in
                guard let self else { return }
                self.onClaimRefreshNeeded?(Int64(self.currentTime * 1000))
            }
        }

        endNotificationObserver = NotificationCenter.default.addObserver(
            forName: .AVPlayerItemDidPlayToEndTime,
            object: item,
            queue: .main
        ) { [weak self] _ in
            Task { @MainActor in
                guard let self else { return }
                self.onProgressTick?(self.duration, self.duration, true)
            }
        }
    }

    private func cleanupItemObservers() {
        statusObservation?.invalidate()
        bufferEmptyObservation?.invalidate()
        likelyToKeepUpObservation?.invalidate()
        statusObservation = nil
        bufferEmptyObservation = nil
        likelyToKeepUpObservation = nil
        if let obs = failureNotificationObserver {
            NotificationCenter.default.removeObserver(obs)
            failureNotificationObserver = nil
        }
        if let obs = endNotificationObserver {
            NotificationCenter.default.removeObserver(obs)
            endNotificationObserver = nil
        }
    }
}

extension PlayerEngine: AVPictureInPictureControllerDelegate {
    nonisolated func pictureInPictureControllerDidStartPictureInPicture(_ pictureInPictureController: AVPictureInPictureController) {
        Task { @MainActor in
            self.isPiPActive = true
        }
    }

    nonisolated func pictureInPictureControllerDidStopPictureInPicture(_ pictureInPictureController: AVPictureInPictureController) {
        Task { @MainActor in
            self.isPiPActive = false
        }
    }
}
