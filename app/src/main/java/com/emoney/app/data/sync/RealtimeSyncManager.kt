package com.emoney.app.data.sync

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import com.emoney.app.data.local.dao.SyncOutboxDao
import com.emoney.app.data.remote.SupabaseSyncRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch

@Singleton
class RealtimeSyncManager @Inject constructor(
    @ApplicationContext private val context: Context,
    private val syncRepository: SupabaseSyncRepository,
    private val outboxDao: SyncOutboxDao,
    private val syncPreferences: SyncPreferences,
) {
    private val workManager by lazy { WorkManager.getInstance(context) }
    private var isNetworkCallbackRegistered = false

    fun observePendingCount(): Flow<Int> = outboxDao.observePendingCount()

    fun observeFailedCount(): Flow<Int> = outboxDao.observeFailedCount()

    fun observeLastSyncedAt(): Flow<Long> = syncPreferences.observeLastSyncedAt()

    fun observeSyncStatus(): Flow<SyncStatus> = syncPreferences.observeLastSyncStatus()

    fun observeSyncError(): Flow<String?> = syncPreferences.observeLastSyncError()

    fun triggerSyncNow() {
        val constraints = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .build()
        val request = OneTimeWorkRequestBuilder<SyncWorker>()
            .setConstraints(constraints)
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS)
            .build()
        workManager.enqueueUniqueWork(
            WORK_NAME_EXPEDITED,
            ExistingWorkPolicy.REPLACE,
            request,
        )
    }

    suspend fun syncDirectly(): Result<com.emoney.app.data.remote.SyncResult> {
        return syncRepository.syncAll()
    }

    suspend fun retryFailed() {
        outboxDao.retryFailed(System.currentTimeMillis())
        triggerSyncNow()
    }

    fun onRealtimeNotificationReceived(source: String? = null) {
        // Realtime event triggers pull/sync without writing directly to UI
        triggerSyncNow()
    }

    fun registerNetworkAutoSync(scope: CoroutineScope) {
        if (isNetworkCallbackRegistered) return
        val connectivityManager = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return
        val request = NetworkRequest.Builder()
            .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
            .build()

        connectivityManager.registerNetworkCallback(
            request,
            object : ConnectivityManager.NetworkCallback() {
                override fun onAvailable(network: Network) {
                    scope.launch(Dispatchers.IO) {
                        if (outboxDao.pendingCount() > 0 || System.currentTimeMillis() - syncPreferences.getLastSyncedAt() > AUTO_SYNC_INTERVAL) {
                            triggerSyncNow()
                        }
                    }
                }
            },
        )
        isNetworkCallbackRegistered = true
    }

    companion object {
        const val WORK_NAME_EXPEDITED = "e-money-sync-expedited"
        private const val AUTO_SYNC_INTERVAL = 300_000L // 5 minutes
    }
}

