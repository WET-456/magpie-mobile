package com.magpie.mobile.core

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Base64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import kotlin.math.max

/**
 * Manages the user's custom background image in app-private storage (`filesDir/appearance/wallpaper.jpg`):
 * - Imports any photo chosen from Android Photo Picker (`PickVisualMedia`) with safe downscaling
 *   (max 2400px long edge) so huge 48MP photos never OOM Coil/Compose.
 * - Produces base64 JPEG bytes for optional sync to Go core (`/api/appearance/wallpaper`).
 */
object WallpaperStorage {
    private const val DIR_NAME = "appearance"
    private const val FILE_NAME = "wallpaper.jpg"
    private const val MAX_EDGE_PX = 2400
    private const val JPEG_QUALITY = 88

    fun wallpaperFile(context: Context): File =
        File(File(context.applicationContext.filesDir, DIR_NAME), FILE_NAME)

    data class ImportedWallpaper(
        val file: File,
        val version: Long,
        val base64Jpeg: String,
    )

    suspend fun importFromUri(context: Context, uri: Uri): ImportedWallpaper = withContext(Dispatchers.IO) {
        val resolver = context.applicationContext.contentResolver
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
            ?: error("无法读取所选图片")
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
            error("所选文件不是有效的图片格式")
        }

        var sample = 1
        val maxDim = max(bounds.outWidth, bounds.outHeight)
        while (maxDim / sample > MAX_EDGE_PX * 2) sample *= 2

        val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sample }
        val decoded = resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, decodeOpts) }
            ?: error("无法解码所选图片")

        val finalBmp = try {
            val longest = max(decoded.width, decoded.height)
            if (longest > MAX_EDGE_PX) {
                val scale = MAX_EDGE_PX.toFloat() / longest.toFloat()
                val w = (decoded.width * scale).toInt().coerceAtLeast(1)
                val h = (decoded.height * scale).toInt().coerceAtLeast(1)
                Bitmap.createScaledBitmap(decoded, w, h, true).also {
                    if (it !== decoded) decoded.recycle()
                }
            } else {
                decoded
            }
        } catch (t: Throwable) {
            decoded.recycle()
            throw t
        }

        val jpegBytes = try {
            ByteArrayOutputStream().use { baos ->
                finalBmp.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, baos)
                baos.toByteArray()
            }
        } finally {
            finalBmp.recycle()
        }

        val dst = wallpaperFile(context)
        dst.parentFile?.mkdirs()
        val tmp = File(dst.parentFile, "$FILE_NAME.tmp")
        tmp.writeBytes(jpegBytes)
        if (!tmp.renameTo(dst)) {
            dst.writeBytes(jpegBytes)
            tmp.delete()
        }

        val stamp = System.currentTimeMillis()
        ImportedWallpaper(
            file = dst,
            version = stamp,
            base64Jpeg = Base64.encodeToString(jpegBytes, Base64.NO_WRAP),
        )
    }

    suspend fun remove(context: Context) = withContext(Dispatchers.IO) {
        runCatching { wallpaperFile(context).delete() }
    }
}
