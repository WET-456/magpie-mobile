package com.magpie.mobile.core

import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class MagpiePeerLinkTest {

    @Test
    fun roundTripsMagpiePeerUri() {
        val link = MagpiePeerLink.buildPeerLink(
            gatewayUrl = "http://192.168.1.25:3425/v1",
            apiKey = "sk-magpie-key-abc123",
            name = "主力手机",
        )
        assertEquals(
            "magpie-peer://connect?url=http%3A%2F%2F192.168.1.25%3A3425&key=sk-magpie-key-abc123&name=%E4%B8%BB%E5%8A%9B%E6%89%8B%E6%9C%BA",
            link,
        )

        val parsed = MagpiePeerLink.parsePeerInput(link)
        assertNotNull(parsed)
        assertEquals("http://192.168.1.25:3425", parsed!!.gatewayRoot)
        assertEquals("sk-magpie-key-abc123", parsed.apiKey)
        assertEquals("主力手机", parsed.name)
    }

    @Test
    fun parsesMultiLineUrlAndKeyOrBareHostPort() {
        val multi = MagpiePeerLink.parsePeerInput(
            "电脑 Magpie 地址：\nhttp://100.64.12.8:3425/v1/chat/completions\nKey: sk-magpie-key-tailscale99",
        )
        assertNotNull(multi)
        assertEquals("http://100.64.12.8:3425", multi!!.gatewayRoot)
        assertEquals("sk-magpie-key-tailscale99", multi.apiKey)

        val bare = MagpiePeerLink.parsePeerInput("192.168.31.10:3425/v1")
        assertNotNull(bare)
        assertEquals("http://192.168.31.10:3425", bare!!.gatewayRoot)
        assertEquals("", bare.apiKey)

        assertNull(MagpiePeerLink.parsePeerInput("   "))
    }

    @Test
    fun buildsRemoteMagpieSavePayloadAndWebControlUrls() {
        val payload = MagpiePeerLink.buildRemoteMagpiePayload(
            name = "Office PC",
            gatewayUrl = "192.168.1.88:3425/v1",
            apiKey = "sk-magpie-key-office",
        )
        assertEquals("true", payload["new"]?.jsonPrimitive?.content)
        assertEquals("remote-magpie", payload["preset"]?.jsonPrimitive?.content)
        assertEquals("peer-office-pc", payload["id"]?.jsonPrimitive?.content)
        assertEquals("Office PC", payload["name"]?.jsonPrimitive?.content)
        assertEquals("http://192.168.1.88:3425/v1", payload["chat"]?.jsonPrimitive?.content)
        assertEquals("sk-magpie-key-office", payload["key"]?.jsonPrimitive?.content)

        val webUrls = MagpiePeerLink.peerWebControlUrls(
            lanGatewayUrls = listOf("http://192.168.1.88:3425", "http://100.64.0.2:3425"),
            webPort = 3430,
            webKey = "secret1234567890",
        )
        assertEquals(
            listOf(
                "http://192.168.1.88:3430/?k=secret1234567890",
                "http://100.64.0.2:3430/?k=secret1234567890",
            ),
            webUrls,
        )
    }
}
