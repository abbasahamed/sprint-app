package com.sprint.health.data.local

import androidx.room.RoomDatabase
import androidx.room.withTransaction

/**
 * Atomic unit for a local record mutation and its sync outbox entry (F-10).
 * Both commit or both roll back.
 */
interface TransactionRunner {
    suspend fun <T> inTransaction(block: suspend () -> T): T

    companion object {
        /** Guest/legacy repositories without an outbox perform single writes; no transaction needed. */
        val Direct: TransactionRunner = object : TransactionRunner {
            override suspend fun <T> inTransaction(block: suspend () -> T): T = block()
        }
    }
}

/**
 * Room-backed runner. [guard] runs at the start and again just before commit, inside the
 * transaction: if the owning account lease was revoked meanwhile, it throws and the whole
 * mutation rolls back instead of committing after sign-out/account switch.
 * Room's withTransaction is re-entrant on the same coroutine, so nesting does not deadlock.
 */
class RoomTransactionRunner(
    private val database: RoomDatabase,
    private val guard: () -> Unit = {}
) : TransactionRunner {
    override suspend fun <T> inTransaction(block: suspend () -> T): T = database.withTransaction {
        guard()
        block().also { guard() }
    }
}
