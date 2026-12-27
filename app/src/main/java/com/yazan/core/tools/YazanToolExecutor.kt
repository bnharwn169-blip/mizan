package com.yazan.core.tools

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.BatteryManager
import android.app.ActivityManager
import com.ai.assistance.operit.core.tools.system.AndroidShellExecutor
import com.ai.assistance.operit.core.tools.system.shell.ShellExecutorFactory
import com.ai.assistance.operit.services.notification.OperitNotificationStore
import com.yazan.core.accessibility.YazanAccessibilityService
import com.yazan.core.llm.YazanToolCall
import com.yazan.core.safety.DryRunConfirm
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

/**
 * Real OpenAI-format tool definitions & live Android execution engine.
 */
object YazanToolExecutor {
    fun buildOpenAiToolSchemas(): JSONArray = JSONArray().apply {
        put(functionTool(
            name = "execute_shell",
            description = "Run a shell command on Android using highest available privilege (Shizuku/ADB uid 2000/Accessibility/Standard).",
            properties = JSONObject().put(
                "command",
                JSONObject().put("type", "string").put("description", "Exact shell command to execute"),
            ),
            required = listOf("command"),
        ))
        put(functionTool(
            name = "open_url",
            description = "Open a URL in the default Android browser.",
            properties = JSONObject().put(
                "url",
                JSONObject().put("type", "string").put("description", "Full https:// URL"),
            ),
            required = listOf("url"),
        ))
        put(functionTool(
            name = "open_app",
            description = "Launch an installed Android app by package name.",
            properties = JSONObject().put(
                "package_name",
                JSONObject().put("type", "string").put("description", "Android package name, e.g. com.android.settings"),
            ),
            required = listOf("package_name"),
        ))
        put(functionTool(
            name = "read_clipboard",
            description = "Read the current Android clipboard text.",
            properties = JSONObject(),
            required = emptyList(),
        ))
        put(functionTool(
            name = "write_clipboard",
            description = "Copy text into the Android clipboard.",
            properties = JSONObject().put(
                "text",
                JSONObject().put("type", "string").put("description", "Text to copy"),
            ),
            required = listOf("text"),
        ))
        put(functionTool(
            name = "read_notifications",
            description = "Read recent Android notifications from background listener.",
            properties = JSONObject().put(
                "limit",
                JSONObject().put("type", "integer").put("description", "Maximum notifications (default 10)"),
            ),
            required = emptyList(),
        ))
        put(functionTool(
            name = "device_status",
            description = "Return live RAM, battery percent, and highest available shell permission level.",
            properties = JSONObject(),
            required = emptyList(),
        ))
        put(functionTool(
            name = "read_screen",
            description = "Read visible text and clickable buttons on the current Android screen via built-in AccessibilityService (automatically redacts password screens).",
            properties = JSONObject(),
            required = emptyList(),
        ))
        put(functionTool(
            name = "click_text",
            description = "Click a visible UI button/element by its label text using built-in AccessibilityService.",
            properties = JSONObject().put(
                "text",
                JSONObject().put("type", "string").put("description", "Visible button or label text to click"),
            ),
            required = listOf("text"),
        ))
        put(functionTool(
            name = "type_text",
            description = "Type text into the currently focused input field via built-in AccessibilityService.",
            properties = JSONObject().put(
                "text",
                JSONObject().put("type", "string").put("description", "Text to type"),
            ),
            required = listOf("text"),
        ))
        put(functionTool(
            name = "tap_coordinates",
            description = "Tap screen coordinates (x, y) via built-in AccessibilityService gesture.",
            properties = JSONObject()
                .put("x", JSONObject().put("type", "number"))
                .put("y", JSONObject().put("type", "number")),
            required = listOf("x", "y"),
        ))
        put(functionTool(
            name = "global_action",
            description = "Perform system navigation action: back, home, or recents.",
            properties = JSONObject().put(
                "action",
                JSONObject().put("type", "string").put("description", "One of: back, home, recents"),
            ),
            required = listOf("action"),
        ))
    }

    suspend fun execute(context: Context, call: YazanToolCall): String = withContext(Dispatchers.IO) {
        val args = runCatching { JSONObject(call.argumentsJson) }.getOrDefault(JSONObject())
        when (call.name) {
            "execute_shell" -> {
                val cmd = args.optString("command").trim()
                if (cmd.isEmpty()) return@withContext "Error: empty command"
                val warn = DryRunConfirm.inspectShellCommand(cmd)
                if (warn != null) {
                    return@withContext "BLOCKED_NEEDS_CONFIRMATION: ${warn.summaryAr}"
                }
                val (executor, perm) = ShellExecutorFactory.getHighestAvailableExecutor(context)
                if (!executor.isAvailable() || !perm.granted) {
                    return@withContext "Shell unavailable (${executor.getPermissionLevel()}): ${perm.reason}. Ask user to enable Shizuku/Wireless ADB."
                }
                val res = executor.executeCommand(cmd)
                "exit=${res.exitCode}\nstdout=${res.stdout.take(2500)}\nstderr=${res.stderr.take(1000)}"
            }
            "open_url" -> {
                val url = args.optString("url").trim()
                if (url.isEmpty()) return@withContext "Error: empty url"
                runCatching {
                    val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                    context.startActivity(intent)
                    "Opened $url"
                }.getOrElse { "Failed to open URL: ${it.message}" }
            }
            "open_app" -> {
                val pkg = args.optString("package_name").trim()
                val launch = context.packageManager.getLaunchIntentForPackage(pkg)
                    ?: return@withContext "App not found or has no launcher: $pkg"
                launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                runCatching {
                    context.startActivity(launch)
                    "Launched $pkg"
                }.getOrElse { "Failed to launch $pkg: ${it.message}" }
            }
            "read_clipboard" -> withContext(Dispatchers.Main) {
                ClipboardTool.readText(context) ?: "(الحافظة فارغة)"
            }
            "write_clipboard" -> withContext(Dispatchers.Main) {
                val text = args.optString("text")
                ClipboardTool.writeText(context, text)
                "Copied ${text.length} chars to clipboard."
            }
            "read_notifications" -> {
                val limit = args.optInt("limit", 10).coerceIn(1, 30)
                val items = OperitNotificationStore.snapshot(limit = limit, includeOngoing = false)
                if (items.isEmpty()) "(لا توجد إشعارات أو إذن Notification Listener غير مفعّل)"
                else items.joinToString("\n") { "[${it.packageName}] ${it.text}" }
            }
            "device_status" -> {
                val bm = context.getSystemService(Context.BATTERY_SERVICE) as? BatteryManager
                val pct = bm?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY) ?: -1
                val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
                val mi = ActivityManager.MemoryInfo()
                am?.getMemoryInfo(mi)
                val availMb = mi.availMem / (1024 * 1024)
                val totalMb = mi.totalMem / (1024 * 1024)
                val (executor, perm) = ShellExecutorFactory.getHighestAvailableExecutor(context)
                "Battery: $pct% | RAM free: $availMb/$totalMb MB | Shell: ${executor.getPermissionLevel()} (granted=${perm.granted}) | Accessibility: ${YazanAccessibilityService.isConnected()}"
            }
            "read_screen" -> {
                val svc = YazanAccessibilityService.instance
                    ?: return@withContext "خدمة Accessibility غير مفعّلة. اطلب من المستخدم تفعيل «يزن» من إعدادات إمكانية الوصول."
                withContext(Dispatchers.Main) { svc.dumpScreenSummary() }
            }
            "click_text" -> {
                val svc = YazanAccessibilityService.instance
                    ?: return@withContext "خدمة Accessibility غير مفعّلة."
                val text = args.optString("text").trim()
                if (text.isEmpty()) return@withContext "Error: empty text"
                val ok = withContext(Dispatchers.Main) { svc.clickByText(text) }
                if (ok) "Clicked '$text'" else "Element '$text' not found or not clickable"
            }
            "type_text" -> {
                val svc = YazanAccessibilityService.instance
                    ?: return@withContext "خدمة Accessibility غير مفعّلة."
                val text = args.optString("text")
                val ok = withContext(Dispatchers.Main) { svc.inputTextIntoFocusedField(text) }
                if (ok) "Typed ${text.length} chars into focused field" else "No focused input field found"
            }
            "tap_coordinates" -> {
                val svc = YazanAccessibilityService.instance
                    ?: return@withContext "خدمة Accessibility غير مفعّلة."
                val x = args.optDouble("x", -1.0).toFloat()
                val y = args.optDouble("y", -1.0).toFloat()
                if (x < 0f || y < 0f) return@withContext "Error: invalid coordinates"
                val ok = withContext(Dispatchers.Main) { svc.tapAt(x, y) }
                if (ok) "Tapped ($x, $y)" else "Gesture failed"
            }
            "global_action" -> {
                val svc = YazanAccessibilityService.instance
                    ?: return@withContext "خدمة Accessibility غير مفعّلة."
                val act = args.optString("action").trim().lowercase()
                val ok = withContext(Dispatchers.Main) {
                    when (act) {
                        "back" -> svc.pressBack()
                        "home" -> svc.pressHome()
                        "recents" -> svc.openRecents()
                        else -> false
                    }
                }
                if (ok) "Performed $act" else "Unknown or failed action: $act"
            }
            else -> "Unknown tool: ${call.name}"
        }
    }

    private fun functionTool(
        name: String,
        description: String,
        properties: JSONObject,
        required: List<String>,
    ): JSONObject = JSONObject().apply {
        put("type", "function")
        put("function", JSONObject().apply {
            put("name", name)
            put("description", description)
            put("parameters", JSONObject().apply {
                put("type", "object")
                put("properties", properties)
                if (required.isNotEmpty()) {
                    put("required", JSONArray(required))
                }
            })
        })
    }
}
