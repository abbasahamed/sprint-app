package com.sprint.health

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test

/** R9 / F-19: the retained holder reuses models for one identity and clears them on identity change. */
@OptIn(ExperimentalCoroutinesApi::class)
class ProtectedScreenModelsTest {
    @Before fun main() = Dispatchers.setMain(UnconfinedTestDispatcher())
    @After fun reset() = Dispatchers.resetMain()

    class Probe : ViewModel() { var cleared = false; override fun onCleared() { cleared = true } }
    private var created = 0
    private val factory = object : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T { created++; return Probe() as T }
    }

    @Test fun sameIdentityReusesModelAndNavigation() {
        val holder = ProtectedScreenModels()
        val nav = holder.select(null, true)
        val first = holder.model(Probe::class.java, factory)
        repeat(3) { assertSame(nav, holder.select(null, true)); assertSame(first, holder.model(Probe::class.java, factory)) }
        assertEquals(1, created)
    }

    @Test fun identityChangeClearsModelsNavigationAndPendingState() {
        val holder = ProtectedScreenModels()
        val nav = holder.select(null, true)
        val first = holder.model(Probe::class.java, factory)
        holder.ownershipPrompt.value = null
        val next = holder.select(null, false)
        assertTrue(first.cleared)
        assertNotSame(nav, next)
        assertNull(holder.provider); assertNull(holder.pendingHealthPermission)
        // No identity: protected models cannot be obtained.
        assertTrue(runCatching { holder.model(Probe::class.java, factory) }.exceptionOrNull() is IllegalStateException)
        holder.select(null, true)
        assertNotSame(first, holder.model(Probe::class.java, factory))
        assertEquals(2, created)
    }
}
