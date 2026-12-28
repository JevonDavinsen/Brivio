import SwiftUI

/// Layar pertama: panduan singkat dan info privasi.
/// Setelah tombol Mulai ditekan, aplikasi meminta izin notifikasi untuk pengingat review.
struct OnboardingView: View {
    var onDone: () -> Void

    var body: some View {
        ScrollView {
            VStack(alignment: .leading, spacing: 16) {
                Text("🎒")
                    .font(.system(size: 36))
                    .frame(width: 72, height: 72)
                    .background(BC.heroGradient, in: RoundedRectangle(cornerRadius: 22, style: .continuous))
                    .padding(.top, 8)
                VStack(alignment: .leading, spacing: 4) {
                    Text("Halo! Ini Brivio 👋").font(.largeTitle.bold())
                    Text("Checklist barang yang makin pintar tiap kamu pakai.")
                        .font(.body)
                        .foregroundStyle(BC.onSurfaceVariant)
                }
                Grid(horizontalSpacing: 10, verticalSpacing: 10) {
                    GridRow {
                        StepTile(emoji: "✅", text: "Centang barang", tint: 0)
                        StepTile(emoji: "🚀", text: "Tekan Berangkat", tint: 1)
                    }
                    GridRow {
                        StepTile(emoji: "📝", text: "Review singkat", tint: 2)
                        StepTile(emoji: "✨", text: "Saran makin pas", tint: 4)
                    }
                }
                VStack(alignment: .leading, spacing: 12) {
                    Text("Privasi kamu").font(.headline)
                    InfoRow(emoji: "🔒", text: "Semua data tersimpan di HP kamu dan tidak dikirim ke mana pun.")
                    InfoRow(emoji: "📵", text: "Tidak mengambil lokasi, kontak, foto, atau data pribadi lain.")
                    InfoRow(emoji: "🎓", text: "Brivio dibuat untuk penelitian pre-thesis Computer Science BINUS Semarang. Setelah mencoba, isi Google Form dari peneliti ya.")
                }
                .brivioCard()
                Button("Mulai pakai Brivio") {
                    ReviewReminder.requestPermission { onDone() }
                }
                .buttonStyle(PrimaryButtonStyle())
                .padding(.bottom, 8)
            }
            .padding(.horizontal, 24)
            .padding(.vertical, 16)
        }
        .brivioBackground()
    }
}

private struct StepTile: View {
    var emoji: String
    var text: String
    var tint: Int

    var body: some View {
        VStack(alignment: .leading, spacing: 10) {
            EmojiBadge(emoji: emoji, key: tint, size: 44)
            Text(text).font(.subheadline.weight(.semibold))
        }
        .brivioCard(padding: 14)
    }
}

private struct InfoRow: View {
    var emoji: String
    var text: String

    var body: some View {
        HStack(alignment: .top, spacing: 10) {
            Text(emoji)
            Text(text).font(.footnote).foregroundStyle(BC.onSurfaceVariant)
        }
    }
}
