package com.sprint.health.data.health

import kotlinx.coroutines.flow.StateFlow
import java.time.LocalDate

/** The one source currently permitted to populate activity surfaces. */
interface StepHistoryRepository {
    val history: StateFlow<StepHistory>
    fun resume()
    fun pause()
    fun permissionResult(granted: Boolean)
    fun selectHistory(date: LocalDate?, week: LocalDate?)
    fun refresh()
    fun refreshToday()
}
