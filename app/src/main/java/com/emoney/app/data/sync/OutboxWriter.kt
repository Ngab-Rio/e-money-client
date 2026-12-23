package com.emoney.app.data.sync

import com.emoney.app.data.local.dao.SyncOutboxDao
import com.emoney.app.data.local.entity.SyncOutboxEntity
import java.util.UUID
import javax.inject.Inject
import org.json.JSONObject

class OutboxWriter @Inject constructor(private val dao: SyncOutboxDao) {
    suspend fun enqueue(tableName: String, operation: String, recordId: String, payload: JSONObject) {
        val now = System.currentTimeMillis()
        dao.insert(
            SyncOutboxEntity(
                id = "$tableName:$recordId:$operation:${UUID.randomUUID()}",
                tableName = tableName,
                operation = operation,
                recordId = recordId,
                payload = payload.toString(),
                createdAt = now,
                updatedAt = now,
            ),
        )
    }
}
