package com.finanzasiglesia.data.synchronization

import com.finanzasiglesia.data.entities.DepartmentMemberEntity
import com.finanzasiglesia.data.entities.ReceiptEntity
import com.finanzasiglesia.data.entities.UserEntity
import kotlinx.serialization.Serializable

/** Tipos de entidad sincronizable. Las tablas estáticas y las de control local no se sincronizan. */
object SyncEntityType {
    const val CHURCH = "IGLESIA"
    const val USER = "USUARIO"
    const val DEPARTMENT = "DEPARTAMENTO"
    const val FUND = "FONDO"
    const val CATEGORY = "CATEGORIA"
    const val PERIOD = "PERIODO"
    const val TRANSACTION = "MOVIMIENTO"
    const val RECEIPT = "COMPROBANTE"
    const val AUDIT_LOG = "AUDITORIA"

    /** Orden de aplicación para respetar llaves foráneas. */
    val APPLY_ORDER = listOf(CHURCH, USER, DEPARTMENT, CATEGORY, FUND, PERIOD, TRANSACTION, RECEIPT, AUDIT_LOG)

    fun label(type: String): String = when (type) {
        CHURCH -> "Iglesia"
        USER -> "Usuario"
        DEPARTMENT -> "Departamento"
        FUND -> "Fondo"
        CATEGORY -> "Categoría"
        PERIOD -> "Período financiero"
        TRANSACTION -> "Movimiento"
        RECEIPT -> "Comprobante"
        AUDIT_LOG -> "Registro de auditoría"
        else -> type
    }
}

@Serializable
data class UserSyncPayload(
    val user: UserEntity,
    val permissions: List<String>
)

@Serializable
data class DepartmentSyncPayload(
    val department: com.finanzasiglesia.data.entities.DepartmentEntity,
    val members: List<DepartmentMemberEntity>
)

@Serializable
data class ReceiptSyncPayload(
    val receipt: ReceiptEntity,
    /** Contenido original del comprobante codificado en Base64; viaja cifrado dentro del canal. */
    val contentBase64: String
)

/** Registro autocontenido: el hash es SHA-256 del JSON canónico en [payload]. */
@Serializable
data class SyncRecord(
    val entityType: String,
    val entityId: String,
    val updatedAt: Long,
    val hash: String,
    val payload: String
) {
    val key: String get() = recordKey(entityType, entityId)
}

fun recordKey(entityType: String, entityId: String): String = "$entityType|$entityId"

@Serializable
data class SyncEnvelope(
    val protocolVersion: Int,
    val churchId: String,
    val deviceId: String,
    val deviceName: String,
    val sentAt: Long,
    val records: List<SyncRecord>
)

@Serializable
data class HandshakeHello(
    val protocolVersion: Int,
    val churchId: String,
    val deviceId: String,
    val deviceName: String
)

@Serializable
data class HandshakeChallenge(
    val saltBase64: String,
    val hostDeviceId: String,
    val hostDeviceName: String,
    val hostChurchId: String
)

@Serializable
data class HostGreeting(
    val challenge: HandshakeChallenge? = null,
    val error: String? = null
)

@Serializable
data class SyncAck(
    val ok: Boolean,
    val message: String,
    val recordsSent: Int,
    val recordsReceived: Int,
    val conflicts: Int
)

data class MergeOutcome(
    val response: SyncEnvelope,
    val recordsReceived: Int,
    val recordsSent: Int,
    val conflicts: Int,
    val appliedFromRemote: Int
)

data class SyncOutcome(
    val recordsSent: Int,
    val recordsReceived: Int,
    val conflicts: Int,
    val appliedFromRemote: Int,
    val peerName: String
)
