package com.mizan.care.ui

import android.app.Application
import android.content.Context
import android.content.Intent
import android.provider.Settings
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.mizan.care.MizanApp
import com.mizan.care.core.PrivilegeManager
import com.mizan.care.core.PrivilegeMode
import com.mizan.care.core.RollbackEntry
import com.mizan.care.core.ShellExecutor
import com.mizan.care.diagnostics.DeviceDiagnostics
import com.mizan.care.diagnostics.DiagnosticsEngine
import com.mizan.care.modules.AppEntry
import com.mizan.care.modules.AppManagerModule
import com.mizan.care.modules.BackupReportModule
import com.mizan.care.modules.BatteryLabModule
import com.mizan.care.modules.BatteryLabReport
import com.mizan.care.modules.CrashDoctorModule
import com.mizan.care.modules.CrashDoctorReport
import com.mizan.care.modules.DnsPreset
import com.mizan.care.modules.LocalizationModule
import com.mizan.care.modules.ModesModule
import com.mizan.care.modules.ModuleActionResult
import com.mizan.care.modules.NetworkModule
import com.mizan.care.modules.OptimizationModule
import com.mizan.care.modules.PrivacyAuditModule
import com.mizan.care.modules.SensitivePermissionItem
import com.mizan.care.modules.StorageAnalyzerModule
import com.mizan.care.modules.StorageReport
import com.mizan.care.modules.UsageModePreset
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

class MizanViewModel(application: Application) : AndroidViewModel(application) {
    private val app = application as MizanApp
    private val rollbackStore = app.rollbackStore
    private val prefs = application.getSharedPreferences("mizan_state", Context.MODE_PRIVATE)

    val privilegeMode: StateFlow<PrivilegeMode> = PrivilegeManager.mode

    private val _isDarkTheme = MutableStateFlow(prefs.getBoolean("dark_theme", true))
    val isDarkTheme: StateFlow<Boolean> = _isDarkTheme.asStateFlow()

    private val _diagnostics = MutableStateFlow(DeviceDiagnostics())
    val diagnostics: StateFlow<DeviceDiagnostics> = _diagnostics.asStateFlow()

    private val _storageReport = MutableStateFlow(StorageReport())
    val storageReport: StateFlow<StorageReport> = _storageReport.asStateFlow()

    private val _batteryReport = MutableStateFlow(BatteryLabReport())
    val batteryReport: StateFlow<BatteryLabReport> = _batteryReport.asStateFlow()

    private val _privacyItems = MutableStateFlow<List<SensitivePermissionItem>>(emptyList())
    val privacyItems: StateFlow<List<SensitivePermissionItem>> = _privacyItems.asStateFlow()

    private val _crashReport = MutableStateFlow(CrashDoctorReport())
    val crashReport: StateFlow<CrashDoctorReport> = _crashReport.asStateFlow()

    private val _busy = MutableStateFlow(false)
    val busy: StateFlow<Boolean> = _busy.asStateFlow()

    private val _statusBanner = MutableStateFlow<ModuleActionResult?>(null)
    val statusBanner: StateFlow<ModuleActionResult?> = _statusBanner.asStateFlow()

    private val _apps = MutableStateFlow<List<AppEntry>>(emptyList())
    val apps: StateFlow<List<AppEntry>> = _apps.asStateFlow()

    private val _rollbacks = MutableStateFlow<List<RollbackEntry>>(emptyList())
    val rollbacks: StateFlow<List<RollbackEntry>> = _rollbacks.asStateFlow()

    private val _activeDnsId = MutableStateFlow("auto")
    val activeDnsId: StateFlow<String> = _activeDnsId.asStateFlow()

    private val _activeAnimScale = MutableStateFlow("1.0")
    val activeAnimScale: StateFlow<String> = _activeAnimScale.asStateFlow()

    private val _activeLocaleTag = MutableStateFlow("")
    val activeLocaleTag: StateFlow<String> = _activeLocaleTag.asStateFlow()

    private val _activeModeId = MutableStateFlow(prefs.getString("active_mode", "normal") ?: "normal")
    val activeModeId: StateFlow<String> = _activeModeId.asStateFlow()

    init {
        refreshAll()
    }

    fun toggleTheme() {
        val next = !_isDarkTheme.value
        _isDarkTheme.value = next
        prefs.edit().putBoolean("dark_theme", next).apply()
    }

    fun refreshAll() {
        PrivilegeManager.refresh()
        _rollbacks.value = rollbackStore.list()
        scanDiagnostics()
        loadApps()
        scanBatteryLab()
        syncActiveSettings()
    }

    fun scanStorage() {
        viewModelScope.launch {
            _busy.value = true
            _storageReport.value = StorageAnalyzerModule.analyze(getApplication())
            _busy.value = false
        }
    }

    fun scanBatteryLab() {
        viewModelScope.launch {
            _batteryReport.value = BatteryLabModule.collect(getApplication())
        }
    }

    fun scanPrivacy() {
        viewModelScope.launch {
            _busy.value = true
            _privacyItems.value = PrivacyAuditModule.scanUserApps(getApplication())
            _busy.value = false
        }
    }

    fun scanCrashes() {
        viewModelScope.launch {
            _busy.value = true
            _crashReport.value = CrashDoctorModule.scan()
            _busy.value = false
        }
    }

    private fun syncActiveSettings() {
        if (!PrivilegeManager.isShellAvailable()) return
        viewModelScope.launch(Dispatchers.IO) {
            val dnsMode = ShellExecutor.run("settings get global private_dns_mode", 4L).stdout.trim()
            val dnsSpec = ShellExecutor.run("settings get global private_dns_specifier", 4L).stdout.trim()
            _activeDnsId.value = when {
                dnsMode == "off" -> "off"
                dnsMode == "hostname" && dnsSpec.contains("cloudflare") -> "cloudflare"
                dnsMode == "hostname" && dnsSpec.contains("adguard") -> "adguard"
                dnsMode == "hostname" && dnsSpec.contains("google") -> "google"
                else -> "auto"
            }

            val anim = ShellExecutor.run("settings get global window_animation_scale", 4L).stdout.trim()
            if (anim.isNotBlank() && anim != "null") {
                _activeAnimScale.value = when {
                    anim.startsWith("0.0") || anim == "0" -> "0.0"
                    anim.startsWith("0.5") -> "0.5"
                    else -> "1.0"
                }
            }

            val loc = LocalizationModule.readCurrentSystemLocale()
            if (loc.isNotBlank()) _activeLocaleTag.value = loc
        }
    }

    fun clearBanner() {
        _statusBanner.value = null
    }

    fun scanDiagnostics() {
        viewModelScope.launch {
            _busy.value = true
            _diagnostics.value = DiagnosticsEngine.collect(getApplication())
            _busy.value = false
        }
    }

    fun loadApps() {
        viewModelScope.launch(Dispatchers.IO) {
            _apps.value = AppManagerModule.listInstalledApps(getApplication())
        }
    }

    fun requestShizukuPermission() {
        PrivilegeManager.requestPermission()
    }

    fun applyLocale(tag: String) {
        runAction {
            val res = LocalizationModule.applySystemLocale(getApplication(), tag, rollbackStore)
            if (res.ok) _activeLocaleTag.value = tag
            res
        }
    }

    fun applyLocaleToAllApps(tag: String) {
        runAction {
            val res = LocalizationModule.applyLocaleToAllUserApps(getApplication(), tag, rollbackStore)
            if (res.ok) _activeLocaleTag.value = tag
            res
        }
    }

    fun grantLocalePermission() {
        runAction { LocalizationModule.grantChangeConfiguration(getApplication()) }
    }

    fun refreshCellular() {
        runAction { NetworkModule.refreshCellularRadio() }
    }

    fun restartWifi() {
        runAction { NetworkModule.restartWifi() }
    }

    fun testNetwork() {
        runAction { NetworkModule.testConnectivity() }
    }

    fun applyDns(preset: DnsPreset) {
        runAction {
            val res = NetworkModule.applyPrivateDns(preset, rollbackStore)
            if (res.ok) _activeDnsId.value = preset.id
            res
        }
    }

    fun clearCaches() {
        runAction {
            val res = OptimizationModule.clearAllCaches()
            _storageReport.value = StorageAnalyzerModule.analyze(getApplication())
            res
        }
    }

    fun runArtOpt() {
        runAction { OptimizationModule.runArtOptimization() }
    }

    fun killBg() {
        runAction { OptimizationModule.killBackgroundProcesses() }
    }

    fun setAnimationScale(scale: String) {
        runAction {
            val res = OptimizationModule.setAnimationScale(scale, rollbackStore)
            if (res.ok) _activeAnimScale.value = scale
            res
        }
    }

    fun resetDisplay() {
        runAction { OptimizationModule.resetDisplayOverrides() }
    }

    fun activateMode(mode: UsageModePreset) {
        runAction {
            val res = ModesModule.activateMode(mode, rollbackStore)
            if (res.ok) {
                _activeModeId.value = mode.id
                prefs.edit().putString("active_mode", mode.id).apply()
            }
            res
        }
    }

    fun revokePrivacyPermission(item: SensitivePermissionItem) {
        runAction {
            val res = PrivacyAuditModule.revokePermission(item, rollbackStore)
            if (res.ok) {
                _privacyItems.value = _privacyItems.value.filterNot {
                    it.packageName == item.packageName && it.permission == item.permission
                }
            }
            res
        }
    }

    fun runQuickMaintenance() {
        viewModelScope.launch {
            _busy.value = true
            PrivilegeManager.refresh()
            val cache = OptimizationModule.clearAllCaches()
            val bg = OptimizationModule.killBackgroundProcesses()
            val anim = OptimizationModule.setAnimationScale("0.5", rollbackStore)
            if (anim.ok) _activeAnimScale.value = "0.5"
            val ok = cache.ok || bg.ok || anim.ok
            val message = when {
                ok -> "اكتملت الصيانة الشاملة بنجاح."
                !PrivilegeManager.isShellAvailable() -> "يلزم تفعيل Shizuku لتنفيذ الصيانة العميقة."
                else -> "Shizuku مفعّل لكن فشل تنفيذ أوامر الصيانة."
            }
            val details = listOf(cache, bg, anim)
                .map { res -> if (res.detail.isNotBlank()) "${res.message} (${res.detail})" else res.message }
                .joinToString(" • ")
            _statusBanner.value = ModuleActionResult(ok = ok, message = message, detail = details)
            _rollbacks.value = rollbackStore.list()
            _diagnostics.value = DiagnosticsEngine.collect(getApplication())
            _storageReport.value = StorageAnalyzerModule.analyze(getApplication())
            _batteryReport.value = BatteryLabModule.collect(getApplication())
            syncActiveSettings()
            _busy.value = false
        }
    }

    fun forceStop(pkg: String) {
        runAction { OptimizationModule.forceStopPackage(pkg) }
    }

    fun restrictBattery(pkg: String) {
        runAction { OptimizationModule.restrictBackgroundBattery(pkg, rollbackStore) }
    }

    fun disableApp(entry: AppEntry) {
        runAction {
            val res = AppManagerModule.disableForUser(entry, rollbackStore)
            loadApps()
            res
        }
    }

    fun enableApp(pkg: String) {
        runAction {
            val res = AppManagerModule.enableForUser(pkg)
            loadApps()
            res
        }
    }

    fun undoEntry(entry: RollbackEntry) {
        viewModelScope.launch {
            _busy.value = true
            val res = ShellExecutor.run(entry.undoCommand, 15L)
            if (res.ok) {
                rollbackStore.remove(entry.id)
                _rollbacks.value = rollbackStore.list()
                loadApps()
                if (entry.category == "modes") {
                    _activeModeId.value = "normal"
                    prefs.edit().putString("active_mode", "normal").apply()
                }
                _statusBanner.value = ModuleActionResult(true, "تم التراجع بنجاح: ${entry.title}")
            } else {
                _statusBanner.value = ModuleActionResult(
                    false,
                    "تعذر التراجع التلقائي.",
                    res.stderr.ifBlank { res.stdout }
                )
            }
            _diagnostics.value = DiagnosticsEngine.collect(getApplication())
            syncActiveSettings()
            _busy.value = false
        }
    }

    fun shareMaintenanceReport(context: Context) {
        val activeTitle = ModesModule.presets.firstOrNull { it.id == _activeModeId.value }?.title
            ?: "الوضع المتوازن"
        val report = BackupReportModule.buildMaintenanceReportText(
            diag = _diagnostics.value,
            storage = _storageReport.value,
            battery = _batteryReport.value,
            activeModeTitle = activeTitle,
            rollbackCount = _rollbacks.value.size
        )
        BackupReportModule.shareText(context, "تقرير صيانة ميزان", report)
        _statusBanner.value = ModuleActionResult(true, "تم تجهيز تقرير الصيانة للمشاركة.")
    }

    fun exportBackupJson(context: Context) {
        val json = BackupReportModule.exportRollbacksJson(_rollbacks.value)
        BackupReportModule.shareText(context, "نسخة احتياطية ميزان (JSON)", json)
        _statusBanner.value = ModuleActionResult(true, "تم تصدير النسخة الاحتياطية لسجل التراجع.")
    }

    fun openDeveloperOptions(context: Context) {
        try {
            context.startActivity(
                Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        } catch (_: Throwable) {
            _statusBanner.value = ModuleActionResult(false, "فعّل خيارات المطور من حول الهاتف أولاً.")
        }
    }

    fun openShizukuApp(context: Context) {
        val launch = context.packageManager.getLaunchIntentForPackage("moe.shizuku.privileged.api")
        if (launch != null) {
            context.startActivity(launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        } else {
            _statusBanner.value = ModuleActionResult(false, "تطبيق Shizuku غير مثبت على الهاتف.")
        }
    }

    fun openLanguageSettings(context: Context) {
        if (!LocalizationModule.openLanguageSettings(context)) {
            _statusBanner.value = ModuleActionResult(false, "تعذر فتح إعدادات اللغة على هذا الجهاز.")
        }
    }

    fun openApnSettings(context: Context) {
        if (!NetworkModule.openApnSettings(context)) {
            _statusBanner.value = ModuleActionResult(false, "تعذر فتح صفحة APN مباشرة.")
        }
    }

    fun openRadioInfo(context: Context) {
        if (!NetworkModule.openHiddenRadioInfo(context)) {
            _statusBanner.value = ModuleActionResult(false, "هذه الواجهة غير متوفرة في هذا الروم.")
        }
    }

    private fun runAction(block: suspend () -> ModuleActionResult) {
        viewModelScope.launch {
            _busy.value = true
            val res = block()
            _statusBanner.value = res
            _rollbacks.value = rollbackStore.list()
            _diagnostics.value = DiagnosticsEngine.collect(getApplication())
            _batteryReport.value = BatteryLabModule.collect(getApplication())
            syncActiveSettings()
            _busy.value = false
        }
    }
}
