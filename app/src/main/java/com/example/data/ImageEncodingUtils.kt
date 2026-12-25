package com.example.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Base64
import android.util.LruCache
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import kotlin.math.max

object ImageEncodingUtils {
    const val MAX_PHOTOS = 3
    private const val MAX_DIMENSION_PX = 760
    private const val MAX_BASE64_LENGTH = 200_000

    private val bitmapCache = object : LruCache<Int, Bitmap>(32) {}

    suspend fun compressUriToBase64(context: Context, uri: Uri): Result<String> =
        withContext(Dispatchers.IO) {
            runCatching {
                val contentResolver = context.contentResolver
                val boundsOptions = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                contentResolver.openInputStream(uri)?.use { stream ->
                    BitmapFactory.decodeStream(stream, null, boundsOptions)
                } ?: error("Could not read selected image.")

                var sampleSize = 1
                val maxSide = max(boundsOptions.outWidth, boundsOptions.outHeight)
                while (maxSide / sampleSize > MAX_DIMENSION_PX * 2) {
                    sampleSize *= 2
                }

                val decodeOptions = BitmapFactory.Options().apply {
                    inSampleSize = sampleSize
                }
                val rawBitmap = contentResolver.openInputStream(uri)?.use { stream ->
                    BitmapFactory.decodeStream(stream, null, decodeOptions)
                } ?: error("Failed to decode selected image.")

                val scaled = scaleDownIfNeeded(rawBitmap, MAX_DIMENSION_PX)
                if (scaled !== rawBitmap) {
                    rawBitmap.recycle()
                }

                val output = ByteArrayOutputStream()
                var quality = 74
                var encoded: String
                do {
                    output.reset()
                    scaled.compress(Bitmap.CompressFormat.JPEG, quality, output)
                    encoded = Base64.encodeToString(output.toByteArray(), Base64.NO_WRAP)
                    quality -= 12
                } while (encoded.length > MAX_BASE64_LENGTH && quality >= 30)

                scaled.recycle()

                if (encoded.length > MAX_BASE64_LENGTH) {
                    error("Photo is too large. Please pick a smaller photo.")
                }
                encoded
            }
        }

    private fun scaleDownIfNeeded(source: Bitmap, maxDim: Int): Bitmap {
        val width = source.width
        val height = source.height
        val longest = max(width, height)
        if (longest <= maxDim || longest <= 0) return source
        val ratio = maxDim.toFloat() / longest.toFloat()
        val targetW = (width * ratio).toInt().coerceAtLeast(1)
        val targetH = (height * ratio).toInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(source, targetW, targetH, true)
    }

    fun decodeBase64ToBitmap(base64: String): Bitmap? {
        if (base64.isBlank()) return null
        val key = base64.hashCode()
        bitmapCache.get(key)?.let { cached ->
            if (!cached.isRecycled) return cached
        }
        return runCatching {
            val bytes = Base64.decode(base64, Base64.DEFAULT)
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.also { bmp ->
                bitmapCache.put(key, bmp)
            }
        }.getOrNull()
    }
}
