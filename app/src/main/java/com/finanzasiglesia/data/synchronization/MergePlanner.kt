package com.finanzasiglesia.data.synchronization

import java.security.MessageDigest

fun sha256Hex(text: String): String {
    val digest = MessageDigest.getInstance("SHA-256").digest(text.toByteArray(Charsets.UTF_8))
    return digest.joinToString("") { "%02x".format(it) }
}

fun sha256Hex(bytes: ByteArray): String {
    val digest = MessageDigest.getInstance("SHA-256").digest(bytes)
    return digest.joinToString("") { "%02x".format(it) }
}

/** Conflicto abierto existente, reducido a lo necesario para planificar la mezcla. */
data class OpenConflict(
    val id: String,
    val remoteJson: String
)

/**
 * Resultado puro de planificar una mezcla. No toca base de datos ni archivos.
 *
 * Reglas:
 *  - Solo en un lado: se aplica/incorpora.
 *  - Mismo hash: nada que aplicar; se registra el hash sincronizado y se cierra cualquier conflicto pendiente.
 *  - Diferencias: si la base (último hash sincronizado) coincide con el local, el remoto es el único cambio → se aplica.
 *    Si la base coincide con el remoto, el local es el único cambio → se conserva y se propagará en el siguiente envío.
 *    Si la base no coincide con ninguno (o no existe), ambos cambiaron distinto → conflicto pendiente, nunca se sobrescribe.
 */
data class MergePlan(
    val applyRemote: List<SyncRecord>,
    val statesToSet: List<SyncRecord>,
    val conflictsToCreate: List<SyncRecord>,
    val conflictsToUpdate: List<Pair<String, SyncRecord>>,
    val autoResolvedConflictIds: List<String>
)

object MergePlanner {
    fun plan(
        local: Map<String, SyncRecord>,
        states: Map<String, String>,
        remote: List<SyncRecord>,
        openConflicts: Map<String, OpenConflict>
    ): MergePlan {
        val applyRemote = mutableListOf<SyncRecord>()
        val statesToSet = mutableListOf<SyncRecord>()
        val conflictsToCreate = mutableListOf<SyncRecord>()
        val conflictsToUpdate = mutableListOf<Pair<String, SyncRecord>>()
        val autoResolved = mutableListOf<String>()

        // Un mismo lote no debe traer dos versiones de la misma entidad; se conserva la última.
        val remoteByKey = LinkedHashMap<String, SyncRecord>()
        remote.forEach { record -> remoteByKey[record.key] = record }

        for (r in remoteByKey.values) {
            if (r.hash != sha256Hex(r.payload)) continue // registro corrupto o manipulado
            val key = r.key
            val l = local[key]
            val base = states[key]
            val pending = openConflicts[key]

            when {
                l == null -> {
                    applyRemote += r
                    statesToSet += r
                }
                l.hash == r.hash -> {
                    if (base != r.hash) statesToSet += r
                    if (pending != null) autoResolved += pending.id
                }
                else -> when (base) {
                    l.hash -> {
                        // El local no cambió desde la última sincronización; el remoto sí.
                        applyRemote += r
                        statesToSet += r
                    }
                    r.hash -> {
                        // El remoto no cambió; el local sí. Se conserva el local (se enviará de vuelta).
                    }
                    else -> {
                        // Ambos cambiaron de forma distinta (o no hay base): conflicto.
                        if (pending == null) {
                            conflictsToCreate += r
                        } else if (pending.remoteJson != r.payload) {
                            conflictsToUpdate += pending.id to r
                        }
                    }
                }
            }
        }

        return MergePlan(
            applyRemote = applyRemote,
            statesToSet = statesToSet,
            conflictsToCreate = conflictsToCreate,
            conflictsToUpdate = conflictsToUpdate,
            autoResolvedConflictIds = autoResolved
        )
    }
}
