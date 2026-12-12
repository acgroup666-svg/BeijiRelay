# BeijiRelay · 备机信使

[English](#english) · [中文](#中文)

Forward **SMS, incoming calls, battery status, and app notifications** from a spare Android phone to Feishu (Lark) in real time, so everything is visible at a glance on your iPhone.

把 Android 备用机上的**短信、来电、电量、应用通知**实时推送到飞书，在 iPhone 上一目了然。

---

## English

### Features

| Module | Description |
| --- | --- |
| 💬 SMS forwarding | Merges long (multi-part) SMS automatically, labels the receiving SIM slot (dual-SIM), shows the contact name |
| 🔑 Verification codes | Extracts verification codes and puts them in the **notification title**, readable right on the iPhone lock screen |
| 📞 Call forwarding | Pushes "incoming call" as soon as the phone rings; after hang-up pushes missed / answered (duration) / rejected / blocked |
| 🔋 Battery monitoring | Three low-battery alerts (default 20% / 10% / 5%), charging / unplugged (debounced), fully charged, overheating (≥45°C), battery-life estimate |
| 📊 Scheduled status reports | Battery, temperature, network, SIM, storage, uptime, messages forwarded today (every 1/3/6/12/24 hours) |
| 🔔 App notification forwarding | Pick apps such as WeChat, QQ, or banking apps and forward their notifications too (30-second de-duplication) |
| ⚙️ System events | Boot, shutdown, network recovery (messages queued offline are resent automatically) |
| 🛰️ Remote commands | Text the spare phone from your iPhone: "状态" (status), "响铃" (ring — find the phone, rings even on silent), "帮助" (help) |
| 🧱 No lost messages | Sends immediately first; on failure the message is persisted to a WorkManager queue and retried with exponential backoff (up to 25 times) |
| 🛡️ Keep-alive | Foreground service + boot auto-start + 15-minute watchdog + battery-optimization whitelist + per-vendor auto-start shortcuts |

Every Feishu message carries a footer with **live battery · network · device name · time**.

### Getting started

1. **Create a Feishu bot**: In Feishu, create a group (it can contain only you) → Group settings → Group bots → Add → Custom bot → copy the Webhook URL.
   Enabling "signature verification" in the security settings is recommended; copy the secret too.
2. **Install the APK** on the spare phone, open the Settings tab, paste the Webhook and secret, then tap "Save & test".
3. Back on the Home tab, grant each permission (SMS, phone & call log, notifications, ignore battery optimization, auto-start).
   - If Android shows "Restricted setting": App info → ⋮ (top right) → Allow restricted settings.
   - On Chinese OEM ROMs, **lock the app** in the recents screen so it is not killed.
4. **On iPhone**: Feishu → set that group's notifications to "All messages"; iOS Settings → Notifications → Feishu → Show Previews: "Always".

### Download APK

Prebuilt APKs are on the [Releases](../../releases) page (v1.0.0). Requires Android 8.0+ (minSdk 26).

### Build

```bash
./gradlew assembleRelease   # output: app/build/outputs/apk/release/app-release.apk
./gradlew testDebugUnitTest # unit tests (code extraction, signing, response parsing)
```

- minSdk 26 (Android 8.0), targetSdk 35 (Android 15)
- Kotlin 2.0 + Jetpack Compose (Material 3) + WorkManager, no third-party networking library
- Signing config is read from `keystore/keystore.properties` (falls back to debug signing when absent; see `keystore/keystore.properties.example`)

### Project structure

```
app/src/main/java/com/beiji/relay/
├── App.kt                    Startup: init, notification channels, scheduled jobs, service launch
├── data/   Prefs, EventLog   Settings & forwarding log
├── feishu/ Card, FeishuClient Card builder & Webhook client (signing / error explanations)
├── core/   Dispatcher        Direct send + persistent retry queue
│           BatteryWatcher    Battery alert logic
│           DeviceStatus      Battery/network/SIM/storage & status card
│           CodeExtractor     Verification-code extraction
│           RemoteCommand     SMS remote commands & ring
│           Workers           Scheduled status reports & watchdog
│           KeepAlive         Keep-alive & vendor auto-start pages
├── receiver/ Sms, Call, Boot
├── service/  RelayService (foreground service), NotifyListener (notification forwarding)
└── ui/       Compose UI: Home / Settings / Log / App picker
```

### License

[MIT](LICENSE)

---

## 中文

### 功能

| 模块 | 说明 |
| --- | --- |
| 💬 短信转发 | 自动合并长短信，标注接收卡槽（双卡），显示联系人姓名 |
| 🔑 验证码识别 | 自动提取验证码并放进**通知标题**，iPhone 锁屏直接看到 |
| 📞 来电转发 | 响铃时立即推送「来电中」；挂断后推送 未接 / 已接(时长) / 拒接 / 拦截 |
| 🔋 电量监控 | 三档低电量告警（默认 20% / 10% / 5%）、充电/断电（防抖）、充满、过热（≥45℃）、续航预估 |
| 📊 定时状态报告 | 电量、温度、网络、SIM、存储、开机时长、今日转发数（1/3/6/12/24 小时可选） |
| 🔔 应用通知转发 | 勾选微信、QQ、银行等 App，通知内容一并转发（30 秒去重） |
| ⚙️ 系统事件 | 开机、关机、断网恢复（离线期间消息自动补发） |
| 🛰️ 远程指令 | 用 iPhone 发短信给备用机：「状态」「响铃」（找手机，静音也响）「帮助」 |
| 🧱 不丢消息 | 先直发，失败落盘进入 WorkManager 队列，联网后指数退避重试（最多 25 次） |
| 🛡️ 保活 | 前台服务 + 开机自启 + 15 分钟看门狗 + 电池优化白名单 + 各厂商自启动入口 |

每条飞书消息底部都带有**实时电量 · 网络 · 设备名 · 时间**。

### 使用步骤

1. **飞书建机器人**：飞书新建一个群（可以只有自己）→ 群设置 → 群机器人 → 添加 → 自定义机器人 → 复制 Webhook。
   安全设置推荐勾选「签名校验」，复制密钥。
2. **安装 APK** 到备用机，打开后在「设置」页填 Webhook 和密钥，点「保存并测试」。
3. 回到「主页」，把权限逐项开启（短信、电话与通话记录、通知、忽略电池优化、自启动）。
   - 若提示「受限制的设置」：应用详情 → 右上角 ⋮ → 允许受限制的设置。
   - 国产 ROM 请在多任务界面把本应用**加锁**。
4. **iPhone**：飞书 → 该群消息通知设为「所有消息」；iOS 设置 → 通知 → 飞书 → 显示预览「始终」。

### 下载 APK

预编译 APK 见本仓库的 [Releases](../../releases) 页面（v1.0.0），需要 Android 8.0 以上（minSdk 26）。

### 构建

```bash
./gradlew assembleRelease   # 输出 app/build/outputs/apk/release/app-release.apk
./gradlew testDebugUnitTest # 单元测试（验证码识别、签名、响应解析）
```

- minSdk 26（Android 8.0），targetSdk 35（Android 15）
- Kotlin 2.0 + Jetpack Compose (Material 3) + WorkManager，无第三方网络库
- 签名配置读取 `keystore/keystore.properties`（不存在时使用 debug 签名；模板见 `keystore/keystore.properties.example`）

### 代码结构

```
app/src/main/java/com/beiji/relay/
├── App.kt                    启动：初始化、通知渠道、定时任务、拉起服务
├── data/   Prefs, EventLog   设置 & 转发记录
├── feishu/ Card, FeishuClient 卡片构建 & Webhook（签名/错误解释）
├── core/   Dispatcher        直发 + 持久化重试队列
│           BatteryWatcher    电量告警逻辑
│           DeviceStatus      电量/网络/SIM/存储 & 状态卡片
│           CodeExtractor     验证码识别
│           RemoteCommand     短信远程指令 & 响铃
│           Workers           定时状态报告 & 看门狗
│           KeepAlive         保活 & 厂商自启动页
├── receiver/ Sms, Call, Boot
├── service/  RelayService (前台服务), NotifyListener (通知转发)
└── ui/       Compose 界面：主页 / 设置 / 记录 / 应用选择
```

### 开源协议

[MIT](LICENSE)

---

**Keywords / 关键词**：备用机 短信转发 app消息转发 应用消息转发 app通知转发 应用通知转发 来电转发 验证码转发 电量低转发 低电量转发 低电量提醒 电量监控 飞书机器人 飞书 Webhook 双卡短信转发 安卓备用机 备用机消息转发 · spare phone, SMS forwarding, app notification forwarding, call forwarding, low battery alert, battery monitoring, verification code forwarding, Feishu bot, Lark webhook, dual SIM
