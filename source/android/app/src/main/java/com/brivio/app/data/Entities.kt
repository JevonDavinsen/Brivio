package com.brivio.app.data

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(tableName = "activities")
data class ActivityEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val emoji: String = "📋",
    val createdAt: Long = System.currentTimeMillis(),
    val archived: Boolean = false,
)

@Entity(tableName = "items", indices = [Index(value = ["name"], unique = true)])
data class ItemEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    /** true = dihapus dari Kelola Barang; tetap disimpan supaya riwayat lama tetap terbaca. */
    @ColumnInfo(defaultValue = "0") val archived: Boolean = false,
)

@Entity(
    tableName = "activity_items",
    primaryKeys = ["activityId", "itemId"],
    indices = [Index("itemId")],
)
data class ActivityItemEntity(
    val activityId: Long,
    val itemId: Long,
    val position: Int,
)

object SessionStatus {
    /** Checklist sedang diisi. */
    const val CHECKING = "CHECKING"
    /** Sudah berangkat, menunggu konfirmasi pemakaian. */
    const val AWAITING_USAGE = "AWAITING_USAGE"
    /** Selesai (konfirmasi diisi atau dilewati). */
    const val DONE = "DONE"
    const val CANCELLED = "CANCELLED"
}

@Entity(tableName = "sessions", indices = [Index("activityId"), Index("status")])
data class SessionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    /** null = Quick Checklist yang belum disimpan sebagai aktivitas. */
    val activityId: Long?,
    val label: String,
    val isQuick: Boolean,
    val status: String = SessionStatus.CHECKING,
    val startedAt: Long = System.currentTimeMillis(),
    val departedAt: Long? = null,
    val confirmedAt: Long? = null,
    /** false = konfirmasi pemakaian dilewati; barang yang dibawa dianggap dipakai. */
    val usageConfirmed: Boolean = false,
    /** Jumlah sesi riwayat yang dipakai saat checklist disusun (untuk analisis cold start). */
    val historySize: Int = 0,
    /** Post-Activity Review: penilaian kesiapan 1–5 (null = tidak diisi). */
    val rating: Int? = null,
    /** Post-Activity Review: catatan bebas. */
    val note: String? = null,
)

object ItemSource {
    const val LIST = "LIST"
    const val MANUAL = "MANUAL"
    const val APRIORI = "APRIORI"
    const val QUICK_SUGGEST = "QUICK_SUGGEST"
    /** Barang yang tidak ada di checklist tapi dilaporkan ketinggalan saat review. */
    const val FORGOTTEN = "FORGOTTEN"
    /** v0.4 — ditambahkan dari saran pola hari. */
    const val WEEKDAY = "WEEKDAY"
}

@Entity(tableName = "session_items", primaryKeys = ["sessionId", "itemId"])
data class SessionItemEntity(
    val sessionId: Long,
    val itemId: Long,
    val position: Int,
    val carried: Boolean = false,
    /** null = belum dikonfirmasi. */
    val used: Boolean? = null,
    val source: String = ItemSource.LIST,
    /** Skor F dan kelompok saat checklist disusun, disimpan untuk evaluasi replay. */
    val fScore: Double? = null,
    val groupAtTime: String? = null,
    /** Post-Activity Review: barang dibutuhkan tetapi tidak dibawa (ketinggalan). */
    @ColumnInfo(defaultValue = "0") val forgotten: Boolean = false,
)

object SuggestionType {
    const val APRIORI = "APRIORI"
    const val REMOVE = "REMOVE"
    const val QUICK = "QUICK"
    const val WEEKDAY = "WEEKDAY"
}

object SuggestionResponse {
    const val SHOWN = "SHOWN"
    const val ACCEPTED = "ACCEPTED"
    const val IGNORED = "IGNORED"
}

@Entity(tableName = "suggestion_logs", indices = [Index("sessionId")])
data class SuggestionLogEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val sessionId: Long,
    val itemId: Long,
    val type: String,
    val response: String = SuggestionResponse.SHOWN,
    val antecedent: String = "",
    val confidence: Double? = null,
    val lift: Double? = null,
    val createdAt: Long = System.currentTimeMillis(),
)

data class ActivityCount(val activityId: Long, val cnt: Int)
