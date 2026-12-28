import SwiftUI

struct ChecklistView: View {
    let sessionId: Int
    @EnvironmentObject private var store: BrivioStore
    @Environment(\.dismiss) private var dismiss
    @StateObject private var model: ChecklistModel

    @State private var showAdd = false
    @State private var confirmDepart = false
    @State private var confirmCancel = false
    @State private var askSaveQuick = false

    init(sessionId: Int) {
        self.sessionId = sessionId
        _model = StateObject(wrappedValue: ChecklistModel(sessionId: sessionId))
    }

    var body: some View {
        Group {
            if model.loading {
                ProgressView().frame(maxWidth: .infinity, maxHeight: .infinity)
            } else {
                list
            }
        }
        .brivioBackground()
        .navigationTitle("\(model.emoji) \(model.title)")
        .navigationBarTitleDisplayMode(.inline)
        .toolbar(.hidden, for: .tabBar)
        .toolbar {
            if !model.readOnly && !model.loading {
                ToolbarItem(placement: .topBarTrailing) {
                    Button("Batalkan") { confirmCancel = true }
                }
            }
        }
        .safeAreaInset(edge: .bottom) {
            if !model.readOnly && !model.loading {
                ReadinessBar(checked: model.checkedCount, total: model.total) {
                    if model.checkedCount < model.total { confirmDepart = true } else { depart() }
                }
            }
        }
        .task { model.start(store) }
        .sheet(isPresented: $showAdd) {
            AddItemSheet(
                catalog: model.catalog,
                existing: Set(model.rows.map { $0.name.lowercased() }),
                canSaveToActivity: model.canSaveToActivity
            ) { name, save in
                model.addManual(name, saveToActivity: save)
            }
        }
        .sheet(isPresented: $askSaveQuick, onDismiss: { dismiss() }) {
            SaveQuickSheet(defaultName: model.title == "Aktivitas mendadak" ? "" : model.title) { name, emoji in
                model.saveQuickAsActivity(name: name, emoji: emoji)
            }
        }
        .alert("Masih ada yang belum dicentang", isPresented: $confirmDepart) {
            Button("Cek lagi", role: .cancel) {}
            Button("Berangkat") { depart() }
        } message: {
            Text("\(model.total - model.checkedCount) barang belum dicentang. Tetap berangkat?")
        }
        .alert("Batalkan checklist?", isPresented: $confirmCancel) {
            Button("Lanjut isi", role: .cancel) {}
            Button("Batalkan", role: .destructive) {
                model.cancel()
                dismiss()
            }
        } message: {
            Text("Sesi yang dibatalkan tidak dihitung ke riwayat.")
        }
    }

    private func depart() {
        model.depart()
        if model.isQuick { askSaveQuick = true } else { dismiss() }
    }

    private var list: some View {
        ScrollView {
            LazyVStack(alignment: .leading, spacing: 6) {
                PersonalizationInfo(model: model)
                    .padding(.top, 4)
                    .padding(.bottom, 6)

                if !model.readOnly, let r = model.remove {
                    SuggestionCard(
                        emoji: "🗑️",
                        title: "\(r.itemName) jarang dipakai",
                        detail: "Dipakai \(r.usedCount) dari \(r.carriedCount)× dibawa",
                        acceptLabel: "Hapus",
                        dismissLabel: "Tetap simpan",
                        container: BC.tertiaryContainer,
                        onAccept: { model.acceptRemove() },
                        onDismiss: { model.dismissRemove() }
                    )
                }
                if !model.readOnly, let w = model.weekday {
                    SuggestionCard(
                        emoji: "📅",
                        title: "Tiap \(w.dayName) kamu bawa \(w.itemName)",
                        detail: "Dipakai \(w.usedDays) dari \(w.days) \(w.dayName) terakhir · bawa juga?",
                        acceptLabel: "Tambah",
                        dismissLabel: "Abaikan",
                        container: BC.secondaryContainer,
                        onAccept: { model.acceptWeekday() },
                        onDismiss: { model.dismissWeekday() }
                    )
                }
                if !model.readOnly, let a = model.apriori {
                    SuggestionCard(
                        emoji: "💡",
                        title: "Bawa \(a.itemName) juga?",
                        detail: "Biasanya ikut \(a.becauseNames.joined(separator: " + ")) · \(Int(a.confidence * 100))%",
                        acceptLabel: "Tambah",
                        dismissLabel: "Abaikan",
                        container: BC.secondaryContainer,
                        onAccept: { model.acceptApriori() },
                        onDismiss: { model.dismissApriori() }
                    )
                }
                if model.isQuick && !model.readOnly && !model.quickSuggestions.isEmpty {
                    QuickSuggestionsView(suggestions: model.quickSuggestions, onAccept: { model.acceptQuick($0) })
                }

                ForEach(Array(model.rows.enumerated()), id: \.element.id) { index, row in
                    if model.personalized, let group = row.score?.group,
                       index == 0 || model.rows[index - 1].score?.group != group {
                        GroupHeader(group: group)
                    }
                    ChecklistRowView(row: row, enabled: !model.readOnly) { model.toggle(row.itemId, $0) }
                        .contextMenu {
                            if !model.readOnly {
                                Button(role: .destructive) { model.removeRow(row.itemId) } label: {
                                    Label("Hapus dari checklist ini", systemImage: "trash")
                                }
                            }
                        }
                }

                if !model.readOnly {
                    Button { showAdd = true } label: {
                        Label("Tambah barang", systemImage: "plus")
                            .font(.body.weight(.semibold))
                    }
                    .padding(.top, 8)
                } else {
                    Pill(text: "✅ Checklist selesai", color: BC.success, container: BC.success.opacity(0.12))
                        .padding(.top, 12)
                }
            }
            .padding(.horizontal, 20)
            .padding(.bottom, 24)
        }
    }
}

private struct PersonalizationInfo: View {
    @ObservedObject var model: ChecklistModel

    var body: some View {
        Pill(text: text)
    }

    private var text: String {
        if model.isQuick && !model.personalized { return "⚡ Tambah barang yang mau dibawa" }
        if model.isQuick { return "⚡ Saran dari semua aktivitasmu" }
        if !model.personalized { return "🌱 \(Thresholds.freqMinSessions - model.historySize)× pakai lagi, urutan barang ikut kebiasaanmu" }
        if !model.aprioriActive { return "📋 Urutan ikut kebiasaanmu · saran muncul \(Thresholds.aprioriMinSessions - model.historySize)× lagi" }
        return "💡 Urutan & saran dari \(model.historySize)× terakhir kamu pakai"
    }
}

private struct GroupHeader: View {
    var group: FreqGroup

    var body: some View {
        Text(label)
            .font(.subheadline.weight(.semibold))
            .foregroundStyle(BC.primary)
            .padding(.top, 12)
            .padding(.bottom, 2)
    }

    private var label: String {
        switch group {
        case .sering: return "Sering dibawa"
        case .kadang: return "Kadang dibawa"
        case .jarang: return "Lainnya"
        }
    }
}

private struct ChecklistRowView: View {
    var row: ChecklistRow
    var enabled: Bool
    var onToggle: (Bool) -> Void

    var body: some View {
        Button { onToggle(!row.carried) } label: {
            HStack(spacing: 14) {
                RoundCheck(checked: row.carried)
                Text(row.name)
                    .strikethrough(row.carried)
                    .foregroundStyle(row.carried ? BC.onSurfaceVariant : .primary)
                    .frame(maxWidth: .infinity, alignment: .leading)
                if let s = row.score, s.sessions > 0 {
                    Text("\(s.usedCount)/\(s.sessions)")
                        .font(.caption.weight(.medium))
                        .foregroundStyle(BC.onSurfaceVariant)
                }
            }
            .padding(.horizontal, 14)
            .padding(.vertical, 12)
            .background(row.carried ? BC.primaryContainer : BC.card, in: RoundedRectangle(cornerRadius: 14, style: .continuous))
            .contentShape(Rectangle())
        }
        .buttonStyle(.plain)
        .disabled(!enabled)
        .accessibilityAddTraits(row.carried ? .isSelected : [])
        .sensoryFeedback(.selection, trigger: row.carried)
    }
}

private struct SuggestionCard: View {
    var emoji: String
    var title: String
    var detail: String
    var acceptLabel: String
    var dismissLabel: String
    var container: Color
    var onAccept: () -> Void
    var onDismiss: () -> Void

    var body: some View {
        HStack(spacing: 12) {
            EmojiBadge(emoji: emoji, key: 0, size: 40, background: BC.card)
            VStack(alignment: .leading, spacing: 2) {
                Text(title).font(.subheadline.weight(.semibold))
                Text(detail).font(.caption).foregroundStyle(BC.onSurfaceVariant).lineLimit(1)
            }
            .frame(maxWidth: .infinity, alignment: .leading)
            Button(acceptLabel, action: onAccept)
                .font(.subheadline.weight(.semibold))
                .buttonStyle(.borderedProminent)
                .buttonBorderShape(.capsule)
                .tint(BC.primary)
            Button(action: onDismiss) {
                Image(systemName: "xmark").foregroundStyle(BC.onSurfaceVariant)
            }
            .accessibilityLabel(dismissLabel)
            .padding(.leading, 2)
        }
        .padding(.leading, 14)
        .padding(.trailing, 10)
        .padding(.vertical, 12)
        .background(container, in: RoundedRectangle(cornerRadius: 18, style: .continuous))
        .padding(.vertical, 4)
    }
}

private struct QuickSuggestionsView: View {
    var suggestions: [QuickSuggestion]
    var onAccept: (Int) -> Void

    var body: some View {
        VStack(alignment: .leading, spacing: 8) {
            Text("Saran barang").font(.subheadline.weight(.semibold)).foregroundStyle(BC.primary)
            FlowLayout(spacing: 8) {
                ForEach(suggestions) { s in
                    Button { onAccept(s.itemId) } label: {
                        Label(s.name, systemImage: "plus")
                            .font(.subheadline)
                            .padding(.horizontal, 12)
                            .padding(.vertical, 8)
                            .background(BC.card, in: Capsule())
                            .overlay(Capsule().strokeBorder(BC.outline, lineWidth: 1))
                    }
                    .buttonStyle(.plain)
                }
            }
            Divider().padding(.top, 4)
        }
        .padding(.vertical, 4)
    }
}

private struct ReadinessBar: View {
    var checked: Int
    var total: Int
    var onDepart: () -> Void

    var body: some View {
        let ready = total > 0 && checked == total
        let accent = ready ? BC.success : BC.primary
        let progress = total == 0 ? 0 : Double(checked) / Double(total)
        VStack(spacing: 10) {
            HStack {
                Text(ready ? "Siap berangkat! 🎉" : "Kesiapan \(checked)/\(total)").font(.headline)
                Spacer()
                Text("\(Int(progress * 100))%").font(.headline).foregroundStyle(accent)
            }
            ProgressView(value: progress)
                .tint(accent)
                .scaleEffect(x: 1, y: 2, anchor: .center)
                .animation(.easeOut, value: progress)
            Button("Berangkat", action: onDepart)
                .buttonStyle(PrimaryButtonStyle(color: accent))
                .disabled(total == 0)
        }
        .padding(.horizontal, 20)
        .padding(.vertical, 14)
        .background(.bar)
        .overlay(alignment: .top) { Divider() }
    }
}

/// Lembar "Tambah barang" dengan saran nama dari katalog.
struct AddItemSheet: View {
    var catalog: [String]
    var existing: Set<String>
    var canSaveToActivity: Bool
    var onAdd: (String, Bool) -> Void

    @Environment(\.dismiss) private var dismiss
    @State private var name = ""
    @State private var save = true
    @FocusState private var focused: Bool

    private var matches: [String] {
        let q = name.trimmingCharacters(in: .whitespaces)
        if q.isEmpty { return [] }
        return Array(catalog.filter { $0.localizedCaseInsensitiveContains(q) && !existing.contains($0.lowercased()) }.prefix(5))
    }

    var body: some View {
        NavigationStack {
            Form {
                Section {
                    TextField("Nama barang", text: $name)
                        .focused($focused)
                        .submitLabel(.done)
                        .onSubmit(add)
                    ForEach(matches, id: \.self) { m in
                        Button(m) { name = m }
                    }
                }
                if canSaveToActivity {
                    Section {
                        Toggle("Simpan juga ke daftar aktivitas", isOn: $save)
                    }
                }
            }
            .navigationTitle("Tambah barang")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .cancellationAction) { Button("Batal") { dismiss() } }
                ToolbarItem(placement: .confirmationAction) {
                    Button("Tambah", action: add)
                        .disabled(name.trimmingCharacters(in: .whitespaces).isEmpty)
                }
            }
            .onAppear { focused = true }
        }
        .presentationDetents([.medium, .large])
    }

    private func add() {
        guard !name.trimmingCharacters(in: .whitespaces).isEmpty else { return }
        onAdd(name, canSaveToActivity && save)
        dismiss()
    }
}

/// Setelah Quick Checklist: tawarkan simpan sebagai aktivitas.
private struct SaveQuickSheet: View {
    var defaultName: String
    var onSave: (String, String) -> Void

    @Environment(\.dismiss) private var dismiss
    @State private var name = ""
    @State private var emoji = emojiChoices[0]

    var body: some View {
        NavigationStack {
            Form {
                Section {
                    Text("Kalau kegiatan ini bakal terulang, simpan supaya lain kali tinggal tekan.")
                        .font(.subheadline)
                        .foregroundStyle(BC.onSurfaceVariant)
                    TextField("Nama aktivitas", text: $name)
                }
                Section("Ikon") {
                    EmojiPicker(selected: $emoji).padding(.vertical, 4)
                }
            }
            .navigationTitle("Simpan sebagai aktivitas?")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .cancellationAction) { Button("Tidak") { dismiss() } }
                ToolbarItem(placement: .confirmationAction) {
                    Button("Simpan") {
                        onSave(name, emoji)
                        dismiss()
                    }
                    .disabled(name.trimmingCharacters(in: .whitespaces).isEmpty)
                }
            }
            .onAppear { name = defaultName }
        }
        .interactiveDismissDisabled()
    }
}
