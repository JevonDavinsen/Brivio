import SwiftUI

/// Judul besar di atas layar tab utama.
struct LargeHeader: View {
    var title: String
    var subtitle: String? = nil

    var body: some View {
        VStack(alignment: .leading, spacing: 2) {
            if let subtitle {
                Text(subtitle.uppercased())
                    .font(.caption.weight(.semibold))
                    .foregroundStyle(BC.onSurfaceVariant)
            }
            Text(title).font(.largeTitle.bold())
        }
        .frame(maxWidth: .infinity, alignment: .leading)
        .padding(.top, 8)
    }
}

/// Judul kecil di atas sekelompok kartu.
struct SectionTitle: View {
    var text: String
    var body: some View {
        Text(text)
            .font(.title3.bold())
            .frame(maxWidth: .infinity, alignment: .leading)
            .padding(.top, 8)
    }
}

/// Emoji di dalam kotak membulat berwarna lembut; warna dipilih tetap dari key.
struct EmojiBadge: View {
    var emoji: String
    var key: Int
    var size: CGFloat = 52
    var background: Color? = nil

    var body: some View {
        Text(emoji)
            .font(.system(size: size * 0.5))
            .frame(width: size, height: size)
            .background(background ?? BC.tint(key), in: RoundedRectangle(cornerRadius: size * 0.3, style: .continuous))
    }
}

/// Tanda centang bulat ala iOS.
struct RoundCheck: View {
    var checked: Bool
    var size: CGFloat = 26
    var color: Color = BC.primary

    var body: some View {
        ZStack {
            if checked {
                Circle().fill(color)
                Image(systemName: "checkmark")
                    .font(.system(size: size * 0.5, weight: .bold))
                    .foregroundStyle(.white)
            } else {
                Circle().strokeBorder(BC.outline, lineWidth: 2)
            }
        }
        .frame(width: size, height: size)
        .animation(.easeOut(duration: 0.15), value: checked)
    }
}

/// Label kecil berbentuk pil.
struct Pill: View {
    var text: String
    var color: Color = BC.primary
    var container: Color = BC.primaryContainer

    var body: some View {
        Text(text)
            .font(.caption.weight(.medium))
            .foregroundStyle(color)
            .padding(.horizontal, 10)
            .padding(.vertical, 4)
            .background(container, in: Capsule())
    }
}

/// Cincin progres (donut) dengan teks di tengah dan label di bawah.
struct RingStat: View {
    var progress: Double?
    var center: String
    var label: String
    var color: Color
    var size: CGFloat = 84
    var stroke: CGFloat = 10

    var body: some View {
        VStack(spacing: 6) {
            ZStack {
                Circle().stroke(BC.surfaceVariant, lineWidth: stroke)
                Circle()
                    .trim(from: 0, to: min(max(progress ?? 0, 0), 1))
                    .stroke(color, style: StrokeStyle(lineWidth: stroke, lineCap: .round))
                    .rotationEffect(.degrees(-90))
                    .animation(.easeOut(duration: 0.7), value: progress)
                Text(center).font(.headline)
            }
            .frame(width: size, height: size)
            if !label.isEmpty {
                Text(label)
                    .font(.caption)
                    .foregroundStyle(BC.onSurfaceVariant)
                    .multilineTextAlignment(.center)
            }
        }
    }
}

/// Satu baris grafik batang horizontal: nama · batang · nilai.
struct BarRow: View {
    var label: String
    var fraction: Double
    var value: String
    var color: Color
    var badge: String? = nil

    var body: some View {
        HStack(spacing: 8) {
            Text(label)
                .font(.subheadline)
                .lineLimit(1)
                .frame(maxWidth: .infinity, alignment: .leading)
                .layoutPriority(1)
            GeometryReader { geo in
                ZStack(alignment: .leading) {
                    Capsule().fill(BC.surfaceVariant)
                    if fraction > 0 {
                        Capsule().fill(color).frame(width: geo.size.width * max(min(fraction, 1), 0.04))
                    }
                }
            }
            .frame(height: 12)
            .frame(maxWidth: .infinity)
            HStack(spacing: 2) {
                if let badge { Text(badge).font(.caption2) }
                Text(value).font(.caption.weight(.semibold)).foregroundStyle(color)
            }
            .frame(width: 56, alignment: .trailing)
        }
        .padding(.vertical, 5)
    }
}

/// Batang bertumpuk dua warna (mis. diterima vs diabaikan).
struct SplitBar: View {
    var a: Int
    var b: Int
    var colorA: Color
    var colorB: Color

    var body: some View {
        GeometryReader { geo in
            let total = CGFloat(max(a + b, 1))
            HStack(spacing: 0) {
                if a > 0 { Rectangle().fill(colorA).frame(width: geo.size.width * CGFloat(a) / total) }
                if b > 0 { Rectangle().fill(colorB).frame(width: geo.size.width * CGFloat(b) / total) }
                Spacer(minLength: 0)
            }
        }
        .frame(height: 12)
        .background(BC.surfaceVariant)
        .clipShape(Capsule())
    }
}

/// Keterangan warna kecil: ● Label
struct Legend: View {
    var items: [(String, Color)]

    var body: some View {
        HStack(spacing: 14) {
            ForEach(Array(items.enumerated()), id: \.offset) { _, item in
                HStack(spacing: 4) {
                    Circle().fill(item.1).frame(width: 8, height: 8)
                    Text(item.0).font(.caption2).foregroundStyle(BC.onSurfaceVariant)
                }
            }
        }
    }
}

/// Grafik batang vertikal sederhana dengan nilai 0..1.
struct ColumnChart: View {
    var values: [Double]
    var color: Color
    var highlight: Color
    var height: CGFloat = 110

    var body: some View {
        HStack(alignment: .bottom, spacing: 8) {
            ForEach(Array(values.enumerated()), id: \.offset) { i, v in
                VStack(spacing: 4) {
                    GeometryReader { geo in
                        ZStack(alignment: .bottom) {
                            RoundedRectangle(cornerRadius: 8).fill(BC.surfaceVariant)
                            RoundedRectangle(cornerRadius: 8)
                                .fill(v >= 0.999 ? highlight : color)
                                .frame(height: geo.size.height * min(max(v, 0.03), 1))
                        }
                    }
                    Text("\(i + 1)").font(.caption2).foregroundStyle(BC.onSurfaceVariant)
                }
            }
        }
        .frame(height: height)
    }
}

/// Kotak teks sederhana dengan latar abu-abu (pengganti OutlinedTextField).
struct BrivioField: View {
    var placeholder: String
    @Binding var text: String
    var axis: Axis = .horizontal

    var body: some View {
        TextField(placeholder, text: $text, axis: axis)
            .padding(12)
            .background(BC.surfaceVariant, in: RoundedRectangle(cornerRadius: 12, style: .continuous))
    }
}

/// Pilihan emoji aktivitas dalam grid.
struct EmojiPicker: View {
    @Binding var selected: String

    var body: some View {
        LazyVGrid(columns: Array(repeating: GridItem(.flexible(), spacing: 8), count: 6), spacing: 8) {
            ForEach(emojiChoices, id: \.self) { e in
                Text(e)
                    .font(.title2)
                    .frame(width: 44, height: 44)
                    .background(
                        RoundedRectangle(cornerRadius: 12, style: .continuous)
                            .fill(e == selected ? BC.primaryContainer : BC.surfaceVariant)
                    )
                    .overlay(
                        RoundedRectangle(cornerRadius: 12, style: .continuous)
                            .strokeBorder(e == selected ? BC.primary : .clear, lineWidth: 2)
                    )
                    .onTapGesture { selected = e }
                    .accessibilityAddTraits(e == selected ? [.isButton, .isSelected] : .isButton)
            }
        }
    }
}

/// Wrap layout sederhana untuk chip (pengganti FlowRow).
struct FlowLayout: Layout {
    var spacing: CGFloat = 8

    func sizeThatFits(proposal: ProposedViewSize, subviews: Subviews, cache: inout ()) -> CGSize {
        let maxWidth = proposal.width ?? .infinity
        var x: CGFloat = 0, y: CGFloat = 0, rowHeight: CGFloat = 0, widest: CGFloat = 0
        for v in subviews {
            let s = v.sizeThatFits(.unspecified)
            if x > 0 && x + s.width > maxWidth {
                y += rowHeight + spacing
                x = 0
                rowHeight = 0
            }
            x += s.width + spacing
            rowHeight = max(rowHeight, s.height)
            widest = max(widest, x - spacing)
        }
        return CGSize(width: min(widest, maxWidth), height: y + rowHeight)
    }

    func placeSubviews(in bounds: CGRect, proposal: ProposedViewSize, subviews: Subviews, cache: inout ()) {
        var x = bounds.minX, y = bounds.minY, rowHeight: CGFloat = 0
        for v in subviews {
            let s = v.sizeThatFits(.unspecified)
            if x > bounds.minX && x + s.width > bounds.maxX {
                y += rowHeight + spacing
                x = bounds.minX
                rowHeight = 0
            }
            v.place(at: CGPoint(x: x, y: y), proposal: ProposedViewSize(s))
            x += s.width + spacing
            rowHeight = max(rowHeight, s.height)
        }
    }
}

/// Chip yang bisa dipilih (dipakai di Review dan Kelola Barang).
struct SelectChip: View {
    var text: String
    var selected: Bool
    var color: Color = BC.primary
    var action: () -> Void

    var body: some View {
        Button(action: action) {
            HStack(spacing: 4) {
                if selected { Image(systemName: "checkmark").font(.caption.bold()) }
                Text(text).font(.subheadline)
            }
            .padding(.horizontal, 12)
            .padding(.vertical, 8)
            .foregroundStyle(selected ? color : .primary)
            .background(selected ? color.opacity(0.15) : BC.surfaceVariant, in: Capsule())
            .overlay(Capsule().strokeBorder(selected ? color : .clear, lineWidth: 1.5))
        }
        .buttonStyle(.plain)
    }
}

/// Tombol utama berbentuk kapsul.
struct PrimaryButtonStyle: ButtonStyle {
    var color: Color = BC.primary
    @Environment(\.isEnabled) private var isEnabled

    func makeBody(configuration: Configuration) -> some View {
        configuration.label
            .font(.headline)
            .foregroundStyle(.white)
            .frame(maxWidth: .infinity, minHeight: 52)
            .background((isEnabled ? color : BC.outline).opacity(configuration.isPressed ? 0.8 : 1), in: Capsule())
    }
}
