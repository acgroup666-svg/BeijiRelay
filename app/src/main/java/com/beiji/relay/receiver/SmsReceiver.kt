package com.beiji.relay.receiver

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.provider.Telephony
import com.beiji.relay.core.CodeExtractor
import com.beiji.relay.core.ContactResolver
import com.beiji.relay.core.DeviceStatus
import com.beiji.relay.core.Dispatcher
import com.beiji.relay.core.RemoteCommand
import com.beiji.relay.core.fmtFullTime
import com.beiji.relay.data.Prefs
import com.beiji.relay.feishu.Card

/** 短信转发：合并长短信、识别验证码、标注接收卡槽、支持远程指令 */
class SmsReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Telephony.Sms.Intents.SMS_RECEIVED_ACTION) return
        val ctx = context.applicationContext
        val msgs = runCatching { Telephony.Sms.Intents.getMessagesFromIntent(intent) }.getOrNull()
        if (msgs.isNullOrEmpty()) return

        val subId = intent.getIntExtra(
            "android.telephony.extra.SUBSCRIPTION_INDEX",
            intent.getIntExtra("subscription", -1)
        )
        val sim = DeviceStatus.simLabel(ctx, subId)

        val jobs = msgs.filterNotNull()
            .groupBy { it.displayOriginatingAddress ?: it.originatingAddress ?: "未知号码" }
            .mapNotNull { (sender, parts) ->
                val body = parts.joinToString("") { it.displayMessageBody ?: it.messageBody ?: "" }
                val time = parts.first().timestampMillis.takeIf { it > 0 } ?: System.currentTimeMillis()

                val remote = RemoteCommand.tryHandle(ctx, sender, body)
                when {
                    remote != null -> Dispatcher.send(ctx, "system", remote).job
                    Prefs.smsEnabled -> Dispatcher.send(ctx, "sms", buildCard(ctx, sender, body, time, sim)).job
                    else -> null
                }
            }

        if (jobs.isNotEmpty()) Dispatcher.finishAfter(goAsync(), jobs)
    }

    private fun buildCard(ctx: Context, sender: String, body: String, time: Long, sim: String?): Card {
        val name = ContactResolver.name(ctx, sender)
        val who = name ?: sender
        val code = if (Prefs.smsCodeHighlight) CodeExtractor.extract(body) else null

        val card = if (code != null) {
            Card("🔑 验证码 $code · $who", "purple")
        } else {
            Card("💬 短信 · $who", "blue")
        }
        card.fields(
            "发件人" to (if (name != null) "$name\n$sender" else sender),
            "接收卡" to sim,
            "时间" to fmtFullTime(time),
        )
        if (code != null) card.md("**验证码：$code**")
        card.text(body)
        card.summary(body)
        return card
    }
}
