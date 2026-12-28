import SwiftUI

/// Personalized Data Analysis: pola pemakaian barang, kesiapan, dan barang yang sering ketinggalan.
struct AnalysisView: View {
    @EnvironmentObject private var store: BrivioStore
    @State private var selected: Int?

    var body: some View {
        let activities = store.activeActivities
        let valid = activities.contains(where: { $0.id == selected }) ? selected : nil
        let a = Insights.analyze(store.data, activityId: valid)
        let scope = valid == nil ? "Semua aktivitas · \(Thresholds.quickWindow) sesi terakhir" : "\(Thresholds.window) sesi terakhir"

        ScrollView {
            LazyVStack(alignment: .leading, spacing: 12) {
                LargeHeader(title: "Analisis")
                ScrollView(.horizontal, showsIndicators: false) {
                    HStack(spacing: 8) {
                        SelectChip(text: "Semua", selected: valid == nil) { selected = nil }
                        ForEach(activities) { act in
                            SelectChip(text: "\(act.emoji) \(act.name)", selected: valid == act.id) { selected = act.id }
                        }
                    }
                }
                if a.sessionCount == 0 {
                    VStack(spacing: 6) {
                        Text("📊").font(.system(size: 48))
                        Text("Belum ada data").font(.headline)
                        Text("Selesaikan satu checklist dulu, ya").font(.subheadline).foregroundStyle(BC.onSurfaceVariant)
                    }
                    .frame(maxWidth: .infinity)
                    .padding(.top, 48)
                } else {
                    SummaryCard(a: a, scope: scope)
                    if a.readinessTrend.count >= 2 { TrendCard(values: a.readinessTrend) }
                    ItemsCard(items: a.items)
                    if !a.mostForgotten.isEmpty { ForgottenCard(list: a.mostForgotten) }
                }
            }
            .padding(.horizontal, 20)
            .padding(.bottom, 24)
        }
        .brivioBackground()
        .navigationTitle("Analisis")
        .navigationBarTitleDisplayMode(.inline)
    }
}

private struct SectionCard<Content: View>: View {
    var title: String
    var emoji: String
    var hint: String? = nil
    @ViewBuilder var content: Content

    var body: some View {
        VStack(alignment: .leading, spacing: 0) {
            HStack(spacing: 8) {
                Text(emoji).font(.system(size: 18))
                Text(title).font(.headline)
            }
            if let hint {
                Text(hint).font(.caption2).foregroundStyle(BC.onSurfaceVariant).padding(.top, 2)
            }
            content.padding(.top, 14)
        }
        .brivioCard(padding: 18)
    }
}

private struct SummaryCard: View {
    var a: Analysis
    var scope: String

    var body: some View {
        SectionCard(title: "Ringkasan", emoji: "📊", hint: scope) {
            VStack(alignment: .leading, spacing: 14) {
                HStack {
                    RingStat(progress: a.avgReadiness, center: a.avgReadiness.map(percent) ?? "–", label: "Kesiapan", color: BC.success)
                    Spacer()
                    RingStat(progress: a.usageRate, center: a.usageRate.map(percent) ?? "–", label: "Terpakai", color: BC.secondary)
                    Spacer()
                    RingStat(progress: a.avgRating.map { $0 / 5 }, center: a.avgRating.map { decimal($0, digits: 1) } ?? "–", label: "Nilai ★", color: BC.warning)
                }
                FlowLayout(spacing: 8) {
                    Pill(text: "\(a.sessionCount) sesi")
                    Pill(text: "\(a.confirmedCount) direview")
                    if a.forgottenTotal > 0 {
                        Pill(text: "\(a.forgottenTotal) ketinggalan", color: BC.danger, container: BC.danger.opacity(0.12))
                    }
                }
            }
        }
    }
}

private struct TrendCard: View {
    var values: [Double]

    var body: some View {
        SectionCard(title: "Tren kesiapan", emoji: "📈", hint: "Per sesi, lama → baru") {
            VStack(alignment: .leading, spacing: 10) {
                ColumnChart(values: values, color: BC.primary, highlight: BC.success)
                HStack(spacing: 8) {
                    Pill(text: "Terakhir \(percent(values.last ?? 0))")
                    Pill(text: "Rata-rata \(percent(values.reduce(0, +) / Double(max(values.count, 1))))",
                         color: BC.onSurfaceVariant, container: BC.surfaceVariant)
                }
            }
        }
    }
}

private func groupColor(_ g: FreqGroup) -> Color {
    switch g {
    case .sering: return BC.primary
    case .kadang: return BC.secondary
    case .jarang: return BC.outline
    }
}

private struct ItemsCard: View {
    var items: [ItemPattern]

    var body: some View {
        SectionCard(title: "Seberapa sering dipakai", emoji: "🎒") {
            VStack(alignment: .leading, spacing: 0) {
                Legend(items: [("Sering", groupColor(.sering)), ("Kadang", groupColor(.kadang)), ("Jarang", groupColor(.jarang))])
                    .padding(.bottom, 6)
                if items.isEmpty {
                    Text("Belum ada data barang").font(.subheadline).foregroundStyle(BC.onSurfaceVariant)
                }
                ForEach(items) { p in
                    BarRow(label: p.suggestRemove ? "🗑️ \(p.name)" : p.name, fraction: p.f, value: percent(p.f), color: groupColor(p.group))
                }
                if items.contains(where: \.suggestRemove) {
                    Text("🗑️ sering dibawa tapi jarang dipakai")
                        .font(.caption2)
                        .foregroundStyle(BC.onSurfaceVariant)
                        .padding(.top, 6)
                }
            }
        }
    }
}

private struct ForgottenCard: View {
    var list: [NamedCount]

    var body: some View {
        let maxCount = max(list.map(\.count).max() ?? 1, 1)
        SectionCard(title: "Sering ketinggalan", emoji: "😬") {
            VStack(spacing: 0) {
                ForEach(list, id: \.self) { e in
                    BarRow(label: e.name, fraction: Double(e.count) / Double(maxCount), value: "\(e.count)×", color: BC.danger)
                }
            }
        }
    }
}
