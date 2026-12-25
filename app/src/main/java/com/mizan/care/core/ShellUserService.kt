package com.mizan.care.core

import android.content.Context
import androidx.annotation.Keep
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.util.concurrent.TimeUnit
import kotlin.system.exitProcess

/**
 * Privileged Shizuku UserService executed under shell UID (2000).
 * Replaces the deprecated/removed Shizuku.newProcess reflection call.
 */
@Keep
class ShellUserService : IShellService.Stub {

    @Keep
    constructor() : super()

    @Keep
    constructor(@Suppress("UNUSED_PARAMETER") context: Context) : super()

    override fun destroy() {
        exitProcess(0)
    }

    override fun exec(command: String, timeoutSeconds: Int): String {
        val out = JSONObject()
        return try {
            val process = ProcessBuilder("sh", "-c", command).start()
            val stdoutBuilder = StringBuilder()
            val stderrBuilder = StringBuilder()

            val outThread = Thread {
                try {
                    BufferedReader(InputStreamReader(process.inputStream)).use { reader ->
                        var line: String?
                        while (reader.readLine().also { line = it } != null) {
                            stdoutBuilder.appendLine(line)
                        }
                    }
                } catch (_: Throwable) {
                }
            }
            val errThread = Thread {
                try {
                    BufferedReader(InputStreamReader(process.errorStream)).use { reader ->
                        var line: String?
                        while (reader.readLine().also { line = it } != null) {
                            stderrBuilder.appendLine(line)
                        }
                    }
                } catch (_: Throwable) {
                }
            }
            outThread.start()
            errThread.start()

            val safeTimeout = timeoutSeconds.coerceIn(2, 180).toLong()
            val finished = process.waitFor(safeTimeout, TimeUnit.SECONDS)
            if (!finished) {
                process.destroyForcibly()
                outThread.join(300)
                errThread.join(300)
                out.put("exitCode", -4)
                out.put("stdout", stdoutBuilder.toString().trim())
                out.put("stderr", "انتهت مهلة تنفيذ الأمر (${safeTimeout}s).")
            } else {
                outThread.join(1000)
                errThread.join(1000)
                out.put("exitCode", process.exitValue())
                out.put("stdout", stdoutBuilder.toString().trim())
                out.put("stderr", stderrBuilder.toString().trim())
            }
            out.toString()
        } catch (t: Throwable) {
            out.put("exitCode", -2)
            out.put("stdout", "")
            out.put("stderr", t.message ?: t.javaClass.simpleName)
            out.toString()
        }
    }
}
