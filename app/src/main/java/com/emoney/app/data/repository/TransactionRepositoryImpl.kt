package com.emoney.app.data.repository

import com.emoney.app.data.local.dao.TransactionDao
import com.emoney.app.data.local.entity.TransactionEntity
import com.emoney.app.domain.model.Transaction
import com.emoney.app.domain.model.TransactionType
import com.emoney.app.domain.repository.TransactionRepository
import java.time.Instant
import java.util.UUID
import javax.inject.Inject
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class TransactionRepositoryImpl @Inject constructor(
    private val dao: TransactionDao,
    private val outbox: com.emoney.app.data.sync.OutboxWriter,
) : TransactionRepository {
    override fun observeTransactions(): Flow<List<Transaction>> = dao.observeAll().map { list -> list.map { it.toDomain() } }

    override suspend fun create(type: TransactionType, amount: Long, walletId: String, categoryId: String?, note: String?, toWalletId: String?) {
        val now = Instant.now().toEpochMilli()
        val id = UUID.randomUUID().toString()
        val entity = TransactionEntity(id, type.name.lowercase(), amount, walletId, categoryId, toWalletId, note?.trim()?.ifBlank { null }, now, now)
        dao.insert(entity)
        outbox.enqueue("transactions", "upsert", id, org.json.JSONObject().put("id", id).put("type", entity.type).put("amount", amount).put("wallet_id", walletId).put("category_id", categoryId).put("to_wallet_id", toWalletId).put("note", entity.note).put("occurred_at", java.time.Instant.ofEpochMilli(now).toString()).put("created_at", java.time.Instant.ofEpochMilli(now).toString()))
    }

    private fun TransactionEntity.toDomain() = Transaction(id, TransactionType.valueOf(type.uppercase()), amount, walletId, categoryId, toWalletId, note, occurredAt)
}