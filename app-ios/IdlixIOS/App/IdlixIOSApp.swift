import SwiftUI

@main
struct IdlixIOSApp: App {
    @StateObject private var appState = AppState()

    var body: some Scene {
        WindowGroup {
            RootNavigationView()
                .environmentObject(appState)
                .environmentObject(appState.auth)
                .environmentObject(appState.history)
                .environmentObject(appState.watchlist)
                .environmentObject(appState.appearance)
                .preferredColorScheme(.dark)
                .task {
                    await appState.bootstrap()
                }
        }
    }
}
