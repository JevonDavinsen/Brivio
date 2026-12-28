import SwiftUI
import UserNotifications

@main
struct BrivioApp: App {
    @UIApplicationDelegateAdaptor(AppDelegate.self) private var appDelegate
    @StateObject private var store = BrivioStore()
    @Environment(\.scenePhase) private var scenePhase

    var body: some Scene {
        WindowGroup {
            RootView()
                .environmentObject(store)
                .tint(BC.primary)
                .onAppear {
                    store.ensureTemplates()
                    store.onDeparted = { [weak st = store] session in
                        ReviewReminder.schedule(session)
                        if let st { MorningReminder.plan(st) } // v0.4: jam berangkat baru ikut dipelajari
                    }
                    store.onReviewed = { ReviewReminder.cancel($0) }
                    // v0.4: checklist sudah dimulai → pengingat pagi hari ini tidak perlu lagi.
                    store.onSessionStarted = { [weak st = store] _ in
                        if let st { MorningReminder.plan(st) }
                    }
                    MorningReminder.plan(store)
                    appDelegate.store = store
                    if let pending = appDelegate.pendingSessionId {
                        store.pendingReview = pending
                        appDelegate.pendingSessionId = nil
                    }
                }
                .onChange(of: scenePhase) { _, phase in
                    if phase == .active { MorningReminder.plan(store) }
                }
        }
    }
}

/// Menangani ketukan notifikasi pengingat review: membuka layar review sesi tersebut.
final class AppDelegate: NSObject, UIApplicationDelegate, UNUserNotificationCenterDelegate {
    weak var store: BrivioStore?
    /// Sesi dari notifikasi yang diketuk sebelum tampilan siap.
    var pendingSessionId: Int?

    func application(_ application: UIApplication, didFinishLaunchingWithOptions launchOptions: [UIApplication.LaunchOptionsKey: Any]? = nil) -> Bool {
        UNUserNotificationCenter.current().delegate = self
        return true
    }

    // Tampilkan notifikasi walau aplikasi sedang terbuka.
    nonisolated func userNotificationCenter(_ center: UNUserNotificationCenter, willPresent notification: UNNotification) async -> UNNotificationPresentationOptions {
        [.banner, .sound]
    }

    nonisolated func userNotificationCenter(_ center: UNUserNotificationCenter, didReceive response: UNNotificationResponse) async {
        guard let sessionId = response.notification.request.content.userInfo[ReviewReminder.sessionKey] as? Int else { return }
        await MainActor.run {
            self.openReview(sessionId)
        }
    }

    @MainActor
    private func openReview(_ sessionId: Int) {
        if let store { store.pendingReview = sessionId } else { pendingSessionId = sessionId }
    }
}
