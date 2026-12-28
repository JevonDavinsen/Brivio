import SwiftUI

private struct ReviewItem: Identifiable, Hashable {
    var itemId: Int
    var name: String
    var id: Int { itemId }
}

/// Post-Activity Review: barang tidak terpakai, barang ketinggalan, nilai kesiapan, dan catatan.
/// Semuanya opsional; tombol Lewati tetap tersedia.
struct ReviewView: View {
    let sessionId: Int
    @EnvironmentObject private var store: BrivioStore
    @Environment(\.dismiss) private var dismiss

    @State private var loaded = false
    @State private var title = ""
    @State private var hasActivity = false
    @State private var items: [ReviewItem] = []
    @State private var notCarried: [ReviewItem] = []
    @State private var unused = Set<Int>()
    @State private var forgotten = Set<Int>()
    @State private var forgottenNew: [String] = []
    @State private var addToActivity = true
    @State private var rating: Int?
    @State private var note = ""
    @State private var newForgotten = ""

    var body: some View {
        ScrollView {
            VStack(alignment: .leading, spacing: 4) {
                summary
                unusedSection
                Divider().padding(.vertical, 8)
                forgottenSection
                Divider().padding(.vertical, 8)
                ratingSection
            }
            .padding(.horizontal, 20)
            .padding(.top, 4)
            .padding(.bottom, 20)
        }
        .scrollDismissesKeyboard(.interactively)
        .brivioBackground()
        .navigationTitle("Review: \(title)")
        .navigationBarTitleDisplayMode(.inline)
        .toolbar(.hidden, for: .tabBar)
        .safeAreaInset(edge: .bottom) {
            HStack(spacing: 12) {
                Button {
                    store.skipUsage(sessionId)
                    dismiss()
                } label: {
                    Text("Lewati").font(.headline).frame(maxWidth: .infinity, minHeight: 52)
                        .overlay(Capsule().strokeBorder(BC.outline, lineWidth: 1))
                }
                .buttonStyle(.plain)
                Button("Simpan", action: save).buttonStyle(PrimaryButtonStyle())
            }
            .padding(.horizontal, 20)
            .padding(.vertical, 14)
            .background(.bar)
            .overlay(alignment: .top) { Divider() }
        }
        .onAppear(perform: load)
    }

    private func load() {
        guard !loaded, let session = store.session(sessionId) else { return }
        loaded = true
        title = session.label
        hasActivity = session.activityId != nil
        let rows = store.sessionItems(sessionId)
        items = rows.filter(\.carried).map { ReviewItem(itemId: $0.itemId, name: store.itemName($0.itemId)) }
        notCarried = rows.filter { !$0.carried }.map { ReviewItem(itemId: $0.itemId, name: store.itemName($0.itemId)) }
    }

    private func save() {
        store.submitReview(
            sessionId,
            unused: unused,
            forgotten: forgotten,
            forgottenNewNames: forgottenNew,
            addForgottenToActivity: addToActivity,
            rating: rating,
            note: note
        )
        dismiss()
    }

    /// Tambah barang ketinggalan yang tidak ada di checklist.
    @discardableResult
    private func addForgotten(_ raw: String) -> Bool {
        let name = raw.trimmingCharacters(in: .whitespacesAndNewlines)
        if name.isEmpty || forgottenNew.contains(where: { $0.caseInsensitiveCompare(name) == .orderedSame }) { return false }
        // Kalau ternyata barangnya ada di checklist, tandai yang itu saja.
        if let existing = (notCarried + items).first(where: { $0.name.caseInsensitiveCompare(name) == .orderedSame }) {
            if notCarried.contains(existing) { forgotten.insert(existing.itemId) }
            return true
        }
        forgottenNew.append(name)
        return true
    }

    // MARK: - Bagian

    private var summary: some View {
        let planned = items.count + notCarried.count
        return HStack(spacing: 16) {
            RingStat(
                progress: planned == 0 ? 0 : Double(items.count) / Double(planned),
                center: "\(items.count)/\(planned)",
                label: "",
                color: BC.success,
                size: 64,
                stroke: 7
            )
            VStack(alignment: .leading, spacing: 2) {
                Text("Barang dibawa").font(.headline)
                Text("Isi seperlunya, semuanya opsional").font(.caption).foregroundStyle(BC.onSurfaceVariant)
            }
        }
        .brivioCard()
    }

    private var unusedSection: some View {
        VStack(alignment: .leading, spacing: 6) {
            ReviewSectionTitle(text: "🎒 Mana yang nggak kepakai?")
            Text("Kosongkan kalau semua terpakai").font(.footnote).foregroundStyle(BC.onSurfaceVariant)
            if items.isEmpty {
                Text("Tidak ada barang dibawa").foregroundStyle(BC.onSurfaceVariant)
            }
            ForEach(items) { item in
                let isUnused = unused.contains(item.itemId)
                Button {
                    if isUnused { unused.remove(item.itemId) } else { unused.insert(item.itemId) }
                } label: {
                    HStack(spacing: 14) {
                        RoundCheck(checked: isUnused, color: BC.tertiary)
                        VStack(alignment: .leading, spacing: 1) {
                            Text(item.name)
                            if isUnused {
                                Text("Tidak terpakai").font(.footnote).foregroundStyle(BC.tertiary)
                            }
                        }
                        Spacer()
                    }
                    .padding(.horizontal, 14)
                    .padding(.vertical, 12)
                    .background(isUnused ? BC.tertiaryContainer : BC.card, in: RoundedRectangle(cornerRadius: 14, style: .continuous))
                    .contentShape(Rectangle())
                }
                .buttonStyle(.plain)
                .accessibilityAddTraits(isUnused ? .isSelected : [])
            }
        }
    }

    private var forgottenSection: some View {
        VStack(alignment: .leading, spacing: 8) {
            ReviewSectionTitle(text: "😬 Ada yang ketinggalan?")
            if !notCarried.isEmpty {
                Text("Dari checklist yang nggak dibawa:").font(.footnote).foregroundStyle(BC.onSurfaceVariant)
                FlowLayout(spacing: 8) {
                    ForEach(notCarried) { nc in
                        SelectChip(text: nc.name, selected: forgotten.contains(nc.itemId), color: BC.danger) {
                            if forgotten.contains(nc.itemId) { forgotten.remove(nc.itemId) } else { forgotten.insert(nc.itemId) }
                        }
                    }
                }
            }
            Text("Atau barang lain:").font(.footnote).foregroundStyle(BC.onSurfaceVariant).padding(.top, 4)
            HStack {
                BrivioField(placeholder: "mis. Payung", text: $newForgotten)
                    .submitLabel(.done)
                    .onSubmit { if addForgotten(newForgotten) { newForgotten = "" } }
                Button {
                    if addForgotten(newForgotten) { newForgotten = "" }
                } label: {
                    Image(systemName: "plus.circle.fill").font(.title2)
                }
                .accessibilityLabel("Tambah barang ketinggalan")
            }
            let query = newForgotten.trimmingCharacters(in: .whitespaces)
            if !query.isEmpty {
                let taken = Set((forgottenNew + items.map(\.name)).map { $0.lowercased() })
                ForEach(store.catalogNames.filter { $0.localizedCaseInsensitiveContains(query) && !taken.contains($0.lowercased()) }.prefix(4), id: \.self) { m in
                    Button("+ \(m)") { if addForgotten(m) { newForgotten = "" } }
                }
            }
            if !forgottenNew.isEmpty {
                FlowLayout(spacing: 8) {
                    ForEach(forgottenNew, id: \.self) { n in
                        SelectChip(text: "\(n)  ✕", selected: true, color: BC.danger) {
                            forgottenNew.removeAll { $0 == n }
                        }
                    }
                }
            }
            if hasActivity && (!forgotten.isEmpty || !forgottenNew.isEmpty) {
                Toggle("Masukkan ke daftar \(title)", isOn: $addToActivity)
                    .font(.subheadline)
                    .tint(BC.primary)
            }
        }
    }

    private var ratingSection: some View {
        VStack(alignment: .leading, spacing: 6) {
            ReviewSectionTitle(text: "⭐ Seberapa siap tadi?")
            HStack(spacing: 4) {
                ForEach(1...5, id: \.self) { v in
                    let on = (rating ?? 0) >= v
                    Button {
                        rating = rating == v ? nil : v
                    } label: {
                        Image(systemName: on ? "star.fill" : "star")
                            .font(.title2)
                            .foregroundStyle(on ? BC.primary : BC.outline)
                            .frame(width: 44, height: 44)
                    }
                    .accessibilityLabel("Nilai \(v)")
                }
            }
            Text(ratingLabel).font(.footnote).foregroundStyle(BC.onSurfaceVariant)
            BrivioField(placeholder: "Catatan (opsional)", text: $note, axis: .vertical)
                .lineLimit(2...5)
                .padding(.top, 12)
        }
    }

    private var ratingLabel: String {
        switch rating {
        case 1: return "Banyak yang kurang"
        case 2: return "Kurang siap"
        case 3: return "Cukup"
        case 4: return "Siap"
        case 5: return "Sangat siap"
        default: return "Ketuk bintang untuk menilai"
        }
    }
}

private struct ReviewSectionTitle: View {
    var text: String
    var body: some View {
        Text(text).font(.headline).padding(.top, 16).padding(.bottom, 2)
    }
}
