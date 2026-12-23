package com.emoney.app.data.remote

import com.emoney.app.BuildConfig
import com.emoney.app.data.local.dao.BudgetDao
import com.emoney.app.data.local.dao.CategoryDao
import com.emoney.app.data.local.dao.SyncOutboxDao
import com.emoney.app.data.local.dao.TransactionDao
import com.emoney.app.data.local.dao.WalletDao
import com.emoney.app.data.local.entity.BudgetEntity
import com.emoney.app.data.local.entity.CategoryEntity
import com.emoney.app.data.local.entity.TransactionEntity
import com.emoney.app.data.local.entity.WalletEntity
import com.emoney.app.data.sync.SyncPreferences
import com.emoney.app.data.sync.SyncStatus
import com.emoney.app.data.sync.SyncCategoryIds
import com.emoney.app.data.sync.SyncOrdering
import com.emoney.app.data.sync.SyncPayloadFactory
import com.emoney.app.domain.repository.AuthRepository
import com.emoney.app.domain.repository.CategoryRepository
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import java.time.Instant
import java.time.OffsetDateTime
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

data class SyncResult(val pushedCount: Int, val pulledCount: Int)

@Singleton
class SupabaseSyncRepository @Inject constructor(
    private val outboxDao: SyncOutboxDao,
    private val authRepository: AuthRepository,
    private val walletDao: WalletDao,
    private val categoryDao: CategoryDao,
    private val transactionDao: TransactionDao,
    private val budgetDao: BudgetDao,
    private val syncPreferences: SyncPreferences,
    private val categoryRepository: CategoryRepository,
) {
    suspend fun syncAll(): Result<SyncResult> = withContext(Dispatchers.IO) {
        val session = authRepository.currentSession()
        if (session == null || session.userId.isNullOrBlank()) {
            val ex = IllegalStateException("Not authenticated")
            syncPreferences.setLastSyncStatus(SyncStatus.ERROR)
            syncPreferences.setLastSyncError("Sesi login belum aktif. Silakan masuk (login) terlebih dahulu.")
            return@withContext Result.failure(ex)
        }
        val userId = session.userId

        syncPreferences.setLastSyncStatus(SyncStatus.SYNCING)
        categoryRepository.ensureDefaults()

        val pushResult = syncPendingInternal(session.accessToken, userId)
        if (pushResult.isFailure) {
            val ex = pushResult.exceptionOrNull() ?: Exception("Push failed")
            syncPreferences.setLastSyncStatus(SyncStatus.ERROR)
            syncPreferences.setLastSyncError(ex.message)
            return@withContext Result.failure(ex)
        }

        val pullResult = pullRemoteInternal(session.accessToken, userId)
        if (pullResult.isFailure) {
            val ex = pullResult.exceptionOrNull() ?: Exception("Pull failed")
            syncPreferences.setLastSyncStatus(SyncStatus.ERROR)
            syncPreferences.setLastSyncError(ex.message)
            return@withContext Result.failure(ex)
        }

        val now = System.currentTimeMillis()
        syncPreferences.setLastSyncedAt(now)
        syncPreferences.setLastSyncStatus(SyncStatus.SUCCESS)
        syncPreferences.setLastSyncError(null)

        Result.success(SyncResult(pushResult.getOrDefault(0), pullResult.getOrDefault(0)))
    }

    suspend fun syncPending(): Result<Int> = withContext(Dispatchers.IO) {
        val session = authRepository.currentSession()
        if (session == null || session.userId.isNullOrBlank()) {
            val ex = IllegalStateException("Not authenticated")
            syncPreferences.setLastSyncStatus(SyncStatus.ERROR)
            syncPreferences.setLastSyncError("Sesi login belum aktif. Silakan masuk (login) terlebih dahulu.")
            return@withContext Result.failure(ex)
        }
        val userId = session.userId

        categoryRepository.ensureDefaults()
        syncPendingInternal(session.accessToken, userId)
    }

    private suspend fun syncPendingInternal(accessToken: String, userId: String): Result<Int> = runCatching {
        pushDefaultCategories(accessToken, userId)
        val entries = SyncOrdering.outboxParentFirst(outboxDao.pending())
        var synced = 0
        var firstError: Throwable? = null
        for (entry in entries) {
            val result = send(entry.tableName, entry.operation, entry.payload, accessToken, userId)
            if (result.isSuccess) {
                outboxDao.delete(entry.id)
                synced++
            } else {
                outboxDao.markFailed(entry.id, System.currentTimeMillis())
                val cause = result.exceptionOrNull()
                val ex = syncEntryError(entry.tableName, entry.recordId, entry.payload, cause)
                if (firstError == null) firstError = ex
                if (cause is SecurityException) {
                    throw cause
                }
            }
        }
        if (firstError != null) throw firstError
        synced
    }

    suspend fun pullRemote(): Result<Int> = withContext(Dispatchers.IO) {
        val session = authRepository.currentSession()
        if (session == null || session.userId.isNullOrBlank()) {
            val ex = IllegalStateException("Not authenticated")
            syncPreferences.setLastSyncStatus(SyncStatus.ERROR)
            syncPreferences.setLastSyncError("Sesi login belum aktif. Silakan masuk (login) terlebih dahulu.")
            return@withContext Result.failure(ex)
        }
        pullRemoteInternal(session.accessToken, session.userId)
    }

    private suspend fun pushDefaultCategories(accessToken: String, userId: String) {
        SyncOrdering.categoriesParentFirst(categoryDao.getActiveDefaults()).forEach { category ->
            try {
                send(
                "categories",
                "upsert",
                SyncPayloadFactory.category(category, userId).toString(),
                accessToken,
                userId,
                ).getOrThrow()
            } catch (error: Exception) {
                throw IllegalStateException(
                    "Default category sync failed (name=${category.name}, local_id=${category.id}, parent_id=${category.parentId ?: "null"}): ${error.message}",
                    error,
                )
            }
        }
    }

    private suspend fun pullRemoteInternal(accessToken: String, userId: String): Result<Int> = runCatching {
        val lastSyncedAt = syncPreferences.getLastSyncedAt()
        var pulledCount = 0

        pulledCount += pullWallets(accessToken, lastSyncedAt)
        pulledCount += pullCategories(accessToken, lastSyncedAt, userId)
        pulledCount += pullTransactions(accessToken, lastSyncedAt, userId)
        pulledCount += pullBudgets(accessToken, lastSyncedAt, userId)

        pulledCount
    }

    private suspend fun pullWallets(accessToken: String, lastSyncedAt: Long): Int {
        // Filter: only non-deleted, non-archived wallets; use gt filter with ISO timestamp
        val baseQuery = if (lastSyncedAt > 0L) {
            "wallets?select=*&deleted_at=is.null&is_archived=eq.false&updated_at=gt.${URLEncoder.encode(formatIso(lastSyncedAt), "UTF-8")}"
        } else {
            "wallets?select=*&deleted_at=is.null&is_archived=eq.false"
        }
        val records = fetchRemoteTable(baseQuery, accessToken).getOrThrow()
        var count = 0
        for (i in 0 until records.length()) {
            val json = records.getJSONObject(i)
            val id = json.getString("id")
            val remoteUpdatedAt = parseIso(json.optString("updated_at", json.optString("created_at")))
            val local = walletDao.getById(id)

            // Last-write-wins: remote wins only if strictly newer
            if (local == null || remoteUpdatedAt > local.updatedAt) {
                val entity = WalletEntity(
                    id = id,
                    name = json.getString("name"),
                    type = json.getString("type"),
                    currency = json.optString("currency", "IDR"),
                    initialBalance = json.optLong("initial_balance", 0L),
                    color = json.optString("color").ifBlank { null },
                    icon = json.optString("icon").ifBlank { null },
                    isArchived = json.optBoolean("is_archived", false),
                    createdAt = parseIso(json.optString("created_at")),
                    updatedAt = remoteUpdatedAt,
                    deletedAt = null, // already filtered deleted_at=is.null above
                )
                walletDao.upsert(entity)
                count++
            }
        }
        return count
    }

    private fun syncEntryError(tableName: String, recordId: String, payload: String, cause: Throwable?): Throwable {
        val details = if (tableName == "categories") {
            runCatching {
                val record = JSONObject(payload)
                "name=${record.optString("name").ifBlank { "<unknown>" }}, parent_id=${record.optString("parent_id").ifBlank { "null" }}"
            }.getOrDefault("category payload unavailable")
        } else {
            "record_id=$recordId"
        }
        return IllegalStateException(
            "Sync $tableName failed ($details): ${cause?.message ?: "unknown error"}",
            cause,
        )
    }

    private suspend fun pullCategories(accessToken: String, lastSyncedAt: Long, userId: String): Int {
        val query = if (lastSyncedAt > 0L) {
            "categories?select=*&updated_at=gt.${URLEncoder.encode(formatIso(lastSyncedAt), "UTF-8")}"
        } else {
            "categories?select=*"
        }
        val records = fetchRemoteTable(query, accessToken).getOrThrow()
        var count = 0
        for (i in 0 until records.length()) {
            val json = records.getJSONObject(i)
            val id = SyncCategoryIds.toLocal(json.getString("id"), userId) ?: json.getString("id")
            val remoteUpdatedAt = parseIso(json.optString("updated_at", json.optString("created_at")))
            val local = categoryDao.getById(id)

            // Last-write-wins based on updated_at
            if (local == null || remoteUpdatedAt >= local.updatedAt) {
                val entity = CategoryEntity(
                    id = id,
                    name = json.getString("name"),
                    type = json.getString("type"),
                    parentId = SyncCategoryIds.toLocal(json.optString("parent_id").ifBlank { null }, userId),
                    icon = json.optString("icon", "category"),
                    color = json.optString("color", "primary"),
                    isDefault = json.optBoolean("is_default", false),
                    isArchived = json.optBoolean("is_archived", false),
                    createdAt = parseIso(json.optString("created_at")),
                    updatedAt = remoteUpdatedAt,
                )
                categoryDao.upsert(entity)
                count++
            }
        }
        return count
    }

    private suspend fun pullTransactions(accessToken: String, lastSyncedAt: Long, userId: String): Int {
        val query = if (lastSyncedAt > 0L) {
            "transactions?select=*&created_at=gt.${URLEncoder.encode(formatIso(lastSyncedAt), "UTF-8")}"
        } else {
            "transactions?select=*"
        }
        val records = fetchRemoteTable(query, accessToken).getOrThrow()
        var count = 0
        for (i in 0 until records.length()) {
            val json = records.getJSONObject(i)
            val id = json.getString("id")
            val local = transactionDao.getById(id)

            if (local == null) {
                val entity = TransactionEntity(
                    id = id,
                    type = json.getString("type"),
                    amount = json.getLong("amount"),
                    walletId = json.getString("wallet_id"),
                    categoryId = SyncCategoryIds.toLocal(json.optString("category_id").ifBlank { null }, userId),
                    toWalletId = json.optString("to_wallet_id").ifBlank { null },
                    note = json.optString("note").ifBlank { null },
                    occurredAt = parseIso(json.optString("occurred_at", json.optString("created_at"))),
                    createdAt = parseIso(json.optString("created_at")),
                )
                transactionDao.upsert(entity)
                count++
            }
        }
        return count
    }

    private suspend fun pullBudgets(accessToken: String, lastSyncedAt: Long, userId: String): Int {
        val query = if (lastSyncedAt > 0L) {
            "budgets?select=*&updated_at=gt.${URLEncoder.encode(formatIso(lastSyncedAt), "UTF-8")}"
        } else {
            "budgets?select=*"
        }
        val records = fetchRemoteTable(query, accessToken).getOrThrow()
        var count = 0
        for (i in 0 until records.length()) {
            val json = records.getJSONObject(i)
            val id = json.getString("id")
            val remoteUpdatedAt = parseIso(json.optString("updated_at", json.optString("created_at")))
            val local = budgetDao.getById(id)

            // Last-write-wins based on updated_at
            if (local == null || remoteUpdatedAt >= local.updatedAt) {
                val entity = BudgetEntity(
                    id = id,
                    categoryId = SyncCategoryIds.toLocal(json.optString("category_id").ifBlank { null }, userId),
                    periodMonth = json.getString("period_month"),
                    amount = json.getLong("amount"),
                    createdAt = parseIso(json.optString("created_at")),
                    updatedAt = remoteUpdatedAt,
                )
                budgetDao.upsert(entity)
                count++
            }
        }
        return count
    }

    private fun fetchRemoteTable(path: String, accessToken: String): Result<JSONArray> = runCatching {
        val url = URL("${BuildConfig.SUPABASE_URL.trimEnd('/')}/rest/v1/$path")
        val connection = (url.openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 15_000
            readTimeout = 15_000
            setRequestProperty("apikey", BuildConfig.SUPABASE_ANON_KEY)
            setRequestProperty("Authorization", "Bearer $accessToken")
            setRequestProperty("Accept", "application/json")
        }
        val code = connection.responseCode
        if (code == 401) {
            connection.disconnect()
            throw SecurityException("Unauthorized: invalid or expired session")
        }
        if (code !in 200..299) {
            val errorStreamText = connection.errorStream?.bufferedReader()?.readText().orEmpty()
            connection.disconnect()
            val parsed = runCatching {
                val json = JSONObject(errorStreamText)
                json.optString("message").ifBlank {
                    json.optString("hint").ifBlank { json.optString("details") }
                }
            }.getOrNull()
            val errorDetails = parsed?.ifBlank { null } ?: errorStreamText.ifBlank { "HTTP $code" }
            error("Supabase GET $path failed: $errorDetails")
        }
        val body = connection.inputStream.bufferedReader().use { it.readText() }
        connection.disconnect()
        if (body.isBlank()) JSONArray() else JSONArray(body)
    }

    private suspend fun send(
        tableName: String,
        operation: String,
        payload: String,
        accessToken: String,
        userId: String,
        isRetry: Boolean = false,
        dependencyPath: Set<String> = emptySet(),
    ): Result<Unit> {
        var record = JSONObject(payload)
        if (operation != "delete") {
            record = hydrateUpsertRecord(tableName, record, userId)
            SyncPayloadFactory.validateRequiredFields(tableName, record)
        }
        if (tableName == "categories" && operation != "delete") {
            val parentValue = record.opt("parent_id")
            val localParentReference = when {
                parentValue == null || parentValue == JSONObject.NULL -> null
                parentValue.toString().isBlank() || parentValue.toString().equals("null", ignoreCase = true) -> null
                else -> parentValue.toString()
            }
            if (localParentReference != null) {
                val remoteIds = SyncCategoryIds.categoryIdsToRemote(
                    record.optString("id"),
                    localParentReference,
                    userId,
                )
                if (remoteIds.id in dependencyPath) {
                    return Result.failure(IllegalStateException("Circular category parent reference: ${remoteIds.id}"))
                }
                val localParentId = SyncCategoryIds.toLocal(localParentReference, userId) ?: localParentReference
                val localParent = categoryDao.getById(localParentId)
                if (localParent != null) {
                    val parentResult = send(
                        tableName = "categories",
                        operation = "upsert",
                        payload = SyncPayloadFactory.category(localParent, userId).toString(),
                        accessToken = accessToken,
                        userId = userId,
                        isRetry = isRetry,
                        dependencyPath = dependencyPath + remoteIds.id,
                    )
                    if (parentResult.isFailure) return parentResult
                } else {
                    val remoteParentId = SyncCategoryIds.toRemote(localParentReference, userId)
                    val remoteParent = fetchRemoteTable(
                        "categories?select=id&id=eq.${URLEncoder.encode(remoteParentId, "UTF-8")}",
                        accessToken,
                    ).getOrElse { return Result.failure(it) }
                    if (remoteParent.length() == 0) {
                        return Result.failure(
                            IllegalStateException("Category parent $localParentId is missing locally and remotely"),
                        )
                    }
                }
            }
        }
        when (tableName) {
            "categories" -> {
                record.put("id", SyncCategoryIds.toRemote(record.optString("id"), userId))
                if (!record.isNull("parent_id")) {
                    record.put("parent_id", SyncCategoryIds.toRemote(record.optString("parent_id"), userId))
                }
            }
            "transactions", "budgets" -> {
                if (!record.isNull("category_id")) {
                    record.put("category_id", SyncCategoryIds.toRemote(record.optString("category_id"), userId))
                }
            }
        }
        val recordId = record.optString("id")

        val isHardDelete = operation == "delete" && tableName == "budgets"
        val method = when {
            operation in listOf("insert", "update", "upsert") -> "POST"
            isHardDelete -> "DELETE"
            operation == "delete" -> "PATCH"
            else -> return Result.failure(IllegalArgumentException("Unknown operation: $operation"))
        }

        if (operation == "delete" && !isHardDelete) {
            record.put("deleted_at", formatIso(System.currentTimeMillis()))
        }
        if (!record.has("owner_id") && operation != "delete") {
            record.put("owner_id", userId)
        }

        val urlSuffix = if (operation == "delete") "&id=eq.$recordId" else ""
        val url = URL("${BuildConfig.SUPABASE_URL.trimEnd('/')}/rest/v1/$tableName?on_conflict=id$urlSuffix")

        return runCatching {
            val connection = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = method
                connectTimeout = 15_000
                readTimeout = 15_000
                doOutput = method == "POST" || method == "PATCH"
                setRequestProperty("apikey", BuildConfig.SUPABASE_ANON_KEY)
                setRequestProperty("Authorization", "Bearer $accessToken")
                setRequestProperty("Content-Type", "application/json")
                if (method == "POST") setRequestProperty("Prefer", "resolution=merge-duplicates")
                if (doOutput) {
                    outputStream.use { it.write(record.toString().toByteArray(StandardCharsets.UTF_8)) }
                }
            }
            val code = connection.responseCode
            if (code == 401 && !isRetry) {
                connection.disconnect()
                val refreshed = runBlocking { authRepository.refreshSession() }
                if (refreshed.isSuccess) {
                    val newSession = refreshed.getOrThrow()
                    return send(tableName, operation, payload, newSession.accessToken, userId, isRetry = true)
                }
                throw SecurityException("Sesi login berakhir (401). Silakan login ulang.")
            }
            if (code == 401) {
                connection.disconnect()
                throw SecurityException("Unauthorized: invalid or expired session")
            }
            if (code !in 200..299) {
                val errorStreamText = connection.errorStream?.bufferedReader()?.readText().orEmpty()
                connection.disconnect()
                val parsed = runCatching {
                    val json = JSONObject(errorStreamText)
                    json.optString("message").ifBlank {
                        json.optString("hint").ifBlank { json.optString("details") }
                    }
                }.getOrNull()
                val errorDetails = parsed?.ifBlank { null } ?: errorStreamText.ifBlank { "HTTP $code" }
                error("Gagal sinkron $tableName ($code): $errorDetails")
            }
            connection.disconnect()
        }
    }

    private suspend fun hydrateUpsertRecord(tableName: String, request: JSONObject, userId: String): JSONObject {
        val requestId = request.optString("id")
        return when (tableName) {
            "wallets" -> walletDao.getById(requestId)?.let(SyncPayloadFactory::wallet) ?: request
            "categories" -> {
                val localId = SyncCategoryIds.toLocal(requestId, userId) ?: requestId
                categoryDao.getById(localId)?.let { SyncPayloadFactory.category(it, userId) } ?: request
            }
            "transactions" -> transactionDao.getById(requestId)?.let(SyncPayloadFactory::transaction) ?: request
            "budgets" -> budgetDao.getById(requestId)?.let(SyncPayloadFactory::budget) ?: request
            else -> request
        }
    }

    private fun parseIso(iso: String): Long = runCatching {
        OffsetDateTime.parse(iso).toInstant().toEpochMilli()
    }.recoverCatching {
        Instant.parse(iso).toEpochMilli()
    }.getOrDefault(System.currentTimeMillis())

    private fun formatIso(epochMilli: Long): String =
        Instant.ofEpochMilli(epochMilli).toString()
}
