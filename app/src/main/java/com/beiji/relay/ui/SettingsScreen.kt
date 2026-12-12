package com.beiji.relay.ui

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.beiji.relay.core.KeepAlive
import com.beiji.relay.core.Workers
import com.beiji.relay.data.Prefs
import com.beiji.relay.feishu.Card

@Composable
fun SettingsScreen(onPickApps: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()

    val webhook = rememberPref(Prefs::webhook)
    val secret = rememberPref(Prefs::secret)
    val deviceName = rememberPref(Prefs::deviceName)
    val enabled = rememberPref(Prefs::enabled)

    val sms = rememberPref(Prefs::smsEnabled)
    val smsCode = rememberPref(Prefs::smsCodeHighlight)

    val call = rememberPref(Prefs::callEnabled)
    val ringing = rememberPref(Prefs::callRingingAlert)
    val missedOnly = rememberPref(Prefs::callMissedOnly)
    val contactName = rememberPref(Prefs::contactName)

    val battery = rememberPref(Prefs::batteryEnabled)
    val low = rememberPref(Prefs::batteryLow)
    val critical = rememberPref(Prefs::batteryCritical)
    val chargeEvents = rememberPref(Prefs::chargeEvents)
    val fullCharge = rememberPref(Prefs::fullCharge)
    val tempAlert = rememberPref(Prefs::tempAlert)
    val atAll = rememberPref(Prefs::atAllCritical)

    val heartbeat = rememberPref(Prefs::heartbeatHours)

    val notif = rememberPref(Prefs::notifEnabled)
    val notifApps = remember { Prefs.notifApps }

    val boot = rememberPref(Prefs::bootNotify)
    val shutdown = rememberPref(Prefs::shutdownNotify)
    val net = rememberPref(Prefs::netRecovery)

    val remote = rememberPref(Prefs::remoteEnabled)
    val remoteNumbers = rememberPref(Prefs::remoteNumbers)

    var showSecret by remember { mutableStateOf(false) }

    Column(
        Modifier
            .verticalScroll(rememberScrollState())
            .padding(top = 8.dp, bottom = 32.dp)
    ) {
        Text(
            "设置", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp)
        )

        Section("飞书机器人", "🤖") {
            Column(Modifier.padding(horizontal = 16.dp)) {
                OutlinedTextField(
                    value = webhook.value,
                    onValueChange = { webhook.value = it.trim() },
                    label = { Text("Webhook 地址") },
                    placeholder = { Text("https://open.feishu.cn/open-apis/bot/v2/hook/…") },
                    isError = webhook.value.isNotEmpty() && !webhook.value.startsWith("https://"),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = secret.value,
                    onValueChange = { secret.value = it.trim() },
                    label = { Text("签名密钥（可选，推荐）") },
                    singleLine = true,
                    visualTransformation = if (showSecret) VisualTransformation.None else PasswordVisualTransformation(),
                    trailingIcon = {
                        IconButton(onClick = { showSecret = !showSecret }) { Icon(Icons.Filled.Lock, "显示") }
                    },
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = deviceName.value,
                    onValueChange = { deviceName.value = it },
                    label = { Text("设备名称") },
                    supportingText = { Text("显示在每条消息底部；若机器人启用了「自定义关键词」，请把关键词设为此名称") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(Modifier.padding(vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        enabled = webhook.value.startsWith("https://"),
                        onClick = {
                            sendWithFeedback(
                                ctx, scope, "system",
                                Card("✅ 连接成功 · ${Prefs.deviceName}", "green")
                                    .md("飞书机器人配置正确，备用机的消息将推送到这里。")
                                    .summary("测试消息")
                            )
                        }
                    ) { Text("保存并测试") }
                }
            }
            Hint("获取方式：飞书 → 新建一个群（可以只有你自己）→ 群设置 → 群机器人 → 添加机器人 → 自定义机器人 → 复制 Webhook 地址。安全设置中勾选「签名校验」并把密钥填到上面。")
            SwitchRow("总开关", "关闭后暂停所有转发", enabled)
        }

        Section("短信", "💬") {
            SwitchRow("转发短信", "收到的所有短信实时推送到飞书", sms)
            SwitchRow("识别验证码", "自动提取验证码并显示在通知标题，锁屏即可看到", smsCode, enabled = sms.value)
        }

        Section("来电", "📞") {
            SwitchRow("转发来电", "未接、已接、拒接都会推送", call)
            SwitchRow("响铃时立即通知", "来电响铃时马上推送「来电中」", ringing, enabled = call.value)
            SwitchRow("只推送未接来电", "已接通的电话不再推送结果", missedOnly, enabled = call.value)
            SwitchRow("显示联系人姓名", "需要通讯录权限", contactName)
        }

        Section("电量监控", "🔋") {
            SwitchRow("电量提醒", "电量过低、充电状态变化时推送", battery)
            SliderRow("低电量提醒", low, 5..50, "%", enabled = battery.value)
            SliderRow("严重不足提醒", critical, 1..30, "%", enabled = battery.value)
            Hint("电量 ≤ 5% 时还会额外推送一次「即将关机」。每档只提醒一次，充电后自动复位。")
            SwitchRow("充电 / 断电通知", "接通或拔掉电源时推送（防抖 6 秒）", chargeEvents, enabled = battery.value)
            SwitchRow("充满通知", "充到 100% 时推送", fullCharge, enabled = battery.value)
            SwitchRow("电池过热提醒", "温度超过 45℃ 时推送", tempAlert, enabled = battery.value)
            SwitchRow("严重低电量时 @所有人", "让群里每个人都收到强提醒", atAll, enabled = battery.value)
        }

        Section("定时状态报告", "📊") {
            Hint("定期推送电量、网络、信号、存储等完整状态。长时间没收到报告，说明备用机可能已关机或断网。")
            Row(
                Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                listOf(0 to "关闭", 1 to "每 1 小时", 3 to "每 3 小时", 6 to "每 6 小时", 12 to "每 12 小时", 24 to "每天").forEach { (h, label) ->
                    FilterChip(
                        selected = heartbeat.value == h,
                        onClick = {
                            heartbeat.value = h
                            Workers.scheduleHeartbeat(ctx, replace = true)
                        },
                        label = { Text(label) },
                    )
                }
            }
        }

        Section("应用通知转发", "🔔") {
            SwitchRow("转发应用通知", "如微信、QQ、银行、快递等 App 的通知", notif) { on ->
                if (on && !KeepAlive.notifListenerEnabled(ctx)) KeepAlive.openNotifListener(ctx)
            }
            ListItem(
                headlineContent = { Text("选择要转发的应用") },
                supportingContent = { Text(if (notifApps.isEmpty()) "尚未选择" else "已选择 ${notifApps.size} 个应用") },
                trailingContent = { TextButton(onClick = onPickApps, enabled = notif.value) { Text("选择") } },
                colors = ListItemDefaults.colors(containerColor = Color.Transparent),
            )
        }

        Section("系统事件", "⚙️") {
            SwitchRow("开机通知", "备用机重启后推送", boot)
            SwitchRow("关机通知", "备用机关机前尽力推送一条", shutdown)
            SwitchRow("网络恢复通知", "断网超过 1 分钟后恢复时推送，并自动补发离线消息", net)
        }

        Section("远程指令（短信控制）", "🛰️") {
            SwitchRow("启用远程指令", "用白名单号码给备用机发短信即可控制", remote)
            Column(Modifier.padding(horizontal = 16.dp)) {
                OutlinedTextField(
                    value = remoteNumbers.value,
                    onValueChange = { remoteNumbers.value = it },
                    label = { Text("白名单号码（你的 iPhone 号码）") },
                    placeholder = { Text("多个号码用逗号分隔") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                    enabled = remote.value,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            Hint("可用指令：「状态」推送完整状态报告 · 「响铃」最大音量响铃 60 秒找手机 · 「帮助」查看说明")
        }
    }
}
