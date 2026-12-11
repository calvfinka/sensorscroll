package com.sensorscroll.app.data

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

/*
 * Entity Room. Acuan desain: docs/DATA_MODEL.md dan docs/schema.sql.
 * Catatan: batasan CHECK dan indeks unik parsial (satu profil kalibrasi aktif)
 * pada schema.sql tidak bisa dinyatakan di entity Room, jadi dijaga lewat kode.
 */

@Entity(tableName = "target_apps")
data class TargetApp(
    @PrimaryKey
    @ColumnInfo(name = "package_name") val packageName: String,
    @ColumnInfo(name = "display_name") val displayName: String,
    @ColumnInfo(name = "is_enabled") val isEnabled: Boolean = true,
    @ColumnInfo(name = "swipe_distance_pct") val swipeDistancePct: Int = 60,
    @ColumnInfo(name = "swipe_duration_ms") val swipeDurationMs: Int = 250,
    @ColumnInfo(name = "created_at") val createdAt: Long,
    @ColumnInfo(name = "updated_at") val updatedAt: Long
)

@Entity(
    tableName = "gesture_mappings",
    indices = [Index(value = ["gesture_type"], unique = true)]
)
data class GestureMapping(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    @ColumnInfo(name = "gesture_type") val gestureType: String,
    @ColumnInfo(name = "action") val action: String,
    @ColumnInfo(name = "is_enabled") val isEnabled: Boolean = true,
    @ColumnInfo(name = "min_confidence") val minConfidence: Float = 0.7f,
    @ColumnInfo(name = "min_stable_frames") val minStableFrames: Int = 5,
    @ColumnInfo(name = "cooldown_ms") val cooldownMs: Int = 1200
)

@Entity(tableName = "calibration_profiles")
data class CalibrationProfile(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    @ColumnInfo(name = "name") val name: String,
    @ColumnInfo(name = "is_active") val isActive: Boolean = false,
    @ColumnInfo(name = "palm_move_threshold") val palmMoveThreshold: Float = 0.15f,
    @ColumnInfo(name = "palm_hold_ms") val palmHoldMs: Int = 200,
    @ColumnInfo(name = "blink_ear_threshold") val blinkEarThreshold: Float = 0.21f,
    @ColumnInfo(name = "blink_max_gap_ms") val blinkMaxGapMs: Int = 500,
    @ColumnInfo(name = "head_pitch_threshold_deg") val headPitchThresholdDeg: Float = 15f,
    @ColumnInfo(name = "lighting_note") val lightingNote: String? = null,
    @ColumnInfo(name = "created_at") val createdAt: Long,
    @ColumnInfo(name = "updated_at") val updatedAt: Long
)

@Entity(
    tableName = "usage_sessions",
    foreignKeys = [
        ForeignKey(
            entity = CalibrationProfile::class,
            parentColumns = ["id"],
            childColumns = ["calibration_profile_id"],
            onDelete = ForeignKey.SET_NULL
        )
    ],
    indices = [
        Index(value = ["started_at"]),
        Index(value = ["calibration_profile_id"])
    ]
)
data class UsageSession(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    @ColumnInfo(name = "started_at") val startedAt: Long,
    @ColumnInfo(name = "ended_at") val endedAt: Long? = null,
    /** USER, SCREEN_OFF, OVERHEAT, PERMISSION_LOST, atau ERROR */
    @ColumnInfo(name = "stop_reason") val stopReason: String? = null,
    @ColumnInfo(name = "gestures_detected") val gesturesDetected: Int = 0,
    @ColumnInfo(name = "actions_executed") val actionsExecuted: Int = 0,
    @ColumnInfo(name = "false_trigger_marked") val falseTriggerMarked: Int = 0,
    @ColumnInfo(name = "avg_fps") val avgFps: Float? = null,
    @ColumnInfo(name = "battery_start_pct") val batteryStartPct: Int? = null,
    @ColumnInfo(name = "battery_end_pct") val batteryEndPct: Int? = null,
    @ColumnInfo(name = "max_thermal_status") val maxThermalStatus: Int? = null,
    @ColumnInfo(name = "calibration_profile_id") val calibrationProfileId: Long? = null
)

@Entity(
    tableName = "gesture_events",
    foreignKeys = [
        ForeignKey(
            entity = UsageSession::class,
            parentColumns = ["id"],
            childColumns = ["session_id"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index(value = ["session_id", "ts"]),
        Index(value = ["ts"])
    ]
)
data class GestureEvent(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    @ColumnInfo(name = "session_id") val sessionId: Long,
    @ColumnInfo(name = "ts") val ts: Long,
    @ColumnInfo(name = "gesture_type") val gestureType: String,
    @ColumnInfo(name = "confidence") val confidence: Float,
    @ColumnInfo(name = "accepted") val accepted: Boolean,
    @ColumnInfo(name = "reject_reason") val rejectReason: String? = null,
    @ColumnInfo(name = "action") val action: String? = null,
    @ColumnInfo(name = "target_package") val targetPackage: String? = null
)
