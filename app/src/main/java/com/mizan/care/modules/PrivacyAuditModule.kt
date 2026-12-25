package com.mizan.care.modules

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import com.mizan.care.core.PrivilegeManager
import com.mizan.care.core.RollbackStore
import com.mizan.care.core.ShellExecutor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class SensitivePermissionItem(
    val packageName: String,
    val appLabel: String,
    val permission: String,
    val appOpName: String,
    val labelAr: String
)

object PrivacyAuditModule {

    private val TRACKED_PERMISSIONS = listOf(
        Triple(Manifest.permission.CAMERA, "CAMERA", "الكاميرا"),
        Triple(Manifest.permission.RECORD_AUDIO, "RECORD_AUDIO", "الميكروفون"),
        Triple(Manifest.permission.ACCESS_FINE_LOCATION, "FINE_LOCATION", "الموقع الدقيق"),
        Triple(Manifest.permission.READ_CONTACTS, "READ_CONTACTS", "جهات الاتصال"),
        Triple(Manifest.permission.READ_SMS, "READ_SMS", "الرسائل النصية (SMS)")
    )

    suspend fun scanUserApps(context: Context): List<SensitivePermissionItem> =
        withContext(Dispatchers.IO) {
            val pm = context.packageManager
            val userApps = AppManagerModule.listInstalledApps(context)
                .filter { !it.isSystem && !it.isProtected && it.isEnabled }
            val findings = mutableListOf<SensitivePermissionItem>()

            for (app in userApps) {
                for ((perm, opName, labelAr) in TRACKED_PERMISSIONS) {
                    val granted = try {
                        pm.checkPermission(perm, app.packageName) == PackageManager.PERMISSION_GRANTED
                    } catch (_: Throwable) {
                        false
                    }
                    if (granted) {
                        findings.add(
                            SensitivePermissionItem(
                                packageName = app.packageName,
                                appLabel = app.label,
                                permission = perm,
                                appOpName = opName,
                                labelAr = labelAr
                            )
                        )
                    }
                }
            }
            findings.take(60)
        }

    suspend fun revokePermission(
        item: SensitivePermissionItem,
        rollbackStore: RollbackStore
    ): ModuleActionResult {
        if (!PrivilegeManager.isShellAvailable()) {
            return ModuleActionResult(false, "يلزم تفعيل Shizuku لسحب الصلاحية برمجياً.")
        }
        val res = ShellExecutor.run(
            "pm revoke ${item.packageName} ${item.permission} && cmd appops set ${item.packageName} ${item.appOpName} ignore",
            10L
        )
        if (!res.ok) {
            return ModuleActionResult(
                false,
                "تعذر سحب إذن ${item.labelAr} من ${item.appLabel}.",
                res.stderr.ifBlank { res.stdout }
            )
        }
        rollbackStore.record(
            title = "سحب إذن ${item.labelAr} من ${item.appLabel}",
            undoCommand = "pm grant ${item.packageName} ${item.permission} && cmd appops set ${item.packageName} ${item.appOpName} allow",
            category = "privacy"
        )
        return ModuleActionResult(true, "تم سحب إذن ${item.labelAr} من ${item.appLabel} بأمان.")
    }
}
