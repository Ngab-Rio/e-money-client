package com.emoney.app.data.sync

import com.emoney.app.data.local.entity.CategoryEntity
import com.emoney.app.data.local.entity.SyncOutboxEntity
import org.junit.Assert.assertEquals
import org.junit.Test

class SyncOrderingTest {
    @Test
    fun `default categories are ordered parent before child`() {
        val child = category("child", "parent")
        val parent = category("parent", null)

        assertEquals(listOf("parent", "child"), SyncOrdering.categoriesParentFirst(listOf(child, parent)).map { it.id })
    }

    @Test
    fun `outbox sends parent category before child and FK dependent records`() {
        val child = outbox("child", "categories", 1, "parent")
        val parent = outbox("parent", "categories", 99, null)
        val transaction = outbox("transaction", "transactions", 0, null)
        val budget = outbox("budget", "budgets", 0, null)

        assertEquals(
            listOf("parent", "child", "transaction", "budget"),
            SyncOrdering.outboxParentFirst(listOf(transaction, child, budget, parent)).map { it.id },
        )
    }

    private fun category(id: String, parentId: String?) = CategoryEntity(
        id = id,
        name = id,
        type = "expense",
        parentId = parentId,
        isDefault = true,
        createdAt = 1,
        updatedAt = 1,
    )

    private fun outbox(id: String, table: String, createdAt: Long, parentId: String?) = SyncOutboxEntity(
        id = id,
        tableName = table,
        operation = "upsert",
        recordId = id,
        payload = if (parentId == null) "{}" else "{\"parent_id\":\"$parentId\"}",
        createdAt = createdAt,
        updatedAt = createdAt,
    )
}
