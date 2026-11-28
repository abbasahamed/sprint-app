package com.sprint.health

import com.sprint.health.data.privacy.ExportArtifacts
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class ExportArtifactLifecycleTest {
    @get:Rule val cache = TemporaryFolder()

    @Test fun retentionKeepsFreshFileThroughAsynchronousSharingWindow() {
        val now = 1_800_000_000_000L
        val cutoff = now - ExportArtifacts.RETENTION_MS
        assertFalse(ExportArtifacts.isExpired(cutoff + 1, now))
        assertTrue(ExportArtifacts.isExpired(cutoff, now))
        assertTrue(ExportArtifacts.isExpired(now + 1, now))
    }

    @Test fun writeFailureRemovesPartialExport() {
        val folder = cache.newFolder()
        val result = runCatching {
            ExportArtifacts.publish(folder, write = { it.writeText("synthetic"); error("Injected write failure") },
                beforeReturn = { fail("Partial export published") })
        }
        assertTrue(result.isFailure)
        assertEquals(emptyList<String>(), folder.list()!!.toList())
    }

    @Test fun failedPublicationRemovesFinishedExport() {
        val folder = cache.newFolder()
        val result = runCatching {
            ExportArtifacts.publish(folder, write = { it.writeText("synthetic") },
                beforeReturn = { error("Injected invalid lease") })
        }
        assertTrue(result.isFailure)
        assertEquals(emptyList<String>(), folder.list()!!.toList())
    }
}
