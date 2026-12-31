package com.magpie.mobile.plugins

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.BufferedInputStream
import java.io.ByteArrayInputStream
import java.io.File
import java.io.InputStream
import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import java.util.zip.GZIPInputStream
import java.util.zip.ZipInputStream

/**
 * Safely stages a locally picked plugin file (`.tgz` / `.tar.gz`, `.zip`, or standalone `.js`/`.mjs`/`.cjs`/`.ts`)
 * from an Android SAF `OpenDocument` URI into app-private `filesDir/local-plugins/<slug>` so Go core's
 * `POST /api/plugins/add` (`plugin.IsPath(spec)`) can load, scan, and run it without any storage permissions
 * (Android 17+ safe).
 */
object LocalPluginImporter {
    private const val MAX_ARCHIVE_BYTES = 64L * 1024 * 1024
    private const val MAX_ENTRIES = 4000
    private val SCRIPT_EXTS = setOf("js", "mjs", "cjs", "ts", "mts", "cts")

    data class StagedLocalPlugin(
        val specPath: String,
        val displayName: String,
    )

    suspend fun stageFromUri(context: Context, uri: Uri): StagedLocalPlugin = withContext(Dispatchers.IO) {
        val resolver = context.applicationContext.contentResolver
        val displayName = queryDisplayName(context, uri).ifBlank { "local-plugin" }
        val bytes = resolver.openInputStream(uri)?.use { stream ->
            readBounded(stream, MAX_ARCHIVE_BYTES)
        } ?: error("无法读取所选文件")

        val root = File(context.applicationContext.filesDir, "local-plugins").apply { mkdirs() }
        stageBytes(root, displayName, bytes)
    }

    /** Pure JVM entry point (also unit-tested without Android runtime). */
    fun stageBytes(baseDir: File, fileName: String, bytes: ByteArray): StagedLocalPlugin {
        if (bytes.isEmpty()) error("所选文件为空")
        if (bytes.size.toLong() > MAX_ARCHIVE_BYTES) error("插件文件不能超过 64 MB")

        val lower = fileName.lowercase()
        val isGzip = bytes.size >= 2 && (bytes[0].toInt() and 0xFF) == 0x1F && (bytes[1].toInt() and 0xFF) == 0x8B
        val isZip = bytes.size >= 4 &&
            (bytes[0].toInt() and 0xFF) == 0x50 && (bytes[1].toInt() and 0xFF) == 0x4B &&
            (bytes[2].toInt() and 0xFF) == 0x03 && (bytes[3].toInt() and 0xFF) == 0x04
        val ext = lower.substringAfterLast('.', "")

        val shortHash = MessageDigest.getInstance("SHA-256").digest(bytes)
            .take(4).joinToString("") { "%02x".format(it) }
        val baseSlug = sanitizeSlug(
            fileName
                .removeSuffix(".tar.gz")
                .removeSuffix(".tgz")
                .removeSuffix(".zip")
                .substringBeforeLast('.', fileName),
        )
        val targetDir = File(baseDir, "$baseSlug-$shortHash")
        if (targetDir.exists()) targetDir.deleteRecursively()
        targetDir.mkdirs()

        return try {
            when {
                isGzip || lower.endsWith(".tgz") || lower.endsWith(".tar.gz") -> {
                    extractTarGz(ByteArrayInputStream(bytes), targetDir)
                    val pluginRoot = unwrapSingleRootDir(targetDir)
                    StagedLocalPlugin(
                        specPath = pluginRoot.absolutePath,
                        displayName = detectPackageName(pluginRoot) ?: fileName,
                    )
                }
                isZip || lower.endsWith(".zip") -> {
                    extractZip(ByteArrayInputStream(bytes), targetDir)
                    val pluginRoot = unwrapSingleRootDir(targetDir)
                    StagedLocalPlugin(
                        specPath = pluginRoot.absolutePath,
                        displayName = detectPackageName(pluginRoot) ?: fileName,
                    )
                }
                ext in SCRIPT_EXTS -> {
                    val safeName = sanitizeFileName(fileName)
                    val outFile = File(targetDir, safeName)
                    outFile.writeBytes(bytes)
                    StagedLocalPlugin(
                        specPath = outFile.absolutePath,
                        displayName = safeName,
                    )
                }
                else -> error("不支持的插件文件格式：$fileName（支持 .tgz / .tar.gz / .zip / .js / .mjs / .ts）")
            }
        } catch (t: Throwable) {
            targetDir.deleteRecursively()
            throw t
        }
    }

    private fun extractZip(input: InputStream, destDir: File) {
        val canonicalDest = destDir.canonicalFile
        var entries = 0
        var totalBytes = 0L
        ZipInputStream(BufferedInputStream(input)).use { zis ->
            while (true) {
                val entry = zis.nextEntry ?: break
                entries++
                if (entries > MAX_ENTRIES) error("压缩包文件数量过多（超过 $MAX_ENTRIES 个）")
                val rel = normalizeEntryPath(entry.name) ?: continue
                val target = resolveSafeChild(canonicalDest, rel)
                if (entry.isDirectory) {
                    target.mkdirs()
                } else {
                    target.parentFile?.mkdirs()
                    target.outputStream().use { out ->
                        val buf = ByteArray(16 * 1024)
                        while (true) {
                            val n = zis.read(buf)
                            if (n <= 0) break
                            totalBytes += n
                            if (totalBytes > MAX_ARCHIVE_BYTES) error("解压后体积超过 64 MB 上限")
                            out.write(buf, 0, n)
                        }
                    }
                }
                zis.closeEntry()
            }
        }
        if (entries == 0) error("ZIP 压缩包为空")
    }

    private fun extractTarGz(input: InputStream, destDir: File) {
        val canonicalDest = destDir.canonicalFile
        var entries = 0
        var totalBytes = 0L
        var paxPath: String? = null
        var gnuLongName: String? = null

        GZIPInputStream(BufferedInputStream(input)).use { tar ->
            val header = ByteArray(512)
            while (true) {
                val read = readFully(tar, header, 512)
                if (read < 512) break
                if (header.all { it == 0.toByte() }) break

                val rawName = readTarString(header, 0, 100)
                val prefix = readTarString(header, 345, 155)
                val size = parseTarSize(header, 124, 12)
                val typeFlag = header[156].toInt().toChar()

                val effectiveName = when {
                    !paxPath.isNullOrBlank() -> paxPath!!.also { paxPath = null }
                    !gnuLongName.isNullOrBlank() -> gnuLongName!!.also { gnuLongName = null }
                    prefix.isNotBlank() -> "$prefix/$rawName"
                    else -> rawName
                }

                val dataBytes = if (size > 0) {
                    totalBytes += size
                    if (totalBytes > MAX_ARCHIVE_BYTES) error("解压后体积超过 64 MB 上限")
                    val buf = ByteArray(size.toInt())
                    if (readFully(tar, buf, buf.size) < buf.size) error("tar 压缩包数据不完整")
                    val pad = ((512 - (size % 512)) % 512).toInt()
                    if (pad > 0) skipFully(tar, pad.toLong())
                    buf
                } else {
                    ByteArray(0)
                }

                when (typeFlag) {
                    'L' -> {
                        gnuLongName = String(dataBytes, StandardCharsets.UTF_8).trimEnd('\u0000', '\n', '\r')
                        continue
                    }
                    'x', 'g' -> {
                        paxPath = parsePaxPath(String(dataBytes, StandardCharsets.UTF_8))
                        continue
                    }
                    '5' -> {
                        val rel = normalizeEntryPath(effectiveName) ?: continue
                        resolveSafeChild(canonicalDest, rel).mkdirs()
                        entries++
                    }
                    '\u0000', '0' -> {
                        val rel = normalizeEntryPath(effectiveName) ?: continue
                        entries++
                        if (entries > MAX_ENTRIES) error("压缩包文件数量过多（超过 $MAX_ENTRIES 个）")
                        val target = resolveSafeChild(canonicalDest, rel)
                        target.parentFile?.mkdirs()
                        target.writeBytes(dataBytes)
                    }
                    else -> {
                        // Ignore symlinks / device nodes / extended headers safely
                    }
                }
            }
        }
        if (entries == 0) error("TGZ 压缩包为空")
    }

    private fun parsePaxPath(pax: String): String? {
        for (line in pax.lineSequence()) {
            val sp = line.indexOf(' ')
            if (sp <= 0) continue
            val kv = line.substring(sp + 1)
            if (kv.startsWith("path=")) return kv.removePrefix("path=").trimEnd('\n', '\r')
        }
        return null
    }

    private fun readTarString(buf: ByteArray, offset: Int, len: Int): String {
        var end = offset
        val max = offset + len
        while (end < max && buf[end] != 0.toByte()) end++
        return String(buf, offset, end - offset, StandardCharsets.UTF_8)
    }

    private fun parseTarSize(buf: ByteArray, offset: Int, len: Int): Long {
        if ((buf[offset].toInt() and 0x80) != 0) {
            // Base-256 GNU binary size
            var v = 0L
            for (i in 1 until len) {
                v = (v shl 8) or (buf[offset + i].toLong() and 0xFFL)
            }
            return v
        }
        val text = readTarString(buf, offset, len).trim()
        if (text.isEmpty()) return 0L
        return text.toLongOrNull(8) ?: error("无效的 tar 文件大小字段：$text")
    }

    private fun readFully(input: InputStream, dst: ByteArray, count: Int): Int {
        var off = 0
        while (off < count) {
            val n = input.read(dst, off, count - off)
            if (n < 0) break
            off += n
        }
        return off
    }

    private fun skipFully(input: InputStream, count: Long) {
        var left = count
        val scratch = ByteArray(512)
        while (left > 0) {
            val n = input.read(scratch, 0, minOf(left, scratch.size.toLong()).toInt())
            if (n < 0) break
            left -= n
        }
    }

    private fun normalizeEntryPath(raw: String): String? {
        val cleaned = raw.replace('\\', '/').trimStart('/')
        if (cleaned.isEmpty() || cleaned == "." || cleaned == "./") return null
        val parts = cleaned.split('/').filter { it.isNotEmpty() && it != "." }
        if (parts.isEmpty()) return null
        if (parts.any { it == ".." || it.contains('\u0000') }) {
            error("检测到非法路径穿越条目：$raw")
        }
        // Skip macOS AppleDouble / metadata noise
        if (parts.first() == "__MACOSX" || parts.last().startsWith("._")) return null
        return parts.joinToString("/")
    }

    private fun resolveSafeChild(canonicalDest: File, rel: String): File {
        val out = File(canonicalDest, rel).canonicalFile
        val rootPath = canonicalDest.path
        if (out.path != rootPath && !out.path.startsWith(rootPath + File.separator)) {
            error("检测到非法路径穿越条目：$rel")
        }
        return out
    }

    private fun unwrapSingleRootDir(dir: File): File {
        val children = dir.listFiles()?.filter { it.name != "__MACOSX" && !it.name.startsWith("._") }.orEmpty()
        if (children.size == 1 && children[0].isDirectory) {
            val sub = children[0]
            val hasPkgOrIndex = File(sub, "package.json").isFile ||
                listOf("index.js", "index.mjs", "index.cjs", "index.ts").any { File(sub, it).isFile }
            if (hasPkgOrIndex || sub.name == "package") {
                return sub
            }
        }
        return dir
    }

    private fun detectPackageName(dir: File): String? {
        val pj = File(dir, "package.json")
        if (!pj.isFile) return null
        return runCatching {
            val text = pj.readText(StandardCharsets.UTF_8)
            val m = Regex("\"name\"\\s*:\\s*\"([^\"]+)\"").find(text)
            m?.groupValues?.getOrNull(1)?.takeIf { it.isNotBlank() }
        }.getOrNull()
    }

    private fun queryDisplayName(context: Context, uri: Uri): String =
        runCatching {
            context.applicationContext.contentResolver.query(
                uri,
                arrayOf(OpenableColumns.DISPLAY_NAME),
                null,
                null,
                null,
            )?.use { cursor ->
                if (cursor.moveToFirst()) cursor.getString(0) else null
            }
        }.getOrNull().orEmpty().ifBlank {
            uri.lastPathSegment?.substringAfterLast('/')?.substringAfterLast(':') ?: "local-plugin"
        }

    private fun readBounded(stream: InputStream, limit: Long): ByteArray {
        val out = java.io.ByteArrayOutputStream()
        val buf = ByteArray(16 * 1024)
        var total = 0L
        while (true) {
            val n = stream.read(buf)
            if (n < 0) break
            total += n
            if (total > limit) error("插件文件超过 ${limit / (1024 * 1024)} MB 上限")
            out.write(buf, 0, n)
        }
        return out.toByteArray()
    }

    private fun sanitizeSlug(raw: String): String =
        raw.lowercase()
            .replace(Regex("[^a-z0-9._-]+"), "-")
            .trim('-', '.')
            .take(40)
            .ifBlank { "plugin" }

    private fun sanitizeFileName(raw: String): String {
        val base = raw.substringAfterLast('/').substringAfterLast('\\')
            .replace(Regex("[^A-Za-z0-9._-]+"), "_")
            .trimStart('.')
        return base.ifBlank { "plugin.js" }
    }
}
