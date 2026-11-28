package com.sprint.health.data.privacy

import android.content.Context
import com.sprint.health.data.account.AccountProfileRepository
import com.sprint.health.data.local.SprintDatabase
import com.sprint.health.data.sync.SyncMappers
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.time.Instant
import java.time.format.DateTimeFormatter

class DataExportManager(
    private val context: Context,
    private val database: SprintDatabase,
    private val profileRepository: AccountProfileRepository,
    private val lease: com.sprint.health.data.account.AccountLease? = null
) {

    private suspend fun <T> accountIO(block: suspend () -> T): T =
        if (lease != null) lease.run { withContext(Dispatchers.IO) { block() } }
        else withContext(Dispatchers.IO) { block() }

    suspend fun generateExportJson(): String = accountIO {
        lease?.requireActive()
        val now = System.currentTimeMillis()
        val isoNow = DateTimeFormatter.ISO_INSTANT.format(Instant.ofEpochMilli(now))

        val root = JSONObject().apply {
            put("schemaVersion", 1)
            put("exportedAtEpochMs", now)
            put("exportedAtIso", isoNow)
            put("app", "Sprint")
            put("appVersion", "0.1.0-alpha.1")

            // Profile
            val profile = profileRepository.getProfile()
            if (profile != null) {
                put("account", JSONObject().apply {
                    put("id", profile.id)
                    put("displayName", profile.displayName)
                    put("dateOfBirth", profile.dateOfBirth)
                    put("heightMm", profile.heightMm)
                    put("preferredUnits", profile.preferredUnits)
                    val goalsArr = JSONArray()
                    profile.fitnessGoals.forEach { goalsArr.put(it) }
                    put("fitnessGoals", goalsArr)
                    put("weeklyWorkoutTarget", profile.weeklyWorkoutTarget)
                    put("onboardingCompleted", profile.onboardingCompleted)
                })
            }

            // Health
            put("health", JSONObject().apply {
                // Step Goals
                val stepGoals = database.stepGoalDao().getAllGoals()
                val sgArr = JSONArray()
                stepGoals.forEach { goal ->
                    sgArr.put(JSONObject().apply {
                        put("id", goal.id)
                        put("targetSteps", goal.targetSteps)
                        put("effectiveDate", goal.effectiveDate)
                        put("createdAtEpochMs", goal.createdAt)
                        put("timeZoneId", goal.timeZoneId)
                    })
                }
                put("stepGoals", sgArr)

                // Hydration Goals
                val hydrationGoals = database.hydrationGoalDao().getAllGoals()
                val hgArr = JSONArray()
                hydrationGoals.forEach { goal ->
                    hgArr.put(JSONObject().apply {
                        put("id", goal.id)
                        put("targetMl", goal.targetMl)
                        put("effectiveDate", goal.effectiveDate)
                        put("createdAtEpochMs", goal.createdAt)
                        put("timeZoneId", goal.timeZoneId)
                    })
                }
                put("hydrationGoals", hgArr)

                // Hydration Entries
                val hydrationEntries = database.hydrationEntryDao().getAllEntries()
                val heArr = JSONArray()
                hydrationEntries.forEach { entry ->
                    heArr.put(JSONObject().apply {
                        put("id", entry.id)
                        put("amountMl", entry.amountMl)
                        put("consumedAtEpochMs", entry.consumedAt)
                        put("consumptionDate", entry.consumptionDate)
                        put("createdAtEpochMs", entry.createdAt)
                        put("timeZoneId", entry.timeZoneId)
                    })
                }
                put("hydrationEntries", heArr)

                // Body Weight Entries
                val weightEntries = database.bodyWeightEntryDao().getAllEntries()
                val bwArr = JSONArray()
                weightEntries.forEach { entry ->
                    bwArr.put(JSONObject().apply {
                        put("id", entry.id)
                        put("weightGrams", entry.weightGrams)
                        put("measuredAtEpochMs", entry.measuredAt)
                        put("measurementDate", entry.measurementDate)
                        put("createdAtEpochMs", entry.createdAt)
                        put("note", entry.note)
                        put("timeZoneId", entry.timeZoneId)
                    })
                }
                put("bodyWeightEntries", bwArr)
            })

            // Training
            put("training", JSONObject().apply {
                // Workout Sessions
                val sessionsWithEx = database.workoutSessionDao().getCompletedSessionsWithExercises()
                val wsArr = JSONArray()
                for (sWithEx in sessionsWithEx) {
                    val sObj = JSONObject().apply {
                        put("id", sWithEx.session.id)
                        put("title", sWithEx.session.title)
                        put("status", sWithEx.session.status)
                        put("startTimeEpochMs", sWithEx.session.startTimeEpochMs)
                        put("endTimeEpochMs", sWithEx.session.endTimeEpochMs)
                        put("elapsedSeconds", sWithEx.session.elapsedSeconds)
                        put("localDate", sWithEx.session.localDate)
                        put("timeZoneId", sWithEx.session.timeZoneId)
                        put("notes", sWithEx.session.notes)

                        val exArr = JSONArray()
                        for (ex in sWithEx.exercises) {
                            val exObj = JSONObject().apply {
                                put("id", ex.exercise.id)
                                put("exerciseCatalogId", ex.exercise.exerciseCatalogId)
                                put("exerciseNameSnapshot", ex.exercise.exerciseNameSnapshot)
                                put("displayOrder", ex.exercise.displayOrder)
                                put("measurementType", ex.exercise.measurementType)
                                put("notes", ex.exercise.notes)

                                val setsArr = JSONArray()
                                for (set in ex.sets) {
                                    setsArr.put(JSONObject().apply {
                                        put("id", set.id)
                                        put("setNumber", set.setNumber)
                                        put("setCategory", set.setCategory)
                                        put("weightGrams", set.weightGrams)
                                        put("reps", set.reps)
                                        put("durationSeconds", set.durationSeconds)
                                        put("distanceMeters", set.distanceMeters)
                                        put("isCompleted", set.isCompleted)
                                        put("completedAtEpochMs", set.completedAtEpochMs)
                                    })
                                }
                                put("sets", setsArr)
                            }
                            exArr.put(exObj)
                        }
                        put("exercises", exArr)
                    }
                    wsArr.put(sObj)
                }
                put("workoutSessions", wsArr)

                // Custom Routines
                val routines = database.workoutRoutineDao().getCustomRoutines()
                val rArr = JSONArray()
                for (routine in routines) {
                    val rObj = JSONObject().apply {
                        put("id", routine.id)
                        put("name", routine.name)
                        put("description", routine.description)
                        put("targetMuscles", routine.targetMuscles)
                        put("equipment", routine.equipment)
                        put("difficulty", routine.difficulty)
                        put("estimatedMinutes", routine.estimatedMinutes)

                        val exList = database.workoutRoutineDao().getRoutineExercises(routine.id)
                        val exArr = JSONArray()
                        for (ex in exList) {
                            val exObj = JSONObject().apply {
                                put("id", ex.id)
                                put("exerciseCatalogId", ex.exerciseCatalogId)
                                put("exerciseName", ex.exerciseName)
                                put("displayOrder", ex.displayOrder)
                                put("targetSets", ex.targetSets)
                                put("targetRepsOrDuration", ex.targetRepsOrDuration)
                                put("restSeconds", ex.restSeconds)

                                val sets = database.workoutRoutineDao().getRoutineSetsForExercise(ex.id)
                                val setsArr = JSONArray()
                                for (set in sets) {
                                    setsArr.put(JSONObject().apply {
                                        put("id", set.id)
                                        put("setNumber", set.setNumber)
                                        put("targetWeightGrams", set.targetWeightGrams)
                                        put("targetReps", set.targetReps)
                                        put("targetDurationSeconds", set.targetDurationSeconds)
                                    })
                                }
                                put("sets", setsArr)
                            }
                            exArr.put(exObj)
                        }
                        put("exercises", exArr)
                    }
                    rArr.put(rObj)
                }
                put("customRoutines", rArr)
            })
        }

        lease?.requireActive()
        root.toString(2)
    }

    suspend fun exportToFile(): File = accountIO {
        lease?.requireActive()
        val json = generateExportJson()
        val folder = lease?.let { "${SprintDatabase.hashAccountId(it.userId)}_${it.generation}" } ?: "unscoped"
        ExportArtifacts.prune(context)
        ExportArtifacts.publish(
            directory = File(context.cacheDir, "exports/$folder"),
            write = { partial ->
                lease?.requireActive()
                partial.writeText(json)
                lease?.requireActive()
            },
            beforeReturn = {
                ExportArtifacts.schedule(context)
                lease?.requireActive()
            }
        )
    }
}
