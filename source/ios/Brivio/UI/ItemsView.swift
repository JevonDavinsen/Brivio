import SwiftUI

/// Kelola Barang: katalog semua barang, aktivitas yang memakainya, dan statistik pemakaiannya.
struct ItemsView: View {
    @EnvironmentObject private var store: BrivioStore
    @State private var query = ""
    @State private var editing: EditTarget?

    private enum EditTarget: Identifiable {
        case new
        case item(ItemStat)
        var id: Int {
            switch self {
            case .new: return -1
            case .item(let s): return s.itemId
            }
        }
    }

    var body: some View {
        let stats = Insights.itemStats(store.data)
        let activityEmoji = Dictionary(uniqueKeysWithValues: store.activeActivities.map { ($0.id, $0.emoji) })
        let q = query.trimmingCharacters(in: .whitespaces)
        let shown = stats.filter { q.isEmpty || $0.name.localizedCaseInsensitiveContains(q) }

        ScrollView {
            LazyVStack(alignment: .leading, spacing: 8) {
                LargeHeader(title: "Barang")
                Text("\(stats.count) barang")
                    .font(.caption.weight(.medium))
                    .foregroundStyle(BC.onSurfaceVariant)
                    .padding(.leading, 4)
                if shown.isEmpty {
                    Text(q.isEmpty ? "Belum ada barang." : "Tidak ada barang bernama \"\(query)\".")
                        .foregroundStyle(BC.onSurfaceVariant)
                }
                ForEach(shown) { item in
                    Button { editing = .item(item) } label: {
                        ItemCard(item: item, emojis: item.activityIds.compactMap { activityEmoji[$0] })
                    }
                    .buttonStyle(.plain)
                }
            }
            .padding(.horizontal, 16)
            .padding(.bottom, 96)
        }
        .searchable(text: $query, prompt: "Cari barang")
        .brivioBackground()
        .navigationTitle("Barang")
        .navigationBarTitleDisplayMode(.inline)
        .overlay(alignment: .bottomTrailing) {
            Button { editing = .new } label: {
                Label("Barang", systemImage: "plus")
                    .font(.headline)
                    .foregroundStyle(.white)
                    .padding(.horizontal, 20)
                    .padding(.vertical, 14)
                    .background(BC.primary, in: Capsule())
                    .shadow(color: BC.primary.opacity(0.35), radius: 10, y: 4)
            }
            .padding(20)
        }
        .sheet(item: $editing) { target in
            switch target {
            case .new: ItemSheet(item: nil)
            case .item(let s): ItemSheet(item: s)
            }
        }
    }
}

private struct ItemCard: View {
    var item: ItemStat
    var emojis: [String]

    var body: some View {
        let rate: Double? = item.carried == 0 ? nil : Double(item.used) / Double(item.carried)
        HStack {
            VStack(alignment: .leading, spacing: 4) {
                Text(item.name).font(.headline)
                HStack(spacing: 8) {
                    Text(emojis.isEmpty ? "—" : emojis.joined(separator: " ")).font(.subheadline)
                    if item.forgotten > 0 {
                        Pill(text: "😬 \(item.forgotten)", color: BC.danger, container: BC.danger.opacity(0.12))
                    }
                }
            }
            Spacer()
            // Batang kecil: berapa persen barang ini dipakai setiap kali dibawa.
            if let rate {
                VStack(alignment: .trailing, spacing: 4) {
                    Text(percent(rate)).font(.headline).foregroundStyle(BC.primary)
                    GeometryReader { geo in
                        ZStack(alignment: .leading) {
                            Capsule().fill(BC.surfaceVariant)
                            Capsule().fill(BC.primary).frame(width: geo.size.width * min(max(rate, 0), 1))
                        }
                    }
                    .frame(height: 6)
                    Text("\(item.used)/\(item.carried) dipakai").font(.caption2).foregroundStyle(BC.onSurfaceVariant)
                }
                .frame(width: 80)
            } else {
                Pill(text: "Belum dibawa", color: BC.onSurfaceVariant, container: BC.surfaceVariant)
            }
        }
        .padding(.horizontal, 16)
        .padding(.vertical, 12)
        .background(BC.card, in: RoundedRectangle(cornerRadius: 18, style: .continuous))
        .contentShape(Rectangle())
    }
}

private struct ItemSheet: View {
    var item: ItemStat?
    @EnvironmentObject private var store: BrivioStore
    @Environment(\.dismiss) private var dismiss
    @State private var name = ""
    @State private var selected = Set<Int>()
    @State private var error: String?
    @State private var confirmDelete = false

    var body: some View {
        NavigationStack {
            Form {
                Section {
                    TextField("Nama barang", text: $name)
                        .onChange(of: name) { error = nil }
                } footer: {
                    if let error { Text(error).foregroundStyle(BC.danger) }
                }
                Section("Dibawa untuk aktivitas") {
                    ForEach(store.activeActivities) { a in
                        Button {
                            if selected.contains(a.id) { selected.remove(a.id) } else { selected.insert(a.id) }
                        } label: {
                            HStack {
                                Text("\(a.emoji) \(a.name)").foregroundStyle(.primary)
                                Spacer()
                                if selected.contains(a.id) {
                                    Image(systemName: "checkmark").foregroundStyle(BC.primary)
                                }
                            }
                        }
                    }
                }
                if item != nil {
                    Section {
                        Button("Hapus barang", role: .destructive) { confirmDelete = true }
                    }
                }
            }
            .navigationTitle(item == nil ? "Barang baru" : "Ubah barang")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .cancellationAction) { Button("Batal") { dismiss() } }
                ToolbarItem(placement: .confirmationAction) {
                    Button("Simpan", action: save).disabled(name.trimmingCharacters(in: .whitespaces).isEmpty)
                }
            }
            .alert("Hapus \(item?.name ?? "")?", isPresented: $confirmDelete) {
                Button("Batal", role: .cancel) {}
                Button("Hapus", role: .destructive) {
                    if let item { store.archiveItem(item.itemId) }
                    dismiss()
                }
            } message: {
                Text("Barang dilepas dari semua aktivitas dan tidak disarankan lagi. Riwayatnya tetap tersimpan untuk penelitian.")
            }
            .onAppear {
                name = item?.name ?? ""
                selected = Set(item?.activityIds ?? [])
            }
        }
    }

    private func save() {
        let result = item == nil
            ? store.addCatalogItem(name, activityIds: selected)
            : store.updateCatalogItem(item!.itemId, name: name, activityIds: selected)
        switch result {
        case .ok: dismiss()
        case .blank: error = "Nama tidak boleh kosong"
        case .nameTaken(let existing): error = "Sudah ada barang bernama \"\(existing)\""
        }
    }
}
