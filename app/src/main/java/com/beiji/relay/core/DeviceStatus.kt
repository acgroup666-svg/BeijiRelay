package com.beiji.relay.core

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.BatteryManager
import android.os.Build
import android.os.Environment
import android.os.StatFs
import android.os.SystemClock
import android.telephony.SubscriptionManager
import android.telephony.TelephonyManager
import androidx.core.content.ContextCompat
import com.beiji.relay.data.EventLog
import com.beiji.relay.data.Prefs
import com.beiji.relay.feishu.Card
import java.util.Locale

data class BatteryInfo(
    val level: Int,
    val plugged: Int,
    val status: Int,
    val temp: Float,
    val voltage: Int,
    val health: Int,
) {
    val charging get() = plugged != 0
    val isFull get() = status == BatteryManager.BATTERY_STATUS_FULL || level >= 100

    val plugName
        get() = when (plugged) {
            BatteryManager.BATTERY_PLUGGED_AC -> "充电器"
            BatteryManager.BATTERY_PLUGGED_USB -> "USB"
            BatteryManager.BATTERY_PLUGGED_WIRELESS -> "无线充电"
            8 -> "底座"
            else -> "未接电源"
        }

    val stateText
        get() = when {
            !charging -> "使用电池"
            status == BatteryManager.BATTERY_STATUS_FULL -> "已充满 · $plugName"
            else -> "充电中 · $plugName"
        }

    val healthText
        get() = when (health) {
            BatteryManager.BATTERY_HEALTH_GOOD -> "良好"
            BatteryManager.BATTERY_HEALTH_OVERHEAT -> "过热"
            BatteryManager.BATTERY_HEALTH_DEAD -> "损坏"
            BatteryManager.BATTERY_HEALTH_OVER_VOLTAGE -> "电压过高"
            BatteryManager.BATTERY_HEALTH_COLD -> "过冷"
            BatteryManager.BATTERY_HEALTH_UNSPECIFIED_FAILURE -> "故障"
            else -> "未知"
        }

    val icon get() = if (charging) "⚡" else if (level in 0..20) "🪫" else "🔋"
    val tempText get() = String.format(Locale.CHINA, "%.1f℃", temp)
    val voltageText get() = if (voltage > 0) String.format(Locale.CHINA, "%.2fV", voltage / 1000f) else null
}

object DeviceStatus {

    fun battery(ctx: Context): BatteryInfo = batteryFrom(
        ContextCompat.registerReceiver(
            ctx.applicationContext, null,
            IntentFilter(Intent.ACTION_BATTERY_CHANGED), ContextCompat.RECEIVER_NOT_EXPORTED
        )
    )

    fun batteryFrom(i: Intent?): BatteryInfo {
        if (i == null) return BatteryInfo(-1, 0, 0, 0f, 0, 0)
        val lvl = i.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
        val scale = i.getIntExtra(BatteryManager.EXTRA_SCALE, 100)
        return BatteryInfo(
            level = if (lvl >= 0 && scale > 0) lvl * 100 / scale else -1,
            plugged = i.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0),
            status = i.getIntExtra(BatteryManager.EXTRA_STATUS, 0),
            temp = i.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0) / 10f,
            voltage = i.getIntExtra(BatteryManager.EXTRA_VOLTAGE, 0),
            health = i.getIntExtra(BatteryManager.EXTRA_HEALTH, 0),
        )
    }

    fun network(ctx: Context): String {
        val cm = ctx.getSystemService(ConnectivityManager::class.java) ?: return "未知"
        val caps = cm.getNetworkCapabilities(cm.activeNetwork) ?: return "无网络"
        return when {
            caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "WiFi"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> mobileGen(ctx)?.let { "$it 数据" } ?: "移动数据"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> "以太网"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN) -> "VPN"
            else -> "其他网络"
        }
    }

    @Suppress("MissingPermission")
    private fun mobileGen(ctx: Context): String? {
        if (!ctx.has(Manifest.permission.READ_PHONE_STATE)) return null
        return runCatching {
            when (ctx.getSystemService(TelephonyManager::class.java).dataNetworkType) {
                TelephonyManager.NETWORK_TYPE_NR -> "5G"
                TelephonyManager.NETWORK_TYPE_LTE, TelephonyManager.NETWORK_TYPE_IWLAN -> "4G"
                TelephonyManager.NETWORK_TYPE_UMTS, TelephonyManager.NETWORK_TYPE_HSDPA,
                TelephonyManager.NETWORK_TYPE_HSUPA, TelephonyManager.NETWORK_TYPE_HSPA,
                TelephonyManager.NETWORK_TYPE_HSPAP, TelephonyManager.NETWORK_TYPE_TD_SCDMA,
                TelephonyManager.NETWORK_TYPE_EVDO_0, TelephonyManager.NETWORK_TYPE_EVDO_A -> "3G"
                TelephonyManager.NETWORK_TYPE_GPRS, TelephonyManager.NETWORK_TYPE_EDGE,
                TelephonyManager.NETWORK_TYPE_CDMA, TelephonyManager.NETWORK_TYPE_1xRTT -> "2G"
                else -> null
            }
        }.getOrNull()
    }

    /** 根据订阅 ID 得到 "卡1 · 中国移动" */
    @Suppress("MissingPermission")
    fun simLabel(ctx: Context, subId: Int): String? {
        if (subId < 0 || !ctx.has(Manifest.permission.READ_PHONE_STATE)) return null
        return runCatching {
            val info = ctx.getSystemService(SubscriptionManager::class.java).getActiveSubscriptionInfo(subId)
                ?: return null
            "卡${info.simSlotIndex + 1} · ${info.carrierName ?: info.displayName}"
        }.getOrNull()
    }

    @Suppress("MissingPermission")
    fun simList(ctx: Context): String? {
        if (!ctx.has(Manifest.permission.READ_PHONE_STATE)) return null
        return runCatching {
            ctx.getSystemService(SubscriptionManager::class.java).activeSubscriptionInfoList
                ?.sortedBy { it.simSlotIndex }
                ?.joinToString("\n") { "卡${it.simSlotIndex + 1} · ${it.carrierName ?: it.displayName}" }
        }.getOrNull()?.ifBlank { null } ?: "无 SIM 卡"
    }

    fun storage(): String = runCatching {
        val st = StatFs(Environment.getDataDirectory().path)
        val gb = 1024.0 * 1024 * 1024
        String.format(Locale.CHINA, "剩余 %.1fG / 共 %.0fG", st.availableBytes / gb, st.totalBytes / gb)
    }.getOrDefault("未知")

    /** 每条消息底部的状态行：实时电量 + 网络 + 设备名 + 时间 */
    fun footer(ctx: Context): String {
        val b = battery(ctx)
        return "${b.icon} ${b.level}%${if (b.charging) " 充电中" else ""} · ${network(ctx)} · " +
            "${Prefs.deviceName} · ${fmtTime(System.currentTimeMillis())}"
    }

    fun statusCard(ctx: Context, title: String = "📊 ${Prefs.deviceName} 状态报告"): Card {
        val b = battery(ctx)
        return Card(title, "indigo")
            .fields(
                "电量" to "${b.icon} ${b.level}%",
                "状态" to b.stateText,
                "电池温度" to b.tempText,
                "电池健康" to b.healthText,
                "电压" to b.voltageText,
                "续航预估" to BatteryWatcher.estimate(b),
                "网络" to network(ctx),
                "SIM 卡" to simList(ctx),
                "存储" to storage(),
                "已开机" to fmtDuration(SystemClock.elapsedRealtime()),
                "设备" to "${Build.MANUFACTURER} ${Build.MODEL} · Android ${Build.VERSION.RELEASE}",
                "今日转发" to "${EventLog.todayCount()} 条",
            )
            .summary("电量 ${b.level}% · ${b.stateText} · ${network(ctx)}")
    }
}
