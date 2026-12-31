package com.magpie.mobile.plugins

import com.magpie.mobile.agents.DshBridgePackager
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.charset.StandardCharsets
import java.nio.file.Files
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class LocalPluginImporterTest {

    @Test
    fun stagesNpmStyleTgzAndUnwrapsPackageDir() {
        val tmp = Files.createTempDirectory("local-plugin-tgz").toFile()
        try {
            val tgz = DshBridgePackager.buildTarGz(
                linkedMapOf(
                    "package/package.json" to """{"name":"@demo/my-plugin","version":"1.0.0","main":"index.js"}""".toByteArray(StandardCharsets.UTF_8),
                    "package/index.js" to "export default function() {}\n".toByteArray(StandardCharsets.UTF_8),
                ),
            )
            val staged = LocalPluginImporter.stageBytes(tmp, "my-plugin-1.0.0.tgz", tgz)
            assertEquals("@demo/my-plugin", staged.displayName)
            val root = File(staged.specPath)
            assertTrue(root.isDirectory)
            assertTrue(File(root, "package.json").isFile)
            assertTrue(File(root, "index.js").isFile)
        } finally {
            tmp.deleteRecursively()
        }
    }

    @Test
    fun stagesZipArchiveAndUnwrapsSingleWrapperFolder() {
        val tmp = Files.createTempDirectory("local-plugin-zip").toFile()
        try {
            val baos = ByteArrayOutputStream()
            ZipOutputStream(baos).use { zos ->
                zos.putNextEntry(ZipEntry("cool-plugin-main/package.json"))
                zos.write("""{"name":"cool-plugin","main":"index.mjs"}""".toByteArray(StandardCharsets.UTF_8))
                zos.closeEntry()
                zos.putNextEntry(ZipEntry("cool-plugin-main/index.mjs"))
                zos.write("export const x = 1\n".toByteArray(StandardCharsets.UTF_8))
                zos.closeEntry()
            }
            val staged = LocalPluginImporter.stageBytes(tmp, "cool-plugin.zip", baos.toByteArray())
            assertEquals("cool-plugin", staged.displayName)
            assertTrue(File(staged.specPath, "index.mjs").isFile)
        } finally {
            tmp.deleteRecursively()
        }
    }

    @Test
    fun stagesSingleJsPluginFile() {
        val tmp = Files.createTempDirectory("local-plugin-js").toFile()
        try {
            val staged = LocalPluginImporter.stageBytes(
                tmp,
                "custom-hook.mjs",
                "export default () => ({})\n".toByteArray(StandardCharsets.UTF_8),
            )
            assertEquals("custom-hook.mjs", staged.displayName)
            val f = File(staged.specPath)
            assertTrue(f.isFile)
            assertEquals("custom-hook.mjs", f.name)
        } finally {
            tmp.deleteRecursively()
        }
    }

    @Test
    fun rejectsZipSlipPathTraversal() {
        val tmp = Files.createTempDirectory("local-plugin-slip").toFile()
        try {
            val baos = ByteArrayOutputStream()
            ZipOutputStream(baos).use { zos ->
                zos.putNextEntry(ZipEntry("../../evil.js"))
                zos.write("bad".toByteArray(StandardCharsets.UTF_8))
                zos.closeEntry()
            }
            try {
                LocalPluginImporter.stageBytes(tmp, "evil.zip", baos.toByteArray())
                fail("expected Zip-Slip traversal error")
            } catch (e: IllegalStateException) {
                assertTrue(e.message.orEmpty().contains("路径穿越"))
            }
        } finally {
            tmp.deleteRecursively()
        }
    }

    @Test
    fun rejectsUnsupportedExtension() {
        val tmp = Files.createTempDirectory("local-plugin-bad").toFile()
        try {
            try {
                LocalPluginImporter.stageBytes(tmp, "photo.png", byteArrayOf(1, 2, 3, 4))
                fail("expected unsupported format error")
            } catch (e: IllegalStateException) {
                assertTrue(e.message.orEmpty().contains("不支持的插件文件格式"))
            }
        } finally {
            tmp.deleteRecursively()
        }
    }
}
