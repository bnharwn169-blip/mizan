package com.yazan.core.receiver

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.yazan.core.config.YazanConfig
import com.yazan.core.state.YazanStateBus

/**
 * Restores Yazan's borderless floating robot visibility & wake state automatically after reboot.
 */
class YazanBootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED &&
            intent.action != "android.intent.action.QUICKBOOT_POWERON"
        ) {
            return
        }
        val settings = YazanConfig(context).load()
        YazanStateBus.setBubbleVisible(settings.bubbleDefaultVisible)
        YazanStateBus.setWakeWordListening(true)
        YazanStateBus.emitToast("يزن جاهز بعد إعادة التشغيل")
    }
}
