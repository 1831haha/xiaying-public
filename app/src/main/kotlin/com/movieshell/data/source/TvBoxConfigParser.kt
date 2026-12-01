package com.movieshell.data.source

import com.movieshell.core.util.Base64Envelope
import com.movieshell.domain.model.ParseConfig
import com.movieshell.domain.model.SiteConfig
import com.movieshell.domain.model.TvBoxConfig
import com.movieshell.domain.model.WarehouseEntry
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject

/**
 * TVBox 标准订阅 JSON 解析器。
 *
 * 不走严格的 @Serializable 反序列化，而是手工逐字段容忍式提取，
 * 因为真实订阅源里常见：字段缺失、type 写成字符串 "1"、searchable 写成 true/false、
 * 多余未知字段。任何单条 site 解析失败只跳过该条，不影响整体。
 */
object TvBoxConfigParser {

    private val json = Json { ignoreUnknownKeys = true; isLenient = true; coerceInputValues = true }

    /**
     * v0.171.0：顶层是否带 sites 数组（纯判断，不解析条目）。
     * SiteRepository 载入前用它区分"合法但空的订阅"与"非法订阅"：
     * 非法订阅（非 JSON、顶层无 sites）不得清空现有站源。
     */
    fun hasSitesArray(raw: String): Boolean {
        return runCatching {
            val clean = stripJsonComments(Base64Envelope.unwrap(raw).trim().removePrefix("\uFEFF"))
            val root = json.parseToJsonElement(clean).jsonObject
            root["sites"] is JsonArray
        }.getOrDefault(false)
    }

    /**
     * 1.5.7：一次解析同时产出配置与校验结果——validate 与 parseConfig
     * 原来各解析一遍（unwrap + 去注释 + 建 JsonObject + 逐条 toSiteConfig），
     * 订阅刷新每次白白解析两次。校验口径与原来一致，只有一处例外：
     * parses/flags/rules/ads 后半段解析抛异常时，旧 validate 已返回
     * hasSites=true，新版整体落默认（isJson=false）；两条路都会让刷新
     * 失败，只是报错文案从“没有 sites 数组”变成“不是合法 JSON”。
     * isJson 原文能否解析成 JSON 对象；hasSites 顶层有没有 sites 数组；
     * siteTotal 数组条目数；siteParsed 能解析成 SiteConfig 的条目数；
     * blankKey 能解析但 key 为空的条目数（这种连键都没有，没法展开也没法沿用）。
     * 注意：key 有但 api 为空的条目不算 invalid——展开时会失败，沿用旧站或记 failed。
     */
    data class ConfigParseResult(
        val config: TvBoxConfig,
        val validation: ConfigValidation,
    )

    fun parseConfigAndValidate(raw: String): ConfigParseResult {
        return try {
            // v0.11.6：订阅 JSON 可能是带 // 注释 / BOM 的宽松格式，先清洗
            // 1.4.24：先解 base64 信封（wmz），再按 JSON 解析
            val clean = stripJsonComments(Base64Envelope.unwrap(raw).trim().removePrefix("\uFEFF"))
            val root = json.parseToJsonElement(clean).jsonObject
            val sitesArr = root["sites"]?.asArray()
            var parsed = 0
            var blank = 0
            val sites = sitesArr.orEmpty().mapNotNull { el ->
                runCatching { el.jsonObject.toSiteConfig() }.onSuccess { sc ->
                    parsed++
                    if (sc.key.isBlank()) blank++
                }.getOrNull()
            }
            ConfigParseResult(
                config = TvBoxConfig(
                    sites = sites,
                    parses = root["parses"]?.asArray().orEmpty()
                        .mapNotNull { runCatching { it.jsonObject.toParseConfig() }.getOrNull() },
                    flags = root["flags"]?.asArray().orEmpty()
                        .mapNotNull { it.asStringOrNull() },
                    spider = root["spider"].asStringOrNull().orEmpty(),
                    rules = SniffRules.parseRules(root["rules"]),
                    ads = SniffRules.parseAds(root["ads"]),
                ),
                validation = ConfigValidation(
                    isJson = true,
                    hasSites = sitesArr is JsonArray,
                    siteTotal = sitesArr?.size ?: 0,
                    siteParsed = parsed,
                    blankKey = blank,
                ),
            )
        } catch (_: Exception) {
            ConfigParseResult(TvBoxConfig(), ConfigValidation())
        }
    }

    /** 解析订阅 JSON，失败（非 JSON / 顶层无 sites）返回空配置，不抛异常。 */
    fun parseConfig(raw: String): TvBoxConfig = parseConfigAndValidate(raw).config

    /**
     * v1.5.6：导入前校验——只读，不落盘。parseConfig 失败一律吞成空配置，
     * 调用方分不清"不是 JSON"还是"没 sites 数组"、也看不到多少条目被静默丢掉；
     * 校验先跑一遍，把这三件事定下来再决定展不展开。
     */
    data class ConfigValidation(
        val isJson: Boolean = false,
        val hasSites: Boolean = false,
        val siteTotal: Int = 0,
        val siteParsed: Int = 0,
        val blankKey: Int = 0,
    )

    fun validate(raw: String): ConfigValidation = parseConfigAndValidate(raw).validation

    /**
     * v0.43.0：多仓（子仓列表）解析。
     * 两种形态：
     * 1. JSON：{"urls":[{"name":"...","url":"..."}]}（小盒子系多仓；BOM 与行注释已清洗）。
     * 2. TXT：每行一个子仓，支持 url、name,url、name$url 三种写法。
     * 命中任一形态返回非空列表；否则返回 null，调用方继续走普通订阅解析。
     */
    fun parseWarehouse(raw: String): List<WarehouseEntry>? {
        // 1.4.24：先解 base64 信封（wmz），包着多仓 JSON 的也能认
        val clean = Base64Envelope.unwrap(raw).trim().removePrefix("\uFEFF")
        if (clean.isEmpty()) return null
        if (clean.startsWith("{")) {
            return runCatching {
                val root = json.parseToJsonElement(stripJsonComments(clean)).jsonObject
                // 带 sites 的是普通订阅，不是多仓
                if (!root["sites"].asArray().isNullOrEmpty()) return null
                root["urls"].asArray()
                    ?.mapNotNull { el ->
                        val o = el as? JsonObject ?: return@mapNotNull null
                        val url = o["url"].asStringOrNull().orEmpty().trim()
                        if (url.isEmpty()) return@mapNotNull null
                        WarehouseEntry(
                            name = o["name"].asStringOrNull().orEmpty().trim()
                                .ifBlank { hostOf(url) },
                            url = url,
                        )
                    }
                    ?.takeIf { it.isNotEmpty() }
            }.getOrNull()
        }
        val list = clean.lineSequence()
            .map { it.trim() }
            .filter { it.isNotEmpty() && !it.startsWith("//") && !it.startsWith("#") }
            .mapNotNull { line ->
                // v0.110.0：分隔符取 $ 与 , 中首次出现位置更靠左的；只含一种时退化为旧行为；
                // 两种都不含则整行当 URL（名字用域名兜底）。旧逻辑无条件优先 $，URL 查询串里
                // 带 $ 时会把有效子仓行切废（如 名字,http://host/x?a$b 会被整行丢弃）。
                val dollarAt = line.indexOf('$')
                val commaAt = line.indexOf(',')
                val sep: String? = when {
                    dollarAt >= 0 && (commaAt < 0 || dollarAt < commaAt) -> "\$"
                    commaAt >= 0 -> ","
                    else -> null
                }
                val name = if (sep == null) "" else line.substringBefore(sep).trim()
                val url = if (sep == null) line else line.substringAfter(sep).trim()
                if (!url.startsWith("http://") && !url.startsWith("https://")) {
                    return@mapNotNull null
                }
                WarehouseEntry(name = name.ifBlank { hostOf(url) }, url = url)
            }
            .toList()
        return list.takeIf { it.isNotEmpty() }
    }

    /** 子仓名称缺失时用域名兜底。 */
    private fun hostOf(url: String): String = runCatching {
        url.substringAfter("://").substringBefore("/").substringBefore(":")
    }.getOrDefault("子仓").ifBlank { "子仓" }

    /**
     * 去掉 JSON 中的 // 行注释和块注释（字符串内的不碰）。
     * 纯函数，可单测。
     */
    fun stripJsonComments(src: String): String {
        val out = StringBuilder(src.length)
        var i = 0
        var inStr = false
        var esc = false
        while (i < src.length) {
            val c = src[i]
            if (inStr) {
                out.append(c)
                if (esc) esc = false
                else if (c == '\\') esc = true
                else if (c == '"') inStr = false
                i++
            } else if (c == '"') {
                inStr = true
                out.append(c)
                i++
            } else if (c == '/' && i + 1 < src.length && src[i + 1] == '/') {
                while (i < src.length && src[i] != '\n') i++
            } else if (c == '/' && i + 1 < src.length && src[i + 1] == '*') {
                i += 2
                while (i + 1 < src.length && !(src[i] == '*' && src[i + 1] == '/')) i++
                i += 2
            } else {
                out.append(c)
                i++
            }
        }
        return out.toString()
    }

    private fun JsonObject.toSiteConfig(): SiteConfig = SiteConfig(
        key = this["key"].asStringOrNull().orEmpty(),
        name = this["name"].asStringOrNull().orEmpty(),
        type = this["type"].asIntOrNull() ?: 1,
        api = this["api"].asStringOrNull().orEmpty(),
        searchable = this["searchable"].asIntOrNull() ?: 1,
        quickSearch = this["quickSearch"].asIntOrNull() ?: 0,
        filterable = this["filterable"].asIntOrNull() ?: 0,
        ext = when (val e = this["ext"]) {
            // v0.11.3：ext 是对象时（如 csp_AppGet 的配置）序列化成 JSON 字符串保留，
            // 否则 spider.init 拿不到配置
            is JsonObject -> e.toString()
            is JsonArray -> e.toString()
            else -> e.asStringOrNull().orEmpty()
        },
        jar = this["jar"].asStringOrNull().orEmpty(),
        // 扩展字段"类型"：小说/漫画站用它标识（勿用 categories），规整化到 Site.typeLabel
        typeLabel = this["类型"].asStringOrNull().orEmpty(),
        // 内部字段：聚合搜索拼装配置时写入，spider 站定位 jar 用
        subUrl = this["subUrl"].asStringOrNull().orEmpty(),
        playUrl = this["playUrl"].asStringOrNull().orEmpty(),
        click = this["click"].asStringOrNull().orEmpty(),
        timeout = this["timeout"].asIntOrNull() ?: 0,
    )

    private fun JsonObject.toParseConfig(): ParseConfig {
        // 真实订阅里 ext 可能是字符串，也可能是对象 {"flag":[...],"header":{"User-Agent":"..."}}：
        // 对象形态拆成 header/flags 字段，ext 只保留字符串形态（对象形态时 ext 留空）。
        val extEl = this["ext"]
        var extStr = ""
        val flags = mutableListOf<String>()
        val header = mutableMapOf<String, String>()
        if (extEl is JsonObject) {
            when (val flagEl = extEl["flag"]) {
                is JsonArray -> flagEl.forEach {
                    (it as? JsonPrimitive)?.contentOrNull?.takeIf { s -> s.isNotBlank() }
                        ?.let { s -> flags += s }
                }
                is JsonPrimitive -> flagEl.contentOrNull?.takeIf { it.isNotBlank() }
                    ?.let { flags += it }
                else -> { /* JsonObject/JsonNull 等非常规形态忽略 */ }
            }
            (extEl["header"] as? JsonObject)?.entries?.forEach { (k, v) ->
                val value = (v as? JsonPrimitive)?.contentOrNull?.trim().orEmpty()
                if (k.isNotBlank() && value.isNotEmpty()) header[k] = value
            }
        } else {
            extStr = extEl.asStringOrNull().orEmpty()
        }
        return ParseConfig(
            name = this["name"].asStringOrNull().orEmpty(),
            url = this["url"].asStringOrNull().orEmpty(),
            type = this["type"].asIntOrNull() ?: 0,
            ext = extStr,
            header = header,
            flags = flags
        )
    }

    // ---- 容忍式取值 helpers ----

    private fun JsonElement?.asArray(): JsonArray? = this as? JsonArray

    /** 字符串 / 数字 / 布尔 统一转字符串；JsonNull 与缺失返回 null。 */
    private fun JsonElement?.asStringOrNull(): String? {
        val prim = (this as? JsonPrimitive) ?: return null
        if (prim is JsonNull) return null
        return prim.contentOrNull
    }

    /** 兼容 Int / "1" / true / 1.0 等写法。 */
    private fun JsonElement?.asIntOrNull(): Int? {
        val prim = (this as? JsonPrimitive) ?: return null
        if (prim is JsonNull) return null
        prim.intOrNull?.let { return it }
        prim.booleanOrNull?.let { return if (it) 1 else 0 }
        return prim.contentOrNull?.toDoubleOrNull()?.toInt()
    }
}
