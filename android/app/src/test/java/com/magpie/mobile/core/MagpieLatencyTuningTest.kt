package com.magpie.mobile.core

import com.magpie.mobile.data.RouteTry
import com.magpie.mobile.data.RouteTryNet
import com.magpie.mobile.ui.routing.formatTryNetSummary
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MagpieLatencyTuningTest {
    private val json = Json { ignoreUnknownKeys = true }

    @Test
    fun memoryBudgetsScaleWithDeviceRam() {
        val gb = 1024L * 1024L * 1024L
        assertEquals(AndroidMemoryBudgets(goMemLimitMiB = 256, bunHeavyMb = 280), computeAndroidMemoryBudgets(4L * gb))
        assertEquals(AndroidMemoryBudgets(goMemLimitMiB = 384, bunHeavyMb = 384), computeAndroidMemoryBudgets(8L * gb))
        assertEquals(AndroidMemoryBudgets(goMemLimitMiB = 512, bunHeavyMb = 512), computeAndroidMemoryBudgets(12L * gb))
        assertEquals(AndroidMemoryBudgets(goMemLimitMiB = 512, bunHeavyMb = 512), computeAndroidMemoryBudgets(16L * gb))
        assertEquals(AndroidMemoryBudgets(goMemLimitMiB = 256, bunHeavyMb = 280), computeAndroidMemoryBudgets(0L))
    }

    @Test
    fun routeTryDeserializesTryNetAndFormatsSummary() {
        val raw = """
            {
              "id": "benchds",
              "model": "deepseek-chat",
              "done": true,
              "status": 200,
              "ms": 920,
              "ttft": 640,
              "net": {
                "own": 8.4,
                "dns": 19.5,
                "connect": 6.1,
                "tls": 128.0,
                "send": 2.1,
                "wait": 475.2,
                "head": 639.3
              }
            }
        """.trimIndent()
        val tr = json.decodeFromString(RouteTry.serializer(), raw)
        val summary = formatTryNetSummary(tr)
        assertTrue(summary.contains("网关 8ms"))
        assertTrue(summary.contains("DNS 19ms"))
        assertTrue(summary.contains("TCP 6ms"))
        assertTrue(summary.contains("TLS 128ms"))
        assertTrue(summary.contains("厂商等待 475ms"))
    }

    @Test
    fun routeTryFormatsReusedAndPluginOrigin() {
        val reused = RouteTry(
            net = RouteTryNet(own = 6.0, reused = true, send = 1.5, wait = 1250.0),
        )
        val reusedText = formatTryNetSummary(reused)
        assertTrue(reusedText.contains("连接复用"))
        assertTrue(reusedText.contains("厂商等待 1.25s"))

        val pluginTry = RouteTry(sentBy = "plugin")
        assertTrue(formatTryNetSummary(pluginTry).contains("插件直连"))
    }
}
