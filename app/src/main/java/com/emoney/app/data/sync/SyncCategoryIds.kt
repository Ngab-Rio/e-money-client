package com.emoney.app.data.sync

import java.nio.charset.StandardCharsets
import java.util.UUID

object SyncCategoryIds {
    data class RemoteCategoryIds(val id: String, val parentId: String?)

    val defaultIds = listOf(
        "default-income-salary",
        "default-income-other",
        "default-expense-food",
        "default-expense-transport",
        "default-expense-bills",
        "default-expense-shopping",
        "default-expense-health",
        "default-expense-other",
        "default-expense-food-coffee",
    )

    fun toRemote(localId: String?, userId: String): String? {
        if (localId.isNullOrBlank() || localId.equals("null", ignoreCase = true)) return null
        return runCatching { UUID.fromString(localId).toString() }
            .getOrElse { stableUuid(userId, localId) }
    }

    fun toLocal(remoteId: String?, userId: String): String? {
        if (remoteId.isNullOrBlank() || remoteId.equals("null", ignoreCase = true)) return null
        return defaultIds.firstOrNull { stableUuid(userId, it) == remoteId } ?: remoteId
    }

    fun categoryIdsToRemote(categoryId: String, parentId: String?, userId: String) =
        RemoteCategoryIds(
            id = toRemote(categoryId, userId) ?: error("Category ID is required"),
            parentId = toRemote(parentId, userId),
        )

    private fun stableUuid(userId: String, localId: String): String = UUID.nameUUIDFromBytes(
        "$userId:$localId".toByteArray(StandardCharsets.UTF_8),
    ).toString()
}
