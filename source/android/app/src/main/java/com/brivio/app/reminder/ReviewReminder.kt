package com.brivio.app.reminder

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.brivio.app.BuildConfig
import com.brivio.app.MainActivity
import com.brivio.app.R
import com.brivio.app.brivioApp
import com.brivio.app.data.SessionStatus
import java.util.concurrent.TimeUnit

/**
 * Pengingat Post-Activity Review: notifikasi muncul beberapa jam setelah pengguna menekan
 * Berangkat (3 jam di APK rilis, 1 menit di build debug), hanya jika sesi belum direview.
 */
object ReviewReminder {
    const val CHANNEL_ID = "review_reminder"
    const val EXTRA_SESSION_ID = "review_session_id"
    private const val KEY_SESSION = "sessionId"

    private fun workName(sessionId: Long) = "review-$sessionId"

    fun schedule(context: Context, sessionId: Long) {
        val request = OneTimeWorkRequestBuilder<ReviewReminderWorker>()
            .setInitialDelay(BuildConfig.REVIEW_REMINDER_MINUTES, TimeUnit.MINUTES)
            .setInputData(workDataOf(KEY_SESSION to sessionId))
            .build()
        WorkManager.getInstance(context).enqueueUniqueWork(workName(sessionId), ExistingWorkPolicy.REPLACE, request)
    }

    fun cancel(context: Context, sessionId: Long) {
        WorkManager.getInstance(context).cancelUniqueWork(workName(sessionId))
        NotificationManagerCompat.from(context).cancel(sessionId.toInt())
    }

    fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val channel = NotificationChannel(CHANNEL_ID, "Pengingat review", NotificationManager.IMPORTANCE_DEFAULT).apply {
            description = "Mengingatkan untuk menandai barang yang tidak terpakai atau ketinggalan setelah aktivitas"
        }
        context.getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
    }

    fun canNotify(context: Context): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    internal fun sessionIdOf(params: WorkerParameters) = params.inputData.getLong(KEY_SESSION, -1)
}

class ReviewReminderWorker(context: Context, private val params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val sessionId = ReviewReminder.sessionIdOf(params)
        val session = applicationContext.brivioApp.repository.getSession(sessionId) ?: return Result.success()
        if (session.status != SessionStatus.AWAITING_USAGE) return Result.success()
        if (!ReviewReminder.canNotify(applicationContext)) return Result.success()

        ReviewReminder.ensureChannel(applicationContext)
        val open = Intent(applicationContext, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra(ReviewReminder.EXTRA_SESSION_ID, sessionId)
        }
        val pending = PendingIntent.getActivity(
            applicationContext,
            sessionId.toInt(),
            open,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val notification = NotificationCompat.Builder(applicationContext, ReviewReminder.CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle("${session.label} sudah selesai?")
            .setContentText("Ketuk untuk review: barang yang tidak terpakai atau ketinggalan.")
            .setStyle(
                NotificationCompat.BigTextStyle()
                    .bigText("Ketuk untuk review: tandai barang yang tidak terpakai atau ketinggalan. Cuma butuh beberapa detik."),
            )
            .setContentIntent(pending)
            .setAutoCancel(true)
            .build()
        try {
            NotificationManagerCompat.from(applicationContext).notify(sessionId.toInt(), notification)
        } catch (e: SecurityException) {
            // Izin notifikasi dicabut di tengah jalan: kartu pengingat di Beranda tetap ada.
        }
        return Result.success()
    }
}
