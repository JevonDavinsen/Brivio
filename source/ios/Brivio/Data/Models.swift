import Foundation

// Model data Brivio. Strukturnya sama dengan tabel Room di versi Android
// (activities, items, activity_items, sessions, session_items, suggestion_logs),
// tetapi disimpan sebagai satu berkas JSON di perangkat (lihat BrivioStore).

struct Activity: Codable, Identifiable, Hashable {
    var id: Int
    var name: String
    var emoji: String = "📋"
    var createdAt: Date = Date()
    var archived: Bool = false
}

struct Item: Codable, Identifiable, Hashable {
    var id: Int
    var name: String
    /// true = dihapus dari Kelola Barang; tetap disimpan supaya riwayat lama tetap terbaca.
    var archived: Bool = false
}

struct ActivityItem: Codable, Hashable {
    var activityId: Int
    var itemId: Int
    var position: Int
}

enum SessionStatus: String, Codable {
    /// Checklist sedang diisi.
    case checking = "CHECKING"
    /// Sudah berangkat, menunggu review.
    case awaitingUsage = "AWAITING_USAGE"
    /// Selesai (review diisi atau dilewati).
    case done = "DONE"
    case cancelled = "CANCELLED"

    var isFinished: Bool { self == .awaitingUsage || self == .done }
}

struct Session: Codable, Identifiable, Hashable {
    var id: Int
    /// nil = Quick Checklist yang belum disimpan sebagai aktivitas.
    var activityId: Int?
    var label: String
    var isQuick: Bool
    var status: SessionStatus = .checking
    var startedAt: Date = Date()
    var departedAt: Date? = nil
    var confirmedAt: Date? = nil
    /// false = review dilewati; barang yang dibawa dianggap dipakai.
    var usageConfirmed: Bool = false
    /// Jumlah sesi riwayat yang dipakai saat checklist disusun.
    var historySize: Int = 0
    /// Post-Activity Review: nilai kesiapan 1–5 (nil = tidak diisi).
    var rating: Int? = nil
    /// Post-Activity Review: catatan bebas.
    var note: String? = nil
}

enum ItemSource: String, Codable {
    case list = "LIST"
    case manual = "MANUAL"
    case apriori = "APRIORI"
    case quickSuggest = "QUICK_SUGGEST"
    /// Barang yang tidak ada di checklist tapi dilaporkan ketinggalan saat review.
    case forgotten = "FORGOTTEN"
    /// v0.4 — ditambahkan dari saran barang khas hari itu.
    case weekday = "WEEKDAY"
}

struct SessionItem: Codable, Hashable {
    var sessionId: Int
    var itemId: Int
    var position: Int
    var carried: Bool = false
    /// nil = belum dikonfirmasi.
    var used: Bool? = nil
    var source: ItemSource = .list
    /// Skor F dan kelompok saat checklist disusun.
    var fScore: Double? = nil
    var groupAtTime: String? = nil
    /// Post-Activity Review: barang dibutuhkan tetapi tidak dibawa (ketinggalan).
    var forgotten: Bool = false
}

enum SuggestionType: String, Codable {
    case apriori = "APRIORI"
    case remove = "REMOVE"
    case quick = "QUICK"
    /// v0.4 — saran barang khas hari itu.
    case weekday = "WEEKDAY"
}

enum SuggestionResponse: String, Codable {
    case shown = "SHOWN"
    case accepted = "ACCEPTED"
    case ignored = "IGNORED"
}

struct SuggestionLog: Codable, Identifiable, Hashable {
    var id: Int
    var sessionId: Int
    var itemId: Int
    var type: SuggestionType
    var response: SuggestionResponse = .shown
    var antecedent: String = ""
    var confidence: Double? = nil
    var lift: Double? = nil
    var createdAt: Date = Date()
}

/// Seluruh data aplikasi. Dipakai sebagai "database" yang disimpan ke JSON
/// sekaligus sebagai masukan untuk perhitungan Insights.
struct Snapshot: Codable {
    var activities: [Activity] = []
    var items: [Item] = []
    var activityItems: [ActivityItem] = []
    var sessions: [Session] = []
    var sessionItems: [SessionItem] = []
    var suggestions: [SuggestionLog] = []
    /// Penghitung id berikutnya (pengganti autoGenerate di Room).
    var nextId: Int = 1
}
