package com.sprint.health.data.local.entity

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "hydration_entries",
    indices = [
        Index(value = ["consumptionDate"]),
        Index(value = ["consumedAt"]),
        Index(value = ["consumptionDate", "consumedAt"])
    ]
)
data class HydrationEntryEntity(
    @PrimaryKey
    val id: String,
    val amountMl: Int,
    val consumedAt: Long,       // Epoch milliseconds when consumed
    val createdAt: Long,        // Epoch milliseconds when recorded
    val consumptionDate: String,// ISO-8601 YYYY-MM-DD in user's consumption timezone
    val timeZoneId: String
)

