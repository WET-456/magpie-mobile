package com.magpie.mobile.agents

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import java.io.ByteArrayOutputStream
import java.nio.charset.StandardCharsets
import java.util.zip.GZIPOutputStream

sealed interface DshExportResult {
    data class Saved(val uri: Uri, val displayPath: String) : DshExportResult
    data object NeedsSaf : DshExportResult
    data class Failed(val message: String) : DshExportResult
}

/**
 * Packages the bundled pure-ESM `dsh-magpie-bridge` Cordis plugin into a deterministic npm-style
 * `.tgz` archive with the user's live Magpie gateway URL and `mobile-dsh-go` caller key baked into
 * `cordis.patch.yml`, then writes it cleanly to shared Downloads via MediaStore (zero storage
 * permissions, zero cross-app filesystem writes — Android 17+ safe).
 */
object DshBridgePackager {
    const val VERSION = "0.3.0"
    const val FILE_NAME = "dsh-magpie-bridge-$VERSION.tgz"
    private const val ASSET_DIR = "dsh-magpie-bridge"
    private const val FIXED_MTIME = 1700000000L

    private val BUNDLED_FILES = listOf(
        "package.json",
        "cordis.patch.yml",
        "lib/index.js",
        "README.md",
    )

    fun buildTgz(
        context: Context,
        gatewayUrl: String,
        apiKey: String,
        defaultModel: String = "",
    ): ByteArray {
        val entries = linkedMapOf<String, ByteArray>()
        val assets = context.assets
        for (rel in BUNDLED_FILES) {
            val raw = assets.open("$ASSET_DIR/$rel").use { it.readBytes() }
            val bytes = if (rel == "cordis.patch.yml") {
                MobileAgentConfigBuilder.dshBridgePatch(gatewayUrl, apiKey, defaultModel)
                    .toByteArray(StandardCharsets.UTF_8)
            } else {
                raw
            }
            entries["package/$rel"] = bytes
        }
        return buildTarGz(entries)
    }

    /** Pure JVM ustar + gzip packager (deterministic headers, zero external dependencies). */
    fun buildTarGz(entries: Map<String, ByteArray>): ByteArray {
        val out = ByteArrayOutputStream()
        GZIPOutputStream(out).use { gzip ->
            for ((path, body) in entries) {
                gzip.write(buildUstarHeader(path, body.size.toLong()))
                gzip.write(body)
                val rem = body.size % 512
                if (rem != 0) gzip.write(ByteArray(512 - rem))
            }
            // Two 512-byte zero blocks terminate a valid tar archive
            gzip.write(ByteArray(1024))
        }
        return out.toByteArray()
    }

    private fun buildUstarHeader(name: String, size: Long): ByteArray {
        val header = ByteArray(512)
        val nameBytes = name.toByteArray(StandardCharsets.UTF_8)
        require(nameBytes.size <= 100) { "tar entry path too long: $name" }

        System.arraycopy(nameBytes, 0, header, 0, nameBytes.size)
        writeAscii(header, 100, "0000644\u0000")
        writeAscii(header, 108, "0000000\u0000")
        writeAscii(header, 116, "0000000\u0000")
        writeAscii(header, 124, size.toString(8).padStart(11, '0') + "\u0000")
        writeAscii(header, 136, FIXED_MTIME.toString(8).padStart(11, '0') + "\u0000")
        // Checksum field filled with spaces while computing checksum
        for (i in 148 until 156) header[i] = ' '.code.toByte()
        header[156] = '0'.code.toByte() // regular file
        writeAscii(header, 257, "ustar\u0000")
        writeAscii(header, 263, "00")

        var sum = 0L
        for (b in header) sum += (b.toInt() and 0xFF)
        val chk = sum.toString(8).padStart(6, '0') + "\u0000 "
        writeAscii(header, 148, chk)
        return header
    }

    private fun writeAscii(dst: ByteArray, offset: Int, text: String) {
        val bytes = text.toByteArray(StandardCharsets.US_ASCII)
        System.arraycopy(bytes, 0, dst, offset, bytes.size)
    }

    /**
     * API 29+: writes directly to `Downloads/Magpie/dsh-magpie-bridge-0.3.0.tgz` via MediaStore
     * (overwriting our own existing file if present, zero permissions).
     * API 26-28: returns [DshExportResult.NeedsSaf] so the caller launches `CreateDocument`.
     */
    fun exportToDownloads(context: Context, bytes: ByteArray): DshExportResult {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            return DshExportResult.NeedsSaf
        }
        return runCatching {
            val resolver = context.contentResolver
            val collection = MediaStore.Downloads.EXTERNAL_CONTENT_URI
            val relPath = "${Environment.DIRECTORY_DOWNLOADS}/Magpie"
            val displayPath = "下载/Magpie/$FILE_NAME"

            // Reuse our own prior entry if present so repeated exports don't pile up "(1)" copies
            val existingUri: Uri? = resolver.query(
                collection,
                arrayOf(MediaStore.Downloads._ID),
                "${MediaStore.Downloads.DISPLAY_NAME} = ? AND ${MediaStore.Downloads.RELATIVE_PATH} LIKE ?",
                arrayOf(FILE_NAME, "$relPath%"),
                null,
            )?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val id = cursor.getLong(0)
                    Uri.withAppendedPath(collection, id.toString())
                } else null
            }

            if (existingUri != null) {
                resolver.openOutputStream(existingUri, "wt")?.use { it.write(bytes) }
                    ?: error("无法写入已存在的插件包")
                return@runCatching DshExportResult.Saved(existingUri, displayPath)
            }

            val values = ContentValues().apply {
                put(MediaStore.Downloads.DISPLAY_NAME, FILE_NAME)
                // Use octet-stream so Android MediaStore keeps the exact `.tgz` extension
                // instead of auto-appending `.gz` (`*.tgz.gz`) from `application/gzip`.
                put(MediaStore.Downloads.MIME_TYPE, "application/octet-stream")
                put(MediaStore.Downloads.RELATIVE_PATH, relPath)
                put(MediaStore.Downloads.IS_PENDING, 1)
            }
            val uri = resolver.insert(collection, values) ?: error("无法在下载目录创建文件")
            try {
                resolver.openOutputStream(uri, "w")?.use { it.write(bytes) }
                    ?: error("无法打开下载目录输出流")
                val done = ContentValues().apply { put(MediaStore.Downloads.IS_PENDING, 0) }
                resolver.update(uri, done, null, null)
            } catch (t: Throwable) {
                runCatching { resolver.delete(uri, null, null) }
                throw t
            }
            DshExportResult.Saved(uri, displayPath)
        }.getOrElse { err ->
            DshExportResult.Failed(err.message ?: "导出插件包失败")
        }
    }

    fun writeToSafUri(context: Context, uri: Uri, bytes: ByteArray): DshExportResult =
        runCatching {
            context.contentResolver.openOutputStream(uri, "wt")?.use { it.write(bytes) }
                ?: error("无法写入所选目标文件")
            DshExportResult.Saved(uri, FILE_NAME)
        }.getOrElse { err ->
            DshExportResult.Failed(err.message ?: "写入文件失败")
        }
}
