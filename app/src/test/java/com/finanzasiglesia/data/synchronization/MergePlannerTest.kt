package com.finanzasiglesia.data.synchronization

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MergePlannerTest {

    private fun record(id: String, payload: String, entityType: String = SyncEntityType.TRANSACTION): SyncRecord =
        SyncRecord(
            entityType = entityType,
            entityId = id,
            updatedAt = 1_000L,
            hash = sha256Hex(payload),
            payload = payload
        )

    private fun key(id: String, entityType: String = SyncEntityType.TRANSACTION) = recordKey(entityType, id)

    @Test
    fun `solo remoto se aplica y se marca como sincronizado`() {
        val r = record("t1", "{\"v\":1}")
        val plan = MergePlanner.plan(emptyMap(), emptyMap(), listOf(r), emptyMap())
        assertEquals(listOf(r), plan.applyRemote)
        assertEquals(listOf(r), plan.statesToSet)
        assertTrue(plan.conflictsToCreate.isEmpty())
        assertTrue(plan.conflictsToUpdate.isEmpty())
        assertTrue(plan.autoResolvedConflictIds.isEmpty())
    }

    @Test
    fun `mismo hash no se aplica y cierra conflicto pendiente`() {
        val r = record("t1", "{\"v\":1}")
        val local = mapOf(key("t1") to r)
        val open = mapOf(key("t1") to OpenConflict("conf-1", r.payload))
        val plan = MergePlanner.plan(local, emptyMap(), listOf(r), open)
        assertTrue(plan.applyRemote.isEmpty())
        assertEquals(listOf(r), plan.statesToSet)
        assertEquals(listOf("conf-1"), plan.autoResolvedConflictIds)

        // Si ya estaba sincronizado no se reescribe el estado.
        val synced = MergePlanner.plan(local, mapOf(key("t1") to r.hash), listOf(r), emptyMap())
        assertTrue(synced.applyRemote.isEmpty())
        assertTrue(synced.statesToSet.isEmpty())
    }

    @Test
    fun `si solo el remoto cambio respecto a la base se aplica`() {
        val local = record("t1", "{\"v\":1}")
        val remote = record("t1", "{\"v\":2}")
        val plan = MergePlanner.plan(
            local = mapOf(key("t1") to local),
            states = mapOf(key("t1") to local.hash),
            remote = listOf(remote),
            openConflicts = emptyMap()
        )
        assertEquals(listOf(remote), plan.applyRemote)
        assertEquals(listOf(remote), plan.statesToSet)
        assertTrue(plan.conflictsToCreate.isEmpty())
    }

    @Test
    fun `si solo el local cambio respecto a la base se conserva y no se toca`() {
        val local = record("t1", "{\"v\":2}")
        val remote = record("t1", "{\"v\":1}")
        val plan = MergePlanner.plan(
            local = mapOf(key("t1") to local),
            states = mapOf(key("t1") to remote.hash),
            remote = listOf(remote),
            openConflicts = emptyMap()
        )
        assertTrue(plan.applyRemote.isEmpty())
        assertTrue(plan.statesToSet.isEmpty())
        assertTrue(plan.conflictsToCreate.isEmpty())
        assertTrue(plan.conflictsToUpdate.isEmpty())
    }

    @Test
    fun `ambos cambiaron distinto crea conflicto sin sobrescribir`() {
        val local = record("t1", "{\"v\":2}")
        val remote = record("t1", "{\"v\":3}")
        val plan = MergePlanner.plan(
            local = mapOf(key("t1") to local),
            states = mapOf(key("t1") to record("t1", "{\"v\":1}").hash),
            remote = listOf(remote),
            openConflicts = emptyMap()
        )
        assertTrue(plan.applyRemote.isEmpty())
        assertTrue(plan.statesToSet.isEmpty())
        assertEquals(listOf(remote), plan.conflictsToCreate)

        // Sin base previa (primer encuentro con versiones distintas) también es conflicto.
        val noBase = MergePlanner.plan(
            local = mapOf(key("t1") to local),
            states = emptyMap(),
            remote = listOf(remote),
            openConflicts = emptyMap()
        )
        assertEquals(listOf(remote), noBase.conflictsToCreate)
        assertTrue(noBase.applyRemote.isEmpty())
    }

    @Test
    fun `conflicto pendiente se actualiza solo si el remoto cambio y se evita duplicar`() {
        val local = record("t1", "{\"v\":2}")
        val remote = record("t1", "{\"v\":3}")
        val base = record("t1", "{\"v\":1}")
        val localMap = mapOf(key("t1") to local)
        val states = mapOf(key("t1") to base.hash)

        val same = MergePlanner.plan(
            localMap, states, listOf(remote),
            mapOf(key("t1") to OpenConflict("conf-1", remote.payload))
        )
        assertTrue(same.conflictsToCreate.isEmpty())
        assertTrue(same.conflictsToUpdate.isEmpty())
        assertTrue(same.applyRemote.isEmpty())

        val changed = MergePlanner.plan(
            localMap, states, listOf(remote),
            mapOf(key("t1") to OpenConflict("conf-1", "{\"v\":9}"))
        )
        assertTrue(changed.conflictsToCreate.isEmpty())
        assertEquals(listOf("conf-1" to remote), changed.conflictsToUpdate)
    }

    @Test
    fun `descarta registros manipulados duplicados e invalidos`() {
        val validFirst = record("t1", "{\"v\":1}")
        val validLast = record("t1", "{\"v\":2}")
        val tampered = validFirst.copy(hash = "0".repeat(64))
        val plan = MergePlanner.plan(
            local = emptyMap(),
            states = emptyMap(),
            remote = listOf(validFirst, tampered, validLast),
            openConflicts = emptyMap()
        )
        assertEquals(listOf(validLast), plan.applyRemote)
        assertEquals(listOf(validLast), plan.statesToSet)
        assertFalse(plan.applyRemote.any { it.hash == tampered.hash })
    }

    @Test
    fun `planifica varias entidades de forma independiente`() {
        val t1 = record("t1", "{\"v\":1}", SyncEntityType.TRANSACTION)
        val u1Remote = record("u1", "{\"nombre\":\"Ana\"}", SyncEntityType.USER)
        val u1Local = record("u1", "{\"nombre\":\"Ana María\"}", SyncEntityType.USER)
        val plan = MergePlanner.plan(
            local = mapOf(key("u1", SyncEntityType.USER) to u1Local),
            states = emptyMap(),
            remote = listOf(t1, u1Remote),
            openConflicts = emptyMap()
        )
        assertEquals(listOf(t1), plan.applyRemote)
        assertEquals(listOf(t1), plan.statesToSet)
        assertEquals(listOf(u1Remote), plan.conflictsToCreate)
    }

    @Test
    fun `hash SHA-256 coincide con vectores conocidos`() {
        assertEquals(
            "e3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855",
            sha256Hex("")
        )
        assertEquals(
            "ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad",
            sha256Hex("abc")
        )
        assertEquals(sha256Hex("abc"), sha256Hex("abc".toByteArray(Charsets.UTF_8)))
        assertEquals("MOVIMIENTO|t1", record("t1", "x").key)
        assertFalse(sha256Hex("x").isEmpty())
    }
}
