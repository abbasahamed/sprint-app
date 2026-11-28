package com.sprint.health.data.sync

import com.sprint.health.data.local.entity.*
import com.sprint.health.data.local.relation.RoutineWithExercises
import com.sprint.health.data.local.relation.WorkoutSessionWithExercises
import org.json.JSONArray
import org.json.JSONObject
import java.time.Instant
import java.time.format.DateTimeFormatter

object SyncMappers {

    private val isoFormatter = DateTimeFormatter.ISO_INSTANT

    fun formatEpochToIso(epochMs: Long): String {
        return isoFormatter.format(Instant.ofEpochMilli(epochMs))
    }

    /** Server timestamp in epoch ms. Fails on malformed input; never substitutes the current time. */
    fun parseIsoToEpoch(isoStr: String): Long = ServerTimestamps.parse(isoStr, "timestamp").toEpochMilli()

    // Step Goal
    fun stepGoalToJson(entity: StepGoalEntity, userId: String, isDeleted: Boolean = false): JSONObject {
        return JSONObject().apply {
            put("id", entity.id)
            put("user_id", userId)
            put("target_steps", entity.targetSteps)
            put("effective_date", entity.effectiveDate)
            put("time_zone_id", entity.timeZoneId)
            put("created_at", formatEpochToIso(entity.createdAt))
            put("updated_at", formatEpochToIso(entity.createdAt))
            if (isDeleted) put("deleted_at", formatEpochToIso(System.currentTimeMillis()))
        }
    }

    fun jsonToStepGoal(obj: JSONObject): StepGoalEntity {
        val createdAt = ServerTimestamps.requiredEpochMillis(obj, "created_at")

        return StepGoalEntity(
            id = obj.getString("id"),
            targetSteps = obj.getLong("target_steps"),
            effectiveDate = obj.getString("effective_date"),
            createdAt = createdAt,
            timeZoneId = obj.optString("time_zone_id", "UTC")
        )
    }

    // Hydration Goal
    fun hydrationGoalToJson(entity: HydrationGoalEntity, userId: String, isDeleted: Boolean = false): JSONObject {
        return JSONObject().apply {
            put("id", entity.id)
            put("user_id", userId)
            put("target_ml", entity.targetMl)
            put("effective_date", entity.effectiveDate)
            put("time_zone_id", entity.timeZoneId)
            put("created_at", formatEpochToIso(entity.createdAt))
            put("updated_at", formatEpochToIso(entity.createdAt))
            if (isDeleted) put("deleted_at", formatEpochToIso(System.currentTimeMillis()))
        }
    }

    fun jsonToHydrationGoal(obj: JSONObject): HydrationGoalEntity {
        val createdAt = ServerTimestamps.requiredEpochMillis(obj, "created_at")

        return HydrationGoalEntity(
            id = obj.getString("id"),
            targetMl = obj.getInt("target_ml"),
            effectiveDate = obj.getString("effective_date"),
            createdAt = createdAt,
            timeZoneId = obj.optString("time_zone_id", "UTC")
        )
    }

    // Hydration Entry
    fun hydrationEntryToJson(entity: HydrationEntryEntity, userId: String, isDeleted: Boolean = false): JSONObject {
        return JSONObject().apply {
            put("id", entity.id)
            put("user_id", userId)
            put("volume_ml", entity.amountMl)
            put("local_date", entity.consumptionDate)
            put("timestamp_epoch_ms", entity.consumedAt)
            put("time_zone_id", entity.timeZoneId)
            put("created_at", formatEpochToIso(entity.createdAt))
            put("updated_at", formatEpochToIso(entity.createdAt))
            if (isDeleted) put("deleted_at", formatEpochToIso(System.currentTimeMillis()))
        }
    }

    fun jsonToHydrationEntry(obj: JSONObject): HydrationEntryEntity {
        val createdAt = ServerTimestamps.requiredEpochMillis(obj, "created_at")

        return HydrationEntryEntity(
            id = obj.getString("id"),
            amountMl = obj.getInt("volume_ml"),
            consumedAt = obj.getLong("timestamp_epoch_ms"),
            createdAt = createdAt,
            consumptionDate = obj.getString("local_date"),
            timeZoneId = obj.optString("time_zone_id", "UTC")
        )
    }

    // Body Weight Entry
    fun bodyWeightEntryToJson(entity: BodyWeightEntryEntity, userId: String, isDeleted: Boolean = false): JSONObject {
        return JSONObject().apply {
            put("id", entity.id)
            put("user_id", userId)
            put("weight_grams", entity.weightGrams)
            put("local_date", entity.measurementDate)
            put("timestamp_epoch_ms", entity.measuredAt)
            if (entity.note != null) put("note", entity.note)
            put("time_zone_id", entity.timeZoneId)
            put("created_at", formatEpochToIso(entity.createdAt))
            put("updated_at", formatEpochToIso(System.currentTimeMillis()))
            if (isDeleted) put("deleted_at", formatEpochToIso(System.currentTimeMillis()))
        }
    }

    fun jsonToBodyWeightEntry(obj: JSONObject): BodyWeightEntryEntity {
        val createdAt = ServerTimestamps.requiredEpochMillis(obj, "created_at")

        return BodyWeightEntryEntity(
            id = obj.getString("id"),
            weightGrams = obj.getInt("weight_grams"),
            measuredAt = obj.getLong("timestamp_epoch_ms"),
            measurementDate = obj.getString("local_date"),
            createdAt = createdAt,
            note = obj.optString("note").takeIf { it.isNotBlank() },
            timeZoneId = obj.optString("time_zone_id", "UTC")
        )
    }

    // Workout Routine
    fun workoutRoutineToJson(entity: WorkoutRoutineEntity, userId: String, isDeleted: Boolean = false): JSONObject {
        return JSONObject().apply {
            put("id", entity.id)
            put("user_id", userId)
            put("name", entity.name)
            put("description", entity.description)
            put("target_muscles", entity.targetMuscles)
            put("equipment", entity.equipment)
            put("difficulty", entity.difficulty)
            put("estimated_minutes", entity.estimatedMinutes)
            put("is_custom", entity.isCustom)
            put("created_at", formatEpochToIso(entity.createdAtEpochMs))
            put("updated_at", formatEpochToIso(entity.updatedAtEpochMs))
            if (isDeleted) put("deleted_at", formatEpochToIso(System.currentTimeMillis()))
        }
    }

    fun routineExerciseToJson(entity: RoutineExerciseEntity, userId: String): JSONObject {
        return JSONObject().apply {
            put("id", entity.id)
            put("routine_id", entity.routineId)
            put("user_id", userId)
            put("exercise_catalog_id", entity.exerciseCatalogId)
            put("exercise_name", entity.exerciseName)
            put("display_order", entity.displayOrder)
            put("target_sets", entity.targetSets)
            put("target_reps_or_duration", entity.targetRepsOrDuration)
            put("rest_seconds", entity.restSeconds)
        }
    }

    fun routineSetToJson(entity: RoutineSetEntity, userId: String): JSONObject {
        return JSONObject().apply {
            put("id", entity.id)
            put("routine_exercise_id", entity.routineExerciseId)
            put("user_id", userId)
            put("set_number", entity.setNumber)
            if (entity.targetWeightGrams != null) put("target_weight_grams", entity.targetWeightGrams)
            if (entity.targetReps != null) put("target_reps", entity.targetReps)
            if (entity.targetDurationSeconds != null) put("target_duration_seconds", entity.targetDurationSeconds)
        }
    }

    // Workout Session
    fun workoutSessionToJson(entity: WorkoutSessionEntity, userId: String, isDeleted: Boolean = false): JSONObject {
        return JSONObject().apply {
            put("id", entity.id)
            put("user_id", userId)
            put("title", entity.title)
            put("status", entity.status)
            put("start_time_epoch_ms", entity.startTimeEpochMs)
            if (entity.endTimeEpochMs != null) put("end_time_epoch_ms", entity.endTimeEpochMs)
            put("elapsed_seconds", entity.elapsedSeconds)
            put("local_date", entity.localDate)
            put("time_zone_id", entity.timeZoneId)
            if (entity.notes != null) put("notes", entity.notes)
            if (entity.routineId != null) put("routine_id", entity.routineId)
            put("created_at", formatEpochToIso(entity.createdAtEpochMs))
            put("updated_at", formatEpochToIso(entity.updatedAtEpochMs))
            if (isDeleted) put("deleted_at", formatEpochToIso(System.currentTimeMillis()))
        }
    }

    fun workoutExerciseToJson(entity: WorkoutExerciseEntity, userId: String): JSONObject {
        return JSONObject().apply {
            put("id", entity.id)
            put("session_id", entity.sessionId)
            put("user_id", userId)
            put("exercise_catalog_id", entity.exerciseCatalogId)
            put("exercise_name", entity.exerciseNameSnapshot)
            put("display_order", entity.displayOrder)
            put("measurement_type", entity.measurementType)
            if (entity.notes != null) put("notes", entity.notes)
        }
    }

    fun workoutSetToJson(entity: WorkoutSetEntity, userId: String): JSONObject {
        return JSONObject().apply {
            put("id", entity.id)
            put("exercise_id", entity.exerciseId)
            put("user_id", userId)
            put("set_number", entity.setNumber)
            put("set_category", entity.setCategory)
            if (entity.weightGrams != null) put("weight_grams", entity.weightGrams)
            if (entity.reps != null) put("reps", entity.reps)
            if (entity.durationSeconds != null) put("duration_seconds", entity.durationSeconds)
            if (entity.distanceMeters != null) put("distance_meters", entity.distanceMeters)
            put("is_completed", entity.isCompleted)
            if (entity.completedAtEpochMs != null) put("completed_at_epoch_ms", entity.completedAtEpochMs)
            put("rpe", entity.rpe ?: JSONObject.NULL)
        }
    }
    fun jsonToWorkoutSession(row: JSONObject): WorkoutSessionEntity {
        if (row.getString("status") != "COMPLETED") throw MalformedServerRecordException("workout status")
        return WorkoutSessionEntity(row.getString("id"),row.getString("title"),"COMPLETED",
            row.getLong("start_time_epoch_ms"),if (row.isNull("end_time_epoch_ms")) null else row.getLong("end_time_epoch_ms"),
            row.getLong("elapsed_seconds"),null,row.getString("local_date"),row.getString("time_zone_id"),
            if (row.isNull("notes")) null else row.getString("notes"),if (row.isNull("routine_id")) null else row.getString("routine_id"),
            ServerTimestamps.requiredEpochMillis(row,"created_at"),ServerTimestamps.requiredEpochMillis(row,"updated_at"))
    }
    fun jsonToWorkoutRoutine(row: JSONObject) = WorkoutRoutineEntity(row.getString("id"),row.getString("name"),
        row.getString("description"),row.getString("target_muscles"),row.getString("equipment"),row.getString("difficulty"),
        row.getInt("estimated_minutes"),row.getBoolean("is_custom"),ServerTimestamps.requiredEpochMillis(row,"created_at"),
        ServerTimestamps.requiredEpochMillis(row,"updated_at"))

}
