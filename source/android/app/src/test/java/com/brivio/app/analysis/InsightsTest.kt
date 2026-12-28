package com.brivio.app.analysis

import com.brivio.app.data.ActivityEntity
import com.brivio.app.data.ActivityItemEntity
import com.brivio.app.data.ExportSnapshot
import com.brivio.app.data.ItemEntity
import com.brivio.app.data.ItemSource
import com.brivio.app.data.SessionEntity
import com.brivio.app.data.SessionItemEntity
import com.brivio.app.data.SessionStatus
import com.brivio.app.reco.FreqGroup
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class InsightsTest {
    private val laptop = 1L
    private val charger = 2L
    private val botol = 3L
    private val payung = 4L

    /** 5 sesi Kuliah: laptop+charger selalu dipakai, botol dibawa tapi tidak pernah dipakai, payung ketinggalan 2x. */
    private fun snapshot(): ExportSnapshot {
        val sessions = (1L..5L).map { id ->
            SessionEntity(
                id = id, activityId = 10, label = "Kuliah", isQuick = false, status = SessionStatus.DONE,
                startedAt = id * 1000, departedAt = id * 1000, usageConfirmed = true, rating = if (id == 5L) 4 else null,
            )
        }
        val items = sessions.flatMap { s ->
            listOf(
                SessionItemEntity(s.id, laptop, 0, carried = true, used = true),
                SessionItemEntity(s.id, charger, 1, carried = true, used = true),
                // sesi 5: botol tidak dicentang
                SessionItemEntity(s.id, botol, 2, carried = s.id != 5L, used = false),
            ) + if (s.id >= 4) listOf(SessionItemEntity(s.id, payung, 3, source = ItemSource.FORGOTTEN, forgotten = true)) else emptyList()
        }
        return ExportSnapshot(
            activities = listOf(ActivityEntity(10, "Kuliah", "🎓")),
            items = listOf(ItemEntity(laptop, "Laptop"), ItemEntity(charger, "Charger"), ItemEntity(botol, "Botol"), ItemEntity(payung, "Payung")),
            activityItems = listOf(ActivityItemEntity(10, laptop, 0), ActivityItemEntity(10, charger, 1), ActivityItemEntity(10, botol, 2)),
            sessions = sessions,
            sessionItems = items,
            suggestions = emptyList(),
        )
    }

    @Test
    fun readinessIgnoresForgottenRows() {
        val s5 = Insights.summaries(snapshot()).getValue(5)
        assertEquals(3, s5.planned)
        assertEquals(2, s5.carried)
        assertEquals(1, s5.forgotten)
        assertEquals(2.0 / 3, s5.readiness!!, 1e-9)
    }

    @Test
    fun analysisMatchesFrequencyAndApriori() {
        val a = Insights.analyze(snapshot(), 10)
        assertEquals(5, a.sessionCount)
        assertTrue(a.aprioriActive)
        val byName = a.items.associateBy { it.name }
        assertEquals(FreqGroup.SERING, byName.getValue("Laptop").group)
        assertEquals(FreqGroup.JARANG, byName.getValue("Botol").group)
        assertTrue(byName.getValue("Botol").suggestRemove)
        assertEquals(2, byName.getValue("Payung").forgotten)
        assertEquals(4.0, a.avgRating!!, 1e-9)
        // 10 dipakai dari 14 dibawa (botol dibawa 4x tidak terpakai)
        assertEquals(10.0 / 14, a.usageRate!!, 1e-9)
        // Laptop dan charger selalu bersama, tapi lift = 1 (dipakai di semua sesi) → bukan aturan.
        assertTrue(a.rules.isEmpty())
    }

    @Test
    fun insightPrefersForgottenItems() {
        val text = Insights.insight(snapshot())!!
        assertTrue(text, text.startsWith("Payung"))
    }

    @Test
    fun emptyDataHasNoStats() {
        val d = Insights.dashboard(ExportSnapshot(emptyList(), emptyList(), emptyList(), emptyList(), emptyList(), emptyList()))
        assertEquals(0, d.sessionsTotal)
        assertNull(d.avgReadiness)
        assertNull(d.insight)
    }
}
