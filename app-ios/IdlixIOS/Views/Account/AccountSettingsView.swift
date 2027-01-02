import SwiftUI

struct AccountSettingsView: View {
    @StateObject private var vm = AccountSettingsViewModel()
    @EnvironmentObject private var appState: AppState
    @EnvironmentObject private var auth: AuthRepository
    @EnvironmentObject private var appearanceStore: PlayerAppearanceStore

    let onOpenLibrary: () -> Void

    var body: some View {
        Form {
            // Quick actions
            Section("Koleksi & Notifikasi") {
                Button {
                    onOpenLibrary()
                } label: {
                    Label("Daftar Saya & Riwayat Tontonan", systemImage: "bookmark.fill")
                        .foregroundColor(.white)
                }
                .listRowBackground(IdlixTheme.surfaceDark)

                Button {
                    appState.isNotificationSheetOpen = true
                } label: {
                    HStack {
                        Label("Notifikasi Rilis Baru", systemImage: "bell.fill")
                            .foregroundColor(.white)
                        Spacer()
                        if auth.unreadNotifications > 0 {
                            Text("\(auth.unreadNotifications)")
                                .font(.caption2.weight(.bold))
                                .padding(.horizontal, 8)
                                .padding(.vertical, 3)
                                .background(IdlixTheme.idlixRed)
                                .foregroundColor(.white)
                                .clipShape(Capsule())
                        }
                    }
                }
                .listRowBackground(IdlixTheme.surfaceDark)
            }

            // Akun IDLIX
            Section("Akun IDLIX") {
                if case .authenticated(let user) = auth.authState {
                    HStack(spacing: 12) {
                        Circle()
                            .fill(IdlixTheme.idlixRed)
                            .frame(width: 44, height: 44)
                            .overlay(
                                Text(String(user.effectiveName.prefix(1)).uppercased())
                                    .font(.headline.weight(.black))
                                    .foregroundColor(.white)
                            )
                        VStack(alignment: .leading, spacing: 2) {
                            Text(user.effectiveName)
                                .font(.headline)
                                .foregroundColor(.white)
                            Text(user.planDisplayLabel ?? (user.isSubscriberOrPremium ? "Premium" : "Standard"))
                                .font(.caption)
                                .foregroundColor(user.isSubscriberOrPremium ? IdlixTheme.ratingGold : IdlixTheme.textMuted)
                        }
                    }
                    .listRowBackground(IdlixTheme.surfaceDark)

                    if !auth.viewingProfiles.isEmpty {
                        Button {
                            appState.isProfileSwitcherOpen = true
                        } label: {
                            HStack {
                                Label("Ganti Profil Tontonan", systemImage: "person.2.fill")
                                    .foregroundColor(.white)
                                Spacer()
                                Text(auth.activeProfile?.name ?? "")
                                    .font(.caption)
                                    .foregroundColor(IdlixTheme.textMuted)
                            }
                        }
                        .listRowBackground(IdlixTheme.surfaceDark)
                    }

                    Button {
                        Task { await vm.refreshAccount() }
                    } label: {
                        Label("Refresh Status Akun", systemImage: "arrow.clockwise")
                            .foregroundColor(.white)
                    }
                    .listRowBackground(IdlixTheme.surfaceDark)

                    Button(role: .destructive) {
                        Task { await vm.logout(everywhere: false) }
                    } label: {
                        Label("Keluar (Perangkat Ini)", systemImage: "rectangle.portrait.and.arrow.right")
                    }
                    .listRowBackground(IdlixTheme.surfaceDark)

                    Button(role: .destructive) {
                        Task { await vm.logout(everywhere: true) }
                    } label: {
                        Label("Keluar dari Semua Perangkat", systemImage: "xmark.shield")
                    }
                    .listRowBackground(IdlixTheme.surfaceDark)
                } else {
                    TextField("Email / Username", text: $vm.identifier)
                        .textInputAutocapitalization(.never)
                        .autocorrectionDisabled()
                        .listRowBackground(IdlixTheme.surfaceDark)

                    SecureField("Password", text: $vm.password)
                        .listRowBackground(IdlixTheme.surfaceDark)

                    Button {
                        Task { await vm.login(replaceExisting: false) }
                    } label: {
                        HStack {
                            Spacer()
                            if vm.isLoggingIn {
                                ProgressView().tint(.white)
                            } else {
                                Text("Masuk Akun IDLIX").fontWeight(.bold)
                            }
                            Spacer()
                        }
                        .foregroundColor(.white)
                    }
                    .disabled(vm.isLoggingIn)
                    .listRowBackground(IdlixTheme.idlixRed)
                }

                if let msg = vm.authMessage {
                    Text(msg)
                        .font(.caption)
                        .foregroundColor(vm.authIsError ? IdlixTheme.errorRed : IdlixTheme.successGreen)
                        .listRowBackground(IdlixTheme.surfaceDark)
                }
            }

            // Active Sessions
            if auth.isAuthenticated {
                Section("Sesi Perangkat Aktif") {
                    if vm.isLoadingSessions {
                        ProgressView().tint(IdlixTheme.idlixRed)
                            .listRowBackground(IdlixTheme.surfaceDark)
                    } else if vm.sessions.isEmpty {
                        Text("Belum ada data sesi.")
                            .font(.caption)
                            .foregroundColor(IdlixTheme.textMuted)
                            .listRowBackground(IdlixTheme.surfaceDark)
                    } else {
                        ForEach(vm.sessions) { session in
                            HStack {
                                VStack(alignment: .leading, spacing: 2) {
                                    Text(session.displayLabel)
                                        .font(.subheadline)
                                        .foregroundColor(.white)
                                    if session.isCurrent {
                                        Text("Perangkat ini")
                                            .font(.caption2.weight(.bold))
                                            .foregroundColor(IdlixTheme.successGreen)
                                    }
                                }
                                Spacer()
                                if !session.isCurrent {
                                    Button("Keluarkan", role: .destructive) {
                                        Task { await vm.revokeSession(handle: session.sessionHandle) }
                                    }
                                    .font(.caption.weight(.semibold))
                                }
                            }
                            .listRowBackground(IdlixTheme.surfaceDark)
                        }

                        if vm.sessions.count > 1 {
                            Button(role: .destructive) {
                                Task { await vm.logoutOtherSessions() }
                            } label: {
                                Text("Keluarkan Semua Perangkat Lain")
                            }
                            .listRowBackground(IdlixTheme.surfaceDark)
                        }
                    }
                }
            }

            // Hybrid Connection Mode
            Section("Mode Koneksi Hybrid") {
                HStack {
                    Text("Mode Aktif").foregroundColor(IdlixTheme.textMuted)
                    Spacer()
                    Text(vm.activeModeLabel)
                        .font(.caption.weight(.bold))
                        .foregroundColor(IdlixAPIClient.shared.isAutoUpstreamMode ? IdlixTheme.idlixCyan : IdlixTheme.ratingGold)
                }
                .listRowBackground(IdlixTheme.surfaceDark)

                TextField("https://z4.idlixku.com/ atau http://192.168.1.x:5376", text: $vm.serverURLInput)
                    .textInputAutocapitalization(.never)
                    .autocorrectionDisabled()
                    .keyboardType(.URL)
                    .listRowBackground(IdlixTheme.surfaceDark)

                Button("Simpan URL Server") { vm.saveServerURL() }
                    .foregroundColor(IdlixTheme.idlixRed)
                    .listRowBackground(IdlixTheme.surfaceDark)

                Button {
                    Task { await vm.testServerConnection() }
                } label: {
                    HStack {
                        Text("Uji Koneksi").foregroundColor(.white)
                        if vm.isTestingServer { Spacer(); ProgressView().tint(IdlixTheme.idlixRed) }
                    }
                }
                .listRowBackground(IdlixTheme.surfaceDark)

                Button("Deteksi Server Lokal (:5376) / Mirror") {
                    Task { await vm.autoDetectServer() }
                }
                .foregroundColor(.white)
                .listRowBackground(IdlixTheme.surfaceDark)

                Button("Reset ke Direct Mode") {
                    vm.resetToDirectMode()
                }
                .foregroundColor(IdlixTheme.textMuted)
                .listRowBackground(IdlixTheme.surfaceDark)

                if let msg = vm.serverStatusMessage {
                    Text(msg)
                        .font(.caption)
                        .foregroundColor(vm.serverStatusIsError ? IdlixTheme.errorRed : IdlixTheme.successGreen)
                        .listRowBackground(IdlixTheme.surfaceDark)
                }
            }

            // SubDL BYOK
            Section("SubDL API Key (BYOK)") {
                Toggle("Gunakan API Key Bawaan", isOn: $vm.useDefaultSubdl)
                    .listRowBackground(IdlixTheme.surfaceDark)

                if !vm.useDefaultSubdl {
                    SecureField("Masukkan SubDL API Key kustom", text: $vm.customSubdlKey)
                        .textInputAutocapitalization(.never)
                        .autocorrectionDisabled()
                        .listRowBackground(IdlixTheme.surfaceDark)
                }

                Button("Simpan Konfigurasi SubDL") { vm.saveSubdlConfig() }
                    .foregroundColor(IdlixTheme.idlixRed)
                    .listRowBackground(IdlixTheme.surfaceDark)

                Button {
                    Task { await vm.testSubdlKey() }
                } label: {
                    HStack {
                        Text("Uji SubDL API Key").foregroundColor(.white)
                        if vm.isTestingSubdl { Spacer(); ProgressView().tint(IdlixTheme.idlixRed) }
                    }
                }
                .listRowBackground(IdlixTheme.surfaceDark)

                if let msg = vm.subdlStatusMessage {
                    Text(msg)
                        .font(.caption)
                        .foregroundColor(vm.subdlStatusIsError ? IdlixTheme.errorRed : IdlixTheme.successGreen)
                        .listRowBackground(IdlixTheme.surfaceDark)
                }
            }

            // Player & Subtitle Appearance
            Section("Tampilan Player & Subtitle") {
                ZStack {
                    Color(argb: appearanceStore.appearance.backgroundColor)
                    SubtitleOverlayView(
                        text: "Contoh Subtitle IDLIX\nSesuaikan tampilan Anda",
                        appearance: appearanceStore.appearance
                    )
                }
                .frame(height: 120)
                .clipShape(RoundedRectangle(cornerRadius: 10))
                .listRowBackground(IdlixTheme.surfaceDark)

                Picker("Ukuran Subtitle", selection: $appearanceStore.appearance.subtitleSize) {
                    ForEach(SubtitleSize.allCases) { size in
                        Text(size.label).tag(size)
                    }
                }
                .listRowBackground(IdlixTheme.surfaceDark)

                VStack(alignment: .leading, spacing: 8) {
                    Text("Warna Teks Subtitle").font(.caption).foregroundColor(IdlixTheme.textMuted)
                    HStack(spacing: 12) {
                        ForEach(PlayerAppearancePresets.subtitleTextColors, id: \.self) { argb in
                            Circle()
                                .fill(Color(argb: argb))
                                .frame(width: 28, height: 28)
                                .overlay(
                                    Circle().stroke(
                                        appearanceStore.appearance.subtitleTextColor == argb ? IdlixTheme.idlixRed : Color.white.opacity(0.3),
                                        lineWidth: appearanceStore.appearance.subtitleTextColor == argb ? 3 : 1
                                    )
                                )
                                .onTapGesture {
                                    appearanceStore.appearance.subtitleTextColor = argb
                                }
                        }
                    }
                }
                .padding(.vertical, 4)
                .listRowBackground(IdlixTheme.surfaceDark)

                VStack(alignment: .leading, spacing: 8) {
                    Text("Warna Background Player").font(.caption).foregroundColor(IdlixTheme.textMuted)
                    HStack(spacing: 12) {
                        ForEach(PlayerAppearancePresets.backgroundColors, id: \.self) { argb in
                            Circle()
                                .fill(Color(argb: argb))
                                .frame(width: 28, height: 28)
                                .overlay(
                                    Circle().stroke(
                                        appearanceStore.appearance.backgroundColor == argb ? IdlixTheme.idlixRed : Color.white.opacity(0.3),
                                        lineWidth: appearanceStore.appearance.backgroundColor == argb ? 3 : 1
                                    )
                                )
                                .onTapGesture {
                                    appearanceStore.appearance.backgroundColor = argb
                                }
                        }
                    }
                }
                .padding(.vertical, 4)
                .listRowBackground(IdlixTheme.surfaceDark)

                VStack(alignment: .leading, spacing: 6) {
                    Text("Latar Kotak Subtitle").font(.caption).foregroundColor(IdlixTheme.textMuted)
                    HStack(spacing: 8) {
                        ForEach(PlayerAppearancePresets.subtitleBoxColors, id: \.argb) { preset in
                            Button(preset.label) {
                                appearanceStore.appearance.subtitleBoxColor = preset.argb
                            }
                            .font(.caption2.weight(.bold))
                            .padding(.horizontal, 10)
                            .padding(.vertical, 6)
                            .background(appearanceStore.appearance.subtitleBoxColor == preset.argb ? IdlixTheme.idlixRed : IdlixTheme.surfaceVariantDark)
                            .foregroundColor(.white)
                            .clipShape(Capsule())
                            .buttonStyle(.plain)
                        }
                    }
                }
                .padding(.vertical, 4)
                .listRowBackground(IdlixTheme.surfaceDark)

                VStack(alignment: .leading, spacing: 4) {
                    Text("Posisi X: \(Int(appearanceStore.appearance.subtitlePosX * 100))%")
                        .font(.caption).foregroundColor(IdlixTheme.textMuted)
                    Slider(value: $appearanceStore.appearance.subtitlePosX, in: PlayerAppearance.safeXRange)
                        .tint(IdlixTheme.idlixRed)
                    Text("Posisi Y: \(Int(appearanceStore.appearance.subtitlePosY * 100))%")
                        .font(.caption).foregroundColor(IdlixTheme.textMuted)
                    Slider(value: $appearanceStore.appearance.subtitlePosY, in: PlayerAppearance.safeYRange)
                        .tint(IdlixTheme.idlixRed)
                }
                .listRowBackground(IdlixTheme.surfaceDark)

                Button("Reset Tampilan ke Bawaan") {
                    appearanceStore.resetToDefault()
                }
                .foregroundColor(IdlixTheme.textMuted)
                .listRowBackground(IdlixTheme.surfaceDark)
            }

            Section {
                HStack {
                    Text("Versi Aplikasi").foregroundColor(IdlixTheme.textMuted)
                    Spacer()
                    Text("v2.0.4 (iOS/iPadOS)").font(.caption).foregroundColor(.white)
                }
                .listRowBackground(IdlixTheme.surfaceDark)
            }
        }
        .scrollContentBackground(.hidden)
        .background(IdlixTheme.backgroundDark.ignoresSafeArea())
        .navigationTitle("Akun & Pengaturan")
        .alert("Batas Perangkat Tercapai", isPresented: $vm.showDeviceLimitAlert) {
            Button("Batal", role: .cancel) {}
            Button("Ganti Sesi Lama", role: .destructive) {
                Task { await vm.login(replaceExisting: true) }
            }
        } message: {
            Text("Akun Anda telah mencapai batas \(vm.deviceLimitInfo.limit) perangkat aktif (\(vm.deviceLimitInfo.current) sedang login). Ganti sesi lama agar perangkat ini bisa masuk?")
        }
        .task {
            vm.refreshServerState()
            if auth.isAuthenticated {
                await vm.loadSessions()
            }
        }
    }
}
