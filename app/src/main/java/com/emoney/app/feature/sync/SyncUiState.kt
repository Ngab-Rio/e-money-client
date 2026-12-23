package com.emoney.app.feature.sync

import com.emoney.app.data.sync.SyncStatus

data class SyncUiState(
    val status: SyncStatus = SyncStatus.IDLE,
    val pendingCount: Int = 0,
    val failedCount: Int = 0,
    val lastSyncedAt: Long = 0L,
    val errorMessage: String? = null,
    val isSyncing: Boolean = false,
)

