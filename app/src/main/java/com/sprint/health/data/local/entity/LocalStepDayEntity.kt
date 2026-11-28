package com.sprint.health.data.local.entity

import androidx.room.Entity
import androidx.room.Index

/** A replacement aggregate, never an incremental event or a Health Connect copy. */
@Entity(tableName = "local_step_days", primaryKeys = ["sessionId", "localDate", "timeZoneId"],
    indices = [Index(value = ["localDate"])])
data class LocalStepDayEntity(
    val sessionId: String,
    val localDate: String,
    val timeZoneId: String,
    val count: Long,
    val windowStart: Long,
    val windowEnd: Long,
    val queriedAt: Long,
    val coverage: String
)
