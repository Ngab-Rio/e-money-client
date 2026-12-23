package com.emoney.app.data.sync

import com.emoney.app.data.local.entity.BudgetEntity
import com.emoney.app.data.local.entity.CategoryEntity
import com.emoney.app.data.local.entity.TransactionEntity
import com.emoney.app.data.local.entity.WalletEntity
import java.time.Instant
import org.json.JSONObject

object SyncPayloadFactory {
    fun wallet(wallet: WalletEntity): JSONObject = JSONObject()
        .put("id", wallet.id)
        .put("name", wallet.name)
        .put("type", wallet.type)
        .put("currency", wallet.currency)
        .put("initial_balance", wallet.initialBalance)
        .put("color", wallet.color ?: JSONObject.NULL)
        .put("icon", wallet.icon ?: JSONObject.NULL)
        .put("is_archived", wallet.isArchived)
        .put("created_at", formatIso(wallet.createdAt))
        .put("updated_at", formatIso(wallet.updatedAt))
        .put("deleted_at", wallet.deletedAt?.let(::formatIso) ?: JSONObject.NULL)

    fun category(category: CategoryEntity, userId: String): JSONObject {
        val ids = SyncCategoryIds.categoryIdsToRemote(category.id, category.parentId, userId)
        return JSONObject()
            .put("id", ids.id)
            .put("owner_id", userId)
            .put("name", category.name)
            .put("type", category.type)
            .put("parent_id", ids.parentId ?: JSONObject.NULL)
            .put("icon", category.icon)
            .put("color", category.color)
            .put("is_default", category.isDefault)
            .put("is_archived", category.isArchived)
            .put("created_at", formatIso(category.createdAt))
            .put("updated_at", formatIso(category.updatedAt))
    }

    fun transaction(transaction: TransactionEntity): JSONObject = JSONObject()
        .put("id", transaction.id)
        .put("type", transaction.type)
        .put("amount", transaction.amount)
        .put("wallet_id", transaction.walletId)
        .put("category_id", transaction.categoryId ?: JSONObject.NULL)
        .put("to_wallet_id", transaction.toWalletId ?: JSONObject.NULL)
        .put("note", transaction.note ?: JSONObject.NULL)
        .put("occurred_at", formatIso(transaction.occurredAt))
        .put("created_at", formatIso(transaction.createdAt))

    fun budget(budget: BudgetEntity): JSONObject = JSONObject()
        .put("id", budget.id)
        .put("category_id", budget.categoryId ?: JSONObject.NULL)
        .put("period_month", if (budget.periodMonth.length == 7) "${budget.periodMonth}-01" else budget.periodMonth)
        .put("amount", budget.amount)
        .put("created_at", formatIso(budget.createdAt))
        .put("updated_at", formatIso(budget.updatedAt))

    fun validateRequiredFields(tableName: String, record: JSONObject) {
        val missing = missingRequiredFields(
            tableName = tableName,
            presentFields = record.keys().asSequence().toSet(),
            nullFields = requiredKeys(tableName).filterTo(mutableSetOf()) {
                record.isNull(it) || record.optString(it).isBlank()
            },
        )
        require(missing.isEmpty()) {
            "Incomplete $tableName upsert for id=${record.optString("id")}; missing required fields: ${missing.joinToString()}"
        }
    }

    fun missingRequiredFields(
        tableName: String,
        presentFields: Set<String>,
        nullFields: Set<String> = emptySet(),
    ): List<String> = requiredKeys(tableName).filter { it !in presentFields || it in nullFields }

    private fun requiredKeys(tableName: String): List<String> = when (tableName) {
        "wallets" -> listOf("id", "name", "type", "currency", "initial_balance")
        "categories" -> listOf("id", "name", "type")
        "transactions" -> listOf("id", "type", "amount", "wallet_id", "occurred_at")
        "budgets" -> listOf("id", "period_month", "amount")
        else -> emptyList()
    }

    private fun formatIso(epochMillis: Long): String = Instant.ofEpochMilli(epochMillis).toString()
}
