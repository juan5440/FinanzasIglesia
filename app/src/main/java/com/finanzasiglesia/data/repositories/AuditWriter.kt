package com.finanzasiglesia.data.repositories

import com.finanzasiglesia.data.dao.AuditDao
import com.finanzasiglesia.data.entities.AuditLogEntity
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

inline fun <reified T> Json.encodeAudit(value: T?): String? =
    value?.let { encodeToString(it) }

@Singleton
class AuditWriter @Inject constructor(
    private val auditDao: AuditDao,
    private val json: Json
) {
    suspend fun log(
        churchId: String,
        userId: String?,
        departmentId: String?,
        action: String,
        entityType: String,
        entityId: String,
        beforeJson: String? = null,
        afterJson: String? = null,
        reason: String? = null,
        now: Long = System.currentTimeMillis()
    ) {
        auditDao.insert(
            AuditLogEntity(
                id = UUID.randomUUID().toString(),
                churchId = churchId,
                userId = userId,
                departmentId = departmentId,
                action = action,
                entityType = entityType,
                entityId = entityId,
                beforeJson = beforeJson,
                afterJson = afterJson,
                reason = reason,
                createdAt = now
            )
        )
    }

    @Suppress("unused")
    fun pretty(jsonString: String?): String? {
        if (jsonString.isNullOrBlank()) return null
        return try {
            json.encodeToString(kotlinx.serialization.json.JsonElement.serializer(), json.parseToJsonElement(jsonString))
        } catch (_: Exception) {
            jsonString
        }
    }
}
