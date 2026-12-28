import Foundation
import UserNotifications

/// v0.4 — Pengingat pagi: notifikasi lokal "Mau Kuliah? Biasanya kamu berangkat sekitar 07.15" yang muncul
/// 15 menit sebelum jam berangkat rutin (dipelajari dari jam tekan Berangkat di hari yang sama).
///
/// iOS tidak bisa menjalankan kode tepat sebelum notifikasi tampil, jadi notifikasi 7 hari ke depan
/// dijadwalkan sekaligus dengan teks yang sudah jadi. Jadwal disusun ulang tiap aplikasi dibuka,
/// tiap Berangkat ditekan, dan tiap checklist dimulai (pengingat hari itu dibatalkan).
/// Semua dihitung di perangkat; tidak ada server.
@MainActor
enum MorningReminder {
    static let prefix = "morning-"
    static let activityKey = "morning_activity_id"
    /// Batas aman di bawah limit 64 notifikasi tertunda di iOS (sisanya untuk pengingat review).
    private static let maxPending = 40

    /// Hapus semua pengingat pagi yang tertunda, lalu jadwalkan ulang untuk 7 hari ke depan.
    static func plan(_ store: BrivioStore, now: Date = Date()) {
        let requests = upcoming(store, now: now).prefix(maxPending).map { entry in
            let content = UNMutableNotificationContent()
            content.title = entry.title
            content.body = entry.body
            content.sound = .default
            content.userInfo = [activityKey: entry.activityId]
            let comps = Calendar.current.dateComponents([.year, .month, .day, .hour, .minute], from: entry.at)
            let trigger = UNCalendarNotificationTrigger(dateMatching: comps, repeats: false)
            return UNNotificationRequest(identifier: entry.id, content: content, trigger: trigger)
        }
        let center = UNUserNotificationCenter.current()
        let ownPrefix = prefix
        center.getPendingNotificationRequests { pending in
            let old = pending.map(\.identifier).filter { $0.hasPrefix(ownPrefix) }
            center.removePendingNotificationRequests(withIdentifiers: old)
            for r in requests { center.add(r) }
        }
    }

    struct Entry: Equatable {
        var id: String
        var activityId: Int
        var at: Date
        var title: String
        var body: String
    }

    /// Semua pengingat pagi dalam 7 hari ke depan, urut waktu.
    static func upcoming(_ store: BrivioStore, now: Date = Date(), calendar: Calendar = .current) -> [Entry] {
        var result: [Entry] = []
        let today = calendar.startOfDay(for: now)
        for offset in 0..<7 {
            guard let dayStart = calendar.date(byAdding: .day, value: offset, to: today) else { continue }
            let day = BrivioStore.dayOf(dayStart, calendar: calendar)
            for a in store.activeActivities {
                guard let usual = RoutineTime.usual(store.departureMinutesForActivityDay(a.id, day: day)) else { continue }
                let minute = usual - Thresholds.routineNotifyLead
                guard minute >= 0,
                      let at = calendar.date(byAdding: .minute, value: minute, to: dayStart),
                      at > now.addingTimeInterval(60) else { continue }
                if offset == 0 && store.startedToday(a.id, now: now) { continue }
                let (title, body) = message(store, activity: a, day: day, usual: usual)
                let stamp = calendar.dateComponents([.year, .month, .day], from: dayStart)
                let id = "\(prefix)\(a.id)-\(stamp.year ?? 0)-\(stamp.month ?? 0)-\(stamp.day ?? 0)"
                result.append(Entry(id: id, activityId: a.id, at: at, title: title, body: body))
            }
        }
        return result.sorted { $0.at < $1.at }
    }

    /// "Mau Kuliah? 🎓" / "Biasanya kamu berangkat sekitar 07.15. Jangan lupa Charger laptop, tiap Senin kamu bawa ini."
    static func message(_ store: BrivioStore, activity a: Activity, day: Int, usual: Int) -> (String, String) {
        var body = "Biasanya kamu berangkat sekitar \(RoutineTime.format(usual))."
        let archived = Set(store.data.items.filter(\.archived).map(\.id))
        if let hit = store.weekdayHits(a.id, day: day, excluding: -1).first(where: { !archived.contains($0.itemId) }) {
            body += " Jangan lupa \(store.itemName(hit.itemId)), tiap \(hari[day]) kamu bawa ini."
        }
        return ("Mau \(a.name)? \(a.emoji)", body)
    }
}
