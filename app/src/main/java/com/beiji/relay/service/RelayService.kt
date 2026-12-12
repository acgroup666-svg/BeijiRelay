package com.beiji.relay.service

import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.net.ConnectivityManager
import android.net.Network
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.app.NotificationManager
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.beiji.relay.core.BatteryWatcher
import com.beiji.relay.core.DeviceStatus
import com.beiji.relay.core.Dispatcher
import com.beiji.relay.core.Notifs
import com.beiji.relay.core.fmtDuration
import com.beiji.relay.core.fmtFullTime
import com.beiji.relay.data.Prefs
import com.beiji.relay.feishu.Card
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull

/**
 * 常驻前台服务：
 *  - 实时监听电量（BATTERY_CHANGED 只能动态注册）
 *  - 电源接通/断开、关机事件
 *  - 网络断开/恢复
 *  - 让进程常驻，保证短信/来电广播能第一时间处理
 */
class RelayService : Service() {

    companion object {
        val running = MutableStateFlow(false)
        private const val K_NET_LOST = "net_lost_at"
    }

    private val handler = Handler(Looper.getMainLooper())
    private var lastLevel = -1
    private var lastPlugged = -1
    private var netCallbackRegistered = false

    private val powerCheck = Runnable { BatteryWatcher.checkPower(this) }

    private val receiver = object : BroadcastReceiver() {
        override fun onReceive(c: Context, i: Intent) {
            when (i.action) {
                Intent.ACTION_BATTERY_CHANGED -> {
                    BatteryWatcher.onChanged(this@RelayService, i)
                    val b = DeviceStatus.batteryFrom(i)
                    if (b.level != lastLevel || b.plugged != lastPlugged) {
                        if (lastPlugged != -1 && (b.plugged != 0) != (lastPlugged != 0)) schedulePowerCheck()
                        lastLevel = b.level
                        lastPlugged = b.plugged
                        refreshNotification()
                    }
                }
                Intent.ACTION_POWER_CONNECTED, Intent.ACTION_POWER_DISCONNECTED -> schedulePowerCheck()
                Intent.ACTION_SHUTDOWN, "android.intent.action.QUICKBOOT_POWEROFF" -> onShutdown()
            }
        }
    }

    private val netCallback = object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(network: Network) {
            val sp = Prefs.raw
            val lostAt = sp.getLong(K_NET_LOST, 0)
            if (lostAt <= 0) return
            sp.edit().putLong(K_NET_LOST, 0).apply()
            val off = System.currentTimeMillis() - lostAt
            if (off >= 60_000 && Prefs.netRecovery) {
                handler.postDelayed({
                    Dispatcher.send(
                        this@RelayService, "system",
                        Card("🌐 网络已恢复 · 离线 ${fmtDuration(off)}", "wathet")
                            .fields(
                                "断网时间" to fmtFullTime(lostAt),
                                "离线时长" to fmtDuration(off),
                                "当前网络" to DeviceStatus.network(this@RelayService),
                            )
                            .md("离线期间的消息会自动补发。")
                            .summary("网络恢复，离线 ${fmtDuration(off)}")
                    )
                }, 3000)
            }
        }

        override fun onLost(network: Network) {
            val sp = Prefs.raw
            if (sp.getLong(K_NET_LOST, 0) == 0L) sp.edit().putLong(K_NET_LOST, System.currentTimeMillis()).apply()
        }
    }

    override fun onCreate() {
        super.onCreate()
        val b = DeviceStatus.battery(this)
        ServiceCompat.startForeground(
            this, Notifs.ID_SERVICE, Notifs.service(this, b),
            if (Build.VERSION.SDK_INT >= 34) ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE else 0
        )
        running.value = true

        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_BATTERY_CHANGED)
            addAction(Intent.ACTION_POWER_CONNECTED)
            addAction(Intent.ACTION_POWER_DISCONNECTED)
            addAction(Intent.ACTION_SHUTDOWN)
            addAction("android.intent.action.QUICKBOOT_POWEROFF")
        }
        ContextCompat.registerReceiver(this, receiver, filter, ContextCompat.RECEIVER_EXPORTED)

        runCatching {
            getSystemService(ConnectivityManager::class.java).registerDefaultNetworkCallback(netCallback)
            netCallbackRegistered = true
        }
        // 初始化电源状态基准（首次不推送）
        handler.postDelayed(powerCheck, 1000)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        refreshNotification()
        return START_STICKY
    }

    override fun onDestroy() {
        running.value = false
        runCatching { unregisterReceiver(receiver) }
        if (netCallbackRegistered) {
            runCatching { getSystemService(ConnectivityManager::class.java).unregisterNetworkCallback(netCallback) }
        }
        handler.removeCallbacksAndMessages(null)
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun schedulePowerCheck() {
        handler.removeCallbacks(powerCheck)
        handler.postDelayed(powerCheck, 6000)
    }

    private fun refreshNotification() {
        runCatching {
            getSystemService(NotificationManager::class.java)
                .notify(Notifs.ID_SERVICE, Notifs.service(this, DeviceStatus.battery(this)))
        }
    }

    private fun onShutdown() {
        if (!Prefs.shutdownNotify) return
        val card = DeviceStatus.statusCard(this, "⏻ ${Prefs.deviceName} 正在关机")
        card.md("备用机正在关机或重启，期间将无法转发消息。")
        val t = Dispatcher.send(this, "system", card)
        // 关机前尽量等发送完成（最多 3 秒）
        runBlocking { withTimeoutOrNull(3000) { t.job.join() } }
    }
}
