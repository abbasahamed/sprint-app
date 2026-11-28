package com.sprint.health.data.local

import androidx.room.testing.MigrationTestHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.IOException

@RunWith(AndroidJUnit4::class)
class SprintDatabaseMigrationTest {

    private val TEST_DB = "migration-test-db"

    @Test
    fun migrateOutboxFromV5UsesSurvivingEnqueueOrder() {
        val name = "outbox-sequence-5-to-6"
        helper.createDatabase(name, 5).apply {
            execSQL("INSERT INTO sync_outbox VALUES ('first','BODY_WEIGHT_ENTRY','same','UPSERT','{}',2000,5,100,'held')")
            execSQL("INSERT INTO sync_outbox VALUES ('later','BODY_WEIGHT_ENTRY','same','UPSERT','{}',1000,0,NULL,NULL)")
            close()
        }
        helper.runMigrationsAndValidate(name, 6, true, SprintDatabase.MIGRATION_5_6).apply {
            query("SELECT id, enqueueSequence, attemptCount, dispatchedGraphJson FROM sync_outbox ORDER BY enqueueSequence").use {
                assertTrue(it.moveToNext())
                assertEquals("first", it.getString(0))
                assertEquals(5, it.getInt(2))
                assertTrue(it.isNull(3))
                val first = it.getLong(1)
                assertTrue(it.moveToNext())
                assertEquals("later", it.getString(0))
                assertTrue(it.getLong(1) > first)
                assertFalse(it.moveToNext())
            }
            close()
        }
    }

    @Test
    fun migrateEmptyV2AndV1ChainToV3() {
        for (version in listOf(1, 2)) {
            val name = "empty-$version-to-3"
            helper.createDatabase(name, version).close()
            val migrations = if (version == 1)
                arrayOf(SprintDatabase.MIGRATION_1_2, SprintDatabase.MIGRATION_2_3)
            else arrayOf(SprintDatabase.MIGRATION_2_3)
            val db = helper.runMigrationsAndValidate(name, 3, true, *migrations)
            val cursor = db.query("SELECT COUNT(*) FROM local_step_days")
            assertTrue(cursor.moveToFirst())
            assertEquals(0, cursor.getInt(0))
            cursor.close()
            db.close()
        }
    }

    @get:Rule
    val helper: MigrationTestHelper = MigrationTestHelper(
        InstrumentationRegistry.getInstrumentation(),
        SprintDatabase::class.java
    )

    @Test
    @Throws(IOException::class)
    fun testMigrate2To3Empty() {
        val name = "migration-2-to-3-empty"
        var db = helper.createDatabase(name, 2)
        db.close()

        db = helper.runMigrationsAndValidate(name, 3, true, SprintDatabase.MIGRATION_2_3)
        val cursor = db.query("SELECT COUNT(*) FROM local_step_days")
        assertTrue(cursor.moveToFirst())
        assertEquals(0, cursor.getInt(0))
        cursor.close()
        db.close()
    }

    @Test
    @Throws(IOException::class)
    fun testMigrate2To3PopulatedPreservesAllDataAndExactValues() {
        val name = "migration-2-to-3-populated"
        var db = helper.createDatabase(name, 2)
        db.execSQL("INSERT INTO step_goals (id, targetSteps, effectiveDate, createdAt, timeZoneId) VALUES ('sg-v2', 10500, '2026-11-14', 1000, 'UTC')")
        db.execSQL("INSERT INTO hydration_goals (id, targetMl, effectiveDate, createdAt, timeZoneId) VALUES ('hg-v2', 2800, '2026-11-14', 1000, 'UTC')")
        db.execSQL("INSERT INTO hydration_entries (id, amountMl, consumedAt, createdAt, consumptionDate, timeZoneId) VALUES ('he-v2', 350, 2000, 2000, '2026-11-14', 'UTC')")
        db.execSQL("INSERT INTO body_weight_entries (id, weightGrams, measuredAt, measurementDate, createdAt, note, timeZoneId) VALUES ('bw-v2', 73500, 3000, '2026-11-14', 3000, 'Morning baseline', 'UTC')")
        db.close()

        db = helper.runMigrationsAndValidate(name, 3, true, SprintDatabase.MIGRATION_2_3)

        // Verify Step Goals
        val sgCursor = db.query("SELECT * FROM step_goals WHERE id = 'sg-v2'")
        assertTrue(sgCursor.moveToFirst())
        assertEquals("sg-v2", sgCursor.getString(sgCursor.getColumnIndexOrThrow("id")))
        assertEquals(10500L, sgCursor.getLong(sgCursor.getColumnIndexOrThrow("targetSteps")))
        assertEquals("2026-11-14", sgCursor.getString(sgCursor.getColumnIndexOrThrow("effectiveDate")))
        assertEquals(1000L, sgCursor.getLong(sgCursor.getColumnIndexOrThrow("createdAt")))
        sgCursor.close()

        // Verify Hydration Goals
        val hgCursor = db.query("SELECT * FROM hydration_goals WHERE id = 'hg-v2'")
        assertTrue(hgCursor.moveToFirst())
        assertEquals("hg-v2", hgCursor.getString(hgCursor.getColumnIndexOrThrow("id")))
        assertEquals(2800, hgCursor.getInt(hgCursor.getColumnIndexOrThrow("targetMl")))
        assertEquals("2026-11-14", hgCursor.getString(hgCursor.getColumnIndexOrThrow("effectiveDate")))
        assertEquals(1000L, hgCursor.getLong(hgCursor.getColumnIndexOrThrow("createdAt")))
        hgCursor.close()

        // Verify Hydration Entries
        val heCursor = db.query("SELECT * FROM hydration_entries WHERE id = 'he-v2'")
        assertTrue(heCursor.moveToFirst())
        assertEquals("he-v2", heCursor.getString(heCursor.getColumnIndexOrThrow("id")))
        assertEquals(350, heCursor.getInt(heCursor.getColumnIndexOrThrow("amountMl")))
        assertEquals(2000L, heCursor.getLong(heCursor.getColumnIndexOrThrow("consumedAt")))
        assertEquals("2026-11-14", heCursor.getString(heCursor.getColumnIndexOrThrow("consumptionDate")))
        heCursor.close()

        // Verify Body Weight: exact canonical weight in grams preserved
        val bwCursor = db.query("SELECT * FROM body_weight_entries WHERE id = 'bw-v2'")
        assertTrue(bwCursor.moveToFirst())
        assertEquals("bw-v2", bwCursor.getString(bwCursor.getColumnIndexOrThrow("id")))
        assertEquals(73500, bwCursor.getInt(bwCursor.getColumnIndexOrThrow("weightGrams")))
        assertEquals(3000L, bwCursor.getLong(bwCursor.getColumnIndexOrThrow("measuredAt")))
        assertEquals("2026-11-14", bwCursor.getString(bwCursor.getColumnIndexOrThrow("measurementDate")))
        assertEquals("Morning baseline", bwCursor.getString(bwCursor.getColumnIndexOrThrow("note")))
        bwCursor.close()

        // Verify local_step_days operational: insert, query and update
        db.execSQL("INSERT INTO local_step_days (sessionId, localDate, timeZoneId, count, windowStart, windowEnd, queriedAt, coverage) VALUES ('session-1', '2026-11-14', 'UTC', 500, 100, 200, 300, 'CurrentPartial')")
        val insertCursor = db.query("SELECT count, coverage FROM local_step_days WHERE sessionId = 'session-1'")
        assertTrue(insertCursor.moveToFirst())
        assertEquals(500L, insertCursor.getLong(0))
        assertEquals("CurrentPartial", insertCursor.getString(1))
        insertCursor.close()

        db.execSQL("UPDATE local_step_days SET count = 750, coverage = 'CompleteWindow' WHERE sessionId = 'session-1'")
        val updateCursor = db.query("SELECT count, coverage FROM local_step_days WHERE sessionId = 'session-1'")
        assertTrue(updateCursor.moveToFirst())
        assertEquals(750L, updateCursor.getLong(0))
        assertEquals("CompleteWindow", updateCursor.getString(1))
        updateCursor.close()

        db.close()

        // Reopen database and validate schema integrity
        val reopened = helper.runMigrationsAndValidate(name, 3, false)
        val verifyCursor = reopened.query("SELECT count FROM local_step_days WHERE sessionId = 'session-1'")
        assertTrue(verifyCursor.moveToFirst())
        assertEquals(750L, verifyCursor.getLong(0))
        verifyCursor.close()
        reopened.close()
    }

    @Test
    @Throws(IOException::class)
    fun testMigrate1To2To3FullChainPopulatedPreservesAllData() {
        val name = "migration-1-to-2-to-3-full"
        var db = helper.createDatabase(name, 1)

        // Seed v1 tables
        db.execSQL("INSERT INTO step_goals (id, targetSteps, effectiveDate, createdAt, timeZoneId) VALUES ('sg-full', 11000, '2026-11-13', 500, 'UTC')")
        db.execSQL("INSERT INTO hydration_goals (id, targetMl, effectiveDate, createdAt, timeZoneId) VALUES ('hg-full', 3200, '2026-11-13', 500, 'UTC')")
        db.execSQL("INSERT INTO hydration_entries (id, amountMl, consumedAt, createdAt, consumptionDate, timeZoneId) VALUES ('he-full', 500, 1500, 1500, '2026-11-13', 'UTC')")
        db.close()

        // Migrate 1 -> 2
        db = helper.runMigrationsAndValidate(name, 2, true, SprintDatabase.MIGRATION_1_2)
        // Seed v2 table
        db.execSQL("INSERT INTO body_weight_entries (id, weightGrams, measuredAt, measurementDate, createdAt, note, timeZoneId) VALUES ('bw-full', 80200, 2500, '2026-11-13', 2500, 'Pre-run', 'UTC')")
        db.close()

        // Migrate 2 -> 3
        db = helper.runMigrationsAndValidate(name, 3, true, SprintDatabase.MIGRATION_2_3)

        // Verify all 4 tables exist and data preserved exactly
        val sg = db.query("SELECT targetSteps FROM step_goals WHERE id = 'sg-full'")
        assertTrue(sg.moveToFirst()); assertEquals(11000L, sg.getLong(0)); sg.close()

        val hg = db.query("SELECT targetMl FROM hydration_goals WHERE id = 'hg-full'")
        assertTrue(hg.moveToFirst()); assertEquals(3200, hg.getInt(0)); hg.close()

        val he = db.query("SELECT amountMl FROM hydration_entries WHERE id = 'he-full'")
        assertTrue(he.moveToFirst()); assertEquals(500, he.getInt(0)); he.close()

        val bw = db.query("SELECT weightGrams, note FROM body_weight_entries WHERE id = 'bw-full'")
        assertTrue(bw.moveToFirst())
        assertEquals(80200, bw.getInt(0))
        assertEquals("Pre-run", bw.getString(1))
        bw.close()

        // Operational check on v3 table
        db.execSQL("INSERT INTO local_step_days (sessionId, localDate, timeZoneId, count, windowStart, windowEnd, queriedAt, coverage) VALUES ('sess-full', '2026-11-13', 'UTC', 8599, 100, 200, 300, 'CompleteWindow')")
        val ls = db.query("SELECT count FROM local_step_days WHERE sessionId = 'sess-full'")
        assertTrue(ls.moveToFirst()); assertEquals(8599L, ls.getLong(0)); ls.close()

        db.close()
    }

    @Test
    @Throws(IOException::class)
    fun testMigrate1To2Empty() {
        // Create database with version 1 schema
        var db = helper.createDatabase(TEST_DB, 1)
        db.close()

        // Re-open and run migration 1 -> 2
        db = helper.runMigrationsAndValidate(TEST_DB, 2, true, SprintDatabase.MIGRATION_1_2)

        // Verify body_weight_entries table exists and is queryable
        val cursor = db.query("SELECT * FROM body_weight_entries")
        assertNotNull(cursor)
        assertEquals(0, cursor.count)
        cursor.close()

        db.close()
    }

    @Test
    @Throws(IOException::class)
    fun testMigrate1To2PopulatedPreservesAllData() {
        // Create database with version 1 schema
        var db = helper.createDatabase(TEST_DB, 1)

        // 1. Seed Step Goals
        db.execSQL(
            "INSERT INTO step_goals (id, targetSteps, effectiveDate, createdAt, timeZoneId) " +
                    "VALUES ('sg-1', 12000, '2024-11-10', 1000, 'UTC')"
        )
        db.execSQL(
            "INSERT INTO step_goals (id, targetSteps, effectiveDate, createdAt, timeZoneId) " +
                    "VALUES ('sg-2', 15000, '2024-11-12', 2000, 'UTC')"
        )

        // 2. Seed Hydration Goals
        db.execSQL(
            "INSERT INTO hydration_goals (id, targetMl, effectiveDate, createdAt, timeZoneId) " +
                    "VALUES ('hg-1', 3000, '2024-11-10', 1000, 'UTC')"
        )

        // 3. Seed Hydration Entries
        db.execSQL(
            "INSERT INTO hydration_entries (id, amountMl, consumedAt, createdAt, consumptionDate, timeZoneId) " +
                    "VALUES ('he-1', 250, 1500, 1500, '2024-11-10', 'UTC')"
        )
        db.execSQL(
            "INSERT INTO hydration_entries (id, amountMl, consumedAt, createdAt, consumptionDate, timeZoneId) " +
                    "VALUES ('he-2', 500, 2000, 2000, '2024-11-10', 'UTC')"
        )

        db.close()

        // Run Migration 1 -> 2 and validate schema
        db = helper.runMigrationsAndValidate(TEST_DB, 2, true, SprintDatabase.MIGRATION_1_2)

        // Verify Step Goals preserved
        val sgCursor = db.query("SELECT * FROM step_goals ORDER BY effectiveDate ASC")
        assertEquals(2, sgCursor.count)
        assertTrue(sgCursor.moveToFirst())
        assertEquals("sg-1", sgCursor.getString(sgCursor.getColumnIndexOrThrow("id")))
        assertEquals(12000L, sgCursor.getLong(sgCursor.getColumnIndexOrThrow("targetSteps")))
        assertTrue(sgCursor.moveToNext())
        assertEquals("sg-2", sgCursor.getString(sgCursor.getColumnIndexOrThrow("id")))
        assertEquals(15000L, sgCursor.getLong(sgCursor.getColumnIndexOrThrow("targetSteps")))
        sgCursor.close()

        // Verify Hydration Goals preserved
        val hgCursor = db.query("SELECT * FROM hydration_goals WHERE id = 'hg-1'")
        assertEquals(1, hgCursor.count)
        assertTrue(hgCursor.moveToFirst())
        assertEquals(3000, hgCursor.getInt(hgCursor.getColumnIndexOrThrow("targetMl")))
        hgCursor.close()

        // Verify Hydration Entries preserved
        val heCursor = db.query("SELECT * FROM hydration_entries ORDER BY consumedAt ASC")
        assertEquals(2, heCursor.count)
        assertTrue(heCursor.moveToFirst())
        assertEquals("he-1", heCursor.getString(heCursor.getColumnIndexOrThrow("id")))
        assertEquals(250, heCursor.getInt(heCursor.getColumnIndexOrThrow("amountMl")))
        assertTrue(heCursor.moveToNext())
        assertEquals("he-2", heCursor.getString(heCursor.getColumnIndexOrThrow("id")))
        assertEquals(500, heCursor.getInt(heCursor.getColumnIndexOrThrow("amountMl")))
        heCursor.close()

        // Verify body_weight_entries in version 2 is operational
        db.execSQL(
            "INSERT INTO body_weight_entries (id, weightGrams, measuredAt, measurementDate, createdAt, note, timeZoneId) " +
                    "VALUES ('bw-1', 74500, 3000, '2024-11-10', 3000, 'Post-workout', 'UTC')"
        )
        val bwCursor = db.query("SELECT * FROM body_weight_entries WHERE id = 'bw-1'")
        assertEquals(1, bwCursor.count)
        assertTrue(bwCursor.moveToFirst())
        assertEquals(74500, bwCursor.getInt(bwCursor.getColumnIndexOrThrow("weightGrams")))
        assertEquals("Post-workout", bwCursor.getString(bwCursor.getColumnIndexOrThrow("note")))
        bwCursor.close()

        db.close()
    }

    @Test
    @Throws(IOException::class)
    fun testMigrate3To4Empty() {
        val name = "migration-3-to-4-empty"
        var db = helper.createDatabase(name, 3)
        db.close()

        db = helper.runMigrationsAndValidate(name, 4, true, SprintDatabase.MIGRATION_3_4)
        for (table in listOf("workout_sessions", "workout_exercises", "workout_sets", "workout_routines", "routine_exercises", "routine_sets")) {
            val cursor = db.query("SELECT COUNT(*) FROM $table")
            assertTrue(cursor.moveToFirst())
            assertEquals(0, cursor.getInt(0))
            cursor.close()
        }
        db.close()
    }

    @Test
    @Throws(IOException::class)
    fun testMigrate3To4PopulatedPreservesAllDataAndExactValues() {
        val name = "migration-3-to-4-populated"
        var db = helper.createDatabase(name, 3)
        db.execSQL("INSERT INTO step_goals (id, targetSteps, effectiveDate, createdAt, timeZoneId) VALUES ('sg-v3', 10500, '2026-11-14', 1000, 'UTC')")
        db.execSQL("INSERT INTO hydration_goals (id, targetMl, effectiveDate, createdAt, timeZoneId) VALUES ('hg-v3', 2800, '2026-11-14', 1000, 'UTC')")
        db.execSQL("INSERT INTO hydration_entries (id, amountMl, consumedAt, createdAt, consumptionDate, timeZoneId) VALUES ('he-v3', 350, 2000, 2000, '2026-11-14', 'UTC')")
        db.execSQL("INSERT INTO body_weight_entries (id, weightGrams, measuredAt, measurementDate, createdAt, note, timeZoneId) VALUES ('bw-v3', 73500, 3000, '2026-11-14', 3000, 'Morning baseline', 'UTC')")
        db.execSQL("INSERT INTO local_step_days (sessionId, localDate, timeZoneId, count, windowStart, windowEnd, queriedAt, coverage) VALUES ('sess-v3', '2026-11-14', 'UTC', 5420, 1000, 5000, 5000, 'FULL')")
        db.close()

        db = helper.runMigrationsAndValidate(name, 4, true, SprintDatabase.MIGRATION_3_4)

        // Verify Step Goals - all columns asserted
        val sgCursor = db.query("SELECT * FROM step_goals WHERE id = 'sg-v3'")
        assertTrue(sgCursor.moveToFirst())
        assertEquals("sg-v3", sgCursor.getString(sgCursor.getColumnIndexOrThrow("id")))
        assertEquals(10500L, sgCursor.getLong(sgCursor.getColumnIndexOrThrow("targetSteps")))
        assertEquals("2026-11-14", sgCursor.getString(sgCursor.getColumnIndexOrThrow("effectiveDate")))
        assertEquals(1000L, sgCursor.getLong(sgCursor.getColumnIndexOrThrow("createdAt")))
        assertEquals("UTC", sgCursor.getString(sgCursor.getColumnIndexOrThrow("timeZoneId")))
        sgCursor.close()

        // Verify Hydration Goals - all columns asserted
        val hgCursor = db.query("SELECT * FROM hydration_goals WHERE id = 'hg-v3'")
        assertTrue(hgCursor.moveToFirst())
        assertEquals("hg-v3", hgCursor.getString(hgCursor.getColumnIndexOrThrow("id")))
        assertEquals(2800, hgCursor.getInt(hgCursor.getColumnIndexOrThrow("targetMl")))
        assertEquals("2026-11-14", hgCursor.getString(hgCursor.getColumnIndexOrThrow("effectiveDate")))
        assertEquals(1000L, hgCursor.getLong(hgCursor.getColumnIndexOrThrow("createdAt")))
        assertEquals("UTC", hgCursor.getString(hgCursor.getColumnIndexOrThrow("timeZoneId")))
        hgCursor.close()

        // Verify Hydration Entries - all columns asserted
        val heCursor = db.query("SELECT * FROM hydration_entries WHERE id = 'he-v3'")
        assertTrue(heCursor.moveToFirst())
        assertEquals("he-v3", heCursor.getString(heCursor.getColumnIndexOrThrow("id")))
        assertEquals(350, heCursor.getInt(heCursor.getColumnIndexOrThrow("amountMl")))
        assertEquals(2000L, heCursor.getLong(heCursor.getColumnIndexOrThrow("consumedAt")))
        assertEquals(2000L, heCursor.getLong(heCursor.getColumnIndexOrThrow("createdAt")))
        assertEquals("2026-11-14", heCursor.getString(heCursor.getColumnIndexOrThrow("consumptionDate")))
        assertEquals("UTC", heCursor.getString(heCursor.getColumnIndexOrThrow("timeZoneId")))
        heCursor.close()

        // Verify Body Weight - all columns asserted
        val bwCursor = db.query("SELECT * FROM body_weight_entries WHERE id = 'bw-v3'")
        assertTrue(bwCursor.moveToFirst())
        assertEquals("bw-v3", bwCursor.getString(bwCursor.getColumnIndexOrThrow("id")))
        assertEquals(73500, bwCursor.getInt(bwCursor.getColumnIndexOrThrow("weightGrams")))
        assertEquals(3000L, bwCursor.getLong(bwCursor.getColumnIndexOrThrow("measuredAt")))
        assertEquals("2026-11-14", bwCursor.getString(bwCursor.getColumnIndexOrThrow("measurementDate")))
        assertEquals(3000L, bwCursor.getLong(bwCursor.getColumnIndexOrThrow("createdAt")))
        assertEquals("Morning baseline", bwCursor.getString(bwCursor.getColumnIndexOrThrow("note")))
        assertEquals("UTC", bwCursor.getString(bwCursor.getColumnIndexOrThrow("timeZoneId")))
        bwCursor.close()

        // Verify Local Step Days - all columns asserted
        val lsdCursor = db.query("SELECT * FROM local_step_days WHERE sessionId = 'sess-v3'")
        assertTrue(lsdCursor.moveToFirst())
        assertEquals("sess-v3", lsdCursor.getString(lsdCursor.getColumnIndexOrThrow("sessionId")))
        assertEquals("2026-11-14", lsdCursor.getString(lsdCursor.getColumnIndexOrThrow("localDate")))
        assertEquals("UTC", lsdCursor.getString(lsdCursor.getColumnIndexOrThrow("timeZoneId")))
        assertEquals(5420L, lsdCursor.getLong(lsdCursor.getColumnIndexOrThrow("count")))
        assertEquals(1000L, lsdCursor.getLong(lsdCursor.getColumnIndexOrThrow("windowStart")))
        assertEquals(5000L, lsdCursor.getLong(lsdCursor.getColumnIndexOrThrow("windowEnd")))
        assertEquals(5000L, lsdCursor.getLong(lsdCursor.getColumnIndexOrThrow("queriedAt")))
        assertEquals("FULL", lsdCursor.getString(lsdCursor.getColumnIndexOrThrow("coverage")))
        lsdCursor.close()

        // Verify workout tables work in migrated v4 database
        db.execSQL("INSERT INTO workout_sessions (id, title, status, startTimeEpochMs, elapsedSeconds, localDate, timeZoneId, createdAtEpochMs, updatedAtEpochMs) VALUES ('w-1', 'Push Day', 'COMPLETED', 10000, 3600, '2026-11-15', 'UTC', 10000, 13600)")
        db.execSQL("INSERT INTO workout_exercises (id, sessionId, exerciseCatalogId, exerciseNameSnapshot, displayOrder, measurementType) VALUES ('we-1', 'w-1', 'barbell_bench_press', 'Barbell Bench Press', 0, 'WEIGHT_AND_REPS')")
        db.execSQL("INSERT INTO workout_sets (id, exerciseId, setNumber, setCategory, weightGrams, reps, isCompleted) VALUES ('ws-1', 'we-1', 1, 'NORMAL', 80000, 10, 1)")

        val wsCursor = db.query("SELECT * FROM workout_sessions WHERE id = 'w-1'")
        assertTrue(wsCursor.moveToFirst())
        assertEquals("Push Day", wsCursor.getString(wsCursor.getColumnIndexOrThrow("title")))
        assertEquals(3600L, wsCursor.getLong(wsCursor.getColumnIndexOrThrow("elapsedSeconds")))
        wsCursor.close()

        val setCursor = db.query("SELECT * FROM workout_sets WHERE id = 'ws-1'")
        assertTrue(setCursor.moveToFirst())
        assertEquals(80000, setCursor.getInt(setCursor.getColumnIndexOrThrow("weightGrams")))
        assertEquals(10, setCursor.getInt(setCursor.getColumnIndexOrThrow("reps")))
        setCursor.close()

        db.close()
    }

    @Test
    @Throws(IOException::class)
    fun testMigrateFullChainV1ToV4Populated() {
        val name = "migration-1-to-4-chain"
        var db = helper.createDatabase(name, 1)
        db.execSQL("INSERT INTO step_goals (id, targetSteps, effectiveDate, createdAt, timeZoneId) VALUES ('sg-chain', 12000, '2026-11-14', 1000, 'UTC')")
        db.execSQL("INSERT INTO hydration_goals (id, targetMl, effectiveDate, createdAt, timeZoneId) VALUES ('hg-chain', 3000, '2026-11-14', 1000, 'UTC')")
        db.execSQL("INSERT INTO hydration_entries (id, amountMl, consumedAt, createdAt, consumptionDate, timeZoneId) VALUES ('he-chain', 500, 2000, 2000, '2026-11-14', 'UTC')")
        db.close()

        db = helper.runMigrationsAndValidate(
            name, 4, true,
            SprintDatabase.MIGRATION_1_2,
            SprintDatabase.MIGRATION_2_3,
            SprintDatabase.MIGRATION_3_4
        )

        val sgCursor = db.query("SELECT * FROM step_goals WHERE id = 'sg-chain'")
        assertTrue(sgCursor.moveToFirst())
        assertEquals(12000L, sgCursor.getLong(sgCursor.getColumnIndexOrThrow("targetSteps")))
        sgCursor.close()

        val heCursor = db.query("SELECT * FROM hydration_entries WHERE id = 'he-chain'")
        assertTrue(heCursor.moveToFirst())
        assertEquals(500, heCursor.getInt(heCursor.getColumnIndexOrThrow("amountMl")))
        heCursor.close()

        db.close()
    }

    @Test
    @Throws(IOException::class)
    fun testMigrate2To4ChainPopulated() {
        val name = "migration-2-to-4-chain"
        var db = helper.createDatabase(name, 2)
        db.execSQL("INSERT INTO step_goals (id, targetSteps, effectiveDate, createdAt, timeZoneId) VALUES ('sg-2to4', 9500, '2026-11-14', 1000, 'UTC')")
        db.execSQL("INSERT INTO hydration_goals (id, targetMl, effectiveDate, createdAt, timeZoneId) VALUES ('hg-2to4', 2500, '2026-11-14', 1000, 'UTC')")
        db.execSQL("INSERT INTO hydration_entries (id, amountMl, consumedAt, createdAt, consumptionDate, timeZoneId) VALUES ('he-2to4', 400, 2000, 2000, '2026-11-14', 'UTC')")
        db.execSQL("INSERT INTO body_weight_entries (id, weightGrams, measuredAt, measurementDate, createdAt, note, timeZoneId) VALUES ('bw-2to4', 72000, 3000, '2026-11-14', 3000, 'Morning', 'UTC')")
        db.close()

        db = helper.runMigrationsAndValidate(
            name, 4, true,
            SprintDatabase.MIGRATION_2_3,
            SprintDatabase.MIGRATION_3_4
        )

        // Verify Step Goals
        val sg = db.query("SELECT * FROM step_goals WHERE id = 'sg-2to4'")
        assertTrue(sg.moveToFirst())
        assertEquals(9500L, sg.getLong(sg.getColumnIndexOrThrow("targetSteps")))
        assertEquals("2026-11-14", sg.getString(sg.getColumnIndexOrThrow("effectiveDate")))
        assertEquals(1000L, sg.getLong(sg.getColumnIndexOrThrow("createdAt")))
        assertEquals("UTC", sg.getString(sg.getColumnIndexOrThrow("timeZoneId")))
        sg.close()

        // Verify Hydration Goals
        val hg = db.query("SELECT * FROM hydration_goals WHERE id = 'hg-2to4'")
        assertTrue(hg.moveToFirst())
        assertEquals(2500, hg.getInt(hg.getColumnIndexOrThrow("targetMl")))
        hg.close()

        // Verify Hydration Entries
        val he = db.query("SELECT * FROM hydration_entries WHERE id = 'he-2to4'")
        assertTrue(he.moveToFirst())
        assertEquals(400, he.getInt(he.getColumnIndexOrThrow("amountMl")))
        he.close()

        // Verify Body Weight
        val bw = db.query("SELECT * FROM body_weight_entries WHERE id = 'bw-2to4'")
        assertTrue(bw.moveToFirst())
        assertEquals(72000, bw.getInt(bw.getColumnIndexOrThrow("weightGrams")))
        bw.close()

        db.close()
    }

    @Test
    @Throws(IOException::class)
    fun testMigrate4To5Empty() {
        val name = "migration-4-to-5-empty"
        var db = helper.createDatabase(name, 4)
        db.close()

        db = helper.runMigrationsAndValidate(name, 5, true, SprintDatabase.MIGRATION_4_5)
        for (table in listOf("sync_outbox", "sync_state")) {
            val cursor = db.query("SELECT COUNT(*) FROM $table")
            assertTrue(cursor.moveToFirst())
            assertEquals(0, cursor.getInt(0))
            cursor.close()
        }
        db.close()
    }

    @Test
    @Throws(IOException::class)
    fun testMigrate4To5PopulatedPreservesAllDataAndExactValues() {
        val name = "migration-4-to-5-populated"
        var db = helper.createDatabase(name, 4)
        db.execSQL("INSERT INTO step_goals (id, targetSteps, effectiveDate, createdAt, timeZoneId) VALUES ('sg-v4', 11000, '2026-11-15', 1000, 'UTC')")
        db.execSQL("INSERT INTO hydration_goals (id, targetMl, effectiveDate, createdAt, timeZoneId) VALUES ('hg-v4', 3200, '2026-11-15', 1000, 'UTC')")
        db.execSQL("INSERT INTO hydration_entries (id, amountMl, consumedAt, createdAt, consumptionDate, timeZoneId) VALUES ('he-v4', 500, 2000, 2000, '2026-11-15', 'UTC')")
        db.execSQL("INSERT INTO body_weight_entries (id, weightGrams, measuredAt, measurementDate, createdAt, note, timeZoneId) VALUES ('bw-v4', 75000, 3000, '2026-11-15', 3000, 'Post run', 'UTC')")
        db.execSQL("INSERT INTO workout_sessions (id, title, status, startTimeEpochMs, elapsedSeconds, localDate, timeZoneId, createdAtEpochMs, updatedAtEpochMs) VALUES ('ws-v4', 'Leg Day', 'COMPLETED', 1700000000000, 3600, '2026-11-15', 'UTC', 1700000000000, 1700000000000)")
        db.close()

        db = helper.runMigrationsAndValidate(name, 5, true, SprintDatabase.MIGRATION_4_5)

        // Verify Step Goals preserved
        val sg = db.query("SELECT * FROM step_goals WHERE id = 'sg-v4'")
        assertTrue(sg.moveToFirst())
        assertEquals(11000L, sg.getLong(sg.getColumnIndexOrThrow("targetSteps")))
        sg.close()

        // Verify Workout Session preserved
        val ws = db.query("SELECT * FROM workout_sessions WHERE id = 'ws-v4'")
        assertTrue(ws.moveToFirst())
        assertEquals("Leg Day", ws.getString(ws.getColumnIndexOrThrow("title")))
        assertEquals("COMPLETED", ws.getString(ws.getColumnIndexOrThrow("status")))
        ws.close()

        // Verify sync_outbox is operational in version 5
        db.execSQL("INSERT INTO sync_outbox (id, entityType, entityId, mutationType, payloadJson, createdAtEpochMs, attemptCount) VALUES ('outbox-1', 'STEP_GOAL', 'sg-v4', 'UPSERT', '{\"steps\":11000}', 5000, 0)")
        val outboxCursor = db.query("SELECT * FROM sync_outbox WHERE id = 'outbox-1'")
        assertTrue(outboxCursor.moveToFirst())
        assertEquals("STEP_GOAL", outboxCursor.getString(outboxCursor.getColumnIndexOrThrow("entityType")))
        assertEquals("UPSERT", outboxCursor.getString(outboxCursor.getColumnIndexOrThrow("mutationType")))
        outboxCursor.close()

        // Verify sync_state is operational in version 5
        db.execSQL("INSERT INTO sync_state (`key`, `value`, updatedAtEpochMs) VALUES ('last_sync', '1700000000', 6000)")
        val stateCursor = db.query("SELECT * FROM sync_state WHERE `key` = 'last_sync'")
        assertTrue(stateCursor.moveToFirst())
        assertEquals("1700000000", stateCursor.getString(stateCursor.getColumnIndexOrThrow("value")))
        stateCursor.close()

        db.close()
    }

    @Test
    @Throws(IOException::class)
    fun testFullMigrationChain1To5() {
        val name = "migration-full-1-to-5"
        var db = helper.createDatabase(name, 1)
        db.execSQL("INSERT INTO step_goals (id, targetSteps, effectiveDate, createdAt, timeZoneId) VALUES ('sg-full', 12500, '2026-11-15', 1000, 'UTC')")
        db.close()

        db = helper.runMigrationsAndValidate(
            name, 5, true,
            SprintDatabase.MIGRATION_1_2,
            SprintDatabase.MIGRATION_2_3,
            SprintDatabase.MIGRATION_3_4,
            SprintDatabase.MIGRATION_4_5
        )

        val sg = db.query("SELECT * FROM step_goals WHERE id = 'sg-full'")
        assertTrue(sg.moveToFirst())
        assertEquals(12500L, sg.getLong(sg.getColumnIndexOrThrow("targetSteps")))
        sg.close()

        val outbox = db.query("SELECT COUNT(*) FROM sync_outbox")
        assertTrue(outbox.moveToFirst())
        assertEquals(0, outbox.getInt(0))
        outbox.close()

        db.close()
    }
}

