package com.beiji.relay.core

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import com.beiji.relay.R
import com.beiji.relay.data.EventLog
import com.beiji.relay.data.Prefs
import com.beiji.relay.ui.MainActivity

object Notifs {
    const val CH_SERVICE = "service"
    const val ID_SERVICE = 1001

    fun createChannels(ctx: Context) {
        val nm = ctx.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(
            NotificationChannel(CH_SERVICE, "后台守护", NotificationManager.IMPORTANCE_LOW).apply {
                description = "保持备机信使在后台运行，请勿关闭"
                setShowBadge(false)
            }
        )
    }

    fun service(ctx: Context, b: BatteryInfo): Notification {
        val pi = PendingIntent.getActivity(
            ctx, 0, Intent(ctx, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val state = if (Prefs.webhook.isBlank()) "未配置飞书机器人" else "今日已转发 ${EventLog.todayCount()} 条"
        return NotificationCompat.Builder(ctx, CH_SERVICE)
            .setSmallIcon(R.drawable.ic_notify)
            .setContentTitle("备机信使守护中")
            .setContentText("${b.icon} ${b.level}% · ${b.stateText} · $state")
            .setContentIntent(pi)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setShowWhen(false)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .build()
    }
}
