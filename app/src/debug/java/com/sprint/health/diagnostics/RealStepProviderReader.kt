package com.sprint.health.diagnostics

import com.sprint.health.data.health.LocalRecordingGateway
import com.sprint.health.data.health.ownership.OwnedRecordingGateway
import com.sprint.health.data.health.ownership.DeviceHealthProvider
import com.sprint.health.data.health.StepWindow
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/**
 * Concrete read-only provider reader that executes an aggregate query against
 * the existing [LocalRecordingGateway].
 *
 * Guarantees:
 * 1. Read-only: Invokes only [LocalRecordingGateway.aggregate].
 * 2. Never calls [LocalRecordingGateway.subscribe] or starts duplicate subscriptions.
 * 3. Never writes to [com.sprint.health.data.local.LocalStepDayDao].
 * 4. Never mutates authoritative daily history or Health Connect.
 */
class RealStepProviderReader(
    private val gateway: OwnedRecordingGateway,
    private val zoneId: ZoneId = ZoneId.systemDefault()
) : StepProviderReader {

    override suspend fun readTodaySteps(): Long? {
        if (!gateway.hasPermission()) return null

        val now = Instant.now()
        val today = LocalDate.now(zoneId)
        gateway.access.requireActive()
        val binding=gateway.access.registry.binding(DeviceHealthProvider.PhoneRecording)
        check(binding.owner==gateway.access.owner)
        val start = maxOf(today.atStartOfDay(zoneId).toInstant(),binding.session?.start ?: return null)
        val end = now

        if (start >= end) return null

        return gateway.aggregate(StepWindow(start, end))
    }
}
