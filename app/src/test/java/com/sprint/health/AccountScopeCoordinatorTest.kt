package com.sprint.health

import com.sprint.health.data.local.SprintDatabase
import org.junit.Assert.*
import org.junit.Test

class AccountScopeCoordinatorTest {

    @Test
    fun databaseAccountHash_isDeterministic() {
        val userId = "user_test_uuid_12345"
        val hash1 = SprintDatabase.hashAccountId(userId)
        val hash2 = SprintDatabase.hashAccountId(userId)

        assertEquals(hash1, hash2)
        assertEquals(16, hash1.length)
        assertTrue(hash1.matches(Regex("^[0-9a-f]{16}$")))
    }

    @Test
    fun databaseAccountHash_differsBetweenUsers() {
        val userA = "user_alpha_uuid"
        val userB = "user_beta_uuid"

        val hashA = SprintDatabase.hashAccountId(userA)
        val hashB = SprintDatabase.hashAccountId(userB)

        assertNotEquals(hashA, hashB)
    }

    @Test
    fun databaseAccountHash_handlesSpecialAndEdgeCases() {
        val emptyHash = SprintDatabase.hashAccountId("")
        assertEquals(16, emptyHash.length)

        val longUser = "a".repeat(256)
        val longHash = SprintDatabase.hashAccountId(longUser)
        assertEquals(16, longHash.length)
        assertNotEquals(emptyHash, longHash)
    }

    @Test
    fun fakeAccountScopeCoordinator_tracksActiveUserIdAndSignOut() {
        val coordinator = FakeAccountScopeCoordinator()
        assertNull(coordinator.activeUserId.value)

        coordinator.switchToAccount("user_a")
        assertEquals("user_a", coordinator.activeUserId.value)

        coordinator.switchToAccount("user_b")
        assertEquals("user_b", coordinator.activeUserId.value)

        coordinator.signOut()
        assertNull(coordinator.activeUserId.value)
    }
}

