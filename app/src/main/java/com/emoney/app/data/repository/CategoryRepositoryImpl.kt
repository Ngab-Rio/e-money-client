package com.emoney.app.data.repository

import com.emoney.app.data.local.dao.CategoryDao
import com.emoney.app.data.local.entity.CategoryEntity
import com.emoney.app.domain.model.Category
import com.emoney.app.domain.model.CategoryType
import com.emoney.app.domain.repository.CategoryRepository
import java.time.Instant
import java.util.UUID
import javax.inject.Inject
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart

class CategoryRepositoryImpl @Inject constructor(
    private val dao: CategoryDao,
    private val outbox: com.emoney.app.data.sync.OutboxWriter,
) : CategoryRepository {
    override fun observeCategories(): Flow<List<Category>> = dao.observeActive()
        .onStart { dao.insertAll(defaults()) }
        .map { list -> list.map { it.toDomain() } }

    override suspend fun create(name: String, type: CategoryType, parentId: String?) {
        val now = Instant.now().toEpochMilli()
        val id = UUID.randomUUID().toString()
        dao.insert(CategoryEntity(id, name.trim(), type.name.lowercase(), parentId, createdAt = now, updatedAt = now))
        outbox.enqueue("categories", "upsert", id, org.json.JSONObject().put("id", id).put("name", name.trim()).put("type", type.name.lowercase()).put("parent_id", parentId).put("is_archived", false).put("created_at", java.time.Instant.ofEpochMilli(now).toString()).put("updated_at", java.time.Instant.ofEpochMilli(now).toString()))
    }

    override suspend fun rename(id: String, name: String) {
        val now = Instant.now().toEpochMilli()
        dao.rename(id, name.trim(), now)
        outbox.enqueue("categories", "upsert", id, org.json.JSONObject().put("id", id).put("name", name.trim()).put("updated_at", java.time.Instant.ofEpochMilli(now).toString()))
    }
    override suspend fun archive(id: String) {
        val now = Instant.now().toEpochMilli()
        dao.archive(id, now)
        outbox.enqueue("categories", "upsert", id, org.json.JSONObject().put("id", id).put("is_archived", true).put("updated_at", java.time.Instant.ofEpochMilli(now).toString()))
    }

    override suspend fun ensureDefaults() {
        dao.insertAll(defaults())
    }

    private fun CategoryEntity.toDomain() = Category(id, name, CategoryType.valueOf(type.uppercase()), parentId, icon, color, isDefault)

    private fun defaults(): List<CategoryEntity> {
        val now = Instant.now().toEpochMilli()
        fun c(id: String, name: String, type: CategoryType, parent: String? = null) = CategoryEntity(id, name, type.name.lowercase(), parent, isDefault = true, createdAt = now, updatedAt = now)
        return listOf(
            c("default-income-salary", "Gaji", CategoryType.INCOME),
            c("default-income-other", "Pemasukan lain", CategoryType.INCOME),
            c("default-expense-food", "Makanan", CategoryType.EXPENSE),
            c("default-expense-transport", "Transportasi", CategoryType.EXPENSE),
            c("default-expense-bills", "Tagihan", CategoryType.EXPENSE),
            c("default-expense-shopping", "Belanja", CategoryType.EXPENSE),
            c("default-expense-health", "Kesehatan", CategoryType.EXPENSE),
            c("default-expense-other", "Lainnya", CategoryType.EXPENSE),
            c("default-expense-food-coffee", "Kopi", CategoryType.EXPENSE, "default-expense-food"),
        )
    }
}