import Foundation
import Combine

enum CatalogKind {
    case movie
    case series

    var title: String { self == .movie ? "Film" : "Serial TV" }
    var navContentType: String { self == .movie ? "movie" : "tv_series" }
}

@MainActor
final class CatalogViewModel: ObservableObject {
    let kind: CatalogKind

    @Published var items: [MovieItem] = []
    @Published var genres: [Genre] = []
    @Published var selectedGenreSlug: String = ""
    @Published var selectedSort: String = "popularity"
    @Published var isLoading = false
    @Published var isLoadingMore = false
    @Published var errorMessage: String?

    private var currentPage = 1
    private var totalPages = 1
    private let repo = IdlixRepository.shared

    init(kind: CatalogKind) {
        self.kind = kind
    }

    func loadInitial() async {
        if genres.isEmpty {
            genres = await repo.getGenres()
        }
        await reload()
    }

    func reload() async {
        currentPage = 1
        totalPages = 1
        isLoading = true
        errorMessage = nil
        do {
            let fetched = try await fetchPage(1)
            items = fetched.items
            totalPages = max(fetched.totalPages, 1)
        } catch {
            errorMessage = error.localizedDescription
        }
        isLoading = false
    }

    func loadMoreIfNeeded(currentItem: MovieItem) async {
        guard !isLoading && !isLoadingMore && currentPage < totalPages else { return }
        guard let idx = items.firstIndex(of: currentItem), idx >= items.count - 5 else { return }
        isLoadingMore = true
        let nextPage = currentPage + 1
        if let fetched = try? await fetchPage(nextPage) {
            currentPage = nextPage
            totalPages = max(fetched.totalPages, totalPages)
            var existing = Set(items.map { $0.id })
            let uniques = fetched.items.filter { existing.insert($0.id).inserted }
            items.append(contentsOf: uniques)
        }
        isLoadingMore = false
    }

    private func fetchPage(_ page: Int) async throws -> (items: [MovieItem], totalPages: Int) {
        let genreParam = selectedGenreSlug.isEmpty ? nil : selectedGenreSlug
        let sortParam = selectedSort.isEmpty ? nil : selectedSort
        if kind == .movie {
            let res = try await repo.getMovies(page: page, limit: 24, sort: sortParam, genre: genreParam)
            return (res.data, res.pagination?.totalPages ?? 1)
        } else {
            let res = try await repo.getSeries(page: page, limit: 24, sort: sortParam, genre: genreParam)
            return (res.data.map { $0.toMovieItem() }, res.pagination?.totalPages ?? 1)
        }
    }
}
