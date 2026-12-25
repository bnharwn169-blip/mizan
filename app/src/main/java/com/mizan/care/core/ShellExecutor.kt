package com.mizan.care.core

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import rikka.shizuku.Shizuku
import java.io.BufferedReader
import java.io.InputStreamReader
import java.lang.reflect.Method
import java.util.concurrent.TimeUnit

data class ShellResult(
    val ok: Boolean,
    val exitCode: Int,
    val stdout: String,
    val stderr: String,
    val viaShizuku: Boolean
)

/**
 * Safe shell executor with timeout, command validation, and graceful fallback.
 * Uses Shizuku.newProcess via reflection because rikka.shizuku.Shizuku marks it private in API 13.
 */
object ShellExecutor {

    private val BLOCKED_TOKENS = listOf(
        "rm -rf /",
        "format ",
        "dd if=",
        "reboot bootloader",
        "flash_image",
        "nvram",
        "efs"
    )

    private val shizukuNewProcess: Method? by lazy {
        try {
            Shizuku::class.java.getDeclaredMethod(
                "newProcess",
                Array<String>::class.java,
                Array<String>::class.java,
                String::class.java
            ).apply { isAccessible = true }
        } catch (_: Throwable) {
            null
        }
    }

    fun isCommandSafe(command: String): Boolean {
        val normalized = command.trim().lowercase()
        if (normalized.isEmpty()) return false
        return BLOCKED_TOKENS.none { normalized.contains(it) }
    }

    suspend fun run(command: String, timeoutSeconds: Long = 20L): ShellResult =
        withContext(Dispatchers.IO) {
            if (!isCommandSafe(command)) {
                return@withContext ShellResult(
                    ok = false,
                    exitCode = -1,
                    stdout = "",
                    stderr = "تم حظر الأمر لدواعي الأمان.",
                    viaShizuku = false
                )
            }

            if (PrivilegeManager.isShellAvailable()) {
                val method = shizukuNewProcess
                if (method != null) {
                    return@withContext try {
                        val process = method.invoke(
                            null,
                            arrayOf("sh", "-c", command),
                            null,
                            null
                        ) as Process
                        readProcessWithTimeout(process, timeoutSeconds, viaShizuku = true)
                    } catch (t: Throwable) {
                        ShellResult(
                            ok = false,
                            exitCode = -2,
                            stdout = "",
                            stderr = t.message ?: "تعذر تنفيذ الأمر عبر Shizuku.",
                            viaShizuku = true
                        )
                    }
                }
            }

            // Fallback: unprivileged local shell (works only for basic readable commands like getprop/ping)
            return@withContext try {
                val process = Runtime.getRuntime().exec(arrayOf("sh", "-c", command))
                readProcessWithTimeout(process, timeoutSeconds, viaShizuku = false)
            } catch (t: Throwable) {
                ShellResult(
                    ok = false,
                    exitCode = -3,
                    stdout = "",
                    stderr = t.message ?: "يلزم تفعيل Shizuku لتنفيذ هذا الأمر.",
                    viaShizuku = false
                )
            }
        }

    private fun readProcessWithTimeout(
        process: Process,
        timeoutSeconds: Long,
        viaShizuku: Boolean
    ): ShellResult {
        val stdoutBuilder = StringBuilder()
        val stderrBuilder = StringBuilder()

        val outThread = Thread {
            BufferedReader(InputStreamReader(process.inputStream)).use { reader ->
                var line: String?
                while (reader.readLine().also { line = it } != null) {
                    stdoutBuilder.appendLine(line)
                }
            }
        }
        val errThread = Thread {
            BufferedReader(InputStreamReader(process.errorStream)).use { reader ->
                var line: String?
                while (reader.readLine().also { line = it } != null) {
                    stderrBuilder.appendLine(line)
                }
            }
        }
        outThread.start()
        errThread.start()

        val finished = process.waitFor(timeoutSeconds, TimeUnit.SECONDS)
        if (!finished) {
            process.destroyForcibly()
            outThread.join(300)
            errThread.join(300)
            return ShellResult(
                ok = false,
                exitCode = -4,
                stdout = stdoutBuilder.toString().trim(),
                stderr = "انتهت مهلة تنفيذ الأمر (${timeoutSeconds}s).",
                viaShizuku = viaShizuku
            )
        }

        outThread.join(1000)
        errThread.join(1000)
        val exitCode = process.exitValue()
        return ShellResult(
            ok = exitCode == 0,
            exitCode = exitCode,
            stdout = stdoutBuilder.toString().trim(),
            stderr = stderrBuilder.toString().trim(),
            viaShizuku = viaShizuku
        )
    }
}
