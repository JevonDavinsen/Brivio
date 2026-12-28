import XCTest
@testable import Brivio

/// Port dari RecommenderTest.kt (Android). Hasilnya harus sama persis.
final class RecommenderTests: XCTestCase {
    let laptop = 1, charger = 2, botol = 3, payung = 4

    /// Contoh dari laporan (Bab 5.3): 10 sesi, laptop 9×, charger 7×, laptop + charger bersamaan 7×.
    func contohLaporan() -> [Set<Int>] {
        let pair: Set<Int> = [laptop, charger]
        let single: Set<Int> = [laptop]
        let other: Set<Int> = [botol]
        return Array(repeating: pair, count: 7) + Array(repeating: single, count: 2) + [other]
    }

    func testAprioriContohLaporanLaptopKeCharger() throws {
        let rules = Apriori.rules(contohLaporan())
        let matches = rules.filter { $0.antecedent == [laptop] && $0.consequent == charger }
        XCTAssertEqual(matches.count, 1)
        let rule = try XCTUnwrap(matches.first)
        XCTAssertEqual(rule.support, 0.70, accuracy: 1e-9)
        XCTAssertEqual(rule.confidence, 7.0 / 9.0, accuracy: 1e-9)
        XCTAssertEqual(rule.lift, (7.0 / 9.0) / 0.70, accuracy: 1e-9)
        XCTAssertEqual(rule.lift, 1.11, accuracy: 0.005)
    }

    func testAprioriLiftTidakLebihDariSatuDibuang() {
        // Barang yang selalu dibawa punya lift = 1 sehingga tidak boleh jadi aturan.
        let tx = contohLaporan().map { $0.union([payung]) }
        XCTAssertTrue(Apriori.rules(tx).allSatisfy { $0.consequent != payung })
    }

    func testAprioriSaranHanyaUntukBarangYangBelumDicentang() {
        let rules = Apriori.rules(contohLaporan())
        XCTAssertEqual(Apriori.suggestionsFor([laptop], rules: rules).map(\.consequent), [charger])
        XCTAssertTrue(Apriori.suggestionsFor([laptop, charger], rules: rules).isEmpty)
        XCTAssertTrue(Apriori.suggestionsFor([laptop], rules: rules, exclude: [charger]).isEmpty)
    }

    func testFrekuensiSkorDanKelompok() throws {
        // 10 sesi: laptop dibawa & dipakai 9×; botol dibawa 10× tapi dipakai 3×.
        let history = (0..<10).map { i -> SessionRecord in
            var carried: Set<Int> = [botol]
            var used: Set<Int> = []
            if i < 9 { carried.insert(laptop); used.insert(laptop) }
            if i < 3 { used.insert(botol) }
            return SessionRecord(carried: carried, used: used)
        }
        let s = FrequencyScorer.score(history, itemIds: [laptop, botol, payung])
        let l = try XCTUnwrap(s[laptop]), b = try XCTUnwrap(s[botol]), p = try XCTUnwrap(s[payung])
        XCTAssertEqual(l.f, 0.9, accuracy: 1e-9)
        XCTAssertEqual(l.group, .sering)
        XCTAssertEqual(b.f, 0.3, accuracy: 1e-9)
        XCTAssertEqual(b.group, .kadang)
        XCTAssertEqual(b.w, 0.7, accuracy: 1e-9)
        XCTAssertTrue(b.suggestRemove)
        XCTAssertFalse(l.suggestRemove)
        XCTAssertEqual(p.group, .jarang)
        XCTAssertEqual(FrequencyScorer.order([payung, botol, laptop], scores: s), [laptop, botol, payung])
    }

    func testSaranHapusButuhMinimalTigaKaliDibawa() {
        let history = [SessionRecord(carried: [payung], used: []), SessionRecord(carried: [payung], used: [])]
        XCTAssertEqual(FrequencyScorer.score(history, itemIds: [payung])[payung]?.suggestRemove, false)
    }

    func testColdStartAmbangSesi() {
        XCTAssertFalse(FrequencyScorer.isActive(1))
        XCTAssertTrue(FrequencyScorer.isActive(2))
        XCTAssertFalse(Apriori.isActive(2))
        XCTAssertTrue(Apriori.isActive(3))
    }

    func testWindowHanyaSepuluhSesiTerakhir() {
        let history = (0..<15).map { SessionRecord(carried: [$0], used: [$0]) }
        XCTAssertEqual(FrequencyScorer.window(history).count, 10)
    }

    // MARK: - v0.4

    func testWeekdayBarangKhasHariItu() {
        // Senin: barang 7 selalu dipakai (3/3), barang 1 dipakai tiap sesi (umum, bukan khas hari).
        let day = Array(repeating: SessionRecord(carried: [1, 7], used: [1, 7]), count: 3)
        let overall: [Int: ItemScore] = [
            1: ItemScore(itemId: 1, f: 1.0, w: 0, usedCount: 10, carriedCount: 10, sessions: 10),
            7: ItemScore(itemId: 7, f: 0.3, w: 0, usedCount: 3, carriedCount: 3, sessions: 10),
        ]
        let hits = WeekdayPattern.find(day, overallScores: overall)
        XCTAssertEqual(hits.map(\.itemId), [7])
        XCTAssertEqual(hits.first?.usedDays, 3)
        XCTAssertEqual(hits.first?.days, 3)
    }

    func testWeekdayButuhMinimalDuaSesi() {
        XCTAssertTrue(WeekdayPattern.find([SessionRecord(carried: [7], used: [7])], overallScores: [:]).isEmpty)
    }

    func testRoutineMedianDanTidakRutin() {
        XCTAssertEqual(RoutineTime.usual([430, 435, 440]), 435) // 07.15
        XCTAssertNil(RoutineTime.usual([430]))                  // kurang data
        XCTAssertNil(RoutineTime.usual([420, 600]))             // selisih > 90 menit
        XCTAssertTrue(RoutineTime.isDue(435, now: 435 - 120))
        XCTAssertTrue(RoutineTime.isDue(435, now: 435 + 30))
        XCTAssertFalse(RoutineTime.isDue(435, now: 435 + 31))
        XCTAssertFalse(RoutineTime.isDue(435, now: 435 - 121))
        XCTAssertEqual(RoutineTime.format(435), "07.15")
    }
}
