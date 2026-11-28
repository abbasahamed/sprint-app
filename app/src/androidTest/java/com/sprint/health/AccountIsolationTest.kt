package com.sprint.health

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.sprint.health.data.local.SprintDatabase
import com.sprint.health.data.local.entity.WorkoutRoutineEntity
import com.sprint.health.data.workout.RoomRoutineRepository
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.util.UUID

@RunWith(AndroidJUnit4::class)
class AccountIsolationTest {

    private lateinit var context: Context
    private val userAlpha = "user_alpha_uuid_${UUID.randomUUID()}"
    private val userBeta = "user_beta_uuid_${UUID.randomUUID()}"

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
    }

    @After
    fun tearDown() {
        SprintDatabase.closeAccount(userAlpha)
        SprintDatabase.closeAccount(userBeta)
    }

    @Test
    fun multiTenantDatabases_areStrictlyIsolated() = runBlocking {
        // 1. Initialize User Alpha Database and insert a routine
        val dbAlpha = SprintDatabase.forAccount(context, userAlpha)
        val routineDaoAlpha = dbAlpha.workoutRoutineDao()
        val routineAlphaId = UUID.randomUUID().toString()

        routineDaoAlpha.insertRoutine(
            WorkoutRoutineEntity(
                id = routineAlphaId,
                name = "User Alpha Push Day",
                description = "Chest and triceps workout",
                targetMuscles = "Chest, Triceps",
                equipment = "Barbell, Dumbbell",
                difficulty = "Intermediate",
                estimatedMinutes = 55,
                isCustom = true,
                createdAtEpochMs = System.currentTimeMillis(),
                updatedAtEpochMs = System.currentTimeMillis()
            )
        )

        val repoAlpha = RoomRoutineRepository(dbAlpha)
        val alphaRoutines = repoAlpha.getCustomRoutines().first()
        assertEquals(1, alphaRoutines.size)
        assertEquals("User Alpha Push Day", alphaRoutines[0].name)

        // 2. Initialize User Beta Database and verify zero rows from User Alpha
        val dbBeta = SprintDatabase.forAccount(context, userBeta)
        val repoBeta = RoomRoutineRepository(dbBeta)
        val betaRoutinesInitial = repoBeta.getCustomRoutines().first()
        assertEquals("User Beta must see ZERO routines from User Alpha", 0, betaRoutinesInitial.size)

        // 3. Insert User Beta Routine
        val routineDaoBeta = dbBeta.workoutRoutineDao()
        val routineBetaId = UUID.randomUUID().toString()
        routineDaoBeta.insertRoutine(
            WorkoutRoutineEntity(
                id = routineBetaId,
                name = "User Beta Pull Day",
                description = "Back and biceps workout",
                targetMuscles = "Back, Biceps",
                equipment = "Barbell, Pull-up bar",
                difficulty = "Advanced",
                estimatedMinutes = 60,
                isCustom = true,
                createdAtEpochMs = System.currentTimeMillis(),
                updatedAtEpochMs = System.currentTimeMillis()
            )
        )

        val betaRoutinesAfter = repoBeta.getCustomRoutines().first()
        assertEquals(1, betaRoutinesAfter.size)
        assertEquals("User Beta Pull Day", betaRoutinesAfter[0].name)

        // 4. Re-verify User Alpha remains strictly isolated and unchanged
        val alphaRoutinesFinal = repoAlpha.getCustomRoutines().first()
        assertEquals(1, alphaRoutinesFinal.size)
        assertEquals("User Alpha Push Day", alphaRoutinesFinal[0].name)
        assertNotEquals(alphaRoutinesFinal[0].id, betaRoutinesAfter[0].id)

        // 5. Verify Legacy Database remains quarantined and distinct
        val legacyDb = SprintDatabase.getInstance(context)
        assertNotSame(dbAlpha, legacyDb)
        assertNotSame(dbBeta, legacyDb)
    }
}
