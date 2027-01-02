import Foundation
import Combine

@MainActor
final class SearchViewModel: ObservableObject {
    @Published var query = ""
    @Published var results: [SearchResultItem] = []
    @Published var filter: String = "all" // all | movie | tv_series
    @Published var isSearching = false
    @Published var recentQueries: [String] = []

    private let recentKey = "idlix_recent_searches_v1"
    private var searchTask: Task<Void, Never>?

    var filteredResults: [MovieItem] {
        results
            .filter { item in
                if filter == "movie" { return !item.isSeries }
                if filter == "tv_series" { return item.isSeries }
                return true
            }
            .map { $0.toMovieItem() }
    }

    init() {
        recentQueries = UserDefaults.standard.stringArray(forKey: recentKey) ?? []
    }

    func onQueryChanged() {
        searchTask?.cancel()
        let trimmed = query.trimmingCharacters(in: .whitespacesAndNewlines)
        if trimmed.isEmpty {
            results = []
            isSearching = false
            return
        }
        searchTask = Task {
            try? await Task.sleep(nanoseconds: 350_000_000)
            guard !Task.isCancelled else { return }
            await executeSearch(trimmed)
        }
    }

    func executeSearch(_ raw: String) async {
        let trimmed = raw.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !trimmed.isEmpty else { return }
        isSearching = true
        results = await IdlixRepository.shared.search(query: trimmed)
        isSearching = false
        saveRecent(trimmed)
    }

    func clearRecent() {
        recentQueries = []
        UserDefaults.standard.removeObject(forKey: recentKey)
    }

    private func saveRecent(_ q: String) {
        recentQueries.removeAll { $0.lowercased() == q.lowercased() }
        recentQueries.insert(q, at: 0)
        recentQueries = Array(recentQueries.prefix(10))
        UserDefaults.standard.set(recentQueries, forKey: recentKey)
    }
}
