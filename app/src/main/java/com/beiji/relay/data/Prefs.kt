package com.beiji.relay.data

import android.content.Context
import android.content.SharedPreferences
import kotlin.properties.ReadWriteProperty
import kotlin.reflect.KProperty

/** 所有用户设置 + 少量内部状态，基于 SharedPreferences。 */
object Prefs {
    private lateinit var sp: SharedPreferences

    fun init(ctx: Context) {
        if (!::sp.isInitialized) {
            sp = ctx.applicationContext.getSharedPreferences("beiji_settings", Context.MODE_PRIVATE)
        }
    }

    val raw: SharedPreferences get() = sp

    // ---------- 飞书 ----------
    var webhook by str("webhook", "")
    var secret by str("secret", "")
    var deviceName by str("device_name", "备用机")
    var enabled by bool("enabled", true)

    // ---------- 短信 ----------
    var smsEnabled by bool("sms_enabled", true)
    var smsCodeHighlight by bool("sms_code", true)

    // ---------- 电话 ----------
    var callEnabled by bool("call_enabled", true)
    var callRingingAlert by bool("call_ringing", true)
    var callMissedOnly by bool("call_missed_only", false)
    var contactName by bool("contact_name", true)

    // ---------- 电量 ----------
    var batteryEnabled by bool("battery_enabled", true)
    var batteryLow by int("battery_low", 20)
    var batteryCritical by int("battery_critical", 10)
    var chargeEvents by bool("charge_events", true)
    var fullCharge by bool("full_charge", true)
    var tempAlert by bool("temp_alert", true)
    var atAllCritical by bool("at_all_critical", false)

    // ---------- 状态报告 ----------
    var heartbeatHours by int("heartbeat_hours", 6)

    // ---------- 应用通知 ----------
    var notifEnabled by bool("notif_enabled", false)
    var notifApps by strSet("notif_apps")

    // ---------- 系统事件 ----------
    var bootNotify by bool("boot_notify", true)
    var shutdownNotify by bool("shutdown_notify", true)
    var netRecovery by bool("net_recovery", true)

    // ---------- 远程指令 ----------
    var remoteEnabled by bool("remote_enabled", false)
    var remoteNumbers by str("remote_numbers", "")

    // ---------- delegates ----------
    private fun bool(key: String, def: Boolean) = object : ReadWriteProperty<Any?, Boolean> {
        override fun getValue(thisRef: Any?, property: KProperty<*>) = sp.getBoolean(key, def)
        override fun setValue(thisRef: Any?, property: KProperty<*>, value: Boolean) =
            sp.edit().putBoolean(key, value).apply()
    }

    private fun int(key: String, def: Int) = object : ReadWriteProperty<Any?, Int> {
        override fun getValue(thisRef: Any?, property: KProperty<*>) = sp.getInt(key, def)
        override fun setValue(thisRef: Any?, property: KProperty<*>, value: Int) =
            sp.edit().putInt(key, value).apply()
    }

    private fun str(key: String, def: String) = object : ReadWriteProperty<Any?, String> {
        override fun getValue(thisRef: Any?, property: KProperty<*>) = sp.getString(key, def) ?: def
        override fun setValue(thisRef: Any?, property: KProperty<*>, value: String) =
            sp.edit().putString(key, value).apply()
    }

    private fun strSet(key: String) = object : ReadWriteProperty<Any?, Set<String>> {
        override fun getValue(thisRef: Any?, property: KProperty<*>): Set<String> =
            sp.getStringSet(key, emptySet())?.toSet() ?: emptySet()

        override fun setValue(thisRef: Any?, property: KProperty<*>, value: Set<String>) =
            sp.edit().putStringSet(key, HashSet(value)).apply()
    }
}
