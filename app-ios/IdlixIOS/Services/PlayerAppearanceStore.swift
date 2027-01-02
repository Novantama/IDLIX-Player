import Foundation
import Combine

@MainActor
final class PlayerAppearanceStore: ObservableObject {
    static let shared = PlayerAppearanceStore()

    @Published var appearance: PlayerAppearance {
        didSet { save() }
    }

    private let storageKey = "idlix_player_appearance_v1"

    private init() {
        if let data = UserDefaults.standard.data(forKey: storageKey),
           let decoded = try? JSONDecoder().decode(PlayerAppearance.self, from: data) {
            appearance = decoded
        } else {
            appearance = PlayerAppearance()
        }
    }

    private func save() {
        if let data = try? JSONEncoder().encode(appearance) {
            UserDefaults.standard.set(data, forKey: storageKey)
        }
    }

    func resetToDefault() {
        appearance = PlayerAppearance()
    }
}
