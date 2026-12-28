import Foundation
import Combine

struct ChecklistRow: Identifiable, Equatable {
    var itemId: Int
    var name: String
    var carried: Bool
    var source: ItemSource
    var score: ItemScore?
    var id: Int { itemId }
}

struct AprioriSuggestion: Equatable {
    var logId: Int
    var itemId: Int
    var itemName: String
    var becauseNames: [String]
    var confidence: Double
}

struct RemoveSuggestion: Equatable {
    var logId: Int
    var itemId: Int
    var itemName: String
    var usedCount: Int
    var carriedCount: Int
}

/// v0.4 — "Tiap Senin kamu bawa X".
struct WeekdaySuggestion: Equatable {
    var logId: Int
    var itemId: Int
    var itemName: String
    var dayName: String
    var usedDays: Int
    var days: Int
}

struct QuickSuggestion: Identifiable, Equatable {
    var itemId: Int
    var name: String
    var usedCount: Int
    var sessions: Int
    var id: Int { itemId }
}

/// Logika layar checklist (port dari ChecklistViewModel.kt).
@MainActor
final class ChecklistModel: ObservableObject {
    let sessionId: Int

    @Published private(set) var loading = true
    @Published private(set) var title = ""
    @Published private(set) var emoji = "⚡"
    @Published private(set) var isQuick = false
    @Published private(set) var activityId: Int?
    @Published private(set) var status: SessionStatus = .checking
    @Published private(set) var historySize = 0
    @Published private(set) var personalized = false
    @Published private(set) var aprioriActive = false
    @Published private(set) var rows: [ChecklistRow] = []
    @Published private(set) var apriori: AprioriSuggestion?
    @Published private(set) var remove: RemoveSuggestion?
    @Published private(set) var weekday: WeekdaySuggestion?
    @Published private(set) var quickSuggestions: [QuickSuggestion] = []
    @Published private(set) var catalog: [String] = []

    var checkedCount: Int { rows.filter(\.carried).count }
    var total: Int { rows.count }
    var readOnly: Bool { status != .checking }

    private weak var store: BrivioStore?
    private var cancellable: AnyCancellable?

    // Dihitung sekali di awal sesi: riwayat tidak berubah selama checklist diisi.
    private var scores: [Int: ItemScore] = [:]
    private var rules: [Rule] = []
    private var editable = true

    // Log saran per barang dalam sesi ini (itemId → id log), dan saran yang sudah ditolak.
    private var aprioriLogs: [Int: Int] = [:]
    private var removeLogs: [Int: Int] = [:]
    private var quickLogs: [Int: Int] = [:]
    private var dismissedApriori = Set<Int>()
    private var dismissedRemove = Set<Int>()
    // v0.4 — barang khas hari ini (dihitung sekali di awal sesi).
    private var weekdayHits: [WeekdayHit] = []
    private var day = 0
    private var weekdayLogs: [Int: Int] = [:]
    private var dismissedWeekday = Set<Int>()

    init(sessionId: Int) {
        self.sessionId = sessionId
    }

    /// Dipanggil sekali dari .task di layar.
    func start(_ store: BrivioStore) {
        guard self.store == nil, let s = store.session(sessionId) else { return }
        self.store = store
        let activity = store.activity(s.activityId)
        // Sesi lama yang dibuka dari Riwayat hanya ditampilkan: tidak menghitung ulang
        // skor, tidak menimpa snapshot, dan tidak mencatat saran baru.
        editable = s.status == .checking
        let useGlobal = s.isQuick || s.activityId == nil
        let history: [SessionRecord]
        if !editable {
            history = []
        } else if useGlobal {
            history = store.historyAll(excluding: sessionId)
        } else {
            history = store.historyForActivity(s.activityId!, excluding: sessionId)
        }
        let n = editable ? history.count : s.historySize
        if editable { store.setHistorySize(sessionId, n) }

        var universe = Set<Int>()
        history.forEach { universe.formUnion($0.carried) }
        store.sessionItems(sessionId).forEach { universe.insert($0.itemId) }
        scores = FrequencyScorer.score(history, itemIds: universe)
        // Transaksi Apriori = barang yang benar-benar dipakai (sama dengan dasar skor F).
        rules = editable && Apriori.isActive(n) ? Apriori.rules(history.map(\.used)) : []
        if editable && FrequencyScorer.isActive(n) { store.saveScoreSnapshot(sessionId, scores: scores) }

        if editable && !useGlobal, let aid = s.activityId {
            day = BrivioStore.dayOf(s.startedAt)
            weekdayHits = store.weekdayHits(aid, day: day, excluding: sessionId)
        }

        title = activity?.name ?? s.label
        emoji = activity?.emoji ?? "⚡"
        isQuick = s.isQuick
        activityId = s.activityId
        historySize = n
        personalized = editable && FrequencyScorer.isActive(n)
        aprioriActive = Apriori.isActive(n)

        rebuild(store.data)
        // Perubahan data diproses di putaran berikutnya agar pencatatan saran tidak terjadi di tengah pembaruan layar.
        cancellable = store.$data
            .dropFirst()
            .receive(on: DispatchQueue.main)
            .sink { [weak self] snap in self?.rebuild(snap) }
    }

    private func rebuild(_ data: Snapshot) {
        guard let store else { return }
        let names = Dictionary(uniqueKeysWithValues: data.items.map { ($0.id, $0.name) })
        // Barang yang dihapus di Kelola Barang tidak disarankan lagi.
        let archived = Set(data.items.filter(\.archived).map(\.id))
        let items = data.sessionItems.filter { $0.sessionId == sessionId }.sorted { $0.position < $1.position }
        let sess = data.sessions.first { $0.id == sessionId }

        let ordered: [SessionItem]
        if personalized {
            let byId = Dictionary(uniqueKeysWithValues: items.map { ($0.itemId, $0) })
            ordered = FrequencyScorer.order(items.map(\.itemId), scores: scores).compactMap { byId[$0] }
        } else {
            ordered = items
        }
        let newRows = ordered.map { si in
            ChecklistRow(
                itemId: si.itemId,
                name: names[si.itemId] ?? "?",
                carried: si.carried,
                source: si.source,
                score: personalized ? scores[si.itemId] : nil
            )
        }
        let inSession = Set(items.map(\.itemId))
        let checked = Set(items.filter(\.carried).map(\.itemId))

        // Saran Apriori: "Biasanya kamu juga membawa …"
        var newApriori: AprioriSuggestion?
        if let r = Apriori.suggestionsFor(checked, rules: rules, exclude: dismissedApriori.union(archived)).first {
            if aprioriLogs[r.consequent] == nil {
                aprioriLogs[r.consequent] = store.logSuggestion(
                    sessionId: sessionId, itemId: r.consequent, type: .apriori,
                    antecedent: r.antecedent.sorted().map(String.init).joined(separator: ";"),
                    confidence: r.confidence, lift: r.lift
                )
            }
            let logId = aprioriLogs[r.consequent] ?? 0
            newApriori = AprioriSuggestion(
                logId: logId, itemId: r.consequent, itemName: names[r.consequent] ?? "?",
                becauseNames: r.antecedent.sorted().compactMap { names[$0] }, confidence: r.confidence
            )
        }

        // v0.4 — Saran barang khas hari ini: "Tiap Senin kamu bawa …"
        var newWeekday: WeekdaySuggestion?
        if editable, let h = weekdayHits.first(where: {
            !checked.contains($0.itemId) && !dismissedWeekday.contains($0.itemId) && !archived.contains($0.itemId) && names[$0.itemId] != nil
        }) {
            if weekdayLogs[h.itemId] == nil {
                weekdayLogs[h.itemId] = store.logSuggestion(
                    sessionId: sessionId, itemId: h.itemId, type: .weekday,
                    antecedent: hari[day], confidence: h.fDay
                )
            }
            newWeekday = WeekdaySuggestion(
                logId: weekdayLogs[h.itemId] ?? 0, itemId: h.itemId, itemName: names[h.itemId] ?? "?",
                dayName: hari[day], usedDays: h.usedDays, days: h.days
            )
        }

        // Saran hapus: barang yang sering dibawa tapi jarang dipakai (W ≥ 0,60).
        var newRemove: RemoveSuggestion?
        if editable && personalized && !isQuick && activityId != nil {
            let candidates = items.compactMap { scores[$0.itemId] }
                .filter { $0.suggestRemove && !dismissedRemove.contains($0.itemId) }
            if let sc = candidates.enumerated().max(by: { a, b in
                a.element.w != b.element.w ? a.element.w < b.element.w : a.offset > b.offset
            })?.element {
                if removeLogs[sc.itemId] == nil {
                    removeLogs[sc.itemId] = store.logSuggestion(sessionId: sessionId, itemId: sc.itemId, type: .remove)
                }
                let logId = removeLogs[sc.itemId] ?? 0
                newRemove = RemoveSuggestion(logId: logId, itemId: sc.itemId, itemName: names[sc.itemId] ?? "?", usedCount: sc.usedCount, carriedCount: sc.carriedCount)
            }
        }

        // Quick Checklist: barang yang paling sering dipakai di semua aktivitas.
        var newQuick: [QuickSuggestion] = []
        if editable && isQuick && personalized {
            let picks = scores.values
                .filter { $0.f >= Thresholds.low - 1e-9 && !inSession.contains($0.itemId) && !archived.contains($0.itemId) && names[$0.itemId] != nil }
                .sorted { $0.f != $1.f ? $0.f > $1.f : $0.itemId < $1.itemId }
                .prefix(Thresholds.quickMaxSuggestions)
            for sc in picks {
                if quickLogs[sc.itemId] == nil {
                    quickLogs[sc.itemId] = store.logSuggestion(sessionId: sessionId, itemId: sc.itemId, type: .quick)
                }
                newQuick.append(QuickSuggestion(itemId: sc.itemId, name: names[sc.itemId]!, usedCount: sc.usedCount, sessions: sc.sessions))
            }
        }

        loading = false
        if let sess { status = sess.status }
        if rows != newRows { rows = newRows }
        if apriori != newApriori { apriori = newApriori }
        if remove != newRemove { remove = newRemove }
        if weekday != newWeekday { weekday = newWeekday }
        if quickSuggestions != newQuick { quickSuggestions = newQuick }
        let newCatalog = data.items.filter { !$0.archived }.map(\.name)
            .sorted { $0.localizedCaseInsensitiveCompare($1) == .orderedAscending }
        if catalog != newCatalog { catalog = newCatalog }
    }

    private func forceRebuild() {
        if let store { rebuild(store.data) }
    }

    // MARK: - Aksi pengguna

    func toggle(_ itemId: Int, _ carried: Bool) {
        store?.setCarried(sessionId, itemId: itemId, carried: carried)
    }

    func acceptApriori() {
        guard let sug = apriori, let store else { return }
        store.respondSuggestion(sug.logId, .accepted)
        dismissedApriori.insert(sug.itemId)
        store.addItemToSession(sessionId, itemId: sug.itemId, source: .apriori, carried: true)
        if let aid = activityId, !isQuick, !store.itemsOf(aid).contains(where: { $0.id == sug.itemId }) {
            store.addItemToActivity(aid, itemId: sug.itemId)
        }
    }

    func dismissApriori() {
        guard let sug = apriori else { return }
        dismissedApriori.insert(sug.itemId)
        store?.respondSuggestion(sug.logId, .ignored)
        forceRebuild()
    }

    /// Tambah ke sesi hari ini saja (tidak mengubah daftar aktivitas).
    func acceptWeekday() {
        guard let sug = weekday, let store else { return }
        dismissedWeekday.insert(sug.itemId)
        store.respondSuggestion(sug.logId, .accepted)
        store.addItemToSession(sessionId, itemId: sug.itemId, source: .weekday, carried: true)
    }

    func dismissWeekday() {
        guard let sug = weekday else { return }
        dismissedWeekday.insert(sug.itemId)
        store?.respondSuggestion(sug.logId, .ignored)
        forceRebuild()
    }

    func acceptRemove() {
        guard let sug = remove, let aid = activityId, let store else { return }
        dismissedRemove.insert(sug.itemId)
        store.respondSuggestion(sug.logId, .accepted)
        store.removeItemFromActivity(aid, itemId: sug.itemId)
        store.removeItemFromSession(sessionId, itemId: sug.itemId)
    }

    func dismissRemove() {
        guard let sug = remove else { return }
        dismissedRemove.insert(sug.itemId)
        store?.respondSuggestion(sug.logId, .ignored)
        forceRebuild()
    }

    func acceptQuick(_ itemId: Int) {
        if let log = quickLogs[itemId] { store?.respondSuggestion(log, .accepted) }
        store?.addItemToSession(sessionId, itemId: itemId, source: .quickSuggest, carried: true)
    }

    var canSaveToActivity: Bool { !isQuick && activityId != nil }

    func addManual(_ name: String, saveToActivity: Bool) {
        store?.addManualItem(sessionId, name: name, saveToActivity: saveToActivity && canSaveToActivity ? activityId : nil)
    }

    func removeRow(_ itemId: Int) {
        store?.removeItemFromSession(sessionId, itemId: itemId)
    }

    func depart() {
        guard let store else { return }
        if personalized { store.saveScoreSnapshot(sessionId, scores: scores) }
        store.depart(sessionId)
    }

    func cancel() {
        store?.cancelSession(sessionId)
    }

    func saveQuickAsActivity(name: String, emoji: String) {
        store?.saveQuickAsActivity(sessionId, name: name, emoji: emoji)
    }
}
