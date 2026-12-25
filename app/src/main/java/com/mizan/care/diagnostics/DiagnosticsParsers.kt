package com.mizan.care.diagnostics

/**
 * Pure Kotlin parsers for Android dumpsys/shell outputs.
 * Kept Android-free so JUnit tests verify edge cases across Samsung/Xiaomi/Pixel formats.
 */
object DiagnosticsParsers {

    fun parseBattery(raw: String): BatterySnapshot {
        if (raw.isBlank()) return BatterySnapshot()
        var level = -1
        var temp = -1f
        var voltage = -1
        var status = -1
        var health = -1

        raw.lineSequence().forEach { line ->
            val trimmed = line.trim()
            val idx = trimmed.indexOf(':')
            if (idx <= 0) return@forEach
            val key = trimmed.substring(0, idx).trim().lowercase()
            val value = trimmed.substring(idx + 1).trim()
            when (key) {
                "level" -> level = value.toIntOrNull() ?: level
                "temperature" -> temp = value.toIntOrNull()?.let { it / 10f } ?: temp
                "voltage" -> voltage = value.toIntOrNull() ?: voltage
                "status" -> status = value.toIntOrNull() ?: status
                "health" -> health = value.toIntOrNull() ?: health
            }
        }

        val healthText = when (health) {
            2 -> "جيدة"
            3 -> "سخونة زائدة"
            4 -> "تالفة"
            5 -> "جهد مرتفع"
            6 -> "عطل غير محدد"
            7 -> "باردة"
            else -> "غير معروف"
        }

        return BatterySnapshot(
            levelPercent = level,
            temperatureC = temp,
            voltageMv = voltage,
            charging = status == 2 || status == 5,
            healthLabel = healthText
        )
    }

    fun parseMeminfo(raw: String): MemorySnapshot {
        if (raw.isBlank()) return MemorySnapshot()
        val totalKb = Regex("(?i)Total RAM:\\s*([\\d,]+)\\s*K").find(raw)
            ?.groupValues?.getOrNull(1)?.replace(",", "")?.toLongOrNull()
        val freeKb = Regex("(?i)Free RAM:\\s*([\\d,]+)\\s*K").find(raw)
            ?.groupValues?.getOrNull(1)?.replace(",", "")?.toLongOrNull()

        if (totalKb != null && freeKb != null) {
            return MemorySnapshot(totalMb = totalKb / 1024L, availableMb = freeKb / 1024L)
        }

        // Fallback for /proc/meminfo format
        val procTotal = Regex("MemTotal:\\s*(\\d+)\\s*kB").find(raw)
            ?.groupValues?.getOrNull(1)?.toLongOrNull() ?: 0L
        val procAvail = Regex("MemAvailable:\\s*(\\d+)\\s*kB").find(raw)
            ?.groupValues?.getOrNull(1)?.toLongOrNull() ?: 0L
        return MemorySnapshot(totalMb = procTotal / 1024L, availableMb = procAvail / 1024L)
    }

    fun parsePingMs(raw: String): Int {
        if (raw.isBlank()) return -1
        val match = Regex("time=([\\d.]+)\\s*ms").find(raw) ?: return -1
        return match.groupValues[1].toFloatOrNull()?.toInt() ?: -1
    }

    fun parseExitInfo(raw: String): List<CrashItem> {
        if (raw.isBlank()) return emptyList()
        val items = mutableListOf<CrashItem>()
        var currentPkg = ""
        var currentReason = ""

        raw.lineSequence().forEach { line ->
            val trimmed = line.trim()
            if (trimmed.startsWith("package:")) {
                currentPkg = trimmed.substringAfter("package:").trim().substringBefore(" ")
            } else if (trimmed.contains("process=") && currentPkg.isEmpty()) {
                currentPkg = Regex("process=([^\\s]+)").find(trimmed)?.groupValues?.getOrNull(1).orEmpty()
            }
            if (trimmed.contains("reason=")) {
                currentReason = Regex("reason=([A-Z0-9_]+)").find(trimmed)?.groupValues?.getOrNull(1).orEmpty()
                if (currentPkg.isNotBlank() && isNotableExitReason(currentReason)) {
                    items.add(
                        CrashItem(
                            packageName = currentPkg,
                            reason = currentReason,
                            summary = translateExitReason(currentReason)
                        )
                    )
                }
            }
        }
        return items.distinctBy { "${it.packageName}:${it.reason}" }.take(12)
    }

    private fun isNotableExitReason(reason: String): Boolean {
        return reason.contains("CRASH") ||
            reason.contains("ANR") ||
            reason.contains("LOW_MEMORY") ||
            reason.contains("EXCESSIVE_RESOURCE")
    }

    private fun translateExitReason(reason: String): String = when {
        reason.contains("ANR") -> "تجمّد التطبيق عن الاستجابة"
        reason.contains("NATIVE") -> "انهيار برمجي داخلي (Native Crash)"
        reason.contains("CRASH") -> "إغلاق مفاجئ بسبب خطأ برمجي"
        reason.contains("LOW_MEMORY") -> "أُغلق بسبب امتلاء الذاكرة العشوائية"
        reason.contains("EXCESSIVE_RESOURCE") -> "أُغلق لاستهلاكه المفرط للموارد"
        else -> reason
    }

    fun computeHealthScore(
        battery: BatterySnapshot,
        memory: MemorySnapshot,
        storage: StorageSnapshot,
        crashCount: Int,
        pingMs: Int
    ): Pair<Int, List<String>> {
        var score = 100
        val issues = mutableListOf<String>()

        if (battery.temperatureC >= 43f) {
            score -= 18
            issues.add("حرارة البطارية مرتفعة (${battery.temperatureC}°C).")
        } else if (battery.temperatureC >= 39f) {
            score -= 8
            issues.add("حرارة البطارية أعلى من الطبيعي (${battery.temperatureC}°C).")
        }

        if (memory.usedPercent >= 90) {
            score -= 15
            issues.add("استهلاك الرام مرتفع جداً (${memory.usedPercent}%).")
        } else if (memory.usedPercent >= 80) {
            score -= 7
            issues.add("استهلاك الرام مرتفع (${memory.usedPercent}%).")
        }

        if (storage.usedPercent >= 92) {
            score -= 18
            issues.add("التخزين شبه ممتلئ (${storage.usedPercent}%).")
        } else if (storage.usedPercent >= 82) {
            score -= 8
            issues.add("التخزين ممتلئ بنسبة ${storage.usedPercent}% — يُنصح بتنظيف الكاش.")
        }

        if (crashCount > 0) {
            score -= (crashCount * 4).coerceAtMost(20)
            issues.add("تم رصد $crashCount انهيار/تجمّد حديث للتطبيقات.")
        }

        if (pingMs > 250) {
            score -= 8
            issues.add("زمن استجابة الشبكة بطيء (${pingMs}ms).")
        } else if (pingMs < 0) {
            score -= 6
            issues.add("لا يوجد اتصال إنترنت فعّال أو تعذر فحص Ping.")
        }

        return score.coerceIn(10, 100) to issues
    }
}
