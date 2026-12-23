package com.emoney.app.data.sync

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.UUID

class SyncCategoryIdsTest {
    @Test
    fun `legacy default id maps to stable valid uuid per owner`() {
        val first = SyncCategoryIds.toRemote("default-income-salary", "owner-a")
        val second = SyncCategoryIds.toRemote("default-income-salary", "owner-a")

        assertEquals(first, second)
        assertTrue(runCatching { UUID.fromString(first) }.isSuccess)
    }

    @Test
    fun `different owners receive different default category ids`() {
        assertNotEquals(
            SyncCategoryIds.toRemote("default-income-salary", "owner-a"),
            SyncCategoryIds.toRemote("default-income-salary", "owner-b"),
        )
    }

    @Test
    fun `uuid category id is preserved`() {
        val id = "f77a3146-e101-4f13-a810-555a138f371a"
        assertEquals(id, SyncCategoryIds.toRemote(id, "owner-a"))
    }

    @Test
    fun `remote default id maps back to legacy local id`() {
        val remote = SyncCategoryIds.toRemote("default-expense-food", "owner-a")
        assertEquals("default-expense-food", SyncCategoryIds.toLocal(remote, "owner-a"))
    }

    @Test
    fun `all built in category ids map to valid uuids`() {
        SyncCategoryIds.defaultIds.forEach { localId ->
            val remoteId = SyncCategoryIds.toRemote(localId, "owner-a")
            assertTrue("$localId did not map to a UUID", runCatching { UUID.fromString(remoteId) }.isSuccess)
        }
    }

    @Test
    fun `built in subcategory parent maps to same remote id as parent category`() {
        val localParent = "default-expense-food"
        val localChild = "default-expense-food-coffee"
        val remoteParent = SyncCategoryIds.categoryIdsToRemote(localParent, null, "owner-a")
        val remoteChild = SyncCategoryIds.categoryIdsToRemote(localChild, localParent, "owner-a")

        assertEquals(remoteParent.id, remoteChild.parentId)
        assertNotEquals(remoteParent.id, remoteChild.id)
        assertEquals(localParent, SyncCategoryIds.toLocal(remoteChild.parentId, "owner-a"))
        assertEquals(localChild, SyncCategoryIds.toLocal(remoteChild.id, "owner-a"))
    }

    @Test
    fun `nullable category remains null`() {
        assertNull(SyncCategoryIds.toRemote(null, "owner-a"))
    }

    @Test
    fun `literal null is never converted into a UUID`() {
        assertNull(SyncCategoryIds.toRemote("null", "owner-a"))
        assertNull(SyncCategoryIds.toLocal("null", "owner-a"))
    }
}
