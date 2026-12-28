package com.brivio.app.analysis

import com.brivio.app.data.ExportSnapshot
import com.brivio.app.data.ItemSource
import com.brivio.app.data.SessionEntity
import com.brivio.app.data.SessionStatus
import com.brivio.app.data.SuggestionResponse
import com.brivio.app.data.SuggestionType
import com.brivio.app.reco.Apriori
import com.brivio.app.reco.FreqGroup
import com.brivio.app.reco.FrequencyScorer
import com.brivio.app.reco.Rule
import com.brivio.app.reco.SessionRecord
import com.brivio.app.reco.Thresholds

/** Ringkasan satu sesi untuk Riwayat, Dashboard, dan Analisis. */
data class SessionSummary(
    val session: SessionEntity,
    /** Barang yang direncanakan di checklist (tidak termasuk yang baru dilaporkan ketinggalan). */
    val planned: Int,
    val carried: Int,
    /** Barang yang dipakai; null jika belum/tidak dikonfirmasi. */
    val used: Int?,
    val forgotten: Int,
) {
    val readiness: Double? get() = if (planned == 0) null else carried.toDouble() / planned
    val finished: Boolean get() = session.status == SessionStatus.AWAITING_USAGE || session.status == SessionStatus.DONE
}

/** Statistik satu barang di semua sesi (Kelola Barang). */
data class ItemStat(
    val itemId: Long,
    val name: String,
    val activityIds: List<Long>,
    val carried: Int,
    val used: Int,
    val forgotten: Int,
)

data class ItemPattern(
    val itemId: Long,
    val name: String,
    val f: Double,
    val w: Double,
    val group: FreqGroup,
    val carried: Int,
    val used: Int,
    val forgotten: Int,
    val suggestRemove: Boolean,
)

data class NamedRule(
    val antecedent: List<String>,
    val consequent: String,
    val support: Double,
    val confidence: Double,
    val lift: Double,
)

data class SuggestionStat(val type: String, val accepted: Int, val ignored: Int) {
    val answered: Int get() = accepted + ignored
    val rate: Double? get() = if (answered == 0) null else accepted.toDouble() / answered
}

data class Analysis(
    /** Sesi selesai yang masuk jendela analisis (terbaru dulu). */
    val sessionCount: Int,
    val confirmedCount: Int,
    val avgReadiness: Double?,
    val avgRating: Double?,
    /** Barang terpakai ÷ barang dibawa, hanya sesi yang dikonfirmasi. */
    val usageRate: Double?,
    val forgottenTotal: Int,
    /** Kesiapan per sesi, urut lama → baru (maks. 10). */
    val readinessTrend: List<Double>,
    val items: List<ItemPattern>,
    val rules: List<NamedRule>,
    val freqActive: Boolean,
    val aprioriActive: Boolean,
    val suggestions: List<SuggestionStat>,
    val mostForgotten: List<Pair<String, Int>>,
)

data class DashboardStats(
    val sessionsThisWeek: Int,
    val sessionsTotal: Int,
    val avgReadiness: Double?,
    val usageRate: Double?,
    val insight: String?,
    val inProgress: List<SessionSummary>,
)

object Insights {
    private const val WEEK_MS = 7L * 24 * 60 * 60 * 1000

    fun summaries(data: ExportSnapshot): Map<Long, SessionSummary> {
        val bySession = data.sessionItems.groupBy { it.sessionId }
        return data.sessions.associate { s ->
            val items = bySession[s.id].orEmpty()
            val plannedRows = items.filter { it.source != ItemSource.FORGOTTEN }
            val carried = items.count { it.carried }
            val used = if (s.usageConfirmed) items.count { it.carried && it.used == true } else null
            s.id to SessionSummary(
                session = s,
                planned = plannedRows.size,
                carried = carried,
                used = used,
                forgotten = items.count { it.forgotten },
            )
        }
    }

    /** Sesi selesai, terbaru dulu. [activityId] null = semua aktivitas. */
    private fun finished(data: ExportSnapshot, activityId: Long?): List<SessionEntity> =
        data.sessions
            .filter { it.status == SessionStatus.AWAITING_USAGE || it.status == SessionStatus.DONE }
            .filter { activityId == null || it.activityId == activityId }
            .sortedByDescending { it.startedAt }

    /** Sama dengan dasar rekomendasi: jika konfirmasi dilewati, barang dibawa dianggap dipakai. */
    private fun records(data: ExportSnapshot, sessions: List<SessionEntity>): List<SessionRecord> {
        val bySession = data.sessionItems.groupBy { it.sessionId }
        return sessions.map { s ->
            val items = bySession[s.id].orEmpty()
            val carried = items.filter { it.carried }.map { it.itemId }.toSet()
            val used = if (s.usageConfirmed) items.filter { it.carried && it.used == true }.map { it.itemId }.toSet() else carried
            SessionRecord(carried, used)
        }
    }

    fun itemStats(data: ExportSnapshot): List<ItemStat> {
        val finishedIds = finished(data, null).map { it.id }.toSet()
        val confirmed = data.sessions.filter { it.usageConfirmed }.map { it.id }.toSet()
        val rows = data.sessionItems.filter { it.sessionId in finishedIds }.groupBy { it.itemId }
        val links = data.activityItems.groupBy { it.itemId }
        val activeActivities = data.activities.filter { !it.archived }.map { it.id }.toSet()
        return data.items.filter { !it.archived }.map { item ->
            val r = rows[item.id].orEmpty()
            ItemStat(
                itemId = item.id,
                name = item.name,
                activityIds = links[item.id].orEmpty().map { it.activityId }.filter { it in activeActivities },
                carried = r.count { it.carried },
                used = r.count { it.carried && (it.sessionId !in confirmed || it.used == true) },
                forgotten = r.count { it.forgotten },
            )
        }.sortedBy { it.name.lowercase() }
    }

    fun dashboard(data: ExportSnapshot, now: Long = System.currentTimeMillis()): DashboardStats {
        val sums = summaries(data)
        val done = finished(data, null)
        val recent = done.take(Thresholds.WINDOW).mapNotNull { sums[it.id] }
        val readiness = recent.mapNotNull { it.readiness }
        val confirmed = recent.filter { it.used != null && it.carried > 0 }
        val inProgress = data.sessions
            .filter { it.status == SessionStatus.CHECKING }
            .sortedByDescending { it.startedAt }
            .mapNotNull { sums[it.id] }
            .filter { it.planned > 0 || it.session.isQuick }
        return DashboardStats(
            sessionsThisWeek = done.count { (it.departedAt ?: it.startedAt) >= now - WEEK_MS },
            sessionsTotal = done.size,
            avgReadiness = readiness.takeIf { it.isNotEmpty() }?.average(),
            usageRate = confirmed.takeIf { it.isNotEmpty() }?.let { c -> c.sumOf { it.used!! }.toDouble() / c.sumOf { it.carried } },
            insight = insight(data),
            inProgress = inProgress,
        )
    }

    /** Satu kalimat temuan paling berguna untuk Dashboard. */
    fun insight(data: ExportSnapshot): String? {
        val stats = itemStats(data)
        stats.filter { it.forgotten >= 2 }.maxByOrNull { it.forgotten }?.let {
            return "${it.name} sudah ${it.forgotten} kali ketinggalan. Pastikan ada di daftar aktivitasmu."
        }
        stats.filter { it.carried >= Thresholds.REMOVE_MIN_CARRIED }
            .map { it to (it.carried - it.used).toDouble() / it.carried }
            .filter { it.second >= Thresholds.REMOVE_W - 1e-9 }
            .maxByOrNull { it.second }
            ?.let { (s, _) -> return "${s.name} dibawa ${s.carried} kali tapi cuma dipakai ${s.used} kali." }
        stats.filter { it.used >= 3 }.maxByOrNull { it.used }?.let {
            return "${it.name} jadi barang yang paling sering kamu pakai (${it.used} kali)."
        }
        return null
    }

    /** Analisis personal untuk satu aktivitas, atau semua aktivitas jika [activityId] null. */
    fun analyze(data: ExportSnapshot, activityId: Long?): Analysis {
        val sums = summaries(data)
        val window = if (activityId == null) Thresholds.QUICK_WINDOW else Thresholds.WINDOW
        val sessions = finished(data, activityId).take(window)
        val history = records(data, sessions)
        val names = data.items.associate { it.id to it.name }
        val archived = data.items.filter { it.archived }.map { it.id }.toSet()
        val n = sessions.size
        val summ = sessions.mapNotNull { sums[it.id] }
        val confirmed = summ.filter { it.used != null && it.carried > 0 }

        val sessionIds = sessions.map { it.id }.toSet()
        val forgottenCounts = data.sessionItems
            .filter { it.sessionId in sessionIds && it.forgotten }
            .groupingBy { it.itemId }.eachCount()

        val universe = buildSet {
            history.forEach { addAll(it.carried) }
            addAll(forgottenCounts.keys)
            if (activityId != null) data.activityItems.filter { it.activityId == activityId }.forEach { add(it.itemId) }
        } - archived
        val scores = FrequencyScorer.score(history, universe)
        val items = scores.values.map { sc ->
            ItemPattern(
                itemId = sc.itemId,
                name = names[sc.itemId] ?: "?",
                f = sc.f,
                w = sc.w,
                group = sc.group,
                carried = sc.carriedCount,
                used = sc.usedCount,
                forgotten = forgottenCounts[sc.itemId] ?: 0,
                suggestRemove = sc.suggestRemove,
            )
        }.sortedWith(compareBy<ItemPattern> { it.group.ordinal }.thenByDescending { it.f }.thenBy { it.name.lowercase() })

        val aprioriActive = Apriori.isActive(n)
        val rules: List<Rule> = if (aprioriActive) Apriori.rules(history.map { it.used }) else emptyList()

        val suggestions = data.suggestions
            .filter { it.sessionId in sessionIds && it.response != SuggestionResponse.SHOWN }
            .groupBy { it.type }
        val suggestionStats = listOf(SuggestionType.APRIORI, SuggestionType.REMOVE, SuggestionType.QUICK).map { t ->
            val logs = suggestions[t].orEmpty()
            SuggestionStat(
                t,
                logs.count { it.response == SuggestionResponse.ACCEPTED },
                logs.count { it.response == SuggestionResponse.IGNORED },
            )
        }

        return Analysis(
            sessionCount = n,
            confirmedCount = sessions.count { it.usageConfirmed },
            avgReadiness = summ.mapNotNull { it.readiness }.takeIf { it.isNotEmpty() }?.average(),
            avgRating = sessions.mapNotNull { it.rating }.takeIf { it.isNotEmpty() }?.average(),
            usageRate = confirmed.takeIf { it.isNotEmpty() }?.let { c -> c.sumOf { it.used!! }.toDouble() / c.sumOf { it.carried } },
            forgottenTotal = forgottenCounts.values.sum(),
            readinessTrend = summ.take(Thresholds.WINDOW).mapNotNull { it.readiness }.reversed(),
            items = items,
            rules = rules.filter { r -> r.consequent !in archived && r.antecedent.none { it in archived } }.map { r ->
                NamedRule(
                    antecedent = r.antecedent.mapNotNull { names[it] }.sorted(),
                    consequent = names[r.consequent] ?: "?",
                    support = r.support,
                    confidence = r.confidence,
                    lift = r.lift,
                )
            },
            freqActive = FrequencyScorer.isActive(n),
            aprioriActive = aprioriActive,
            suggestions = suggestionStats,
            mostForgotten = forgottenCounts.entries
                .filter { it.key !in archived }
                .sortedByDescending { it.value }
                .take(5)
                .map { (names[it.key] ?: "?") to it.value },
        )
    }
}
