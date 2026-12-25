package com.mizan.care.core

import android.content.pm.PackageManager
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import rikka.shizuku.Shizuku

enum class PrivilegeMode {
    SHIZUKU_READY,
    SHIZUKU_NEEDS_PERMISSION,
    SHIZUKU_NOT_RUNNING,
    STANDARD_ONLY
}

object PrivilegeManager {
    const val REQUEST_CODE_SHIZUKU = 4102

    private val _mode = MutableStateFlow(PrivilegeMode.STANDARD_ONLY)
    val mode: StateFlow<PrivilegeMode> = _mode.asStateFlow()

    private val binderReceivedListener = Shizuku.OnBinderReceivedListener {
        refresh()
    }
    private val binderDeadListener = Shizuku.OnBinderDeadListener {
        ShellExecutor.resetBinding()
        _mode.value = PrivilegeMode.SHIZUKU_NOT_RUNNING
    }
    private val permissionListener =
        Shizuku.OnRequestPermissionResultListener { requestCode, grantResult ->
            if (requestCode == REQUEST_CODE_SHIZUKU) {
                _mode.value = if (grantResult == PackageManager.PERMISSION_GRANTED) {
                    PrivilegeMode.SHIZUKU_READY
                } else {
                    PrivilegeMode.SHIZUKU_NEEDS_PERMISSION
                }
            }
        }

    fun init() {
        try {
            Shizuku.addBinderReceivedListenerSticky(binderReceivedListener)
            Shizuku.addBinderDeadListener(binderDeadListener)
            Shizuku.addRequestPermissionResultListener(permissionListener)
            refresh()
        } catch (_: Throwable) {
            _mode.value = PrivilegeMode.STANDARD_ONLY
        }
    }

    fun refresh() {
        _mode.value = try {
            if (!Shizuku.pingBinder()) {
                PrivilegeMode.SHIZUKU_NOT_RUNNING
            } else if (Shizuku.isPreV11()) {
                PrivilegeMode.STANDARD_ONLY
            } else if (Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED) {
                PrivilegeMode.SHIZUKU_READY
            } else {
                PrivilegeMode.SHIZUKU_NEEDS_PERMISSION
            }
        } catch (_: Throwable) {
            PrivilegeMode.SHIZUKU_NOT_RUNNING
        }
    }

    fun requestPermission() {
        try {
            if (Shizuku.pingBinder() && !Shizuku.isPreV11()) {
                if (Shizuku.checkSelfPermission() != PackageManager.PERMISSION_GRANTED) {
                    Shizuku.requestPermission(REQUEST_CODE_SHIZUKU)
                } else {
                    _mode.value = PrivilegeMode.SHIZUKU_READY
                }
            }
        } catch (_: Throwable) {
            refresh()
        }
    }

    fun isShellAvailable(): Boolean = _mode.value == PrivilegeMode.SHIZUKU_READY
}
