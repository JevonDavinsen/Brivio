import SwiftUI
import UIKit

/// Warna Brivio (sama dengan Theme.kt di Android), otomatis berganti untuk mode gelap.
enum BC {
    static let primary = dyn(0x5B4FE9, 0x8E84FF)
    static let primaryContainer = dyn(0xECEAFF, 0x2E2873)
    static let secondary = dyn(0xE0438C, 0xFF6FAE)
    static let secondaryContainer = dyn(0xFFEBF3, 0x4A2335)
    static let tertiary = dyn(0xFF8A00, 0xFFA733)
    static let tertiaryContainer = dyn(0xFFF1DE, 0x4A3010)
    static let background = dyn(0xF2F2F7, 0x000000)
    static let card = dyn(0xFFFFFF, 0x1C1C1E)
    static let surfaceVariant = dyn(0xE9E9EF, 0x2C2C2E)
    static let onSurfaceVariant = dyn(0x6E6E73, 0x98989F)
    static let outline = dyn(0xC7C7CC, 0x48484A)
    static let success = dyn(0x34C759, 0x30D158)
    static let warning = dyn(0xFF9500, 0xFF9F0A)
    static let danger = dyn(0xFF3B5C, 0xFF4D6D)

    static let heroGradient = LinearGradient(
        colors: [dyn(0x6C5CE7, 0x5B4BDB), dyn(0xE056FD, 0xC03FE0)],
        startPoint: .topLeading, endPoint: .bottomTrailing
    )

    /// Warna latar lembut untuk emoji aktivitas (bergilir sesuai indeks).
    static let tints: [Color] = [
        dyn(0xEDEBFF, 0x2B2752), dyn(0xFFEBF3, 0x4A2335), dyn(0xE6F7EE, 0x1F3A2B),
        dyn(0xFFF2E0, 0x45341A), dyn(0xE5F3FF, 0x1B3148), dyn(0xF5E9FF, 0x3A2950),
    ]

    static func tint(_ index: Int) -> Color { tints[((index % tints.count) + tints.count) % tints.count] }

    private static func dyn(_ light: UInt32, _ dark: UInt32) -> Color {
        Color(UIColor { trait in
            uiColor(trait.userInterfaceStyle == .dark ? dark : light)
        })
    }

    private static func uiColor(_ hex: UInt32) -> UIColor {
        UIColor(
            red: CGFloat((hex >> 16) & 0xFF) / 255,
            green: CGFloat((hex >> 8) & 0xFF) / 255,
            blue: CGFloat(hex & 0xFF) / 255,
            alpha: 1
        )
    }
}

extension View {
    /// Kartu putih membulat (gaya iOS grouped).
    func brivioCard(padding: CGFloat = 16) -> some View {
        self
            .padding(padding)
            .frame(maxWidth: .infinity, alignment: .leading)
            .background(BC.card, in: RoundedRectangle(cornerRadius: 20, style: .continuous))
    }

    /// Latar belakang layar.
    func brivioBackground() -> some View {
        self.background(BC.background.ignoresSafeArea())
    }
}

/// Format persen bulat, mis. 0.756 → "76%".
func percent(_ value: Double) -> String { "\(Int((value * 100).rounded()))%" }

/// Format angka desimal gaya Indonesia, mis. 1.11 → "1,11".
func decimal(_ value: Double, digits: Int = 2) -> String {
    let f = NumberFormatter()
    f.locale = Locale(identifier: "id_ID")
    f.minimumFractionDigits = digits
    f.maximumFractionDigits = digits
    return f.string(from: NSNumber(value: value)) ?? String(format: "%.\(digits)f", value)
}

enum BrivioDate {
    static let id = Locale(identifier: "id_ID")

    static func format(_ date: Date, _ template: String) -> String {
        let f = DateFormatter()
        f.locale = id
        f.setLocalizedDateFormatFromTemplate(template)
        return f.string(from: date)
    }

    /// "Rab, 3 Des · 07.15"
    static func short(_ date: Date) -> String { "\(format(date, "EEE d MMM")) · \(format(date, "HH:mm"))" }
}
