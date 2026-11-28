package com.sprint.health

import com.sprint.health.data.local.entity.*
import com.sprint.health.data.local.relation.*
import com.sprint.health.data.sync.*
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

class TrainingGraphTest {
    private val owner="account-a"
    private val root=WorkoutSessionEntity("opaque/session", "Historical", "COMPLETED", 1000, 2000, 42, null,
        "2026-11-16", "Asia/Kolkata", "notes", "deleted-template", 1000, 2000)
    private val ex=WorkoutExerciseEntity("opaque/ex",root.id,"old-catalog-id","Historical name",2,"WEIGHT_AND_REPS","exercise notes")
    private val set=WorkoutSetEntity("opaque/set",ex.id,3,"DROPSET",74551,7,12,37,true,1900,7.5)
    private val routine=WorkoutRoutineEntity("opaque/routine","Custom","description","Legs","Dumbbell","Intermediate",42,true,1000,2000)
    private val re=RoutineExerciseEntity("opaque/re",routine.id,"squat","Squat",1,2,"8–12 reps",73)
    private val rs=RoutineSetEntity("opaque/rs",re.id,2,74551,7,12)
    private fun workout()=TrainingGraph.workout(WorkoutSessionWithExercises(root,listOf(WorkoutExerciseWithSets(ex,listOf(set)))),owner)
    private fun routine()=TrainingGraph.routine(RoutineWithExercises(routine,listOf(RoutineExerciseWithSets(re,listOf(rs)))),owner)
    private fun rejected(type: String=SyncEntityType.WORKOUT_SESSION, edit:(JSONObject)->Unit) {
        val graph=if(type==SyncEntityType.WORKOUT_SESSION) workout() else routine();edit(graph)
        assertTrue(runCatching { TrainingGraph.validate(type,graph,owner) }.isFailure)
    }
    @Test fun workoutRootRoundTrip() { assertEquals(root,SyncMappers.jsonToWorkoutSession(workout())) }
    @Test fun durationLongIsNotNarrowedToInt() {
        val value=root.copy(elapsedSeconds=3_000_000_000L)
        assertEquals(value,SyncMappers.jsonToWorkoutSession(TrainingGraph.workout(WorkoutSessionWithExercises(value,listOf(WorkoutExerciseWithSets(ex,listOf(set)))),owner)))
    }
    @Test fun workoutExerciseRoundTrip() { assertEquals(ex,TrainingGraph.exercise(workout().getJSONArray("exercises").getJSONObject(0))) }
    @Test fun workoutSetRoundTripIncludingRpe() { assertEquals(set,TrainingGraph.set(workout().getJSONArray("sets").getJSONObject(0))) }
    @Test fun routineRootRoundTrip() { assertEquals(routine,SyncMappers.jsonToWorkoutRoutine(routine())) }
    @Test fun routineExerciseRoundTripRestAndTargets() { assertEquals(re,TrainingGraph.routineExercise(routine().getJSONArray("exercises").getJSONObject(0))) }
    @Test fun plannedSetRoundTripCanonicalWeight() { assertEquals(rs,TrainingGraph.routineSet(routine().getJSONArray("sets").getJSONObject(0))) }
    @Test fun nullMeasurementsRemainNull() {
        val value=set.copy(weightGrams=null,reps=null,durationSeconds=null,distanceMeters=null,rpe=null,completedAtEpochMs=null)
        assertEquals(value,TrainingGraph.set(SyncMappers.workoutSetToJson(value,owner)))
    }
    @Test fun zeroWeightAndRepsArePreserved() {
        val value=set.copy(weightGrams=0,reps=0)
        assertEquals(value,TrainingGraph.set(SyncMappers.workoutSetToJson(value,owner)))
    }
    @Test fun repeatedRoundTripsNeverConvertGrams() {
        var value=set
        repeat(30) { value=TrainingGraph.set(SyncMappers.workoutSetToJson(value,owner)) }
        assertEquals(set,value)
    }
    @Test fun snapshotOrdersExercisesAndSets() {
        val second=ex.copy(id="second",displayOrder=0)
        val graph=TrainingGraph.workout(WorkoutSessionWithExercises(root,listOf(
            WorkoutExerciseWithSets(ex,listOf(set.copy(setNumber=2),set.copy(id="first-set",setNumber=1))),
            WorkoutExerciseWithSets(second,emptyList()))),owner)
        assertEquals("second",graph.getJSONArray("exercises").getJSONObject(0).getString("id"))
        assertEquals(1,graph.getJSONArray("sets").getJSONObject(0).getInt("set_number"))
    }
    @Test fun opaqueStableIdsSurviveRetry() { assertEquals(workout().toString(),workout().toString()) }
    @Test fun activeWorkoutRejected() { assertTrue(runCatching { TrainingGraph.workout(WorkoutSessionWithExercises(root.copy(status="ACTIVE"),emptyList()),owner) }.isFailure) }
    @Test fun metadataOnlyWorkoutNotDeclaredComplete() { assertEquals(0,TrainingGraph.workout(WorkoutSessionWithExercises(root,emptyList()),owner).getInt("graph_version")) }
    @Test fun intentionallyEmptyCustomRoutineIsComplete() { TrainingGraph.validate(SyncEntityType.WORKOUT_ROUTINE,TrainingGraph.routine(RoutineWithExercises(routine,emptyList()),owner),owner) }
    @Test fun newerUnsupportedGraphRejected()=rejected { it.put("graph_version",2) }
    @Test fun crossOwnerRootRejected()=rejected { it.put("user_id","b") }
    @Test fun crossOwnerChildRejected()=rejected { it.getJSONArray("exercises").getJSONObject(0).put("user_id","b") }
    @Test fun crossOwnerDescendantRejected()=rejected { it.getJSONArray("sets").getJSONObject(0).put("user_id","b") }
    @Test fun wrongExerciseParentRejected()=rejected { it.getJSONArray("exercises").getJSONObject(0).put("session_id","other") }
    @Test fun missingSetParentRejected()=rejected { it.getJSONArray("sets").getJSONObject(0).put("exercise_id","other") }
    @Test fun duplicateExerciseIdentityRejected()=rejected { it.getJSONArray("exercises").put(it.getJSONArray("exercises").getJSONObject(0)) }
    @Test fun duplicateSetIdentityRejected()=rejected { it.getJSONArray("sets").put(it.getJSONArray("sets").getJSONObject(0)) }
    @Test fun completedGraphRequiresExecutedSet()=rejected { it.getJSONArray("sets").getJSONObject(0).put("is_completed",false) }
    @Test fun negativeWeightRejected()=rejected { it.getJSONArray("sets").getJSONObject(0).put("weight_grams",-1) }
    @Test fun overflowingWeightRejected()=rejected { it.getJSONArray("sets").getJSONObject(0).put("weight_grams",Long.MAX_VALUE) }
    @Test fun negativeRepsRejected()=rejected { it.getJSONArray("sets").getJSONObject(0).put("reps",-1) }
    @Test fun zeroSetNumberRejected()=rejected { it.getJSONArray("sets").getJSONObject(0).put("set_number",0) }
    @Test fun invalidRpeRejected()=rejected { it.getJSONArray("sets").getJSONObject(0).put("rpe",10.1) }
    @Test fun routineCrossParentRejected()=rejected(SyncEntityType.WORKOUT_ROUTINE) { it.getJSONArray("sets").getJSONObject(0).put("routine_exercise_id","wrong") }
    @Test fun blankOwnersBindOnlyToCapturedAccount() {
        val graph=workout();graph.put("user_id","")
        graph.getJSONArray("exercises").getJSONObject(0).put("user_id","")
        graph.getJSONArray("sets").getJSONObject(0).put("user_id","")
        TrainingGraph.validate(SyncEntityType.WORKOUT_SESSION,TrainingGraph.owned(graph,owner),owner)
        assertEquals("",graph.getString("user_id"))
    }
    @Test fun nestedConflictingOwnerNeverRebound() {
        val graph=workout();graph.getJSONArray("sets").getJSONObject(0).put("user_id","b")
        assertTrue(runCatching { TrainingGraph.owned(graph,owner) }.isFailure)
    }
}
