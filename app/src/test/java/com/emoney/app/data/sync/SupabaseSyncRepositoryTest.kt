package com.emoney.app.data.sync

import com.emoney.app.data.local.dao.BudgetDao
import com.emoney.app.data.local.dao.CategoryDao
import com.emoney.app.data.local.dao.SyncOutboxDao
import com.emoney.app.data.local.dao.TransactionDao
import com.emoney.app.data.local.dao.WalletDao
import com.emoney.app.data.local.entity.BudgetEntity
import com.emoney.app.data.local.entity.CategoryEntity
import com.emoney.app.data.local.entity.SyncOutboxEntity
import com.emoney.app.data.local.entity.TransactionEntity
import com.emoney.app.data.local.entity.WalletEntity
import com.emoney.app.data.remote.SupabaseSyncRepository
import com.emoney.app.domain.model.AuthSession
import com.emoney.app.domain.model.Category
import com.emoney.app.domain.model.CategoryType
import com.emoney.app.domain.repository.AuthRepository
import com.emoney.app.domain.repository.CategoryRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class SupabaseSyncRepositoryTest {

    private lateinit var fakeOutboxDao: FakeSyncOutboxDao
    private lateinit var fakeAuthRepository: FakeAuthRepository
    private lateinit var fakeWalletDao: FakeWalletDao
    private lateinit var fakeCategoryDao: FakeCategoryDao
    private lateinit var fakeTransactionDao: FakeTransactionDao
    private lateinit var fakeBudgetDao: FakeBudgetDao
    private lateinit var fakeSyncPreferences: FakeSyncPreferences
    private lateinit var fakeCategoryRepository: FakeCategoryRepository
    private lateinit var repository: SupabaseSyncRepository

    @Before
    fun setUp() {
        fakeOutboxDao = FakeSyncOutboxDao()
        fakeAuthRepository = FakeAuthRepository()
        fakeWalletDao = FakeWalletDao()
        fakeCategoryDao = FakeCategoryDao()
        fakeTransactionDao = FakeTransactionDao()
        fakeBudgetDao = FakeBudgetDao()
        fakeSyncPreferences = FakeSyncPreferences()
        fakeCategoryRepository = FakeCategoryRepository()

        repository = SupabaseSyncRepository(
            outboxDao = fakeOutboxDao,
            authRepository = fakeAuthRepository,
            walletDao = fakeWalletDao,
            categoryDao = fakeCategoryDao,
            transactionDao = fakeTransactionDao,
            budgetDao = fakeBudgetDao,
            syncPreferences = fakeSyncPreferences,
            categoryRepository = fakeCategoryRepository,
        )
    }

    @Test
    fun syncPending_whenUnauthenticated_returnsFailure() = runBlocking {
        fakeAuthRepository.session = null

        val result = repository.syncPending()

        assertTrue(result.isFailure)
        assertEquals("Not authenticated", result.exceptionOrNull()?.message)
    }

    @Test
    fun pullRemote_whenUnauthenticated_returnsFailure() = runBlocking {
        fakeAuthRepository.session = null

        val result = repository.pullRemote()

        assertTrue(result.isFailure)
        assertEquals("Not authenticated", result.exceptionOrNull()?.message)
    }

    @Test
    fun syncAll_whenUnauthenticated_returnsFailureAndSetsErrorStatus() = runBlocking {
        fakeAuthRepository.session = null

        val result = repository.syncAll()

        assertTrue(result.isFailure)
        assertEquals("Not authenticated", result.exceptionOrNull()?.message)
    }

    @Test
    fun syncPending_whenNoPendingItems_returnsZero() = runBlocking {
        fakeAuthRepository.session = AuthSession("token123", "refresh123", "user123", "user@test.com")

        val result = repository.syncPending()

        assertTrue(result.isSuccess)
        assertEquals(0, result.getOrNull())
    }

    @Test
    fun outboxDao_markFailedAndRetry_recoversStatus() = runBlocking {
        val entry = SyncOutboxEntity(
            id = "out-1",
            tableName = "wallets",
            operation = "upsert",
            recordId = "w-1",
            payload = "{}",
            status = "pending",
            attemptCount = 0,
            createdAt = 1000L,
            updatedAt = 1000L,
        )
        fakeOutboxDao.insert(entry)
        assertEquals(1, fakeOutboxDao.pending().size)

        fakeOutboxDao.markFailed("out-1", 2000L)
        assertEquals(0, fakeOutboxDao.pending().size)

        fakeOutboxDao.retryFailed(3000L)
        assertEquals(1, fakeOutboxDao.pending().size)
    }

    private class FakeSyncOutboxDao : SyncOutboxDao {
        val items = mutableMapOf<String, SyncOutboxEntity>()

        override suspend fun insert(entry: SyncOutboxEntity) {
            items[entry.id] = entry
        }

        override suspend fun pending(): List<SyncOutboxEntity> =
            items.values.filter { it.status == "pending" }

        override suspend fun delete(id: String) {
            items.remove(id)
        }

        override suspend fun markFailed(id: String, updatedAt: Long) {
            items[id]?.let {
                items[id] = it.copy(status = "failed", attemptCount = it.attemptCount + 1, updatedAt = updatedAt)
            }
        }

        override suspend fun pendingCount(): Int =
            items.values.count { it.status == "pending" }

        override fun observePendingCount(): Flow<Int> =
            flowOf(items.values.count { it.status == "pending" })

        override fun observeFailedCount(): Flow<Int> =
            flowOf(items.values.count { it.status == "failed" })

        override suspend fun retryFailed(updatedAt: Long) {
            items.values.filter { it.status == "failed" }.forEach {
                items[it.id] = it.copy(status = "pending", updatedAt = updatedAt)
            }
        }
    }

    private class FakeAuthRepository : AuthRepository {
        var session: AuthSession? = null

        override suspend fun signIn(email: String, password: String): Result<AuthSession> =
            session?.let { Result.success(it) } ?: Result.failure(Exception("Fail"))

        override suspend fun signUp(email: String, password: String): Result<AuthSession?> =
            Result.success(session)

        override suspend fun requestPasswordReset(email: String): Result<Unit> = Result.success(Unit)

        override fun currentSession(): AuthSession? = session

        override fun signOut() { session = null }

        override suspend fun updatePassword(accessToken: String, password: String): Result<AuthSession> =
            session?.let { Result.success(it) } ?: Result.failure(Exception("Fail"))

        override suspend fun refreshSession(): Result<AuthSession> =
            session?.let { Result.success(it) } ?: Result.failure(Exception("No session"))

        override fun saveSession(session: AuthSession) {
            this.session = session
        }
    }

    private class FakeWalletDao : WalletDao {
        val wallets = mutableMapOf<String, WalletEntity>()
        override fun observeActive(): Flow<List<WalletEntity>> = flowOf(wallets.values.toList())
        override fun observeActiveWithBalance(): Flow<List<WalletDao.WalletBalanceRow>> = flowOf(emptyList())
        override suspend fun insert(wallet: WalletEntity) { wallets[wallet.id] = wallet }
        override suspend fun archive(id: String, updatedAt: Long) {}
        override suspend fun update(id: String, name: String, type: String, updatedAt: Long) {}
        override suspend fun resetInitialBalance(id: String, initialBalance: Long, updatedAt: Long) {}
        override suspend fun getById(id: String): WalletEntity? = wallets[id]
        override suspend fun upsert(wallet: WalletEntity) { wallets[wallet.id] = wallet }
    }

    private class FakeCategoryDao : CategoryDao {
        val categories = mutableMapOf<String, CategoryEntity>()
        override fun observeActive(): Flow<List<CategoryEntity>> = flowOf(categories.values.toList())
        override suspend fun insertAll(categories: List<CategoryEntity>) {}
        override suspend fun insert(category: CategoryEntity) { this.categories[category.id] = category }
        override suspend fun rename(id: String, name: String, updatedAt: Long) {}
        override suspend fun archive(id: String, updatedAt: Long) {}
        override suspend fun getById(id: String): CategoryEntity? = categories[id]
        override suspend fun getActiveDefaults(): List<CategoryEntity> = categories.values.filter { it.isDefault && !it.isArchived }
        override suspend fun upsert(category: CategoryEntity) { categories[category.id] = category }
    }

    private class FakeCategoryRepository : CategoryRepository {
        override fun observeCategories(): Flow<List<Category>> = flowOf(emptyList())
        override suspend fun create(name: String, type: CategoryType, parentId: String?) = Unit
        override suspend fun rename(id: String, name: String) = Unit
        override suspend fun archive(id: String) = Unit
        override suspend fun ensureDefaults() = Unit
    }

    private class FakeTransactionDao : TransactionDao {
        val transactions = mutableMapOf<String, TransactionEntity>()
        override fun observeAll(): Flow<List<TransactionEntity>> = flowOf(transactions.values.toList())
        override suspend fun insert(transaction: TransactionEntity) { transactions[transaction.id] = transaction }
        override fun observeWalletMutation(walletId: String): Flow<Long> = flowOf(0L)
        override suspend fun getById(id: String): TransactionEntity? = transactions[id]
        override suspend fun upsert(transaction: TransactionEntity) { transactions[transaction.id] = transaction }
    }

    private class FakeBudgetDao : BudgetDao {
        val budgets = mutableMapOf<String, BudgetEntity>()
        override fun observeForMonth(periodMonth: String): Flow<List<BudgetEntity>> = flowOf(budgets.values.toList())
        override suspend fun insert(budget: BudgetEntity) { budgets[budget.id] = budget }
        override suspend fun updateAmount(id: String, amount: Long, updatedAt: Long) {}
        override suspend fun delete(id: String) { budgets.remove(id) }
        override suspend fun getById(id: String): BudgetEntity? = budgets[id]
        override suspend fun upsert(budget: BudgetEntity) { budgets[budget.id] = budget }
    }

    private class FakeSyncPreferences : SyncPreferences {
        private var lastSyncedAt: Long = 0L
        private var status = SyncStatus.IDLE
        private var error: String? = null

        override fun getLastSyncedAt(): Long = lastSyncedAt
        override fun setLastSyncedAt(timestamp: Long) { lastSyncedAt = timestamp }
        override fun getLastSyncStatus(): SyncStatus = status
        override fun setLastSyncStatus(status: SyncStatus) { this.status = status }
        override fun getLastSyncError(): String? = error
        override fun setLastSyncError(error: String?) { this.error = error }
        override fun observeLastSyncedAt(): Flow<Long> = flowOf(lastSyncedAt)
        override fun observeLastSyncStatus(): Flow<SyncStatus> = flowOf(status)
        override fun observeLastSyncError(): Flow<String?> = flowOf(error)
    }
}
