package com.brivio.app.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface BrivioDao {

    // ---- Aktivitas ----
    @Query("SELECT * FROM activities WHERE archived = 0 ORDER BY createdAt, id")
    fun observeActivities(): Flow<List<ActivityEntity>>

    @Query("SELECT * FROM activities")
    suspend fun allActivities(): List<ActivityEntity>

    @Query("SELECT * FROM activities WHERE id = :id")
    suspend fun getActivity(id: Long): ActivityEntity?

    @Insert
    suspend fun insertActivity(activity: ActivityEntity): Long

    @Update
    suspend fun updateActivity(activity: ActivityEntity)

    @Query("SELECT COUNT(*) FROM activities")
    suspend fun countActivities(): Int

    // ---- Barang ----
    @Query("SELECT * FROM items WHERE name = :name COLLATE NOCASE LIMIT 1")
    suspend fun findItemByName(name: String): ItemEntity?

    @Insert
    suspend fun insertItem(item: ItemEntity): Long

    @Query("SELECT * FROM items ORDER BY name COLLATE NOCASE")
    fun observeItems(): Flow<List<ItemEntity>>

    @Query("SELECT * FROM items")
    suspend fun allItems(): List<ItemEntity>

    @Query("SELECT * FROM items WHERE id = :id")
    suspend fun getItem(id: Long): ItemEntity?

    @Update
    suspend fun updateItem(item: ItemEntity)

    @Query("DELETE FROM activity_items WHERE itemId = :itemId")
    suspend fun unlinkItem(itemId: Long)

    // ---- Barang per aktivitas ----
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertActivityItem(link: ActivityItemEntity)

    @Query("DELETE FROM activity_items WHERE activityId = :activityId AND itemId = :itemId")
    suspend fun deleteActivityItem(activityId: Long, itemId: Long)

    @Query(
        "SELECT i.* FROM items i JOIN activity_items ai ON ai.itemId = i.id " +
            "WHERE ai.activityId = :activityId ORDER BY ai.position, i.id",
    )
    suspend fun itemsOf(activityId: Long): List<ItemEntity>

    @Query("SELECT COALESCE(MAX(position), -1) FROM activity_items WHERE activityId = :activityId")
    suspend fun maxActivityPosition(activityId: Long): Int

    @Query("SELECT activityId, COUNT(*) AS cnt FROM activity_items GROUP BY activityId")
    fun observeItemCounts(): Flow<List<ActivityCount>>

    @Query("SELECT * FROM activity_items")
    suspend fun allActivityItems(): List<ActivityItemEntity>

    // ---- Observasi semua data (Dashboard, Kelola Barang, Riwayat, Analisis) ----
    @Query("SELECT * FROM activities")
    fun observeAllActivities(): Flow<List<ActivityEntity>>

    @Query("SELECT * FROM activity_items")
    fun observeAllActivityItems(): Flow<List<ActivityItemEntity>>

    @Query("SELECT * FROM sessions ORDER BY id")
    fun observeAllSessions(): Flow<List<SessionEntity>>

    @Query("SELECT * FROM session_items ORDER BY sessionId, position")
    fun observeAllSessionItems(): Flow<List<SessionItemEntity>>

    @Query("SELECT * FROM suggestion_logs ORDER BY id")
    fun observeAllSuggestions(): Flow<List<SuggestionLogEntity>>

    // ---- Sesi ----
    @Insert
    suspend fun insertSession(session: SessionEntity): Long

    @Update
    suspend fun updateSession(session: SessionEntity)

    @Query("SELECT * FROM sessions WHERE id = :id")
    suspend fun getSession(id: Long): SessionEntity?

    @Query("SELECT * FROM sessions WHERE id = :id")
    fun observeSession(id: Long): Flow<SessionEntity?>

    @Query("SELECT * FROM sessions WHERE activityId = :activityId AND status = 'CHECKING' ORDER BY startedAt DESC LIMIT 1")
    suspend fun openSessionFor(activityId: Long): SessionEntity?

    @Query("SELECT * FROM sessions WHERE status = 'AWAITING_USAGE' ORDER BY departedAt DESC")
    fun observeAwaitingUsage(): Flow<List<SessionEntity>>

    @Query("SELECT * FROM sessions WHERE status IN ('AWAITING_USAGE', 'DONE') ORDER BY startedAt DESC")
    fun observeHistory(): Flow<List<SessionEntity>>

    @Query(
        "SELECT * FROM sessions WHERE activityId = :activityId AND status IN ('AWAITING_USAGE', 'DONE') " +
            "AND id != :excludeId ORDER BY startedAt DESC LIMIT :limit",
    )
    suspend fun finishedFor(activityId: Long, excludeId: Long, limit: Int): List<SessionEntity>

    @Query(
        "SELECT * FROM sessions WHERE status IN ('AWAITING_USAGE', 'DONE') AND id != :excludeId " +
            "ORDER BY startedAt DESC LIMIT :limit",
    )
    suspend fun finishedAll(excludeId: Long, limit: Int): List<SessionEntity>

    /** v0.4 — semua sesi selesai satu aktivitas (filter hari dilakukan di Kotlin, mengikuti zona waktu HP). */
    @Query(
        "SELECT * FROM sessions WHERE activityId = :activityId AND status IN ('AWAITING_USAGE', 'DONE') " +
            "AND id != :excludeId ORDER BY startedAt DESC",
    )
    suspend fun finishedForAll(activityId: Long, excludeId: Long): List<SessionEntity>

    /** v0.4 — apakah aktivitas sudah dimulai sejak [since] (selain yang dibatalkan). */
    @Query("SELECT COUNT(*) FROM sessions WHERE activityId = :activityId AND status != 'CANCELLED' AND startedAt >= :since")
    suspend fun countStartedSince(activityId: Long, since: Long): Int

    @Query(
        "SELECT activityId, COUNT(*) AS cnt FROM sessions WHERE status IN ('AWAITING_USAGE', 'DONE') " +
            "AND activityId IS NOT NULL GROUP BY activityId",
    )
    fun observeSessionCounts(): Flow<List<ActivityCount>>

    @Query("SELECT * FROM sessions ORDER BY id")
    suspend fun allSessions(): List<SessionEntity>

    // ---- Barang per sesi ----
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertSessionItems(items: List<SessionItemEntity>)

    @Update
    suspend fun updateSessionItems(items: List<SessionItemEntity>)

    @Query("SELECT * FROM session_items WHERE sessionId = :sessionId ORDER BY position")
    fun observeSessionItems(sessionId: Long): Flow<List<SessionItemEntity>>

    @Query("SELECT * FROM session_items WHERE sessionId = :sessionId ORDER BY position")
    suspend fun sessionItems(sessionId: Long): List<SessionItemEntity>

    @Query("SELECT * FROM session_items WHERE sessionId IN (:sessionIds)")
    suspend fun sessionItemsFor(sessionIds: List<Long>): List<SessionItemEntity>

    @Query("SELECT COALESCE(MAX(position), -1) FROM session_items WHERE sessionId = :sessionId")
    suspend fun maxSessionPosition(sessionId: Long): Int

    @Query("UPDATE session_items SET forgotten = :forgotten WHERE sessionId = :sessionId AND itemId = :itemId")
    suspend fun setForgotten(sessionId: Long, itemId: Long, forgotten: Boolean)

    @Query("UPDATE session_items SET carried = :carried WHERE sessionId = :sessionId AND itemId = :itemId")
    suspend fun setCarried(sessionId: Long, itemId: Long, carried: Boolean)

    @Query("DELETE FROM session_items WHERE sessionId = :sessionId AND itemId = :itemId")
    suspend fun deleteSessionItem(sessionId: Long, itemId: Long)

    @Query("SELECT * FROM session_items ORDER BY sessionId, position")
    suspend fun allSessionItems(): List<SessionItemEntity>

    // ---- Log saran ----
    @Insert
    suspend fun insertSuggestion(log: SuggestionLogEntity): Long

    @Query("UPDATE suggestion_logs SET response = :response WHERE id = :id")
    suspend fun setSuggestionResponse(id: Long, response: String)

    @Query("UPDATE suggestion_logs SET response = 'IGNORED' WHERE sessionId = :sessionId AND response = 'SHOWN'")
    suspend fun ignorePendingSuggestions(sessionId: Long)

    @Query("SELECT * FROM suggestion_logs WHERE sessionId = :sessionId")
    suspend fun suggestionsFor(sessionId: Long): List<SuggestionLogEntity>

    @Query("SELECT * FROM suggestion_logs ORDER BY id")
    suspend fun allSuggestions(): List<SuggestionLogEntity>
}
