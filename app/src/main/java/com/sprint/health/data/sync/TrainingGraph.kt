package com.sprint.health.data.sync

import androidx.room.withTransaction
import com.sprint.health.data.local.SprintDatabase
import com.sprint.health.data.local.entity.*
import com.sprint.health.data.local.relation.*
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

/** Versioned, immutable outbox snapshot. No provider data or transient workout state. */
object TrainingGraph {
    const val VERSION = 1
    fun isTraining(type: String) = type == SyncEntityType.WORKOUT_SESSION || type == SyncEntityType.WORKOUT_ROUTINE
    private fun array(rows: List<JSONObject>) = JSONArray().also { a -> rows.forEach(a::put) }
    fun workout(graph: WorkoutSessionWithExercises, owner: String): JSONObject {
        require(graph.session.status == "COMPLETED")
        return SyncMappers.workoutSessionToJson(graph.session, owner).apply {
            put("graph_version", if(graph.exercises.flatMap { it.sets }.none { it.isCompleted }) 0 else VERSION)
            put("exercises", array(graph.exercises.sortedBy { it.exercise.displayOrder }.map { SyncMappers.workoutExerciseToJson(it.exercise, owner) }))
            put("sets", array(graph.exercises.flatMap { it.sets }.sortedWith(compareBy({ it.exerciseId }, { it.setNumber })).map { SyncMappers.workoutSetToJson(it, owner) }))
        }
    }
    fun routine(graph: RoutineWithExercises, owner: String): JSONObject {
        require(graph.routine.isCustom)
        return SyncMappers.workoutRoutineToJson(graph.routine, owner).apply {
            put("graph_version", VERSION)
            put("exercises", array(graph.exercises.sortedBy { it.exercise.displayOrder }.map { SyncMappers.routineExerciseToJson(it.exercise, owner) }))
            put("sets", array(graph.exercises.flatMap { it.sets }.sortedWith(compareBy({ it.routineExerciseId }, { it.setNumber })).map { SyncMappers.routineSetToJson(it, owner) }))
        }
    }
    /** All nested owners are bound to the captured account, never to the next login. */
    fun owned(payload: JSONObject, owner: String): JSONObject = JSONObject(payload.toString()).apply {
        fun bind(row: JSONObject) {
            require(row.optString("user_id").let { it.isBlank() || it == owner }) { "Graph owner mismatch" }
            row.put("user_id", owner)
        }
        bind(this)
        for (name in listOf("exercises", "sets")) optJSONArray(name)?.let { rows ->
            for (i in 0 until rows.length()) bind(rows.getJSONObject(i))
        }
    }
    private fun JSONObject.intOrNull(name: String): Int? = if (!has(name) || isNull(name)) null else getLong(name).also {
        require(it in 0..Int.MAX_VALUE.toLong()) { "Invalid training value" }
    }.toInt()
    private fun JSONObject.longOrNull(name: String) = if (!has(name) || isNull(name)) null else getLong(name)
    private fun JSONObject.textOrNull(name: String) = if (!has(name) || isNull(name)) null else getString(name)
    fun exercise(row: JSONObject) = WorkoutExerciseEntity(row.getString("id"), row.getString("session_id"),
        row.getString("exercise_catalog_id"), row.getString("exercise_name"), row.getInt("display_order"),
        row.getString("measurement_type"), row.textOrNull("notes"))
    fun set(row: JSONObject) = WorkoutSetEntity(row.getString("id"), row.getString("exercise_id"), row.getInt("set_number"),
        row.getString("set_category"), row.intOrNull("weight_grams"), row.intOrNull("reps"), row.intOrNull("duration_seconds"),
        row.intOrNull("distance_meters"), row.getBoolean("is_completed"), row.longOrNull("completed_at_epoch_ms"),
        if (row.isNull("rpe")) null else row.getDouble("rpe").also { require(it.isFinite() && it >= 0 && it <= 10) })
    fun routineExercise(row: JSONObject) = RoutineExerciseEntity(row.getString("id"), row.getString("routine_id"),
        row.getString("exercise_catalog_id"), row.getString("exercise_name"), row.getInt("display_order"),
        row.getInt("target_sets"), row.getString("target_reps_or_duration"), row.getInt("rest_seconds"))
    fun routineSet(row: JSONObject) = RoutineSetEntity(row.getString("id"), row.getString("routine_exercise_id"), row.getInt("set_number"),
        row.intOrNull("target_weight_grams"), row.intOrNull("target_reps"), row.intOrNull("target_duration_seconds"))

    fun validate(type: String, row: JSONObject, owner: String) {
        require(row.getInt("graph_version") == VERSION) { "Unsupported training graph" }
        require(row.getString("user_id") == owner)
        if (type == SyncEntityType.WORKOUT_SESSION) {
            require(row.getString("status") == "COMPLETED")
            require(SyncMappers.jsonToWorkoutSession(row).elapsedSeconds >= 0)
        } else {
            require(row.getBoolean("is_custom"))
            SyncMappers.jsonToWorkoutRoutine(row)
        }
        val exs = row.getJSONArray("exercises"); val sets = row.getJSONArray("sets")
        val ids = mutableSetOf<String>(); val orders = mutableSetOf<Int>()
        for (i in 0 until exs.length()) {
            val ex=exs.getJSONObject(i)
            require(ex.getString("user_id") == owner)
            require(ex.getString(if (type == SyncEntityType.WORKOUT_SESSION) "session_id" else "routine_id") == row.getString("id"))
            require(ex.getString("id").isNotBlank() && ids.add(ex.getString("id")))
            require(ex.getInt("display_order") >= 0 && orders.add(ex.getInt("display_order")))
            if (type == SyncEntityType.WORKOUT_SESSION) exercise(ex) else routineExercise(ex)
        }
        val setIds = mutableSetOf<String>(); val positions = mutableSetOf<Pair<String, Int>>()
        for (i in 0 until sets.length()) {
            val set=sets.getJSONObject(i); val parent=set.getString(if (type == SyncEntityType.WORKOUT_SESSION) "exercise_id" else "routine_exercise_id")
            require(set.getString("user_id") == owner && parent in ids)
            require(set.getString("id").isNotBlank() && setIds.add(set.getString("id")))
            require(set.getInt("set_number") > 0 && positions.add(parent to set.getInt("set_number")))
            if (type == SyncEntityType.WORKOUT_SESSION) TrainingGraph.set(set) else routineSet(set)
        }
        if (type == SyncEntityType.WORKOUT_SESSION) require((0 until sets.length()).any { sets.getJSONObject(it).getBoolean("is_completed") }) { "Completed workout details missing" }
    }

    /** Caller already holds the mutation/replay transaction. Also safe as a standalone entry point. */
    suspend fun enqueue(db: SprintDatabase, type: String, id: String, owner: String = "") = db.withTransaction {
        val payload = if (type == SyncEntityType.WORKOUT_SESSION) {
            val graph=db.workoutSessionDao().getSessionWithExercises(id) ?: return@withTransaction
            if (graph.session.status != "COMPLETED") return@withTransaction
            workout(graph, owner)
        } else {
            val graph=db.workoutRoutineDao().getRoutineWithExercises(id) ?: return@withTransaction
            if (!graph.routine.isCustom) return@withTransaction
            routine(graph, owner)
        }
        if(payload.optInt("graph_version",0)>0) validate(type,payload,owner)
        db.syncOutboxDao().insert(SyncOutboxEntity(UUID.randomUUID().toString(), type, id, SyncMutationType.UPSERT,
            payload.toString(), System.currentTimeMillis()))
    }

    /** Replace complete graphs only. Metadata-only roots are handled separately and never erase children. */
    suspend fun apply(db: SprintDatabase, type: String, row: JSONObject, owner: String) {
        validate(type, row, owner)
        val id=row.getString("id")
        val incomingExercises=row.getJSONArray("exercises"); val incomingSets=row.getJSONArray("sets")
        for(i in 0 until incomingExercises.length()) {
            val ex=incomingExercises.getJSONObject(i)
            val oldParent=if(type==SyncEntityType.WORKOUT_SESSION) db.workoutExerciseDao().getExerciseById(ex.getString("id"))?.sessionId
                else db.workoutRoutineDao().getRoutineExerciseById(ex.getString("id"))?.routineId
            require(oldParent==null || oldParent==id) { "Remote child identity collision" }
        }
        for(i in 0 until incomingSets.length()) {
            val set=incomingSets.getJSONObject(i)
            val parent=set.getString(if(type==SyncEntityType.WORKOUT_SESSION) "exercise_id" else "routine_exercise_id")
            val oldParent=if(type==SyncEntityType.WORKOUT_SESSION) db.workoutSetDao().getSetById(set.getString("id"))?.exerciseId
                else db.workoutRoutineDao().getRoutineSetById(set.getString("id"))?.routineExerciseId
            require(oldParent==null || oldParent==parent) { "Remote set identity collision" }
        }
        if (type == SyncEntityType.WORKOUT_SESSION) {
            val existing=db.workoutSessionDao().getSessionById(id)
            if (existing != null && existing.status != "COMPLETED") return
            if (existing == null) db.workoutSessionDao().insertSession(SyncMappers.jsonToWorkoutSession(row))
            else db.workoutSessionDao().updateSession(SyncMappers.jsonToWorkoutSession(row))
            db.workoutExerciseDao().deleteExercisesForSession(id)
            val exs=row.getJSONArray("exercises"); val sets=row.getJSONArray("sets")
            for (i in 0 until exs.length()) db.workoutExerciseDao().insertExercise(exercise(exs.getJSONObject(i)))
            for (i in 0 until sets.length()) db.workoutSetDao().insertSet(set(sets.getJSONObject(i)))
        } else {
            if (db.workoutRoutineDao().getRoutineById(id) == null) db.workoutRoutineDao().insertRoutine(SyncMappers.jsonToWorkoutRoutine(row))
            else db.workoutRoutineDao().updateRoutine(SyncMappers.jsonToWorkoutRoutine(row))
            db.workoutRoutineDao().deleteRoutineExercises(id)
            val exs=row.getJSONArray("exercises"); val sets=row.getJSONArray("sets")
            db.workoutRoutineDao().insertRoutineExercises((0 until exs.length()).map { routineExercise(exs.getJSONObject(it)) })
            db.workoutRoutineDao().insertRoutineSets((0 until sets.length()).map { routineSet(sets.getJSONObject(it)) })
        }
    }
}
