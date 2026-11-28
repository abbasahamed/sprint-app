package com.sprint.health.data.local.entity

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * Durable Room entity representing an individual manual body weight measurement.
 *
 * Weight is stored in canonical integer grams (e.g. 74,500 g for 74.5 kg) to eliminate
 * floating-point precision loss and comparison ambiguity across storage and queries.
 */
@Entity(
    tableName = "body_weight_entries",
    indices = [
        Index(value = ["measurementDate"]),
        Index(value = ["measuredAt"]),
        Index(value = ["measurementDate", "measuredAt"])
    ]
)
data class BodyWeightEntryEntity(
    @PrimaryKey
    val id: String,
    val weightGrams: Int,        // Canonical unit: Integer grams
    val measuredAt: Long,        // Epoch millis when measurement was taken
    val measurementDate: String, // ISO-8601 YYYY-MM-DD in user's measurement timezone
    val createdAt: Long,         // Epoch millis when record was created in database
    val note: String? = null,    // Optional user-entered note
    val timeZoneId: String       // Local timezone ID at measurement time
)

