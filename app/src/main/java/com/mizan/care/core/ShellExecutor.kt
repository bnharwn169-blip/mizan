package com.mizan.care.core

import android.content.ComponentName
import android.content.ServiceConnection
import android.os.IBinder
import com.mizan.care.BuildConfig
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONObject
import rikka.shizuku.Shizuku
import java.io.BufferedReader
import java.io.InputStreamReader
import java.util.concurrent.TimeUnit

data class ShellResult(
    val ok: Boolean,
    val exitCode: Int,
    val stdout: String,
    val stderr: String,
    val viaShizuku: Boolean
)

/**
 * Safe shell executor backed by the official Shizuku UserService API (UID 2000).
 * Eliminates fragile reflection on Shizuku.newProcess and never hides real errors.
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

    private val bindMutex = Mutex()

    @Volatile
    private var boundService: IShellService? = null

    @Volatile
    private var pendingDeferred: CompletableDeferred<IShellService>? = null

    private val serviceArgs by lazy {
        Shizuku.UserServiceArgs(
            ComponentName(BuildConfig.APPLICATION_ID, ShellUserService::class.java.name)
        )
            .daemon(false)
            .processNameSuffix("shell_service")
            .debuggable(BuildConfig.DEBUG)
            .version(BuildConfig.VERSION_CODE)
    }

    private val serviceConnection = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName?, service: IBinder?) {
            if (service != null && service.pingBinder()) {
                val iface = IShellService.Stub.asInterface(service)
                boundService = iface
                pendingDeferred?.complete(iface)
            } else {
                pendingDeferred?.completeExceptionally(
                    IllegalStateException("وصلت خدمة Shizuku لكنها غير مستجيبة.")
                )
            }
        }

        override fun onServiceDisconnected(name: ComponentName?) {
            boundService = null
        }
    }

    fun resetBinding() {
        boundService = null
        pendingDeferred = null
    }

    fun isCommandSafe(command: String): Boolean {
        val normalized = command.trim().lowercase()
        if (normalized.isEmpty()) return false
        return BLOCKED_TOKENS.none { normalized.contains(it) }
    }

    private suspend fun getOrBindService(): IShellService {
        boundService?.let { existing ->
            if (existing.asBinder().pingBinder()) return existing
            boundService = null
        }
        return bindMutex.withLock {
            boundService?.let { existing ->
                if (existing.asBinder().pingBinder()) return@withLock existing
                boundService = null
            }
            val deferred = CompletableDeferred<IShellService>()
            pendingDeferred = deferred
            withContext(Dispatchers.Main) {
                Shizuku.bindUserService(serviceArgs, serviceConnection)
            }
            val connected = withTimeoutOrNull(10_000L) { deferred.await() }
            pendingDeferred = null
            connected ?: throw IllegalStateException(
                "انتهت مهلة الاتصال بخدمة Shizuku (UserService). أعد فتح تطبيق ميزان أو أعد تشغيل Shizuku."
            )
        }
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
                return@withContext try {
                    val service = getOrBindService()
                    val jsonStr = service.exec(command, timeoutSeconds.toInt())
                    val obj = JSONObject(jsonStr)
                    val exitCode = obj.optInt("exitCode", -1)
                    ShellResult(
                        ok = exitCode == 0,
                        exitCode = exitCode,
                        stdout = obj.optString("stdout", ""),
                        stderr = obj.optString("stderr", ""),
                        viaShizuku = true
                    )
                } catch (t: Throwable) {
                    boundService = null
                    ShellResult(
                        ok = false,
                        exitCode = -2,
                        stdout = "",
                        stderr = "خطأ Shizuku UserService: ${t.message ?: t.javaClass.simpleName}",
                        viaShizuku = true
                    )
                }
            }

            // Unprivileged local shell fallback (only readable commands like getprop/ping work here).
            return@withContext try {
                val process = Runtime.getRuntime().exec(arrayOf("sh", "-c", command))
                readLocalProcessWithTimeout(process, timeoutSeconds)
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

    private fun readLocalProcessWithTimeout(
        process: Process,
        timeoutSeconds: Long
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
                viaShizuku = false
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
            viaShizuku = false
        )
    }
}
