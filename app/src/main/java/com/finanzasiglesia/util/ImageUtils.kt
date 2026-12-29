package com.finanzasiglesia.util

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import com.finanzasiglesia.domain.AppException
import com.finanzasiglesia.domain.repository.ReceiptDraft
import java.io.ByteArrayOutputStream
import java.io.File

/** Compresión de imágenes para comprobantes y fotos de perfil (sin dependencias externas). */
object ImageUtils {

    fun prepareReceiptDraft(context: Context, uri: Uri): ReceiptDraft {
        val resolver = context.contentResolver
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
            ?: throw AppException("No se pudo abrir la imagen seleccionada.")
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
            throw AppException("El archivo seleccionado no es una imagen compatible.")
        }
        var maxDim = 1600
        var quality = 82
        var compressed: ByteArray
        while (true) {
            val options = BitmapFactory.Options().apply {
                inSampleSize = calculateInSampleSize(bounds.outWidth, bounds.outHeight, maxDim * 2)
            }
            val decoded = resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, options) }
                ?: throw AppException("No se pudo leer la imagen seleccionada.")
            val scaled = scaleDown(decoded, maxDim)
            val out = ByteArrayOutputStream()
            scaled.compress(Bitmap.CompressFormat.JPEG, quality, out)
            compressed = out.toByteArray()
            if (compressed.size <= Constants.MAX_RECEIPT_BYTES) break
            if (quality > 55) {
                quality -= 12
            } else if (maxDim > 800) {
                maxDim = (maxDim * 0.8).toInt()
                quality = 72
            } else {
                throw AppException("La imagen sigue siendo demasiado grande después de comprimirla. Elija una foto más pequeña.")
            }
        }
        return ReceiptDraft(
            fileName = "comprobante_${System.currentTimeMillis()}.jpg",
            mimeType = "image/jpeg",
            bytes = compressed
        )
    }

    /** Guarda una foto de perfil comprimida dentro de filesDir/profile_photos y devuelve la ruta relativa. */
    fun saveProfilePhoto(context: Context, userId: String, uri: Uri): String {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
            ?: throw AppException("No se pudo abrir la imagen seleccionada.")
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) throw AppException("El archivo seleccionado no es una imagen válida.")
        val options = BitmapFactory.Options().apply {
            inSampleSize = calculateInSampleSize(bounds.outWidth, bounds.outHeight, 768)
        }
        val decoded = context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, options) }
            ?: throw AppException("No se pudo leer la imagen seleccionada.")
        val scaled = scaleDown(decoded, 384)
        val relative = "profile_photos/${userId}_${System.currentTimeMillis()}.jpg"
        val file = File(context.filesDir, relative)
        file.parentFile?.mkdirs()
        file.outputStream().use { out -> scaled.compress(Bitmap.CompressFormat.JPEG, 85, out) }
        // Eliminar fotos anteriores del mismo usuario.
        file.parentFile?.listFiles()?.forEach { old ->
            if (old.name.startsWith("${userId}_") && old.name != file.name) runCatching { old.delete() }
        }
        return relative
    }

    private fun calculateInSampleSize(width: Int, height: Int, target: Int): Int {
        var sample = 1
        while (width / sample > target || height / sample > target) sample *= 2
        return sample
    }

    private fun scaleDown(bitmap: Bitmap, maxDim: Int): Bitmap {
        val maxSide = maxOf(bitmap.width, bitmap.height)
        if (maxSide <= maxDim) return bitmap
        val ratio = maxDim.toFloat() / maxSide
        val w = (bitmap.width * ratio).toInt().coerceAtLeast(1)
        val h = (bitmap.height * ratio).toInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(bitmap, w, h, true)
    }
}
