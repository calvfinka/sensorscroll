package com.sensorscroll.app.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        TargetApp::class,
        GestureMapping::class,
        CalibrationProfile::class,
        UsageSession::class,
        GestureEvent::class
    ],
    version = 1,
    exportSchema = true
)
abstract class AppDatabase : RoomDatabase() {

    abstract fun targetAppDao(): TargetAppDao
    abstract fun gestureMappingDao(): GestureMappingDao
    abstract fun calibrationDao(): CalibrationDao
    abstract fun usageSessionDao(): UsageSessionDao
    abstract fun gestureEventDao(): GestureEventDao

    companion object {
        @Volatile
        private var instance: AppDatabase? = null

        fun get(context: Context): AppDatabase {
            return instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "sensorscroll.db"
                )
                    .addCallback(SeedCallback)
                    .build()
                    .also { instance = it }
            }
        }
    }
}

/**
 * Mengisi data awal saat database pertama kali dibuat (sama dengan bagian seed di docs/schema.sql).
 * Jika nilai seed diubah, hapus data aplikasi (atau pasang ulang) agar seed dijalankan lagi.
 */
private object SeedCallback : RoomDatabase.Callback() {

    override fun onCreate(db: SupportSQLiteDatabase) {
        val now = System.currentTimeMillis()

        // Nama paket perlu diverifikasi di perangkat sebelum dianggap final.
        val apps = listOf(
            "com.zhiliaoapp.musically" to "TikTok",
            "com.instagram.android" to "Instagram",
            "com.google.android.youtube" to "YouTube",
            "com.twitter.android" to "X"
        )
        for ((pkg, name) in apps) {
            db.execSQL(
                "INSERT INTO target_apps (package_name, display_name, is_enabled, " +
                    "swipe_distance_pct, swipe_duration_ms, created_at, updated_at) " +
                    "VALUES (?, ?, 1, 60, 250, ?, ?)",
                arrayOf<Any?>(pkg, name, now, now)
            )
        }

        // Gestur tangan aktif (Fase 1); kedipan & kepala nonaktif sampai Fase 3
        val mappings = listOf(
            Triple("PALM_MOVE_UP", "SCROLL_NEXT", 1),
            Triple("PALM_MOVE_DOWN", "SCROLL_PREVIOUS", 1),
            Triple("DOUBLE_BLINK", "TOGGLE_PAUSE", 0),
            Triple("HEAD_NOD_DOWN", "SCROLL_NEXT", 0),
            Triple("HEAD_NOD_UP", "SCROLL_PREVIOUS", 0)
        )
        for ((gesture, action, enabled) in mappings) {
            db.execSQL(
                "INSERT INTO gesture_mappings (gesture_type, action, is_enabled, " +
                    "min_confidence, min_stable_frames, cooldown_ms) VALUES (?, ?, ?, 0.7, 5, 1200)",
                arrayOf<Any?>(gesture, action, enabled)
            )
        }

        db.execSQL(
            "INSERT INTO calibration_profiles (name, is_active, palm_move_threshold, palm_hold_ms, " +
                "blink_ear_threshold, blink_max_gap_ms, head_pitch_threshold_deg, lighting_note, " +
                "created_at, updated_at) VALUES ('Default', 1, 0.15, 200, 0.21, 500, 15.0, NULL, ?, ?)",
            arrayOf<Any?>(now, now)
        )
    }
}
