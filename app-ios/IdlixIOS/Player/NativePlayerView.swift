import SwiftUI
import AVFoundation

struct NativePlayerView: View {
    @ObservedObject var viewModel: DetailViewModel
    @ObservedObject var appearanceStore = PlayerAppearanceStore.shared
    @StateObject private var engine = PlayerEngine()
    @Environment(\.dismiss) private var dismiss

    @State private var showControls = true
    @State private var isLocked = false
    @State private var hideTimerTask: Task<Void, Never>?
    @State private var isSpeedSheetOpen = false
    @State private var isSubtitleSheetOpen = false
    @State private var skipFeedback: String?
    @State private var isDraggingSlider = false
    @State private var dragTime: TimeInterval = 0

    var body: some View {
        ZStack {
            Color(argb: appearanceStore.appearance.backgroundColor)
                .ignoresSafeArea()

            AVPlayerLayerView(
                engine: engine,
                videoGravity: engine.isAspectFill ? .resizeAspectFill : .resizeAspect
            )
            .ignoresSafeArea()

            if viewModel.isSubtitleEnabled {
                SubtitleOverlayView(
                    text: engine.activeSubtitleText,
                    appearance: appearanceStore.appearance
                )
            }

            // Gesture layer
            if !isLocked {
                HStack(spacing: 0) {
                    Color.clear
                        .contentShape(Rectangle())
                        .onTapGesture(count: 2) {
                            engine.skip(by: -10)
                            flashSkip("-10s")
                        }
                        .onTapGesture {
                            toggleControls()
                        }
                    Color.clear
                        .contentShape(Rectangle())
                        .onTapGesture(count: 2) {
                            engine.skip(by: 10)
                            flashSkip("+10s")
                        }
                        .onTapGesture {
                            toggleControls()
                        }
                }
                .ignoresSafeArea()
            } else {
                Color.clear
                    .contentShape(Rectangle())
                    .onTapGesture { showControls.toggle() }
                    .ignoresSafeArea()
            }

            // Double-tap skip feedback
            if let skipFeedback {
                Text(skipFeedback)
                    .font(.headline.weight(.bold))
                    .foregroundColor(.white)
                    .padding(.horizontal, 18)
                    .padding(.vertical, 10)
                    .background(Color.black.opacity(0.65))
                    .clipShape(Capsule())
                    .transition(.opacity)
            }

            // Loading / Countdown / Error overlay
            if viewModel.isStreamLoading || engine.isBuffering || viewModel.streamError != nil || engine.playbackError != nil {
                statusOverlay
            }

            // Controls overlay
            if showControls {
                controlsOverlay
                    .transition(.opacity)
            }

            // Next Episode prompt
            if let next = viewModel.nextEpisode,
               !viewModel.isNextEpisodeDismissed,
               engine.duration > 60,
               (engine.duration - engine.currentTime) <= 45 {
                VStack {
                    Spacer()
                    HStack {
                        Spacer()
                        nextEpisodeCard(next)
                            .padding(.trailing, 20)
                            .padding(.bottom, showControls ? 96 : 28)
                    }
                }
            }
        }
        .statusBar(hidden: !showControls)
        .onAppear {
            wireEngine()
            if let stream = viewModel.resolvedStream {
                engine.loadStream(
                    rawURLString: stream.hlsMasterUrl,
                    startPositionMs: viewModel.initialPositionMs,
                    claimExpiresAtMs: stream.claimExpiresAt
                )
                engine.loadSubtitle(track: viewModel.selectedSubtitle, enabled: viewModel.isSubtitleEnabled)
            }
            scheduleAutoHide()
        }
        .onDisappear {
            hideTimerTask?.cancel()
            engine.stop()
        }
        .onChange(of: viewModel.resolvedStream?.hlsMasterUrl) { newURL in
            guard let newURL, !newURL.isEmpty, let stream = viewModel.resolvedStream else { return }
            engine.loadStream(
                rawURLString: newURL,
                startPositionMs: viewModel.initialPositionMs,
                claimExpiresAtMs: stream.claimExpiresAt
            )
            engine.loadSubtitle(track: viewModel.selectedSubtitle, enabled: viewModel.isSubtitleEnabled)
        }
        .onChange(of: viewModel.selectedSubtitle?.path) { _ in
            engine.loadSubtitle(track: viewModel.selectedSubtitle, enabled: viewModel.isSubtitleEnabled)
        }
        .onChange(of: viewModel.isSubtitleEnabled) { enabled in
            engine.loadSubtitle(track: viewModel.selectedSubtitle, enabled: enabled)
        }
        .sheet(isPresented: $isSpeedSheetOpen) {
            speedSheet
                .presentationDetents([.medium])
        }
        .sheet(isPresented: $isSubtitleSheetOpen) {
            PlayerSubtitleSheet(viewModel: viewModel)
                .presentationDetents([.medium, .large])
        }
        .sheet(item: Binding(
            get: { viewModel.pendingVerificationChallenge },
            set: { if $0 == nil { viewModel.submitVerificationToken(nil) } }
        )) { challenge in
            TurnstileVerificationSheet(
                challenge: challenge,
                onToken: { token in viewModel.submitVerificationToken(token) },
                onCancel: { viewModel.submitVerificationToken(nil) }
            )
        }
        .preferredColorScheme(.dark)
    }

    private func wireEngine() {
        engine.onProgressTick = { posSec, durSec, forceFlush in
            viewModel.saveProgress(
                positionMs: Int64(posSec * 1000),
                durationMs: Int64(durSec * 1000),
                forceFlush: forceFlush
            )
        }
        engine.onClaimRefreshNeeded = { resumeMs in
            viewModel.refreshExpiredStream(resumePosMs: resumeMs)
        }
    }

    private var statusOverlay: some View {
        VStack(spacing: 12) {
            if let err = viewModel.streamError ?? engine.playbackError {
                Image(systemName: "exclamationmark.triangle.fill")
                    .font(.system(size: 36))
                    .foregroundColor(IdlixTheme.errorRed)
                Text(err)
                    .font(.subheadline)
                    .foregroundColor(.white)
                    .multilineTextAlignment(.center)
                    .padding(.horizontal, 28)
                Button {
                    engine.playbackError = nil
                    viewModel.playCurrentMedia()
                } label: {
                    Label("Coba Lagi", systemImage: "arrow.clockwise")
                        .font(.subheadline.weight(.bold))
                        .padding(.horizontal, 20)
                        .padding(.vertical, 10)
                        .background(IdlixTheme.idlixRed)
                        .foregroundColor(.white)
                        .clipShape(Capsule())
                }
            } else {
                ProgressView()
                    .progressViewStyle(.circular)
                    .tint(IdlixTheme.idlixRed)
                    .scaleEffect(1.3)
                if viewModel.countdownSeconds > 0 {
                    Text("Menyiapkan stream dalam \(viewModel.countdownSeconds) detik...")
                        .font(.subheadline.weight(.semibold))
                        .foregroundColor(.white)
                } else if viewModel.isStreamLoading {
                    Text("Membuka sesi pemutaran...")
                        .font(.subheadline)
                        .foregroundColor(IdlixTheme.textMuted)
                }
            }
        }
        .padding(24)
        .background(Color.black.opacity(0.65))
        .clipShape(RoundedRectangle(cornerRadius: 16))
    }

    private var controlsOverlay: some View {
        VStack {
            // Top bar
            HStack(spacing: 12) {
                Button {
                    engine.stop()
                    dismiss()
                } label: {
                    Image(systemName: "chevron.down")
                        .font(.title3.weight(.bold))
                        .frame(width: 40, height: 40)
                        .background(Color.black.opacity(0.45))
                        .clipShape(Circle())
                }

                VStack(alignment: .leading, spacing: 2) {
                    Text(viewModel.activePlayerTitle)
                        .font(.headline)
                        .foregroundColor(.white)
                        .lineLimit(1)
                    if let sub = viewModel.activePlayerSubtitle {
                        Text(sub)
                            .font(.caption)
                            .foregroundColor(IdlixTheme.textMuted)
                            .lineLimit(1)
                    }
                }

                Spacer()

                if !isLocked {
                    AirPlayRoutePickerView()
                        .frame(width: 36, height: 36)

                    if engine.isPiPPossible {
                        Button {
                            engine.togglePiP()
                        } label: {
                            Image(systemName: engine.isPiPActive ? "pip.exit" : "pip.enter")
                                .font(.body.weight(.semibold))
                                .frame(width: 36, height: 36)
                        }
                    }

                    Button {
                        engine.isAspectFill.toggle()
                        scheduleAutoHide()
                    } label: {
                        Image(systemName: engine.isAspectFill ? "arrow.down.right.and.arrow.up.left" : "arrow.up.left.and.arrow.down.right")
                            .font(.body.weight(.semibold))
                            .frame(width: 36, height: 36)
                    }
                }

                Button {
                    isLocked.toggle()
                    scheduleAutoHide()
                } label: {
                    Image(systemName: isLocked ? "lock.fill" : "lock.open")
                        .font(.body.weight(.semibold))
                        .foregroundColor(isLocked ? IdlixTheme.idlixRed : .white)
                        .frame(width: 36, height: 36)
                }
            }
            .foregroundColor(.white)
            .padding(.horizontal, 16)
            .padding(.top, 12)
            .padding(.bottom, 18)
            .background(
                LinearGradient(colors: [.black.opacity(0.8), .clear], startPoint: .top, endPoint: .bottom)
            )

            Spacer()

            // Center controls
            if !isLocked {
                HStack(spacing: 44) {
                    Button {
                        engine.skip(by: -10)
                        scheduleAutoHide()
                    } label: {
                        Image(systemName: "gobackward.10")
                            .font(.system(size: 32, weight: .semibold))
                            .foregroundColor(.white)
                    }

                    Button {
                        engine.togglePlayPause()
                        scheduleAutoHide()
                    } label: {
                        Image(systemName: engine.isPlaying ? "pause.circle.fill" : "play.circle.fill")
                            .font(.system(size: 62))
                            .foregroundColor(.white)
                    }

                    Button {
                        engine.skip(by: 10)
                        scheduleAutoHide()
                    } label: {
                        Image(systemName: "goforward.10")
                            .font(.system(size: 32, weight: .semibold))
                            .foregroundColor(.white)
                    }
                }
            }

            Spacer()

            // Bottom bar
            if !isLocked {
                VStack(spacing: 10) {
                    HStack(spacing: 10) {
                        Text(FormatHelper.time(seconds: isDraggingSlider ? dragTime : engine.currentTime))
                            .font(.caption.monospacedDigit())
                            .foregroundColor(.white)

                        Slider(
                            value: Binding(
                                get: { isDraggingSlider ? dragTime : engine.currentTime },
                                set: { val in
                                    isDraggingSlider = true
                                    dragTime = val
                                    hideTimerTask?.cancel()
                                }
                            ),
                            in: 0...max(engine.duration, 1),
                            onEditingChanged: { editing in
                                if !editing {
                                    engine.seek(to: dragTime)
                                    isDraggingSlider = false
                                    scheduleAutoHide()
                                }
                            }
                        )
                        .tint(IdlixTheme.idlixRed)

                        Text(FormatHelper.time(seconds: engine.duration))
                            .font(.caption.monospacedDigit())
                            .foregroundColor(IdlixTheme.textMuted)
                    }

                    HStack(spacing: 18) {
                        Button {
                            isSpeedSheetOpen = true
                            hideTimerTask?.cancel()
                        } label: {
                            Label(engine.playbackSpeed.shortLabel, systemImage: "speedometer")
                                .font(.caption.weight(.bold))
                                .padding(.horizontal, 12)
                                .padding(.vertical, 7)
                                .background(Color.white.opacity(0.16))
                                .clipShape(Capsule())
                        }

                        Button {
                            isSubtitleSheetOpen = true
                            if viewModel.subdlSubtitles.isEmpty && !viewModel.isSearchingSubdl {
                                viewModel.searchSubdlSubtitles()
                            }
                            hideTimerTask?.cancel()
                        } label: {
                            Label("Subtitle", systemImage: viewModel.isSubtitleEnabled ? "captions.bubble.fill" : "captions.bubble")
                                .font(.caption.weight(.bold))
                                .padding(.horizontal, 12)
                                .padding(.vertical, 7)
                                .background(viewModel.isSubtitleEnabled ? IdlixTheme.idlixRed.opacity(0.85) : Color.white.opacity(0.16))
                                .clipShape(Capsule())
                        }

                        Spacer()

                        if let stream = viewModel.resolvedStream, stream.maxHeight > 0 {
                            Text("\(stream.maxHeight)p")
                                .font(.caption2.weight(.bold))
                                .padding(.horizontal, 8)
                                .padding(.vertical, 4)
                                .background(Color.white.opacity(0.18))
                                .clipShape(RoundedRectangle(cornerRadius: 4))
                        }
                    }
                    .foregroundColor(.white)
                }
                .padding(.horizontal, 16)
                .padding(.top, 20)
                .padding(.bottom, 18)
                .background(
                    LinearGradient(colors: [.clear, .black.opacity(0.85)], startPoint: .top, endPoint: .bottom)
                )
            }
        }
    }

    private var speedSheet: some View {
        NavigationStack {
            List {
                ForEach(PlaybackSpeed.allCases) { speed in
                    Button {
                        engine.setSpeed(speed)
                        isSpeedSheetOpen = false
                        scheduleAutoHide()
                    } label: {
                        HStack {
                            Text(speed.shortLabel)
                                .font(.body.weight(speed == engine.playbackSpeed ? .bold : .regular))
                                .foregroundColor(.white)
                            Spacer()
                            if speed == engine.playbackSpeed {
                                Image(systemName: "checkmark")
                                    .foregroundColor(IdlixTheme.idlixRed)
                            }
                        }
                    }
                    .listRowBackground(IdlixTheme.surfaceDark)
                }
            }
            .scrollContentBackground(.hidden)
            .background(IdlixTheme.backgroundDark)
            .navigationTitle("Kecepatan Putar")
            .navigationBarTitleDisplayMode(.inline)
        }
        .preferredColorScheme(.dark)
    }

    private func nextEpisodeCard(_ next: NextEpisodeInfo) -> some View {
        HStack(spacing: 12) {
            VStack(alignment: .leading, spacing: 2) {
                Text("Episode Berikutnya")
                    .font(.caption2.weight(.bold))
                    .foregroundColor(IdlixTheme.idlixRed)
                Text("S\(next.seasonNumber)E\(next.episode.episodeNumber) • \(next.episode.displayTitle)")
                    .font(.caption.weight(.semibold))
                    .foregroundColor(.white)
                    .lineLimit(1)
            }
            Button("Putar") {
                viewModel.playNextEpisode()
            }
            .font(.caption.weight(.bold))
            .padding(.horizontal, 12)
            .padding(.vertical, 6)
            .background(IdlixTheme.idlixRed)
            .foregroundColor(.white)
            .clipShape(Capsule())

            Button {
                viewModel.dismissNextEpisode()
            } label: {
                Image(systemName: "xmark")
                    .font(.caption.weight(.bold))
                    .foregroundColor(IdlixTheme.textMuted)
            }
        }
        .padding(12)
        .background(IdlixTheme.surfaceDark.opacity(0.95))
        .overlay(RoundedRectangle(cornerRadius: 12).stroke(IdlixTheme.borderDark, lineWidth: 1))
        .clipShape(RoundedRectangle(cornerRadius: 12))
    }

    private func toggleControls() {
        withAnimation(.easeInOut(duration: 0.2)) {
            showControls.toggle()
        }
        if showControls { scheduleAutoHide() }
    }

    private func scheduleAutoHide() {
        hideTimerTask?.cancel()
        hideTimerTask = Task {
            try? await Task.sleep(nanoseconds: 4_000_000_000)
            guard !Task.isCancelled else { return }
            await MainActor.run {
                if engine.isPlaying && !isDraggingSlider && !isSpeedSheetOpen && !isSubtitleSheetOpen {
                    withAnimation(.easeInOut(duration: 0.25)) {
                        showControls = false
                    }
                }
            }
        }
    }

    private func flashSkip(_ text: String) {
        withAnimation { skipFeedback = text }
        Task {
            try? await Task.sleep(nanoseconds: 650_000_000)
            await MainActor.run {
                withAnimation { skipFeedback = nil }
            }
        }
    }
}

private struct PlayerSubtitleSheet: View {
    @ObservedObject var viewModel: DetailViewModel
    @Environment(\.dismiss) private var dismiss

    var body: some View {
        NavigationStack {
            List {
                Section("Track Bawaan Stream") {
                    Button {
                        viewModel.selectSubtitleTrack(nil)
                        dismiss()
                    } label: {
                        HStack {
                            Text("Nonaktif").foregroundColor(.white)
                            Spacer()
                            if !viewModel.isSubtitleEnabled {
                                Image(systemName: "checkmark").foregroundColor(IdlixTheme.idlixRed)
                            }
                        }
                    }
                    .listRowBackground(IdlixTheme.surfaceDark)

                    ForEach(viewModel.resolvedStream?.subtitles ?? []) { track in
                        Button {
                            viewModel.selectSubtitleTrack(track)
                            dismiss()
                        } label: {
                            HStack {
                                VStack(alignment: .leading) {
                                    Text(track.label).foregroundColor(.white)
                                    Text(track.lang.uppercased()).font(.caption2).foregroundColor(IdlixTheme.textMuted)
                                }
                                Spacer()
                                if viewModel.isSubtitleEnabled && viewModel.selectedSubtitle?.path == track.path {
                                    Image(systemName: "checkmark").foregroundColor(IdlixTheme.idlixRed)
                                }
                            }
                        }
                        .listRowBackground(IdlixTheme.surfaceDark)
                    }
                }

                Section("Cari Subtitle SubDL") {
                    HStack {
                        TextField("Judul film / serial...", text: $viewModel.manualSubdlTitle)
                            .textFieldStyle(.roundedBorder)
                        Button("Cari") {
                            viewModel.submitManualSubdlSearch()
                        }
                        .font(.subheadline.weight(.bold))
                        .foregroundColor(IdlixTheme.idlixRed)
                    }
                    .listRowBackground(IdlixTheme.surfaceDark)

                    if viewModel.isSearchingSubdl {
                        HStack {
                            ProgressView().tint(IdlixTheme.idlixRed)
                            Text("Mencari di SubDL...").font(.caption).foregroundColor(IdlixTheme.textMuted)
                        }
                        .listRowBackground(IdlixTheme.surfaceDark)
                    }

                    if let err = viewModel.subdlErrorMessage {
                        Text(err).font(.caption).foregroundColor(IdlixTheme.errorRed)
                            .listRowBackground(IdlixTheme.surfaceDark)
                    }

                    ForEach(viewModel.subdlSubtitles) { sub in
                        Button {
                            Task {
                                let ok = await viewModel.selectSubdlSubtitle(sub)
                                if ok { dismiss() }
                            }
                        } label: {
                            VStack(alignment: .leading, spacing: 2) {
                                Text(sub.displayName)
                                    .font(.subheadline)
                                    .foregroundColor(.white)
                                    .lineLimit(2)
                                HStack(spacing: 8) {
                                    Text(sub.isIndonesian ? "ID" : (sub.language?.uppercased() ?? "EN"))
                                        .font(.caption2.weight(.bold))
                                        .padding(.horizontal, 6)
                                        .padding(.vertical, 2)
                                        .background(sub.isIndonesian ? IdlixTheme.idlixRed.opacity(0.8) : IdlixTheme.surfaceVariantDark)
                                        .clipShape(Capsule())
                                    if let author = sub.author, !author.isEmpty {
                                        Text(author).font(.caption2).foregroundColor(IdlixTheme.textMuted)
                                    }
                                }
                            }
                        }
                        .listRowBackground(IdlixTheme.surfaceDark)
                    }
                }
            }
            .scrollContentBackground(.hidden)
            .background(IdlixTheme.backgroundDark)
            .navigationTitle("Subtitle & SubDL")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .confirmationAction) {
                    Button("Selesai") { dismiss() }
                        .foregroundColor(IdlixTheme.idlixRed)
                }
            }
        }
        .preferredColorScheme(.dark)
    }
}
