package com.sprint.health.data.health

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.time.LocalDate

/** Never sums sources. A mode switch replaces the entire visible history snapshot. */
class StepSourceCoordinator(
    val connected: HealthConnectStepsRepository,
    val phone: LocalRecordingRepository,
    private val preferences: StepSourcePreferenceStore,
    scope: CoroutineScope
) : StepHistoryRepository {
    private val mutableMode = MutableStateFlow(preferences.mode)
    val mode = mutableMode.asStateFlow()
    private val mutableHistory = MutableStateFlow(source().history.value)
    override val history = mutableHistory.asStateFlow()

    init {
        phone.onModeChanged {
            mutableMode.value = preferences.mode
            mutableHistory.value = source().history.value
        }
        scope.launch { connected.history.collect { if (mode.value == StepSourceMode.Connected) mutableHistory.value = it } }
        scope.launch { phone.history.collect { if (mode.value == StepSourceMode.Phone) mutableHistory.value = it } }
    }

    private fun source(): StepHistoryRepository = if (mode.value == StepSourceMode.Phone) phone else connected

    fun chooseConnected(stopRecording: Boolean = false) {
        if (mode.value == StepSourceMode.Connected) return
        if (stopRecording && preferences.enabled) phone.stop { stopped -> if (stopped) selectConnected() }
        else selectConnected()
    }

    fun choosePhone() {
        if (mode.value == StepSourceMode.Phone) return
        if (!preferences.select(StepSourceMode.Phone)) return
        mutableMode.value = StepSourceMode.Phone
        mutableHistory.value = phone.history.value
    }

    private fun selectConnected() {
        if (!preferences.select(StepSourceMode.Connected)) return
        mutableMode.value = StepSourceMode.Connected
        mutableHistory.value = connected.history.value
    }

    override fun resume() { connected.resume(); phone.resume() }
    override fun pause() { connected.pause(); phone.pause(); mutableHistory.value = source().history.value }
    override fun permissionResult(granted: Boolean) { connected.permissionResult(granted) }
    fun recordingPermissionResult(granted: Boolean) { phone.permissionResult(granted) }
    override fun selectHistory(date: LocalDate?, week: LocalDate?) {
        connected.selectHistory(date, week)
        phone.selectHistory(date, week)
    }
    override fun refresh() { connected.refresh(); phone.refresh() }
    override fun refreshToday() { connected.refreshToday(); phone.refreshToday() }
}
