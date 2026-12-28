import Foundation

/// Ringkasan satu sesi untuk Riwayat, Beranda, dan Analisis.
struct SessionSummary {
    var session: Session
    /// Barang yang direncanakan di checklist (tidak termasuk yang baru dilaporkan ketinggalan).
    var planned: Int
    var carried: Int
    /// Barang yang dipakai; nil jika belum/tidak dikonfirmasi.
    var used: Int?
    var forgotten: Int

    var readiness: Double? { planned == 0 ? nil : Double(carried) / Double(planned) }
    var finished: Bool { session.status.isFinished }
}

/// Statistik satu barang di semua sesi (Kelola Barang).
struct ItemStat: Identifiable {
    var itemId: Int
    var name: String
    var activityIds: [Int]
    var carried: Int
    var used: Int
    var forgotten: Int
    var id: Int { itemId }
}

struct ItemPattern: Identifiable {
    var itemId: Int
    var name: String
    var f: Double
    var w: Double
    var group: FreqGroup
    var carried: Int
    var used: Int
    var forgotten: Int
    var suggestRemove: Bool
    var id: Int { itemId }
}

struct NamedRule: Hashable {
    var antecedent: [String]
    var consequent: String
    var support: Double
    var confidence: Double
    var lift: Double
}

struct SuggestionStat {
    var type: SuggestionType
    var accepted: Int
    var ignored: Int
    var answered: Int { accepted + ignored }
    var rate: Double? { answered == 0 ? nil : Double(accepted) / Double(answered) }
}

struct NamedCount: Hashable {
    var name: String
    var count: Int
}

struct Analysis {
    /// Sesi selesai yang masuk jendela analisis.
    var sessionCount: Int
    var confirmedCount: Int
    var avgReadiness: Double?
    var avgRating: Double?
    /// Barang terpakai ÷ barang dibawa, hanya sesi yang dikonfirmasi.
    var usageRate: Double?
    var forgottenTotal: Int
    /// Kesiapan per sesi, urut lama → baru (maks. 10).
    var readinessTrend: [Double]
    var items: [ItemPattern]
    var rules: [NamedRule]
    var freqActive: Bool
    var aprioriActive: Bool
    var suggestions: [SuggestionStat]
    var mostForgotten: [NamedCount]
}

struct DashboardStats {
    var sessionsThisWeek: Int
    var sessionsTotal: Int
    var avgReadiness: Double?
    var usageRate: Double?
    var insight: String?
    var inProgress: [SessionSummary]
}

private extension Array where Element == Double {
    var average: Double? { isEmpty ? nil : reduce(0, +) / Double(count) }
}

enum Insights {
    private static let week: TimeInterval = 7 * 24 * 60 * 60

    static func summaries(_ data: Snapshot) -> [Int: SessionSummary] {
        let bySession = Dictionary(grouping: data.sessionItems, by: \.sessionId)
        var result: [Int: SessionSummary] = [:]
        for s in data.sessions {
            let items = bySession[s.id] ?? []
            result[s.id] = SessionSummary(
                session: s,
                planned: items.filter { $0.source != .forgotten }.count,
                carried: items.filter(\.carried).count,
                used: s.usageConfirmed ? items.filter { $0.carried && $0.used == true }.count : nil,
                forgotten: items.filter(\.forgotten).count
            )
        }
        return result
    }

    /// Sesi selesai, terbaru dulu. activityId nil = semua aktivitas.
    static func finished(_ data: Snapshot, activityId: Int?) -> [Session] {
        data.sessions
            .filter { $0.status.isFinished && (activityId == nil || $0.activityId == activityId) }
            .sorted { $0.startedAt > $1.startedAt }
    }

    /// Sama dengan dasar rekomendasi: jika review dilewati, barang dibawa dianggap dipakai.
    static func records(_ data: Snapshot, _ sessions: [Session]) -> [SessionRecord] {
        let bySession = Dictionary(grouping: data.sessionItems, by: \.sessionId)
        return sessions.map { s in
            let items = bySession[s.id] ?? []
            let carried = Set(items.filter(\.carried).map(\.itemId))
            let used = s.usageConfirmed ? Set(items.filter { $0.carried && $0.used == true }.map(\.itemId)) : carried
            return SessionRecord(carried: carried, used: used)
        }
    }

    static func itemStats(_ data: Snapshot) -> [ItemStat] {
        let finishedIds = Set(finished(data, activityId: nil).map(\.id))
        let confirmed = Set(data.sessions.filter(\.usageConfirmed).map(\.id))
        let rows = Dictionary(grouping: data.sessionItems.filter { finishedIds.contains($0.sessionId) }, by: \.itemId)
        let links = Dictionary(grouping: data.activityItems, by: \.itemId)
        let activeActivities = Set(data.activities.filter { !$0.archived }.map(\.id))
        return data.items.filter { !$0.archived }.map { item in
            let r = rows[item.id] ?? []
            return ItemStat(
                itemId: item.id,
                name: item.name,
                activityIds: (links[item.id] ?? []).map(\.activityId).filter { activeActivities.contains($0) },
                carried: r.filter(\.carried).count,
                used: r.filter { $0.carried && (!confirmed.contains($0.sessionId) || $0.used == true) }.count,
                forgotten: r.filter(\.forgotten).count
            )
        }.sorted { $0.name.lowercased() < $1.name.lowercased() }
    }

    static func dashboard(_ data: Snapshot, now: Date = Date()) -> DashboardStats {
        let sums = summaries(data)
        let done = finished(data, activityId: nil)
        let recent = done.prefix(Thresholds.window).compactMap { sums[$0.id] }
        let readiness = recent.compactMap(\.readiness)
        let confirmed = recent.filter { $0.used != nil && $0.carried > 0 }
        let inProgress = data.sessions
            .filter { $0.status == .checking }
            .sorted { $0.startedAt > $1.startedAt }
            .compactMap { sums[$0.id] }
            .filter { $0.planned > 0 || $0.session.isQuick }
        return DashboardStats(
            sessionsThisWeek: done.filter { ($0.departedAt ?? $0.startedAt) >= now.addingTimeInterval(-week) }.count,
            sessionsTotal: done.count,
            avgReadiness: readiness.average,
            usageRate: confirmed.isEmpty ? nil
                : Double(confirmed.reduce(0) { $0 + ($1.used ?? 0) }) / Double(confirmed.reduce(0) { $0 + $1.carried }),
            insight: insight(data),
            inProgress: inProgress
        )
    }

    /// Satu kalimat temuan paling berguna untuk Beranda.
    static func insight(_ data: Snapshot) -> String? {
        let stats = itemStats(data)
        if let s = stats.filter({ $0.forgotten >= 2 }).max(by: { $0.forgotten < $1.forgotten }) {
            return "\(s.name) sudah \(s.forgotten) kali ketinggalan. Pastikan ada di daftar aktivitasmu."
        }
        let wasted = stats
            .filter { $0.carried >= Thresholds.removeMinCarried }
            .map { ($0, Double($0.carried - $0.used) / Double($0.carried)) }
            .filter { $0.1 >= Thresholds.removeW - 1e-9 }
        if let s = wasted.max(by: { $0.1 < $1.1 })?.0 {
            return "\(s.name) dibawa \(s.carried) kali tapi cuma dipakai \(s.used) kali."
        }
        if let s = stats.filter({ $0.used >= 3 }).max(by: { $0.used < $1.used }) {
            return "\(s.name) jadi barang yang paling sering kamu pakai (\(s.used) kali)."
        }
        return nil
    }

    /// Analisis personal untuk satu aktivitas, atau semua aktivitas jika activityId nil.
    static func analyze(_ data: Snapshot, activityId: Int?) -> Analysis {
        let sums = summaries(data)
        let window = activityId == nil ? Thresholds.quickWindow : Thresholds.window
        let sessions = Array(finished(data, activityId: activityId).prefix(window))
        let history = records(data, sessions)
        let names = Dictionary(uniqueKeysWithValues: data.items.map { ($0.id, $0.name) })
        let archived = Set(data.items.filter(\.archived).map(\.id))
        let n = sessions.count
        let summ = sessions.compactMap { sums[$0.id] }
        let confirmed = summ.filter { $0.used != nil && $0.carried > 0 }

        let sessionIds = Set(sessions.map(\.id))
        var forgottenCounts: [Int: Int] = [:]
        for si in data.sessionItems where sessionIds.contains(si.sessionId) && si.forgotten {
            forgottenCounts[si.itemId, default: 0] += 1
        }

        var universe = Set<Int>()
        history.forEach { universe.formUnion($0.carried) }
        universe.formUnion(forgottenCounts.keys)
        if let activityId {
            universe.formUnion(data.activityItems.filter { $0.activityId == activityId }.map(\.itemId))
        }
        universe.subtract(archived)

        let scores = FrequencyScorer.score(history, itemIds: universe)
        let items = scores.values.map { sc in
            ItemPattern(
                itemId: sc.itemId,
                name: names[sc.itemId] ?? "?",
                f: sc.f,
                w: sc.w,
                group: sc.group,
                carried: sc.carriedCount,
                used: sc.usedCount,
                forgotten: forgottenCounts[sc.itemId] ?? 0,
                suggestRemove: sc.suggestRemove
            )
        }.sorted { a, b in
            if a.group != b.group { return a.group < b.group }
            if a.f != b.f { return a.f > b.f }
            return a.name.lowercased() < b.name.lowercased()
        }

        let aprioriActive = Apriori.isActive(n)
        let rules = aprioriActive ? Apriori.rules(history.map(\.used)) : []

        let answered = data.suggestions.filter { sessionIds.contains($0.sessionId) && $0.response != .shown }
        let suggestionStats = [SuggestionType.apriori, .remove, .quick].map { t in
            let logs = answered.filter { $0.type == t }
            return SuggestionStat(
                type: t,
                accepted: logs.filter { $0.response == .accepted }.count,
                ignored: logs.filter { $0.response == .ignored }.count
            )
        }

        let ratings = sessions.compactMap(\.rating).map(Double.init)

        return Analysis(
            sessionCount: n,
            confirmedCount: sessions.filter(\.usageConfirmed).count,
            avgReadiness: summ.compactMap(\.readiness).average,
            avgRating: ratings.average,
            usageRate: confirmed.isEmpty ? nil
                : Double(confirmed.reduce(0) { $0 + ($1.used ?? 0) }) / Double(confirmed.reduce(0) { $0 + $1.carried }),
            forgottenTotal: forgottenCounts.values.reduce(0, +),
            readinessTrend: Array(summ.prefix(Thresholds.window).compactMap(\.readiness).reversed()),
            items: items,
            rules: rules
                .filter { r in !archived.contains(r.consequent) && r.antecedent.allSatisfy { !archived.contains($0) } }
                .map { r in
                    NamedRule(
                        antecedent: r.antecedent.compactMap { names[$0] }.sorted(),
                        consequent: names[r.consequent] ?? "?",
                        support: r.support,
                        confidence: r.confidence,
                        lift: r.lift
                    )
                },
            freqActive: FrequencyScorer.isActive(n),
            aprioriActive: aprioriActive,
            suggestions: suggestionStats,
            mostForgotten: forgottenCounts
                .filter { !archived.contains($0.key) }
                .sorted { $0.value != $1.value ? $0.value > $1.value : $0.key < $1.key }
                .prefix(5)
                .map { NamedCount(name: names[$0.key] ?? "?", count: $0.value) }
        )
    }
}
