package com.mizan.care

import com.mizan.care.core.ShellExecutor
import com.mizan.care.diagnostics.BatterySnapshot
import com.mizan.care.diagnostics.DiagnosticsParsers
import com.mizan.care.diagnostics.MemorySnapshot
import com.mizan.care.diagnostics.StorageSnapshot
import com.mizan.care.modules.AppManagerModule
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MizanCoreTests {

    @Test
    fun parseBattery_standardDumpsys() {
        val raw = """
            Current Battery Service state:
              status: 2
              health: 2
              level: 78
              voltage: 4120
              temperature: 345
        """.trimIndent()
        val snap = DiagnosticsParsers.parseBattery(raw)
        assertEquals(78, snap.levelPercent)
        assertEquals(34.5f, snap.temperatureC, 0.01f)
        assertEquals(4120, snap.voltageMv)
        assertTrue(snap.charging)
        assertEquals("جيدة", snap.healthLabel)
    }

    @Test
    fun parseMeminfo_dumpsysFormat() {
        val raw = """
            Total RAM: 7,620,100K (status normal)
             Free RAM: 2,048,000K (   100,000K cached pss)
        """.trimIndent()
        val snap = DiagnosticsParsers.parseMeminfo(raw)
        assertTrue(snap.totalMb > 7000)
        assertEquals(2000L, snap.availableMb)
    }

    @Test
    fun parsePingMs_extractsLatency() {
        val raw = "64 bytes from 1.1.1.1: icmp_seq=1 ttl=56 time=42.8 ms"
        assertEquals(42, DiagnosticsParsers.parsePingMs(raw))
        assertEquals(-1, DiagnosticsParsers.parsePingMs("unreachable"))
    }

    @Test
    fun parseExitInfo_filtersNotableCrashes() {
        val raw = """
            package: com.example.badapp
              ApplicationExitInfo #0:
                process=com.example.badapp reason=REASON_ANR status=0
            package: com.example.okapp
              ApplicationExitInfo #0:
                process=com.example.okapp reason=REASON_USER_REQUESTED status=0
        """.trimIndent()
        val crashes = DiagnosticsParsers.parseExitInfo(raw)
        assertEquals(1, crashes.size)
        assertEquals("com.example.badapp", crashes.first().packageName)
    }

    @Test
    fun computeHealthScore_penalizesIssues() {
        val (score, issues) = DiagnosticsParsers.computeHealthScore(
            battery = BatterySnapshot(levelPercent = 50, temperatureC = 45f),
            memory = MemorySnapshot(totalMb = 8000, availableMb = 500),
            storage = StorageSnapshot(totalGb = 128f, freeGb = 5f),
            crashCount = 2,
            pingMs = 400
        )
        assertTrue(score < 50)
        assertTrue(issues.size >= 4)
    }

    @Test
    fun safetyGuards_blockDangerousCommandsAndCorePackages() {
        assertFalse(ShellExecutor.isCommandSafe("rm -rf /system"))
        assertFalse(ShellExecutor.isCommandSafe("dd if=/dev/zero of=/dev/block/sda"))
        assertTrue(ShellExecutor.isCommandSafe("pm trim-caches 100G"))
        assertTrue(AppManagerModule.isProtectedPackage("com.android.systemui"))
        assertTrue(AppManagerModule.isProtectedPackage("com.mizan.care"))
        assertTrue(AppManagerModule.isProtectedPackage("moe.shizuku.privileged.api"))
        assertFalse(AppManagerModule.isProtectedPackage("com.facebook.katana"))
        assertTrue(AppManagerModule.isInternalOverlayPackage("com.android.theme.icon.rounded.overlay"))
        val (bloatCat, bloatProtected, _) = AppManagerModule.classifyApp(
            packageName = "com.facebook.services",
            isSystem = true,
            isLaunchable = false
        )
        assertEquals(com.mizan.care.modules.AppCategory.BLOATWARE_SAFE, bloatCat)
        assertFalse(bloatProtected)
        val (overlayCat, overlayProtected, _) = AppManagerModule.classifyApp(
            packageName = "com.samsung.android.smartmirroring.rro",
            isSystem = true,
            isLaunchable = false
        )
        assertEquals(com.mizan.care.modules.AppCategory.SYSTEM_CORE, overlayCat)
        assertTrue(overlayProtected)
        // Every command in all usage modes must pass ShellExecutor safety validation
        com.mizan.care.modules.ModesModule.presets.forEach { mode ->
            assertTrue("Mode ${mode.id} has no commands", mode.commands.isNotEmpty())
            mode.commands.forEach { cmd ->
                assertTrue("Unsafe command in mode ${mode.id}: $cmd", ShellExecutor.isCommandSafe(cmd))
            }
        }
    }

    @Test
    fun parseDiskstats_sortsAppsByTotalSize() {
        val raw = """
            Latency: 1ms [512B Data Write]
            Package Names: ["com.small.app", "com.big.app"]
            App Sizes: [1000000, 50000000]
            App Data Sizes: [500000, 120000000]
            Cache Sizes: [200000, 30000000]
        """.trimIndent()
        val parsed = com.mizan.care.modules.StorageAnalyzerModule.parseDiskstats(raw)
        assertEquals(2, parsed.size)
        assertEquals("com.big.app", parsed.first().packageName)
        assertEquals(200_000_000L, parsed.first().totalBytes)
        assertEquals(30_000_000L, parsed.first().cacheBytes)
    }

    @Test
    fun parseTopDrainers_extractsEstimatedMah() {
        val raw = """
            Uid u0a123: 145.2 ( cpu=100 wifi=45.2 )
            Uid 1000: 80.5 ( cpu=80.5 )
            Uid 0: 120.0 ( ignored root )
            Uid u0a200: 1.2 ( below threshold )
        """.trimIndent()
        val drainers = com.mizan.care.modules.BatteryLabModule.parseTopDrainers(raw)
        assertEquals(2, drainers.size)
        assertEquals("u0a123", drainers.first().uid)
        assertEquals(145.2f, drainers.first().mahEstimate, 0.01f)
    }
}
