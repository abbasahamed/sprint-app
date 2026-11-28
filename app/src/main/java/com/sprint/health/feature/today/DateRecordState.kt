package com.sprint.health.feature.today

import java.time.LocalDate

enum class DateRecordClassification {
    Recorded,
    RecordedZero,
    Missing,
    Future
}

object DateRecordState {
    fun classify(
        date: LocalDate,
        today: LocalDate,
        hasRecord: Boolean,
        isZero: Boolean = false
    ): DateRecordClassification {
        return when {
            date > today -> DateRecordClassification.Future
            hasRecord && !isZero -> DateRecordClassification.Recorded
            hasRecord && isZero -> DateRecordClassification.RecordedZero
            else -> DateRecordClassification.Missing
        }
    }

    fun statusLabel(classification: DateRecordClassification, recordedText: String): String {
        return when (classification) {
            DateRecordClassification.Future -> "Future date"
            DateRecordClassification.Recorded -> recordedText
            DateRecordClassification.RecordedZero -> "0 (Rest)"
            DateRecordClassification.Missing -> "No data recorded"
        }
    }
}

