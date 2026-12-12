package com.beiji.relay.service

import android.app.Notification
import android.content.ComponentName
import android.content.pm.PackageManager
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import com.beiji.relay.core.Dispatcher
import com.beiji.relay.core.fmtFullTime
import com.beiji.relay.data.Prefs
import com.beiji.relay.feishu.Card

/** 应用通知转发（微信、QQ、银行 App 等，需在设置里勾选应用）。同时也是一个额外的保活手段。 */
class NotifyListener : NotificationListenerService() {

    private val recent = LinkedHashMap<String, Long>()

    override fun onNotificationPosted(sbn: StatusBarNotification) {
        if (!Prefs.notifEnabled) return
        val pkg = sbn.packageName
        if (pkg == packageName || pkg !in Prefs.notifApps) return
        val n = sbn.notification ?: return
        if (n.flags and Notification.FLAG_ONGOING_EVENT != 0) return
        if (n.flags and Notification.FLAG_GROUP_SUMMARY != 0) return

        val ex = n.extras
        val title = ex.getCharSequence(Notification.EXTRA_TITLE)?.toString()?.trim().orEmpty()
        val text = (ex.getCharSequence(Notification.EXTRA_BIG_TEXT) ?: ex.getCharSequence(Notification.EXTRA_TEXT))
            ?.toString()?.trim().orEmpty()
        if (title.isEmpty() && text.isEmpty()) return

        // 去重：同一内容 30 秒内只转发一次（很多应用会重复刷新通知）
        val key = "$pkg|$title|$text"
        val now = System.currentTimeMillis()
        synchronized(recent) {
            recent.entries.removeAll { now - it.value > 30_000 }
            if (recent.containsKey(key)) return
            recent[key] = now
        }

        val appName = runCatching {
            packageManager.getApplicationLabel(packageManager.getApplicationInfo(pkg, 0)).toString()
        }.getOrElse { if (it is PackageManager.NameNotFoundException) pkg else pkg }

        val card = Card("🔔 $appName${if (title.isNotEmpty()) " · $title" else ""}", "wathet")
            .fields("应用" to appName, "时间" to fmtFullTime(sbn.postTime))
            .text(text.ifEmpty { title })
            .summary(text.ifEmpty { title })
        Dispatcher.send(this, "notify", card)
    }

    override fun onListenerDisconnected() {
        super.onListenerDisconnected()
        runCatching { requestRebind(ComponentName(this, NotifyListener::class.java)) }
    }
}
