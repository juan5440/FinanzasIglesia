package com.finanzasiglesia.data.synchronization

import com.finanzasiglesia.data.entities.TransactionEntity
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SyncProtocolRoundTripTest {

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        isLenient = false
    }

    private fun txEntity(id: String, amountCents: Long, updatedAt: Long) = TransactionEntity(
        id = id,
        churchId = "ch-1",
        departmentId = "d1",
        fundId = "f1",
        categoryId = "c1",
        movementNumber = "ING-2026-A1B2-000001",
        type = "INGRESO",
        status = "CONFIRMADO",
        date = 1_750_000_000_000L,
        description = "Diezmo dominical",
        amountCents = amountCents,
        beneficiary = null,
        responsibleUserId = "u1",
        receiptNumber = "R-001",
        observations = null,
        overspendAuthorizedBy = null,
        overspendJustification = null,
        transferGroupId = null,
        replacesTransactionId = null,
        supersededByTransactionId = null,
        createdAt = 1_750_000_000_000L,
        updatedAt = updatedAt,
        updatedBy = "u1"
    )

    @Test
    fun `dos dispositivos convergen sin duplicados al sincronizar via SyncEnvelope`() {
        val txA1Payload = json.encodeToString(txEntity("tx-1", 50_00L, 1000L))
        val txB1Payload = json.encodeToString(txEntity("tx-2", 25_00L, 1100L))

        val recA1 = SyncRecord(SyncEntityType.TRANSACTION, "tx-1", 1000L, sha256Hex(txA1Payload), txA1Payload)
        val recB1 = SyncRecord(SyncEntityType.TRANSACTION, "tx-2", 1100L, sha256Hex(txB1Payload), txB1Payload)

        val envelopeFromB = SyncEnvelope(
            protocolVersion = 1,
            churchId = "ch-1",
            deviceId = "dev-b",
            deviceName = "Teléfono B",
            sentAt = 1200L,
            records = listOf(recB1)
        )
        val decodedOnA = json.decodeFromString<SyncEnvelope>(json.encodeToString(envelopeFromB))

        val localOnA = linkedMapOf(recA1.key to recA1)
        val statesOnA = linkedMapOf<String, String>()
        val planOnA = MergePlanner.plan(localOnA, statesOnA, decodedOnA.records, emptyMap())

        assertEquals(listOf(recB1), planOnA.applyRemote)
        assertTrue(planOnA.conflictsToCreate.isEmpty())

        // A aplica recB1 y responde a B con todos sus registros.
        planOnA.applyRemote.forEach { localOnA[it.key] = it }
        planOnA.statesToSet.forEach { statesOnA[it.key] = it.hash }

        val responseFromA = json.decodeFromString<SyncEnvelope>(
            json.encodeToString(
                SyncEnvelope(1, "ch-1", "dev-a", "Teléfono A", 1300L, localOnA.values.toList())
            )
        )
        val localOnB = linkedMapOf(recB1.key to recB1)
        val statesOnB = linkedMapOf<String, String>()
        val planOnB = MergePlanner.plan(localOnB, statesOnB, responseFromA.records, emptyMap())

        assertEquals(listOf(recA1), planOnB.applyRemote)
        assertTrue(planOnB.conflictsToCreate.isEmpty())
        planOnB.applyRemote.forEach { localOnB[it.key] = it }

        assertEquals(localOnA.keys, localOnB.keys)
        assertEquals(setOf("MOVIMIENTO|tx-1", "MOVIMIENTO|tx-2"), localOnB.keys)
    }
}
