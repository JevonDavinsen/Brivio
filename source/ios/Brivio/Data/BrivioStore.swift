import Foundation
import Combine

enum ItemResult: Equatable {
    case ok
    case blank
    case nameTaken(String)
}

/// Penyimpanan lokal Brivio (pengganti Room + BrivioRepository di Android).
/// Semua data ada di satu berkas JSON di folder Documents aplikasi dan tidak dikirim ke mana pun.
@MainActor
final class BrivioStore: ObservableObject {
    @Published private(set) var data: Snapshot
    /// Sesi yang diminta dibuka dari notifikasi pengingat review.
    @Published var pendingReview: Int? = nil

    /// Dipanggil setelah pengguna menekan Berangkat (menjadwalkan pengingat review).
    var onDeparted: @MainActor (Session) -> Void = { _ in }
    /// Dipanggil setelah review disimpan atau dilewati (membatalkan pengingat).
    var onReviewed: (Int) -> Void = { _ in }
    /// v0.4 — dipanggil saat checklist baru dimulai (pengingat pagi hari ini tidak perlu lagi).
    var onSessionStarted: @MainActor (Session) -> Void = { _ in }

    private let fileURL: URL?

    init(fileURL: URL? = BrivioStore.defaultURL) {
        self.fileURL = fileURL
        if let url = fileURL,
           let raw = try? Data(contentsOf: url),
           let snap = try? JSONDecoder().decode(Snapshot.self, from: raw) {
            data = snap
        } else {
            data = Snapshot()
        }
    }

    /// Store di memori saja, untuk unit test dan preview.
    static func inMemory(_ snapshot: Snapshot = Snapshot()) -> BrivioStore {
        let store = BrivioStore(fileURL: nil)
        store.data = snapshot
        return store
    }

    nonisolated static var defaultURL: URL? {
        FileManager.default.urls(for: .documentDirectory, in: .userDomainMask).first?
            .appendingPathComponent("brivio.json")
    }

    // MARK: - Simpan

    /// Semua perubahan lewat sini: diubah pada salinan, lalu dipublikasikan dan disimpan sekali.
    @discardableResult
    private func mutate<T>(_ change: (inout Snapshot) -> T) -> T {
        var copy = data
        let result = change(&copy)
        data = copy
        save()
        return result
    }

    private func save() {
        guard let url = fileURL else { return }
        do {
            let raw = try JSONEncoder().encode(data)
            try raw.write(to: url, options: .atomic)
        } catch {
            print("Brivio: gagal menyimpan data: \(error)")
        }
    }

    // MARK: - Baca

    var activeActivities: [Activity] {
        data.activities.filter { !$0.archived }.sorted { ($0.createdAt, $0.id) < ($1.createdAt, $1.id) }
    }

    func activity(_ id: Int?) -> Activity? {
        guard let id else { return nil }
        return data.activities.first { $0.id == id }
    }

    func session(_ id: Int) -> Session? { data.sessions.first { $0.id == id } }

    func itemName(_ id: Int) -> String { data.items.first { $0.id == id }?.name ?? "?" }

    func itemsOf(_ activityId: Int) -> [Item] { Self.itemsOf(activityId, in: data) }

    func sessionItems(_ sessionId: Int) -> [SessionItem] { Self.sessionItems(sessionId, in: data) }

    /// Nama barang yang masih aktif di katalog, urut abjad.
    var catalogNames: [String] {
        data.items.filter { !$0.archived }.map(\.name).sorted { $0.localizedCaseInsensitiveCompare($1) == .orderedAscending }
    }

    var awaitingUsage: [Session] {
        data.sessions.filter { $0.status == .awaitingUsage }
            .sorted { ($0.departedAt ?? $0.startedAt) > ($1.departedAt ?? $1.startedAt) }
    }

    func itemCount(_ activityId: Int) -> Int { data.activityItems.filter { $0.activityId == activityId }.count }

    func sessionCount(_ activityId: Int) -> Int {
        data.sessions.filter { $0.activityId == activityId && $0.status.isFinished }.count
    }

    private static func itemsOf(_ activityId: Int, in s: Snapshot) -> [Item] {
        let byId = Dictionary(uniqueKeysWithValues: s.items.map { ($0.id, $0) })
        return s.activityItems
            .filter { $0.activityId == activityId }
            .sorted { ($0.position, $0.itemId) < ($1.position, $1.itemId) }
            .compactMap { byId[$0.itemId] }
    }

    private static func sessionItems(_ sessionId: Int, in s: Snapshot) -> [SessionItem] {
        s.sessionItems.filter { $0.sessionId == sessionId }.sorted { $0.position < $1.position }
    }

    // MARK: - Bantuan (bekerja pada salinan data)

    private static func newId(_ s: inout Snapshot) -> Int {
        let id = s.nextId
        s.nextId += 1
        return id
    }

    private static func trimmed(_ raw: String) -> String { raw.trimmingCharacters(in: .whitespacesAndNewlines) }

    private static func findItem(named name: String, in s: Snapshot) -> Int? {
        s.items.firstIndex { $0.name.caseInsensitiveCompare(name) == .orderedSame }
    }

    /// Id barang dengan nama tersebut; dibuat baru kalau belum ada, dimunculkan lagi kalau pernah dihapus.
    private static func itemId(for raw: String, in s: inout Snapshot) -> Int {
        let name = trimmed(raw)
        if let idx = findItem(named: name, in: s) {
            if s.items[idx].archived { s.items[idx].archived = false }
            return s.items[idx].id
        }
        let id = newId(&s)
        s.items.append(Item(id: id, name: name))
        return id
    }

    private static func addItemToActivity(_ activityId: Int, _ itemId: Int, in s: inout Snapshot) {
        if s.activityItems.contains(where: { $0.activityId == activityId && $0.itemId == itemId }) { return }
        let pos = (s.activityItems.filter { $0.activityId == activityId }.map(\.position).max() ?? -1) + 1
        s.activityItems.append(ActivityItem(activityId: activityId, itemId: itemId, position: pos))
    }

    private static func maxSessionPosition(_ sessionId: Int, in s: Snapshot) -> Int {
        s.sessionItems.filter { $0.sessionId == sessionId }.map(\.position).max() ?? -1
    }

    private static func updateSession(_ id: Int, in s: inout Snapshot, _ change: (inout Session) -> Void) {
        guard let idx = s.sessions.firstIndex(where: { $0.id == id }) else { return }
        change(&s.sessions[idx])
    }

    private static func ignorePendingSuggestions(_ sessionId: Int, in s: inout Snapshot) {
        for i in s.suggestions.indices where s.suggestions[i].sessionId == sessionId && s.suggestions[i].response == .shown {
            s.suggestions[i].response = .ignored
        }
    }

    // MARK: - Template

    func ensureTemplates() {
        guard data.activities.isEmpty else { return }
        mutate { s in
            let now = Date()
            for (index, t) in defaultTemplates.enumerated() {
                let activityId = Self.newId(&s)
                s.activities.append(Activity(id: activityId, name: t.name, emoji: t.emoji, createdAt: now.addingTimeInterval(Double(index))))
                for name in t.items {
                    let itemId = Self.itemId(for: name, in: &s)
                    Self.addItemToActivity(activityId, itemId, in: &s)
                }
            }
        }
    }

    // MARK: - Kelola Barang

    /// Tambah barang ke katalog, sekaligus ke aktivitas yang dipilih.
    func addCatalogItem(_ rawName: String, activityIds: Set<Int>) -> ItemResult {
        let name = Self.trimmed(rawName)
        if name.isEmpty { return .blank }
        if let idx = Self.findItem(named: name, in: data), !data.items[idx].archived {
            return .nameTaken(data.items[idx].name)
        }
        mutate { s in
            let id = Self.itemId(for: name, in: &s)
            for a in activityIds { Self.addItemToActivity(a, id, in: &s) }
        }
        return .ok
    }

    /// Ubah nama barang dan aktivitas yang memakainya.
    func updateCatalogItem(_ itemId: Int, name rawName: String, activityIds: Set<Int>) -> ItemResult {
        let name = Self.trimmed(rawName)
        if name.isEmpty { return .blank }
        if let idx = Self.findItem(named: name, in: data), data.items[idx].id != itemId {
            return .nameTaken(data.items[idx].name)
        }
        mutate { s in
            guard let idx = s.items.firstIndex(where: { $0.id == itemId }) else { return }
            s.items[idx].name = name
            let current = Set(s.activityItems.filter { $0.itemId == itemId }.map(\.activityId))
            s.activityItems.removeAll { $0.itemId == itemId && !activityIds.contains($0.activityId) }
            for a in activityIds.subtracting(current) { Self.addItemToActivity(a, itemId, in: &s) }
        }
        return .ok
    }

    /// Hapus barang: dilepas dari semua aktivitas dan disembunyikan; riwayat tetap utuh.
    func archiveItem(_ itemId: Int) {
        mutate { s in
            s.activityItems.removeAll { $0.itemId == itemId }
            if let idx = s.items.firstIndex(where: { $0.id == itemId }) { s.items[idx].archived = true }
        }
    }

    // MARK: - Aktivitas

    @discardableResult
    func saveActivity(_ activityId: Int?, name: String, emoji: String, itemNames: [String]) -> Int {
        mutate { s in
            let cleanName = Self.trimmed(name)
            let id: Int
            if let activityId, let idx = s.activities.firstIndex(where: { $0.id == activityId }) {
                s.activities[idx].name = cleanName
                s.activities[idx].emoji = emoji
                id = activityId
            } else {
                id = Self.newId(&s)
                s.activities.append(Activity(id: id, name: cleanName, emoji: emoji))
            }
            var seen = Set<String>()
            let wanted = itemNames.map(Self.trimmed).filter { !$0.isEmpty && seen.insert($0.lowercased()).inserted }
            let wantedIds = wanted.map { Self.itemId(for: $0, in: &s) }
            s.activityItems.removeAll { $0.activityId == id }
            for (pos, itemId) in wantedIds.enumerated() {
                s.activityItems.append(ActivityItem(activityId: id, itemId: itemId, position: pos))
            }
            return id
        }
    }

    func addItemToActivity(_ activityId: Int, itemId: Int) {
        mutate { s in Self.addItemToActivity(activityId, itemId, in: &s) }
    }

    func removeItemFromActivity(_ activityId: Int, itemId: Int) {
        mutate { s in s.activityItems.removeAll { $0.activityId == activityId && $0.itemId == itemId } }
    }

    func archiveActivity(_ activityId: Int) {
        mutate { s in
            if let idx = s.activities.firstIndex(where: { $0.id == activityId }) { s.activities[idx].archived = true }
        }
    }

    // MARK: - Sesi

    /// Mulai (atau lanjutkan) checklist untuk aktivitas. Mengembalikan id sesi.
    func startSession(_ activityId: Int) -> Int {
        if let open = data.sessions
            .filter({ $0.activityId == activityId && $0.status == .checking })
            .max(by: { $0.startedAt < $1.startedAt }) {
            return open.id
        }
        let createdId: Int = mutate { s in
            let label = s.activities.first { $0.id == activityId }?.name ?? "Aktivitas"
            let id = Self.newId(&s)
            s.sessions.append(Session(id: id, activityId: activityId, label: label, isQuick: false))
            for (pos, item) in Self.itemsOf(activityId, in: s).enumerated() {
                s.sessionItems.append(SessionItem(sessionId: id, itemId: item.id, position: pos, source: .list))
            }
            return id
        }
        if let started = session(createdId) { onSessionStarted(started) }
        return createdId
    }

    func startQuickSession(_ label: String) -> Int {
        mutate { s in
            let id = Self.newId(&s)
            let clean = Self.trimmed(label)
            s.sessions.append(Session(id: id, activityId: nil, label: clean.isEmpty ? "Aktivitas mendadak" : clean, isQuick: true))
            return id
        }
    }

    func setCarried(_ sessionId: Int, itemId: Int, carried: Bool) {
        mutate { s in
            if let idx = s.sessionItems.firstIndex(where: { $0.sessionId == sessionId && $0.itemId == itemId }) {
                s.sessionItems[idx].carried = carried
            }
        }
    }

    /// Tambah barang ke sesi (manual atau dari saran).
    func addItemToSession(_ sessionId: Int, itemId: Int, source: ItemSource, carried: Bool) {
        mutate { s in
            if let idx = s.sessionItems.firstIndex(where: { $0.sessionId == sessionId && $0.itemId == itemId }) {
                if carried { s.sessionItems[idx].carried = true }
                return
            }
            let pos = Self.maxSessionPosition(sessionId, in: s) + 1
            s.sessionItems.append(SessionItem(sessionId: sessionId, itemId: itemId, position: pos, carried: carried, source: source))
        }
    }

    /// Tambah barang baru (berdasarkan nama) ke sesi; opsional ke daftar aktivitas juga.
    func addManualItem(_ sessionId: Int, name: String, saveToActivity activityId: Int?) {
        let clean = Self.trimmed(name)
        guard !clean.isEmpty else { return }
        mutate { s in
            let itemId = Self.itemId(for: clean, in: &s)
            if let idx = s.sessionItems.firstIndex(where: { $0.sessionId == sessionId && $0.itemId == itemId }) {
                s.sessionItems[idx].carried = true
            } else {
                let pos = Self.maxSessionPosition(sessionId, in: s) + 1
                s.sessionItems.append(SessionItem(sessionId: sessionId, itemId: itemId, position: pos, carried: true, source: .manual))
            }
            if let activityId { Self.addItemToActivity(activityId, itemId, in: &s) }
        }
    }

    func removeItemFromSession(_ sessionId: Int, itemId: Int) {
        mutate { s in s.sessionItems.removeAll { $0.sessionId == sessionId && $0.itemId == itemId } }
    }

    func setHistorySize(_ sessionId: Int, _ size: Int) {
        guard session(sessionId)?.historySize != size else { return }
        mutate { s in Self.updateSession(sessionId, in: &s) { $0.historySize = size } }
    }

    /// Simpan skor F dan kelompok saat checklist disusun.
    func saveScoreSnapshot(_ sessionId: Int, scores: [Int: ItemScore]) {
        mutate { s in
            for i in s.sessionItems.indices where s.sessionItems[i].sessionId == sessionId {
                if let sc = scores[s.sessionItems[i].itemId] {
                    s.sessionItems[i].fScore = sc.f
                    s.sessionItems[i].groupAtTime = sc.group.code
                }
            }
        }
    }

    func depart(_ sessionId: Int) {
        mutate { s in
            Self.updateSession(sessionId, in: &s) {
                $0.status = .awaitingUsage
                $0.departedAt = Date()
            }
            Self.ignorePendingSuggestions(sessionId, in: &s)
        }
        if let s = session(sessionId) { onDeparted(s) }
    }

    func cancelSession(_ sessionId: Int) {
        mutate { s in
            Self.updateSession(sessionId, in: &s) { $0.status = .cancelled }
            Self.ignorePendingSuggestions(sessionId, in: &s)
        }
    }

    /// Post-Activity Review: barang tidak terpakai, barang ketinggalan, nilai kesiapan, dan catatan.
    func submitReview(
        _ sessionId: Int,
        unused: Set<Int>,
        forgotten: Set<Int>,
        forgottenNewNames: [String],
        addForgottenToActivity: Bool,
        rating: Int?,
        note: String
    ) {
        mutate { s in
            guard let session = s.sessions.first(where: { $0.id == sessionId }) else { return }
            for i in s.sessionItems.indices where s.sessionItems[i].sessionId == sessionId {
                let item = s.sessionItems[i]
                s.sessionItems[i].used = item.carried && !unused.contains(item.itemId)
                s.sessionItems[i].forgotten = !item.carried && forgotten.contains(item.itemId)
            }
            let inSession = Set(s.sessionItems.filter { $0.sessionId == sessionId }.map(\.itemId))
            var seen = Set<String>()
            let cleanNames = forgottenNewNames.map(Self.trimmed).filter { !$0.isEmpty && seen.insert($0.lowercased()).inserted }
            var newIds: [Int] = []
            for name in cleanNames {
                let id = Self.itemId(for: name, in: &s)
                if !inSession.contains(id) && !newIds.contains(id) { newIds.append(id) }
            }
            var pos = Self.maxSessionPosition(sessionId, in: s)
            for id in newIds {
                pos += 1
                s.sessionItems.append(SessionItem(sessionId: sessionId, itemId: id, position: pos, source: .forgotten, forgotten: true))
            }
            if addForgottenToActivity, let activityId = session.activityId {
                for id in Array(forgotten) + newIds { Self.addItemToActivity(activityId, id, in: &s) }
            }
            let cleanNote = Self.trimmed(note)
            Self.updateSession(sessionId, in: &s) {
                $0.status = .done
                $0.usageConfirmed = true
                $0.confirmedAt = Date()
                $0.rating = rating
                $0.note = cleanNote.isEmpty ? nil : cleanNote
            }
        }
        onReviewed(sessionId)
    }

    /// Lewati review: barang yang dicentang dianggap dipakai.
    func skipUsage(_ sessionId: Int) {
        mutate { s in
            Self.updateSession(sessionId, in: &s) {
                $0.status = .done
                $0.usageConfirmed = false
            }
        }
        onReviewed(sessionId)
    }

    /// Simpan Quick Checklist sebagai aktivitas baru; sesinya ikut dihitung untuk aktivitas itu.
    func saveQuickAsActivity(_ sessionId: Int, name: String, emoji: String) {
        mutate { s in
            let clean = Self.trimmed(name)
            let activityId = Self.newId(&s)
            s.activities.append(Activity(id: activityId, name: clean, emoji: emoji))
            let carried = Self.sessionItems(sessionId, in: s).filter(\.carried)
            for (pos, si) in carried.enumerated() {
                s.activityItems.append(ActivityItem(activityId: activityId, itemId: si.itemId, position: pos))
            }
            Self.updateSession(sessionId, in: &s) {
                $0.activityId = activityId
                $0.label = clean
            }
        }
    }

    // MARK: - Riwayat untuk rekomendasi

    func historyForActivity(_ activityId: Int, excluding sessionId: Int) -> [SessionRecord] {
        let sessions = data.sessions
            .filter { $0.activityId == activityId && $0.status.isFinished && $0.id != sessionId }
            .sorted { $0.startedAt > $1.startedAt }
        return records(Array(sessions.prefix(Thresholds.window)))
    }

    func historyAll(excluding sessionId: Int) -> [SessionRecord] {
        let sessions = data.sessions
            .filter { $0.status.isFinished && $0.id != sessionId }
            .sorted { $0.startedAt > $1.startedAt }
        return records(Array(sessions.prefix(Thresholds.quickWindow)))
    }

    // MARK: - v0.4: pola per hari & jam berangkat rutin

    /// 0 = Minggu … 6 = Sabtu (zona waktu perangkat).
    static func dayOf(_ date: Date, calendar: Calendar = .current) -> Int {
        calendar.component(.weekday, from: date) - 1
    }

    private func finishedSessions(_ activityId: Int, excluding sessionId: Int) -> [Session] {
        data.sessions
            .filter { $0.activityId == activityId && $0.status.isFinished && $0.id != sessionId }
            .sorted { $0.startedAt > $1.startedAt }
    }

    /// Sesi aktivitas ini yang dimulai di hari yang sama (maks. 5 terakhir).
    func historyForActivityDay(_ activityId: Int, day: Int, excluding sessionId: Int) -> [SessionRecord] {
        let sessions = finishedSessions(activityId, excluding: sessionId).filter { Self.dayOf($0.startedAt) == day }
        return records(Array(sessions.prefix(Thresholds.dayWindow)))
    }

    /// Menit-dalam-hari saat Berangkat ditekan, untuk sesi aktivitas ini di hari yang sama (maks. 5 terakhir).
    func departureMinutesForActivityDay(_ activityId: Int, day: Int) -> [Int] {
        let cal = Calendar.current
        return finishedSessions(activityId, excluding: -1)
            .compactMap(\.departedAt)
            .filter { Self.dayOf($0) == day }
            .sorted(by: >)
            .prefix(Thresholds.dayWindow)
            .map { cal.component(.hour, from: $0) * 60 + cal.component(.minute, from: $0) }
    }

    /// Apakah aktivitas ini sudah dimulai hari ini (selain yang dibatalkan).
    func startedToday(_ activityId: Int, now: Date = Date()) -> Bool {
        let midnight = Calendar.current.startOfDay(for: now)
        return data.sessions.contains { $0.activityId == activityId && $0.status != .cancelled && $0.startedAt >= midnight }
    }

    /// Barang khas hari [day] untuk aktivitas ini, paling kuat lebih dulu.
    func weekdayHits(_ activityId: Int, day: Int, excluding sessionId: Int) -> [WeekdayHit] {
        let dayHist = historyForActivityDay(activityId, day: day, excluding: sessionId)
        guard WeekdayPattern.isActive(dayHist.count) else { return [] }
        var universe = Set<Int>()
        dayHist.forEach { universe.formUnion($0.used) }
        let overall = FrequencyScorer.score(historyForActivity(activityId, excluding: sessionId), itemIds: universe)
        return WeekdayPattern.find(dayHist, overallScores: overall)
    }

    private func records(_ sessions: [Session]) -> [SessionRecord] {
        let bySession = Dictionary(grouping: data.sessionItems, by: \.sessionId)
        return sessions.map { s in
            let items = bySession[s.id] ?? []
            let carried = Set(items.filter(\.carried).map(\.itemId))
            let used = s.usageConfirmed ? Set(items.filter { $0.carried && $0.used == true }.map(\.itemId)) : carried
            return SessionRecord(carried: carried, used: used)
        }
    }

    // MARK: - Log saran

    func logSuggestion(sessionId: Int, itemId: Int, type: SuggestionType, antecedent: String = "", confidence: Double? = nil, lift: Double? = nil) -> Int {
        mutate { s in
            let id = Self.newId(&s)
            s.suggestions.append(SuggestionLog(id: id, sessionId: sessionId, itemId: itemId, type: type, antecedent: antecedent, confidence: confidence, lift: lift))
            return id
        }
    }

    func respondSuggestion(_ logId: Int, _ response: SuggestionResponse) {
        mutate { s in
            if let idx = s.suggestions.firstIndex(where: { $0.id == logId }) { s.suggestions[idx].response = response }
        }
    }
}
