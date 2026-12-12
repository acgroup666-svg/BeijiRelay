package com.beiji.relay.core

import android.content.Context
import android.content.pm.PackageManager
import androidx.core.content.ContextCompat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

fun Context.has(permission: String): Boolean =
    ContextCompat.checkSelfPermission(this, permission) == PackageManager.PERMISSION_GRANTED

private val SHORT_FMT = ThreadLocal.withInitial { SimpleDateFormat("MM-dd HH:mm:ss", Locale.CHINA) }
private val FULL_FMT = ThreadLocal.withInitial { SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.CHINA) }

fun fmtTime(t: Long): String = SHORT_FMT.get()!!.format(Date(t))
fun fmtFullTime(t: Long): String = FULL_FMT.get()!!.format(Date(t))

fun fmtDuration(ms: Long): String {
    val s = (ms / 1000).coerceAtLeast(0)
    val d = s / 86400
    val h = s % 86400 / 3600
    val m = s % 3600 / 60
    val sec = s % 60
    return when {
        d > 0 -> "${d}天${h}小时"
        h > 0 -> "${h}小时${m}分"
        m > 0 -> "${m}分${sec}秒"
        else -> "${sec}秒"
    }
}

/** 只保留数字，用于号码比对 */
fun digitsOf(s: String): String = s.filter { it.isDigit() }
