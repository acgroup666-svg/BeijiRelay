package com.beiji.relay.ui

import android.content.Context
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import com.beiji.relay.core.Dispatcher
import com.beiji.relay.core.KeepAlive
import com.beiji.relay.data.EventLog
import com.beiji.relay.feishu.Card
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

val Brand = Color(0xFF3370FF)
val BrandDark = Color(0xFF1F4FD1)
val Ok = Color(0xFF16A34A)
val Warn = Color(0xFFF59E0B)
val Bad = Color(0xFFE11D48)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        KeepAlive.startService(this)
        setContent { AppTheme { MainScreen() } }
    }

    override fun onResume() {
        super.onResume()
        KeepAlive.startService(this)
    }
}

@Composable
fun AppTheme(content: @Composable () -> Unit) {
    val scheme = if (isSystemInDarkTheme()) {
        darkColorScheme(primary = Color(0xFF7FA6FF), secondary = Color(0xFF7FA6FF))
    } else {
        lightColorScheme(
            primary = Brand, secondary = Brand,
            primaryContainer = Color(0xFFE1EAFF), onPrimaryContainer = Color(0xFF0B2A80),
            background = Color(0xFFF5F6F8), surface = Color(0xFFF5F6F8),
        )
    }
    MaterialTheme(colorScheme = scheme, content = content)
}

@Composable
fun MainScreen() {
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var pickApps by rememberSaveable { mutableStateOf(false) }

    if (pickApps) {
        BackHandler { pickApps = false }
        AppPickerScreen(onBack = { pickApps = false })
        return
    }

    Scaffold(
        bottomBar = {
            NavigationBar {
                NavigationBarItem(
                    selected = tab == 0, onClick = { tab = 0 },
                    icon = { Icon(Icons.Filled.Home, null) }, label = { Text("主页") }
                )
                NavigationBarItem(
                    selected = tab == 1, onClick = { tab = 1 },
                    icon = { Icon(Icons.Filled.Settings, null) }, label = { Text("设置") }
                )
                NavigationBarItem(
                    selected = tab == 2, onClick = { tab = 2 },
                    icon = { Icon(Icons.AutoMirrored.Filled.List, null) }, label = { Text("记录") }
                )
            }
        }
    ) { pad ->
        Box(Modifier.padding(pad)) {
            when (tab) {
                0 -> HomeScreen(onGoSettings = { tab = 1 })
                1 -> SettingsScreen(onPickApps = { pickApps = true })
                else -> LogScreen()
            }
        }
    }
}

/** 发送卡片并在完成后 Toast 结果（用于测试按钮） */
fun sendWithFeedback(ctx: Context, scope: CoroutineScope, type: String, card: Card) {
    val t = Dispatcher.send(ctx, type, card, force = true)
    scope.launch {
        t.job.join()
        val e = EventLog.get(t.id)
        val msg = when (e?.status) {
            EventLog.SENT -> "✅ 发送成功，请在飞书查看"
            EventLog.RETRY -> "⏳ 网络异常，已加入重发队列"
            else -> "❌ 发送失败：${e?.error ?: "未知错误"}"
        }
        Toast.makeText(ctx, msg, Toast.LENGTH_LONG).show()
    }
}
