import SwiftUI

/// Filter riwayat: nil = semua, quickFilter = Quick Checklist yang belum disimpan.
private let quickFilter = -2

struct HistoryView: View {
    var open: (Route) -> Void
    @EnvironmentObject private var store: BrivioStore
    @State private var selected: Int?

    var body: some View {
        let data = store.data
        let activities = Dictionary(uniqueKeysWithValues: data.activities.map { ($0.id, $0) })
        let all = Insights.summaries(data).values
            .filter(\.finished)
            .sorted { $0.session.startedAt > $1.session.startedAt }
        var filters: [(Int?, String)] = [(nil, "Semua")]
        var seen = Set<Int>()
        for s in all {
            if let id = s.session.activityId, seen.insert(id).inserted, let a = activities[id] {
                filters.append((id, "\(a.emoji) \(a.name)"))
            }
        }
        if all.contains(where: { $0.session.activityId == nil }) { filters.append((quickFilter, "⚡ Quick")) }
        let valid = filters.contains(where: { $0.0 == selected }) ? selected : nil
        let entries = all.filter { e in
            switch valid {
            case nil: return true
            case .some(quickFilter): return e.session.activityId == nil
            default: return e.session.activityId == valid
            }
        }

        return ScrollView {
            LazyVStack(alignment: .leading, spacing: 10) {
                LargeHeader(title: "Riwayat")
                if filters.count > 1 {
                    ScrollView(.horizontal, showsIndicators: false) {
                        HStack(spacing: 8) {
                            ForEach(filters, id: \.1) { f in
                                SelectChip(text: f.1, selected: valid == f.0) { selected = f.0 }
                            }
                        }
                    }
                }
                if entries.isEmpty {
                    VStack(spacing: 8) {
                        Text("🗓️").font(.system(size: 48))
                        Text("Belum ada riwayat").font(.headline)
                    }
                    .frame(maxWidth: .infinity)
                    .padding(.top, 48)
                }
                ForEach(entries, id: \.session.id) { e in
                    let emoji = e.session.activityId.flatMap { activities[$0]?.emoji } ?? (e.session.isQuick ? "⚡" : "📋")
                    Button {
                        open(e.session.status == .awaitingUsage ? .review(e.session.id) : .checklist(e.session.id))
                    } label: {
                        HistoryCard(summary: e, emoji: emoji)
                    }
                    .buttonStyle(.plain)
                }
            }
            .padding(.horizontal, 20)
            .padding(.bottom, 20)
        }
        .brivioBackground()
        .navigationTitle("Riwayat")
        .navigationBarTitleDisplayMode(.inline)
    }
}

private struct HistoryCard: View {
    var summary: SessionSummary
    var emoji: String

    var body: some View {
        let s = summary.session
        HStack(spacing: 12) {
            EmojiBadge(emoji: emoji, key: s.activityId ?? 0, size: 46)
            VStack(alignment: .leading, spacing: 2) {
                HStack(spacing: 8) {
                    Text(s.label).font(.headline).lineLimit(1)
                    if s.status == .awaitingUsage {
                        Pill(text: "Review", color: BC.tertiary, container: BC.tertiaryContainer)
                    } else if !s.usageConfirmed {
                        Pill(text: "Dilewati", color: BC.onSurfaceVariant, container: BC.surfaceVariant)
                    }
                }
                Text(BrivioDate.format(s.departedAt ?? s.startedAt, "EEE d MMM yyyy HH:mm"))
                    .font(.caption2)
                    .foregroundStyle(BC.onSurfaceVariant)
                FlowLayout(spacing: 6) {
                    Fact(emoji: "✅", value: "\(summary.carried)/\(summary.planned) dibawa")
                    if let used = summary.used { Fact(emoji: "🎒", value: "\(used) dipakai") }
                    if summary.forgotten > 0 { Fact(emoji: "😬", value: "\(summary.forgotten) lupa") }
                    if let r = s.rating { Fact(emoji: "⭐", value: "\(r)/5") }
                    if s.note != nil { Fact(emoji: "💬", value: "catatan") }
                }
                .padding(.top, 6)
            }
            .frame(maxWidth: .infinity, alignment: .leading)
            MiniReadiness(value: summary.readiness ?? 0)
        }
        .brivioCard(padding: 14)
        .contentShape(Rectangle())
    }
}

private struct Fact: View {
    var emoji: String
    var value: String

    var body: some View {
        Text("\(emoji) \(value)")
            .font(.caption2)
            .padding(.horizontal, 8)
            .padding(.vertical, 3)
            .background(BC.surfaceVariant.opacity(0.7), in: Capsule())
    }
}

/// Cincin kecil persentase kesiapan sesi.
private struct MiniReadiness: View {
    var value: Double

    var body: some View {
        RingStat(progress: value, center: "", label: "", color: value >= 0.999 ? BC.success : BC.primary, size: 44, stroke: 4)
            .overlay { Text(percent(value)).font(.caption2.weight(.semibold)) }
    }
}
