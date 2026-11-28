package com.sprint.health.data.local.entity

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "step_goals",
    indices = [
        Index(value = ["effectiveDate"]),
        Index(value = ["effectiveDate", "createdAt"])
    ]
)
data class StepGoalEntity(
    @PrimaryKey
    val id: String,
    val targetSteps: Long,
    val effectiveDate: String, // ISO-8601 YYYY-MM-DD
    val createdAt: Long,       // Epoch milliseconds
    val timeZoneId: String
)

