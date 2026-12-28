import XCTest
@testable import Brivio

/// Port dari InsightsTest.kt (Android).
final class InsightsTests: XCTestCase {
    let laptop = 1, charger = 2, botol = 3, payung = 4

    /// 5 sesi Kuliah: laptop+charger selalu dipakai, botol dibawa tapi tidak pernah dipakai, payung ketinggalan 2×.
    func snapshot() -> Snapshot {
        let sessions = (1...5).map { id in
            Session(
                id: id, activityId: 10, label: "Kuliah", isQuick: false, status: .done,
                startedAt: Date(timeIntervalSince1970: Double(id * 1000)),
                departedAt: Date(timeIntervalSince1970: Double(id * 1000)),
                usageConfirmed: true, rating: id == 5 ? 4 : nil
            )
        }
        var items: [SessionItem] = []
        for s in sessions {
            items.append(SessionItem(sessionId: s.id, itemId: laptop, position: 0, carried: true, used: true))
            items.append(SessionItem(sessionId: s.id, itemId: charger, position: 1, carried: true, used: true))
            // sesi 5: botol tidak dicentang
            items.append(SessionItem(sessionId: s.id, itemId: botol, position: 2, carried: s.id != 5, used: false))
            if s.id >= 4 {
                items.append(SessionItem(sessionId: s.id, itemId: payung, position: 3, source: .forgotten, forgotten: true))
            }
        }
        var snap = Snapshot()
        snap.activities = [Activity(id: 10, name: "Kuliah", emoji: "🎓")]
        snap.items = [Item(id: laptop, name: "Laptop"), Item(id: charger, name: "Charger"), Item(id: botol, name: "Botol"), Item(id: payung, name: "Payung")]
        snap.activityItems = [ActivityItem(activityId: 10, itemId: laptop, position: 0), ActivityItem(activityId: 10, itemId: charger, position: 1), ActivityItem(activityId: 10, itemId: botol, position: 2)]
        snap.sessions = sessions
        snap.sessionItems = items
        return snap
    }

    func testReadinessIgnoresForgottenRows() throws {
        let s5 = try XCTUnwrap(Insights.summaries(snapshot())[5])
        XCTAssertEqual(s5.planned, 3)
        XCTAssertEqual(s5.carried, 2)
        XCTAssertEqual(s5.forgotten, 1)
        XCTAssertEqual(try XCTUnwrap(s5.readiness), 2.0 / 3, accuracy: 1e-9)
    }

    func testAnalysisMatchesFrequencyAndApriori() throws {
        let a = Insights.analyze(snapshot(), activityId: 10)
        XCTAssertEqual(a.sessionCount, 5)
        XCTAssertTrue(a.aprioriActive)
        let byName = Dictionary(uniqueKeysWithValues: a.items.map { ($0.name, $0) })
        XCTAssertEqual(byName["Laptop"]?.group, .sering)
        XCTAssertEqual(byName["Botol"]?.group, .jarang)
        XCTAssertEqual(byName["Botol"]?.suggestRemove, true)
        XCTAssertEqual(byName["Payung"]?.forgotten, 2)
        XCTAssertEqual(try XCTUnwrap(a.avgRating), 4.0, accuracy: 1e-9)
        // 10 dipakai dari 14 dibawa (botol dibawa 4× tidak terpakai)
        XCTAssertEqual(try XCTUnwrap(a.usageRate), 10.0 / 14, accuracy: 1e-9)
        // Laptop dan charger selalu bersama, tapi lift = 1 → bukan aturan.
        XCTAssertTrue(a.rules.isEmpty)
    }

    func testInsightPrefersForgottenItems() throws {
        let text = try XCTUnwrap(Insights.insight(snapshot()))
        XCTAssertTrue(text.hasPrefix("Payung"), text)
    }

    func testEmptyDataHasNoStats() {
        let d = Insights.dashboard(Snapshot())
        XCTAssertEqual(d.sessionsTotal, 0)
        XCTAssertNil(d.avgReadiness)
        XCTAssertNil(d.insight)
    }

    @MainActor
    func testStoreSubmitReviewMarksUsedAndForgotten() throws {
        let store = BrivioStore.inMemory()
        store.ensureTemplates()
        let kuliah = try XCTUnwrap(store.activeActivities.first { $0.name == "Kuliah" })
        let sid = store.startSession(kuliah.id)
        let items = store.sessionItems(sid)
        XCTAssertEqual(items.count, store.itemsOf(kuliah.id).count)
        let a = items[0].itemId, b = items[1].itemId, c = items[2].itemId
        store.setCarried(sid, itemId: a, carried: true)
        store.setCarried(sid, itemId: b, carried: true)
        store.depart(sid)
        XCTAssertEqual(store.session(sid)?.status, .awaitingUsage)
        store.submitReview(sid, unused: [b], forgotten: [c], forgottenNewNames: ["Payung"],
                           addForgottenToActivity: false, rating: 4, note: "")
        let after = Dictionary(uniqueKeysWithValues: store.sessionItems(sid).map { ($0.itemId, $0) })
        XCTAssertEqual(after[a]?.used, true)
        XCTAssertEqual(after[b]?.used, false)
        XCTAssertEqual(after[c]?.forgotten, true)
        XCTAssertTrue(store.sessionItems(sid).contains { $0.source == .forgotten && store.itemName($0.itemId) == "Payung" })
        XCTAssertEqual(store.session(sid)?.status, .done)
        XCTAssertEqual(store.historyForActivity(kuliah.id, excluding: -1).count, 1)
    }
}
