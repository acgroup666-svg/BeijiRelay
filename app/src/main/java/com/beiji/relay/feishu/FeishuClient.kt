package com.beiji.relay.feishu

import com.beiji.relay.data.Prefs
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.util.Base64
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

/** 飞书自定义机器人 Webhook 客户端，支持"签名校验"安全设置。 */
object FeishuClient {

    sealed class Res {
        data object Ok : Res()
        /** 可重试（网络错误、限流、5xx） */
        data class Retry(val msg: String) : Res()
        /** 不可重试（配置错误等） */
        data class Fail(val msg: String) : Res()
    }

    fun post(cardJson: String, webhook: String = Prefs.webhook, secret: String = Prefs.secret): Res {
        val url = webhook.trim()
        if (url.isEmpty()) return Res.Fail("未配置飞书 Webhook")
        if (!url.startsWith("https://")) return Res.Fail("Webhook 地址应以 https:// 开头")

        val body = JSONObject()
            .put("msg_type", "interactive")
            .put("card", JSONObject(cardJson))
        if (secret.isNotBlank()) {
            val ts = System.currentTimeMillis() / 1000
            body.put("timestamp", ts.toString())
            body.put("sign", sign(ts, secret.trim()))
        }

        return try {
            val conn = (URL(url).openConnection() as HttpURLConnection).apply {
                connectTimeout = 6000
                readTimeout = 8000
                requestMethod = "POST"
                doOutput = true
                setRequestProperty("Content-Type", "application/json; charset=utf-8")
            }
            conn.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
            val code = conn.responseCode
            val text = (if (code in 200..299) conn.inputStream else conn.errorStream)
                ?.bufferedReader()?.use { it.readText() } ?: ""
            conn.disconnect()
            parse(code, text)
        } catch (e: IOException) {
            Res.Retry("网络错误：${e.javaClass.simpleName} ${e.message ?: ""}".trim())
        } catch (e: Exception) {
            Res.Fail("发送异常：$e")
        }
    }

    internal fun parse(httpCode: Int, text: String): Res {
        if (httpCode == 429 || httpCode >= 500) return Res.Retry("HTTP $httpCode")
        val j = runCatching { JSONObject(text) }.getOrNull()
            ?: return if (httpCode in 200..299) Res.Ok else Res.Fail("HTTP $httpCode $text")
        val c = if (j.has("code")) j.optInt("code") else j.optInt("StatusCode", 0)
        val msg = j.optString("msg", j.optString("StatusMessage", ""))
        return when (c) {
            0 -> Res.Ok
            11232, 11233 -> Res.Retry("发送过于频繁，稍后重试")
            19021 -> Res.Fail("签名校验失败：请检查「签名密钥」是否正确，以及手机时间是否准确（$msg）")
            19022 -> Res.Fail("IP 不在白名单：请关闭机器人的 IP 白名单（$msg）")
            19024 -> Res.Fail("关键词校验失败：请把机器人安全设置的关键词设为设备名称「${Prefs.deviceName}」（$msg）")
            19001 -> Res.Fail("Webhook 无效或机器人已被移除（$msg）")
            else -> Res.Fail("飞书返回错误 $c：$msg")
        }
    }

    /** 飞书签名：以 "timestamp\nsecret" 为 key 对空串做 HmacSHA256，再 Base64 */
    fun sign(ts: Long, secret: String): String {
        val key = "$ts\n$secret"
        val mac = Mac.getInstance("HmacSHA256")
        mac.init(SecretKeySpec(key.toByteArray(Charsets.UTF_8), "HmacSHA256"))
        return Base64.getEncoder().encodeToString(mac.doFinal(ByteArray(0)))
    }
}
