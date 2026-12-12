package com.beiji.relay

import android.app.Application
import com.beiji.relay.core.KeepAlive
import com.beiji.relay.core.Notifs
import com.beiji.relay.core.Workers
import com.beiji.relay.data.EventLog
import com.beiji.relay.data.Prefs

class App : Application() {
    override fun onCreate() {
        super.onCreate()
        Prefs.init(this)
        EventLog.init(this)
        Notifs.createChannels(this)
        Workers.scheduleAll(this)
        KeepAlive.startService(this)
    }
}
