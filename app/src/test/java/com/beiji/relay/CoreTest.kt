package com.beiji.relay

import com.beiji.relay.core.CodeExtractor
import com.beiji.relay.feishu.FeishuClient
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CoreTest {

    @Test
    fun extractsChineseCodes() {
        assertEquals("482913", CodeExtractor.extract("【招商银行】您的验证码是482913，5分钟内有效，请勿泄露。"))
        assertEquals("6621", CodeExtractor.extract("【美团】6621（登录验证码），请在2分钟内填写。"))
        assertEquals("903311", CodeExtractor.extract("尾号8899的用户，您本次操作的动态码为 903311，有效期10分钟"))
        assertEquals("A7K29Q", CodeExtractor.extract("【某平台】校验码：A7K29Q，请勿告诉他人"))
    }

    @Test
    fun extractsEnglishCodes() {
        assertEquals("123456", CodeExtractor.extract("Your verification code is 123456."))
        assertEquals("8812", CodeExtractor.extract("G-8812 is your Google code"))
    }

    @Test
    fun noCodeInNormalSms() {
        assertNull(CodeExtractor.extract("【中国移动】您本月套餐剩余流量 2048MB，话费余额 58.20 元。"))
        assertNull(CodeExtractor.extract("今晚 7 点老地方吃饭，1314 房间"))
    }

    @Test
    fun signMatchesFeishuAlgorithm() {
        // 由 Python 独立计算：base64(hmac_sha256(key="1700000000\nsecret", msg=b""))
        assertEquals("fiWS2+gh28DOydAv7hzONH/mDn9+b1Y4Y5ivXWXy8vA=", FeishuClient.sign(1700000000, "secret"))
    }

    @Test
    fun parsesResponses() {
        assert(FeishuClient.parse(200, """{"code":0,"msg":"success"}""") is FeishuClient.Res.Ok)
        assert(FeishuClient.parse(200, """{"StatusCode":0,"StatusMessage":"success"}""") is FeishuClient.Res.Ok)
        assert(FeishuClient.parse(200, """{"code":19021,"msg":"sign match fail"}""") is FeishuClient.Res.Fail)
        assert(FeishuClient.parse(200, """{"code":11232,"msg":"frequency limited"}""") is FeishuClient.Res.Retry)
        assert(FeishuClient.parse(502, "") is FeishuClient.Res.Retry)
    }
}
