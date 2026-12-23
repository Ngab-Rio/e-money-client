package com.emoney.app.data.repository

import com.emoney.app.data.local.dao.WalletDao
import com.emoney.app.data.local.entity.WalletEntity
import com.emoney.app.domain.model.Wallet
import com.emoney.app.domain.model.WalletType
import com.emoney.app.domain.repository.WalletRepository
import java.time.Instant
import java.util.UUID
import javax.inject.Inject
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class WalletRepositoryImpl @Inject constructor(
    private val walletDao: WalletDao,
    private val outbox: com.emoney.app.data.sync.OutboxWriter,
) : WalletRepository {

    override fun observeWallets(): Flow<List<Wallet>> =
        walletDao.observeActiveWithBalance().map { rows -> rows.map { it.toDomain() } }

    override suspend fun createWallet(name: String, type: WalletType, initialBalance: Long) {
        val now = Instant.now().toEpochMilli()
        val id = UUID.randomUUID().toString()
        val entity = WalletEntity(
            id = id,
            name = name.trim(),
            type = type.name.lowercase(),
            currency = DEFAULT_CURRENCY,
            initialBalance = initialBalance,
            createdAt = now,
            updatedAt = now,
        )
        walletDao.insert(entity)
        outbox.enqueue(
            "wallets",
            "upsert",
            id,
            org.json.JSONObject()
                .put("id", id)
                .put("name", entity.name)
                .put("type", entity.type)
                .put("currency", entity.currency)
                .put("initial_balance", entity.initialBalance)
                .put("is_archived", false)
                .put("created_at", java.time.Instant.ofEpochMilli(now).toString())
                .put("updated_at", java.time.Instant.ofEpochMilli(now).toString()),
        )
    }

    override suspend fun archiveWallet(id: String) {
        val now = Instant.now().toEpochMilli()
        walletDao.archive(id, now)
        outbox.enqueue(
            "wallets",
            "upsert",
            id,
            org.json.JSONObject()
                .put("id", id)
                .put("is_archived", true)
                .put("updated_at", java.time.Instant.ofEpochMilli(now).toString()),
        )
    }

    override suspend fun updateWallet(id: String, name: String, type: WalletType) {
        val now = Instant.now().toEpochMilli()
        walletDao.update(id, name.trim(), type.name.lowercase(), now)
        outbox.enqueue(
            "wallets",
            "upsert",
            id,
            org.json.JSONObject()
                .put("id", id)
                .put("name", name.trim())
                .put("type", type.name.lowercase())
                .put("updated_at", java.time.Instant.ofEpochMilli(now).toString()),
        )
    }

    override suspend fun resetInitialBalance(id: String, initialBalance: Long) {
        val now = Instant.now().toEpochMilli()
        walletDao.resetInitialBalance(id, initialBalance, now)
        outbox.enqueue(
            "wallets",
            "upsert",
            id,
            org.json.JSONObject()
                .put("id", id)
                .put("initial_balance", initialBalance)
                .put("updated_at", java.time.Instant.ofEpochMilli(now).toString()),
        )
    }

    private fun WalletEntity.toDomain(): Wallet = Wallet(
        id = id,
        name = name,
        type = WalletType.fromStorage(type),
        currency = currency,
        initialBalance = initialBalance,
        balance = initialBalance,
        isArchived = isArchived,
    )

    private fun com.emoney.app.data.local.dao.WalletDao.WalletBalanceRow.toDomain(): Wallet = Wallet(
        id = id,
        name = name,
        type = WalletType.fromStorage(type),
        currency = currency,
        initialBalance = initialBalance,
        balance = balance,
        isArchived = isArchived,
    )

    private companion object {
        const val DEFAULT_CURRENCY = "IDR"
    }
}
