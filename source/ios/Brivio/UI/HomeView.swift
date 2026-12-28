import SwiftUI

struct HomeView: View {
    var open: (Route) -> Void
    @EnvironmentObject private var store: BrivioStore
    @State private var showQuick = false
    @State private var quickLabel = ""

    var body: some View {
        let dashboard = Insights.dashboard(store.data)
        let awaiting = store.awaitingUsage
        ScrollView {
            LazyVStack(spacing: 12) {
                HomeHeader()
                DashboardHeader(d: dashboard)
                if let insight = dashboard.insight { InsightCard(text: insight) }
                ForEach(dashboard.inProgress, id: \.session.id) { p in
                    InProgressCard(p: p) { open(.checklist(p.session.id)) }
                }
                ForEach(awaiting) { s in
                    UsageReminderCard(label: s.label,
                                      onConfirm: { open(.review(s.id)) },
                                      onSkip: { store.skipUsage(s.id) })
                }
                QuickChecklistCard { showQuick = true }
                SectionTitle(text: "Aktivitas kamu")
                if store.activeActivities.isEmpty {
                    Text("Belum ada aktivitas. Tekan tombol + Aktivitas untuk membuat.")
                        .font(.subheadline)
                        .foregroundStyle(BC.onSurfaceVariant)
                        .frame(maxWidth: .infinity, alignment: .leading)
                }
                ForEach(store.activeActivities) { a in
                    ActivityCardView(
                        activity: a,
                        itemCount: store.itemCount(a.id),
                        sessionCount: store.sessionCount(a.id),
                        onStart: { open(.checklist(store.startSession(a.id))) },
                        onEdit: { open(.edit(a.id)) }
                    )
                }
            }
            .padding(.horizontal, 20)
            .padding(.top, 8)
            .padding(.bottom, 96)
            .animation(.default, value: awaiting.map(\.id))
        }
        .brivioBackground()
        .toolbar(.hidden, for: .navigationBar)
        .overlay(alignment: .bottomTrailing) {
            Button { open(.edit(nil)) } label: {
                Label("Aktivitas", systemImage: "plus")
                    .font(.headline)
                    .foregroundStyle(.white)
                    .padding(.horizontal, 20)
                    .padding(.vertical, 14)
                    .background(BC.primary, in: Capsule())
                    .shadow(color: BC.primary.opacity(0.35), radius: 10, y: 4)
            }
            .padding(20)
        }
        .alert("Quick Checklist", isPresented: $showQuick) {
            TextField("mis. Kondangan", text: $quickLabel)
            Button("Batal", role: .cancel) { quickLabel = "" }
            Button("Mulai") {
                let id = store.startQuickSession(quickLabel)
                quickLabel = ""
                open(.checklist(id))
            }
        } message: {
            Text("Mau ke mana? (boleh dikosongkan)")
        }
    }
}

/// Header Beranda: logo + nama aplikasi + sapaan, dan tanggal bergaya ikon kalender.
private struct HomeHeader: View {
    var body: some View {
        let now = Date()
        HStack(spacing: 12) {
            Text("🎒")
                .font(.system(size: 24))
                .frame(width: 48, height: 48)
                .background(BC.heroGradient, in: RoundedRectangle(cornerRadius: 15, style: .continuous))
            VStack(alignment: .leading, spacing: 0) {
                Text("Brivio")
                    .font(.title.weight(.heavy))
                    .kerning(-0.6)
                    .foregroundStyle(BC.heroGradient)
                Text(greeting(now))
                    .font(.subheadline)
                    .foregroundStyle(BC.onSurfaceVariant)
                    .lineLimit(1)
            }
            Spacer()
            // Tanggal ala ikon Kalender
            VStack(spacing: 0) {
                Text(BrivioDate.format(now, "EEE").uppercased().prefix(3))
                    .font(.caption2.bold())
                    .foregroundStyle(.white)
                    .frame(maxWidth: .infinity)
                    .padding(.vertical, 2)
                    .background(BC.secondary)
                Text(BrivioDate.format(now, "d"))
                    .font(.title2.weight(.heavy))
                    .padding(.top, 2)
                Text(BrivioDate.format(now, "MMM").uppercased().prefix(3))
                    .font(.caption2)
                    .foregroundStyle(BC.onSurfaceVariant)
                    .padding(.bottom, 4)
            }
            .frame(width: 52)
            .background(BC.card)
            .clipShape(RoundedRectangle(cornerRadius: 14, style: .continuous))
        }
        .padding(.top, 12)
        .padding(.bottom, 4)
    }

    private func greeting(_ date: Date) -> String {
        switch Calendar.current.component(.hour, from: date) {
        case 4...10: return "Selamat pagi ☀️"
        case 11...14: return "Selamat siang 🌤️"
        case 15...17: return "Selamat sore 🌇"
        default: return "Selamat malam 🌙"
        }
    }
}

private struct DashboardHeader: View {
    var d: DashboardStats

    var body: some View {
        HStack(spacing: 10) {
            StatTile(label: "Minggu ini", value: "\(d.sessionsThisWeek)", caption: "sesi · \(d.sessionsTotal) total", accent: BC.primary)
            StatTile(label: "Kesiapan", value: d.avgReadiness.map(percent) ?? "–", caption: "10 sesi terakhir", accent: BC.success)
            StatTile(label: "Terpakai", value: d.usageRate.map(percent) ?? "–", caption: "dari yg dibawa", accent: BC.secondary)
        }
        .fixedSize(horizontal: false, vertical: true)
    }
}

private struct StatTile: View {
    var label: String
    var value: String
    var caption: String
    var accent: Color

    var body: some View {
        VStack(alignment: .leading, spacing: 2) {
            Text(label).font(.caption.weight(.medium)).foregroundStyle(BC.onSurfaceVariant).lineLimit(1)
            Text(value).font(.title.weight(.semibold)).foregroundStyle(accent).minimumScaleFactor(0.7).lineLimit(1)
            Text(caption).font(.caption2).foregroundStyle(BC.onSurfaceVariant).lineLimit(1).minimumScaleFactor(0.8)
        }
        .frame(maxHeight: .infinity, alignment: .topLeading)
        .brivioCard(padding: 14)
    }
}

private struct InsightCard: View {
    var text: String

    var body: some View {
        HStack(spacing: 12) {
            EmojiBadge(emoji: "💡", key: 3, size: 40)
            VStack(alignment: .leading, spacing: 2) {
                Text("Insight").font(.caption.weight(.semibold)).foregroundStyle(BC.warning)
                Text(text).font(.subheadline)
            }
        }
        .brivioCard()
    }
}

private struct InProgressCard: View {
    var p: SessionSummary
    var onContinue: () -> Void

    var body: some View {
        Button(action: onContinue) {
            VStack(alignment: .leading, spacing: 12) {
                HStack {
                    VStack(alignment: .leading, spacing: 2) {
                        Text("Checklist belum selesai").font(.caption.weight(.semibold)).foregroundStyle(BC.primary)
                        Text(p.session.label).font(.headline)
                        Text("\(p.carried) dari \(p.planned) barang siap").font(.footnote)
                    }
                    Spacer()
                    Text("Lanjutkan")
                        .font(.subheadline.weight(.semibold))
                        .foregroundStyle(BC.primary)
                        .padding(.horizontal, 14)
                        .padding(.vertical, 8)
                        .background(BC.primaryContainer, in: Capsule())
                }
                ProgressView(value: p.readiness ?? 0).tint(BC.primary)
            }
            .brivioCard()
        }
        .buttonStyle(.plain)
    }
}

private struct UsageReminderCard: View {
    var label: String
    var onConfirm: () -> Void
    var onSkip: () -> Void

    var body: some View {
        VStack(alignment: .leading, spacing: 4) {
            Text("\(label) sudah selesai? 🏁").font(.headline)
            Text("Tandai barang yang dibawa tapi tidak terpakai, biar daftarmu makin pas.").font(.subheadline)
            HStack {
                Spacer()
                Button("Lewati", action: onSkip)
                Button("Tandai", action: onConfirm)
                    .buttonStyle(.borderedProminent)
                    .buttonBorderShape(.capsule)
                    .tint(BC.primary)
            }
            .padding(.top, 8)
        }
        .padding(16)
        .frame(maxWidth: .infinity, alignment: .leading)
        .background(BC.tertiaryContainer, in: RoundedRectangle(cornerRadius: 20, style: .continuous))
    }
}

private struct QuickChecklistCard: View {
    var onTap: () -> Void

    var body: some View {
        Button(action: onTap) {
            HStack(spacing: 14) {
                EmojiBadge(emoji: "⚡", key: 0, size: 48, background: .white.opacity(0.22))
                VStack(alignment: .leading, spacing: 2) {
                    Text("Quick Checklist").font(.headline).foregroundStyle(.white)
                    Text("Buat kegiatan dadakan, tanpa ribet").font(.footnote).foregroundStyle(.white.opacity(0.85))
                }
                Spacer()
                Image(systemName: "chevron.right").foregroundStyle(.white)
            }
            .padding(18)
            .background(BC.heroGradient, in: RoundedRectangle(cornerRadius: 22, style: .continuous))
        }
        .buttonStyle(.plain)
    }
}

private struct ActivityCardView: View {
    var activity: Activity
    var itemCount: Int
    var sessionCount: Int
    var onStart: () -> Void
    var onEdit: () -> Void

    var body: some View {
        VStack(spacing: 12) {
            HStack(spacing: 14) {
                EmojiBadge(emoji: activity.emoji, key: activity.id)
                VStack(alignment: .leading, spacing: 2) {
                    Text(activity.name).font(.headline)
                    Text("\(itemCount) barang · \(sessionCount)× dipakai")
                        .font(.footnote)
                        .foregroundStyle(BC.onSurfaceVariant)
                }
                .frame(maxWidth: .infinity, alignment: .leading)
                Button(action: onEdit) {
                    Image(systemName: "pencil").foregroundStyle(BC.onSurfaceVariant).frame(width: 40, height: 40)
                }
                .accessibilityLabel("Ubah \(activity.name)")
                Button(action: onStart) {
                    Image(systemName: "play.fill")
                        .foregroundStyle(.white)
                        .frame(width: 40, height: 40)
                        .background(BC.primary, in: Circle())
                }
                .accessibilityLabel("Mulai \(activity.name)")
            }
            .buttonStyle(.plain)
            LearningStrip(sessions: sessionCount)
        }
        .brivioCard(padding: 14)
        .contentShape(Rectangle())
        .onTapGesture(perform: onStart)
    }
}

/// Menjelaskan sejauh mana Brivio sudah "hafal" aktivitas ini.
private struct LearningStrip: View {
    var sessions: Int

    var body: some View {
        let need = Thresholds.aprioriMinSessions
        let done = sessions >= need
        let color = done ? BC.success : BC.primary
        HStack(spacing: 10) {
            if !done {
                HStack(spacing: 3) {
                    ForEach(0..<need, id: \.self) { i in
                        RoundedRectangle(cornerRadius: 3)
                            .fill(i < sessions ? color : color.opacity(0.22))
                            .frame(width: 10, height: 14)
                    }
                }
            }
            Text(label)
                .font(.caption.weight(.semibold))
                .foregroundStyle(color)
                .lineLimit(1)
            Spacer(minLength: 0)
        }
        .padding(.horizontal, 12)
        .padding(.vertical, 10)
        .background(color.opacity(0.10), in: RoundedRectangle(cornerRadius: 12, style: .continuous))
    }

    private var label: String {
        if sessions < Thresholds.freqMinSessions {
            return "Pakai \(Thresholds.freqMinSessions - sessions)× lagi biar Brivio hafal"
        }
        if sessions < Thresholds.aprioriMinSessions {
            return "Urutan hafal ✓ · saran \(Thresholds.aprioriMinSessions - sessions)× lagi"
        }
        return "✨ Brivio sudah hafal kebiasaanmu di sini"
    }
}
