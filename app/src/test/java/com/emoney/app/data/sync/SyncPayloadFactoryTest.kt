package com.emoney.app.data.sync

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SyncPayloadFactoryTest {
    @Test
    fun `partial wallet update identifies missing not-null name`() {
        val missing = SyncPayloadFactory.missingRequiredFields(
            tableName = "wallets",
            presentFields = setOf("id", "type", "currency", "initial_balance"),
        )

        assertEquals(listOf("name"), missing)
    }

    @Test
    fun `complete wallet snapshot passes required field contract`() {
        val missing = SyncPayloadFactory.missingRequiredFields(
            tableName = "wallets",
            presentFields = setOf("id", "name", "type", "currency", "initial_balance"),
        )

        assertTrue(missing.isEmpty())
    }

    @Test
    fun `budget update requires period month along with amount`() {
        val missing = SyncPayloadFactory.missingRequiredFields(
            tableName = "budgets",
            presentFields = setOf("id", "amount"),
        )

        assertEquals(listOf("period_month"), missing)
    }
}