package com.brivio.app

import android.app.Application
import android.content.Context
import com.brivio.app.data.BrivioDatabase
import com.brivio.app.data.BrivioRepository
import com.brivio.app.reminder.MorningReminder
import com.brivio.app.reminder.ReviewReminder

class BrivioApplication : Application() {
    val repository: BrivioRepository by lazy {
        BrivioRepository(
            db = BrivioDatabase.create(this),
            onDeparted = {
                ReviewReminder.schedule(this, it)
                MorningReminder.plan(this) // v0.4: jam berangkat baru ikut dipelajari
            },
            onReviewed = { ReviewReminder.cancel(this, it) },
        )
    }

    val prefs by lazy { getSharedPreferences("brivio", Context.MODE_PRIVATE) }

    override fun onCreate() {
        super.onCreate()
        ReviewReminder.ensureChannel(this)
        MorningReminder.ensureChannel(this)
        MorningReminder.plan(this)
    }
}

val Context.brivioApp: BrivioApplication get() = applicationContext as BrivioApplication
