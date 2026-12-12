package com.beiji.relay.receiver

import android.Manifest
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.provider.CallLog
import android.telephony.TelephonyManager
import com.beiji.relay.core.ContactResolver
import com.beiji.relay.core.DeviceStatus
import com.beiji.relay.core.Dispatcher
import com.beiji.relay.core.fmtDuration
import com.beiji.relay.core.fmtFullTime
import com.beiji.relay.core.has
import com.beiji.relay.data.Prefs
import com.beiji.relay.feishu.Card
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * 来电转发。状态机：RINGING → (OFFHOOK = 已接) → IDLE。
 *  - 响铃时立即推送"来电中"
 *  - 挂断后读取通话记录，推送 未接 / 已接(时长) / 拒接 / 拦截
 * 状态存 SharedPreferences，因为每次广播都是新的 Receiver 实例。
 */
class CallReceiver : BroadcastReceiver() {

    companion object {
        private const val K_STATE = "call_state"
        private const val K_RING_AT = "call_ring_at"
        private const val K_NUMBER = "call_number"
        private const val K_ALERTED = "call_alerted"
        private const val K_SUB = "call_sub"
        private const val S_IDLE = "idle"
        private const val S_RINGING = "ringing"
        private const val S_ANSWERED = "answered"
        private const val S_OUTGOING = "outgoing"
    }

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != TelephonyManager.ACTION_PHONE_STATE_CHANGED) return
        if (!Prefs.callEnabled) return
        val ctx = context.applicationContext
        val state = intent.getStringExtra(TelephonyManager.EXTRA_STATE) ?: return
        @Suppress("DEPRECATION")
        val number = intent.getStringExtra(TelephonyManager.EXTRA_INCOMING_NUMBER)
        val sp = Prefs.raw
        val last = sp.getString(K_STATE, S_IDLE)

        when (state) {
            TelephonyManager.EXTRA_STATE_RINGING -> {
                if (last != S_RINGING) {
                    val sub = intent.getIntExtra(
                        "android.telephony.extra.SUBSCRIPTION_INDEX",
                        intent.getIntExtra("subscription", -1)
                    )
                    sp.edit().putString(K_STATE, S_RINGING).putLong(K_RING_AT, System.currentTimeMillis())
                        .putBoolean(K_ALERTED, false).putString(K_NUMBER, number).putInt(K_SUB, sub).commit()
                }
                if (!number.isNullOrBlank()) sp.edit().putString(K_NUMBER, number).commit()

                // Android 9+ 会广播两次：第一次不带号码，有通话记录权限时第二次带号码
                val canGetNumber = ctx.has(Manifest.permission.READ_CALL_LOG)
                if (Prefs.callRingingAlert && !sp.getBoolean(K_ALERTED, false) &&
                    (!number.isNullOrBlank() || !canGetNumber)
                ) {
                    sp.edit().putBoolean(K_ALERTED, true).commit()
                    val t = Dispatcher.send(ctx, "call", ringingCard(ctx, number, sp.getInt(K_SUB, -1)))
                    Dispatcher.finishAfter(goAsync(), listOf(t.job))
                }
            }

            TelephonyManager.EXTRA_STATE_OFFHOOK -> {
                sp.edit().putString(K_STATE, if (last == S_RINGING) S_ANSWERED else if (last == S_ANSWERED) S_ANSWERED else S_OUTGOING).commit()
            }

            TelephonyManager.EXTRA_STATE_IDLE -> {
                if (last != S_RINGING && last != S_ANSWERED) {
                    if (last != S_IDLE) sp.edit().putString(K_STATE, S_IDLE).commit()
                    return
                }
                val ringAt = sp.getLong(K_RING_AT, System.currentTimeMillis())
                val savedNumber = sp.getString(K_NUMBER, null) ?: number
                val sub = sp.getInt(K_SUB, -1)
                val answered = last == S_ANSWERED
                val endAt = System.currentTimeMillis()
                sp.edit().putString(K_STATE, S_IDLE).commit()

                val pending = goAsync()
                Dispatcher.scope.launch {
                    try {
                        delay(2500) // 等系统写入通话记录
                        val card = resultCard(ctx, ringAt, endAt, savedNumber, sub, answered)
                        if (card != null) Dispatcher.send(ctx, "call", card).job.join()
                    } finally {
                        runCatching { pending.finish() }
                    }
                }
            }
        }
    }

    private fun ringingCard(ctx: Context, number: String?, sub: Int): Card {
        val name = ContactResolver.name(ctx, number)
        val who = name ?: number?.ifBlank { null } ?: "未知号码"
        return Card("📲 来电中 · $who", "turquoise")
            .fields(
                "号码" to (number?.ifBlank { null } ?: "未知 / 隐藏号码"),
                "联系人" to name,
                "接听卡" to DeviceStatus.simLabel(ctx, sub),
                "时间" to fmtFullTime(System.currentTimeMillis()),
            )
            .summary("$who 来电")
    }

    private data class LogEntry(val number: String?, val type: Int, val duration: Long, val account: String?, val cachedName: String?)

    @Suppress("MissingPermission")
    private fun queryLog(ctx: Context, since: Long): LogEntry? {
        if (!ctx.has(Manifest.permission.READ_CALL_LOG)) return null
        return runCatching {
            ctx.contentResolver.query(
                CallLog.Calls.CONTENT_URI,
                arrayOf(
                    CallLog.Calls.NUMBER, CallLog.Calls.TYPE, CallLog.Calls.DURATION,
                    CallLog.Calls.PHONE_ACCOUNT_ID, CallLog.Calls.CACHED_NAME,
                ),
                "${CallLog.Calls.DATE} >= ?", arrayOf((since - 15_000).toString()),
                "${CallLog.Calls.DATE} DESC"
            )?.use { c ->
                if (!c.moveToFirst()) null else LogEntry(
                    c.getString(0), c.getInt(1), c.getLong(2), c.getString(3), c.getString(4)
                )
            }
        }.getOrNull()
    }

    private fun resultCard(ctx: Context, ringAt: Long, endAt: Long, number: String?, sub: Int, answered: Boolean): Card? {
        val log = queryLog(ctx, ringAt)
        val num = log?.number?.ifBlank { null } ?: number?.ifBlank { null }
        val name = ContactResolver.name(ctx, num) ?: log?.cachedName?.ifBlank { null }
        val who = name ?: num ?: "未知号码"
        val type = log?.type ?: if (answered) CallLog.Calls.INCOMING_TYPE else CallLog.Calls.MISSED_TYPE
        val simSub = log?.account?.toIntOrNull() ?: sub
        val sim = DeviceStatus.simLabel(ctx, simSub) ?: DeviceStatus.simLabel(ctx, sub)

        val base = arrayOf(
            "号码" to (num ?: "未知 / 隐藏号码"),
            "联系人" to name,
            "接听卡" to sim,
            "来电时间" to fmtFullTime(ringAt),
        )

        return when (type) {
            CallLog.Calls.INCOMING_TYPE -> {
                if (Prefs.callMissedOnly) return null
                val dur = (log?.duration ?: 0L) * 1000
                Card("📞 已接来电 · $who", "green")
                    .fields(*base, "通话时长" to if (dur > 0) fmtDuration(dur) else "—")
                    .summary("与 $who 通话 ${fmtDuration(dur)}")
            }
            CallLog.Calls.REJECTED_TYPE -> Card("🚫 已拒接 · $who", "orange")
                .fields(*base, "响铃时长" to fmtDuration(endAt - ringAt))
                .summary("拒接 $who")
            CallLog.Calls.BLOCKED_TYPE -> Card("⛔ 已拦截来电 · $who", "grey")
                .fields(*base)
                .summary("拦截 $who")
            else -> Card("📵 未接来电 · $who", "red")
                .fields(*base, "响铃时长" to fmtDuration(endAt - ringAt))
                .summary("未接来电 $who")
        }
    }
}
