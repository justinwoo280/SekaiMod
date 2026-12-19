package io.nekohasekai.sagernet.fmt

import com.esotericsoftware.kryo.io.ByteBufferInput
import com.esotericsoftware.kryo.io.ByteBufferOutput
import io.nekohasekai.sagernet.fmt.v2ray.VMessBean
import io.nekohasekai.sagernet.fmt.v2ray.buildSingBoxOutboundStandardV2RayBean
import io.nekohasekai.sagernet.fmt.v2ray.parseDuckSoft
import io.nekohasekai.sagernet.fmt.v2ray.toUriVMessVLESSTrojan
import moe.matsuri.nb4a.SingBoxOptions.OutboundTLSOptions
import moe.matsuri.nb4a.SingBoxOptions.Outbound_VLESSOptions
import moe.matsuri.nb4a.SingBoxOptions.V2RayTransportOptions_XHTTPOptions
import moe.matsuri.nb4a.proxy.ewp.EwpBean
import moe.matsuri.nb4a.proxy.ewp.buildSingBoxOutboundEwpBean
import moe.matsuri.nb4a.proxy.ewp.parseEwp
import moe.matsuri.nb4a.proxy.ewp.toUri
import moe.matsuri.nb4a.utils.JavaUtil.gson
import okhttp3.HttpUrl.Companion.toHttpUrl
import org.junit.Assert.*
import org.junit.Test

class BrowserXhttpTest {
    private fun vless() = VMessBean().apply {
        alterId = -1
        initializeDefaultValues()
        type = "xhttp"
        security = "tls"
        xhttpBrowser = true
        xhttpXmuxMaxConcurrency = "4-8"
        allowInsecure = true
        utlsFingerprint = "firefox"
        alpn = "h3"
        sni = "inner.example.com"
        uuid = "11111111-2222-3333-4444-555555555555"
    }

    private fun ewp() = EwpBean().apply {
        initializeDefaultValues()
        type = "xhttp"
        xhttpBrowser = true
        xhttpXmuxMaxConcurrency = "4-8"
        allowInsecure = true
        utlsFingerprint = "firefox"
        alpn = "h3"
        tlsFragment = true
        tlsRecordFragment = true
        sni = "inner.example.com"
        uuid = "11111111-2222-3333-4444-555555555555"
        serverPublicKey = "test-server-key"
        serverId = "test-server"
        routeEpoch = 7
    }

    private fun assertBrowserTls(tls: OutboundTLSOptions, alpn: List<String> = listOf("h3")) {
        assertEquals(false, tls.insecure)
        assertNull(tls.utls)
        assertEquals(alpn, tls.alpn)
        assertNull(tls.fragment)
        assertNull(tls.record_fragment)
        assertEquals("inner.example.com", tls.server_name)
    }

    @Test fun savedProfilesRetainBrowserAndAdjacentFields() {
        val beans = listOf(vless(), ewp())
        for (bean in beans) {
            bean.name = "Browser profile"
            bean.customOutboundJson = "{\"detour\":\"direct\"}"
            when (bean) {
                is VMessBean -> bean.xhttpGRPCFraming = true
                is EwpBean -> bean.xhttpGRPCFraming = true
            }
            val restored = bean.clone()
            assertEquals(gson.toJson(bean), gson.toJson(restored))
        }
        assertTrue(vless().clone().xhttpBrowser)
        assertTrue(ewp().clone().xhttpBrowser)
        assertFalse(VMessBean().apply { initializeDefaultValues() }.xhttpBrowser)
        assertFalse(EwpBean().apply { initializeDefaultValues() }.xhttpBrowser)
        assertFalse(VMessBean().apply { initializeDefaultValues() }.xhttpGRPCFraming)
        assertFalse(EwpBean().apply { initializeDefaultValues() }.xhttpGRPCFraming)
        assertFalse(EwpBean().apply { initializeDefaultValues() }.earlyServerFinished)
    }

    @Test fun browserAlpnSurvivesConfigAndShareLinks() {
        for (value in listOf("", "h2", "http/1.1", "h3", "h2,http/1.1")) {
            val standard = vless().apply { alpn = value }
            val ewp = ewp().apply { alpn = value }
            val expected = value.takeIf { it.isNotBlank() }?.split(",")
            val standardOutbound = buildSingBoxOutboundStandardV2RayBean(standard) as Outbound_VLESSOptions
            assertEquals(expected, standardOutbound.tls.alpn)
            assertEquals(expected, buildSingBoxOutboundEwpBean(ewp).tls.alpn)

            val link = standard.toUriVMessVLESSTrojan(false).replace("vless://", "https://").toHttpUrl()
            val imported = VMessBean().apply {
                alterId = -1
                parseDuckSoft(link)
                initializeDefaultValues()
            }
            assertEquals(value, imported.alpn)
            assertTrue(imported.xhttpBrowser)
            val importedEwp = parseEwp(ewp.toUri()).apply { initializeDefaultValues() }
            assertEquals(value, importedEwp.alpn)
            assertTrue(importedEwp.xhttpBrowser)
        }
    }

    @Test fun earlyServerFinishedIsSerializedFormattedAndShared() {
        val bean = ewp().apply {
            type = "tcp"
            earlyServerFinished = true
        }

        val outbound = buildSingBoxOutboundEwpBean(bean)
        assertTrue(outbound.early_server_finished)
        assertTrue(gson.toJsonTree(outbound.asMap()).asJsonObject["early_server_finished"].asBoolean)

        val restored = parseEwp(bean.toUri()).apply { initializeDefaultValues() }
        assertTrue(restored.earlyServerFinished)
        assertTrue(bean.clone().earlyServerFinished)
    }

    @Test fun browserNormalizesModesAndDropsIncompatibleSettings() {
        for (mode in listOf("auto", "stream-one", "packet-up", "stream-up")) {
            val standard = buildSingBoxOutboundStandardV2RayBean(vless().apply {
                xhttpMode = mode
            }) as Outbound_VLESSOptions
            val ewp = buildSingBoxOutboundEwpBean(ewp().apply { xhttpMode = mode })
            for (transport in listOf(standard.transport, ewp.transport)) {
                transport as V2RayTransportOptions_XHTTPOptions
                assertTrue(transport.browser)
                assertEquals(if (mode == "auto") "packet-up" else mode, transport.mode)
                assertNull(transport.grpc_framing)
                assertNull(transport.xmux)
            }
            assertBrowserTls(standard.tls)
            assertBrowserTls(ewp.tls)
        }
    }

    @Test fun framingSelectsStreamingModesForBothClients() {
        for (browser in listOf(false, true)) {
            for (mode in listOf("auto", "packet-up", "stream-up", "stream-one")) {
                val standard = buildSingBoxOutboundStandardV2RayBean(vless().apply {
                    xhttpBrowser = browser
                    xhttpGRPCFraming = true
                    xhttpMode = mode
                }) as Outbound_VLESSOptions
                val ewp = buildSingBoxOutboundEwpBean(ewp().apply {
                    xhttpBrowser = browser
                    xhttpGRPCFraming = true
                    xhttpMode = mode
                })
                for (transport in listOf(standard.transport, ewp.transport)) {
                    transport as V2RayTransportOptions_XHTTPOptions
                    assertTrue(transport.grpc_framing)
                    assertEquals(if (mode == "stream-up") mode else "stream-one", transport.mode)
                }
            }
        }
    }

    private fun legacyBytes(bean: AbstractBean, version: Int, trailingBytes: Int = 5): ByteArray {
        val body = ByteBufferOutput(4096, -1).apply { bean.serialize(this) }.toBytes()
        // Previous schemas have the same body except the newest trailing
        // protocol fields.
        return ByteBufferOutput(4096, -1).apply {
            writeInt(version)
            writeBytes(body, 4, body.size - trailingBytes)
            writeInt(1)
            writeString(bean.name)
            writeString(bean.customOutboundJson)
            writeString(bean.customConfigJson)
        }.toBytes()
    }

    @Test fun previousProfileSchemasKeepFieldsAndDefaultFramingOff() {
        val standard = vless().apply {
            name = "Legacy VLESS"
            xhttpMode = "stream-up"
            xhttpGRPCFraming = true
            customOutboundJson = "{\"detour\":\"direct\"}"
        }
        val ewp = ewp().apply {
            name = "Legacy EWP"
            xhttpGRPCFraming = true
            customConfigJson = "{\"log\":{\"level\":\"debug\"}}"
        }
        val restoredStandard = VMessBean().apply {
            deserializeFromBuffer(ByteBufferInput(legacyBytes(standard, 7, trailingBytes = 6)))
            initializeDefaultValues()
        }
        val restoredEwp = EwpBean().apply {
            deserializeFromBuffer(ByteBufferInput(legacyBytes(ewp, 4, trailingBytes = 7)))
            initializeDefaultValues()
        }
        assertFalse(restoredStandard.xhttpGRPCFraming)
        assertFalse(restoredEwp.xhttpGRPCFraming)
        standard.xhttpGRPCFraming = false
        ewp.xhttpGRPCFraming = false
        assertEquals(gson.toJson(standard), gson.toJson(restoredStandard))
        assertEquals(gson.toJson(ewp), gson.toJson(restoredEwp))
    }

    @Test fun disablingBrowserPreservesOrdinaryXhttpSettings() {
        val standard = buildSingBoxOutboundStandardV2RayBean(vless().apply {
            xhttpBrowser = false
            xhttpMode = "stream-one"
        }) as Outbound_VLESSOptions
        val ewp = buildSingBoxOutboundEwpBean(ewp().apply {
            xhttpBrowser = false
            xhttpMode = "stream-one"
        })
        for (transport in listOf(standard.transport, ewp.transport)) {
            transport as V2RayTransportOptions_XHTTPOptions
            assertFalse(transport.browser)
            assertEquals("stream-one", transport.mode)
            assertEquals("4-8", transport.xmux.max_concurrency)
        }
        for (tls in listOf(standard.tls, ewp.tls)) {
            assertTrue(tls.insecure)
            assertEquals("firefox", tls.utls.fingerprint)
            assertEquals(listOf("h3"), tls.alpn)
        }
        assertTrue(ewp.tls.fragment)
        assertTrue(ewp.tls.record_fragment)
    }

    @Test fun browserRealityExcludesEchAndCustomCertificates() {
        val standard = buildSingBoxOutboundStandardV2RayBean(vless().apply {
            alpn = "h2"
            realityPubKey = "test-reality-key"
            realityShortId = "abcd"
            enableECH = true
            certificates = "custom CA"
        }) as Outbound_VLESSOptions
        val ewp = buildSingBoxOutboundEwpBean(ewp().apply {
            alpn = "h2"
            realityPubKey = "test-reality-key"
            realityShortId = "abcd"
            enableECH = true
            certificates = "custom CA"
        })
        for (tls in listOf(standard.tls, ewp.tls)) {
            assertBrowserTls(tls, listOf("h2"))
            assertEquals("test-reality-key", tls.reality.public_key)
            assertEquals("abcd", tls.reality.short_id)
            assertNull(tls.ech)
            assertNull(tls.certificate)
        }
    }

    @Test fun realityCanDisableX25519MLKEM768ForNativeTls() {
        val standard = buildSingBoxOutboundStandardV2RayBean(vless().apply {
            xhttpBrowser = false
            realityPubKey = "test-reality-key"
            realityShortId = "abcd"
            disableX25519MLKEM768 = true
        }) as Outbound_VLESSOptions
        val ewp = buildSingBoxOutboundEwpBean(ewp().apply {
            xhttpBrowser = false
            realityPubKey = "test-reality-key"
            realityShortId = "abcd"
            disableX25519MLKEM768 = true
        })

        assertTrue(standard.tls.reality.disable_x25519mlkem768)
        assertTrue(ewp.tls.reality.disable_x25519mlkem768)
    }

    @Test fun browserEchKeepsLookupNameAndNativeAlpn() {
        val standard = buildSingBoxOutboundStandardV2RayBean(vless().apply {
            enableECH = true
            echQueryServerName = "ech.example.com"
            alpn = "h2,http/1.1"
        }) as Outbound_VLESSOptions
        val ewp = buildSingBoxOutboundEwpBean(ewp().apply {
            enableECH = true
            echQueryServerName = "ech.example.com"
            alpn = "h2,http/1.1"
        })
        for (tls in listOf(standard.tls, ewp.tls)) {
            assertTrue(tls.ech.enabled)
            assertEquals("ech.example.com", tls.ech.query_server_name)
            assertEquals(listOf("h2", "http/1.1"), tls.alpn)
            assertNull(tls.reality)
        }
    }

    @Test fun shareLinksRetainBrowserModeAndReality() {
        val standard = vless().apply { xhttpMode = "stream-up" }
        val link = standard.toUriVMessVLESSTrojan(false).replace("vless://", "https://").toHttpUrl()
        val imported = VMessBean().apply {
            alterId = -1
            parseDuckSoft(link)
            initializeDefaultValues()
        }
        assertTrue(imported.xhttpBrowser)
        assertEquals("stream-up", imported.xhttpMode)
        assertEquals("h3", imported.alpn)
        assertNull(link.queryParameter("fp"))
        assertNull(link.queryParameter("allowInsecure"))

        val ewp = ewp().apply {
            alpn = "h2"
            realityPubKey = "test-reality-key"
            realityShortId = "abcd"
        }
        val importedEwp = parseEwp(ewp.toUri()).apply { initializeDefaultValues() }
        assertTrue(importedEwp.xhttpBrowser)
        assertEquals("packet-up", importedEwp.xhttpMode)
        assertEquals(ewp.realityPubKey, importedEwp.realityPubKey)
        assertEquals(ewp.realityShortId, importedEwp.realityShortId)
        assertEquals(ewp.serverPublicKey, importedEwp.serverPublicKey)
        assertEquals(ewp.routeEpoch, importedEwp.routeEpoch)
        assertEquals("h2", importedEwp.alpn)
    }

    @Test fun customOverridesCannotUndoBrowserSettings() {
        val outbound = buildSingBoxOutboundStandardV2RayBean(vless()) as Outbound_VLESSOptions
        outbound._hack_custom_config = sanitizeBrowserXHTTPOutboundJson("""
            {"detour":"direct", "transport":{"browser":false,"mode":"stream-one",
              "xmux":{"max_concurrency":"8-16"},"path":"/custom"},
             "tls":{"insecure":true,"utls":{"enabled":true,"fingerprint":"firefox"},
              "alpn":["h2"],"server_name":"custom.example.com"}}
        """.trimIndent())
        val json = gson.toJsonTree(outbound.asMap()).asJsonObject
        val transport = json.getAsJsonObject("transport")
        assertTrue(transport["browser"].asBoolean)
        assertEquals("packet-up", transport["mode"].asString)
        assertFalse(transport.has("xmux"))
        assertEquals("/custom", transport["path"].asString)
        val tls = json.getAsJsonObject("tls")
        assertFalse(tls["insecure"].asBoolean)
        assertFalse(tls.has("utls"))
        assertEquals(listOf("h2"), tls.getAsJsonArray("alpn").map { it.asString })
        assertEquals("custom.example.com", tls["server_name"].asString)
        assertEquals("direct", json["detour"].asString)
    }

    @Test fun framedLinksPreserveModeAndProtocol() {
        for (browser in listOf(false, true)) {
            for (mode in listOf("stream-up", "stream-one")) {
                val standard = vless().apply {
                    xhttpBrowser = browser
                    xhttpGRPCFraming = true
                    xhttpMode = mode
                }
                val link = standard.toUriVMessVLESSTrojan(false).replace("vless://", "https://").toHttpUrl()
                val restored = VMessBean().apply {
                    alterId = -1
                    parseDuckSoft(link)
                    initializeDefaultValues()
                }
                assertTrue(restored.xhttpGRPCFraming)
                assertEquals(mode, restored.xhttpMode)
                assertEquals(browser, restored.xhttpBrowser)
                val ewp = ewp().apply {
                    xhttpBrowser = browser
                    xhttpGRPCFraming = true
                    xhttpMode = mode
                }
                val restoredEwp = parseEwp(ewp.toUri()).apply { initializeDefaultValues() }
                assertTrue(restoredEwp.xhttpGRPCFraming)
                assertEquals(mode, restoredEwp.xhttpMode)
                assertEquals(browser, restoredEwp.xhttpBrowser)
                assertEquals(ewp.serverPublicKey, restoredEwp.serverPublicKey)
            }
        }
    }

    @Test fun customOverridesCannotDisableFraming() {
        val outbound = buildSingBoxOutboundStandardV2RayBean(vless().apply {
            xhttpMode = "stream-one"
            xhttpGRPCFraming = true
        }) as Outbound_VLESSOptions
        outbound._hack_custom_config = sanitizeBrowserXHTTPOutboundJson("""
            {"transport":{"browser":false,"mode":"packet-up","grpc_framing":false}}
        """.trimIndent())
        val transport = gson.toJsonTree(outbound.asMap()).asJsonObject.getAsJsonObject("transport")
        assertTrue(transport["browser"].asBoolean)
        assertTrue(transport["grpc_framing"].asBoolean)
        assertEquals("stream-one", transport["mode"].asString)
    }
}
