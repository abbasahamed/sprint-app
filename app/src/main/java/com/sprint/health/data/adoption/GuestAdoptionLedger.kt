package com.sprint.health.data.adoption

import androidx.room.RoomDatabase
import androidx.sqlite.db.SupportSQLiteDatabase

/**
 * Existing guest IDs have no device-wide ownership history. Preserve the rows in guest storage,
 * but fence them from automatic adoption on the first open of the upgraded guest database.
 */
internal object GuestAdoptionLedger : RoomDatabase.Callback() {
    const val PREFIX = "guest_adoption:"
    const val HISTORICAL = "historical"
    private const val INITIALIZED = "guest_adoption_upgrade_v1"
    private val tables = mapOf(
        "step" to "step_goals",
        "hydration_goal" to "hydration_goals",
        "hydration" to "hydration_entries",
        "weight" to "body_weight_entries",
        "workout" to "workout_sessions",
        "routine" to "workout_routines"
    )

    override fun onOpen(db: SupportSQLiteDatabase) {
        db.beginTransaction()
        try {
            val initialized = db.query("SELECT 1 FROM sync_state WHERE `key` = ?", arrayOf(INITIALIZED)).use { it.moveToFirst() }
            if (!initialized) {
                for ((kind, table) in tables) {
                    db.execSQL(
                        "INSERT OR IGNORE INTO sync_state (`key`, value, updatedAtEpochMs) " +
                            "SELECT ? || id, ?, 0 FROM $table",
                        arrayOf("$PREFIX$kind:", HISTORICAL)
                    )
                }
                db.execSQL("INSERT INTO sync_state (`key`, value, updatedAtEpochMs) VALUES (?, '', 0)", arrayOf(INITIALIZED))
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }
}
