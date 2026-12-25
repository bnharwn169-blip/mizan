package com.mizan.care.modules

import com.mizan.care.core.PrivilegeManager
import com.mizan.care.core.ShellExecutor
import com.mizan.care.diagnostics.CrashItem
import com.mizan.care.diagnostics.DiagnosticsParsers
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class CrashDoctorReport(
    val exitItems: List<CrashItem> = emptyList(),
    val logcatSnippet: String = "",
    val viaShizuku: Boolean = false
)

object CrashDoctorModule {

    suspend fun scan(): CrashDoctorReport = withContext(Dispatchers.IO) {
        if (!PrivilegeManager.isShellAvailable()) {
            return@withContext CrashDoctorReport(
                exitItems = emptyList(),
                logcatSnippet = "",
                viaShizuku = false
            )
        }
        val exitRaw = ShellExecutor.run("dumpsys activity exit-info | head -n 300", 8L).stdout
        val exitItems = DiagnosticsParsers.parseExitInfo(exitRaw)
        val logcat = ShellExecutor.run("logcat -b crash -d -t 60", 8L).stdout
        CrashDoctorReport(
            exitItems = exitItems,
            logcatSnippet = logcat.take(2500),
            viaShizuku = true
        )
    }
}
