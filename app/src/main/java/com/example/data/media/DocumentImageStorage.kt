package com.example.data.media

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.LruCache
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.util.UUID
import kotlin.math.max

data class ImportedImageAsset(
    val localFilePath: String,
    val naturalWidthPx: Int,
    val naturalHeightPx: Int,
    val initialWidthDp: Float,
    val initialHeightDp: Float
)

/**
 * Zero-permission local image storage & memory-safe bitmap decoding helper.
 * Copies images selected via Android Photo Picker (PNG, JPG, WebP) into app-internal storage
 * so Room-persisted documents render reliably across restarts and PDF exports.
 */
object DocumentImageStorage {

    private val bitmapCache = object : LruCache<String, Bitmap>(16) {}

    suspend fun importFromUri(
        context: Context,
        uri: Uri,
        targetWidthDp: Float = 210f
    ): ImportedImageAsset? = withContext(Dispatchers.IO) {
        runCatching {
            val mime = context.contentResolver.getType(uri).orEmpty().lowercase()
            val ext = when {
                mime.contains("png") -> "png"
                mime.contains("webp") -> "webp"
                else -> "jpg"
            }
            val imagesDir = File(context.filesDir, "document_images").apply { mkdirs() }
            val destFile = File(imagesDir, "img_${UUID.randomUUID()}.$ext")

            context.contentResolver.openInputStream(uri)?.use { input ->
                FileOutputStream(destFile).use { output ->
                    input.copyTo(output)
                }
            } ?: return@withContext null

            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(destFile.absolutePath, bounds)
            val naturalW = bounds.outWidth.takeIf { it > 0 } ?: 800
            val naturalH = bounds.outHeight.takeIf { it > 0 } ?: 600
            val aspect = (naturalW.toFloat() / naturalH.toFloat()).coerceIn(0.25f, 4.0f)

            val initW = targetWidthDp.coerceIn(110f, 260f)
            val initH = (initW / aspect).coerceIn(72f, 300f)
            val finalW = (initH * aspect).coerceIn(90f, 260f)

            ImportedImageAsset(
                localFilePath = destFile.absolutePath,
                naturalWidthPx = naturalW,
                naturalHeightPx = naturalH,
                initialWidthDp = finalW,
                initialHeightDp = initH
            )
        }.getOrNull()
    }

    fun loadScaledBitmap(filePath: String, maxDimensionPx: Int = 1280): Bitmap? {
        if (filePath.isBlank()) return null
        val cacheKey = "${filePath}_$maxDimensionPx"
        bitmapCache.get(cacheKey)?.takeIf { !it.isRecycled }?.let { return it }

        val file = File(filePath)
        if (!file.exists()) return null

        return runCatching {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(filePath, bounds)
            val maxRaw = max(bounds.outWidth, bounds.outHeight).coerceAtLeast(1)
            var sampleSize = 1
            while (maxRaw / (sampleSize * 2) >= maxDimensionPx) {
                sampleSize *= 2
            }
            val decodeOpts = BitmapFactory.Options().apply {
                inSampleSize = sampleSize
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            BitmapFactory.decodeFile(filePath, decodeOpts)?.also { bmp ->
                bitmapCache.put(cacheKey, bmp)
            }
        }.getOrNull()
    }
}
