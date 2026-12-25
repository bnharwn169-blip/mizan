package com.mizan.care.ui

import android.app.Application
import android.content.Context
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
import com.mizan.care.modules.DnsPreset
import com.mizan.care.modules.LocalizationModule
import com.mizan.care.modules.ModuleActionResult
import com.mizan.care.modules.NetworkModule
import com.mizan.care.modules.OptimizationModule
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

class MizanViewModel(application: Application) : AndroidViewModel(application) {
    private val app = application as MizanApp
    private val rollbackStore = app.rollbackStore

    val privilegeMode: StateFlow<PrivilegeMode> = PrivilegeManager.mode

    private val _diagnostics = MutableStateFlow(DeviceDiagnostics())
    val diagnostics: StateFlow<DeviceDiagnostics> = _diagnostics.asStateFlow()

    private val _busy = MutableStateFlow(false)
    val busy: StateFlow<Boolean> = _busy.asStateFlow()

    private val _statusBanner = MutableStateFlow<ModuleActionResult?>(null)
    val statusBanner: StateFlow<ModuleActionResult?> = _statusBanner.asStateFlow()

    private val _apps = MutableStateFlow<List<AppEntry>>(emptyList())
    val apps: StateFlow<List<AppEntry>> = _apps.asStateFlow()

    private val _rollbacks = MutableStateFlow<List<RollbackEntry>>(emptyList())
    val rollbacks: StateFlow<List<RollbackEntry>> = _rollbacks.asStateFlow()

    init {
        refreshAll()
    }

    fun refreshAll() {
        PrivilegeManager.refresh()
        _rollbacks.value = rollbackStore.list()
        scanDiagnostics()
        loadApps()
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
            LocalizationModule.applySystemLocale(getApplication(), tag, rollbackStore)
        }
    }

    fun grantLocalePermission() {
        runAction {
            LocalizationModule.grantChangeConfiguration(getApplication())
        }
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
        runAction { NetworkModule.applyPrivateDns(preset, rollbackStore) }
    }

    fun clearCaches() {
        runAction { OptimizationModule.clearAllCaches() }
    }

    fun runArtOpt() {
        runAction { OptimizationModule.runArtOptimization() }
    }

    fun killBg() {
        runAction { OptimizationModule.killBackgroundProcesses() }
    }

    fun setAnimationScale(scale: String) {
        runAction { OptimizationModule.setAnimationScale(scale, rollbackStore) }
    }

    fun resetDisplay() {
        runAction { OptimizationModule.resetDisplayOverrides() }
    }

    fun runQuickMaintenance() {
        viewModelScope.launch {
            _busy.value = true
            PrivilegeManager.refresh()
            val cache = OptimizationModule.clearAllCaches()
            val bg = OptimizationModule.killBackgroundProcesses()
            val anim = OptimizationModule.setAnimationScale("0.5", rollbackStore)
            val ok = cache.ok || bg.ok || anim.ok
            val message = when {
                ok -> "اكتملت الصيانة الشاملة بنجاح."
                !PrivilegeManager.isShellAvailable() -> "يلزم تفعيل Shizuku لتنفيذ الصيانة العميقة."
                else -> "Shizuku مفعّل لكن فشل تنفيذ أوامر الصيانة."
            }
            val details = listOf(cache, bg, anim)
                .map { res -> if (res.detail.isNotBlank()) "${res.message} (${res.detail})" else res.message }
                .joinToString(" • ")
            _statusBanner.value = ModuleActionResult(
                ok = ok,
                message = message,
                detail = details
            )
            _rollbacks.value = rollbackStore.list()
            _diagnostics.value = DiagnosticsEngine.collect(getApplication())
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

    fun uninstallAppForUser(entry: AppEntry) {
        runAction {
            val res = AppManagerModule.uninstallForUser(entry, rollbackStore)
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
                _statusBanner.value = ModuleActionResult(true, "تم التراجع بنجاح: ${entry.title}")
            } else {
                _statusBanner.value = ModuleActionResult(
                    false,
                    "تعذر التراجع التلقائي.",
                    res.stderr.ifBlank { res.stdout }
                )
            }
            _diagnostics.value = DiagnosticsEngine.collect(getApplication())
            _busy.value = false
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
            _busy.value = false
        }
    }
}
