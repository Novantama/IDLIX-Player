import SwiftUI

struct NotificationsSheetView: View {
    @EnvironmentObject private var auth: AuthRepository
    @Environment(\.dismiss) private var dismiss
    let onOpenTarget: (String, String) -> Void

    @State private var items: [AccountNotificationItem] = []
    @State private var filter = "all"
    @State private var isLoading = true
    @State private var errorMessage: String?

    var body: some View {
        NavigationStack {
            VStack(spacing: 0) {
                if auth.isAuthenticated {
                    Picker("Filter", selection: $filter) {
                        Text("Semua").tag("all")
                        Text("Belum Dibaca").tag("unread")
                    }
                    .pickerStyle(.segmented)
                    .padding(.horizontal, 16)
                    .padding(.vertical, 10)
                    .onChange(of: filter) { _ in
                        Task { await load() }
                    }
                }

                if !auth.isAuthenticated {
                    VStack(spacing: 12) {
                        Image(systemName: "bell.slash")
                            .font(.system(size: 40))
                            .foregroundColor(IdlixTheme.textDim)
                        Text("Masuk ke akun IDLIX untuk melihat notifikasi rilis baru.")
                            .font(.subheadline)
                            .foregroundColor(IdlixTheme.textMuted)
                            .multilineTextAlignment(.center)
                            .padding(.horizontal, 32)
                    }
                    .frame(maxWidth: .infinity, maxHeight: .infinity)
                } else if isLoading {
                    ProgressView().tint(IdlixTheme.idlixRed)
                        .frame(maxWidth: .infinity, maxHeight: .infinity)
                } else if let errorMessage {
                    Text(errorMessage).foregroundColor(IdlixTheme.errorRed).padding()
                        .frame(maxWidth: .infinity, maxHeight: .infinity)
                } else if items.isEmpty {
                    VStack(spacing: 10) {
                        Image(systemName: "bell")
                            .font(.system(size: 36))
                            .foregroundColor(IdlixTheme.textDim)
                        Text("Tidak ada notifikasi.")
                            .font(.subheadline)
                            .foregroundColor(IdlixTheme.textMuted)
                    }
                    .frame(maxWidth: .infinity, maxHeight: .infinity)
                } else {
                    List {
                        ForEach(items) { item in
                            Button {
                                Task {
                                    await auth.markNotificationRead(id: item.id)
                                    await auth.refreshUnreadNotifications()
                                }
                                if let target = item.extractTargetNav() {
                                    onOpenTarget(target.contentType, target.slug)
                                }
                            } label: {
                                HStack(alignment: .top, spacing: 12) {
                                    Circle()
                                        .fill(item.effectiveRead ? Color.clear : IdlixTheme.idlixRed)
                                        .frame(width: 8, height: 8)
                                        .padding(.top, 6)
                                    VStack(alignment: .leading, spacing: 4) {
                                        Text(item.displayTitle)
                                            .font(.subheadline.weight(item.effectiveRead ? .regular : .bold))
                                            .foregroundColor(.white)
                                        if !item.displayBody.isEmpty {
                                            Text(item.displayBody)
                                                .font(.caption)
                                                .foregroundColor(IdlixTheme.textMuted)
                                                .lineLimit(3)
                                        }
                                    }
                                    Spacer()
                                }
                            }
                            .listRowBackground(IdlixTheme.surfaceDark)
                            .swipeActions(edge: .trailing) {
                                Button(role: .destructive) {
                                    Task {
                                        await auth.dismissNotification(id: item.id)
                                        items.removeAll { $0.id == item.id }
                                        await auth.refreshUnreadNotifications()
                                    }
                                } label: {
                                    Label("Hapus", systemImage: "trash")
                                }
                            }
                        }
                    }
                    .scrollContentBackground(.hidden)
                }
            }
            .background(IdlixTheme.backgroundDark.ignoresSafeArea())
            .navigationTitle("Notifikasi")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .cancellationAction) {
                    Button("Tutup") { dismiss() }
                        .foregroundColor(IdlixTheme.textMuted)
                }
                if auth.isAuthenticated && !items.isEmpty {
                    ToolbarItem(placement: .confirmationAction) {
                        Button("Baca Semua") {
                            Task {
                                await auth.markAllNotificationsRead()
                                await load()
                            }
                        }
                        .font(.caption.weight(.semibold))
                        .foregroundColor(IdlixTheme.idlixRed)
                    }
                }
            }
            .task { await load() }
        }
        .preferredColorScheme(.dark)
    }

    private func load() async {
        guard auth.isAuthenticated else {
            isLoading = false
            return
        }
        isLoading = true
        errorMessage = nil
        let result = await auth.getNotifications(limit: 25, filter: filter)
        switch result {
        case .success(let list):
            items = list
        case .failure(let err):
            errorMessage = err.localizedDescription
        }
        isLoading = false
    }
}

struct ProfileSwitcherSheet: View {
    @EnvironmentObject private var auth: AuthRepository
    @Environment(\.dismiss) private var dismiss

    @State private var selectedLockedProfile: ViewingProfile?
    @State private var pinInput = ""
    @State private var pinError: String?
    @State private var isSwitching = false

    var body: some View {
        NavigationStack {
            VStack(spacing: 16) {
                if !auth.isAuthenticated {
                    Text("Masuk terlebih dahulu untuk memilih profil tontonan.")
                        .foregroundColor(IdlixTheme.textMuted)
                        .padding()
                } else if auth.viewingProfiles.isEmpty {
                    Text("Fitur multi-profil belum aktif pada akun ini.")
                        .foregroundColor(IdlixTheme.textMuted)
                        .padding()
                } else {
                    LazyVGrid(columns: [GridItem(.adaptive(minimum: 120), spacing: 16)], spacing: 16) {
                        ForEach(auth.viewingProfiles) { profile in
                            let isActive = profile.id == auth.activeProfile?.id
                            Button {
                                if profile.requiresPin {
                                    pinInput = ""
                                    pinError = nil
                                    selectedLockedProfile = profile
                                } else {
                                    switchProfile(profile.id, pin: nil)
                                }
                            } label: {
                                VStack(spacing: 8) {
                                    ZStack(alignment: .bottomTrailing) {
                                        Circle()
                                            .fill(isActive ? IdlixTheme.idlixRed : IdlixTheme.surfaceVariantDark)
                                            .frame(width: 68, height: 68)
                                            .overlay(
                                                Text(String(profile.name.prefix(1)).uppercased())
                                                    .font(.title2.weight(.bold))
                                                    .foregroundColor(.white)
                                            )
                                        if profile.requiresPin {
                                            Image(systemName: "lock.fill")
                                                .font(.caption2)
                                                .padding(5)
                                                .background(Color.black.opacity(0.8))
                                                .foregroundColor(IdlixTheme.ratingGold)
                                                .clipShape(Circle())
                                        }
                                    }
                                    Text(profile.name)
                                        .font(.subheadline.weight(isActive ? .bold : .regular))
                                        .foregroundColor(.white)
                                        .lineLimit(1)
                                    if profile.isKids {
                                        Text("KIDS")
                                            .font(.system(size: 9, weight: .black))
                                            .padding(.horizontal, 6)
                                            .padding(.vertical, 2)
                                            .background(IdlixTheme.idlixCyan.opacity(0.85))
                                            .foregroundColor(.black)
                                            .clipShape(Capsule())
                                    }
                                }
                                .padding()
                                .frame(maxWidth: .infinity)
                                .background(isActive ? IdlixTheme.surfaceVariantDark : IdlixTheme.surfaceDark)
                                .overlay(RoundedRectangle(cornerRadius: 12).stroke(isActive ? IdlixTheme.idlixRed : IdlixTheme.borderDark, lineWidth: isActive ? 2 : 1))
                                .clipShape(RoundedRectangle(cornerRadius: 12))
                            }
                            .buttonStyle(.plain)
                        }
                    }
                    .padding()
                }
                Spacer()
            }
            .background(IdlixTheme.backgroundDark.ignoresSafeArea())
            .navigationTitle("Pilih Profil")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .cancellationAction) {
                    Button("Tutup") { dismiss() }
                        .foregroundColor(IdlixTheme.textMuted)
                }
            }
            .alert("Masukkan PIN Profil", isPresented: Binding(
                get: { selectedLockedProfile != nil },
                set: { if !$0 { selectedLockedProfile = nil } }
            )) {
                SecureField("PIN", text: $pinInput)
                    .keyboardType(.numberPad)
                Button("Batal", role: .cancel) { selectedLockedProfile = nil }
                Button("Buka") {
                    if let p = selectedLockedProfile {
                        switchProfile(p.id, pin: pinInput)
                    }
                }
            } message: {
                Text(pinError ?? "Profil \(selectedLockedProfile?.name ?? "") dilindungi PIN.")
            }
            .task {
                if auth.isAuthenticated {
                    _ = await auth.fetchViewingProfiles()
                }
            }
        }
        .preferredColorScheme(.dark)
    }

    private func switchProfile(_ id: String, pin: String?) {
        isSwitching = true
        Task {
            let res = await auth.selectViewingProfile(id: id, pin: pin)
            isSwitching = false
            switch res {
            case .success:
                selectedLockedProfile = nil
                dismiss()
            case .failure(let err):
                pinError = err.localizedDescription
            }
        }
    }
}
