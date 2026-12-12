package com.beiji.relay.ui

import android.Manifest
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Info
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.beiji.relay.core.BatteryInfo
import com.beiji.relay.core.DeviceStatus
import com.beiji.relay.core.KeepAlive
import com.beiji.relay.core.has
import com.beiji.relay.data.EventLog
import com.beiji.relay.data.Prefs
import com.beiji.relay.feishu.Card
import com.beiji.relay.service.RelayService

private data class PermRow(
    val title: String,
    val desc: String,
    val granted: Boolean?, // null = 无法检测
    val optional: Boolean = false,
    val action: () -> Unit,
)

@Composable
private fun rememberBattery(): BatteryInfo {
    val ctx = LocalContext.current
    var info by remember { mutableStateOf(DeviceStatus.battery(ctx)) }
    DisposableEffect(Unit) {
        val r = object : BroadcastReceiver() {
            override fun onReceive(c: Context, i: Intent) {
                info = DeviceStatus.batteryFrom(i)
            }
        }
        ContextCompat.registerReceiver(ctx, r, IntentFilter(Intent.ACTION_BATTERY_CHANGED), ContextCompat.RECEIVER_EXPORTED)
        onDispose { runCatching { ctx.unregisterReceiver(r) } }
    }
    return info
}

@Composable
fun HomeScreen(onGoSettings: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val battery = rememberBattery()
    val running by RelayService.running.collectAsState()
    val events by EventLog.flow.collectAsState()
    var tick by remember { mutableIntStateOf(0) }
    LifecycleResumeEffect(Unit) {
        tick++
        onPauseOrDispose { }
    }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { tick++ }

    val configured = remember(tick) { Prefs.webhook.isNotBlank() }
    val today = remember(events) { EventLog.todayCount() }
    val failed = remember(events) { events.count { it.status == EventLog.FAILED || it.status == EventLog.RETRY } }

    val runtimePerms = buildList {
        add(Manifest.permission.RECEIVE_SMS)
        add(Manifest.permission.READ_PHONE_STATE)
        add(Manifest.permission.READ_CALL_LOG)
        add(Manifest.permission.READ_CONTACTS)
        if (Build.VERSION.SDK_INT >= 33) add(Manifest.permission.POST_NOTIFICATIONS)
    }

    val perms = remember(tick) {
        buildList {
            add(PermRow("接收短信", "转发短信必需", ctx.has(Manifest.permission.RECEIVE_SMS)) {
                launcher.launch(arrayOf(Manifest.permission.RECEIVE_SMS))
            })
            add(PermRow(
                "电话与通话记录", "转发来电、识别号码、区分双卡必需",
                ctx.has(Manifest.permission.READ_PHONE_STATE) && ctx.has(Manifest.permission.READ_CALL_LOG)
            ) {
                launcher.launch(arrayOf(Manifest.permission.READ_PHONE_STATE, Manifest.permission.READ_CALL_LOG))
            })
            add(PermRow("通讯录", "在消息里显示联系人姓名", ctx.has(Manifest.permission.READ_CONTACTS), optional = true) {
                launcher.launch(arrayOf(Manifest.permission.READ_CONTACTS))
            })
            if (Build.VERSION.SDK_INT >= 33) {
                add(PermRow("通知权限", "显示常驻通知，保证后台存活", ctx.has(Manifest.permission.POST_NOTIFICATIONS)) {
                    launcher.launch(arrayOf(Manifest.permission.POST_NOTIFICATIONS))
                })
            }
            add(PermRow("忽略电池优化", "防止息屏后被系统冻结、断网（非常重要）", KeepAlive.ignoringBattery(ctx)) {
                KeepAlive.requestIgnoreBattery(ctx)
            })
            add(PermRow("自启动 / 后台运行", "国产手机（小米/华为/OPPO/vivo）务必开启，并在多任务里锁定本应用", null) {
                KeepAlive.openAutoStart(ctx)
            })
            if (Prefs.notifEnabled) {
                add(PermRow("通知使用权", "转发微信等应用通知需要", KeepAlive.notifListenerEnabled(ctx)) {
                    KeepAlive.openNotifListener(ctx)
                })
            }
        }
    }
    val missing = perms.count { it.granted == false && !it.optional }

    Column(
        Modifier
            .verticalScroll(rememberScrollState())
            .padding(bottom = 24.dp)
    ) {
        HeaderCard(battery, running, configured, today, failed)

        if (!configured) {
            Banner(
                "还没有配置飞书机器人",
                "在飞书群里添加「自定义机器人」，把 Webhook 地址填到设置页即可开始转发。",
                Warn, "去设置", onGoSettings
            )
        } else if (missing > 0) {
            Banner(
                "还有 $missing 项关键权限未开启",
                "未授权的功能将无法工作，请在下方逐项开启。",
                Bad, "一键授权"
            ) { launcher.launch(runtimePerms.toTypedArray()) }
        }

        Row(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
        ) {
            Button(
                onClick = {
                    sendWithFeedback(
                        ctx, scope, "system",
                        Card("✅ 连接成功 · ${Prefs.deviceName}", "green")
                            .md("恭喜！**备机信使**已成功连接飞书 🎉\n之后备用机上的短信、来电、电量变化都会第一时间推送到这里。")
                            .fields("设备" to "${Build.MANUFACTURER} ${Build.MODEL}", "当前电量" to "${battery.level}%")
                            .summary("测试消息")
                    )
                },
                enabled = configured,
                modifier = Modifier.weight(1f),
            ) {
                Icon(Icons.AutoMirrored.Filled.Send, null, Modifier.size(18.dp))
                Spacer(Modifier.size(6.dp))
                Text("发送测试")
            }
            FilledTonalButton(
                onClick = { sendWithFeedback(ctx, scope, "system", DeviceStatus.statusCard(ctx)) },
                enabled = configured,
                modifier = Modifier.weight(1f),
            ) {
                Icon(Icons.Filled.Info, null, Modifier.size(18.dp))
                Spacer(Modifier.size(6.dp))
                Text("推送状态")
            }
        }

        Section("权限与保活", "🛡️") {
            perms.forEach { p -> PermItem(p) }
            Row(Modifier.padding(horizontal = 8.dp)) {
                TextButton(onClick = { launcher.launch(runtimePerms.toTypedArray()) }) { Text("一键申请全部权限") }
                TextButton(onClick = { KeepAlive.openAppDetails(ctx) }) { Text("应用详情") }
            }
            Hint(
                "提示：若授权按钮置灰并提示「受限制的设置」，请进入 应用详情 → 右上角 ⋮ → 允许受限制的设置，再回来授权。"
            )
        }

        Section("iPhone 端设置建议", "📱") {
            Hint("1. iPhone 安装飞书，进入机器人所在群 → 设置 → 消息通知设为「所有消息」。")
            Hint("2. iOS 设置 → 通知 → 飞书：允许通知、开启横幅与锁屏显示，「显示预览」选「始终」，即可在锁屏直接看到验证码。")
            Hint("3. 建议把群置顶，并在飞书里关闭「电脑端在线时手机不通知」。")
        }
    }
}

@Composable
private fun HeaderCard(b: BatteryInfo, running: Boolean, configured: Boolean, today: Int, failed: Int) {
    val levelColor = when {
        b.charging -> Color(0xFF7CFFB2)
        b.level <= Prefs.batteryCritical -> Color(0xFFFF8A8A)
        b.level <= Prefs.batteryLow -> Color(0xFFFFD27A)
        else -> Color.White
    }
    Box(
        Modifier
            .padding(16.dp)
            .fillMaxWidth()
            .background(Brush.linearGradient(listOf(Brand, BrandDark)), RoundedCornerShape(24.dp))
            .padding(20.dp)
    ) {
        Column {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(8.dp).background(if (running) Color(0xFF7CFFB2) else Color(0xFFFF8A8A), CircleShape))
                Spacer(Modifier.size(8.dp))
                Text(
                    if (running) "守护中 · ${Prefs.deviceName}" else "服务未运行",
                    color = Color.White.copy(alpha = 0.9f), fontSize = 14.sp
                )
            }
            Spacer(Modifier.height(12.dp))
            Row(verticalAlignment = Alignment.Bottom) {
                Text("${b.level}", color = levelColor, fontSize = 64.sp, fontWeight = FontWeight.Bold, lineHeight = 64.sp)
                Text("%", color = levelColor, fontSize = 24.sp, modifier = Modifier.padding(bottom = 10.dp, start = 2.dp))
                Spacer(Modifier.weight(1f))
                Column(horizontalAlignment = Alignment.End, modifier = Modifier.padding(bottom = 8.dp)) {
                    Text("${b.icon} ${b.stateText}", color = Color.White, fontSize = 14.sp)
                    Text("${b.tempText} · 健康${b.healthText}", color = Color.White.copy(alpha = 0.75f), fontSize = 12.sp)
                }
            }
            LinearProgressIndicator(
                progress = { (b.level.coerceIn(0, 100)) / 100f },
                color = levelColor,
                trackColor = Color.White.copy(alpha = 0.2f),
                strokeCap = StrokeCap.Round,
                modifier = Modifier.fillMaxWidth().height(6.dp),
            )
            Spacer(Modifier.height(16.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Stat("今日转发", "$today", Modifier.weight(1f))
                Stat("飞书", if (configured) "已连接" else "未配置", Modifier.weight(1f))
                Stat("待重发", "$failed", Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun Stat(label: String, value: String, modifier: Modifier) {
    Column(
        modifier
            .background(Color.White.copy(alpha = 0.14f), RoundedCornerShape(14.dp))
            .padding(vertical = 10.dp, horizontal = 12.dp)
    ) {
        Text(value, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 18.sp)
        Text(label, color = Color.White.copy(alpha = 0.75f), fontSize = 12.sp)
    }
}

@Composable
private fun Banner(title: String, desc: String, color: Color, action: String, onClick: () -> Unit) {
    Surface(
        color = color.copy(alpha = 0.1f),
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp).fillMaxWidth()
    ) {
        Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(title, fontWeight = FontWeight.Bold, color = color)
                Text(desc, style = MaterialTheme.typography.bodySmall)
            }
            OutlinedButton(onClick = onClick) { Text(action) }
        }
    }
}

@Composable
private fun PermItem(p: PermRow) {
    ListItem(
        headlineContent = { Text(p.title + if (p.optional) "（可选）" else "") },
        supportingContent = { Text(p.desc, style = MaterialTheme.typography.bodySmall) },
        trailingContent = {
            when (p.granted) {
                true -> Pill("已开启", Ok)
                false -> FilledTonalButton(onClick = p.action) { Text("去开启") }
                null -> OutlinedButton(onClick = p.action) { Text("去设置") }
            }
        },
        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
    )
}
