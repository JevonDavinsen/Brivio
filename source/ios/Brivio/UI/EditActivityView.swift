import SwiftUI

/// Buat atau ubah aktivitas: nama, ikon, dan daftar barang (urutan disimpan).
struct EditActivityView: View {
    let activityId: Int?
    @EnvironmentObject private var store: BrivioStore
    @Environment(\.dismiss) private var dismiss

    @State private var loaded = false
    @State private var name = ""
    @State private var emoji = emojiChoices[0]
    @State private var items: [String] = []
    @State private var newItem = ""
    @State private var confirmDelete = false

    private var isNew: Bool { activityId == nil }

    var body: some View {
        let existing = Set(items.map { $0.lowercased() })
        let q = newItem.trimmingCharacters(in: .whitespaces)
        let matches = q.isEmpty ? [] : Array(store.catalogNames.filter { $0.localizedCaseInsensitiveContains(q) && !existing.contains($0.lowercased()) }.prefix(5))

        Form {
            Section {
                TextField("Nama aktivitas", text: $name)
            }
            Section("Ikon") {
                EmojiPicker(selected: $emoji).padding(.vertical, 4)
            }
            Section("Barang yang dibawa") {
                HStack {
                    TextField("mis. Payung", text: $newItem)
                        .submitLabel(.done)
                        .onSubmit { if addItem(newItem) { newItem = "" } }
                    Button {
                        if addItem(newItem) { newItem = "" }
                    } label: {
                        Image(systemName: "plus.circle.fill").font(.title3)
                    }
                    .buttonStyle(.borderless)
                    .accessibilityLabel("Tambah barang")
                }
                ForEach(matches, id: \.self) { m in
                    Button("+ \(m)") { if addItem(m) { newItem = "" } }
                }
            }
            Section {
                if items.isEmpty {
                    Text("Belum ada barang.").foregroundStyle(BC.onSurfaceVariant)
                }
                ForEach(items, id: \.self) { item in
                    Text(item)
                }
                .onDelete { items.remove(atOffsets: $0) }
                .onMove { items.move(fromOffsets: $0, toOffset: $1) }
            } footer: {
                if !items.isEmpty { Text("Geser ke kiri untuk menghapus, tahan lalu seret untuk mengubah urutan.") }
            }
        }
        .navigationTitle(isNew ? "Aktivitas baru" : "Ubah aktivitas")
        .navigationBarTitleDisplayMode(.inline)
        .toolbar(.hidden, for: .tabBar)
        .toolbar {
            if !isNew {
                ToolbarItem(placement: .topBarTrailing) {
                    Button(role: .destructive) { confirmDelete = true } label: {
                        Image(systemName: "trash")
                    }
                    .accessibilityLabel("Hapus aktivitas")
                }
            }
        }
        .safeAreaInset(edge: .bottom) {
            Button("Simpan") {
                store.saveActivity(activityId, name: name, emoji: emoji, itemNames: items)
                dismiss()
            }
            .buttonStyle(PrimaryButtonStyle())
            .disabled(!loaded || name.trimmingCharacters(in: .whitespaces).isEmpty)
            .padding(.horizontal, 20)
            .padding(.vertical, 14)
            .background(.bar)
        }
        .alert("Hapus aktivitas?", isPresented: $confirmDelete) {
            Button("Batal", role: .cancel) {}
            Button("Hapus", role: .destructive) {
                if let activityId { store.archiveActivity(activityId) }
                dismiss()
            }
        } message: {
            Text("Aktivitas disembunyikan dari Beranda. Riwayatnya tetap tersimpan untuk penelitian.")
        }
        .onAppear(perform: load)
    }

    private func load() {
        guard !loaded else { return }
        if let activityId, let a = store.activity(activityId) {
            name = a.name
            emoji = a.emoji
            items = store.itemsOf(activityId).map(\.name)
        }
        loaded = true
    }

    private func addItem(_ raw: String) -> Bool {
        let clean = raw.trimmingCharacters(in: .whitespacesAndNewlines)
        if clean.isEmpty || items.contains(where: { $0.caseInsensitiveCompare(clean) == .orderedSame }) { return false }
        items.append(clean)
        return true
    }
}
