package com.mizan.care

import android.app.Application
import com.mizan.care.core.PrivilegeManager
import com.mizan.care.core.RollbackStore

class MizanApp : Application() {
    lateinit var rollbackStore: RollbackStore
        private set

    override fun onCreate() {
        super.onCreate()
        rollbackStore = RollbackStore(this)
        PrivilegeManager.init()
    }
}
