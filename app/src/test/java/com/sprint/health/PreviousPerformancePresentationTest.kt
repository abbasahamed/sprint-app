package com.sprint.health

import com.sprint.health.data.repository.WeightUnit
import com.sprint.health.data.workout.PreviousSetPerformance
import com.sprint.health.feature.training.previousPerformanceLabel
import org.junit.Assert.*
import org.junit.Test

class PreviousPerformancePresentationTest {
    private fun label(weight:Int?,reps:Int?) = previousPerformanceLabel(
        PreviousSetPerformance(1,weight,reps,null),WeightUnit.KG
    ) { if(it==1) "$it rep" else "$it reps" }

    @Test fun missingPreviousRepetitionsRemainUnavailableRatherThanZero() {
        assertEquals("74.6 × —",label(74551,null))
        assertEquals("—",label(0,null))
        assertEquals("—",label(null,null))
        assertEquals("7 reps",label(null,7))
    }
    @Test fun genuineZeroAndKnownSingleRepetitionArePreserved() {
        assertEquals("74.6 × 0",label(74551,0))
        assertEquals("0 reps",label(0,0))
        assertEquals("1 rep",label(null,1))
        assertEquals("—",previousPerformanceLabel(null,WeightUnit.KG) { "$it reps" })
    }
}
