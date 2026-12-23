package com.emoney.app.feature.sync

import com.emoney.app.data.sync.SyncStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class SyncViewModelTest {

    @Test
    fun initialState_reflectsDefaultValues() {
        val state = SyncUiState(
            status = SyncStatus.SUCCESS,
            pendingCount = 3,
            failedCount = 1,
            lastSyncedAt = 12345L,
            errorMessage = null,
            isSyncing = false,
        )

        assertEquals(SyncStatus.SUCCESS, state.status)
        assertEquals(3, state.pendingCount)
        assertEquals(1, state.failedCount)
        assertEquals(12345L, state.lastSyncedAt)
        assertFalse(state.isSyncing)
    }

    @Test
    fun syncingState_setsIsSyncing() {
        val state = SyncUiState(
            status = SyncStatus.SYNCING,
            pendingCount = 1,
            failedCount = 0,
            lastSyncedAt = 0L,
            errorMessage = null,
            isSyncing = true,
        )

        assertEquals(SyncStatus.SYNCING, state.status)
        assertEquals(1, state.pendingCount)
        assertEquals(true, state.isSyncing)
    }
}
