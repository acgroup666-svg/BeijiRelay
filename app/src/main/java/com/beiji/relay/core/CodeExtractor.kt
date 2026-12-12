package com.beiji.relay.core

/** 从短信中提取验证码：先找关键词，再取离关键词最近的 4~8 位数字（或字母数字混合）。 */
object CodeExtractor {
    private val KEYWORDS = Regex(
        "验证码|校验码|检验码|动态码|动态密码|确认码|激活码|安全码|认证码|短信码|登录码|取件码|驗證碼|" +
            "(?i:\\b(code|otp|pin|passcode|verification)\\b)"
    )
    private val DIGITS = Regex("(?<![0-9A-Za-z])([0-9]{4,8})(?![0-9A-Za-z])")
    private val ALNUM = Regex("(?<![0-9A-Za-z])(?=[A-Z0-9]*[0-9])(?=[A-Z0-9]*[A-Z])([A-Z0-9]{4,8})(?![0-9A-Za-z])")

    fun extract(text: String): String? {
        val keys = KEYWORDS.findAll(text).map { it.range }.toList()
        if (keys.isEmpty()) return null
        val pool = DIGITS.findAll(text).map { it.groups[1]!! }.toList()
            .ifEmpty { ALNUM.findAll(text).map { it.groups[1]!! }.toList() }
        if (pool.isEmpty()) return null
        return pool.minByOrNull { c -> keys.minOf { k -> gap(c.range, k) } }?.value
    }

    private fun gap(a: IntRange, b: IntRange): Int = when {
        a.last < b.first -> b.first - a.last
        b.last < a.first -> a.first - b.last
        else -> 0
    }
}
