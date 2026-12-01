package com.movieshell.data.source

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** TvBoxConfigParser.validate() 边界测试（v1.5.6 fix1：补 GPT 审稿 M2）。 */
class TvBoxConfigParserValidateTest {

    @Test
    fun `validate_normalCounts`() {
        val raw = """{"sites":[{"key":"a","name":"A","type":1,"api":"http://x"},{"key":"b","name":"B","type":1,"api":"http://y"}]}"""
        val v = TvBoxConfigParser.validate(raw)
        assertTrue(v.isJson)
        assertTrue(v.hasSites)
        assertEquals(2, v.siteTotal)
        assertEquals(2, v.siteParsed)
        assertEquals(0, v.blankKey)
    }

    @Test
    fun `validate_missingKey_countsBlank`() {
        val raw = """{"sites":[{"name":"NoKey","type":1,"api":"http://x"}]}"""
        val v = TvBoxConfigParser.validate(raw)
        assertEquals(1, v.siteTotal)
        assertEquals(1, v.siteParsed)
        assertEquals(1, v.blankKey)
    }

    @Test
    fun `validate_emptyKey_countsBlank`() {
        val raw = """{"sites":[{"key":"","name":"Empty","type":1,"api":"http://x"}]}"""
        val v = TvBoxConfigParser.validate(raw)
        assertEquals(1, v.siteParsed)
        assertEquals(1, v.blankKey)
    }

    // fix2（WorkBuddy 复审抓现行）：数字 key 不是 blank——asStringOrNull 用
    // contentOrNull，123 会转成 "123"。断言真实行为：解析成功、blankKey=0。
    @Test
    fun `validate_numericKey_coercedToString`() {
        val raw = """{"sites":[{"key":123,"name":"Num","type":1,"api":"http://x"}]}"""
        val v = TvBoxConfigParser.validate(raw)
        assertEquals(1, v.siteParsed)
        assertEquals(0, v.blankKey)
    }

    @Test
    fun `validate_emptyApi_isParsedNotInvalid`() {
        val raw = """{"sites":[{"key":"a","name":"A","type":1,"api":""}]}"""
        val v = TvBoxConfigParser.validate(raw)
        assertEquals(1, v.siteParsed)
        assertEquals(0, v.blankKey)
    }

    @Test
    fun `validate_nonObjectElement_notParsed`() {
        val raw = """{"sites":["just-a-string",null,{"key":"a","api":"http://x"}]}"""
        val v = TvBoxConfigParser.validate(raw)
        assertEquals(3, v.siteTotal)
        assertEquals(1, v.siteParsed)
    }

    @Test
    fun `validate_wrongFieldTypes_stillParsed`() {
        val raw = """{"sites":[{"key":"a","type":"not-a-number","searchable":"yes","api":"http://x"}]}"""
        val v = TvBoxConfigParser.validate(raw)
        assertEquals(1, v.siteParsed)
        assertEquals(0, v.blankKey)
    }

    @Test
    fun `validate_commentsAndBom_parse`() {
        val raw = "\uFEFF// 注释\n{\"sites\":[{\"key\":\"a\",\"api\":\"http://x\"}]}"
        val v = TvBoxConfigParser.validate(raw)
        assertTrue(v.isJson)
        assertTrue(v.hasSites)
        assertEquals(1, v.siteParsed)
    }

    @Test
    fun `validate_notJson`() {
        val v = TvBoxConfigParser.validate("this is not json")
        assertFalse(v.isJson)
        assertFalse(v.hasSites)
    }

    @Test
    fun `validate_noSitesArray_warehouseJson`() {
        // 多仓 JSON 没有 sites 数组——validate 只负责报 hasSites=false，
        // 拦不拦由调用方定（fix1：refreshInternal 先试多仓再校验）。
        val v = TvBoxConfigParser.validate("""{"urls":[{"name":"w","url":"http://x"}]}""")
        assertTrue(v.isJson)
        assertFalse(v.hasSites)
    }

    @Test
    fun `validate_sitesNotArray`() {
        val v = TvBoxConfigParser.validate("""{"sites":"nope"}""")
        assertTrue(v.isJson)
        assertFalse(v.hasSites)
    }

    @Test
    fun `validate_matchesParseConfig`() {
        val raw = """{"sites":[
            {"key":"a","api":"http://x"},
            {"name":"NoKey","api":"http://y"},
            "junk",
            {"key":"","api":"http://z"},
            {"key":"b","api":""}
        ]}"""
        val v = TvBoxConfigParser.validate(raw)
        val cfg = TvBoxConfigParser.parseConfig(raw)
        // 同一条 toSiteConfig 转换：解析数一致，空 key 数一致。
        assertEquals(v.siteParsed, cfg.sites.size)
        assertEquals(v.blankKey, cfg.sites.count { it.key.isBlank() })
        assertEquals(5, v.siteTotal)
        assertEquals(4, v.siteParsed)
        assertEquals(2, v.blankKey)
    }

    @Test
    fun `parseConfigAndValidate_hardcodedExpectations`() {
        // fix1：原来“合并版 vs 两次单独调用”的写法是同义反复
        //（validate/parseConfig 都委托同一函数，恒真）；改钉硬编码期望值，
        // 合并实现改坏了旧口径才会红。
        val raw = """{"sites":[{"key":"a","api":"http://x"},{"name":"NoKey","api":"http://y"},"junk",{"key":"","api":"http://z"}]}"""
        val both = TvBoxConfigParser.parseConfigAndValidate(raw)
        assertEquals(
            TvBoxConfigParser.ConfigValidation(
                isJson = true, hasSites = true, siteTotal = 4, siteParsed = 3, blankKey = 2,
            ),
            both.validation,
        )
        assertEquals(listOf("a", "", ""), both.config.sites.map { it.key })
        assertEquals(
            TvBoxConfigParser.ConfigValidation(),
            TvBoxConfigParser.parseConfigAndValidate("this is not json").validation,
        )
        assertEquals(
            TvBoxConfigParser.ConfigValidation(isJson = true, hasSites = false),
            TvBoxConfigParser.parseConfigAndValidate("""{"urls":[{"name":"w","url":"http://w"}]}""").validation,
        )
        assertEquals(
            TvBoxConfigParser.ConfigValidation(isJson = true, hasSites = false),
            TvBoxConfigParser.parseConfigAndValidate("""{"sites":"not-an-array"}""").validation,
        )
    }
}
