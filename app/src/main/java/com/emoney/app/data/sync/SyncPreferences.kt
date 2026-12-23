package com.emoney.app.data.sync

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow

enum class SyncStatus {
    IDLE,
    SYNCING,
    SUCCESS,
    ERROR,
}

interface SyncPreferences {
    fun getLastSyncedAt(): Long
    fun setLastSyncedAt(timestamp: Long)
    fun getLastSyncStatus(): SyncStatus
    fun setLastSyncStatus(status: SyncStatus)
    fun getLastSyncError(): String?
    fun setLastSyncError(error: String?)
    fun observeLastSyncedAt(): Flow<Long>
    fun observeLastSyncStatus(): Flow<SyncStatus>
    fun observeLastSyncError(): Flow<String?>
}

@Singleton
class SyncPreferencesImpl @Inject constructor(
    @ApplicationContext context: Context,
) : SyncPreferences {
    private val preferences = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    override fun getLastSyncedAt(): Long = preferences.getLong(KEY_LAST_SYNCED_AT, 0L)

    override fun setLastSyncedAt(timestamp: Long) {
        preferences.edit().putLong(KEY_LAST_SYNCED_AT, timestamp).apply()
    }

    override fun getLastSyncStatus(): SyncStatus {
        val raw = preferences.getString(KEY_LAST_SYNC_STATUS, SyncStatus.IDLE.name) ?: SyncStatus.IDLE.name
        return runCatching { SyncStatus.valueOf(raw) }.getOrDefault(SyncStatus.IDLE)
    }

    override fun setLastSyncStatus(status: SyncStatus) {
        preferences.edit().putString(KEY_LAST_SYNC_STATUS, status.name).apply()
    }

    override fun getLastSyncError(): String? = preferences.getString(KEY_LAST_SYNC_ERROR, null)

    override fun setLastSyncError(error: String?) {
        preferences.edit().putString(KEY_LAST_SYNC_ERROR, error).apply()
    }

    override fun observeLastSyncedAt(): Flow<Long> = callbackFlow {
        trySend(getLastSyncedAt())
        val listener = android.content.SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
            if (key == KEY_LAST_SYNCED_AT) trySend(getLastSyncedAt())
        }
        preferences.registerOnSharedPreferenceChangeListener(listener)
        awaitClose { preferences.unregisterOnSharedPreferenceChangeListener(listener) }
    }

    override fun observeLastSyncStatus(): Flow<SyncStatus> = callbackFlow {
        trySend(getLastSyncStatus())
        val listener = android.content.SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
            if (key == KEY_LAST_SYNC_STATUS) trySend(getLastSyncStatus())
        }
        preferences.registerOnSharedPreferenceChangeListener(listener)
        awaitClose { preferences.unregisterOnSharedPreferenceChangeListener(listener) }
    }

    override fun observeLastSyncError(): Flow<String?> = callbackFlow {
        trySend(getLastSyncError())
        val listener = android.content.SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
            if (key == KEY_LAST_SYNC_ERROR) trySend(getLastSyncError())
        }
        preferences.registerOnSharedPreferenceChangeListener(listener)
        awaitClose { preferences.unregisterOnSharedPreferenceChangeListener(listener) }
    }

    private companion object {
        const val PREFS_NAME = "emoney_sync"
        const val KEY_LAST_SYNCED_AT = "last_synced_at"
        const val KEY_LAST_SYNC_STATUS = "last_sync_status"
        const val KEY_LAST_SYNC_ERROR = "last_sync_error"
    }
}
