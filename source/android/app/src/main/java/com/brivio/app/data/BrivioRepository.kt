package com.brivio.app.data

import androidx.room.withTransaction
import com.brivio.app.reco.SessionRecord
import com.brivio.app.reco.Thresholds
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import java.util.Calendar

class BrivioRepository(
    private val db: BrivioDatabase,
    /** Dipanggil setelah pengguna menekan Berangkat (menjadwalkan pengingat review). */
    private val onDeparted: (Long) -> Unit = {},
    /** Dipanggil setelah review disimpan atau dilewati (membatalkan pengingat). */
    private val onReviewed: (Long) -> Unit = {},
) {
    private val dao = db.dao()

    // ---- Observasi ----
    fun observeActivities(): Flow<List<ActivityEntity>> = dao.observeActivities()
    fun observeItemCounts(): Flow<List<ActivityCount>> = dao.observeItemCounts()
    fun observeSessionCounts(): Flow<List<ActivityCount>> = dao.observeSessionCounts()
    fun observeAwaitingUsage(): Flow<List<SessionEntity>> = dao.observeAwaitingUsage()
    fun observeHistory(): Flow<List<SessionEntity>> = dao.observeHistory()
    fun observeItems(): Flow<List<ItemEntity>> = dao.observeItems()
    fun observeSession(id: Long): Flow<SessionEntity?> = dao.observeSession(id)
    fun observeSessionItems(id: Long): Flow<List<SessionItemEntity>> = dao.observeSessionItems(id)

    /** Semua data dalam satu aliran; dipakai Dashboard, Kelola Barang, Riwayat, dan Analisis. */
    fun observeSnapshot(): Flow<ExportSnapshot> = combine(
        dao.observeAllActivities(),
        combine(dao.observeItems(), dao.observeAllActivityItems()) { a, b -> a to b },
        dao.observeAllSessions(),
        dao.observeAllSessionItems(),
        dao.observeAllSuggestions(),
    ) { activities, (items, links), sessions, sessionItems, suggestions ->
        ExportSnapshot(activities, items, links, sessions, sessionItems, suggestions)
    }

    suspend fun getActivity(id: Long) = dao.getActivity(id)
    suspend fun getSession(id: Long) = dao.getSession(id)
    suspend fun itemsOf(activityId: Long) = dao.itemsOf(activityId)
    suspend fun sessionItems(sessionId: Long) = dao.sessionItems(sessionId)
    suspend fun allItems() = dao.allItems()

    // ---- Template ----
    suspend fun ensureTemplates() {
        if (dao.countActivities() > 0) return
        db.withTransaction {
            DEFAULT_TEMPLATES.forEachIndexed { index, t ->
                val activityId = dao.insertActivity(
                    ActivityEntity(name = t.name, emoji = t.emoji, createdAt = System.currentTimeMillis() + index),
                )
                t.items.forEachIndexed { pos, name ->
                    dao.insertActivityItem(ActivityItemEntity(activityId, itemIdFor(name), pos))
                }
            }
        }
    }

    // ---- Barang & aktivitas ----
    suspend fun itemIdFor(rawName: String): Long {
        val name = rawName.trim()
        dao.findItemByName(name)?.let { existing ->
            // Barang yang pernah dihapus dipakai lagi: munculkan kembali.
            if (existing.archived) dao.updateItem(existing.copy(archived = false))
            return existing.id
        }
        return dao.insertItem(ItemEntity(name = name))
    }

    // ---- Kelola Barang ----
    sealed interface ItemResult {
        data object Ok : ItemResult
        data class NameTaken(val name: String) : ItemResult
        data object Blank : ItemResult
    }

    /** Tambah barang ke katalog, sekaligus ke aktivitas yang dipilih. */
    suspend fun addCatalogItem(rawName: String, activityIds: Set<Long>): ItemResult = db.withTransaction {
        val name = rawName.trim()
        if (name.isEmpty()) return@withTransaction ItemResult.Blank
        val existing = dao.findItemByName(name)
        if (existing != null && !existing.archived) return@withTransaction ItemResult.NameTaken(existing.name)
        val id = itemIdFor(name)
        activityIds.forEach { addItemToActivity(it, id) }
        ItemResult.Ok
    }

    /** Ubah nama barang dan aktivitas yang memakainya. */
    suspend fun updateCatalogItem(itemId: Long, rawName: String, activityIds: Set<Long>): ItemResult =
        db.withTransaction {
            val name = rawName.trim()
            if (name.isEmpty()) return@withTransaction ItemResult.Blank
            val item = dao.getItem(itemId) ?: return@withTransaction ItemResult.Ok
            val clash = dao.findItemByName(name)
            if (clash != null && clash.id != itemId) return@withTransaction ItemResult.NameTaken(clash.name)
            if (item.name != name) dao.updateItem(item.copy(name = name))
            val current = dao.allActivityItems().filter { it.itemId == itemId }.map { it.activityId }.toSet()
            (current - activityIds).forEach { dao.deleteActivityItem(it, itemId) }
            (activityIds - current).forEach { addItemToActivity(it, itemId) }
            ItemResult.Ok
        }

    /** Hapus barang: dilepas dari semua aktivitas dan disembunyikan; riwayat tetap utuh. */
    suspend fun archiveItem(itemId: Long) = db.withTransaction {
        val item = dao.getItem(itemId) ?: return@withTransaction
        dao.unlinkItem(itemId)
        dao.updateItem(item.copy(archived = true))
    }

    suspend fun saveActivity(activityId: Long?, name: String, emoji: String, itemNames: List<String>): Long =
        db.withTransaction {
            val id = if (activityId == null) {
                dao.insertActivity(ActivityEntity(name = name.trim(), emoji = emoji))
            } else {
                val existing = dao.getActivity(activityId) ?: error("Aktivitas tidak ditemukan")
                dao.updateActivity(existing.copy(name = name.trim(), emoji = emoji))
                activityId
            }
            val wanted = itemNames.map { it.trim() }.filter { it.isNotEmpty() }.distinctBy { it.lowercase() }
            val wantedIds = wanted.map { itemIdFor(it) }
            val current = dao.itemsOf(id).map { it.id }
            (current - wantedIds.toSet()).forEach { dao.deleteActivityItem(id, it) }
            wantedIds.forEachIndexed { pos, itemId ->
                dao.deleteActivityItem(id, itemId)
                dao.insertActivityItem(ActivityItemEntity(id, itemId, pos))
            }
            id
        }

    suspend fun addItemToActivity(activityId: Long, itemId: Long) {
        val pos = dao.maxActivityPosition(activityId) + 1
        dao.insertActivityItem(ActivityItemEntity(activityId, itemId, pos))
    }

    suspend fun removeItemFromActivity(activityId: Long, itemId: Long) = dao.deleteActivityItem(activityId, itemId)

    suspend fun archiveActivity(activityId: Long) {
        val a = dao.getActivity(activityId) ?: return
        dao.updateActivity(a.copy(archived = true))
    }

    // ---- Sesi ----
    /** Mulai (atau lanjutkan) checklist untuk aktivitas. Mengembalikan id sesi. */
    suspend fun startSession(activityId: Long): Long = db.withTransaction {
        dao.openSessionFor(activityId)?.let { return@withTransaction it.id }
        val activity = dao.getActivity(activityId) ?: error("Aktivitas tidak ditemukan")
        val sessionId = dao.insertSession(
            SessionEntity(activityId = activityId, label = activity.name, isQuick = false),
        )
        val items = dao.itemsOf(activityId)
        dao.insertSessionItems(
            items.mapIndexed { pos, item -> SessionItemEntity(sessionId, item.id, pos, source = ItemSource.LIST) },
        )
        sessionId
    }

    suspend fun startQuickSession(label: String): Long =
        dao.insertSession(
            SessionEntity(activityId = null, label = label.ifBlank { "Aktivitas mendadak" }, isQuick = true),
        )

    suspend fun setCarried(sessionId: Long, itemId: Long, carried: Boolean) =
        dao.setCarried(sessionId, itemId, carried)

    /** Tambah barang ke sesi (manual atau dari saran). Mengembalikan id barang. */
    suspend fun addItemToSession(
        sessionId: Long,
        itemId: Long,
        source: String,
        carried: Boolean,
    ) {
        val existing = dao.sessionItems(sessionId).firstOrNull { it.itemId == itemId }
        if (existing != null) {
            if (carried && !existing.carried) dao.setCarried(sessionId, itemId, true)
            return
        }
        val pos = dao.maxSessionPosition(sessionId) + 1
        dao.insertSessionItems(listOf(SessionItemEntity(sessionId, itemId, pos, carried = carried, source = source)))
    }

    suspend fun removeItemFromSession(sessionId: Long, itemId: Long) = dao.deleteSessionItem(sessionId, itemId)

    suspend fun setHistorySize(sessionId: Long, size: Int) {
        val s = dao.getSession(sessionId) ?: return
        if (s.historySize != size) dao.updateSession(s.copy(historySize = size))
    }

    /** Simpan skor saat checklist disusun (untuk evaluasi replay). */
    suspend fun saveScoreSnapshot(sessionId: Long, scores: Map<Long, Pair<Double, String>>) {
        val items = dao.sessionItems(sessionId)
        val updated = items.mapNotNull { si ->
            val (f, group) = scores[si.itemId] ?: return@mapNotNull null
            if (si.fScore == f && si.groupAtTime == group) null else si.copy(fScore = f, groupAtTime = group)
        }
        if (updated.isNotEmpty()) dao.updateSessionItems(updated)
    }

    suspend fun depart(sessionId: Long) {
        db.withTransaction {
            val s = dao.getSession(sessionId) ?: return@withTransaction
            dao.updateSession(s.copy(status = SessionStatus.AWAITING_USAGE, departedAt = System.currentTimeMillis()))
            dao.ignorePendingSuggestions(sessionId)
        }
        onDeparted(sessionId)
    }

    suspend fun cancelSession(sessionId: Long) {
        val s = dao.getSession(sessionId) ?: return
        dao.updateSession(s.copy(status = SessionStatus.CANCELLED))
        dao.ignorePendingSuggestions(sessionId)
    }

    /** Konfirmasi pemakaian: [unusedItemIds] = barang yang dibawa tetapi tidak terpakai. */
    suspend fun confirmUsage(sessionId: Long, unusedItemIds: Set<Long>) = db.withTransaction {
        val s = dao.getSession(sessionId) ?: return@withTransaction
        val items = dao.sessionItems(sessionId)
        dao.updateSessionItems(items.map { it.copy(used = it.carried && it.itemId !in unusedItemIds) })
        dao.updateSession(
            s.copy(status = SessionStatus.DONE, usageConfirmed = true, confirmedAt = System.currentTimeMillis()),
        )
    }

    /**
     * Post-Activity Review. Selain konfirmasi pemakaian, pengguna bisa melaporkan barang yang
     * ketinggalan, memberi nilai kesiapan (1–5), dan catatan. Barang yang ketinggalan bisa
     * langsung ditambahkan ke daftar aktivitas supaya tidak lupa lagi.
     */
    suspend fun submitReview(
        sessionId: Long,
        unusedItemIds: Set<Long>,
        forgottenItemIds: Set<Long>,
        forgottenNewNames: List<String>,
        addForgottenToActivity: Boolean,
        rating: Int?,
        note: String,
    ) {
        submitReviewTx(sessionId, unusedItemIds, forgottenItemIds, forgottenNewNames, addForgottenToActivity, rating, note)
        onReviewed(sessionId)
    }

    private suspend fun submitReviewTx(
        sessionId: Long,
        unusedItemIds: Set<Long>,
        forgottenItemIds: Set<Long>,
        forgottenNewNames: List<String>,
        addForgottenToActivity: Boolean,
        rating: Int?,
        note: String,
    ) = db.withTransaction {
        val s = dao.getSession(sessionId) ?: return@withTransaction
        val items = dao.sessionItems(sessionId)
        dao.updateSessionItems(
            items.map {
                it.copy(
                    used = it.carried && it.itemId !in unusedItemIds,
                    forgotten = !it.carried && it.itemId in forgottenItemIds,
                )
            },
        )
        val inSession = items.map { it.itemId }.toSet()
        val newIds = forgottenNewNames.map { it.trim() }.filter { it.isNotEmpty() }
            .distinctBy { it.lowercase() }
            .map { itemIdFor(it) }
            .filter { it !in inSession }
        var pos = dao.maxSessionPosition(sessionId)
        dao.insertSessionItems(
            newIds.map { SessionItemEntity(sessionId, it, ++pos, source = ItemSource.FORGOTTEN, forgotten = true) },
        )
        if (addForgottenToActivity && s.activityId != null) {
            (forgottenItemIds + newIds).forEach { addItemToActivity(s.activityId, it) }
        }
        dao.updateSession(
            s.copy(
                status = SessionStatus.DONE,
                usageConfirmed = true,
                confirmedAt = System.currentTimeMillis(),
                rating = rating,
                note = note.trim().ifEmpty { null },
            ),
        )
    }

    /** Lewati konfirmasi: barang yang dicentang dianggap dipakai (Bab 5.2). */
    suspend fun skipUsage(sessionId: Long) {
        val s = dao.getSession(sessionId) ?: return
        dao.updateSession(s.copy(status = SessionStatus.DONE, usageConfirmed = false))
        onReviewed(sessionId)
    }

    /** Simpan Quick Checklist sebagai aktivitas baru; sesinya ikut dihitung untuk aktivitas itu. */
    suspend fun saveQuickAsActivity(sessionId: Long, name: String, emoji: String): Long = db.withTransaction {
        val s = dao.getSession(sessionId) ?: error("Sesi tidak ditemukan")
        val carried = dao.sessionItems(sessionId).filter { it.carried }
        val activityId = dao.insertActivity(ActivityEntity(name = name.trim(), emoji = emoji))
        carried.forEachIndexed { pos, si -> dao.insertActivityItem(ActivityItemEntity(activityId, si.itemId, pos)) }
        dao.updateSession(s.copy(activityId = activityId, label = name.trim()))
        activityId
    }

    // ---- Riwayat untuk rekomendasi ----
    suspend fun historyForActivity(activityId: Long, excludeSessionId: Long): List<SessionRecord> =
        toRecords(dao.finishedFor(activityId, excludeSessionId, Thresholds.WINDOW))

    suspend fun historyAll(excludeSessionId: Long): List<SessionRecord> =
        toRecords(dao.finishedAll(excludeSessionId, Thresholds.QUICK_WINDOW))

    // ---- v0.4: pola per hari & jam berangkat rutin ----
    private fun dayOf(t: Long): Int = Calendar.getInstance().apply { timeInMillis = t }.get(Calendar.DAY_OF_WEEK) - 1 // 0 = Minggu

    /** Sesi aktivitas ini yang dimulai di hari (0 = Minggu … 6 = Sabtu) yang sama. */
    suspend fun historyForActivityDay(activityId: Long, day: Int, excludeSessionId: Long): List<SessionRecord> =
        toRecords(dao.finishedForAll(activityId, excludeSessionId).filter { dayOf(it.startedAt) == day }.take(Thresholds.DAY_WINDOW))

    /** Menit-dalam-hari saat Berangkat ditekan, untuk sesi aktivitas ini di hari yang sama. */
    suspend fun departureMinutesForActivityDay(activityId: Long, day: Int): List<Int> =
        dao.finishedForAll(activityId, -1)
            .mapNotNull { it.departedAt }
            .filter { dayOf(it) == day }
            .sortedDescending()
            .take(Thresholds.DAY_WINDOW)
            .map { t -> Calendar.getInstance().apply { timeInMillis = t }.let { it.get(Calendar.HOUR_OF_DAY) * 60 + it.get(Calendar.MINUTE) } }

    suspend fun startedToday(activityId: Long, now: Long = System.currentTimeMillis()): Boolean {
        val midnight = Calendar.getInstance().apply {
            timeInMillis = now; set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
        }.timeInMillis
        return dao.countStartedSince(activityId, midnight) > 0
    }

    suspend fun activeActivities(): List<ActivityEntity> = dao.allActivities().filter { !it.archived }
    suspend fun getItem(id: Long) = dao.getItem(id)

    private suspend fun toRecords(sessions: List<SessionEntity>): List<SessionRecord> {
        if (sessions.isEmpty()) return emptyList()
        val bySession = dao.sessionItemsFor(sessions.map { it.id }).groupBy { it.sessionId }
        return sessions.map { s ->
            val items = bySession[s.id].orEmpty()
            val carried = items.filter { it.carried }.map { it.itemId }.toSet()
            val used = if (s.usageConfirmed) {
                items.filter { it.carried && it.used == true }.map { it.itemId }.toSet()
            } else {
                carried
            }
            SessionRecord(carried, used)
        }
    }

    // ---- Log saran ----
    suspend fun logSuggestion(log: SuggestionLogEntity): Long = dao.insertSuggestion(log)
    suspend fun respondSuggestion(id: Long, response: String) = dao.setSuggestionResponse(id, response)
}

data class ExportSnapshot(
    val activities: List<ActivityEntity>,
    val items: List<ItemEntity>,
    val activityItems: List<ActivityItemEntity>,
    val sessions: List<SessionEntity>,
    val sessionItems: List<SessionItemEntity>,
    val suggestions: List<SuggestionLogEntity>,
)
