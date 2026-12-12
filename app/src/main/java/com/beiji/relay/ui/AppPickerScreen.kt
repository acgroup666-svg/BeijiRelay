package com.beiji.relay.ui

import android.content.Intent
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.graphics.drawable.toBitmap
import com.beiji.relay.data.Prefs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private data class AppItem(val pkg: String, val label: String, val icon: ImageBitmap?)

/** 常用应用优先展示 */
private val RECOMMENDED = setOf(
    "com.tencent.mm", "com.tencent.mobileqq", "com.tencent.wework", "com.ss.android.lark",
    "com.eg.android.AlipayGphone", "com.taobao.taobao", "com.jingdong.app.mall", "com.sankuai.meituan",
    "com.cmbchina.ccd.pluto.cmbActivity", "cmb.pb", "com.icbc", "com.chinamworld.main",
    "com.android.bankabc", "com.chinamworld.bocmbci", "com.unionpay", "com.ss.android.ugc.aweme",
    "com.sina.weibo", "com.xingin.xhs", "com.cainiao.wireless", "com.whatsapp", "org.telegram.messenger",
)

@Composable
fun AppPickerScreen(onBack: () -> Unit) {
    val ctx = LocalContext.current
    var selected by remember { mutableStateOf(Prefs.notifApps) }
    var query by remember { mutableStateOf("") }

    val apps by produceState<List<AppItem>?>(null) {
        value = withContext(Dispatchers.IO) {
            val pm = ctx.packageManager
            val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
            pm.queryIntentActivities(intent, 0)
                .map { it.activityInfo.applicationInfo }
                .distinctBy { it.packageName }
                .filter { it.packageName != ctx.packageName }
                .map { ai ->
                    AppItem(
                        ai.packageName,
                        pm.getApplicationLabel(ai).toString(),
                        runCatching { pm.getApplicationIcon(ai).toBitmap(96, 96).asImageBitmap() }.getOrNull(),
                    )
                }
                .sortedWith(compareBy({ it.pkg !in RECOMMENDED }, { it.label }))
        }
    }

    Column(Modifier.fillMaxSize().padding(top = 32.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(horizontal = 4.dp)) {
            IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "返回") }
            Text(
                "选择应用（已选 ${selected.size}）",
                style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold
            )
        }
        OutlinedTextField(
            value = query, onValueChange = { query = it },
            leadingIcon = { Icon(Icons.Filled.Search, null) },
            placeholder = { Text("搜索应用") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
        )
        val list = apps
        if (list == null) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
        } else {
            val shown = list
                .filter { query.isBlank() || it.label.contains(query, true) || it.pkg.contains(query, true) }
                .sortedBy { it.pkg !in selected }
            LazyColumn {
                items(shown, key = { it.pkg }) { app ->
                    val checked = app.pkg in selected
                    val toggle = {
                        selected = if (checked) selected - app.pkg else selected + app.pkg
                        Prefs.notifApps = selected
                    }
                    ListItem(
                        leadingContent = {
                            app.icon?.let { Image(it, null, Modifier.size(40.dp)) } ?: Box(Modifier.size(40.dp))
                        },
                        headlineContent = { Text(app.label) },
                        supportingContent = {
                            Text(
                                if (app.pkg in RECOMMENDED) "推荐 · ${app.pkg}" else app.pkg,
                                style = MaterialTheme.typography.bodySmall
                            )
                        },
                        trailingContent = { Checkbox(checked = checked, onCheckedChange = { toggle() }) },
                        modifier = Modifier.clickable { toggle() },
                    )
                }
            }
        }
    }
}
