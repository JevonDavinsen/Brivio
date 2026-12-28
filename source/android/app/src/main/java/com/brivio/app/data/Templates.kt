package com.brivio.app.data

/** Template aktivitas awal (Bab 6.5) agar pengguna baru tidak mulai dari kosong. */
data class ActivityTemplate(val name: String, val emoji: String, val items: List<String>)

val DEFAULT_TEMPLATES = listOf(
    ActivityTemplate(
        "Kuliah", "🎓",
        listOf("Laptop", "Charger laptop", "Buku catatan", "Alat tulis", "Kartu mahasiswa", "Botol minum", "Dompet", "HP", "Earphone"),
    ),
    ActivityTemplate(
        "Kerja", "💼",
        listOf("Laptop", "Charger laptop", "Kartu akses kantor", "Dompet", "HP", "Power bank", "Botol minum", "Kunci motor"),
    ),
    ActivityTemplate(
        "Olahraga", "🏃",
        listOf("Sepatu olahraga", "Baju ganti", "Handuk", "Botol minum", "HP", "Earphone", "Dompet"),
    ),
    ActivityTemplate(
        "Belanja", "🛒",
        listOf("Dompet", "HP", "Tas belanja", "Daftar belanja", "Kunci motor"),
    ),
)

val EMOJI_CHOICES = listOf("📋", "🎓", "💼", "🏃", "🛒", "🏫", "🏋️", "⚽", "🏊", "✈️", "🍽️", "⛪", "🕌", "🎮", "🎵", "🏥", "📚", "☕")
