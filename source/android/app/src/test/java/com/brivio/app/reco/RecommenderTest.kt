package com.brivio.app.reco

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RecommenderTest {

    private val laptop = 1L
    private val charger = 2L
    private val botol = 3L
    private val payung = 4L

    /**
     * Contoh dari laporan (Bab 5.3): 10 sesi kerja, laptop 9 kali, charger 7 kali,
     * laptop + charger bersamaan 7 kali.
     */
    private fun contohLaporan(): List<Set<Long>> {
        val tx = mutableListOf<Set<Long>>()
        repeat(7) { tx += setOf(laptop, charger) }
        repeat(2) { tx += setOf(laptop) }
        tx += setOf(botol)
        return tx
    }

    @Test
    fun apriori_contohLaporan_laptopKeCharger() {
        val rules = Apriori.rules(contohLaporan())
        val rule = rules.single { it.antecedent == setOf(laptop) && it.consequent == charger }
        assertEquals(0.70, rule.support, 1e-9)
        assertEquals(7.0 / 9.0, rule.confidence, 1e-9)
        assertEquals((7.0 / 9.0) / 0.70, rule.lift, 1e-9)
        assertEquals(1.11, rule.lift, 0.005)
    }

    @Test
    fun apriori_aturanDenganLiftTidakLebihDariSatu_dibuang() {
        // charger -> laptop: confidence 7/7 = 1.0, lift = 1.0 / 0.9 = 1.11 (lolos)
        // Tambah barang yang selalu dibawa: lift-nya = 1 sehingga tidak boleh jadi aturan.
        val tx = contohLaporan().map { it + payung }
        val rules = Apriori.rules(tx)
        assertTrue(rules.none { it.consequent == payung })
    }

    @Test
    fun apriori_saranHanyaUntukBarangYangBelumDicentang() {
        val rules = Apriori.rules(contohLaporan())
        val saran = Apriori.suggestionsFor(setOf(laptop), rules)
        assertEquals(listOf(charger), saran.map { it.consequent })
        assertTrue(Apriori.suggestionsFor(setOf(laptop, charger), rules).isEmpty())
        assertTrue(Apriori.suggestionsFor(setOf(laptop), rules, exclude = setOf(charger)).isEmpty())
    }

    @Test
    fun frekuensi_skorDanKelompok() {
        // 10 sesi: laptop dibawa & dipakai 9x; botol dibawa 10x tapi dipakai 3x.
        val history = (0 until 10).map { i ->
            val carried = buildSet { if (i < 9) add(laptop); add(botol) }
            val used = buildSet { if (i < 9) add(laptop); if (i < 3) add(botol) }
            SessionRecord(carried, used)
        }
        val s = FrequencyScorer.score(history, listOf(laptop, botol, payung))
        assertEquals(0.9, s.getValue(laptop).f, 1e-9)
        assertEquals(FreqGroup.SERING, s.getValue(laptop).group)
        assertEquals(0.3, s.getValue(botol).f, 1e-9)
        assertEquals(FreqGroup.KADANG, s.getValue(botol).group)
        assertEquals(0.7, s.getValue(botol).w, 1e-9)
        assertTrue(s.getValue(botol).suggestRemove)
        assertFalse(s.getValue(laptop).suggestRemove)
        assertEquals(FreqGroup.JARANG, s.getValue(payung).group)
        assertEquals(listOf(laptop, botol, payung), FrequencyScorer.order(listOf(payung, botol, laptop), s))
    }

    @Test
    fun frekuensi_saranHapusButuhMinimalTigaKaliDibawa() {
        val history = listOf(
            SessionRecord(setOf(payung), emptySet()),
            SessionRecord(setOf(payung), emptySet()),
        )
        assertFalse(FrequencyScorer.score(history, listOf(payung)).getValue(payung).suggestRemove)
    }

    @Test
    fun coldStart_ambangSesi() {
        assertFalse(FrequencyScorer.isActive(1))
        assertTrue(FrequencyScorer.isActive(2))
        assertFalse(Apriori.isActive(2))
        assertTrue(Apriori.isActive(3))
    }

    @Test
    fun window_hanyaSepuluhSesiTerakhir() {
        val history = (0 until 15).map { SessionRecord(setOf(it.toLong()), setOf(it.toLong())) }
        assertEquals(10, FrequencyScorer.window(history).size)
    }

    // ---- v0.4 ----
    @Test
    fun weekday_barangKhasHariItu() {
        // Senin: barang 7 selalu dipakai (3/3), barang 1 dipakai tiap sesi (umum, bukan khas hari).
        val day = (1..3).map { SessionRecord(setOf(1L, 7L), setOf(1L, 7L)) }
        val overall = mapOf(
            1L to ItemScore(1L, 1.0, 1.0, 10, 10, 10),
            7L to ItemScore(7L, 0.3, 0.0, 3, 3, 10),
        )
        val hits = WeekdayPattern.find(day, overall)
        assertEquals(listOf(7L), hits.map { it.itemId })
        assertEquals(3, hits[0].usedDays)
        assertEquals(3, hits[0].days)
    }

    @Test
    fun weekday_butuhMinimalDuaSesi() {
        val day = listOf(SessionRecord(setOf(7L), setOf(7L)))
        assertTrue(WeekdayPattern.find(day, emptyMap()).isEmpty())
    }

    @Test
    fun routine_medianDanTidakRutin() {
        assertEquals(435, RoutineTime.usual(listOf(430, 435, 440)))  // 07.15
        assertEquals(null, RoutineTime.usual(listOf(430)))            // kurang data
        assertEquals(null, RoutineTime.usual(listOf(420, 600)))       // selisih > 90 menit
        assertTrue(RoutineTime.isDue(435, 435 - 120))
        assertTrue(RoutineTime.isDue(435, 435 + 30))
        assertFalse(RoutineTime.isDue(435, 435 + 31))
        assertFalse(RoutineTime.isDue(435, 435 - 121))
    }
}
