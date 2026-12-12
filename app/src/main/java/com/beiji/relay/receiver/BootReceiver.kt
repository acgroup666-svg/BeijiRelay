package com.beiji.relay.receiver

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.beiji.relay.core.DeviceStatus
import com.beiji.relay.core.Dispatcher
import com.beiji.relay.core.KeepAlive
import com.beiji.relay.core.Workers
import com.beiji.relay.data.Prefs

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val ctx = context.applicationContext
        KeepAlive.startService(ctx)
        Workers.scheduleAll(ctx)
        when (intent.action) {
            Intent.ACTION_BOOT_COMPLETED,
            "android.intent.action.QUICKBOOT_POWERON",
            "com.htc.intent.action.QUICKBOOT_POWERON" -> {
                if (Prefs.bootNotify) {
                    val card = DeviceStatus.statusCard(ctx, "✅ ${Prefs.deviceName} 已开机")
                    Dispatcher.finishAfter(goAsync(), listOf(Dispatcher.send(ctx, "system", card).job))
                }
            }
        }
    }
}
