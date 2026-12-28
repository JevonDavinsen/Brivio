import Foundation

/// Ambang batas (sama persis dengan versi Android, Bab 5.2, 5.3, 6.6).
enum Thresholds {
    /// Hanya 10 sesi terakhir per aktivitas yang dihitung.
    static let window = 10
    /// Jendela riwayat lintas aktivitas untuk Quick Checklist.
    static let quickWindow = 30
    /// Pengurutan berdasarkan frekuensi aktif setelah 2 sesi riwayat (mulai sesi ke-3).
    static let freqMinSessions = 2
    /// Saran Apriori aktif setelah 3 sesi riwayat (mulai sesi ke-4).
    static let aprioriMinSessions = 3

    static let high = 0.70
    static let low = 0.30
    static let removeW = 0.60
    static let removeMinCarried = 3

    static let minSupport = 0.30
    static let minConfidence = 0.60
    static let minLift = 1.0

    /// Batas jumlah saran barang pada Quick Checklist.
    static let quickMaxSuggestions = 8

    // v0.4 — pola per hari dan jam berangkat rutin (sama dengan Android & web v0.4).
    /// Hanya 5 sesi terakhir di hari yang sama yang dihitung.
    static let dayWindow = 5
    /// Minimal 2 sesi di hari yang sama sebelum pola hari dipakai.
    static let dayMinSessions = 2
    /// Barang dianggap khas hari itu bila dipakai di ≥ 70% sesi hari tersebut…
    static let dayHigh = 0.70
    /// …tetapi < 50% di semua sesi aktivitas itu.
    static let dayOverallMax = 0.50
    /// Jam berangkat dianggap rutin bila selisih tercepat–terlambat ≤ 90 menit.
    static let routineMaxSpread = 90
    /// Kartu pengingat di Beranda tampil 120 menit sebelum s.d. 30 menit sesudah jam biasa.
    static let routineBefore = 120
    static let routineAfter = 30
    /// Notifikasi pagi dikirim 15 menit sebelum jam berangkat biasa.
    static let routineNotifyLead = 15
}

/// Nama hari, indeks sama dengan Calendar weekday − 1 (0 = Minggu).
let hari = ["Minggu", "Senin", "Selasa", "Rabu", "Kamis", "Jumat", "Sabtu"]

private let eps = 1e-9

/// Satu sesi checklist yang sudah selesai = satu transaksi.
struct SessionRecord: Equatable {
    var carried: Set<Int>
    /// Barang yang dipakai. Jika review dilewati, sama dengan carried.
    var used: Set<Int>
}

enum FreqGroup: Int, CaseIterable, Comparable {
    case sering = 0, kadang = 1, jarang = 2

    /// Kode yang disimpan di data (sama dengan nama enum di Android).
    var code: String {
        switch self {
        case .sering: return "SERING"
        case .kadang: return "KADANG"
        case .jarang: return "JARANG"
        }
    }

    var label: String {
        switch self {
        case .sering: return "Sering"
        case .kadang: return "Kadang"
        case .jarang: return "Jarang"
        }
    }

    static func < (a: FreqGroup, b: FreqGroup) -> Bool { a.rawValue < b.rawValue }
}

struct ItemScore: Equatable {
    var itemId: Int
    /// F(i,a) = C_pakai / N
    var f: Double
    /// W(i,a) = (C_bawa − C_pakai) / C_bawa
    var w: Double
    var usedCount: Int
    var carriedCount: Int
    var sessions: Int

    var group: FreqGroup {
        if f >= Thresholds.high - eps { return .sering }
        if f >= Thresholds.low - eps { return .kadang }
        return .jarang
    }

    var suggestRemove: Bool {
        carriedCount >= Thresholds.removeMinCarried && w >= Thresholds.removeW - eps
    }
}

enum FrequencyScorer {
    /// history harus urut dari sesi terbaru; hanya `size` sesi pertama yang dipakai.
    static func window(_ history: [SessionRecord], size: Int = Thresholds.window) -> [SessionRecord] {
        Array(history.prefix(size))
    }

    static func isActive(_ sessionCount: Int) -> Bool { sessionCount >= Thresholds.freqMinSessions }

    static func score<C: Collection>(_ history: [SessionRecord], itemIds: C) -> [Int: ItemScore] where C.Element == Int {
        let n = history.count
        var result: [Int: ItemScore] = [:]
        for id in itemIds where result[id] == nil {
            let carried = history.filter { $0.carried.contains(id) }.count
            let usedAndCarried = history.filter { $0.carried.contains(id) && $0.used.contains(id) }.count
            result[id] = ItemScore(
                itemId: id,
                f: n == 0 ? 0 : Double(usedAndCarried) / Double(n),
                w: carried == 0 ? 0 : Double(carried - usedAndCarried) / Double(carried),
                usedCount: usedAndCarried,
                carriedCount: carried,
                sessions: n
            )
        }
        return result
    }

    /// Urut: Sering → Kadang → Jarang, lalu F menurun. Urutan asli dipertahankan bila seri.
    static func order(_ itemIds: [Int], scores: [Int: ItemScore]) -> [Int] {
        itemIds.enumerated().sorted { a, b in
            let ga = scores[a.element]?.group ?? .jarang
            let gb = scores[b.element]?.group ?? .jarang
            if ga != gb { return ga < gb }
            let fa = scores[a.element]?.f ?? 0
            let fb = scores[b.element]?.f ?? 0
            if fa != fb { return fa > fb }
            return a.offset < b.offset
        }.map(\.element)
    }
}

struct Rule: Equatable {
    var antecedent: Set<Int>
    var consequent: Int
    var support: Double
    var confidence: Double
    var lift: Double
}

enum Apriori {
    static func isActive(_ sessionCount: Int) -> Bool { sessionCount >= Thresholds.aprioriMinSessions }

    /// Semua frequent itemset beserta jumlah transaksi yang memuatnya.
    static func frequentItemsets(_ transactions: [Set<Int>], minSupport: Double) -> [Set<Int>: Int] {
        let n = transactions.count
        if n == 0 { return [:] }
        let minCount = max(1, Int((minSupport * Double(n) - eps).rounded(.up)))

        var result: [Set<Int>: Int] = [:]
        var singles: [Int: Int] = [:]
        for t in transactions { for x in t { singles[x, default: 0] += 1 } }
        var current: [Set<Int>: Int] = [:]
        for (x, c) in singles where c >= minCount { current[[x]] = c }

        var k = 1
        while !current.isEmpty {
            result.merge(current) { _, new in new }
            k += 1
            let prev = Array(current.keys)
            var candidates = Set<Set<Int>>()
            for i in prev.indices {
                for j in (i + 1)..<max(i + 1, prev.count) {
                    let union = prev[i].union(prev[j])
                    // Prinsip Apriori: semua subset (k-1) dari kandidat harus frequent.
                    if union.count == k && union.allSatisfy({ current[union.subtracting([$0])] != nil }) {
                        candidates.insert(union)
                    }
                }
            }
            var next: [Set<Int>: Int] = [:]
            for c in candidates {
                let count = transactions.filter { c.isSubset(of: $0) }.count
                if count >= minCount { next[c] = count }
            }
            current = next
        }
        return result
    }

    /// Urutan aturan: confidence menurun, lalu lift menurun (seri diurutkan tetap agar hasilnya selalu sama).
    static func ruleOrder(_ a: Rule, _ b: Rule) -> Bool {
        if a.confidence != b.confidence { return a.confidence > b.confidence }
        if a.lift != b.lift { return a.lift > b.lift }
        if a.consequent != b.consequent { return a.consequent < b.consequent }
        return a.antecedent.sorted().lexicographicallyPrecedes(b.antecedent.sorted())
    }

    static func rules(
        _ transactions: [Set<Int>],
        minSupport: Double = Thresholds.minSupport,
        minConfidence: Double = Thresholds.minConfidence,
        minLift: Double = Thresholds.minLift
    ) -> [Rule] {
        let n = Double(transactions.count)
        if n == 0 { return [] }
        let frequent = frequentItemsets(transactions, minSupport: minSupport)
        var rules: [Rule] = []
        for (itemset, count) in frequent where itemset.count >= 2 {
            for y in itemset {
                let x = itemset.subtracting([y])
                guard let countX = frequent[x], let countY = frequent[[y]] else { continue }
                let support = Double(count) / n
                let confidence = Double(count) / Double(countX)
                let lift = confidence / (Double(countY) / n)
                if confidence >= minConfidence - eps && lift > minLift + eps {
                    rules.append(Rule(antecedent: x, consequent: y, support: support, confidence: confidence, lift: lift))
                }
            }
        }
        return rules.sorted(by: ruleOrder)
    }

    /// Saran "Biasanya kamu juga membawa …": aturan yang antecedent-nya sudah dicentang
    /// dan consequent-nya belum. Satu saran terbaik per barang.
    static func suggestionsFor(_ checked: Set<Int>, rules: [Rule], exclude: Set<Int> = []) -> [Rule] {
        var best: [Int: Rule] = [:]
        for r in rules where r.antecedent.isSubset(of: checked) && !checked.contains(r.consequent) && !exclude.contains(r.consequent) {
            if let cur = best[r.consequent] {
                if (r.confidence, r.lift) > (cur.confidence, cur.lift) { best[r.consequent] = r }
            } else {
                best[r.consequent] = r
            }
        }
        return best.values.sorted(by: ruleOrder)
    }
}

// MARK: - v0.4

struct WeekdayHit: Equatable {
    var itemId: Int
    /// Proporsi sesi di hari ini yang memakai barang tersebut.
    var fDay: Double
    var usedDays: Int
    var days: Int
    /// Skor F barang di semua sesi aktivitas.
    var fOverall: Double
}

/// v0.4 — Barang yang khas untuk hari tertentu (mis. tiap Senin bawa charger laptop).
enum WeekdayPattern {
    static func isActive(_ daySessionCount: Int) -> Bool { daySessionCount >= Thresholds.dayMinSessions }

    static func find(_ dayHistory: [SessionRecord], overallScores: [Int: ItemScore]) -> [WeekdayHit] {
        let n = dayHistory.count
        guard isActive(n) else { return [] }
        var counts: [Int: Int] = [:]
        for r in dayHistory { for id in r.used { counts[id, default: 0] += 1 } }
        return counts
            .map { id, c in WeekdayHit(itemId: id, fDay: Double(c) / Double(n), usedDays: c, days: n, fOverall: overallScores[id]?.f ?? 0) }
            .filter { $0.fDay >= Thresholds.dayHigh - eps && $0.fOverall < Thresholds.dayOverallMax - eps }
            .sorted { a, b in
                if a.fDay != b.fDay { return a.fDay > b.fDay }
                if a.fOverall != b.fOverall { return a.fOverall < b.fOverall }
                return a.itemId < b.itemId
            }
    }
}

/// v0.4 — Jam berangkat rutin per aktivitas per hari (menit sejak 00.00).
enum RoutineTime {
    /// Median jam berangkat, atau nil bila kurang data / tidak rutin.
    static func usual(_ minutes: [Int]) -> Int? {
        guard minutes.count >= Thresholds.dayMinSessions else { return nil }
        let m = minutes.sorted()
        if m.last! - m.first! > Thresholds.routineMaxSpread { return nil }
        let mid = m.count / 2
        return m.count % 2 == 1 ? m[mid] : Int((Double(m[mid - 1] + m[mid]) / 2).rounded())
    }

    static func isDue(_ usualMinute: Int, now nowMinute: Int) -> Bool {
        nowMinute >= usualMinute - Thresholds.routineBefore && nowMinute <= usualMinute + Thresholds.routineAfter
    }

    /// "07.15"
    static func format(_ minute: Int) -> String { String(format: "%02d.%02d", minute / 60, minute % 60) }
}
