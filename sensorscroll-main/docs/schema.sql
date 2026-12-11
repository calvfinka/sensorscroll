-- SensorScroll — skema SQLite acuan (rancangan, versi 1)
-- Letak di repo: docs/schema.sql
-- Ini dokumen desain. Saat kode ada, sumber kebenaran = entity Room; jaga keduanya sama.
-- Waktu disimpan sebagai epoch milidetik (INTEGER). Boolean = INTEGER 0/1.

PRAGMA foreign_keys = ON;

-- ------------------------------------------------------------
-- Aplikasi target yang boleh dikendalikan
-- ------------------------------------------------------------
CREATE TABLE target_apps (
    package_name        TEXT PRIMARY KEY NOT NULL,
    display_name        TEXT NOT NULL,
    is_enabled          INTEGER NOT NULL DEFAULT 1 CHECK (is_enabled IN (0, 1)),
    swipe_distance_pct  INTEGER NOT NULL DEFAULT 60 CHECK (swipe_distance_pct BETWEEN 20 AND 90),
    swipe_duration_ms   INTEGER NOT NULL DEFAULT 250 CHECK (swipe_duration_ms BETWEEN 100 AND 800),
    created_at          INTEGER NOT NULL,
    updated_at          INTEGER NOT NULL
);

-- ------------------------------------------------------------
-- Pemetaan gestur -> aksi
-- SCROLL_NEXT = swipe ke atas (video berikutnya)
-- SCROLL_PREVIOUS = swipe ke bawah (video sebelumnya)
-- ------------------------------------------------------------
CREATE TABLE gesture_mappings (
    id                  INTEGER PRIMARY KEY AUTOINCREMENT,
    gesture_type        TEXT NOT NULL UNIQUE
                        CHECK (gesture_type IN ('PALM_MOVE_UP', 'PALM_MOVE_DOWN',
                                                'DOUBLE_BLINK', 'HEAD_NOD_DOWN', 'HEAD_NOD_UP')),
    action              TEXT NOT NULL
                        CHECK (action IN ('SCROLL_NEXT', 'SCROLL_PREVIOUS', 'TOGGLE_PAUSE')),
    is_enabled          INTEGER NOT NULL DEFAULT 1 CHECK (is_enabled IN (0, 1)),
    min_confidence      REAL NOT NULL DEFAULT 0.7 CHECK (min_confidence BETWEEN 0 AND 1),
    min_stable_frames   INTEGER NOT NULL DEFAULT 5 CHECK (min_stable_frames >= 1),
    cooldown_ms         INTEGER NOT NULL DEFAULT 1200 CHECK (cooldown_ms >= 0)
);

-- ------------------------------------------------------------
-- Profil kalibrasi
-- ------------------------------------------------------------
CREATE TABLE calibration_profiles (
    id                        INTEGER PRIMARY KEY AUTOINCREMENT,
    name                      TEXT NOT NULL,
    is_active                 INTEGER NOT NULL DEFAULT 0 CHECK (is_active IN (0, 1)),
    palm_move_threshold       REAL NOT NULL DEFAULT 0.15,
    palm_hold_ms              INTEGER NOT NULL DEFAULT 200,
    blink_ear_threshold       REAL NOT NULL DEFAULT 0.21,
    blink_max_gap_ms          INTEGER NOT NULL DEFAULT 500,
    head_pitch_threshold_deg  REAL NOT NULL DEFAULT 15.0,
    lighting_note             TEXT,
    created_at                INTEGER NOT NULL,
    updated_at                INTEGER NOT NULL
);

-- Hanya boleh ada satu profil aktif
CREATE UNIQUE INDEX idx_calibration_single_active
    ON calibration_profiles (is_active) WHERE is_active = 1;

-- ------------------------------------------------------------
-- Sesi pemakaian (ringkasan angka saja)
-- ------------------------------------------------------------
CREATE TABLE usage_sessions (
    id                      INTEGER PRIMARY KEY AUTOINCREMENT,
    started_at              INTEGER NOT NULL,
    ended_at                INTEGER,
    stop_reason             TEXT
                            CHECK (stop_reason IS NULL OR stop_reason IN
                                   ('USER', 'SCREEN_OFF', 'OVERHEAT', 'PERMISSION_LOST', 'ERROR')),
    gestures_detected       INTEGER NOT NULL DEFAULT 0,
    actions_executed        INTEGER NOT NULL DEFAULT 0,
    false_trigger_marked    INTEGER NOT NULL DEFAULT 0,
    avg_fps                 REAL,
    battery_start_pct       INTEGER CHECK (battery_start_pct IS NULL OR battery_start_pct BETWEEN 0 AND 100),
    battery_end_pct         INTEGER CHECK (battery_end_pct IS NULL OR battery_end_pct BETWEEN 0 AND 100),
    max_thermal_status      INTEGER,
    calibration_profile_id  INTEGER,
    FOREIGN KEY (calibration_profile_id) REFERENCES calibration_profiles (id) ON DELETE SET NULL
);

CREATE INDEX idx_usage_sessions_started_at ON usage_sessions (started_at);

-- ------------------------------------------------------------
-- Log event rinci (opsional, default mati; hanya untuk debugging)
-- Tidak menyimpan gambar maupun landmark.
-- ------------------------------------------------------------
CREATE TABLE gesture_events (
    id              INTEGER PRIMARY KEY AUTOINCREMENT,
    session_id      INTEGER NOT NULL,
    ts              INTEGER NOT NULL,
    gesture_type    TEXT NOT NULL,
    confidence      REAL NOT NULL CHECK (confidence BETWEEN 0 AND 1),
    accepted        INTEGER NOT NULL CHECK (accepted IN (0, 1)),
    reject_reason   TEXT
                    CHECK (reject_reason IS NULL OR reject_reason IN
                           ('LOW_CONFIDENCE', 'NOT_STABLE', 'COOLDOWN', 'APP_NOT_TARGET', 'PAUSED')),
    action          TEXT,
    target_package  TEXT,
    FOREIGN KEY (session_id) REFERENCES usage_sessions (id) ON DELETE CASCADE
);

CREATE INDEX idx_gesture_events_session_ts ON gesture_events (session_id, ts);
CREATE INDEX idx_gesture_events_ts ON gesture_events (ts);

-- ------------------------------------------------------------
-- Pembersihan log lama (contoh; jalankan berkala dari aplikasi)
-- DELETE FROM gesture_events WHERE ts < :cutoff_epoch_ms;
-- ------------------------------------------------------------

-- ============================================================
-- DATA AWAL (seed)
-- Verifikasi nama paket di Galaxy A36 sebelum dianggap final.
-- ============================================================
INSERT INTO target_apps (package_name, display_name, is_enabled, created_at, updated_at) VALUES
    ('com.zhiliaoapp.musically', 'TikTok',    1, strftime('%s','now') * 1000, strftime('%s','now') * 1000),
    ('com.instagram.android',    'Instagram', 1, strftime('%s','now') * 1000, strftime('%s','now') * 1000),
    ('com.google.android.youtube','YouTube',  1, strftime('%s','now') * 1000, strftime('%s','now') * 1000),
    ('com.twitter.android',      'X',         1, strftime('%s','now') * 1000, strftime('%s','now') * 1000);

-- Gestur tangan aktif (Fase 1); kedipan & kepala nonaktif sampai Fase 3
INSERT INTO gesture_mappings (gesture_type, action, is_enabled) VALUES
    ('PALM_MOVE_UP',   'SCROLL_NEXT',     1),
    ('PALM_MOVE_DOWN', 'SCROLL_PREVIOUS', 1),
    ('DOUBLE_BLINK',   'TOGGLE_PAUSE',    0),
    ('HEAD_NOD_DOWN',  'SCROLL_NEXT',     0),
    ('HEAD_NOD_UP',    'SCROLL_PREVIOUS', 0);

INSERT INTO calibration_profiles (name, is_active, created_at, updated_at) VALUES
    ('Default', 1, strftime('%s','now') * 1000, strftime('%s','now') * 1000);
