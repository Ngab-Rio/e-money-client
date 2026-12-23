package com.emoney.app.data.repository

import com.emoney.app.data.local.dao.BudgetDao
import com.emoney.app.data.local.entity.BudgetEntity
import com.emoney.app.domain.model.Budget
import com.emoney.app.domain.repository.BudgetRepository
import java.time.Instant
import java.util.UUID
import javax.inject.Inject
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class BudgetRepositoryImpl @Inject constructor(
    private val dao: BudgetDao,
    private val outbox: com.emoney.app.data.sync.OutboxWriter
) : BudgetRepository {
    override fun observeForMonth(periodMonth: String): Flow<List<Budget>> = dao.observeForMonth(periodMonth).map { list -> list.map { Budget(it.id, it.categoryId, it.periodMonth, it.amount) } }
    override suspend fun create(categoryId: String?, periodMonth: String, amount: Long) {
        val now = Instant.now().toEpochMilli()
        val id = UUID.randomUUID().toString()
        dao.insert(BudgetEntity(id, categoryId, periodMonth, amount, now, now))
        outbox.enqueue("budgets", "upsert", id, org.json.JSONObject().put("id", id).put("category_id", categoryId).put("period_month", periodMonth).put("amount", amount).put("created_at", java.time.Instant.ofEpochMilli(now).toString()).put("updated_at", java.time.Instant.ofEpochMilli(now).toString()))
    }
    override suspend fun updateAmount(id: String, amount: Long) {
        val now = Instant.now().toEpochMilli()
        dao.updateAmount(id, amount, now)
        outbox.enqueue("budgets", "upsert", id, org.json.JSONObject().put("id", id).put("amount", amount).put("updated_at", java.time.Instant.ofEpochMilli(now).toString()))
    }
    override suspend fun delete(id: String) {
        dao.delete(id)
        outbox.enqueue("budgets", "delete", id, org.json.JSONObject().put("id", id))
    }
}