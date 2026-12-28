package com.brivio.app.ui.checklist

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.brivio.app.data.BrivioRepository
import com.brivio.app.data.ItemEntity
import com.brivio.app.data.ItemSource
import com.brivio.app.data.SessionEntity
import com.brivio.app.data.SessionItemEntity
import com.brivio.app.data.SessionStatus
import com.brivio.app.data.SuggestionLogEntity
import com.brivio.app.data.SuggestionResponse
import com.brivio.app.data.SuggestionType
import com.brivio.app.reco.Apriori
import com.brivio.app.reco.FrequencyScorer
import com.brivio.app.reco.ItemScore
import com.brivio.app.reco.Rule
import com.brivio.app.reco.SessionRecord
import com.brivio.app.reco.HARI
import com.brivio.app.reco.Thresholds
import com.brivio.app.reco.WeekdayHit
import com.brivio.app.reco.WeekdayPattern
import java.util.Calendar
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class ChecklistRow(
    val itemId: Long,
    val name: String,
    val carried: Boolean,
    val source: String,
    val score: ItemScore?,
)

data class AprioriSuggestion(
    val logId: Long,
    val itemId: Long,
    val itemName: String,
    val becauseNames: List<String>,
    val confidence: Double,
)

data class RemoveSuggestion(
    val logId: Long,
    val itemId: Long,
    val itemName: String,
    val usedCount: Int,
    val carriedCount: Int,
)

/** v0.4 — "Tiap Jumat kamu bawa Flashdisk". */
data class WeekdaySuggestion(
    val logId: Long,
    val itemId: Long,
    val itemName: String,
    val dayName: String,
    val usedDays: Int,
    val days: Int,
)

data class QuickSuggestion(val itemId: Long, val name: String, val usedCount: Int, val sessions: Int)

data class ChecklistUiState(
    val loading: Boolean = true,
    val title: String = "",
    val emoji: String = "⚡",
    val isQuick: Boolean = false,
    val activityId: Long? = null,
    val status: String = SessionStatus.CHECKING,
    val historySize: Int = 0,
    val personalized: Boolean = false,
    val aprioriActive: Boolean = false,
    val rows: List<ChecklistRow> = emptyList(),
    val weekday: WeekdaySuggestion? = null,
    val apriori: AprioriSuggestion? = null,
    val remove: RemoveSuggestion? = null,
    val quickSuggestions: List<QuickSuggestion> = emptyList(),
    val catalog: List<String> = emptyList(),
) {
    val checkedCount: Int get() = rows.count { it.carried }
    val total: Int get() = rows.size
}

class ChecklistViewModel(
    private val repo: BrivioRepository,
    private val sessionId: Long,
) : ViewModel() {

    private val _state = MutableStateFlow(ChecklistUiState())
    val state: StateFlow<ChecklistUiState> = _state.asStateFlow()

    // Dihitung sekali di awal sesi: riwayat tidak berubah selama checklist diisi.
    private var history: List<SessionRecord> = emptyList()
    private var scores: Map<Long, ItemScore> = emptyMap()
    private var rules: List<Rule> = emptyList()
    private var weekdayHits: List<WeekdayHit> = emptyList()
    private var day: Int = 0
    private var session: SessionEntity? = null
    private var editable = true

    // Log saran per barang dalam sesi ini (itemId -> id log), dan saran yang sudah ditolak.
    private val aprioriLogs = mutableMapOf<Long, Long>()
    private val removeLogs = mutableMapOf<Long, Long>()
    private val quickLogs = mutableMapOf<Long, Long>()
    private val dismissedApriori = mutableSetOf<Long>()
    private val dismissedRemove = mutableSetOf<Long>()
    private val weekdayLogs = mutableMapOf<Long, Long>()
    private val dismissedWeekday = mutableSetOf<Long>()

    init {
        viewModelScope.launch { load() }
    }

    private suspend fun load() {
        val s = repo.getSession(sessionId) ?: return
        session = s
        val activity = s.activityId?.let { repo.getActivity(it) }
        // Sesi lama yang dibuka dari Riwayat hanya ditampilkan: tidak menghitung ulang
        // skor, tidak menimpa snapshot, dan tidak mencatat saran baru.
        editable = s.status == SessionStatus.CHECKING
        val useGlobal = s.isQuick || s.activityId == null
        history = when {
            !editable -> emptyList()
            useGlobal -> repo.historyAll(sessionId)
            else -> repo.historyForActivity(s.activityId!!, sessionId)
        }
        val n = if (editable) history.size else s.historySize
        if (editable) repo.setHistorySize(sessionId, n)

        val universe = buildSet {
            history.forEach { addAll(it.carried) }
            repo.sessionItems(sessionId).forEach { add(it.itemId) }
        }
        scores = FrequencyScorer.score(history, universe)
        // Transaksi Apriori = barang yang benar-benar dipakai (sama dengan dasar skor F),
        // supaya barang yang selalu dibawa tapi tidak terpakai tidak ikut disarankan.
        rules = if (editable && Apriori.isActive(n)) Apriori.rules(history.map { it.used }) else emptyList()
        if (editable && FrequencyScorer.isActive(n)) snapshotScores()
        // v0.4 — pola per hari, hanya untuk aktivitas (bukan Quick Checklist).
        day = Calendar.getInstance().apply { timeInMillis = s.startedAt }.get(Calendar.DAY_OF_WEEK) - 1
        weekdayHits = if (editable && !useGlobal) {
            WeekdayPattern.find(repo.historyForActivityDay(s.activityId!!, day, sessionId), scores)
        } else {
            emptyList()
        }

        _state.update {
            it.copy(
                title = activity?.name ?: s.label,
                emoji = activity?.emoji ?: "⚡",
                isQuick = s.isQuick,
                activityId = s.activityId,
                historySize = n,
                personalized = editable && FrequencyScorer.isActive(n),
                aprioriActive = Apriori.isActive(n),
            )
        }

        combine(
            repo.observeSessionItems(sessionId),
            repo.observeItems(),
            repo.observeSession(sessionId),
        ) { items, catalog, sess -> Triple(items, catalog, sess) }
            .collect { (items, catalog, sess) -> rebuild(items, catalog, sess) }
    }

    private suspend fun rebuild(items: List<SessionItemEntity>, catalog: List<ItemEntity>, sess: SessionEntity?) {
        val names = catalog.associate { it.id to it.name }
        // Barang yang dihapus di Kelola Barang tidak disarankan lagi.
        val archived = catalog.filter { it.archived }.map { it.id }.toSet()
        val st = _state.value
        val personalized = st.personalized

        val ordered = if (personalized) {
            val byId = items.associateBy { it.itemId }
            FrequencyScorer.order(items.map { it.itemId }, scores).map { byId.getValue(it) }
        } else {
            items
        }
        val rows = ordered.map { si ->
            ChecklistRow(
                itemId = si.itemId,
                name = names[si.itemId] ?: "?",
                carried = si.carried,
                source = si.source,
                score = if (personalized) scores[si.itemId] else null,
            )
        }
        val inSession = items.map { it.itemId }.toSet()
        val checked = items.filter { it.carried }.map { it.itemId }.toSet()

        // v0.4 — saran pola hari: satu saran, barang yang belum dicentang.
        val weekday = weekdayHits
            .firstOrNull { it.itemId !in checked && it.itemId !in archived && it.itemId !in dismissedWeekday && names.containsKey(it.itemId) }
            ?.let { h ->
                val logId = weekdayLogs.getOrPut(h.itemId) {
                    repo.logSuggestion(
                        SuggestionLogEntity(sessionId = sessionId, itemId = h.itemId, type = SuggestionType.WEEKDAY, confidence = h.fDay),
                    )
                }
                WeekdaySuggestion(logId, h.itemId, names.getValue(h.itemId), HARI[day], h.usedDays, h.days)
            }

        // Saran Apriori: "Biasanya kamu juga membawa …"
        val aprioriRule = Apriori.suggestionsFor(checked, rules, exclude = dismissedApriori + archived).firstOrNull()
        val apriori = aprioriRule?.let { r ->
            val logId = aprioriLogs.getOrPut(r.consequent) {
                repo.logSuggestion(
                    SuggestionLogEntity(
                        sessionId = sessionId,
                        itemId = r.consequent,
                        type = SuggestionType.APRIORI,
                        antecedent = r.antecedent.sorted().joinToString(";"),
                        confidence = r.confidence,
                        lift = r.lift,
                    ),
                )
            }
            AprioriSuggestion(logId, r.consequent, names[r.consequent] ?: "?", r.antecedent.mapNotNull { names[it] }, r.confidence)
        }

        // Saran hapus: barang yang sering dibawa tapi jarang dipakai (W ≥ 0,60).
        val remove = if (editable && personalized && !st.isQuick && st.activityId != null) {
            items.asSequence()
                .mapNotNull { scores[it.itemId] }
                .filter { it.suggestRemove && it.itemId !in dismissedRemove }
                .maxByOrNull { it.w }
                ?.let { sc ->
                    val logId = removeLogs.getOrPut(sc.itemId) {
                        repo.logSuggestion(
                            SuggestionLogEntity(sessionId = sessionId, itemId = sc.itemId, type = SuggestionType.REMOVE),
                        )
                    }
                    RemoveSuggestion(logId, sc.itemId, names[sc.itemId] ?: "?", sc.usedCount, sc.carriedCount)
                }
        } else {
            null
        }

        // Quick Checklist: barang yang paling sering dipakai di semua aktivitas.
        val quick = if (editable && st.isQuick && personalized) {
            scores.values
                .filter { it.f >= Thresholds.LOW - 1e-9 && it.itemId !in inSession && it.itemId !in archived && names.containsKey(it.itemId) }
                .sortedByDescending { it.f }
                .take(Thresholds.QUICK_MAX_SUGGESTIONS)
                .map { sc ->
                    quickLogs.getOrPut(sc.itemId) {
                        repo.logSuggestion(
                            SuggestionLogEntity(sessionId = sessionId, itemId = sc.itemId, type = SuggestionType.QUICK),
                        )
                    }
                    QuickSuggestion(sc.itemId, names.getValue(sc.itemId), sc.usedCount, sc.sessions)
                }
        } else {
            emptyList()
        }

        _state.update {
            it.copy(
                loading = false,
                status = sess?.status ?: it.status,
                rows = rows,
                weekday = weekday,
                apriori = apriori,
                remove = remove,
                quickSuggestions = quick,
                catalog = catalog.filter { c -> !c.archived }.map { c -> c.name },
            )
        }
    }

    private suspend fun snapshotScores() {
        repo.saveScoreSnapshot(sessionId, scores.mapValues { (_, s) -> s.f to s.group.name })
    }

    // ---- Aksi pengguna ----

    fun toggle(itemId: Long, carried: Boolean) {
        viewModelScope.launch { repo.setCarried(sessionId, itemId, carried) }
    }

    fun acceptApriori() {
        val sug = _state.value.apriori ?: return
        viewModelScope.launch {
            repo.respondSuggestion(sug.logId, SuggestionResponse.ACCEPTED)
            dismissedApriori += sug.itemId
            repo.addItemToSession(sessionId, sug.itemId, ItemSource.APRIORI, carried = true)
            _state.value.activityId?.let { aid ->
                if (!_state.value.isQuick && repo.itemsOf(aid).none { it.id == sug.itemId }) {
                    repo.addItemToActivity(aid, sug.itemId)
                }
            }
        }
    }

    fun acceptWeekday() {
        val sug = _state.value.weekday ?: return
        viewModelScope.launch {
            repo.respondSuggestion(sug.logId, SuggestionResponse.ACCEPTED)
            dismissedWeekday += sug.itemId
            // Khas hari tertentu: hanya masuk checklist hari ini, tidak ditambahkan permanen ke aktivitas.
            repo.addItemToSession(sessionId, sug.itemId, ItemSource.WEEKDAY, carried = true)
        }
    }

    fun dismissWeekday() {
        val sug = _state.value.weekday ?: return
        viewModelScope.launch {
            dismissedWeekday += sug.itemId
            repo.respondSuggestion(sug.logId, SuggestionResponse.IGNORED)
            forceRebuild()
        }
    }

    fun dismissApriori() {
        val sug = _state.value.apriori ?: return
        viewModelScope.launch {
            dismissedApriori += sug.itemId
            repo.respondSuggestion(sug.logId, SuggestionResponse.IGNORED)
            forceRebuild()
        }
    }

    fun acceptRemove() {
        val sug = _state.value.remove ?: return
        val aid = _state.value.activityId ?: return
        viewModelScope.launch {
            dismissedRemove += sug.itemId
            repo.respondSuggestion(sug.logId, SuggestionResponse.ACCEPTED)
            repo.removeItemFromActivity(aid, sug.itemId)
            repo.removeItemFromSession(sessionId, sug.itemId)
        }
    }

    fun dismissRemove() {
        val sug = _state.value.remove ?: return
        viewModelScope.launch {
            dismissedRemove += sug.itemId
            repo.respondSuggestion(sug.logId, SuggestionResponse.IGNORED)
            forceRebuild()
        }
    }

    fun acceptQuick(itemId: Long) {
        viewModelScope.launch {
            quickLogs[itemId]?.let { repo.respondSuggestion(it, SuggestionResponse.ACCEPTED) }
            repo.addItemToSession(sessionId, itemId, ItemSource.QUICK_SUGGEST, carried = true)
        }
    }

    fun addManual(name: String, saveToActivity: Boolean) {
        val clean = name.trim()
        if (clean.isEmpty()) return
        viewModelScope.launch {
            val itemId = repo.itemIdFor(clean)
            repo.addItemToSession(sessionId, itemId, ItemSource.MANUAL, carried = true)
            val aid = _state.value.activityId
            if (saveToActivity && aid != null && !_state.value.isQuick) repo.addItemToActivity(aid, itemId)
        }
    }

    fun removeRow(itemId: Long) {
        viewModelScope.launch { repo.removeItemFromSession(sessionId, itemId) }
    }

    fun depart(onDone: () -> Unit) {
        viewModelScope.launch {
            if (_state.value.personalized) snapshotScores()
            repo.depart(sessionId)
            onDone()
        }
    }

    fun cancel(onDone: () -> Unit) {
        viewModelScope.launch {
            repo.cancelSession(sessionId)
            onDone()
        }
    }

    fun saveQuickAsActivity(name: String, emoji: String, onDone: () -> Unit) {
        viewModelScope.launch {
            repo.saveQuickAsActivity(sessionId, name, emoji)
            onDone()
        }
    }

    /** Memaksa saran dihitung ulang setelah saran ditolak (data sesi tidak berubah). */
    private suspend fun forceRebuild() {
        rebuild(repo.sessionItems(sessionId), repo.allItems(), repo.getSession(sessionId))
    }
}
