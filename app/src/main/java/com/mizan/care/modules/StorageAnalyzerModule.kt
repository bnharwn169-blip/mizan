package com.mizan.care.modules

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Environment
import android.os.StatFs
import android.provider.Settings
import com.mizan.care.core.PrivilegeManager
import com.mizan.care.core.ShellExecutor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

data class AppStorageItem(
    val packageName: String,
    val label: String,
    val appBytes: Long,
    val dataBytes: Long,
    val cacheBytes: Long
) {
    val totalBytes: Long get() = appBytes + dataBytes + cacheBytes
}

data class LargeFileItem(
    val name: String,
    val path: String,
    val sizeBytes: Long,
    val category: String
)

data class StorageReport(
    val totalBytes: Long = 0L,
    val freeBytes: Long = 0L,
    val totalCacheBytes: Long = 0L,
    val totalAppBytes: Long = 0L,
    val totalDataBytes: Long = 0L,
    val topApps: List<AppStorageItem> = emptyList(),
    val largeFiles: List<LargeFileItem> = emptyList(),
    val viaShizuku: Boolean = false
) {
    val usedBytes: Long get() = (totalBytes - freeBytes).coerceAtLeast(0L)
    val usedPercent: Int
        get() = if (totalBytes <= 0L) 0 else ((usedBytes * 100L) / totalBytes).toInt().coerceIn(0, 100)
}

object StorageAnalyzerModule {

    /**
     * Pure Kotlin parser for `dumpsys diskstats` JSON-style arrays.
     * Safe against missing fields or truncated output across OEM Android ROMs.
     */
    fun parseDiskstats(
        raw: String,
        labelLookup: (String) -> String = { it }
    ): List<AppStorageItem> {
        if (raw.isBlank()) return emptyList()
        val pkgs = extractStringArray(raw, "Package Names")
        val appSizes = extractLongArray(raw, "App Sizes")
        val dataSizes = extractLongArray(raw, "App Data Sizes")
        val cacheSizes = extractLongArray(raw, "Cache Sizes")
        if (pkgs.isEmpty()) return emptyList()

        val count = pkgs.size
        return (0 until count).map { i ->
            val pkg = pkgs[i]
            AppStorageItem(
                packageName = pkg,
                label = labelLookup(pkg),
                appBytes = appSizes.getOrElse(i) { 0L }.coerceAtLeast(0L),
                dataBytes = dataSizes.getOrElse(i) { 0L }.coerceAtLeast(0L),
                cacheBytes = cacheSizes.getOrElse(i) { 0L }.coerceAtLeast(0L)
            )
        }.filter { it.totalBytes > 0L }
            .sortedByDescending { it.totalBytes }
    }

    private fun extractStringArray(raw: String, key: String): List<String> {
        val regex = Regex("""$key:\s*\[([^\]]*)\]""")
        val body = regex.find(raw)?.groupValues?.getOrNull(1).orEmpty()
        if (body.isBlank()) return emptyList()
        return body.split(",")
            .map { it.trim().trim('"') }
            .filter { it.isNotBlank() }
    }

    private fun extractLongArray(raw: String, key: String): List<Long> {
        val regex = Regex("""$key:\s*\[([^\]]*)\]""")
        val body = regex.find(raw)?.groupValues?.getOrNull(1).orEmpty()
        if (body.isBlank()) return emptyList()
        return body.split(",")
            .mapNotNull { it.trim().toLongOrNull() }
    }

    fun formatBytes(bytes: Long): String {
        val b = bytes.coerceAtLeast(0L).toDouble()
        return when {
            b >= 1_073_741_824.0 -> "%.2f GB".format(b / 1_073_741_824.0)
            b >= 1_048_576.0 -> "%.1f MB".format(b / 1_048_576.0)
            b >= 1024.0 -> "%.0f KB".format(b / 1024.0)
            else -> "$bytes B"
        }
    }

    suspend fun analyze(context: Context): StorageReport = withContext(Dispatchers.IO) {
        val stat = try {
            val s = StatFs(Environment.getDataDirectory().path)
            s.blockCountLong * s.blockSizeLong to s.availableBlocksLong * s.blockSizeLong
        } catch (_: Throwable) {
            0L to 0L
        }

        val pm = context.packageManager
        val labelMap = mutableMapOf<String, String>()
        val labelLookup: (String) -> String = { pkg ->
            labelMap.getOrPut(pkg) {
                try {
                    val info = pm.getApplicationInfo(pkg, 0)
                    pm.getApplicationLabel(info)?.toString()?.ifBlank { pkg } ?: pkg
                } catch (_: Throwable) {
                    pkg.substringAfterLast('.')
                }
            }
        }

        var viaShizuku = false
        val appItems = if (PrivilegeManager.isShellAvailable()) {
            val res = ShellExecutor.run("dumpsys diskstats", 12L)
            viaShizuku = res.viaShizuku && res.ok
            if (res.ok) parseDiskstats(res.stdout, labelLookup) else emptyList()
        } else {
            emptyList()
        }

        val largeFiles = scanLargePublicFiles()

        StorageReport(
            totalBytes = stat.first,
            freeBytes = stat.second,
            totalCacheBytes = appItems.sumOf { it.cacheBytes },
            totalAppBytes = appItems.sumOf { it.appBytes },
            totalDataBytes = appItems.sumOf { it.dataBytes },
            topApps = appItems.take(25),
            largeFiles = largeFiles,
            viaShizuku = viaShizuku
        )
    }

    private fun scanLargePublicFiles(minBytes: Long = 15L * 1024L * 1024L, maxScan: Int = 600): List<LargeFileItem> {
        val targets = listOf(
            "تنزيلات" to Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS),
            "فيديو" to Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MOVIES),
            "صور" to Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DCIM)
        )
        val found = mutableListOf<LargeFileItem>()
        var scanned = 0
        for ((category, dir) in targets) {
            if (dir == null || !dir.exists() || !dir.canRead()) continue
            val stack = ArrayDeque<File>()
            stack.add(dir)
            while (stack.isNotEmpty() && scanned < maxScan) {
                val cur = stack.removeFirst()
                val children = cur.listFiles() ?: continue
                for (f in children) {
                    if (scanned >= maxScan) break
                    if (f.isDirectory) {
                        stack.add(f)
                    } else {
                        scanned++
                        val len = f.length()
                        if (len >= minBytes) {
                            found.add(
                                LargeFileItem(
                                    name = f.name,
                                    path = f.absolutePath,
                                    sizeBytes = len,
                                    category = category
                                )
                            )
                        }
                    }
                }
            }
        }
        return found.sortedByDescending { it.sizeBytes }.take(20)
    }

    fun openAppStorageSettings(context: Context, packageName: String): Boolean {
        return try {
            val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName"))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
            true
        } catch (_: Throwable) {
            false
        }
    }

    fun openSystemStorageSettings(context: Context): Boolean {
        return try {
            context.startActivity(
                Intent(Settings.ACTION_INTERNAL_STORAGE_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
            true
        } catch (_: Throwable) {
            false
        }
    }
}
