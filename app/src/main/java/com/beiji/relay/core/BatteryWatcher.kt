package com.beiji.relay.core

import android.content.Context
import android.content.Intent
import com.beiji.relay.data.Prefs
import com.beiji.relay.feishu.Card
import java.util.Locale
import kotlin.math.min

/**
 * 电量监控：
 *  - 低电量分三级告警（低电量阈值 / 严重阈值 / 5% 即将关机），每级只提醒一次，充电后复位
 *  - 接通/断开电源（6 秒防抖，避免接触不良刷屏）
 *  - 充满提醒、电池过热提醒
 *  - 根据放电速度估算剩余续航
 */
object BatteryWatcher {
    private const val K_STAGE = "batt_stage"
    private const val K_FULL = "batt_full"
    private const val K_TEMP = "batt_temp_alerted"
    private const val K_POWER = "power_last"
    private const val K_REF_T = "batt_ref_t"
    private const val K_REF_L = "batt_ref_l"

    fun onChanged(ctx: Context, intent: Intent) {
        val b = DeviceStatus.batteryFrom(intent)
        if (b.level < 0) return
        val sp = Prefs.raw
        val e = sp.edit()
        val now = System.currentTimeMillis()

        // 放电速度参考点
        if (b.charging) {
            if (sp.getLong(K_REF_T, 0) != 0L) e.putLong(K_REF_T, 0)
        } else if (sp.getLong(K_REF_T, 0) == 0L || b.level > sp.getInt(K_REF_L, 0)) {
            e.putLong(K_REF_T, now).putInt(K_REF_L, b.level)
        }

        if (Prefs.batteryEnabled) {
            val stage = sp.getInt(K_STAGE, 0)
            if (b.charging) {
                if (stage != 0) e.putInt(K_STAGE, 0)
                if (b.isFull && !sp.getBoolean(K_FULL, false)) {
                    e.putBoolean(K_FULL, true)
                    if (Prefs.fullCharge) {
                        Dispatcher.send(
                            ctx, "battery",
                            Card("✅ 已充满 · ${b.level}%", "green")
                                .fields("当前电量" to "${b.level}%", "电源" to b.plugName, "电池温度" to b.tempText)
                                .md("备用机已充满，可以拔掉电源啦。")
                                .summary("电池已充满")
                        )
                    }
                }
            } else {
                if (sp.getBoolean(K_FULL, false)) e.putBoolean(K_FULL, false)
                val low = Prefs.batteryLow
                val crit = min(Prefs.batteryCritical, low)
                val target = when {
                    b.level <= 5 -> 3
                    b.level <= crit -> 2
                    b.level <= low -> 1
                    else -> 0
                }
                if (target > stage) {
                    e.putInt(K_STAGE, target)
                    Dispatcher.send(ctx, "battery", lowCard(target, b))
                } else if (stage != 0 && b.level > low + 2) {
                    e.putInt(K_STAGE, 0)
                }
            }

            // 温度
            val tempAlerted = sp.getBoolean(K_TEMP, false)
            if (b.temp >= 45f && !tempAlerted) {
                e.putBoolean(K_TEMP, true)
                if (Prefs.tempAlert) {
                    Dispatcher.send(
                        ctx, "battery",
                        Card("🌡️ 电池温度过高 · ${b.tempText}", "red")
                            .fields("电池温度" to b.tempText, "当前电量" to "${b.level}%", "状态" to b.stateText)
                            .md("电池温度已超过 45℃，建议拔掉电源、移到通风处。")
                            .summary("电池温度 ${b.tempText}")
                    )
                }
            } else if (tempAlerted && b.temp < 40f) {
                e.putBoolean(K_TEMP, false)
            }
        }
        e.apply()
    }

    private fun lowCard(stage: Int, b: BatteryInfo): Card {
        val (title, color, tip) = when (stage) {
            1 -> Triple("🪫 电量低 · ${b.level}%", "orange", "备用机电量已低于 ${Prefs.batteryLow}%，请找时间充电。")
            2 -> Triple("🚨 电量严重不足 · ${b.level}%", "red", "备用机电量已低于 ${Prefs.batteryCritical}%，请尽快充电，否则将无法继续转发短信和来电！")
            else -> Triple("🆘 即将关机 · ${b.level}%", "carmine", "备用机电量即将耗尽，关机后将收不到任何转发！")
        }
        val card = Card(title, color)
            .fields(
                "当前电量" to "${b.level}%",
                "续航预估" to estimate(b),
                "电池温度" to b.tempText,
                "电压" to b.voltageText,
            )
            .md(tip)
            .summary(tip)
        if (stage >= 2 && Prefs.atAllCritical) card.md("<at id=all></at>")
        return card
    }

    /** 电源接通/断开：由 RelayService 在电源广播后延迟 6 秒调用（防抖） */
    fun checkPower(ctx: Context) {
        val b = DeviceStatus.battery(ctx)
        if (b.level < 0) return
        val sp = Prefs.raw
        val last = sp.getInt(K_POWER, -1)
        val cur = if (b.charging) 1 else 0
        if (last == cur) return
        sp.edit().putInt(K_POWER, cur).apply()
        if (last == -1 || !Prefs.batteryEnabled || !Prefs.chargeEvents) return

        val card = if (cur == 1) {
            Card("🔌 开始充电 · ${b.level}%", "green")
                .fields("电源" to b.plugName, "当前电量" to "${b.level}%", "电池温度" to b.tempText)
                .summary("已接通电源（${b.plugName}）")
        } else {
            Card("⚠️ 电源已断开 · ${b.level}%", "orange")
                .fields("当前电量" to "${b.level}%", "电池温度" to b.tempText)
                .md("备用机已切换为电池供电，如非本人操作请留意。")
                .summary("电源已断开")
        }
        Dispatcher.send(ctx, "battery", card)
    }

    /** 根据断电以来的掉电速度估算剩余续航 */
    fun estimate(b: BatteryInfo): String? {
        if (b.charging) return null
        val sp = Prefs.raw
        val refT = sp.getLong(K_REF_T, 0)
        val refL = sp.getInt(K_REF_L, 0)
        if (refT == 0L) return null
        val drop = refL - b.level
        val hours = (System.currentTimeMillis() - refT) / 3_600_000.0
        if (drop < 2 || hours < 0.25) return null
        val rate = drop / hours
        val remain = b.level / rate
        return String.format(Locale.CHINA, "约 %s（%.1f%%/小时）", fmtDuration((remain * 3_600_000).toLong()), rate)
    }
}
