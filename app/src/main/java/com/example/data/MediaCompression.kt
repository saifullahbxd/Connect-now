package com.example.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.provider.OpenableColumns
import android.util.Base64
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream

data class SelectedAttachment(
    val fileName: String,
    val mimeType: String,
    val sizeBytes: Long,
    val base64Data: String?
)

object MediaCompression {
    suspend fun compressImageToBase64(
        context: Context,
        uri: Uri,
        maxDimension: Int = 720,
        maxBase64Chars: Int = 280_000
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val resolver = context.contentResolver
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }

            var sampleSize = 1
            val longest = maxOf(bounds.outWidth, bounds.outHeight)
            while (longest / sampleSize > maxDimension * 2) {
                sampleSize *= 2
            }

            val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
            val decoded = resolver.openInputStream(uri)?.use {
                BitmapFactory.decodeStream(it, null, decodeOpts)
            } ?: error("Unable to read selected image")

            val scaled = scaleBitmapIfNeeded(decoded, maxDimension)
            var quality = 82
            var encoded: String
            do {
                val out = ByteArrayOutputStream()
                scaled.compress(Bitmap.CompressFormat.JPEG, quality, out)
                encoded = Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
                quality -= 12
            } while (encoded.length > maxBase64Chars && quality >= 30)

            if (scaled !== decoded) decoded.recycle()
            scaled.recycle()

            if (encoded.length > maxBase64Chars) {
                error("Image is too large even after compression. Please choose a smaller photo.")
            }
            encoded
        }
    }

    suspend fun readFileAttachment(
        context: Context,
        uri: Uri,
        maxInlineBytes: Long = 220_000L
    ): Result<SelectedAttachment> = withContext(Dispatchers.IO) {
        runCatching {
            val resolver = context.contentResolver
            val mimeType = resolver.getType(uri) ?: "application/octet-stream"
            var fileName = "attachment"
            var sizeBytes = 0L

            resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                    if (nameIdx >= 0) fileName = cursor.getString(nameIdx) ?: fileName
                    if (sizeIdx >= 0) sizeBytes = cursor.getLong(sizeIdx)
                }
            }

            val bytes = resolver.openInputStream(uri)?.use { input ->
                val buffer = ByteArrayOutputStream()
                val chunk = ByteArray(8192)
                var total = 0L
                while (true) {
                    val read = input.read(chunk)
                    if (read <= 0) break
                    total += read
                    if (total <= maxInlineBytes) {
                        buffer.write(chunk, 0, read)
                    } else {
                        break
                    }
                }
                if (sizeBytes == 0L) sizeBytes = total
                if (total <= maxInlineBytes) buffer.toByteArray() else null
            }

            val base64 = bytes?.let { Base64.encodeToString(it, Base64.NO_WRAP) }
            SelectedAttachment(
                fileName = fileName.take(250),
                mimeType = mimeType.take(115),
                sizeBytes = sizeBytes.coerceAtLeast(0L),
                base64Data = base64
            )
        }
    }

    private val bitmapCache = android.util.LruCache<String, ImageBitmap>(40)

    fun decodeBase64ToImageBitmap(base64: String?): ImageBitmap? {
        if (base64.isNullOrBlank()) return null
        val cacheKey = "${base64.length}_${base64.hashCode()}"
        bitmapCache.get(cacheKey)?.let { return it }
        return runCatching {
            val bytes = Base64.decode(base64, Base64.DEFAULT)
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap()
        }.getOrNull()?.also { bitmapCache.put(cacheKey, it) }
    }

    suspend fun decodeBase64ToImageBitmapAsync(base64: String?): ImageBitmap? {
        if (base64.isNullOrBlank()) return null
        val cacheKey = "${base64.length}_${base64.hashCode()}"
        bitmapCache.get(cacheKey)?.let { return it }
        return withContext(Dispatchers.Default) {
            decodeBase64ToImageBitmap(base64)
        }
    }

    private fun scaleBitmapIfNeeded(bitmap: Bitmap, maxDim: Int): Bitmap {
        val w = bitmap.width
        val h = bitmap.height
        if (w <= maxDim && h <= maxDim) return bitmap
        val ratio = maxDim.toFloat() / maxOf(w, h).toFloat()
        val newW = (w * ratio).toInt().coerceAtLeast(1)
        val newH = (h * ratio).toInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(bitmap, newW, newH, true)
    }

    fun formatByteSize(bytes: Long): String {
        if (bytes < 1024) return "$bytes B"
        val kb = bytes / 1024.0
        if (kb < 1024) return String.format("%.1f KB", kb)
        val mb = kb / 1024.0
        return String.format("%.1f MB", mb)
    }
}
