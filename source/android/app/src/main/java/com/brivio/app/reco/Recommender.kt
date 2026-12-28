package com.brivio.app.reco

import kotlin.math.ceil

/**
 * Ambang batas sesuai laporan (Bab 5.2, 5.3, 6.6). Semua angka adalah "ambang usulan"
 * dan bisa diubah di satu tempat ini.
 */
object Thresholds {
    /** Hanya 10 sesi terakhir per aktivitas yang dihitung. */
    const val WINDOW = 10
    /** Jendela riwayat lintas aktivitas untuk Quick Checklist. */
    const val QUICK_WINDOW = 30
    /** Pengurutan berdasarkan frekuensi aktif setelah 2 sesi riwayat (mulai sesi ke-3). Diturunkan dari 3 agar personalisasi sudah terasa di awal uji coba 5–7 hari. */
    const val FREQ_MIN_SESSIONS = 2
    /** Saran Apriori aktif setelah 3 sesi riwayat (mulai sesi ke-4). Diturunkan dari 5 agar personalisasi sudah terasa di awal uji coba 5–7 hari. */
    const val APRIORI_MIN_SESSIONS = 3

    const val HIGH = 0.70
    const val LOW = 0.30
    const val REMOVE_W = 0.60
    const val REMOVE_MIN_CARRIED = 3

    const val MIN_SUPPORT = 0.30
    const val MIN_CONFIDENCE = 0.60
    const val MIN_LIFT = 1.0

    /** Batas jumlah saran barang pada Quick Checklist. */
    const val QUICK_MAX_SUGGESTIONS = 8

    // ---- v0.4 (setelah periode uji): pola per hari dan pengingat pagi. Sama dengan versi web. ----
    /** Hanya 5 sesi terakhir di hari yang sama yang dihitung. */
    const val DAY_WINDOW = 5
    /** Minimal 2 sesi di hari yang sama sebelum pola hari / jam rutin dipakai. */
    const val DAY_MIN_SESSIONS = 2
    const val DAY_HIGH = 0.70
    /** F keseluruhan harus di bawah ini supaya barangnya memang khas hari itu. */
    const val DAY_OVERALL_MAX = 0.50
    /** Jam berangkat dianggap rutin bila selisih paling awal–paling akhir ≤ 90 menit. */
    const val ROUTINE_MAX_SPREAD = 90
    /** Pengingat pagi: dari 2 jam sebelum sampai 30 menit sesudah jam biasa. */
    const val ROUTINE_BEFORE = 120
    const val ROUTINE_AFTER = 30
    /** Notifikasi pagi dikirim sekian menit sebelum jam berangkat biasa. */
    const val ROUTINE_NOTIFY_LEAD = 15
}

val HARI = listOf("Minggu", "Senin", "Selasa", "Rabu", "Kamis", "Jumat", "Sabtu")

data class WeekdayHit(val itemId: Long, val fDay: Double, val usedDays: Int, val days: Int, val fOverall: Double)

/**
 * v0.4 — Pola per hari ("Tiap Jumat kamu bawa Flashdisk").
 * F_hari(i) = C_pakai di sesi hari itu / N_hari. Disarankan bila N_hari ≥ DAY_MIN_SESSIONS,
 * F_hari ≥ DAY_HIGH, dan F keseluruhan (10 sesi terakhir) < DAY_OVERALL_MAX.
 */
object WeekdayPattern {
    private const val EPS = 1e-9

    fun isActive(daySessionCount: Int) = daySessionCount >= Thresholds.DAY_MIN_SESSIONS

    fun find(dayHistory: List<SessionRecord>, overallScores: Map<Long, ItemScore>): List<WeekdayHit> {
        val n = dayHistory.size
        if (!isActive(n)) return emptyList()
        return dayHistory.flatMap { it.used }.groupingBy { it }.eachCount()
            .map { (id, c) -> WeekdayHit(id, c.toDouble() / n, c, n, overallScores[id]?.f ?: 0.0) }
            .filter { it.fDay >= Thresholds.DAY_HIGH - EPS && it.fOverall < Thresholds.DAY_OVERALL_MAX - EPS }
            .sortedWith(compareByDescending<WeekdayHit> { it.fDay }.thenBy { it.fOverall })
    }
}

/** v0.4 — Jam berangkat rutin per aktivitas per hari (menit sejak 00.00). */
object RoutineTime {
    /** Median jam berangkat, atau null bila kurang data / tidak rutin. */
    fun usual(minutes: List<Int>): Int? {
        if (minutes.size < Thresholds.DAY_MIN_SESSIONS) return null
        val m = minutes.sorted()
        if (m.last() - m.first() > Thresholds.ROUTINE_MAX_SPREAD) return null
        val mid = m.size / 2
        return if (m.size % 2 == 1) m[mid] else Math.round((m[mid - 1] + m[mid]) / 2.0).toInt()
    }

    fun isDue(usualMinute: Int, nowMinute: Int) =
        nowMinute >= usualMinute - Thresholds.ROUTINE_BEFORE && nowMinute <= usualMinute + Thresholds.ROUTINE_AFTER
}

/** Satu sesi checklist yang sudah selesai = satu transaksi. */
data class SessionRecord(
    val carried: Set<Long>,
    /** Barang yang dipakai. Jika konfirmasi dilewati, sama dengan [carried]. */
    val used: Set<Long>,
)

enum class FreqGroup { SERING, KADANG, JARANG }

data class ItemScore(
    val itemId: Long,
    /** F(i,a) = C_pakai / N */
    val f: Double,
    /** W(i,a) = (C_bawa - C_pakai) / C_bawa */
    val w: Double,
    val usedCount: Int,
    val carriedCount: Int,
    val sessions: Int,
) {
    val group: FreqGroup
        get() = when {
            f >= Thresholds.HIGH - EPS -> FreqGroup.SERING
            f >= Thresholds.LOW - EPS -> FreqGroup.KADANG
            else -> FreqGroup.JARANG
        }

    val suggestRemove: Boolean
        get() = carriedCount >= Thresholds.REMOVE_MIN_CARRIED && w >= Thresholds.REMOVE_W - EPS

    private companion object {
        const val EPS = 1e-9
    }
}

object FrequencyScorer {

    /** [history] harus urut dari sesi terbaru; hanya [Thresholds.WINDOW] sesi pertama yang dipakai. */
    fun window(history: List<SessionRecord>, size: Int = Thresholds.WINDOW): List<SessionRecord> =
        history.take(size)

    fun isActive(sessionCount: Int): Boolean = sessionCount >= Thresholds.FREQ_MIN_SESSIONS

    fun score(history: List<SessionRecord>, itemIds: Collection<Long>): Map<Long, ItemScore> {
        val n = history.size
        return itemIds.distinct().associateWith { id ->
            val carried = history.count { id in it.carried }
            val usedAndCarried = history.count { id in it.carried && id in it.used }
            ItemScore(
                itemId = id,
                f = if (n == 0) 0.0 else usedAndCarried.toDouble() / n,
                w = if (carried == 0) 0.0 else (carried - usedAndCarried).toDouble() / carried,
                usedCount = usedAndCarried,
                carriedCount = carried,
                sessions = n,
            )
        }
    }

    /** Urut: Sering → Kadang → Jarang, lalu F menurun. Urutan asli dipertahankan bila seri. */
    fun order(itemIds: List<Long>, scores: Map<Long, ItemScore>): List<Long> =
        itemIds.sortedWith(
            compareBy<Long> { scores[it]?.group?.ordinal ?: FreqGroup.JARANG.ordinal }
                .thenByDescending { scores[it]?.f ?: 0.0 },
        )
}

data class Rule(
    val antecedent: Set<Long>,
    val consequent: Long,
    val support: Double,
    val confidence: Double,
    val lift: Double,
)

object Apriori {
    private const val EPS = 1e-9

    fun isActive(sessionCount: Int): Boolean = sessionCount >= Thresholds.APRIORI_MIN_SESSIONS

    /** Mengembalikan semua frequent itemset beserta jumlah transaksi yang memuatnya. */
    fun frequentItemsets(transactions: List<Set<Long>>, minSupport: Double): Map<Set<Long>, Int> {
        val n = transactions.size
        if (n == 0) return emptyMap()
        val minCount = maxOf(1, ceil(minSupport * n - EPS).toInt())

        val result = mutableMapOf<Set<Long>, Int>()
        var current: Map<Set<Long>, Int> = transactions
            .flatMap { it }
            .groupingBy { it }
            .eachCount()
            .filterValues { it >= minCount }
            .mapKeys { setOf(it.key) }

        var k = 1
        while (current.isNotEmpty()) {
            result.putAll(current)
            k++
            val prev = current.keys.toList()
            val candidates = mutableSetOf<Set<Long>>()
            for (i in prev.indices) {
                for (j in i + 1 until prev.size) {
                    val union = prev[i] union prev[j]
                    // Prinsip Apriori: semua subset (k-1) dari kandidat harus frequent.
                    if (union.size == k && union.all { x -> (union - x) in current }) {
                        candidates += union
                    }
                }
            }
            current = candidates
                .associateWith { c -> transactions.count { it.containsAll(c) } }
                .filterValues { it >= minCount }
        }
        return result
    }

    fun rules(
        transactions: List<Set<Long>>,
        minSupport: Double = Thresholds.MIN_SUPPORT,
        minConfidence: Double = Thresholds.MIN_CONFIDENCE,
        minLift: Double = Thresholds.MIN_LIFT,
    ): List<Rule> {
        val n = transactions.size.toDouble()
        if (n == 0.0) return emptyList()
        val frequent = frequentItemsets(transactions, minSupport)
        val rules = mutableListOf<Rule>()
        for ((itemset, count) in frequent) {
            if (itemset.size < 2) continue
            for (y in itemset) {
                val x = itemset - y
                val countX = frequent[x] ?: continue
                val countY = frequent[setOf(y)] ?: continue
                val support = count / n
                val confidence = count.toDouble() / countX
                val lift = confidence / (countY / n)
                if (confidence >= minConfidence - EPS && lift > minLift + EPS) {
                    rules += Rule(x, y, support, confidence, lift)
                }
            }
        }
        return rules.sortedWith(compareByDescending<Rule> { it.confidence }.thenByDescending { it.lift })
    }

    /**
     * Saran "Biasanya kamu juga membawa …": aturan yang antecedent-nya sudah dicentang
     * dan consequent-nya belum. Satu saran terbaik per barang.
     */
    fun suggestionsFor(checked: Set<Long>, rules: List<Rule>, exclude: Set<Long> = emptySet()): List<Rule> =
        rules.asSequence()
            .filter { checked.containsAll(it.antecedent) && it.consequent !in checked && it.consequent !in exclude }
            .groupBy { it.consequent }
            .map { (_, rs) -> rs.maxWith(compareBy<Rule> { it.confidence }.thenBy { it.lift }) }
            .sortedWith(compareByDescending<Rule> { it.confidence }.thenByDescending { it.lift })
}
