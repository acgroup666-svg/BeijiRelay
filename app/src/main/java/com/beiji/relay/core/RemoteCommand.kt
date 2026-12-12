package com.beiji.relay.core

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.os.Handler
import android.os.Looper
import com.beiji.relay.data.Prefs
import com.beiji.relay.feishu.Card

/**
 * 远程指令：用 iPhone 给备用机发一条短信即可控制（仅限白名单号码）。
 *   状态 / 电量 / status  → 立即推送完整状态报告到飞书
 *   响铃 / 找手机 / ring  → 以最大音量响铃 60 秒（静音模式下也会响）
 *   帮助 / help           → 推送指令列表
 */
object RemoteCommand {

    fun tryHandle(ctx: Context, sender: String, body: String): Card? {
        if (!Prefs.remoteEnabled) return null
        val s = digitsOf(sender).takeLast(11)
        if (s.length < 5) return null
        val trusted = Prefs.remoteNumbers.split(',', '，', ' ', '\n', ';', '；')
            .map { digitsOf(it).takeLast(11) }
            .filter { it.length >= 5 }
        if (trusted.none { it == s }) return null

        return when (body.trim().removePrefix("#").lowercase()) {
            "状态", "电量", "status", "battery" -> DeviceStatus.statusCard(ctx, "📊 远程查询 · ${Prefs.deviceName} 状态")
            "响铃", "找手机", "ring", "find" -> {
                Ringer.ring(ctx, 60_000)
                Card("🔔 远程指令：响铃", "violet")
                    .md("备用机正在以**最大音量**响铃 60 秒。")
                    .summary("远程响铃")
            }
            "帮助", "help", "?" -> Card("📖 远程指令帮助", "indigo")
                .md(
                    "用白名单手机号给备用机发送以下短信：\n" +
                        "• **状态** / 电量 — 推送完整状态报告\n" +
                        "• **响铃** / 找手机 — 最大音量响铃 60 秒\n" +
                        "• **帮助** — 显示本说明"
                )
                .summary("远程指令帮助")
            else -> null
        }
    }
}

object Ringer {
    private var player: MediaPlayer? = null
    private val handler = Handler(Looper.getMainLooper())

    fun ring(ctx: Context, durationMs: Long) {
        handler.post {
            stop()
            val am = ctx.getSystemService(AudioManager::class.java)
            val oldVol = am.getStreamVolume(AudioManager.STREAM_ALARM)
            runCatching { am.setStreamVolume(AudioManager.STREAM_ALARM, am.getStreamMaxVolume(AudioManager.STREAM_ALARM), 0) }
            val uri = RingtoneManager.getActualDefaultRingtoneUri(ctx, RingtoneManager.TYPE_ALARM)
                ?: RingtoneManager.getActualDefaultRingtoneUri(ctx, RingtoneManager.TYPE_RINGTONE)
                ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
            player = runCatching {
                MediaPlayer().apply {
                    setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_ALARM)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                            .build()
                    )
                    setDataSource(ctx.applicationContext, uri)
                    isLooping = true
                    prepare()
                    start()
                }
            }.getOrNull()
            handler.postDelayed({
                stop()
                runCatching { am.setStreamVolume(AudioManager.STREAM_ALARM, oldVol, 0) }
            }, durationMs)
        }
    }

    private fun stop() {
        player?.runCatching { stop(); release() }
        player = null
    }
}
