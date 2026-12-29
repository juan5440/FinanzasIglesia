package com.finanzasiglesia.data.synchronization

import com.finanzasiglesia.domain.AppException
import com.finanzasiglesia.domain.model.SyncDirection
import com.finanzasiglesia.domain.model.SyncStatus
import com.finanzasiglesia.util.Constants
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runInterruptible
import kotlinx.coroutines.withContext
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.EOFException
import java.io.IOException
import java.net.ConnectException
import java.net.Inet4Address
import java.net.InetSocketAddress
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.Socket
import java.net.SocketException
import java.net.SocketTimeoutException
import java.security.SecureRandom
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.SecretKey
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec
import javax.inject.Inject
import javax.inject.Singleton

sealed interface SyncHostEvent {
    data class Listening(val addresses: List<String>, val port: Int) : SyncHostEvent
    data class Connected(val peerName: String) : SyncHostEvent
}

/**
 * Transporte de sincronización por TCP en la red Wi-Fi/hotspot local.
 *
 * Protocolo (v1):
 *  1. Invitado → Anfitrión (texto): HandshakeHello {versión, iglesia, dispositivo}.
 *  2. Anfitrión → Invitado (texto): HostGreeting {sal aleatoria, dispositivo anfitrión} o error.
 *  3. Ambos derivan clave AES-256 con PBKDF2-HMAC-SHA256(código de 6 dígitos, sal).
 *  4. Invitado → Anfitrión (cifrado AES-256-GCM): SyncEnvelope con la foto local.
 *  5. Anfitrión mezcla y → Invitado (cifrado): SyncEnvelope resultante.
 *  6. Invitado mezcla, responde SyncAck (cifrado). El anfitrión registra el resultado.
 *
 * El código de emparejamiento nunca viaja por la red. Cada trama cifrada lleva un nonce aleatorio.
 */
@Singleton
class LocalSyncTransport @Inject constructor(
    private val engine: SyncEngine,
    private val json: Json
) {
    private val random = SecureRandom()

    suspend fun host(
        code: String,
        churchId: String,
        deviceId: String,
        deviceName: String,
        onEvent: (SyncHostEvent) -> Unit
    ): SyncOutcome {
        if (!code.matches(Regex("^\\d{6}$"))) throw AppException("El código de emparejamiento debe tener 6 dígitos.")
        val startedAt = System.currentTimeMillis()
        var peerDeviceName = "Desconocido"
        var peerDeviceId = ""
        var server: ServerSocket? = null
        var socket: Socket? = null
        var recordsSent = 0
        var recordsReceived = 0
        var conflicts = 0
        try {
            val outcome = withContext(Dispatchers.IO) {
                val srv = ServerSocket()
                server = srv
                srv.reuseAddress = true
                try {
                    srv.bind(InetSocketAddress(Constants.SYNC_PORT))
                } catch (e: IOException) {
                    throw AppException("No se pudo abrir el puerto ${Constants.SYNC_PORT}. Cierre otra sincronización activa e intente de nuevo.")
                }
                onEvent(SyncHostEvent.Listening(localIpv4Addresses(), Constants.SYNC_PORT))

                val client = runInterruptible { srv.accept() }
                socket = client
                client.tcpNoDelay = true
                client.soTimeout = 120_000
                val output = DataOutputStream(BufferedOutputStream(client.getOutputStream()))
                val input = DataInputStream(BufferedInputStream(client.getInputStream()))

                val hello = json.decodeFromString<HandshakeHello>(String(readFrame(input), Charsets.UTF_8))
                peerDeviceName = hello.deviceName.ifBlank { "Dispositivo invitado" }
                peerDeviceId = hello.deviceId

                if (hello.protocolVersion != Constants.SYNC_PROTOCOL_VERSION) {
                    sendPlain(output, HostGreeting(error = "La versión de la aplicación del otro dispositivo no es compatible con este protocolo de sincronización."))
                    throw AppException("El otro dispositivo usa una versión incompatible de la aplicación.")
                }
                if (hello.churchId != churchId) {
                    sendPlain(output, HostGreeting(error = "La iglesia del otro dispositivo no coincide con la iglesia de esta sesión."))
                    throw AppException("Se rechazó la conexión: el otro dispositivo pertenece a otra iglesia.")
                }

                onEvent(SyncHostEvent.Connected(peerDeviceName))
                val salt = ByteArray(SALT_BYTES).also(random::nextBytes)
                val challenge = HandshakeChallenge(
                    saltBase64 = Base64.getEncoder().encodeToString(salt),
                    hostDeviceId = deviceId,
                    hostDeviceName = deviceName,
                    hostChurchId = churchId
                )
                sendPlain(output, HostGreeting(challenge = challenge))
                val key = deriveKey(code, salt)

                val incoming: SyncEnvelope = try {
                    json.decodeFromString(String(openFrame(readFrame(input), key), Charsets.UTF_8))
                } catch (e: EOFException) {
                    throw AppException("El otro dispositivo cerró la conexión antes de enviar datos.")
                } catch (e: SocketTimeoutException) {
                    throw AppException("Tiempo de espera agotado: el otro dispositivo no envió los datos.")
                } catch (e: AppException) {
                    throw AppException("El código de emparejamiento no coincide. Verifique el código e intente nuevamente.")
                } catch (e: Exception) {
                    throw AppException("El código de emparejamiento no coincide o los datos recibidos están dañados.")
                }

                val merge = engine.mergeIncoming(churchId, deviceId, deviceName, incoming)
                recordsReceived = incoming.records.size
                recordsSent = merge.response.records.size
                conflicts = merge.conflicts
                val sealedResponse = sealFrame(json.encodeToString(merge.response), key)
                writeFrame(output, sealedResponse)
                output.flush()

                val ack: SyncAck = try {
                    json.decodeFromString(String(openFrame(readFrame(input), key), Charsets.UTF_8))
                } catch (e: Exception) {
                    throw AppException("El otro dispositivo no confirmó la sincronización. Puede volver a intentarlo sin riesgo de duplicados.")
                }
                if (!ack.ok) {
                    throw AppException(ack.message.ifBlank { "El otro dispositivo no pudo aplicar los cambios recibidos." })
                }
                SyncOutcome(
                    recordsSent = recordsSent,
                    recordsReceived = recordsReceived,
                    conflicts = conflicts,
                    appliedFromRemote = merge.appliedFromRemote,
                    peerName = peerDeviceName
                )
            }
            engine.recordSyncResult(
                churchId, deviceId, peerDeviceName, peerDeviceId, SyncDirection.INTERCAMBIO,
                startedAt, System.currentTimeMillis(), SyncStatus.EXITOSO,
                outcome.recordsSent, outcome.recordsReceived, outcome.conflicts, null
            )
            return outcome
        } catch (e: CancellationException) {
            runCatching {
                engine.recordSyncResult(
                    churchId, deviceId, peerDeviceName, peerDeviceId, SyncDirection.INTERCAMBIO,
                    startedAt, System.currentTimeMillis(), SyncStatus.FALLIDO,
                    recordsSent, recordsReceived, conflicts, "Sincronización cancelada por el usuario"
                )
            }
            throw e
        } catch (e: Exception) {
            val message = when (e) {
                is AppException -> e.message ?: "No se pudo completar la sincronización."
                is SocketTimeoutException -> "Tiempo de espera agotado esperando al otro dispositivo."
                is SocketException -> "Se interrumpió la conexión con el otro dispositivo."
                else -> e.message?.takeIf { it.isNotBlank() } ?: "No se pudo completar la sincronización."
            }
            runCatching {
                engine.recordSyncResult(
                    churchId, deviceId, peerDeviceName, peerDeviceId, SyncDirection.INTERCAMBIO,
                    startedAt, System.currentTimeMillis(), SyncStatus.FALLIDO,
                    recordsSent, recordsReceived, conflicts, message
                )
            }
            throw if (e is AppException) e else AppException(message)
        } finally {
            runCatching { socket?.close() }
            runCatching { server?.close() }
        }
    }

    suspend fun guest(
        hostAddress: String,
        port: Int,
        code: String,
        churchId: String,
        deviceId: String,
        deviceName: String
    ): SyncOutcome {
        val address = hostAddress.trim()
            .removePrefix("http://").removePrefix("https://").removeSuffix("/")
            .substringBefore(":")
        if (address.isBlank()) throw AppException("Ingrese la dirección IP del dispositivo anfitrión.")
        if (!code.matches(Regex("^\\d{6}$"))) throw AppException("El código de emparejamiento debe tener 6 dígitos.")
        val startedAt = System.currentTimeMillis()
        var peerName = "Anfitrión"
        var peerId = ""
        var recordsSent = 0
        var recordsReceived = 0
        var conflicts = 0
        try {
            val envelope = engine.buildLocalEnvelope(churchId, deviceId, deviceName)
            recordsSent = envelope.records.size
            val outcome = withContext(Dispatchers.IO) {
                val socket = Socket()
                try {
                    socket.tcpNoDelay = true
                    try {
                        socket.connect(InetSocketAddress(address, port), CONNECT_TIMEOUT_MS)
                    } catch (e: SocketTimeoutException) {
                        throw AppException("Tiempo de espera agotado al conectar con $address. Verifique que ambos dispositivos estén en la misma red Wi-Fi.")
                    } catch (e: IOException) {
                        throw AppException("No se pudo conectar con $address:$port. Verifique la IP del anfitrión y que ambos estén en la misma red Wi-Fi local.")
                    }
                    socket.soTimeout = 120_000
                    val output = DataOutputStream(BufferedOutputStream(socket.getOutputStream()))
                    val input = DataInputStream(BufferedInputStream(socket.getInputStream()))

                    sendPlain(output, HandshakeHello(Constants.SYNC_PROTOCOL_VERSION, churchId, deviceId, deviceName))

                    val greeting: HostGreeting = try {
                        json.decodeFromString(String(readFrame(input), Charsets.UTF_8))
                    } catch (e: EOFException) {
                        throw AppException("El anfitrión cerró la conexión. Verifique la dirección IP e intente nuevamente.")
                    } catch (e: Exception) {
                        throw AppException("La respuesta del anfitrión no es válida. Verifique la dirección IP.")
                    }
                    greeting.error?.let { throw AppException(it) }
                    val challenge = greeting.challenge ?: throw AppException("El anfitrión no envió el desafío de emparejamiento.")
                    peerName = challenge.hostDeviceName.ifBlank { "Anfitrión" }
                    peerId = challenge.hostDeviceId
                    if (challenge.hostChurchId != churchId) {
                        throw AppException("La iglesia del dispositivo anfitrión no coincide con la iglesia de esta sesión.")
                    }
                    val salt = Base64.getDecoder().decode(challenge.saltBase64)
                    val key = deriveKey(code, salt)

                    writeFrame(output, sealFrame(json.encodeToString(envelope), key))
                    output.flush()

                    val response: SyncEnvelope = try {
                        json.decodeFromString(String(openFrame(readFrame(input), key), Charsets.UTF_8))
                    } catch (e: EOFException) {
                        throw AppException("El anfitrión cerró la conexión: el código de emparejamiento es incorrecto o rechazó la sincronización.")
                    } catch (e: AppException) {
                        throw AppException("El código de emparejamiento es incorrecto o el anfitrión rechazó la conexión.")
                    } catch (e: Exception) {
                        throw AppException("El código de emparejamiento es incorrecto o la respuesta del anfitrión está dañada.")
                    }
                    if (response.churchId != churchId) {
                        throw AppException("La respuesta del anfitrión pertenece a otra iglesia.")
                    }
                    recordsReceived = response.records.size

                    val merge = try {
                        engine.mergeIncoming(churchId, deviceId, deviceName, response)
                    } catch (t: Throwable) {
                        runCatching {
                            val ack = SyncAck(false, t.message ?: "Error al aplicar los cambios recibidos.", 0, 0, 0)
                            writeFrame(output, sealFrame(json.encodeToString(ack), key))
                            output.flush()
                        }
                        throw t
                    }
                    conflicts = merge.conflicts
                    val ack = SyncAck(true, "Sincronización aplicada", envelope.records.size, response.records.size, merge.conflicts)
                    writeFrame(output, sealFrame(json.encodeToString(ack), key))
                    output.flush()

                    SyncOutcome(
                        recordsSent = envelope.records.size,
                        recordsReceived = response.records.size,
                        conflicts = merge.conflicts,
                        appliedFromRemote = merge.appliedFromRemote,
                        peerName = peerName
                    )
                } finally {
                    runCatching { socket.close() }
                }
            }
            engine.recordSyncResult(
                churchId, deviceId, peerName, peerId, SyncDirection.INTERCAMBIO,
                startedAt, System.currentTimeMillis(), SyncStatus.EXITOSO,
                outcome.recordsSent, outcome.recordsReceived, outcome.conflicts, null
            )
            return outcome
        } catch (e: CancellationException) {
            runCatching {
                engine.recordSyncResult(
                    churchId, deviceId, peerName, peerId, SyncDirection.INTERCAMBIO,
                    startedAt, System.currentTimeMillis(), SyncStatus.FALLIDO,
                    recordsSent, recordsReceived, conflicts, "Sincronización cancelada por el usuario"
                )
            }
            throw e
        } catch (e: Exception) {
            val message = when (e) {
                is AppException -> e.message ?: "No se pudo completar la sincronización."
                is SocketTimeoutException -> "Tiempo de espera agotado esperando respuesta del anfitrión."
                else -> e.message?.takeIf { it.isNotBlank() } ?: "No se pudo completar la sincronización."
            }
            runCatching {
                engine.recordSyncResult(
                    churchId, deviceId, peerName, peerId, SyncDirection.INTERCAMBIO,
                    startedAt, System.currentTimeMillis(), SyncStatus.FALLIDO,
                    recordsSent, recordsReceived, conflicts, message
                )
            }
            throw if (e is AppException) e else AppException(message)
        }
    }

    private suspend fun sendPlain(output: DataOutputStream, greeting: HostGreeting) {
        writeFrame(output, json.encodeToString(greeting).toByteArray(Charsets.UTF_8))
        output.flush()
    }

    private suspend fun sendPlain(output: DataOutputStream, hello: HandshakeHello) {
        writeFrame(output, json.encodeToString(hello).toByteArray(Charsets.UTF_8))
        output.flush()
    }

    private fun writeFrame(output: DataOutputStream, body: ByteArray) {
        output.writeInt(body.size)
        output.write(body)
        output.flush()
    }

    private fun readFrame(input: DataInputStream): ByteArray {
        val length = input.readInt()
        if (length <= 0 || length > MAX_FRAME_BYTES) {
            throw AppException("Trama de sincronización inválida.")
        }
        val body = ByteArray(length)
        input.readFully(body)
        return body
    }

    private fun sealFrame(plainText: String, key: SecretKey): ByteArray {
        val nonce = ByteArray(NONCE_BYTES).also(random::nextBytes)
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(TAG_BITS, nonce))
        cipher.updateAAD(AAD)
        val encrypted = cipher.doFinal(plainText.toByteArray(Charsets.UTF_8))
        return nonce + encrypted
    }

    private fun openFrame(frame: ByteArray, key: SecretKey): ByteArray {
        if (frame.size < NONCE_BYTES + 16) throw AppException("Trama cifrada inválida.")
        val nonce = frame.copyOfRange(0, NONCE_BYTES)
        val cipherText = frame.copyOfRange(NONCE_BYTES, frame.size)
        return try {
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(TAG_BITS, nonce))
            cipher.updateAAD(AAD)
            cipher.doFinal(cipherText)
        } catch (e: Exception) {
            throw AppException("No se pudo descifrar la trama: código incorrecto o datos alterados.")
        }
    }

    private fun deriveKey(code: String, salt: ByteArray): SecretKey {
        val spec = PBEKeySpec(code.toCharArray(), salt, PBKDF2_ITERATIONS, KEY_BITS)
        return try {
            val raw = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
            SecretKeySpec(raw, "AES")
        } finally {
            spec.clearPassword()
        }
    }

    companion object {
        private const val SALT_BYTES = 16
        private const val NONCE_BYTES = 12
        private const val TAG_BITS = 128
        private const val KEY_BITS = 256
        private const val PBKDF2_ITERATIONS = 120_000
        private const val TRANSFORMATION = "AES/GCM/NoPadding"
        private const val CONNECT_TIMEOUT_MS = 15_000
        private const val MAX_FRAME_BYTES = 96 * 1024 * 1024
        private val AAD = "FINANZAS_IGLESIA_SYNC_V1".toByteArray(Charsets.US_ASCII)

        /** Direcciones IPv4 locales no loopback, útiles para mostrar al invitado. */
        fun localIpv4Addresses(): List<String> {
            val result = mutableListOf<String>()
            try {
                val interfaces = NetworkInterface.getNetworkInterfaces() ?: return emptyList()
                while (interfaces.hasMoreElements()) {
                    val nif = interfaces.nextElement()
                    if (!nif.isUp || nif.isLoopback) continue
                    val addresses = nif.inetAddresses
                    while (addresses.hasMoreElements()) {
                        val address = addresses.nextElement()
                        if (address is Inet4Address && !address.isLoopbackAddress && !address.isLinkLocalAddress) {
                            val host = address.hostAddress ?: continue
                            if (host !in result) result += host
                        }
                    }
                }
            } catch (_: Exception) {
                // Sin permisos o sin interfaces disponibles: se devuelve lo que se haya encontrado.
            }
            return result
        }
    }
}
