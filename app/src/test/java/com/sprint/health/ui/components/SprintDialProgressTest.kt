package com.sprint.health.ui.components

import org.junit.Assert.*
import org.junit.Test
import java.math.BigInteger

class SprintDialProgressTest {
    @Test fun progressAndBoundaries() {
        fun check(steps: Long, goal: Long, visual: Float, percent: Long, remaining: Long) {
            val result = dialProgress(steps, goal)!!
            assertEquals(visual, result.visual, 0.0001f)
            assertEquals(BigInteger.valueOf(percent), result.percentage)
            assertEquals(remaining, result.remaining)
        }
        check(0, 10000, 0f, 0, 10000)
        check(1, 10000, 0.0001f, 0, 9999)
        check(8432, 10000, 0.8432f, 84, 1568)
        check(9999, 10000, 0.9999f, 99, 1)
        check(10000, 10000, 1f, 100, 0)
        check(12400, 10000, 1f, 124, 0)
        check(100000, 10000, 1f, 1000, 0)
    }

    @Test fun invalidInputsAndLongRange() {
        assertNull(dialProgress(3, null))
        assertNull(dialProgress(3, 0))
        assertNull(dialProgress(3, -1))
        assertNull(dialProgress(-1, 10000))
        val result = dialProgress(Long.MAX_VALUE, 1)!!
        assertEquals(1f, result.visual)
        assertEquals(BigInteger.valueOf(Long.MAX_VALUE).multiply(BigInteger.valueOf(100)), result.percentage)
        assertEquals(0L, result.remaining)
    }
}
