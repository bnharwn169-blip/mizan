package com.mizan.care.modules

import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import com.mizan.care.core.PrivilegeManager
import com.mizan.care.core.RollbackStore
import com.mizan.care.core.ShellExecutor

enum class AppCategory(val labelAr: String) {
    BLOATWARE_SAFE("زائد — آمن للتعطيل"),
    USER_APP("تطبيق مستخدم"),
    SYSTEM_OPTIONAL("نظام اختياري"),
    SYSTEM_CORE("أساسي محمي")
}

data class AppEntry(
    val packageName: String,
    val label: String,
    val isSystem: Boolean,
    val isLaunchable: Boolean,
    val isEnabled: Boolean,
    val isProtected: Boolean,
    val isInternalOverlay: Boolean,
    val category: AppCategory,
    val noteAr: String
)

object AppManagerModule {

    private val PROTECTED_PREFIXES = listOf(
        "android",
        "com.android.systemui",
        "com.android.settings",
        "com.android.phone",
        "com.android.server.telecom",
        "com.android.packageinstaller",
        "com.google.android.packageinstaller",
        "com.google.android.gms",
        "com.google.android.gsf",
        "com.google.android.webview",
        "com.android.providers.",
        "com.android.bluetooth",
        "com.android.nfc",
        "com.android.keychain",
        "com.android.certinstaller",
        "com.android.shell",
        "com.samsung.android.honeyboard",
        "com.samsung.android.incallui",
        "com.samsung.android.dialer",
        "com.samsung.android.messaging",
        "com.android.inputmethod",
        "com.google.android.inputmethod.latin",
        "com.miui.securitycenter",
        "com.miui.home",
        "com.sec.android.app.launcher",
        "com.google.android.apps.nexuslauncher",
        "moe.shizuku.privileged.api",
        "com.mizan.care"
    )

    // Known safe-to-disable bloatware / telemetry / preinstalled stubs with Arabic explanations.
    private val KNOWN_BLOATWARE: Map<String, String> = mapOf(
        "com.facebook.services" to "خدمة خلفية لفيسبوك — تعطيلها يقلل استنزاف البطارية",
        "com.facebook.system" to "مثبّت فيسبوك التلقائي في الخلفية",
        "com.facebook.appmanager" to "مدير تحديثات فيسبوك في الخلفية",
        "com.meta.services" to "خدمات ميتا الخلفية — آمن للتعطيل",
        "com.samsung.android.bixby.agent" to "مساعد Bixby الصوتي — آمن إن لم تستخدمه",
        "com.samsung.android.bixby.wakeup" to "تشغيل Bixby بالصوت في الخلفية",
        "com.samsung.android.app.spage" to "صفحة الأخبار Samsung Free/News",
        "com.samsung.android.aremoji" to "تطبيق الرموز التعبيرية AR Emoji",
        "com.samsung.android.arzone" to "منطقة الواقع المعزز AR Zone",
        "com.samsung.android.game.gamehome" to "مركز الألعاب Gaming Hub",
        "com.samsung.android.kidsinstaller" to "مثبّت وضع الأطفال Samsung Kids",
        "com.samsung.android.app.tips" to "تطبيق النصائح الإرشادية",
        "com.microsoft.appmanager" to "ربط الهاتف بويندوز — آمن إن لم تستخدمه",
        "com.miui.analytics" to "خدمة تحليلات شاومي في الخلفية",
        "com.miui.daemon" to "خدمة إحصاءات شاومي في الخلفية",
        "com.miui.msa.global" to "خدمة إعلانات النظام في شاومي (MSA)",
        "com.android.chrome" to "متصفح كروم — عطّله فقط إن كنت تستخدم متصفحاً آخر",
        "com.google.android.youtube" to "تطبيق يوتيوب الرسمي",
        "com.google.android.apps.tachyon" to "Google Meet لمكالمات الفيديو",
        "com.google.android.apps.magazines" to "أخبار جوجل (Google News)",
        "com.google.android.videos" to "Google TV / أفلام جوجل",
        "com.google.android.music" to "خدمة موسيقى جوجل القديمة",
        "com.google.android.apps.podcasts" to "بودكاست جوجل"
    )

    fun isProtectedPackage(packageName: String): Boolean {
        val pkg = packageName.trim().lowercase()
        if (pkg == "android") return true
        return PROTECTED_PREFIXES.any {
            pkg == it || pkg.startsWith("$it.") || (pkg.startsWith(it) && it.endsWith("."))
        }
    }

    fun isInternalOverlayPackage(packageName: String): Boolean {
        val pkg = packageName.trim().lowercase()
        return pkg.contains(".overlay") ||
            pkg.contains(".rro") ||
            pkg.contains(".theme.") ||
            pkg.contains(".auto_generated_rro") ||
            pkg.contains("res.overlay") ||
            pkg.startsWith("com.android.theme.") ||
            pkg.startsWith("com.android.internal.")
    }

    fun classifyApp(
        packageName: String,
        isSystem: Boolean,
        isLaunchable: Boolean
    ): Triple<AppCategory, Boolean, String> {
        val protected = isProtectedPackage(packageName)
        if (protected) {
            return Triple(
                AppCategory.SYSTEM_CORE,
                true,
                "حزمة نظام أساسية — محمية لحفظ استقرار الهاتف"
            )
        }
        KNOWN_BLOATWARE[packageName]?.let { note ->
            return Triple(AppCategory.BLOATWARE_SAFE, false, note)
        }
        if (!isSystem) {
            return Triple(
                AppCategory.USER_APP,
                false,
                "تطبيق مثبّت من قِبل المستخدم — يمكن إيقافه أو تقييد بطاريته"
            )
        }
        if (isInternalOverlayPackage(packageName) || !isLaunchable) {
            return Triple(
                AppCategory.SYSTEM_CORE,
                true,
                "مكوّن نظام داخلي غير مرئي — لا يُنصح بالعبث به"
            )
        }
        return Triple(
            AppCategory.SYSTEM_OPTIONAL,
            false,
            "تطبيق نظام مرئي — عطّله فقط إن كنت متأكداً أنك لا تحتاجه"
        )
    }

    fun listInstalledApps(context: Context): List<AppEntry> {
        val pm = context.packageManager
        val launchablePackages = try {
            val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
            pm.queryIntentActivities(intent, 0)
                .mapNotNull { it.activityInfo?.packageName }
                .toSet()
        } catch (_: Throwable) {
            emptySet()
        }

        val apps = pm.getInstalledApplications(0)
        return apps.mapNotNull { info ->
            try {
                val label = pm.getApplicationLabel(info)?.toString()?.ifBlank { info.packageName }
                    ?: info.packageName
                val isSystem = (info.flags and ApplicationInfo.FLAG_SYSTEM) != 0
                val isLaunchable = launchablePackages.contains(info.packageName)
                val (category, protected, note) = classifyApp(
                    packageName = info.packageName,
                    isSystem = isSystem,
                    isLaunchable = isLaunchable
                )
                val enabledState = try {
                    pm.getApplicationEnabledSetting(info.packageName)
                } catch (_: Throwable) {
                    PackageManager.COMPONENT_ENABLED_STATE_DEFAULT
                }
                val isEffectivelyEnabled = info.enabled &&
                    enabledState != PackageManager.COMPONENT_ENABLED_STATE_DISABLED &&
                    enabledState != PackageManager.COMPONENT_ENABLED_STATE_DISABLED_USER &&
                    enabledState != PackageManager.COMPONENT_ENABLED_STATE_DISABLED_UNTIL_USED
                AppEntry(
                    packageName = info.packageName,
                    label = label,
                    isSystem = isSystem,
                    isLaunchable = isLaunchable,
                    isEnabled = isEffectivelyEnabled,
                    isProtected = protected,
                    isInternalOverlay = isInternalOverlayPackage(info.packageName),
                    category = category,
                    noteAr = note
                )
            } catch (_: Throwable) {
                null
            }
        }.sortedWith(
            compareBy<AppEntry> {
                when (it.category) {
                    AppCategory.BLOATWARE_SAFE -> 0
                    AppCategory.USER_APP -> 1
                    AppCategory.SYSTEM_OPTIONAL -> 2
                    AppCategory.SYSTEM_CORE -> 3
                }
            }.thenBy { it.label.lowercase() }
        )
    }

    fun loadAppIconBitmap(context: Context, packageName: String, sizePx: Int = 96): ImageBitmap? {
        return try {
            val drawable: Drawable = context.packageManager.getApplicationIcon(packageName)
            val bitmap = if (drawable is BitmapDrawable && drawable.bitmap != null) {
                Bitmap.createScaledBitmap(drawable.bitmap, sizePx, sizePx, true)
            } else {
                val bmp = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
                val canvas = Canvas(bmp)
                drawable.setBounds(0, 0, canvas.width, canvas.height)
                drawable.draw(canvas)
                bmp
            }
            bitmap.asImageBitmap()
        } catch (_: Throwable) {
            null
        }
    }

    suspend fun disableForUser(
        app: AppEntry,
        rollbackStore: RollbackStore
    ): ModuleActionResult {
        if (app.isProtected) {
            return ModuleActionResult(false, "هذا التطبيق أساسي للنظام ومحمي من التعطيل.")
        }
        if (!PrivilegeManager.isShellAvailable()) {
            return ModuleActionResult(false, "يلزم تفعيل Shizuku لتعطيل التطبيقات.")
        }
        val res = ShellExecutor.run("pm disable-user --user 0 ${app.packageName}", 10L)
        if (!res.ok) {
            return ModuleActionResult(false, "تعذر تعطيل ${app.label}.", res.stderr.ifBlank { res.stdout })
        }
        rollbackStore.record(
            title = "تعطيل تطبيق ${app.label} (${app.packageName})",
            undoCommand = "pm enable ${app.packageName}",
            category = "apps"
        )
        return ModuleActionResult(true, "تم تعطيل ${app.label} بأمان ويمكن استعادته من خانة التراجع.")
    }

    suspend fun enableForUser(packageName: String): ModuleActionResult {
        if (!PrivilegeManager.isShellAvailable()) {
            return ModuleActionResult(false, "يلزم تفعيل Shizuku لإعادة تفعيل التطبيق.")
        }
        val res = ShellExecutor.run("pm enable $packageName", 10L)
        return if (res.ok) {
            ModuleActionResult(true, "تمت إعادة تفعيل $packageName بنجاح.")
        } else {
            val restore = ShellExecutor.run("cmd package install-existing $packageName", 10L)
            if (restore.ok) {
                ModuleActionResult(true, "تمت استعادة $packageName بنجاح.")
            } else {
                ModuleActionResult(false, "تعذر استعادة $packageName.", res.stderr)
            }
        }
    }

    suspend fun uninstallForUser(
        app: AppEntry,
        rollbackStore: RollbackStore
    ): ModuleActionResult {
        if (app.isProtected) {
            return ModuleActionResult(false, "هذا التطبيق أساسي للنظام ومحمي من الإزالة.")
        }
        if (!PrivilegeManager.isShellAvailable()) {
            return ModuleActionResult(false, "يلزم تفعيل Shizuku لإزالة تطبيقات النظام للمستخدم.")
        }
        val res = ShellExecutor.run("pm uninstall -k --user 0 ${app.packageName}", 12L)
        if (!res.ok) {
            return ModuleActionResult(false, "تعذرت إزالة ${app.label}.", res.stderr.ifBlank { res.stdout })
        }
        rollbackStore.record(
            title = "إزالة ${app.label} للمستخدم (${app.packageName})",
            undoCommand = "cmd package install-existing ${app.packageName}",
            category = "apps"
        )
        return ModuleActionResult(true, "تمت إزالة ${app.label} للمستخدم الحالي مع حفظ خيار الاستعادة.")
    }
}
