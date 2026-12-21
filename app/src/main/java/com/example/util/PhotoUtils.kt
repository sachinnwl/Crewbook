package com.example.util

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.net.Uri
import android.util.Base64
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import kotlin.math.min

object PhotoUtils {
    private const val TARGET_SIZE = 224
    private const val MAX_BYTES = 38_000

    suspend fun encodeUriToThumbnailBase64(context: Context, uri: Uri): Result<String> =
        withContext(Dispatchers.IO) {
            try {
                val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                context.contentResolver.openInputStream(uri)?.use { stream ->
                    BitmapFactory.decodeStream(stream, null, boundsOpts)
                }

                val sampleSize = calculateInSampleSize(boundsOpts.outWidth, boundsOpts.outHeight, TARGET_SIZE * 2)
                val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
                val rawBitmap = context.contentResolver.openInputStream(uri)?.use { stream ->
                    BitmapFactory.decodeStream(stream, null, decodeOpts)
                } ?: return@withContext Result.failure(IllegalStateException("Unable to read selected photo."))

                val side = min(rawBitmap.width, rawBitmap.height)
                val cropX = (rawBitmap.width - side) / 2
                val cropY = (rawBitmap.height - side) / 2
                val squared = Bitmap.createBitmap(rawBitmap, cropX, cropY, side, side)
                val scaled = if (side != TARGET_SIZE) {
                    val matrix = Matrix().apply {
                        val scale = TARGET_SIZE.toFloat() / side.toFloat()
                        postScale(scale, scale)
                    }
                    Bitmap.createBitmap(squared, 0, 0, side, side, matrix, true)
                } else {
                    squared
                }

                var quality = 82
                var bytes: ByteArray
                do {
                    val out = ByteArrayOutputStream()
                    scaled.compress(Bitmap.CompressFormat.JPEG, quality, out)
                    bytes = out.toByteArray()
                    quality -= 10
                } while (bytes.size > MAX_BYTES && quality >= 30)

                if (rawBitmap != squared && !rawBitmap.isRecycled) rawBitmap.recycle()
                if (squared != scaled && !squared.isRecycled) squared.recycle()
                if (!scaled.isRecycled) scaled.recycle()

                Result.success(Base64.encodeToString(bytes, Base64.NO_WRAP))
            } catch (e: Exception) {
                Result.failure(e)
            }
        }

    suspend fun encodeUriToDocumentBase64(context: Context, uri: Uri): Result<String> =
        withContext(Dispatchers.IO) {
            try {
                val maxDim = 920
                val maxBytes = 150_000
                val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                context.contentResolver.openInputStream(uri)?.use { stream ->
                    BitmapFactory.decodeStream(stream, null, boundsOpts)
                }
                val sampleSize = calculateInSampleSize(boundsOpts.outWidth, boundsOpts.outHeight, maxDim)
                val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
                val rawBitmap = context.contentResolver.openInputStream(uri)?.use { stream ->
                    BitmapFactory.decodeStream(stream, null, decodeOpts)
                } ?: return@withContext Result.failure(IllegalStateException("Unable to read selected document."))

                val longest = maxOf(rawBitmap.width, rawBitmap.height).coerceAtLeast(1)
                val scaled = if (longest > maxDim) {
                    val ratio = maxDim.toFloat() / longest.toFloat()
                    val matrix = Matrix().apply { postScale(ratio, ratio) }
                    Bitmap.createBitmap(rawBitmap, 0, 0, rawBitmap.width, rawBitmap.height, matrix, true)
                } else {
                    rawBitmap
                }

                var quality = 80
                var bytes: ByteArray
                do {
                    val out = ByteArrayOutputStream()
                    scaled.compress(Bitmap.CompressFormat.JPEG, quality, out)
                    bytes = out.toByteArray()
                    quality -= 10
                } while (bytes.size > maxBytes && quality >= 30)

                if (rawBitmap != scaled && !rawBitmap.isRecycled) rawBitmap.recycle()
                if (!scaled.isRecycled) scaled.recycle()

                Result.success(Base64.encodeToString(bytes, Base64.NO_WRAP))
            } catch (e: Exception) {
                Result.failure(e)
            }
        }

    fun decodeBase64ToImageBitmap(base64: String): ImageBitmap? {
        if (base64.isBlank()) return null
        return try {
            val bytes = Base64.decode(base64, Base64.NO_WRAP)
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap()
        } catch (_: Exception) {
            null
        }
    }

    private fun calculateInSampleSize(width: Int, height: Int, reqSize: Int): Int {
        var inSampleSize = 1
        if (height > reqSize || width > reqSize) {
            val halfHeight = height / 2
            val halfWidth = width / 2
            while (halfHeight / inSampleSize >= reqSize && halfWidth / inSampleSize >= reqSize) {
                inSampleSize *= 2
            }
        }
        return inSampleSize
    }
}
