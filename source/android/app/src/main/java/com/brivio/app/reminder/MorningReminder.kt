package com.brivio.app.reminder

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.brivio.app.MainActivity
import com.brivio.app.R
import com.brivio.app.brivioApp
import com.brivio.app.data.BrivioRepository
import com.brivio.app.reco.FrequencyScorer
import com.brivio.app.reco.HARI
import com.brivio.app.reco.RoutineTime
import com.brivio.app.reco.Thresholds
import com.brivio.app.reco.WeekdayPattern
import java.util.Calendar
import java.util.concurrent.TimeUnit

/**
 * v0.4 — Pengingat pagi: notifikasi "Mau Kuliah? Biasanya kamu berangkat sekitar 07.15" yang muncul
 * 15 menit sebelum jam berangkat rutin (dipelajari dari jam tekan Berangkat di hari yang sama).
 *
 * Alur: [plan] menghitung jadwal terdekat dan memasang satu [MorningReminderWorker]. Setelah notifikasi
 * dikirim, worker itu memanggil [plan] lagi untuk jadwal berikutnya. [plan] juga dipanggil saat aplikasi
 * dibuka dan setiap kali pengguna menekan Berangkat, jadi jadwal selalu mengikuti kebiasaan terbaru.
 * Semua dihitung di HP; tidak ada server.
 */
object MorningReminder {
    const val CHANNEL_ID = "morning_reminder"
    private const val KEY_ACTIVITY = "activityId"
    private const val WORK_PLAN = "morning-plan"
    private const val WORK_NEXT = "morning-next"
    private const val NOTIFICATION_ID = 900_001

    /** Hitung ulang jadwal di latar belakang (aman dipanggil berkali-kali). */
    fun plan(context: Context) {
        WorkManager.getInstance(context).enqueueUniqueWork(
            WORK_PLAN,
            ExistingWorkPolicy.REPLACE,
            OneTimeWorkRequestBuilder<MorningPlanWorker>().build(),
        )
    }

    internal fun scheduleAt(context: Context, triggerAt: Long, activityId: Long) {
        val delay = (triggerAt - System.currentTimeMillis()).coerceAtLeast(0)
        val request = OneTimeWorkRequestBuilder<MorningReminderWorker>()
            .setInitialDelay(delay, TimeUnit.MILLISECONDS)
            .setInputData(workDataOf(KEY_ACTIVITY to activityId))
            .build()
        WorkManager.getInstance(context).enqueueUniqueWork(WORK_NEXT, ExistingWorkPolicy.REPLACE, request)
    }

    internal fun cancelNext(context: Context) = WorkManager.getInstance(context).cancelUniqueWork(WORK_NEXT)

    internal fun activityIdOf(params: WorkerParameters) = params.inputData.getLong(KEY_ACTIVITY, -1)

    fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val channel = NotificationChannel(CHANNEL_ID, "Pengingat pagi", NotificationManager.IMPORTANCE_DEFAULT).apply {
            description = "Mengingatkan sebelum jam berangkat yang biasa, beserta barang yang khas hari itu"
        }
        context.getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
    }

    private fun midnight(t: Long): Long = Calendar.getInstance().apply {
        timeInMillis = t; set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
    }.timeInMillis

    /** Jadwal notifikasi terdekat dalam 7 hari ke depan: (waktu kirim, id aktivitas), atau null. */
    suspend fun nextTrigger(repo: BrivioRepository, now: Long = System.currentTimeMillis()): Pair<Long, Long>? {
        val activities = repo.activeActivities()
        var best: Pair<Long, Long>? = null
        for (offset in 0..7) {
            val dayStart = midnight(now) + offset * DAY_MS
            val day = Calendar.getInstance().apply { timeInMillis = dayStart }.get(Calendar.DAY_OF_WEEK) - 1
            for (a in activities) {
                val usual = RoutineTime.usual(repo.departureMinutesForActivityDay(a.id, day)) ?: continue
                val at = dayStart + (usual - Thresholds.ROUTINE_NOTIFY_LEAD) * MINUTE_MS
                if (at <= now + MINUTE_MS) continue
                if (offset == 0 && repo.startedToday(a.id, now)) continue
                if (best == null || at < best.first) best = at to a.id
            }
            if (best != null) return best // hari terdekat yang punya jadwal
        }
        return null
    }

    /** Teks notifikasi untuk aktivitas di hari ini, atau null bila tidak rutin / sudah dimulai. */
    suspend fun message(repo: BrivioRepository, activityId: Long, now: Long = System.currentTimeMillis()): Pair<String, String>? {
        val a = repo.getActivity(activityId)?.takeIf { !it.archived } ?: return null
        if (repo.startedToday(activityId, now)) return null
        val day = Calendar.getInstance().apply { timeInMillis = now }.get(Calendar.DAY_OF_WEEK) - 1
        val usual = RoutineTime.usual(repo.departureMinutesForActivityDay(activityId, day)) ?: return null
        val jam = "%02d.%02d".format(usual / 60, usual % 60)
        val dayHist = repo.historyForActivityDay(activityId, day, -1)
        val universe = dayHist.flatMap { it.used }.toSet()
        val hit = WeekdayPattern.find(dayHist, FrequencyScorer.score(repo.historyForActivity(activityId, -1), universe)).firstOrNull()
        val itemName = hit?.let { repo.getItem(it.itemId)?.name }
        val extra = itemName?.let { " Jangan lupa $it, tiap ${HARI[day]} kamu bawa ini." } ?: ""
        return "Mau ${a.name}? ${a.emoji}" to "Biasanya kamu berangkat sekitar $jam.$extra"
    }

    private const val MINUTE_MS = 60_000L
    private const val DAY_MS = 24 * 60 * MINUTE_MS
}

/** Menghitung jadwal pengingat pagi berikutnya dan memasangnya. */
class MorningPlanWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val next = MorningReminder.nextTrigger(applicationContext.brivioApp.repository)
        if (next == null) MorningReminder.cancelNext(applicationContext)
        else MorningReminder.scheduleAt(applicationContext, next.first, next.second)
        return Result.success()
    }
}

/** Mengirim notifikasi pengingat pagi, lalu memasang jadwal berikutnya. */
class MorningReminderWorker(context: Context, private val params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val repo = applicationContext.brivioApp.repository
        val activityId = MorningReminder.activityIdOf(params)
        val msg = MorningReminder.message(repo, activityId)
        if (msg != null && ReviewReminder.canNotify(applicationContext)) {
            MorningReminder.ensureChannel(applicationContext)
            val open = Intent(applicationContext, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
            }
            val pending = PendingIntent.getActivity(
                applicationContext, 900_001, open, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            val notification = NotificationCompat.Builder(applicationContext, MorningReminder.CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_notification)
                .setContentTitle(msg.first)
                .setContentText(msg.second)
                .setStyle(NotificationCompat.BigTextStyle().bigText(msg.second))
                .setContentIntent(pending)
                .setAutoCancel(true)
                .build()
            try {
                NotificationManagerCompat.from(applicationContext).notify(900_001, notification)
            } catch (e: SecurityException) {
                // Izin notifikasi dicabut: lewati, jadwal berikutnya tetap dipasang.
            }
        }
        // Jadwal berikutnya dihitung oleh worker terpisah supaya tidak membatalkan worker ini.
        MorningReminder.plan(applicationContext)
        return Result.success()
    }
}
