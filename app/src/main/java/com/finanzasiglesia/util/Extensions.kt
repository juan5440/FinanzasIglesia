package com.finanzasiglesia.util

import com.finanzasiglesia.domain.AppException
import kotlinx.coroutines.CancellationException

/** Ejecuta un bloque de dominio capturando errores de negocio sin ocultar cancelaciones. */
suspend fun <T> appRunCatching(block: suspend () -> T): Result<T> = try {
    Result.success(block())
} catch (e: CancellationException) {
    throw e
} catch (e: AppException) {
    Result.failure(e)
} catch (e: IllegalArgumentException) {
    Result.failure(AppException(e.message ?: "Datos inválidos"))
} catch (e: Exception) {
    Result.failure(AppException(e.message?.takeIf { it.isNotBlank() } ?: "Ocurrió un error inesperado"))
}

fun Throwable.userMessage(): String = message?.takeIf { it.isNotBlank() } ?: "Ocurrió un error inesperado"

internal fun String.normalizedUsername(): String = trim().lowercase()
