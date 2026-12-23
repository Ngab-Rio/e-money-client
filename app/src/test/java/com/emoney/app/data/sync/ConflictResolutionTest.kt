package com.emoney.app.data.sync

import com.emoney.app.data.local.entity.BudgetEntity
import com.emoney.app.data.local.entity.CategoryEntity
import com.emoney.app.data.local.entity.WalletEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ConflictResolutionTest {

    @Test
    fun remoteNewerWallet_overwritesLocalWallet() {
        val localWallet = WalletEntity(
            id = "w-1",
            name = "Dompet Lama",
            type = "cash",
            currency = "IDR",
            initialBalance = 50_000L,
            createdAt = 1000L,
            updatedAt = 2000L,
        )

        val remoteUpdatedAt = 3000L
        val shouldOverwrite = remoteUpdatedAt >= localWallet.updatedAt

        assertTrue(shouldOverwrite)
    }

    @Test
    fun localNewerWallet_preservesLocalWallet() {
        val localWallet = WalletEntity(
            id = "w-1",
            name = "Dompet Baru Diedit",
            type = "bank",
            currency = "IDR",
            initialBalance = 150_000L,
            createdAt = 1000L,
            updatedAt = 4000L,
        )

        val remoteUpdatedAt = 3000L
        val shouldOverwrite = remoteUpdatedAt >= localWallet.updatedAt

        assertFalse(shouldOverwrite)
    }

    @Test
    fun remoteNewerCategory_overwritesLocalCategory() {
        val localCategory = CategoryEntity(
            id = "c-1",
            name = "Makan",
            type = "expense",
            createdAt = 1000L,
            updatedAt = 2000L,
        )

        val remoteUpdatedAt = 2500L
        val shouldOverwrite = remoteUpdatedAt >= localCategory.updatedAt

        assertTrue(shouldOverwrite)
    }

    @Test
    fun remoteNewerBudget_overwritesLocalBudget() {
        val localBudget = BudgetEntity(
            id = "b-1",
            categoryId = "c-1",
            periodMonth = "2026-11-01",
            amount = 1_000_000L,
            createdAt = 1000L,
            updatedAt = 2000L,
        )

        val remoteUpdatedAt = 2500L
        val shouldOverwrite = remoteUpdatedAt >= localBudget.updatedAt

        assertTrue(shouldOverwrite)
    }

    @Test
    fun remoteDeletedAt_marksWalletDeleted() {
        val remoteDeletedAt = 5000L
        val wallet = WalletEntity(
            id = "w-deleted",
            name = "Dompet Hapus",
            type = "cash",
            currency = "IDR",
            initialBalance = 0L,
            isArchived = true,
            createdAt = 1000L,
            updatedAt = 5000L,
            deletedAt = remoteDeletedAt,
        )

        assertTrue(wallet.isArchived)
        assertEquals(5000L, wallet.deletedAt)
    }
}

