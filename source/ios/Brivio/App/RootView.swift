import SwiftUI

enum Route: Hashable {
    case checklist(Int)
    case review(Int)
    case edit(Int?)
}

enum Tab: Hashable {
    case home, items, history, analysis
}

struct RootView: View {
    @EnvironmentObject private var store: BrivioStore
    /// Waktu persetujuan di layar pembuka (0 = belum).
    @AppStorage("consentAt") private var consentAt: Double = 0

    @State private var tab: Tab = .home
    @State private var homePath: [Route] = []
    @State private var historyPath: [Route] = []

    var body: some View {
        if consentAt == 0 {
            OnboardingView { consentAt = Date().timeIntervalSince1970 }
        } else {
            tabs
        }
    }

    private var tabs: some View {
        TabView(selection: $tab) {
            NavigationStack(path: $homePath) {
                HomeView { homePath.append($0) }
                    .navigationDestination(for: Route.self, destination: destination)
            }
            .tabItem { Label("Beranda", systemImage: "house.fill") }
            .tag(Tab.home)

            NavigationStack {
                ItemsView()
            }
            .tabItem { Label("Barang", systemImage: "bag.fill") }
            .tag(Tab.items)

            NavigationStack(path: $historyPath) {
                HistoryView { historyPath.append($0) }
                    .navigationDestination(for: Route.self, destination: destination)
            }
            .tabItem { Label("Riwayat", systemImage: "clock.fill") }
            .tag(Tab.history)

            NavigationStack {
                AnalysisView()
            }
            .tabItem { Label("Analisis", systemImage: "chart.bar.fill") }
            .tag(Tab.analysis)
        }
        .onChange(of: store.pendingReview, initial: true) { _, id in
            openPendingReview(id)
        }
    }

    @ViewBuilder
    private func destination(_ route: Route) -> some View {
        switch route {
        case .checklist(let id): ChecklistView(sessionId: id)
        case .review(let id): ReviewView(sessionId: id)
        case .edit(let id): EditActivityView(activityId: id)
        }
    }

    /// Dari notifikasi: buka review hanya jika sesi masih menunggu review.
    private func openPendingReview(_ id: Int?) {
        guard let id else { return }
        store.pendingReview = nil
        guard store.session(id)?.status == .awaitingUsage else { return }
        tab = .home
        homePath = [.review(id)]
    }
}
