package com.sprint.health.data.local.entity

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "hydration_goals",
    indices = [
        Index(value = ["effectiveDate"]),
        Index(value = ["effectiveDate", "createdAt"])
    ]
)
data class HydrationGoalEntity(
    @PrimaryKey
    val id: String,
    val targetMl: Int,
    val effectiveDate: String, // ISO-8601 YYYY-MM-DD
    val createdAt: Long,       // Epoch milliseconds
    val timeZoneId: String
)

