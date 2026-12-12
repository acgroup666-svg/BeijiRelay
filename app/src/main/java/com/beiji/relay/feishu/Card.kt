package com.beiji.relay.feishu

import org.json.JSONArray
import org.json.JSONObject

/**
 * 飞书消息卡片构建器（interactive card）。
 * 标题会显示在 iPhone 飞书的推送预览里，因此关键信息（验证码/来电人/电量）都放进标题。
 */
class Card(val title: String, private val color: String = "blue") {
    private val elements = JSONArray()

    /** 写入转发记录里的摘要 */
    var summary: String = ""

    /** 两列并排的字段（lark_md），值为空的字段自动忽略 */
    fun fields(vararg kv: Pair<String, String?>): Card {
        val arr = JSONArray()
        kv.forEach { (k, v) ->
            if (!v.isNullOrBlank()) {
                arr.put(
                    JSONObject().put("is_short", true).put(
                        "text", JSONObject().put("tag", "lark_md").put("content", "**$k**\n${esc(v)}")
                    )
                )
            }
        }
        if (arr.length() > 0) elements.put(JSONObject().put("tag", "div").put("fields", arr))
        return this
    }

    /** 纯文本段落（短信正文等用户内容，避免 markdown 注入） */
    fun text(s: String): Card {
        if (s.isNotEmpty()) {
            elements.put(
                JSONObject().put("tag", "div")
                    .put("text", JSONObject().put("tag", "plain_text").put("content", s))
            )
        }
        if (summary.isEmpty()) summary = s
        return this
    }

    /** lark_md 段落（仅用于程序生成的内容） */
    fun md(s: String): Card {
        elements.put(
            JSONObject().put("tag", "div")
                .put("text", JSONObject().put("tag", "lark_md").put("content", s))
        )
        return this
    }

    fun hr(): Card {
        elements.put(JSONObject().put("tag", "hr"))
        return this
    }

    fun note(s: String): Card {
        elements.put(
            JSONObject().put("tag", "note").put(
                "elements", JSONArray().put(JSONObject().put("tag", "plain_text").put("content", s))
            )
        )
        return this
    }

    fun summary(s: String): Card {
        summary = s
        return this
    }

    fun build(): JSONObject = JSONObject()
        .put("config", JSONObject().put("wide_screen_mode", true))
        .put(
            "header", JSONObject().put("template", color)
                .put("title", JSONObject().put("tag", "plain_text").put("content", title))
        )
        .put("elements", elements)

    companion object {
        /** lark_md 特殊字符转义为 HTML 实体 */
        fun esc(s: String): String = buildString {
            s.forEach {
                when (it) {
                    '&' -> append("&amp;")
                    '<' -> append("&lt;")
                    '>' -> append("&gt;")
                    '*' -> append("&#42;")
                    '_' -> append("&#95;")
                    '~' -> append("&#126;")
                    '`' -> append("&#96;")
                    '[' -> append("&#91;")
                    ']' -> append("&#93;")
                    else -> append(it)
                }
            }
        }
    }
}
