package com.emoney.app.feature.sync

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.emoney.app.data.sync.RealtimeSyncManager
import com.emoney.app.data.sync.SyncStatus
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

@HiltViewModel
class SyncViewModel @Inject constructor(
    private val syncManager: RealtimeSyncManager,
) : ViewModel() {

    private val isSyncingState = MutableStateFlow(false)

    val uiState: StateFlow<SyncUiState> = combine(
        combine(
            syncManager.observeSyncStatus(),
            syncManager.observePendingCount(),
            syncManager.observeFailedCount(),
        ) { status, pending, failed -> Triple(status, pending, failed) },
        combine(
            syncManager.observeLastSyncedAt(),
            syncManager.observeSyncError(),
            isSyncingState,
        ) { lastSyncedAt, error, syncing -> Triple(lastSyncedAt, error, syncing) },
    ) { (status, pending, failed), (lastSyncedAt, error, syncing) ->
        SyncUiState(
            status = if (syncing) SyncStatus.SYNCING else status,
            pendingCount = pending,
            failedCount = failed,
            lastSyncedAt = lastSyncedAt,
            errorMessage = error,
            isSyncing = syncing || status == SyncStatus.SYNCING,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = SyncUiState(),
    )

    fun syncNow() {
        if (isSyncingState.value) return
        viewModelScope.launch {
            isSyncingState.value = true
            try {
                syncManager.syncDirectly()
            } finally {
                isSyncingState.value = false
            }
        }
    }

    fun retryFailed() {
        viewModelScope.launch {
            syncManager.retryFailed()
        }
    }
}
