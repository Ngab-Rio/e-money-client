package com.emoney.app.data.sync

import com.emoney.app.data.local.entity.CategoryEntity
import com.emoney.app.data.local.entity.SyncOutboxEntity

object SyncOrdering {
    fun categoriesParentFirst(categories: List<CategoryEntity>): List<CategoryEntity> =
        categories.sortedBy { it.parentId != null }

    fun outboxParentFirst(entries: List<SyncOutboxEntity>): List<SyncOutboxEntity> =
        entries.sortedWith(
            compareBy<SyncOutboxEntity>(
                { tablePriority(it.tableName) },
                { it.tableName == "categories" && hasParentId(it.payload) },
                { it.createdAt },
            ),
        )

    private fun tablePriority(tableName: String): Int = when (tableName) {
        "wallets" -> 0
        "categories" -> 1
        "transactions" -> 2
        "budgets" -> 3
        else -> 4
    }

    private fun hasParentId(payload: String): Boolean =
        PARENT_ID_PATTERN.containsMatchIn(payload)

    private val PARENT_ID_PATTERN = Regex("\\\"parent_id\\\"\\s*:\\s*\\\"[^\\\"]+\\\"")
}
