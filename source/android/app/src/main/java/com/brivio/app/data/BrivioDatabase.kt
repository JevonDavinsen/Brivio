package com.brivio.app.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        ActivityEntity::class,
        ItemEntity::class,
        ActivityItemEntity::class,
        SessionEntity::class,
        SessionItemEntity::class,
        SuggestionLogEntity::class,
    ],
    version = 2,
    exportSchema = true,
)
abstract class BrivioDatabase : RoomDatabase() {
    abstract fun dao(): BrivioDao

    companion object {
        fun create(context: Context): BrivioDatabase =
            Room.databaseBuilder(context, BrivioDatabase::class.java, "brivio.db")
                .addMigrations(MIGRATION_1_2)
                .build()

        /** v2: Kelola Barang (arsip) dan Post-Activity Review (rating, catatan, barang ketinggalan). */
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE items ADD COLUMN archived INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE sessions ADD COLUMN rating INTEGER")
                db.execSQL("ALTER TABLE sessions ADD COLUMN note TEXT")
                db.execSQL("ALTER TABLE session_items ADD COLUMN forgotten INTEGER NOT NULL DEFAULT 0")
            }
        }
    }
}
