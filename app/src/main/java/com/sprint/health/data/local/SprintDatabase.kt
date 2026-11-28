package com.sprint.health.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.sprint.health.data.local.dao.BodyWeightEntryDao
import com.sprint.health.data.local.dao.HydrationEntryDao
import com.sprint.health.data.local.dao.HydrationGoalDao
import com.sprint.health.data.local.dao.LocalStepDayDao
import com.sprint.health.data.local.dao.StepGoalDao
import com.sprint.health.data.local.dao.SyncOutboxDao
import com.sprint.health.data.local.dao.SyncStateDao
import com.sprint.health.data.local.dao.WorkoutExerciseDao
import com.sprint.health.data.local.dao.WorkoutRoutineDao
import com.sprint.health.data.local.dao.WorkoutSessionDao
import com.sprint.health.data.local.dao.WorkoutSetDao
import com.sprint.health.data.local.entity.BodyWeightEntryEntity
import com.sprint.health.data.local.entity.HydrationEntryEntity
import com.sprint.health.data.local.entity.HydrationGoalEntity
import com.sprint.health.data.local.entity.LocalStepDayEntity
import com.sprint.health.data.local.entity.RoutineExerciseEntity
import com.sprint.health.data.local.entity.RoutineSetEntity
import com.sprint.health.data.local.entity.StepGoalEntity
import com.sprint.health.data.local.entity.SyncOutboxEntity
import com.sprint.health.data.local.entity.SyncStateEntity
import com.sprint.health.data.local.entity.WorkoutExerciseEntity
import com.sprint.health.data.local.entity.WorkoutRoutineEntity
import com.sprint.health.data.local.entity.WorkoutSessionEntity
import com.sprint.health.data.local.entity.WorkoutSetEntity

@Database(
    entities = [
        StepGoalEntity::class,
        HydrationEntryEntity::class,
        HydrationGoalEntity::class,
        BodyWeightEntryEntity::class,
        LocalStepDayEntity::class,
        WorkoutSessionEntity::class,
        WorkoutExerciseEntity::class,
        WorkoutSetEntity::class,
        WorkoutRoutineEntity::class,
        RoutineExerciseEntity::class,
        RoutineSetEntity::class,
        SyncOutboxEntity::class,
        SyncStateEntity::class
    ],
    version = 6,
    exportSchema = true
)
abstract class SprintDatabase : RoomDatabase() {

    abstract fun stepGoalDao(): StepGoalDao
    abstract fun hydrationEntryDao(): HydrationEntryDao
    abstract fun hydrationGoalDao(): HydrationGoalDao
    abstract fun bodyWeightEntryDao(): BodyWeightEntryDao
    abstract fun localStepDayDao(): LocalStepDayDao
    abstract fun workoutSessionDao(): WorkoutSessionDao
    abstract fun workoutExerciseDao(): WorkoutExerciseDao
    abstract fun workoutSetDao(): WorkoutSetDao
    abstract fun workoutRoutineDao(): WorkoutRoutineDao
    abstract fun syncOutboxDao(): SyncOutboxDao
    abstract fun syncStateDao(): SyncStateDao

    companion object {
        const val DATABASE_NAME = "sprint_health.db"

        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `body_weight_entries` (
                        `id` TEXT NOT NULL,
                        `weightGrams` INTEGER NOT NULL,
                        `measuredAt` INTEGER NOT NULL,
                        `measurementDate` TEXT NOT NULL,
                        `createdAt` INTEGER NOT NULL,
                        `note` TEXT,
                        `timeZoneId` TEXT NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_body_weight_entries_measurementDate` ON `body_weight_entries` (`measurementDate`)"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_body_weight_entries_measuredAt` ON `body_weight_entries` (`measuredAt`)"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_body_weight_entries_measurementDate_measuredAt` ON `body_weight_entries` (`measurementDate`, `measuredAt`)"
                )
            }
        }

        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("""CREATE TABLE IF NOT EXISTS `local_step_days` (`sessionId` TEXT NOT NULL, `localDate` TEXT NOT NULL, `timeZoneId` TEXT NOT NULL, `count` INTEGER NOT NULL, `windowStart` INTEGER NOT NULL, `windowEnd` INTEGER NOT NULL, `queriedAt` INTEGER NOT NULL, `coverage` TEXT NOT NULL, PRIMARY KEY(`sessionId`, `localDate`, `timeZoneId`))""")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_local_step_days_localDate` ON `local_step_days` (`localDate`)")
            }
        }

        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                // 1. workout_sessions
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `workout_sessions` (
                        `id` TEXT NOT NULL,
                        `title` TEXT NOT NULL,
                        `status` TEXT NOT NULL,
                        `startTimeEpochMs` INTEGER NOT NULL,
                        `endTimeEpochMs` INTEGER,
                        `elapsedSeconds` INTEGER NOT NULL,
                        `lastActiveEpochMs` INTEGER,
                        `localDate` TEXT NOT NULL,
                        `timeZoneId` TEXT NOT NULL,
                        `notes` TEXT,
                        `routineId` TEXT,
                        `createdAtEpochMs` INTEGER NOT NULL,
                        `updatedAtEpochMs` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_workout_sessions_status` ON `workout_sessions` (`status`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_workout_sessions_localDate` ON `workout_sessions` (`localDate`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_workout_sessions_startTimeEpochMs` ON `workout_sessions` (`startTimeEpochMs`)")

                // 2. workout_exercises
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `workout_exercises` (
                        `id` TEXT NOT NULL,
                        `sessionId` TEXT NOT NULL,
                        `exerciseCatalogId` TEXT NOT NULL,
                        `exerciseNameSnapshot` TEXT NOT NULL,
                        `displayOrder` INTEGER NOT NULL,
                        `measurementType` TEXT NOT NULL,
                        `notes` TEXT,
                        PRIMARY KEY(`id`),
                        FOREIGN KEY(`sessionId`) REFERENCES `workout_sessions`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_workout_exercises_sessionId` ON `workout_exercises` (`sessionId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_workout_exercises_exerciseCatalogId` ON `workout_exercises` (`exerciseCatalogId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_workout_exercises_sessionId_displayOrder` ON `workout_exercises` (`sessionId`, `displayOrder`)")

                // 3. workout_sets
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `workout_sets` (
                        `id` TEXT NOT NULL,
                        `exerciseId` TEXT NOT NULL,
                        `setNumber` INTEGER NOT NULL,
                        `setCategory` TEXT NOT NULL,
                        `weightGrams` INTEGER,
                        `reps` INTEGER,
                        `durationSeconds` INTEGER,
                        `distanceMeters` INTEGER,
                        `isCompleted` INTEGER NOT NULL,
                        `completedAtEpochMs` INTEGER,
                        `rpe` REAL,
                        PRIMARY KEY(`id`),
                        FOREIGN KEY(`exerciseId`) REFERENCES `workout_exercises`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_workout_sets_exerciseId` ON `workout_sets` (`exerciseId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_workout_sets_exerciseId_setNumber` ON `workout_sets` (`exerciseId`, `setNumber`)")

                // 4. workout_routines
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `workout_routines` (
                        `id` TEXT NOT NULL,
                        `name` TEXT NOT NULL,
                        `description` TEXT NOT NULL,
                        `targetMuscles` TEXT NOT NULL,
                        `equipment` TEXT NOT NULL,
                        `difficulty` TEXT NOT NULL,
                        `estimatedMinutes` INTEGER NOT NULL,
                        `isCustom` INTEGER NOT NULL,
                        `createdAtEpochMs` INTEGER NOT NULL,
                        `updatedAtEpochMs` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_workout_routines_isCustom` ON `workout_routines` (`isCustom`)")

                // 5. routine_exercises
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `routine_exercises` (
                        `id` TEXT NOT NULL,
                        `routineId` TEXT NOT NULL,
                        `exerciseCatalogId` TEXT NOT NULL,
                        `exerciseName` TEXT NOT NULL,
                        `displayOrder` INTEGER NOT NULL,
                        `targetSets` INTEGER NOT NULL,
                        `targetRepsOrDuration` TEXT NOT NULL,
                        `restSeconds` INTEGER NOT NULL,
                        PRIMARY KEY(`id`),
                        FOREIGN KEY(`routineId`) REFERENCES `workout_routines`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_routine_exercises_routineId` ON `routine_exercises` (`routineId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_routine_exercises_routineId_displayOrder` ON `routine_exercises` (`routineId`, `displayOrder`)")

                // 6. routine_sets
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `routine_sets` (
                        `id` TEXT NOT NULL,
                        `routineExerciseId` TEXT NOT NULL,
                        `setNumber` INTEGER NOT NULL,
                        `targetWeightGrams` INTEGER,
                        `targetReps` INTEGER,
                        `targetDurationSeconds` INTEGER,
                        PRIMARY KEY(`id`),
                        FOREIGN KEY(`routineExerciseId`) REFERENCES `routine_exercises`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_routine_sets_routineExerciseId` ON `routine_sets` (`routineExerciseId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_routine_sets_routineExerciseId_setNumber` ON `routine_sets` (`routineExerciseId`, `setNumber`)")
            }
        }

        val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                // 1. sync_outbox
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `sync_outbox` (
                        `id` TEXT NOT NULL,
                        `entityType` TEXT NOT NULL,
                        `entityId` TEXT NOT NULL,
                        `mutationType` TEXT NOT NULL,
                        `payloadJson` TEXT NOT NULL,
                        `createdAtEpochMs` INTEGER NOT NULL,
                        `attemptCount` INTEGER NOT NULL,
                        `lastAttemptEpochMs` INTEGER,
                        `errorMessage` TEXT,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_sync_outbox_createdAtEpochMs` ON `sync_outbox` (`createdAtEpochMs`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_sync_outbox_entityType_entityId` ON `sync_outbox` (`entityType`, `entityId`)")

                // 2. sync_state
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `sync_state` (
                        `key` TEXT NOT NULL,
                        `value` TEXT NOT NULL,
                        `updatedAtEpochMs` INTEGER NOT NULL,
                        PRIMARY KEY(`key`)
                    )
                    """.trimIndent()
                )
            }
        }

        val MIGRATION_5_6 = object : Migration(5, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("""CREATE TABLE sync_outbox_v6 (
                    enqueueSequence INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                    id TEXT NOT NULL, entityType TEXT NOT NULL, entityId TEXT NOT NULL,
                    mutationType TEXT NOT NULL, payloadJson TEXT NOT NULL, createdAtEpochMs INTEGER NOT NULL,
                    attemptCount INTEGER NOT NULL, lastAttemptEpochMs INTEGER, errorMessage TEXT,
                    dispatchedGraphJson TEXT
                )""")
                // Physical row order is the surviving enqueue evidence from v5.
                // Earlier REPLACE operations may already have changed it. Do not reconstruct from clocks or UUIDs.
                db.execSQL("""INSERT INTO sync_outbox_v6 (id, entityType, entityId, mutationType,
                    payloadJson, createdAtEpochMs, attemptCount, lastAttemptEpochMs, errorMessage)
                    SELECT id, entityType, entityId, mutationType, payloadJson, createdAtEpochMs,
                    attemptCount, lastAttemptEpochMs, errorMessage FROM sync_outbox ORDER BY rowid""")
                db.execSQL("DROP TABLE sync_outbox")
                db.execSQL("ALTER TABLE sync_outbox_v6 RENAME TO sync_outbox")
                db.execSQL("CREATE UNIQUE INDEX index_sync_outbox_id ON sync_outbox(id)")
                db.execSQL("CREATE INDEX index_sync_outbox_createdAtEpochMs ON sync_outbox(createdAtEpochMs)")
                db.execSQL("CREATE INDEX index_sync_outbox_entityType_entityId ON sync_outbox(entityType, entityId)")
            }
        }

        @Volatile
        private var INSTANCE: SprintDatabase? = null
        private val accountInstances = java.util.concurrent.ConcurrentHashMap<String, SprintDatabase>()

        fun getInstance(context: Context): SprintDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: buildDatabase(context.applicationContext).also { INSTANCE = it }
            }
        }

        fun forAccount(context: Context, accountId: String): SprintDatabase {
            require(accountId.isNotBlank())
            check(com.sprint.health.data.privacy.DeletionJournal(context).stage(accountId) == null) { "Account deletion blocks storage access" }
            val hash = hashAccountId(accountId)
            return accountInstances.computeIfAbsent(hash) {
                buildAccountDatabase(context.applicationContext, "sprint_health_user_$hash.db")
            }
        }

        internal fun openOwnedAccount(context: Context, accountId: String): SprintDatabase {
            require(accountId.isNotBlank())
            check(com.sprint.health.data.privacy.DeletionJournal(context).stage(accountId) == null) { "Account deletion blocks storage access" }
            return buildAccountDatabase(context.applicationContext, "sprint_health_user_${hashAccountId(accountId)}.db")
        }

        fun closeAccount(accountId: String?) {
            if (accountId == null) return
            closeAccountHash(hashAccountId(accountId))
        }

        internal fun closeAccountHash(hash: String) {
            accountInstances.remove(hash)?.let { db ->
                if (db.isOpen) db.close()
            }
        }

        internal fun hashAccountId(accountId: String): String {
            val md = java.security.MessageDigest.getInstance("SHA-256")
            val bytes = md.digest(accountId.toByteArray(Charsets.UTF_8))
            return bytes.joinToString("") { "%02x".format(it) }.take(16)
        }

        private fun buildAccountDatabase(context: Context, name: String): SprintDatabase {
            return Room.databaseBuilder(
                context,
                SprintDatabase::class.java,
                name
            )
                .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5, MIGRATION_5_6)
                .build()
        }

        private fun buildDatabase(context: Context): SprintDatabase {
            return Room.databaseBuilder(
                context,
                SprintDatabase::class.java,
                DATABASE_NAME
            )
                .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5, MIGRATION_5_6)
                .addCallback(com.sprint.health.data.adoption.GuestAdoptionLedger)
                .build()
        }

        fun createInMemory(context: Context): SprintDatabase {
            return Room.inMemoryDatabaseBuilder(
                context,
                SprintDatabase::class.java
            )
                .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5, MIGRATION_5_6)
                .allowMainThreadQueries()
                .build()
        }
    }
}
