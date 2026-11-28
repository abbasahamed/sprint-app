package com.sprint.health.data.workout

import kotlinx.coroutines.flow.Flow

interface RoutineRepository {
    fun getCustomRoutines(): Flow<List<CustomWorkoutRoutine>>
    fun getCustomRoutineById(id: String): Flow<CustomWorkoutRoutine?>
    suspend fun getCustomRoutineSnapshot(id: String): CustomWorkoutRoutine?
    suspend fun saveCustomRoutine(routine: CustomWorkoutRoutine): String
    suspend fun deleteCustomRoutine(id: String)
}
