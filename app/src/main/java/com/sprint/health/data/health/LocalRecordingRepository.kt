package com.sprint.health.data.health

import android.content.Context
import com.sprint.health.data.local.dao.LocalStepDayDao
import com.sprint.health.data.local.entity.LocalStepDayEntity
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.Locale
import java.util.UUID

enum class RecordingStatus { Disabled, Checking, Starting, Active, Stopping, PermissionRequired, Unavailable, Failed }
enum class RecordingCoverage { CurrentPartial, StartedMidDay, CompleteWindow, RetentionLimited, Unknown }

data class LocalRecordingState(
    val status: RecordingStatus = RecordingStatus.Disabled,
    val capability: LocalCapability = LocalCapability.Error,
    val lastSuccessfulQuery: Instant? = null,
    val message: String? = null
)

/** A subscription is a provider operation, not a process-bound sensor listener. */
class LocalRecordingRepository(
    private val gateway: LocalRecordingGateway,
    private val dao: LocalStepDayDao,
    private val preferences: StepSourcePreferenceStore,
    private val scope: CoroutineScope,
    private val clock: Clock = Clock.systemUTC(),
    private val zoneId: () -> ZoneId = ZoneId::systemDefault,
    private val locale: () -> Locale = Locale::getDefault,
    private val scheduleHistory: (Boolean) -> Unit = {},
    private val authorizationEpoch: () -> Any? = { Unit }
) : StepHistoryRepository {
    private val mutex = Mutex()
    private val mutableHistory = MutableStateFlow(snapshot())
    override val history = mutableHistory.asStateFlow()
    private val mutableState = MutableStateFlow(LocalRecordingState())
    val state = mutableState.asStateFlow()
    private var active = false
    private var generation = 0L
    private var query: Job? = null
    private var selectedDate: LocalDate? = null
    private var selectedWeek: LocalDate? = null
    private var onModeChanged: (() -> Unit)? = null
    private val todayMutex = Mutex()

    fun onModeChanged(callback: () -> Unit) { onModeChanged = callback }

    private fun snapshot(): StepHistory {
        val zone = zoneId()
        return StepHistory(clock.instant().atZone(zone).toLocalDate(), zone, StepAccess.Checking)
    }

    override fun resume() {
        active = true
        refresh()
    }

    override fun pause() {
        active = false
        query?.cancel()
        generation++
        mutableHistory.value = snapshot()
    }

    override fun permissionResult(granted: Boolean) { refresh() }

    override fun selectHistory(date: LocalDate?, week: LocalDate?) {
        selectedDate = date
        selectedWeek = week
        refresh()
    }

    override fun refreshToday() {
        if (!active || !preferences.enabled) return
        val epoch=authorizationEpoch()
        scope.launch {
            if (!todayMutex.tryLock()) return@launch
            try {
                val capability = gateway.capability()
                if (capability != LocalCapability.Ready) {
                    if (capability == LocalCapability.PermissionRequired && preferences.enabled) {
                        preferences.deactivate()
                        scheduleHistory(false)
                        mutableState.value = mutableState.value.copy(
                            capability = capability,
                            status = RecordingStatus.PermissionRequired
                        )
                    }
                    return@launch
                }
                val started = preferences.startedAt ?: return@launch
                val session = preferences.sessionId ?: return@launch
                val base = snapshot()
                val today = base.today
                val now = clock.instant()
                val cutoff = recordingBoundaryStart(maxOf(started, now.minus(Duration.ofDays(10))))
                val fullStart = today.atStartOfDay(base.zone).toInstant()
                val begin = maxOf(fullStart, cutoff)
                val end = minOf(today.plusDays(1).atStartOfDay(base.zone).toInstant(), now)
                if (begin >= end) return@launch

                val count = gateway.aggregate(StepWindow(begin, end)) ?: return@launch
                val currentTodayReading = mutableHistory.value.days[today]
                val currentCount = (currentTodayReading as? StepMeasurement.Recorded)?.count

                val coverage = when {
                    begin > fullStart && cutoff > started -> RecordingCoverage.RetentionLimited
                    begin > fullStart -> RecordingCoverage.StartedMidDay
                    else -> RecordingCoverage.CurrentPartial
                }

                // Persist current session snapshot for today with updated query window and coverage metadata
                dao.reconcile(LocalStepDayEntity(
                    session, today.toString(), base.zone.id, count,
                    begin.toEpochMilli(), end.toEpochMilli(), now.toEpochMilli(), coverage.name
                ))

                // Reconcile all sessions for today (preserving any earlier same-day non-overlapping intervals)
                val todayCandidates = dao.daysForDates(listOf(today.toString()))
                val reconciled = reconcileDayCandidates(todayCandidates) ?: StepMeasurement.Recorded(
                    count = count,
                    source = StepSource.SprintPhone,
                    updatedAt = now,
                    coverageMayBeLimited = coverage != RecordingCoverage.CompleteWindow
                )

                if(epoch!=authorizationEpoch()) return@launch
                if (currentTodayReading != reconciled) {
                    val updatedDays = mutableHistory.value.days.toMutableMap()
                    updatedDays[today] = reconciled
                    mutableHistory.value = base.copy(
                        days = updatedDays,
                        access = StepAccess.Granted
                    )
                }

                mutableState.value = mutableState.value.copy(
                    status = RecordingStatus.Active,
                    lastSuccessfulQuery = now,
                    message = null
                )
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                mutableState.value = mutableState.value.copy(
                    message = "Could not refresh current steps."
                )
            } finally {
                todayMutex.unlock()
            }
        }
    }

    override fun refresh() {
        if (!active) return
        query?.cancel()
        val token = ++generation
        val epoch=authorizationEpoch()
        query = scope.launch {
            val base = snapshot()
            try {
            val capability = gateway.capability()
            if (capability == LocalCapability.PermissionRequired && preferences.enabled) {
                preferences.deactivate()
                scheduleHistory(false)
            }
            val enabled = preferences.enabled
            mutableState.value = mutableState.value.copy(
                capability = capability,
                status = when {
                    capability == LocalCapability.PermissionRequired -> RecordingStatus.PermissionRequired
                    capability != LocalCapability.Ready -> RecordingStatus.Unavailable
                    enabled -> RecordingStatus.Checking
                    else -> RecordingStatus.Disabled
                }
            )
            val dates = buildSet {
                add(base.today)
                addAll(ActivityDates.week(ActivityDates.weekStart(base.today, locale())))
                selectedDate?.let(::add)
                selectedWeek?.let { addAll(ActivityDates.week(it)) }
            }.filter { it <= base.today }
                val saved = dao.daysForDates(dates.map(LocalDate::toString))
                val readings = saved.groupBy { it.localDate }.mapNotNull { (date, candidates) ->
                    reconcileDayCandidates(candidates)?.let { LocalDate.parse(date) to it }
                }.toMap().toMutableMap<LocalDate, StepMeasurement>()
                // Never read the provider without current physical-activity authorization.
                if (enabled && capability == LocalCapability.Ready) {
                    val started = preferences.startedAt
                    val session = preferences.sessionId
                    if (started != null && session != null) {
                        val now = clock.instant()
                        val cutoff = recordingBoundaryStart(maxOf(started, now.minus(Duration.ofDays(10))))
                        val first = cutoff.atZone(base.zone).toLocalDate()
                        val recent = dates.filter { it >= first }.sorted()
                        for (day in recent) {
                            val fullStart = day.atStartOfDay(base.zone).toInstant()
                            val begin = maxOf(fullStart, cutoff)
                            val end = minOf(day.plusDays(1).atStartOfDay(base.zone).toInstant(), now)
                            if (begin >= end) continue
                            val count = gateway.aggregate(StepWindow(begin, end))
                            if (count != null) {
                                val coverage = when {
                                    begin > fullStart && cutoff > started -> RecordingCoverage.RetentionLimited
                                    begin > fullStart -> RecordingCoverage.StartedMidDay
                                    day == base.today -> RecordingCoverage.CurrentPartial
                                    else -> RecordingCoverage.CompleteWindow
                                }
                                dao.reconcile(LocalStepDayEntity(
                                    session, day.toString(), base.zone.id, count,
                                    begin.toEpochMilli(), end.toEpochMilli(), clock.instant().toEpochMilli(), coverage.name
                                ))
                            }
                        }
                        // A successful read confirms the active subscription even when it returned no points.
                        mutableState.value = mutableState.value.copy(status = RecordingStatus.Active,
                            lastSuccessfulQuery = clock.instant(), message = null)
                        val updated = dao.daysForDates(dates.map(LocalDate::toString))
                        readings.clear()
                        updated.groupBy { it.localDate }.forEach { (date, candidates) ->
                            reconcileDayCandidates(candidates)?.let {
                                readings[LocalDate.parse(date)] = it
                            }
                        }
                    }
                }
                dates.forEach { readings.putIfAbsent(it, StepMeasurement.Missing) }
                if (token == generation && epoch==authorizationEpoch()) mutableHistory.value = base.copy(
                    access = if (capability == LocalCapability.PermissionRequired && enabled) StepAccess.Revoked else StepAccess.Granted,
                    days = readings
                )
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                if (token == generation && epoch==authorizationEpoch()) {
                    mutableState.value = mutableState.value.copy(status = RecordingStatus.Failed, message = "Recorder query failed; saved history remains available.")
                    if (!runCatching { gateway.hasPermission() }.getOrDefault(false) && preferences.enabled) {
                        runCatching { preferences.deactivate() }
                        scheduleHistory(false)
                    }
                    val prior = history.value.takeIf { it.zone == base.zone }?.days.orEmpty().mapValues { (_, reading) ->
                        if (reading is StepMeasurement.Recorded) reading.copy(freshness = StepMeasurement.Freshness.Stale) else reading
                    }
                    mutableHistory.value = base.copy(access = StepAccess.Granted, days = prior)
                }
            }
        }
    }

    /** Called only after the user explicitly requests local recording and grants permission. */
    fun start(onResult: (Boolean) -> Unit = {}) {
        scope.launch {
            val ok = mutex.withLock {
                // Re-subscribing an existing session can reset the provider's history window.
                // Keep its identity and require a successful provider read on resume instead.
                if (preferences.enabled) return@withLock mutableState.value.status == RecordingStatus.Active
                val capability = gateway.capability()
                mutableState.value = mutableState.value.copy(capability = capability)
                if (capability != LocalCapability.Ready) {
                    mutableState.value = mutableState.value.copy(status = if (capability == LocalCapability.PermissionRequired)
                        RecordingStatus.PermissionRequired else RecordingStatus.Unavailable)
                    return@withLock false
                }
                mutableState.value = mutableState.value.copy(status = RecordingStatus.Starting)
                try {
                    gateway.subscribe()
                    val saved = preferences.activate(UUID.randomUUID().toString(), clock.instant())
                    if (!saved) {
                        gateway.unsubscribe()
                        throw IllegalStateException("Could not save recording state")
                    }
                    mutableState.value = mutableState.value.copy(status = RecordingStatus.Active, message = null)
                    scheduleHistory(true)
                    true
                } catch (_: Exception) {
                    mutableState.value = mutableState.value.copy(status = RecordingStatus.Failed, message = "Could not start phone recording.")
                    false
                }
            }
            if (ok) { onModeChanged?.invoke(); refresh() }
            onResult(ok)
        }
    }

    fun stop(saveRemainder: Boolean = true, onResult: (Boolean) -> Unit = {}) {
        scope.launch {
            val ok = mutex.withLock {
                if (!preferences.enabled) return@withLock true
                mutableState.value = mutableState.value.copy(status = RecordingStatus.Stopping)
                // Read the full retained window, including dates outside the visible week,
                // before unsubscribe makes provider history inaccessible.
                query?.cancelAndJoin()
                if (saveRemainder && gateway.hasPermission()) {
                    try {
                        val start = preferences.startedAt ?: return@withLock false
                        val session = preferences.sessionId ?: return@withLock false
                        val now = clock.instant()
                        val zone = zoneId()
                        val cutoff = recordingBoundaryStart(maxOf(start, now.minus(Duration.ofDays(10))))
                        var day = cutoff.atZone(zone).toLocalDate()
                        val today = now.atZone(zone).toLocalDate()
                        while (day <= today) {
                            val fullStart = day.atStartOfDay(zone).toInstant()
                            val begin = maxOf(fullStart, cutoff)
                            val end = minOf(day.plusDays(1).atStartOfDay(zone).toInstant(), now)
                            if (begin < end) {
                                val reading=gateway.readOwnedWindow(StepWindow(begin,end))
                                check(reading!=LocalWindowReading.CannotPartition) { "Cannot safely partition provider history" }
                                (reading as? LocalWindowReading.Recorded)?.count?.let { count ->
                                dao.reconcile(LocalStepDayEntity(session, day.toString(), zone.id, count,
                                    begin.toEpochMilli(), end.toEpochMilli(), clock.millis(), when {
                                        begin > fullStart && cutoff > start -> RecordingCoverage.RetentionLimited.name
                                        begin > fullStart -> RecordingCoverage.StartedMidDay.name
                                        day == today -> RecordingCoverage.CurrentPartial.name
                                        else -> RecordingCoverage.CompleteWindow.name
                                    }))
                            }
                            }
                            day = day.plusDays(1)
                        }
                    } catch (cancelled: CancellationException) {
                        throw cancelled
                    } catch (_: Exception) {
                        mutableState.value = mutableState.value.copy(status = RecordingStatus.Failed,
                            message = "Could not save recent steps; retry stopping or stop without saving remainder.")
                        return@withLock false
                    }
                }
                try {
                    gateway.unsubscribe()
                    if (!preferences.deactivate()) throw IllegalStateException("Could not save stopped state")
                    mutableState.value = mutableState.value.copy(status = RecordingStatus.Disabled, message = null)
                    scheduleHistory(false)
                    true
                } catch (_: Exception) {
                    mutableState.value = mutableState.value.copy(status = RecordingStatus.Failed, message = "Could not stop recording; retry.")
                    false
                }
            }
            if (ok) { onModeChanged?.invoke(); refresh() }
            onResult(ok)
        }
    }
}

/**
 * Evaluates candidate recording entities for a single calendar date.
 *
 * Rules:
 * - Single session: preserved directly.
 * - Disjoint non-overlapping recording intervals (e.g. morning + evening sessions): safely summed,
 *   with coverageMayBeLimited = true to disclose unrecorded mid-day gap.
 * - Overlapping intervals (e.g. timezone shift or conflicting windows): never blindly added to prevent
 *   double-counting; selects candidate with highest count / widest window and flags coverageMayBeLimited = true.
 */
internal fun reconcileDayCandidates(input: List<LocalStepDayEntity>): StepMeasurement? {
    // Preserve stored rows, but never publish malformed legacy/corrupt counts.
    val candidates=input.filter { it.count>=0 && it.windowStart<it.windowEnd }
    if (candidates.isEmpty()) return null
    if (candidates.size == 1) {
        val item = candidates[0]
        return StepMeasurement.Recorded(
            count = item.count,
            source = StepSource.SprintPhone,
            updatedAt = Instant.ofEpochMilli(item.queriedAt),
            coverageMayBeLimited = item.coverage != RecordingCoverage.CompleteWindow.name
        )
    }
    val sorted = candidates.sortedBy { it.windowStart }
    var hasOverlap = false
    for (i in 0 until sorted.size - 1) {
        if (sorted[i].windowEnd > sorted[i + 1].windowStart) {
            hasOverlap = true
            break
        }
    }
    return if (!hasOverlap) {
        val totalSteps = sorted.fold(0L) { total,item -> Math.addExact(total,item.count) }
        StepMeasurement.Recorded(
            count = totalSteps,
            source = StepSource.SprintPhone,
            updatedAt = Instant.ofEpochMilli(sorted.maxOf { it.queriedAt }),
            coverageMayBeLimited = true
        )
    } else {
        val best = sorted.maxWithOrNull(compareBy<LocalStepDayEntity> { it.count }.thenBy { it.windowEnd - it.windowStart })
            ?: sorted.last()
        StepMeasurement.Recorded(
            count = best.count,
            source = StepSource.SprintPhone,
            updatedAt = Instant.ofEpochMilli(sorted.maxOf { it.queriedAt }),
            coverageMayBeLimited = true
        )
    }
}

/** Only source/session metadata, never counts; app-private and excluded from backup. */
interface StepSourcePreferenceStore {
    val enabled: Boolean
    val sessionId: String?
    val startedAt: Instant?
    val mode: StepSourceMode
    fun activate(id: String, start: Instant): Boolean
    fun deactivate(): Boolean
    fun select(mode: StepSourceMode): Boolean
}

class RecordingPreferences(context: Context, val userId: String? = null) : StepSourcePreferenceStore {
    private val prefs = context.applicationContext.getSharedPreferences(userId?.let { "step_source_${com.sprint.health.data.local.SprintDatabase.hashAccountId(it)}" } ?: "step_source", Context.MODE_PRIVATE)
    override val enabled get() = prefs.getBoolean("enabled", false)
    override val sessionId get() = prefs.getString("session", null)
    override val startedAt get() = prefs.getLong("started", -1).takeIf { it >= 0 }?.let(Instant::ofEpochMilli)
    override val mode get() = if (prefs.getString("mode", "connected") == "phone") StepSourceMode.Phone else StepSourceMode.Connected
    override fun activate(id: String, start: Instant): Boolean = prefs.edit().putString("session", id)
        .putLong("started", start.toEpochMilli()).putBoolean("enabled", true).putString("mode", "phone").commit()
    override fun deactivate(): Boolean = prefs.edit().putBoolean("enabled", false).putString("mode", "connected").commit()
    override fun select(mode: StepSourceMode): Boolean = prefs.edit().putString("mode", if (mode == StepSourceMode.Phone) "phone" else "connected").commit()
}

enum class StepSourceMode { Connected, Phone }
