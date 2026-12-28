import Foundation
import UserNotifications

/// Pengingat Post-Activity Review: notifikasi lokal muncul beberapa jam setelah pengguna menekan
/// Berangkat (3 jam di build Release, 1 menit di build Debug). Dibatalkan begitu review diisi/dilewati.
/// Notifikasi dibuat di perangkat; tidak ada server atau data yang dikirim.
enum ReviewReminder {
    static let sessionKey = "review_session_id"

    #if DEBUG
    static let delay: TimeInterval = 60
    #else
    static let delay: TimeInterval = 3 * 60 * 60
    #endif

    private static func identifier(_ sessionId: Int) -> String { "review-\(sessionId)" }

    /// Minta izin notifikasi; onDone selalu dipanggil (diizinkan atau tidak, aplikasi tetap jalan).
    static func requestPermission(onDone: @escaping @MainActor () -> Void) {
        UNUserNotificationCenter.current().requestAuthorization(options: [.alert, .sound, .badge]) { _, _ in
            Task { @MainActor in onDone() }
        }
    }

    static func schedule(_ session: Session) {
        let content = UNMutableNotificationContent()
        content.title = "\(session.label) sudah selesai?"
        content.body = "Ketuk untuk review: tandai barang yang tidak terpakai atau ketinggalan. Cuma butuh beberapa detik."
        content.sound = .default
        content.userInfo = [sessionKey: session.id]
        let trigger = UNTimeIntervalNotificationTrigger(timeInterval: delay, repeats: false)
        let request = UNNotificationRequest(identifier: identifier(session.id), content: content, trigger: trigger)
        UNUserNotificationCenter.current().add(request)
    }

    static func cancel(_ sessionId: Int) {
        let center = UNUserNotificationCenter.current()
        center.removePendingNotificationRequests(withIdentifiers: [identifier(sessionId)])
        center.removeDeliveredNotifications(withIdentifiers: [identifier(sessionId)])
    }
}
