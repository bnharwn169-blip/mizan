package com.yazan.core

import com.yazan.core.config.YazanApiKeyEntry
import com.yazan.core.config.YazanProviderType
import com.yazan.core.config.YazanProxyConfig
import com.yazan.core.llm.YazanCloudClient
import com.yazan.core.llm.YazanKeyDetector
import com.yazan.core.routing.CircuitBreaker
import com.yazan.core.routing.KeyPoolManager
import com.yazan.core.routing.SmartProxy
import com.yazan.core.routing.TaskRouter
import com.yazan.core.routing.YazanTaskType
import com.yazan.core.safety.DryRunConfirm
import com.yazan.core.state.YazanStateBus
import com.yazan.core.tools.LazyToolRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.Proxy

class YazanCoreTests {
    @Test
    fun detectProvider_matchesKeyPrefixes() {
        assertEquals(YazanProviderType.OPENROUTER, YazanKeyDetector.detectProvider("sk-or-v1-abc123"))
        assertEquals(YazanProviderType.GROQ, YazanKeyDetector.detectProvider("gsk_testkey"))
        assertEquals(YazanProviderType.GEMINI, YazanKeyDetector.detectProvider("AIzaSyTestKey"))
        assertEquals(YazanProviderType.ANTHROPIC, YazanKeyDetector.detectProvider("sk-ant-api03-test"))
        assertEquals(YazanProviderType.OPENAI, YazanKeyDetector.detectProvider("sk-proj-testkey"))
        assertEquals(YazanProviderType.DEEPSEEK, YazanKeyDetector.detectProvider("sk-1234567890abcdef"))
    }

    @Test
    fun defaultModels_areNonEmpty() {
        YazanProviderType.entries.forEach { p ->
            assertTrue(YazanCloudClient.defaultModelFor(p).isNotBlank())
        }
    }

    @Test
    fun smartProxy_bypassesOpenProvidersAndRoutesBlockedOnes() {
        val cfg = YazanProxyConfig(
            enabled = true,
            smartRoutingOnlyBlocked = true,
            protocol = "HTTP",
            host = "127.0.0.1",
            port = 8080,
        )
        assertEquals(Proxy.NO_PROXY, SmartProxy.resolveProxy(cfg, YazanProviderType.DEEPSEEK))
        assertEquals(Proxy.NO_PROXY, SmartProxy.resolveProxy(cfg, YazanProviderType.OPENROUTER))
        assertEquals(Proxy.Type.HTTP, SmartProxy.resolveProxy(cfg, YazanProviderType.GEMINI).type())
        assertEquals(Proxy.Type.HTTP, SmartProxy.resolveProxy(cfg, YazanProviderType.OPENAI).type())
    }

    @Test
    fun circuitBreaker_coolsDownAndRecovers() {
        val cb = CircuitBreaker(defaultCooldownSeconds = 60)
        val t0 = 1_000_000L
        assertTrue(cb.isAvailable("k1", t0))
        cb.recordFailure("k1", 429, t0)
        assertFalse(cb.isAvailable("k1", t0 + 30_000L))
        assertTrue(cb.isAvailable("k1", t0 + 61_000L))
        cb.recordSuccess("k1")
        assertTrue(cb.isAvailable("k1", t0))
    }

    @Test
    fun taskRouter_andKeyPool_prioritizeCorrectProviders() {
        assertEquals(YazanTaskType.CODING, TaskRouter.classify("اكتب كود بايثون لمشروع"))
        assertEquals(YazanTaskType.IMAGE_GEN, TaskRouter.classify("ارسم شعار لتطبيق"))
        assertEquals(YazanTaskType.VISION, TaskRouter.classify("اضغط على الزر في الشاشة"))
        assertEquals(YazanTaskType.RESEARCH, TaskRouter.classify("لخّص ملف pdf"))

        val keys = listOf(
            YazanApiKeyEntry("d", YazanProviderType.DEEPSEEK, "d", "sk-1"),
            YazanApiKeyEntry("g", YazanProviderType.GROQ, "g", "gsk_1"),
            YazanApiKeyEntry("a", YazanProviderType.ANTHROPIC, "a", "sk-ant-1"),
        )
        val ordered = KeyPoolManager().orderedCandidates(keys, YazanTaskType.CODING, smartRouting = true)
        assertEquals("a", ordered.first().id)
    }

    @Test
    fun dryRunConfirm_flagsDestructiveShellOnly() {
        assertNotNull(DryRunConfirm.inspectShellCommand("rm -rf /sdcard/test"))
        assertNotNull(DryRunConfirm.inspectShellCommand("pm uninstall --user 0 com.example.app"))
        assertNull(DryRunConfirm.inspectShellCommand("pm trim-caches 2000M"))
        assertNull(DryRunConfirm.inspectShellCommand("dumpsys battery"))
    }

    @Test
    fun lazyToolRegistry_returnsFocusedSubset() {
        val tools = LazyToolRegistry.selectRelevant("نظف الكاش وافحص الانهيارات", YazanTaskType.QUICK, maxTools = 3)
        assertTrue(tools.size <= 3)
        assertTrue(tools.any { it.id == "maintenance_tools" })
    }

    @Test
    fun stateBus_handlesWakeHideAndStopCommands() {
        YazanStateBus.setBubbleVisible(true)
        assertTrue(YazanStateBus.handleSpokenControl("اذهب"))
        assertFalse(YazanStateBus.state.value.bubbleVisible)
        assertTrue(YazanStateBus.handleSpokenControl("يزن"))
        assertTrue(YazanStateBus.state.value.bubbleVisible)
        assertTrue(YazanStateBus.handleSpokenControl("توقف"))
        assertTrue(YazanStateBus.isStopRequested())
        YazanStateBus.clearStopFlag()
        assertFalse(YazanStateBus.isStopRequested())
    }
}
