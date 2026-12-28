import Foundation

/// Template aktivitas awal agar pengguna baru tidak mulai dari kosong (sama dengan versi Android).
struct ActivityTemplate {
    let name: String
    let emoji: String
    let items: [String]
}

let defaultTemplates: [ActivityTemplate] = [
    ActivityTemplate(
        name: "Kuliah", emoji: "🎓",
        items: ["Laptop", "Charger laptop", "Buku catatan", "Alat tulis", "Kartu mahasiswa", "Botol minum", "Dompet", "HP", "Earphone"]
    ),
    ActivityTemplate(
        name: "Kerja", emoji: "💼",
        items: ["Laptop", "Charger laptop", "Kartu akses kantor", "Dompet", "HP", "Power bank", "Botol minum", "Kunci motor"]
    ),
    ActivityTemplate(
        name: "Olahraga", emoji: "🏃",
        items: ["Sepatu olahraga", "Baju ganti", "Handuk", "Botol minum", "HP", "Earphone", "Dompet"]
    ),
    ActivityTemplate(
        name: "Belanja", emoji: "🛒",
        items: ["Dompet", "HP", "Tas belanja", "Daftar belanja", "Kunci motor"]
    ),
]

let emojiChoices = ["📋", "🎓", "💼", "🏃", "🛒", "🏫", "🏋️", "⚽", "🏊", "✈️", "🍽️", "⛪", "🕌", "🎮", "🎵", "🏥", "📚", "☕"]
