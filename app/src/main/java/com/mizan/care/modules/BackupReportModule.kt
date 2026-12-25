package com.mizan.care.modules

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import com.mizan.care.core.RollbackEntry
import com.mizan.care.diagnostics.DeviceDiagnostics
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object BackupReportModule {

    fun buildMaintenanceReportText(
        diag: DeviceDiagnostics,
        storage: StorageReport,
        battery: BatteryLabReport,
        activeModeTitle: String,
        rollbackCount: Int
    ): String {
        val date = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).format(Date())
        return buildString {
            appendLine("تقرير صيانة هاتف — تطبيق ميزان (Mizan)")
            appendLine("التاريخ: $date")
            appendLine("الجهاز: ${diag.model} (${diag.androidVersion})")
            appendLine("مؤشر الصحة: ${diag.healthScore}/100")
            appendLine("الوضع النشط: $activeModeTitle")
            appendLine("──────────")
            appendLine("• التخزين: ${storage.usedPercent}% مستخدم | متاح ${StorageAnalyzerModule.formatBytes(storage.freeBytes)}")
            if (storage.totalCacheBytes > 0L) {
                appendLine("• الكاش القابل للاستعادة: ${StorageAnalyzerModule.formatBytes(storage.totalCacheBytes)}")
            }
            appendLine("• البطارية: ${battery.levelPercent}% | الحرارة: ${battery.temperatureC}°C | التيار: ${battery.currentMa}mA | الصحة: ${battery.healthLabel}")
            appendLine("• الرام: ${diag.memory.usedPercent}% مستخدم (متاح ${diag.memory.availableMb} MB)")
            appendLine("• الشبكة: ${diag.networkOperator} | Ping: ${if (diag.pingMs >= 0) "${diag.pingMs}ms" else "غير متصل"}")
            appendLine("• الانهيارات المرصودة: ${diag.recentCrashes.size}")
            appendLine("• التعديلات المسجلة للتراجع: $rollbackCount")
            if (diag.issues.isNotEmpty()) {
                appendLine("──────────")
                appendLine("الملاحظات المكتشفة:")
                diag.issues.forEach { appendLine("- $it") }
            }
        }
    }

    fun exportRollbacksJson(entries: List<RollbackEntry>): String {
        val root = JSONObject()
        root.put("app", "Mizan")
        root.put("version", "1.3.0")
        root.put("exportedAt", System.currentTimeMillis())
        val arr = JSONArray()
        entries.forEach { e ->
            arr.put(
                JSONObject().apply {
                    put("id", e.id)
                    put("title", e.title)
                    put("undoCommand", e.undoCommand)
                    put("category", e.category)
                    put("timestamp", e.timestamp)
                }
            )
        }
        root.put("rollbacks", arr)
        return root.toString(2)
    }

    fun shareText(context: Context, title: String, body: String) {
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, title)
            putExtra(Intent.EXTRA_TEXT, body)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(Intent.createChooser(intent, title).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    fun copyToClipboard(context: Context, label: String, text: String) {
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cm.setPrimaryClip(ClipData.newPlainText(label, text))
    }
}
