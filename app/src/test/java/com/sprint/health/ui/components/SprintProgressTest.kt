package com.sprint.health.ui.components

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SprintProgressTest {
    @Test
    fun clampsOnlyFiniteReadings() {
        assertNull(sprintProgress(null))
        assertNull(sprintProgress(Float.NaN))
        assertNull(sprintProgress(Float.POSITIVE_INFINITY))
        assertEquals(0f, sprintProgress(-0.4f))
        assertEquals(0f, sprintProgress(0f))
        assertEquals(0.4f, sprintProgress(0.4f))
        assertEquals(1f, sprintProgress(1.2f))
    }
}
