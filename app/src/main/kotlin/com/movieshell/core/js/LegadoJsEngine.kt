package com.movieshell.core.js

import android.util.Log
import com.movieshell.core.log.LogBus
import com.movieshell.core.net.DEFAULT_UA_CHROME120
import com.movieshell.core.net.HttpClient
import com.movieshell.core.net.PageResult
import com.movieshell.core.net.buildSearchRequest
import com.movieshell.core.net.decodeBytes
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import org.jsoup.Jsoup
import org.jsoup.nodes.Element
import org.mozilla.javascript.ClassShutter
import org.mozilla.javascript.Context
import org.mozilla.javascript.ContextFactory
import org.mozilla.javascript.NativeArray
import org.mozilla.javascript.NativeJavaArray
import org.mozilla.javascript.NativeJavaObject
import org.mozilla.javascript.Scriptable
import org.mozilla.javascript.ScriptableObject
import org.mozilla.javascript.Undefined
import java.io.File
import java.nio.charset.Charset
import java.security.MessageDigest
import java.util.Base64
import java.util.concurrent.ConcurrentHashMap
import javax.crypto.Cipher
import javax.crypto.spec.IvParameterSpec
import javax.crypto.spec.SecretKeySpec

/**
 * v0.199.0：阅读式 JS 书源引擎。
 *
 * 为什么不用现成的 V8：视频源那套 isolate 只有异步宿主调用（MessagePort Promise），
 * 而阅读的 JS 是同步调 java.ajax 拿结果、同步改 result，两者模型不通，硬套要改写
 * 用户规则原文。阅读原生用的就是 Rhino（JVM 同步 JS 引擎），这里直接用同款，
 * 规则原文不用改就能跑。
 *
 * 安全：ClassShutter 只放行本包的桥类，脚本碰不到任意 Java 类；指令数上限防死循环；
 * 所有网络走共享 OkHttp 单例（带内存 CookieJar，与旧引擎同会话）。
 *
 * v1 范围：搜索/目录/正文三条链 + searchUrl JS + loginCheckJs + 源变量 + 正文/目录分页。
 * 不在 v1：发现页（书架无入口）、详情封面 JS（侠影不单独拉详情页）、jsLib、
 * WebView 验证（startBrowserAwait 走注入的 onVerifyRequested，数据层接 VerifyGate
 * 全屏 WebView 验证通道，见 VerifyGateDialog）。
 * 源变量落盘（filesDir/novel_source_vars.json），重启后重定向域名记忆仍在。
 *
 * 调用约束：Rhino 求值与 java.ajax 都是同步阻塞，调用方必须在 IO 线程
 * （NovelSourceEngine 的 JS 分支统一包 withContext(Dispatchers.IO)）。
 */
object LegadoJsEngine {

    private const val TAG = "LegadoJs"

    /**
     * v1.1.6 分层第 2 批：验证通道注入——core/js 不能依赖 data 层的 VerifyGate
     * （全屏 WebView 验证流程），由 App 启动时在数据层接上（XiaYingApp）。
     * 未接上时 startBrowserAwait 直接回空响应，与原验证失败路径一致。
     */
    data class JsVerifyResult(val html: String, val url: String, val cookieHeader: String)

    var onVerifyRequested: (suspend (url: String, title: String, ua: String?) -> JsVerifyResult?)? = null

    /** 单次求值指令上限（内容 JS 含上百条替换，放宽到 1000 万，死循环仍会被截停）。 */
    private const val INSTRUCTION_LIMIT = 10_000_000

    /** 源变量：源 key → 变量 JSON 字符串。 */
    object SourceVariableStore {
        private val vars = ConcurrentHashMap<String, String>()
        private var dir: File? = null
        private const val FILE_NAME = "novel_source_vars.json"

        /** v0.200.0：App 启动时注入 filesDir，落盘读回；未注入时只放内存。 */
        fun init(filesDir: File) {
            dir = filesDir
            runCatching {
                val f = File(filesDir, FILE_NAME)
                if (!f.exists()) return@runCatching
                val o = JSONObject(f.readText())
                o.keys().forEach { k -> vars[k] = o.optString(k) }
            }
        }

        fun get(key: String): String = vars[key].orEmpty()

        /** 值变了返回 true（供登录校验判断是否需要重取），并同步落盘。 */
        fun set(key: String, value: String): Boolean {
            if (vars[key] == value) return false
            vars[key] = value
            persist()
            return true
        }

        private fun persist() {
            val d = dir ?: return
            runCatching {
                val o = JSONObject()
                vars.forEach { (k, v) -> o.put(k, v) }
                File(d, FILE_NAME).writeText(o.toString())
            }
        }
    }

    /** 一次规则求值共享的可变状态（跟随单次搜索/目录/正文调用走，不跨调用）。 */
    class JsState(val sourceKey: String) {
        /** java.getString / setContent 操作的当前页面源码。 */
        var currentSrc: String = ""
        /** v1.5.8：当前 JSON 上下文（evalJsonField/evalJsonListRule/evalJsonRule 进入时设置，
         * 供 `java.getString('$.x')` 这类模板里读 JSON 字段；HTML 链路不设）。 */
        var currentJson: Any? = null
        var lastPage: PageResult? = null
        var baseUrl: String = ""
        var variableChanged: Boolean = false
        /** v1.2.25：java.put/get 的源内变量表（随心看/七猫/123读书的 searchUrl 与后续规则共用同一份；同一次搜索内有效）。 */
        val vars = ConcurrentHashMap<String, String>()
    }

    /** 规则求值的上下文。 */
    data class JsCtx(
        val source: JsRuleSource,
        val baseUrl: String,
        val bookName: String = "",
        val bookUrl: String = "",
        val bookAuthor: String = "",
        val chapterTitle: String = "",
        val chapterUrl: String = "",
        val keyword: String = "",
        val page: Int = 1,
    )

    /** 发给 JS 的响应包装：脚本里调 result.body() / result.url()。 */
    class StrResponse(private val bodyText: String, private val urlText: String, private val headers: Map<String, String> = emptyMap()) {
        fun body(): String = bodyText
        fun url(): String = urlText
        /** v1.2.25：取响应头（不区分大小写；123读书 java.post(...).header("Location") 用）。 */
        fun header(name: String): String =
            headers[name] ?: headers.entries.firstOrNull { it.key.equals(name, ignoreCase = true) }?.value.orEmpty()
    }

    /** book / chapter 的 JS 对象标记（求值时转成 NativeObject）。 */
    data class JsObj(val props: Map<String, String>)

    /** cookie 桥：清掉该地址 host 在 OkHttp Jar 与 WebView 里的 Cookie（验证重进用）。 */
    class CookieBridge {
        fun removeCookie(url: String) {
            HttpClient.clearCookies(url)
        }

        /** v1.2.25：阅读式 cookie.getCookie/setCookie（123读书正文规则读写 Cookie；getCookie 取整条头，setCookie 按头写回共享 Jar）。 */
        fun getCookie(url: String): String = HttpClient.getCookieHeader(url)

        fun setCookie(url: String, cookie: String) {
            HttpClient.putCookies(url, cookie)
        }
    }

    class SourceBridge(private val source: JsRuleSource, private val state: JsState) {
        /** v1.2.23：阅读式 `source.getKey()`（如读零零小说 searchUrl 的 `{{url=source.getKey(); ...}}`）。 */
        fun getKey(): String = source.key

        /** v1.2.25：阅读式 `source.bookSourceComment`——123读书把验证码 helper JS 存在注释里，规则 eval 它；没有就返回空串。 */
        fun getBookSourceComment(): String = source.bookSourceComment

        fun getVariable(): String = SourceVariableStore.get(source.key)
        fun setVariable(value: String) {
            if (SourceVariableStore.set(source.key, value)) state.variableChanged = true
        }
    }

    class CryptoBridge(transformation: String, keyStr: String, ivStr: String) {
        // JCE 里 PKCS7Padding 等价写法是 PKCS5Padding。
        private val realTransformation = transformation.replace("PKCS7Padding", "PKCS5Padding")
        private val keySpec = SecretKeySpec(keyStr.toByteArray(Charsets.UTF_8), "AES")
        private val ivSpec = IvParameterSpec(ivStr.toByteArray(Charsets.UTF_8))

        fun decryptStr(input: String): String = runCatching {
            val raw = runCatching { Base64.getDecoder().decode(input) }
                .getOrElse { input.toByteArray(Charsets.UTF_8) }
            val cipher = Cipher.getInstance(realTransformation)
            cipher.init(Cipher.DECRYPT_MODE, keySpec, ivSpec)
            String(cipher.doFinal(raw), Charsets.UTF_8)
        }.getOrDefault("")

        fun encryptStr(input: String): String = runCatching {
            val cipher = Cipher.getInstance(realTransformation)
            cipher.init(Cipher.ENCRYPT_MODE, keySpec, ivSpec)
            Base64.getEncoder().encodeToString(cipher.doFinal(input.toByteArray(Charsets.UTF_8)))
        }.getOrDefault("")
    }

    class JavaBridge(private val state: JsState, private val ua: String?) {
        private val client = HttpClient.defaultClient()

        /** 同步抓取，返回正文；同时记 lastPage（供 getStrResponse）。 */
        fun ajax(url: String): String {
            val page = fetchRaw(url) ?: return ""
            state.lastPage = page
            return page.body
        }

        fun getStrResponse(): StrResponse {
            val p = state.lastPage
            return if (p == null) StrResponse("", "") else StrResponse(p.body, p.url)
        }

        /** 在 currentSrc 上跑一条链式规则（正文 JS 里取 .page-content 用）。
         * v1.5.8：`$.` 开头的规则且当前有 JSON 上下文时，直接对 JSON 取值
         * （详情 intro 里 `java.getString('$.tag')` 即此形，HTML 链跑不到）。 */
        fun getString(rule: String): String {
            val r = rule.trim()
            if (r.startsWith("$.") && state.currentJson != null) {
                return LegadoJsEngine.jsonPathString(state.currentJson, r)
            }
            if (state.currentSrc.isBlank()) return ""
            val doc = Jsoup.parse(state.currentSrc, state.baseUrl)
            return evalChain(doc, state.baseUrl, rule) { _, _ -> null }.firstText()
        }

        fun setContent(content: String) {
            state.currentSrc = content
        }

        fun md5Encode(input: String): String {
            val digest = MessageDigest.getInstance("MD5").digest(input.toByteArray(Charsets.UTF_8))
            return digest.joinToString("") { "%02x".format(it) }
        }

        fun base64Decode(input: String): String = runCatching {
            String(Base64.getDecoder().decode(input), Charsets.UTF_8)
        }.getOrDefault("")

        fun createSymmetricCrypto(transformation: String, key: String, iv: String): CryptoBridge =
            CryptoBridge(transformation, key, iv)

        fun log(message: String) {
            Log.d(TAG, message)
        }

        fun toast(message: String) {
            Log.d(TAG, "toast: $message")
        }

        /**
         * v1.2.25：阅读式 java.put/get——源内变量表（随心看 `java.put('key',key)` 后
         * bookList 用 `java.get('key')` 取；七猫存 headers JSON 同理）。put 返回存入
         * 的值（七猫 searchUrl 把它拼进 `,{...}` 后缀）。
         */
        fun put(key: String, value: Any?): String {
            val stored = toJsString(value)
            state.vars[key] = stored
            return stored
        }

        fun get(key: String): String = state.vars[key].orEmpty()

        /** v1.2.25：阅读式 java.longToast——只记日志，不弹 Toast（searchUrl 求值在后台线程，弹 Toast 会扰民；规则只拿它当失败提示）。 */
        fun longToast(message: String) {
            Log.d(TAG, "longToast: $message")
        }

        /** v1.2.25：阅读式 java.encodeURI(str, charset)——123读书对 GBK 表单段逐段编码；charset 非法回落 UTF-8。 */
        fun encodeURI(input: String, charset: String = "UTF-8"): String = runCatching {
            java.net.URLEncoder.encode(input, charset)
        }.getOrElse {
            runCatching { java.net.URLEncoder.encode(input, "UTF-8") }.getOrDefault(input)
        }

        /** v1.2.25：阅读式 java.timeFormat——七猫把 update_time 时间戳转显示日期；秒/毫秒自判，输出 yyyy-MM-dd HH:mm。 */
        fun timeFormat(input: Any?): String {
            val millis = when (input) {
                is Number -> input.toLong()
                is String -> input.trim().toLongOrNull() ?: return input
                else -> return ""
            }
            val ms = if (millis < 100_000_000_000L) millis * 1000 else millis
            return runCatching {
                java.text.SimpleDateFormat("yyyy-MM-dd HH:mm", java.util.Locale.CHINA).format(java.util.Date(ms))
            }.getOrDefault("")
        }

        /**
         * v1.2.25：阅读式 java.post(url, body, headers)——123读书拿 302 的 Location
         * 头；不跟随跳转，响应头进 StrResponse.header()。headers 形参目前忽略
         * （该源传 {} 空对象）；失败返回空响应，规则按空结果处理。
         */
        fun post(url: String, body: String, headers: Any? = null): StrResponse {
            return runCatching {
                val noRedirect = client.newBuilder().followRedirects(false).followSslRedirects(false).build()
                val builder = Request.Builder()
                    .url(url)
                    .header("User-Agent", ua ?: DEFAULT_UA_CHROME120)
                    .header("Accept-Language", "zh-CN,zh;q=0.9")
                    .post(body.toRequestBody("application/x-www-form-urlencoded".toMediaType()))
                noRedirect.newCall(builder.build()).execute().use { resp ->
                    val bytes = resp.body?.bytes() ?: ByteArray(0)
                    val headerMap = resp.headers.toMultimap().mapValues { it.value.firstOrNull().orEmpty() }
                    StrResponse(decodeBytes(bytes), resp.request.url.toString(), headerMap)
                }
            }.getOrElse { StrResponse("", url) }
        }

        /** v1.2.25：阅读式 java.getCookie(url[, name])——123读书取指定 Cookie 值；不给名返回整条头。 */
        fun getCookie(url: String): String = getCookie(url, "")

        fun getCookie(url: String, name: String): String {
            val header = HttpClient.getCookieHeader(url)
            if (name.isBlank()) return header
            return header.split(";").map { it.trim() }
                .firstOrNull { it.startsWith("$name=") }?.substringAfter("=", "") ?: ""
        }

        /**
         * v1.2.25：阅读式 java.getVerificationCode——123读书验证码分支要用户输码；
         * 本版暂不接输入框 UI，返回空串走规则自己的重试（不让整条求值崩掉）。
         * 有验证码的搜索仍会失败，属已知缺口，不谎称已支持。
         */
        fun getVerificationCode(code: String): String {
            Log.d(TAG, "getVerificationCode 未接输入框，返回空串: $code")
            return ""
        }

        /**
         * v0.201.0：Cloudflare/WebView 验证——在 IO 线程挂起等用户在全屏
         * WebView 里完成验证（最长 180 秒），拿到 HTML 后把 Cookie 回写共享 Jar，
         * 返回验证后的响应；超时/取消返回空响应，规则求值按空结果处理。
         * v1.1.6：验证通道改走注入的 onVerifyRequested（core 不依赖 VerifyGate）。
         */
        fun startBrowserAwait(url: String, title: String): StrResponse {
            val verify = onVerifyRequested
            val result = if (verify == null) {
                null
            } else {
                runCatching {
                    kotlinx.coroutines.runBlocking { verify(url, title, ua) }
                }.getOrNull()
            } ?: return StrResponse("", url)
            if (result.cookieHeader.isNotBlank()) {
                HttpClient.putCookies(result.url, result.cookieHeader)
            }
            return StrResponse(result.html, result.url)
        }

        /** 按最后一次响应的落地 URL 重算 baseUrl（取 scheme://host/）。 */
        fun initUrl() {
            val u = state.lastPage?.url ?: return
            state.baseUrl = runCatching {
                val parsed = java.net.URL(u)
                "${parsed.protocol}://${parsed.host}/"
            }.getOrDefault(state.baseUrl)
        }

        /**
         * 原始请求：URL 可带 ,{...} 选项（方法/表单体/编码/附加头）。
         * 注意：表单体按原样发（JS 里已拼好 key/page，不做 {{}} 替换）。
         */
        fun fetchRaw(urlWithOptions: String): PageResult? {
            val req = buildSearchRequest(urlWithOptions, "")
            return runCatching {
                val builder = Request.Builder()
                    .url(req.url)
                    .header("User-Agent", ua ?: DEFAULT_UA_CHROME120)
                    .header("Accept-Language", "zh-CN,zh;q=0.9")
                req.headers.forEach { (k, v) -> builder.header(k, v) }
                if (req.method == "POST" && req.body != null) {
                    val charset = runCatching { Charset.forName(req.charsetName) }
                        .getOrDefault(Charsets.UTF_8)
                    builder.post(
                        req.body.toByteArray(charset)
                            .toRequestBody("application/x-www-form-urlencoded".toMediaType()),
                    )
                }
                client.newCall(builder.build()).execute().use { resp ->
                    if (!resp.isSuccessful) return null
                    val bytes = resp.body?.bytes() ?: return null
                    PageResult(
                        decodeBytes(bytes),
                        resp.request.url.toString(),
                    )
                }
            }.getOrNull()
        }
    }

    private val rhinoFactory = object : ContextFactory() {
        override fun observeInstructionCount(cx: Context, instructionCount: Int) {
            if (instructionCount > INSTRUCTION_LIMIT) throw Error("JS 规则执行超限")
        }
    }

    /** 求值一段 JS，bindings 按名进 scope；返回 Rhino 原生值（用 toJsString/toJsStringList 转）。 */
    fun evalScript(script: String, bindings: Map<String, Any?>, prelude: String = ""): Any? {
        if (script.isBlank()) return null
        val full = if (prelude.isBlank()) script else prelude + "\n" + script
        val cx = rhinoFactory.enterContext()
        try {
            cx.optimizationLevel = -1
            // v0.226.0：规则里 let 这类现代写法在默认语言版本下可能直接语法错误，
            // 整段求值失败又只记系统 Log，搜书就静默空；改走 ES6 并记进悬浮窗。
            cx.setLanguageVersion(Context.VERSION_ES6)
            cx.setClassShutter(ClassShutter { name ->
                name.startsWith("com.movieshell.core.js.") ||
                    // v1.1.8：桥类再按运行时真名放行一道——R8 改名后源码包名
                    // 对不上运行时名（v1.1.6 搬包漏 keep 的教训），::class.java.name
                    // 取的就是运行时的真名，混淆后也认得；只认这四个桥类，不放宽。
                    name == JavaBridge::class.java.name ||
                    name == SourceBridge::class.java.name ||
                    name == CookieBridge::class.java.name ||
                    name == StrResponse::class.java.name ||
                    name == "java.lang.String" || name == "java.lang.Integer" ||
                    name == "java.lang.Double" || name == "java.lang.Long" ||
                    name == "java.lang.Boolean"
            })
            cx.setInstructionObserverThreshold(50000)
            val scope = cx.initStandardObjects()
            // v0.231.0：绑定与求值同进 runCatching——之前绑定在 runCatching 外，
            // Java 数组进 scope 时 Rhino 包成 NativeJavaArray，成员查找走到
            // java.lang.Object，正撞 ClassShutter 禁令，999 目录下一页 JS
            //（result = arrayOf(stage1)）直接崩 App；数组/列表一律转 JS
            // 原生数组，绑定再出问题也只记日志不崩。
            return runCatching {
                bindings.forEach { (k, v) ->
                    if (v == null) return@forEach
                    val jsValue = when (v) {
                        is JsObj -> {
                            val o = cx.newObject(scope)
                            v.props.forEach { (pk, pv) -> ScriptableObject.putProperty(o, pk, pv) }
                            o
                        }
                        is Array<*> -> {
                            val arr = cx.newArray(scope, v.size)
                            v.forEachIndexed { i, e -> ScriptableObject.putProperty(arr, i, e) }
                            arr
                        }
                        is List<*> -> {
                            val arr = cx.newArray(scope, v.size)
                            v.forEachIndexed { i, e -> ScriptableObject.putProperty(arr, i, e) }
                            arr
                        }
                        else -> Context.javaToJS(v, scope)
                    }
                    ScriptableObject.putProperty(scope, k, jsValue)
                }
                cx.evaluateString(scope, full, "rule", 1, null)
            }
                .onFailure { LogBus.w(TAG, "JS 求值失败: ${it.message}") }
                .getOrNull()
        } finally {
            Context.exit()
        }
    }

    /**
     * v0.200.0：jsLib 前置代码（内联形式；URL 形式暂不支持，返回空）。
     * v1.3.33：URL 形式不是在这里静默丢掉就算了——保存/探活入口
     * （见 [isJsLibUrl]）在写盘前就明确拒绝并提示；这里仍返回空串兜底，
     * 是最后一道防线（老书源里已有的 URL jsLib 不会悄悄当代码执行，
     * 只是不生效，保存时再被挡下来改掉）。
     */
    fun jsLibPrelude(source: JsRuleSource): String {
        val lib = source.jsLib
        return if (isJsLibUrl(lib)) "" else lib
    }

    /**
     * v1.3.33：jsLib 是不是 URL 形式（纯函数，可单测）。jsLibPrelude() 是
     * 同步函数，里面不能加网络请求拉 URL；URL 形式的 jsLib 必须在保存/
     * 探活时由调用方校验并明确拒绝（“jsLib 暂不支持 URL，请贴内联代码”），
     * 不许静默丢弃——用户照阅读习惯填 URL 后共享库悄悄失效，排障无从下手。
     */
    fun isJsLibUrl(lib: String): Boolean {
        val v = lib.trimStart()
        return v.startsWith("http://", ignoreCase = true) ||
            v.startsWith("https://", ignoreCase = true)
    }

    /** 内部求值统一入口：自动带 jsLib 前置代码。 */
    private fun evalJs(script: String, ctx: JsCtx, state: JsState, result: Any?, src: String): Any? =
        evalScript(script, bindings(ctx, state, result, src), jsLibPrelude(ctx.source))

    /**
     * v0.200.0：规则里的 {{book.name}} / {{book.bookUrl}} / {{book.author}} /
     * {{chapter.title}} / {{chapter.url}} / {{title}} 模板替换（阅读式写法，如封面 JS）。
     * 只替换规则字符串本身，不碰求值产出的正文。
     */
    fun substituteTemplates(rule: String, ctx: JsCtx): String {
        if (!rule.contains("{{")) return rule
        return rule.replace("{{book.name}}", ctx.bookName)
            .replace("{{book.bookUrl}}", ctx.bookUrl)
            .replace("{{book.author}}", ctx.bookAuthor)
            .replace("{{chapter.title}}", ctx.chapterTitle)
            .replace("{{chapter.url}}", ctx.chapterUrl)
            .replace("{{title}}", ctx.chapterTitle)
    }

    /** 一次求值的绑定表：result/src/baseUrl/java/source/cookie/title/book/chapter/key/page。 */
    fun bindings(ctx: JsCtx, state: JsState, result: Any?, src: String): Map<String, Any?> {
        val map = mutableMapOf<String, Any?>(
            "baseUrl" to ctx.baseUrl,
            "source" to SourceBridge(ctx.source, state),
            "cookie" to CookieBridge(),
            "java" to JavaBridge(state, ctx.source.headerUa.ifBlank { null }),
            "src" to src,
            "title" to ctx.chapterTitle,
            "key" to ctx.keyword,
            "page" to ctx.page,
            "book" to JsObj(
                mapOf(
                    "name" to ctx.bookName,
                    "bookUrl" to ctx.bookUrl,
                    "author" to ctx.bookAuthor,
                ),
            ),
            "chapter" to JsObj(
                mapOf(
                    "title" to ctx.chapterTitle,
                    "url" to ctx.chapterUrl,
                ),
            ),
        )
        if (result != null) map["result"] = result
        return map
    }

    fun toJsString(value: Any?): String = when (value) {
        null, is Undefined -> ""
        is String -> value
        is Number -> if (value is Double && value == kotlin.math.floor(value)) {
            value.toLong().toString()
        } else {
            value.toString()
        }
        is Boolean -> value.toString()
        is NativeJavaObject -> toJsString(value.unwrap())
        is NativeArray -> toJsStringList(value).joinToString(",")
        is NativeJavaArray -> toJsStringList(value).joinToString(",")
        else -> value.toString()
    }

    fun toJsStringList(value: Any?): List<String> = when (value) {
        null, is Undefined -> emptyList()
        is String -> listOf(value)
        is NativeArray, is NativeJavaArray -> {
            val arr = value as Scriptable
            val len = (ScriptableObject.getProperty(arr, "length") as? Number)?.toLong() ?: 0L
            (0 until len).mapNotNull { i ->
                val v = arr.get(i.toInt(), arr)
                if (v === Scriptable.NOT_FOUND) null else toJsString(v)
            }
        }
        is NativeJavaObject -> toJsStringList(value.unwrap())
        is Array<*> -> value.map { toJsString(it) }
        is List<*> -> value.map { toJsString(it) }
        else -> listOf(toJsString(value))
    }

    /** 拆 <js> 前缀：返回（JS 代码？，余下规则）。 */
    fun splitJsPrefix(rule: String): Pair<String?, String> {
        val t = rule.trim()
        if (!t.startsWith("<js>")) return null to rule
        val end = t.indexOf("</js>")
        if (end < 0) return t.removePrefix("<js>") to ""
        return t.substring(4, end) to t.substring(end + 5)
    }

    /** 链式求值结果：元素列 / 文本列 / 单文本。 */
    sealed interface ChainResult {
        fun firstText(): String
        fun allTexts(): List<String>
        fun elems(): List<Element>
    }

    private data class Elems(val list: List<Element>) : ChainResult {
        override fun firstText(): String = list.firstOrNull()?.text().orEmpty()
        override fun allTexts(): List<String> = list.map { it.text() }
        override fun elems(): List<Element> = list
    }

    private data class Texts(val list: List<String>) : ChainResult {
        override fun firstText(): String = list.firstOrNull().orEmpty()
        override fun allTexts(): List<String> = list
        override fun elems(): List<Element> = emptyList()
    }

    /**
     * 链式规则求值（阅读 CSS 链子集，够 999 用）：
     * - 段与段之间用 @ 分隔；段可以是 CSS 选择器、tag.xxx、纯数字下标、!N 排除下标、
     *   末尾 .N 下标（如 .info.0、ul.list.0）、text/html/属性名；
     * - 段尾带 !N 表示去掉第 N 个（如 tag.a!0）；
     * - @js: 段：把当前值交给 JS（文本列多值时交数组，单值交字符串），返回新值；
     * - 规则整体可带 ## 正则替换链（先去尾部 ###，再按 base + 正则/替换成对切分，
     *   落单的正则按删除处理）；
     * - base 为空时用根元素的整页 HTML 作正则输入（详情作者那种 ##正则##$1 规则）。
     */
    fun evalChain(
        root: Element,
        pageUrl: String,
        rule: String,
        jsEval: (script: String, input: Any?) -> Any?,
    ): ChainResult {
        var r = rule.trim()
        if (r.isEmpty()) return Texts(emptyList())
        if (r.length > 3 && r.endsWith("###")) r = r.dropLast(3)
        val hashParts = r.split("##")
        val base = hashParts[0]
        val transforms = hashParts.drop(1)
        var result: ChainResult = if (base.contains("&&") && !base.contains("@js:")) {
            val parts = base.split("&&").map { evalChainBase(root, pageUrl, it.trim(), jsEval) }
            Texts(listOf(parts.joinToString("") { it.firstText() }))
        } else {
            evalChainBase(root, pageUrl, base, jsEval)
        }
        var i = 0
        while (i < transforms.size) {
            val regex = transforms[i]
            val replacement = transforms.getOrNull(i + 1).orEmpty()
            if (regex.isNotEmpty()) {
                result = when (result) {
                    is Texts -> Texts(result.list.map { applyRegex(it, regex, replacement) })
                    is Elems -> Texts(result.list.map { applyRegex(it.text(), regex, replacement) })
                }
            }
            i += 2
        }
        return result
    }

    /**
     * ## 替换链语义（按 999 全部用例反推）：
     * - 替换含 $N 引用时：取首次匹配并展开分组（如作者 ##作者：(.*)<br />##$1、页码 ##_(\d+)/##$1）；
     * - 替换不含 $N 时：全局替换（如简介的空白转 <br />）；
     * - 落单的正则（无替换）：按删除处理（如字数 ##字数：）。
     * 正则写坏时原样返回，不炸掉整条规则。
     */
    private fun applyRegex(text: String, regex: String, replacement: String): String {
        if (regex.isEmpty()) return text
        return runCatching {
            val re = Regex(regex)
            if (Regex("\\$\\d").containsMatchIn(replacement)) {
                val m = re.find(text) ?: return ""
                Regex("\\$(\\d+)").replace(replacement) { mr ->
                    val idx = mr.groupValues[1].toIntOrNull() ?: 0
                    if (idx < m.groupValues.size) m.groupValues[idx] else ""
                }
            } else {
                re.replace(text) { replacement }
            }
        }.getOrDefault(text)
    }

    private val ATTR_NAME_RE = Regex("^[A-Za-z_][A-Za-z0-9_:-]*$")

    private fun evalChainBase(
        root: Element,
        pageUrl: String,
        part: String,
        jsEval: (script: String, input: Any?) -> Any?,
    ): ChainResult {
        if (part.isBlank()) return Texts(listOf(root.outerHtml()))
        var current: ChainResult = Elems(listOf(root))
        // v1.2.26：按 @ 切段时，<js>…</js> 块里的 @ 不切（脚本里可能有 @）。
        val segs = splitChainSegments(part)
        var si = 0
        while (si < segs.size) {
            val segRaw = segs[si]
            si++
            var seg = segRaw.trim()
            if (seg.isEmpty()) continue
            // v0.294.55：js: 段吃掉余下全部文本（Legado 语义）——脚本里自带 @ 时不再被切碎。
            if (seg.startsWith("js:") && si < segs.size) {
                seg = (listOf(segRaw) + segs.subList(si, segs.size)).joinToString("@").trim()
                si = segs.size
            }
            current = when {
                seg == "text" -> when (current) {
                    is Elems -> Texts(current.list.map { it.text() })
                    is Texts -> current
                }
                seg == "html" -> when (current) {
                    is Elems -> Texts(current.list.map { it.html() })
                    is Texts -> current
                }
                // 属性段：href/src 做绝对地址补全；其它属性名直取。
                // 注意：带横杠的 class 选择器（如 .chapter-list）以 . 开头，不算属性，
                // 只有 data- 开头或不含选择器字符的带横杠词才算属性。
                seg == "href" || seg == "src" || seg == "title" || seg == "alt" ||
                    seg == "content" || seg == "value" || seg.startsWith("data-") ||
                    (seg.contains("-") && !seg.startsWith(".") && !seg.contains(".") &&
                        !seg.contains("#") && !seg.contains("[") && !seg.contains(" ") &&
                        !seg.contains(">")) -> when (current) {
                    is Elems -> Texts(
                        current.list.map {
                            val v = it.attr(seg).trim()
                            if (seg == "href" || seg == "src") absolutize(pageUrl, v) else v
                        },
                    )
                    is Texts -> current
                }
                seg.startsWith("js:") -> {
                    val script = seg.removePrefix("js:")
                    val input: Any? = when (current) {
                        is Texts -> if (current.list.size == 1) current.list[0] else current.list.toTypedArray()
                        is Elems -> current.list.map { it.outerHtml() }.toTypedArray()
                    }
                    val out = jsEval(script, input)
                    when (out) {
                        null -> Texts(emptyList())
                        else -> {
                            val list = toJsStringList(out)
                            Texts(list)
                        }
                    }
                }
                seg.all { it.isDigit() } -> {
                    val idx = seg.toIntOrNull() ?: 0
                    when (current) {
                        is Elems -> Elems(listOfNotNull(current.list.getOrNull(idx)))
                        is Texts -> Texts(listOfNotNull(current.list.getOrNull(idx)))
                    }
                }
                seg.matches(Regex("^(.*)!(\\d+)$")) -> {
                    val m = Regex("^(.*)!(\\d+)$").find(seg)!!
                    val drop = m.groupValues[2].toIntOrNull() ?: 0
                    val selected = selectSegment(current, m.groupValues[1])
                    when (selected) {
                        is Elems -> Elems(selected.list.filterIndexed { i, _ -> i != drop })
                        is Texts -> Texts(selected.list.filterIndexed { i, _ -> i != drop })
                    }
                }
                seg.matches(Regex("^(.*)\\.(\\d+)$")) -> {
                    val m = Regex("^(.*)\\.(\\d+)$").find(seg)!!
                    val idx = m.groupValues[2].toIntOrNull() ?: 0
                    val selected = selectSegment(current, m.groupValues[1])
                    when (selected) {
                        is Elems -> Elems(listOfNotNull(selected.list.getOrNull(idx)))
                        is Texts -> Texts(listOfNotNull(selected.list.getOrNull(idx)))
                    }
                }
                // v0.294.55：元素上真实存在的属性一律按属性取（onclick、data_id、aria 等），
                // 如阅友小说 bookUrl「@onclick@js:…」——原来 onclick 被当 CSS 选 <onclick> 标签，取空后整条结果被丢弃。
                current is Elems && ATTR_NAME_RE.matches(seg) &&
                    current.list.any { it.hasAttr(seg) } -> Texts(
                    current.list.map {
                        val v = it.attr(seg).trim()
                        if (seg == "href" || seg == "src") absolutize(pageUrl, v) else v
                    },
                )
                // v1.2.26：段内 <js>（如 href<js>…</js>）——<js> 不在段首时 splitJsPrefix 够不着，
                // 此前整段被当成 CSS 选，抛错 → 章节地址全空。先按段首取属性/文本，再把值逐个交给 JS。
                seg.contains("<js>") && seg.contains("</js>") -> {
                    val pre = seg.substringBefore("<js>").trim()
                    val script = seg.substringAfter("<js>").substringBefore("</js>")
                    val post = seg.substringAfter("</js>").trim()
                    if (post.isNotEmpty()) {
                        selectSegment(current, seg, pageUrl)
                    } else {
                        val values: List<String> = when (current) {
                            is Texts -> current.list
                            is Elems -> when (pre) {
                                "", "text" -> current.list.map { it.text() }
                                "html" -> current.list.map { it.html() }
                                else -> current.list.map {
                                    val v = it.attr(pre).trim()
                                    if (pre == "href" || pre == "src") absolutize(pageUrl, v) else v
                                }
                            }
                        }
                        Texts(values.map { v -> toJsString(jsEval(script, v)) })
                    }
                }
                else -> selectSegment(current, seg, pageUrl)
            }
        }
        return current
    }

    /** 按 @ 切链段，但 <js>…</js> 块里的 @ 不切。
     * v1.2.27 #665：XPath 属性谓词里的 @ 也不切——[@id="list"] 一段里的 @ 若被当成分隔符，
     * 规则会从 @id 处被切成两截，前段转 CSS 失败、整条规则选空（449 测 1 败的根因）。
     * 只有方括号外、引号外的 @ 才是链段分隔符；末尾 /@href 那种 @ 在括号外，照常切分。 */
    private fun splitChainSegments(part: String): List<String> {
        val out = mutableListOf<String>()
        val cur = StringBuilder()
        var i = 0
        var inJs = false
        var depth = 0
        var quote = '\u0000'
        while (i < part.length) {
            if (!inJs && part.startsWith("<js>", i)) {
                inJs = true
                cur.append("<js>")
                i += 4
                continue
            }
            if (inJs && part.startsWith("</js>", i)) {
                inJs = false
                cur.append("</js>")
                i += 5
                continue
            }
            val c = part[i]
            if (!inJs) {
                if (quote != '\u0000') {
                    cur.append(c)
                    if (c == quote) quote = '\u0000'
                    i++
                    continue
                }
                if (c == '"' || c == '\'') {
                    quote = c
                    cur.append(c)
                    i++
                    continue
                }
                if (c == '[') depth++
                if (c == ']' && depth > 0) depth--
            }
            if (c == '@' && !inJs && depth == 0) {
                out.add(cur.toString())
                cur.clear()
                i++
                continue
            }
            cur.append(c)
            i++
        }
        out.add(cur.toString())
        return out
    }

    /**
     * v1.2.26：XPath 选段转 CSS。
     * 引擎此前只会 Jsoup CSS，// 开头的规则一律选空——黑岩 chapterList //li[span]/a、
     * tocUrl //a[text()="开始阅读"]/@href 全是 XPath，目录兜底抓对了页也解析出 0 章。
     * 只转常见形状，转不了返回 null（调用方用原规则，行为与之前一致，不引入新失败）。
     * 支持：//tag、/ 与 // 步进（> 与后代）、[@attr="v"]、[@attr]、[N]（:nth-of-type，* 步进用 :nth-child）、
     * [子元素]（:has）、[text()="v"]（:containsOwn）、[contains(text(),"v")]（:contains）、
     * [position()>N]/[position()>=N]（:nth-of-type(n+…)）、[position()<N]/[position()<=N]（:lt，见下）、
     * following-sibling::X（~ X）。不支持：..、last()、||、<js>、其它轴与函数。
     * 注意：[N] 与 position() 绝不能用 :eq/:gt（Jsoup 里它们按全部兄弟序号算，dt/dd 混排时选空，
     * #664 实证）；[position()<N]/[position()<=N] 因 Jsoup 1.17.2 不支持 -n+b 形式只能保留 :lt，
     * 同标签兄弟节点时正确，混排时是已知局限。
     */
    fun xpathToCss(selector: String): String? {
        var s = selector.trim()
        if (!s.startsWith("//") && !s.startsWith("/")) return null
        if (s.contains("<js>") || s.contains("||") || s.contains("..")) return null
        while (s.endsWith("/")) s = s.dropLast(1)
        if (s.isEmpty()) return null
        // 按步进切分（/ 与 //），方括号与引号里的 / 不切。
        val steps = mutableListOf<String>()
        val combs = mutableListOf<String>()
        var i = if (s.startsWith("//")) 2 else 1
        var comb = ""
        val cur = StringBuilder()
        var depth = 0
        var quote = '\u0000'
        while (i < s.length) {
            val c = s[i]
            when {
                quote != '\u0000' -> {
                    cur.append(c)
                    if (c == quote) quote = '\u0000'
                }
                c == '"' || c == '\'' -> {
                    quote = c
                    cur.append(c)
                }
                c == '[' -> {
                    depth++
                    cur.append(c)
                }
                c == ']' -> {
                    depth--
                    cur.append(c)
                }
                c == '/' && depth == 0 -> {
                    steps.add(cur.toString())
                    combs.add(comb)
                    cur.clear()
                    if (i + 1 < s.length && s[i + 1] == '/') {
                        comb = " "
                        i++
                    } else {
                        comb = " > "
                    }
                }
                else -> cur.append(c)
            }
            i++
        }
        steps.add(cur.toString())
        combs.add(comb)
        val out = StringBuilder()
        for (k in steps.indices) {
            val converted = convertXpathStep(steps[k]) ?: return null
            if (k == 0) {
                out.append(converted.first)
            } else {
                out.append(if (converted.second) " ~ " else combs[k])
                out.append(converted.first)
            }
        }
        val css = out.toString().trim()
        return css.ifBlank { null }
    }

    /** 转单步 XPath：返回（CSS 选段，是否 following-sibling 步）。 */
    private fun convertXpathStep(step: String): Pair<String, Boolean>? {
        var rest = step.trim()
        if (rest.isEmpty()) return null
        var sibling = false
        if (rest.startsWith("following-sibling::")) {
            sibling = true
            rest = rest.removePrefix("following-sibling::")
        }
        if (rest == ".." || rest.contains("::")) return null
        val bracket = rest.indexOf('[')
        val tag = if (bracket < 0) rest else rest.substring(0, bracket)
        val preds = if (bracket < 0) "" else rest.substring(bracket)
        val base = when {
            tag == "*" -> ""
            tag.matches(Regex("[A-Za-z_][A-Za-z0-9_-]*")) -> tag
            else -> return null
        }
        val sb = StringBuilder(base)
        var j = 0
        while (j < preds.length) {
            if (preds[j] != '[') return null
            var k = j + 1
            var d = 1
            var q = '\u0000'
            while (k < preds.length && d > 0) {
                val ch = preds[k]
                if (q != '\u0000') {
                    if (ch == q) q = '\u0000'
                } else {
                    when (ch) {
                        '"', '\'' -> q = ch
                        '[' -> d++
                        ']' -> d--
                    }
                }
                k++
            }
            if (d != 0) return null
            sb.append(convertXpathPredicate(preds.substring(j + 1, k - 1), tag) ?: return null)
            j = k
        }
        return sb.toString() to sibling
    }

    /**
     * 转单个 XPath 谓词为 CSS 伪类 / 属性选择器。
     * tag 为当前步进的标签名（"*" 或具体标签）：XPath 的 [N] / position() 是“同标签兄弟里的第几个”，
     * Jsoup 的 :eq/:gt/:lt 却是“全部兄弟里的序号”，混排兄弟节点（dt/dd 交错）时直接选空，
     * 所以序号类谓词一律用 :nth-of-type（* 步进用 :nth-child）。
     */
    private fun convertXpathPredicate(inner: String, tag: String): String? {
        val p = inner.trim()
        // 同标签第 N 个（XPath [N] 从 1 计）；* 步进是“任意标签第 N 个孩子”。
        val nth = if (tag == "*") "nth-child" else "nth-of-type"
        if (p.matches(Regex("\\d+"))) {
            val n = p.toIntOrNull() ?: return null
            if (n < 1) return null
            return ":$nth($n)"
        }
        if (p.startsWith("@")) {
            val m = Regex("^@([A-Za-z_][A-Za-z0-9_:.\\-]*)(\\s*=\\s*([\"'])(.*)\\3)?$").find(p)
                ?: return null
            val attr = m.groupValues[1]
            if (m.groupValues[2].isEmpty()) return "[$attr]"
            val value = m.groupValues[4]
            if (value.contains('"') || value.contains('\'')) return null
            return "[$attr=\"$value\"]"
        }
        if (p.startsWith("text()")) {
            val m = Regex("^text\\(\\)\\s*=\\s*([\"'])(.*)\\1$").find(p) ?: return null
            val v = m.groupValues[2]
            if (v.isEmpty() || v.contains(")") || v.contains("\"") || v.contains("'")) return null
            return ":containsOwn($v)"
        }
        if (p.startsWith("contains(")) {
            val m = Regex("^contains\\(text\\(\\)\\s*,\\s*([\"'])(.*)\\1\\)$").find(p)
                ?: return null
            val v = m.groupValues[2]
            if (v.isEmpty() || v.contains(")") || v.contains("\"") || v.contains("'")) return null
            return ":contains($v)"
        }
        if (p.startsWith("position()")) {
            val m = Regex("^position\\(\\)\\s*(>=|<=|>|<)\\s*(\\d+)$").find(p) ?: return null
            val n = m.groupValues[2].toIntOrNull() ?: return null
            return when (m.groupValues[1]) {
                ">" -> ":$nth(n+${n + 1})"
                ">=" -> ":$nth(n+$n)"
                // Jsoup 1.17.2 实测：:nth-of-type(-n+N) 会被当成 n+N（取后段），负系数形式不可用；
                // < / <= 只能保留 :lt（兄弟序号），同标签兄弟节点时与 XPath 一致，混排时是已知局限。
                "<" -> ":lt(${n - 1})"
                "<=" -> ":lt($n)"
                else -> null
            }
        }
        if (p.matches(Regex("[A-Za-z_][A-Za-z0-9_-]*"))) return ":has($p)"
        return null
    }

    /** 选择器段：tag.xxx 按标签名，其余按 CSS；对文本列的选择器段直接判空。 */
    private fun selectSegment(current: ChainResult, seg: String, pageUrl: String = ""): ChainResult {
        if (current !is Elems) return Texts(emptyList())
        // v1.5.8：`class.xxx` 是阅读式类选择器简写，按 `.xxx` 处理（起点原版 bookList 即此形）。
        val raw = when {
            seg.startsWith("tag.") -> seg.removePrefix("tag.")
            seg.startsWith("class.") -> "." + seg.removePrefix("class.")
            else -> seg
        }
        if (raw.isBlank()) return current
        // v1.2.26：// 开头的 XPath 段先转 CSS（Jsoup 选 XPath 直接抛错，整段判空）。
        val css = if (raw.trimStart().startsWith("/")) xpathToCss(raw) ?: raw else raw
        if (css.isBlank()) return current
        val found = current.list.flatMap { el ->
            runCatching { el.select(css).toList() }.getOrDefault(emptyList())
        }
        return Elems(found)
    }

    /** 绝对地址补全（href/src 用；属性段在 evalChainBase 里直接处理，见下）。 */
    private fun absolutize(pageUrl: String, href: String): String {
        if (href.isBlank()) return ""
        if (href.startsWith("http://") || href.startsWith("https://")) return href
        return runCatching {
            java.net.URL(java.net.URL(pageUrl), href).toString()
        }.getOrDefault(href)
    }

    /**
     * 文本规则求值（字段级）：支持 <js> 前缀 + 余下链/JSON 路径。
     * root 为元素或整页 Document；pageUrl 用于补全相对地址。
     */
    fun evalTextRule(
        root: Element,
        pageUrl: String,
        rule: String,
        ctx: JsCtx,
        state: JsState,
    ): String {
        if (rule.isBlank()) return ""
        // v1.5.9（TA P2-10）：JsState 随源复用——JSON 求值后走 HTML 规则时
        // java.getString('$.x') 会读到上一次 JSON 的字段；HTML 入口先清掉。
        state.currentJson = null
        // v1.5.8：纯 `{{...}}` 模板规则（不含 `{$.`、不含 @ 链）：直接求值返回
        // （如目录 chapterUrl 的 `{{baseUrl.match(...)}}` 模板）。
        // v1.5.9（TA P3-3）：`<js>` 段里的 `{{` 是 JS 代码花括号，不是模板块——
        // 短路会把代码块边界算错，`<js>` 规则不走这条。
        val t0 = substituteTemplates(rule.trim(), ctx)
        if (t0.contains("{{") && !t0.contains("{$.") && !t0.contains("@") && !t0.contains("<js>")) {
            val (sub, any, _) = evalCurlyBlocks(t0, root.outerHtml(), ctx, state, "")
            if (any && !sub.contains("{{")) return sub
        }
        val (js, rest) = splitJsPrefix(substituteTemplates(rule, ctx))
        if (js != null) {
            val out = evalJs(
                js,
                ctx,
                state,
                result = root.outerHtml(),
                src = root.outerHtml(),
            )
            val s = toJsString(out)
            if (rest.isBlank()) return s
            if (rest.trimStart().startsWith("$.")) return evalJsonPath(s, rest.trim())
            val doc = Jsoup.parse(s, pageUrl)
            return evalChain(doc, pageUrl, rest) { script, input ->
                evalJs(script, ctx, state, result = input, src = s)
            }.firstText()
        }
        return evalChain(root, pageUrl, rule) { script, input ->
            evalJs(script, ctx, state, result = input, src = "")
        }.firstText()
    }

    /** 列表规则求值（bookList/chapterList）：<js> 前缀先跑，余下按 CSS 链取元素列。 */
    fun evalListRule(
        html: String,
        pageUrl: String,
        rule: String,
        ctx: JsCtx,
        state: JsState,
    ): List<Element> {
        // v1.5.9（TA P2-10）：同 evalTextRule，HTML 列表入口先清 currentJson。
        state.currentJson = null
        var h = html
        var r = substituteTemplates(rule.trim(), ctx)
        val (js, rest) = splitJsPrefix(r)
        if (js != null) {
            val out = evalJs(js, ctx, state, result = h, src = h)
            h = toJsString(out)
            r = rest
        }
        if (r.isBlank()) return emptyList()
        val doc = Jsoup.parse(h, pageUrl)
        return evalChain(doc, pageUrl, r) { script, input ->
            evalJs(script, ctx, state, result = input, src = h)
        }.elems()
    }

    /** JSON 路径（$.a.b[0].c 形式，供封面那种 JS 后接 JSON 路径的规则）。 */
    fun evalJsonPath(json: String, path: String): String {
        if (json.isBlank() || path.isBlank()) return ""
        return runCatching {
            var cur: Any? = JSONObject(json)
            val clean = path.trim().removePrefix("$.").removePrefix("$")
            for (token in clean.split(".")) {
                if (token.isBlank()) continue
                val key = token.substringBefore("[")
                val indexes = Regex("\\[(\\d+)\\]").findAll(token).map { it.groupValues[1].toInt() }.toList()
                if (key.isNotEmpty()) {
                    cur = when (cur) {
                        is JSONObject -> if (cur.has(key)) cur.get(key) else return ""
                        is Map<*, *> -> cur[key] ?: return ""
                        else -> return ""
                    }
                }
                for (idx in indexes) {
                    cur = when (cur) {
                        is org.json.JSONArray -> if (idx < cur.length()) cur.get(idx) else return ""
                        is List<*> -> cur.getOrNull(idx) ?: return ""
                        else -> return ""
                    }
                }
            }
            when (cur) {
                null, JSONObject.NULL -> ""
                is String -> cur
                else -> cur.toString()
            }
        }.getOrDefault("")
    }

    /**
     * v1.2.28：JSON 路径规则拆分（对标阅读 AnalyzeRule.getString）：
     * `$.a.b[0].c` 或 `$.a.b@js:<表达式>` → (JSON 路径, @js: 表达式?)；
     * 不是 `$.` 开头返回 null。@js: 在 JSON 路径段里不可能出现，
     * 直接取首次出现处切分即可。
     */
    fun splitJsonRule(rule: String): Pair<String, String?>? {
        val r = rule.trim()
        if (!r.startsWith("$.")) return null
        val jsIdx = r.indexOf("@js:")
        return if (jsIdx >= 0) r.substring(0, jsIdx).trim() to r.substring(jsIdx + 4)
        else r to null
    }

    /**
     * v1.2.28：JSON 路径正文/字段规则求值（对标阅读 AnalyzeRule.getString）：
     * 先按 JSON 路径对响应体求值（org.json 解码把 `\r` 转义还原成真实回车），
     * 再把 @js: 后缀当表达式跑 Rhino（result=路径取值）。
     * 不是 JSON 路径规则返回 null（调用方走原有 CSS 链）；是则返回求值结果
     * （路径取不到返回 ""）。黑岩 #破冰实证：规则
     * `$.chapter.htmlContent@js:result?result:'付费章节，换源阅读'` 以前走
     * extractContent，Jsoup 对 `$` 开头的选择器直接抛错返回空串，
     * 再回退 readabilityText 对原始 JSON 文本提字，`\r` 转义以字面量漏上屏。
     */
    fun evalJsonRule(body: String, rule: String, ctx: JsCtx, state: JsState): String? {
        state.currentJson = parseJson(body)
        val split = splitJsonRule(substituteTemplates(rule, ctx)) ?: return null
        var value = evalJsonPath(body, split.first)
        val script = split.second
        if (!script.isNullOrBlank()) {
            value = toJsString(evalJs(script, ctx, state, result = value, src = body))
        }
        return value
    }

    /**
     * v1.2.28：无 JS 上下文的 JSON 路径规则求值（非 JS 链路用）：
     * 只认不带 @js: 的裸 `$.` 规则（含 @js: 或含 {{模板}} 的返回 null，
     * 走原有链路，不静默吞掉需要 Rhino/模板的规则）。
     */
    fun evalJsonPathRule(body: String, rule: String): String? {
        if (rule.contains("@js:") || rule.contains("{{")) return null
        val split = splitJsonRule(rule) ?: return null
        return evalJsonPath(body, split.first)
    }

    /**
     * v1.2.23：JSON 路径求值（列表用）。
     * 支持 `$.data.content[*]`（取数组全部元素）、`$.a[0].b`、`$.a.b`。
     * 目标是数组时返回其元素；是单个对象/标量时包成一项；路径走不通返回空列。
     * org.json 在单测里可用（testImplementation 有 org.json:json），可直接单测。
     */
    fun jsonPathQuery(root: Any?, path: String): List<Any?> {
        val clean = path.trim().removePrefix("$.").removePrefix("$")
        if (clean.isBlank()) return listOfNotNull(root)
        var cur: List<Any?> = listOf(root)
        for (token in clean.split(".")) {
            if (token.isBlank()) continue
            val key = token.substringBefore("[")
            val brackets = Regex("\\[([^\\]]*)\\]").findAll(token).map { it.groupValues[1] }.toList()
            val next = mutableListOf<Any?>()
            for (item in cur) {
                var v: Any? = item
                if (key.isNotEmpty()) {
                    v = when (v) {
                        is JSONObject -> if (v.has(key)) v.get(key) else null
                        is Map<*, *> -> v[key]
                        else -> null
                    }
                    if (v == null || v === JSONObject.NULL) continue
                }
                for (b in brackets) {
                    v = when {
                        b == "*" -> when (v) {
                            is org.json.JSONArray -> {
                                for (i in 0 until v.length()) next.add(v.get(i))
                                // 哨兵当分支值返回：Kotlin 里赋值是语句（值是 Unit），
                                // 写 `v = TAKEN` 会被外层 `v = when` 盖成 Unit，Unit
                                // 会被当成一条结果混进列表（1.2.23 单测 417 中 1 败的根因）。
                                TAKEN
                            }
                            is List<*> -> {
                                next.addAll(v)
                                TAKEN
                            }
                            else -> null
                        }
                        else -> {
                            val idx = b.toIntOrNull() ?: return emptyList()
                            when (v) {
                                is org.json.JSONArray -> if (idx < v.length()) v.get(idx) else null
                                is List<*> -> v.getOrNull(idx)
                                else -> null
                            }
                        }
                    }
                    if (v == null || v === JSONObject.NULL) break
                    if (v === TAKEN) break
                }
                if (v !== TAKEN && v != null && v !== JSONObject.NULL) next.add(v)
            }
            cur = next
            if (cur.isEmpty()) return emptyList()
        }
        return cur.filter { it != null && it !== JSONObject.NULL }
    }

    /** v1.2.23：jsonPathQuery 的取值哨兵（`[*]` 展开时元素已直接进结果，不再重复加）。 */
    private val TAKEN = Any()

    /** v1.2.23：JSON 文本解析为 JSONObject / JSONArray，解析失败返回 null。 */
    fun parseJson(text: String): Any? {
        val t = text.trim()
        if (t.isEmpty()) return null
        return runCatching {
            when {
                t.startsWith("{") -> JSONObject(t)
                t.startsWith("[") -> org.json.JSONArray(t)
                else -> null
            }
        }.getOrNull()
    }

    /** v1.2.23：JSON 路径取单个值并转字符串（数字/布尔取字面值，对象取 JSON 文本）。 */
    fun jsonPathString(root: Any?, path: String): String {
        val v = jsonPathQuery(root, path).firstOrNull() ?: return ""
        return when (v) {
            is String -> v
            is Number, is Boolean -> v.toString()
            else -> v.toString()
        }
    }

    /**
     * v1.2.24：顶层 `||` 拆分（阅读 AnalyzeByJSonPath.splitRule("&&","||") 同款，
     * 只做 `||` 备选：第一个取到值的分支即胜出）。
     * `<js>...</js>` 段内、引号内、`{...}` 内含的 `||` 不拆——那是 JS 逻辑或、
     * 字符串内容或 `{$.x}` 内嵌，不是备选分隔。
     */
    private fun splitTopLevelOr(rule: String): List<String> {
        val out = mutableListOf<String>()
        var depth = 0
        var inSingle = false
        var inDouble = false
        var jsDepth = 0
        var i = 0
        var start = 0
        while (i < rule.length) {
            if (!inSingle && !inDouble) {
                if (rule.startsWith("<js>", i)) {
                    jsDepth++
                    i += 4
                    continue
                }
                if (jsDepth > 0 && rule.startsWith("</js>", i)) {
                    jsDepth--
                    i += 5
                    continue
                }
            }
            if (jsDepth > 0) {
                i++
                continue
            }
            // v1.5.9（TA P3-4）：`@js:` 代码到规则尾都是 JS，里面的 `||` 是 JS 逻辑或，
            // 不是 `||` 备选分隔——顶层遇到 @js: 后余下整段不再切分（多行 @js: 代码里的
            // 裸 `||` 原先会被误切）。`{{...}}` 块内（depth>0）与字符串内的 @js: 不触发。
            // v1.5.10（TA P2-1）：停切只对多行链生效——单行 `A@js:code||B` 的备选仍要先切
            // （v1.2.24 语义：第一条取空时回退第二条；不停切会把 `||B` 吞进 JS 代码，
            // `$.name` 在 JS 里是非法引用 → 整条失败）。规则含换行即多行链。
            if (!inSingle && !inDouble && depth == 0 && rule.contains('\n') && rule.startsWith("@js:", i)) {
                i = rule.length
                break
            }
            val c = rule[i]
            when {
                c == '\\' && (inSingle || inDouble) -> i += 2
                c == '\'' && !inDouble -> {
                    inSingle = !inSingle
                    i++
                }
                c == '"' && !inSingle -> {
                    inDouble = !inDouble
                    i++
                }
                !inSingle && !inDouble && (c == '{' || c == '[' || c == '(') -> {
                    depth++
                    i++
                }
                !inSingle && !inDouble && (c == '}' || c == ']' || c == ')') -> {
                    depth--
                    i++
                }
                !inSingle && !inDouble && depth == 0 && rule.startsWith("||", i) -> {
                    out.add(rule.substring(start, i))
                    i += 2
                    start = i
                }
                else -> i++
            }
        }
        out.add(rule.substring(start))
        return out.map { it.trim() }.filter { it.isNotEmpty() }
    }

    /**
     * v1.2.24：`{$.path}` 内嵌替换（阅读 AnalyzeByJSonPath.innerRule("{$.") 同款）。
     * 规则里一处字段的值嵌进另一处路径/JS，如 `$.data[?(@.pid=='{$.id}')]`
     * 或 `$.id@js:'https://x.com/b/'+'{$.name}'`；取不到时嵌空串。
     * 返回值附带“任一内嵌字段是否取空”（字面量模板分支按旧语义回 "" 用）。
     */
    private fun interpolateJsonPaths(rule: String, item: Any?, ctx: JsCtx, state: JsState): Pair<String, Boolean> {
        if (!rule.contains("{$.", ignoreCase = false)) return rule to false
        val sb = StringBuilder()
        var anyEmpty = false
        var idx = 0
        while (true) {
            val start = rule.indexOf("{$.", idx)
            if (start < 0) {
                sb.append(rule.substring(idx))
                break
            }
            val end = rule.indexOf('}', start + 3)
            if (end < 0) {
                sb.append(rule.substring(idx))
                break
            }
            // v1.4.26：双花括号 {{$.x}} 与单花括号 {$.x} 是同一处内嵌（阅读式模板写法，
            // 如 bookUrl 里的 &book_id={{$.book_id}}），两侧花括号成对消耗，不留残括号。
            val double = start > idx && rule[start - 1] == '{' &&
                end + 1 < rule.length && rule[end + 1] == '}'
            sb.append(rule.substring(idx, if (double) start - 1 else start))
            val v = jsonPathString(item, rule.substring(start + 1, end).trim())
            if (v.isEmpty()) anyEmpty = true
            sb.append(v)
            idx = if (double) end + 2 else end + 1
        }
        return sb.toString() to anyEmpty
    }

    /**
     * v1.2.23：JSON 搜索列表求值（`$.data.content[*]` 这类 API 源）。
     * 与 evalListRule 同结构：`<js>` 前缀先跑（result=整页文本），余下按 JSON 路径取数组。
     * v1.2.24：`||` 备选（第一个取到值的分支胜出）+ `{$.x}` 内嵌。
     */
    fun evalJsonListRule(
        json: String,
        rule: String,
        ctx: JsCtx,
        state: JsState,
    ): List<Any?> {
        val r0 = substituteTemplates(rule.trim(), ctx)
        if (r0.isBlank()) return emptyList()
        val root = parseJson(json)
        state.currentJson = root
        for (alt in splitTopLevelOr(r0)) {
            val items = evalJsonListRuleSingle(json, interpolateJsonPaths(alt, root, ctx, state).first, ctx, state)
            if (items.isNotEmpty()) return items
        }
        return emptyList()
    }

    private fun evalJsonListRuleSingle(
        json: String,
        rule: String,
        ctx: JsCtx,
        state: JsState,
    ): List<Any?> {
        var h = json
        var r = rule.trim()
        val (js, rest) = splitJsPrefix(r)
        if (js != null) {
            val out = evalJs(js, ctx, state, result = h, src = h)
            h = toJsString(out)
            r = rest
        }
        if (r.isBlank()) return emptyList()
        val root = parseJson(h) ?: return emptyList()
        val found = jsonPathQuery(root, r.trim())
        // 路径直接指到数组（没写 [*]）时同样展开成元素列，与阅读式行为一致
        return found.flatMap { v ->
            when (v) {
                is org.json.JSONArray -> (0 until v.length()).map { v.get(it) }
                is List<*> -> v.filterNotNull()
                else -> listOf(v)
            }
        }
    }

    /**
     * v1.5.8：`{{...}}` 表达式块求值（阅读式模板）：
     * - `{{$.path}}`（可含 `##正则##替换` 内嵌）：对条目 JSON 取值；
     * - `{{result}}`：当前链值；
     * - 其余 `{{expr}}`：跑 Rhino（result=当前链值或条目 JSON 文本，baseUrl/java/book/chapter 均可用）。
     * `{{book.name}}` 等六个固定名由调用方先经 substituteTemplates 替换，不进这里。
     * 返回（替换后文本，是否求过任一块，任一 `{{$.path}}` 取值是否为空）。
     * 块内可含换行（`{{$.x\n##re##rp}}` 的 `\n` 当空白）。
     * 局限：块内 `}}` 会提前断块（与 searchUrl 的 jsTemplateBlocks 同款简化处理）。
     * v1.5.9（TA P2-9）：`{{$.path}}` 先对 jsonRoot（多行链上一步产出的 JSON 根）
     * 钻取，取不到再回原条目；单行调用方不传，jsonRoot 即 item，行为不变。
     */
    private fun evalCurlyBlocks(
        text: String,
        item: Any?,
        ctx: JsCtx,
        state: JsState,
        chainResult: String,
        jsonRoot: Any? = item,
    ): Triple<String, Boolean, Boolean> {
        if (!text.contains("{{")) return Triple(text, false, false)
        val itemJson = when (item) {
            is String -> item
            null -> ""
            else -> item.toString()
        }
        val sb = StringBuilder()
        var any = false
        var anyEmpty = false
        var idx = 0
        while (true) {
            val start = text.indexOf("{{", idx)
            if (start < 0) {
                sb.append(text.substring(idx))
                break
            }
            val end = text.indexOf("}}", start + 2)
            if (end < 0) {
                sb.append(text.substring(idx))
                break
            }
            sb.append(text.substring(idx, start))
            val inner = text.substring(start + 2, end).trim().replace("\r", "").replace("\n", " ")
            when {
                inner == "result" -> sb.append(chainResult)
                inner.startsWith("$.") -> {
                    val parts = inner.split("##")
                    val path = parts[0].trim()
                    // v1.5.9（TA P2-9）：先钻 jsonRoot，取不到再回原条目（单行时两者同一对象）。
                    var lookupRoot: Any? = jsonRoot
                    var found = jsonPathQuery(lookupRoot, path).firstOrNull()
                    if (found == null && lookupRoot !== item) {
                        lookupRoot = item
                        found = jsonPathQuery(item, path).firstOrNull()
                    }
                    // 数组值按元素拼行（正文 Content 是段落数组，`{{$.data.Content[0].Content}}`
                    // 应得段落文本而非 `["..."]` 字面量）；标量/对象走原有取值。
                    var v = when (found) {
                        is org.json.JSONArray -> (0 until found.length()).joinToString("\n") { toJsString(found.get(it)) }
                        is List<*> -> found.joinToString("\n") { toJsString(it) }
                        else -> jsonPathString(lookupRoot, path)
                    }
                    if (parts.size > 1) {
                        val regex = parts[1]
                        val repl = parts.getOrNull(2).orEmpty()
                        if (regex.isNotEmpty()) v = applyRegex(v, regex, repl)
                    }
                    // v1.4.26 旧语义：字面量模板里任一内嵌字段取空，整条回 ""（丢弃该条目，
                    // 不返回带空参数的残 URL）——evalCurlyBlocks 必须把空值报回去，不能吞掉。
                    if (v.isEmpty()) anyEmpty = true
                    sb.append(v)
                }
                else -> {
                    val out = runCatching {
                        evalJs(inner, ctx, state, result = chainResult.ifEmpty { itemJson }, src = itemJson)
                    }.getOrNull()
                    sb.append(toJsString(out))
                }
            }
            any = true
            idx = end + 2
        }
        return Triple(sb.toString(), any, anyEmpty)
    }

    /** v1.5.8：顶层换行切步——`{{...}}` 与 `<js>...</js>` 块内的换行不切（块可能跨行，如 kind 的 {{}} 内嵌 ##）。 */
    private fun splitTopLevelLines(rule: String): List<String> {
        val out = mutableListOf<String>()
        val cur = StringBuilder()
        var curly = 0
        var jsDepth = 0
        var i = 0
        val t = rule.replace("\r\n", "\n").replace('\r', '\n')
        while (i < t.length) {
            if (t.startsWith("{{", i) && jsDepth == 0) {
                curly++
                cur.append("{{")
                i += 2
                continue
            }
            if (t.startsWith("}}", i) && curly > 0) {
                curly--
                cur.append("}}")
                i += 2
                continue
            }
            if (t.startsWith("<js>", i) && curly == 0) {
                jsDepth++
                cur.append("<js>")
                i += 4
                continue
            }
            if (t.startsWith("</js>", i) && jsDepth > 0) {
                jsDepth--
                cur.append("</js>")
                i += 5
                continue
            }
            val c = t[i]
            if (c == '\n' && curly == 0 && jsDepth == 0) {
                val line = cur.toString().trim()
                if (line.isNotEmpty()) out.add(line)
                cur.clear()
                i++
                continue
            }
            cur.append(c)
            i++
        }
        val last = cur.toString().trim()
        if (last.isNotEmpty()) out.add(last)
        return out
    }

    /**
     * v1.5.8：JSON 字段多行链求值（阅读式多行规则，如 QQ[浏览器] 的 bookUrl/coverUrl/kind）。
     * 步语义：用 `result` 的步做变换（`<js>` 行、`@js:` 吞到规则尾、含 `{{result}}` 的模板行、
     * 行首 `##` 正则）；不用 `result` 的步贡献新值（空时设值、非空时以 `\n` 追加）；
     * `$.` 步先对上一步产出的 JSON 根钻取（命中则替换），否则对原条目取值；
     * 首步的 `result` 绑定是条目 JSON 文本（与原有单行 `<js>` 前缀语义一致）。
     */
    private fun evalMultilineChain(
        item: Any?,
        rule: String,
        ctx: JsCtx,
        state: JsState,
    ): String {
        val itemJson = when (item) {
            is String -> item
            null -> ""
            else -> item.toString()
        }
        state.currentJson = item
        val lines = splitTopLevelLines(rule).toMutableList()
        var result = ""
        var started = false
        var jsonRoot: Any? = item
        fun resultForJs() = if (started) result else itemJson
        fun contribute(value: String) {
            if (value.isEmpty()) return
            result = if (result.isEmpty()) value else "$result\n$value"
            started = true
            // v1.5.9（TA P2-9）：贡献步产出非 JSON 时钻取根回退为原条目，
            // 后续 `$.x` 不再钻上一步的旧 JSON。
            jsonRoot = parseJson(value) ?: item
        }
        var li = 0
        while (li < lines.size) {
            val line = lines[li]
            li++
            when {
                line.startsWith("##") -> {
                    // 行首 ## 正则：对整段累计值做替换（kind 末尾的 `##小说,` 即此形）。
                    val parts = line.split("##")
                    val regex = parts.getOrNull(1).orEmpty()
                    val repl = parts.getOrNull(2).orEmpty()
                    if (regex.isNotEmpty()) result = applyRegex(result, regex, repl)
                }
                line.startsWith("<js>") -> {
                    val jsEnd = line.indexOf("</js>")
                    val code = if (jsEnd < 0) line.removePrefix("<js>") else line.substring(4, jsEnd)
                    val out = runCatching { evalJs(code, ctx, state, result = resultForJs(), src = itemJson) }.getOrNull()
                    result = toJsString(out)
                    started = true
                    // v1.5.9（TA P2-9）：同 contribute，产出非 JSON 时钻取根回退为原条目。
                    jsonRoot = parseJson(result) ?: item
                    // v1.5.9（TA P2-7）：`</js>` 之后的残余段（`</js>##…`、`</js>$.path`）
                    // 原先直接丢弃——是下一步，插回队列继续走；其他残余（`</js>@tag.li`
                    // 这类 CSS 片段）本链无法处理，仍丢弃。
                    if (jsEnd >= 0) {
                        val after = line.substring(jsEnd + 5).trim()
                        if (after.isNotEmpty() && (after.startsWith("##") || after.startsWith("$.") ||
                                after.startsWith("<js>") || after.startsWith("@js:") || after.startsWith("{{"))
                        ) {
                            lines.add(li, after)
                        }
                    }
                }
                line.startsWith("@js:") -> {
                    // @js: 吞掉本行余下代码与之后全部行（coverUrl 的多行函数体即此形）。
                    val rest = (listOf(line.removePrefix("@js:")) + lines.subList(li, lines.size)).joinToString("\n")
                    val out = runCatching { evalJs(rest, ctx, state, result = resultForJs(), src = itemJson) }.getOrNull()
                    result = toJsString(out)
                    started = true
                    break
                }
                line.contains("@js:") -> {
                    // `$.path@js:代码`（代码可跨行）：先取值，再以 result 跑 JS，吞掉余下行。
                    // v1.5.9（WorkBuddy P2-5）：路径段里 `##正则##替换` 原先被当路径取空——
                    // 先按 ## 拆出路径与正则，取值后应用正则再跑 JS。
                    val atJs = line.indexOf("@js:")
                    val pathParts = line.substring(0, atJs).trim().split("##")
                    val path = pathParts[0].trim()
                    val code = (listOf(line.substring(atJs + 4)) + lines.subList(li, lines.size)).joinToString("\n")
                    var value = jsonPathString(jsonRoot, path)
                    if (value.isEmpty() && jsonRoot !== item) value = jsonPathString(item, path)
                    val pathRegex = pathParts.getOrNull(1).orEmpty()
                    val pathRepl = pathParts.getOrNull(2).orEmpty()
                    if (pathRegex.isNotEmpty()) value = applyRegex(value, pathRegex, pathRepl)
                    val out = runCatching { evalJs(code, ctx, state, result = value, src = itemJson) }.getOrNull()
                    result = toJsString(out)
                    started = true
                    break
                }
                line.trimStart().startsWith("$.") -> {
                    val parts = line.split("##")
                    val path = parts[0].trim()
                    val regex = parts.getOrNull(1).orEmpty()
                    val repl = parts.getOrNull(2).orEmpty()
                    fun applyHash(v: String) = if (regex.isNotEmpty()) applyRegex(v, regex, repl) else v
                    if (jsonRoot !== item) {
                        val drilled = applyHash(jsonPathString(jsonRoot, path))
                        if (drilled.isNotEmpty()) {
                            // 对上一步 JSON 产物钻取命中：替换累计值（`$.data` 后跟 `$.bookInfo` 即此形）。
                            result = drilled
                            started = true
                            // v1.5.9（TA P2-9）：钻取产物非 JSON 时钻取根回退为原条目。
                            jsonRoot = parseJson(drilled) ?: item
                            continue
                        }
                    }
                    contribute(applyHash(jsonPathString(item, path)))
                }
                else -> {
                    // 模板行：先求 {{}} 块；含 `{{result}}`（或 {{}} 内引用 result）时做变换，否则贡献新值。
                    // v1.5.9（TA P2-7）：模板行尾的 `##正则##替换`（如 `{{result}}##小说,`）
                    // 是对整行结果的正则替换，不是字面量——先剥掉再求块，求完再应用。
                    var templateLine = line
                    var tailRegex = ""
                    var tailRepl = ""
                    val lastClose = line.lastIndexOf("}}")
                    if (lastClose >= 0) {
                        val tail = line.substring(lastClose + 2)
                        if (tail.startsWith("##")) {
                            val hp = tail.split("##")
                            tailRegex = hp.getOrNull(1).orEmpty()
                            tailRepl = hp.getOrNull(2).orEmpty()
                            templateLine = line.substring(0, lastClose + 2)
                        }
                    }
                    // v1.5.9（TA P2-6）：多行里 evalCurlyBlocks 的空标志原先被丢了——
                    // 模板行里 `{{$.path}}` 取空时整条链回 ""（v1.4.26 语义），不产残串。
                    // v1.5.9（TA P2-9）：`{{$.x}}` 模板行跟钻取根走，不再一律查原条目。
                    val (substituted, _, rowEmpty) = evalCurlyBlocks(templateLine, item, ctx, state, resultForJs(), jsonRoot)
                    if (rowEmpty) return ""
                    var sub = substituted
                    if (tailRegex.isNotEmpty()) sub = applyRegex(sub, tailRegex, tailRepl)
                    // v1.5.9（TA P2-8）：`{{result}}` 判定收紧——块内 result 须是独立标识符，
                    // `{{$.result}}`（字段名就叫 result）与 `{{result2}}` 不算变换步。
                    val refsResult = Regex("\\{\\{[^}]*?(?<![\\w\$.])result(?![\\w\$])[^}]*\\}\\}").containsMatchIn(templateLine)
                    if (refsResult) {
                        // v1.5.9（TA P2-6）：{{result}} 引用的是累计值；链还没产出任何值时
                        // 它没有所指，整条回 ""，不把条目 JSON 原样拼进 URL 出残串。
                        if (!started) return ""
                        result = sub
                        started = true
                        jsonRoot = parseJson(result) ?: item
                    } else {
                        contribute(sub)
                    }
                }
            }
        }
        return result
    }

    /**
     * v1.2.23：JSON 条目的字段求值。
     * - `$.path`：直接取值；- `$.path@js:代码`：取值后以 result 跑 JS（如黑岩
     *   `$.id@js:'https://www.heiyan.com/book/'+result`）；- `##正则` 或
     *   `##正则##替换`：取值后按正则替换（如 `$.authorname##<.*?>` 去标签）；
     * - `<js>` 前缀：整段 JS，result=该条目 JSON 文本。
     * - 裸键（如 `book_name`）：按条目同名键取值（阅读同款语义）；
     * - 字面量模板（如 bookUrl 里的 `https://…&book_id={{$.book_id}}`）：
     *   内嵌字段替换完后整串就是最终取值。
     * 非 `$.` 开头的纯 CSS 规则在 JSON 条目上无意义，返回空串。
     * v1.2.24：`||` 备选（第一个取到值的分支胜出）+ `{$.x}` 内嵌。
     * v1.4.26：内嵌求值移到 evalJsonFieldSingle 内做（字面量模板分支要知道
     * 原规则里有没有发生过内嵌替换），裸键与字面量模板见该函数。
     */
    fun evalJsonField(
        item: Any?,
        rule: String,
        ctx: JsCtx,
        state: JsState,
    ): String {
        state.currentJson = item
        val r0 = substituteTemplates(rule.trim(), ctx)
        if (r0.isBlank()) return ""
        for (alt in splitTopLevelOr(r0)) {
            val v = evalJsonFieldSingle(item, alt, ctx, state)
            if (v.isNotEmpty()) return v
        }
        return ""
    }

    /** v1.4.26：裸键只认纯标识符（字母/数字/下划线，字母或下划线开头）——
     * 含空格/点/斜杠/`@` 的串（如 `a@href`、`div.book`）不是键，不当键取。 */
    private val bareJsonKeyRegex = Regex("^[A-Za-z_][A-Za-z0-9_]*$")

    /** v1.4.26 修：整条规则就是一个 {$.x} / {{$.x}} 占位。 */
    private val singleJsonPlaceholderRegex = Regex("^\\{\\$\\.[^}{]+\\}$|^\\{\\{\\$\\.[^}{]+\\}\\}$")

    /** v1.4.26 修：插值后的字面量模板是不是 URL 形（绝对 http(s) 或 / 开头相对地址）。 */
    private fun isUrlLikeTemplate(core: String) =
        core.startsWith("http://") || core.startsWith("https://") || core.startsWith("/")

    private fun evalJsonFieldSingle(
        item: Any?,
        rule: String,
        ctx: JsCtx,
        state: JsState,
    ): String {
        val raw = rule.trim()
        if (raw.isBlank()) return ""
        // v1.5.8：含换行的多行链先走链式求值（见 evalMultilineChain）。
        if (raw.contains('\n')) return evalMultilineChain(item, raw, ctx, state)
        // v1.5.8：`{{...}}` 表达式块先求值（`{{$.x##re##rp}}` 含 ## 内嵌的走这里，
        // interpolateJsonPaths 不处理 ##，直接进 jsonPathString 会取空）。
        // v1.5.9（TA P3-3）：`<js>` 整段 / `@js:` 段里的 `{{` 是 JS 代码花括号，
        // 不是模板块——evalCurlyBlocks 的 `}}` 扫描会把代码块边界算错，先吃掉；
        // 跳过 curly 步（`{$.x}` 内嵌仍由 interpolateJsonPaths 展开，见下）。
        val skipCurly = raw.startsWith("<js>") || raw.contains("@js:")
        val (curlied, curliedAny, curlyEmpty) = if (skipCurly) Triple(raw, false, false)
        else evalCurlyBlocks(raw, item, ctx, state, "")
        // `{$.x}` / `{{$.x}}` 内嵌先替换（@js: 段里的 `{$.name}` 同样在这里展开，
        // 与之前在调用方替换的顺序一致：先内嵌，再拆 <js>/##/@js:）。
        val (r, interpEmpty) = interpolateJsonPaths(curlied, item, ctx, state)
        val anyEmpty = curlyEmpty || interpEmpty
        val interpolated = r != raw
        val (js, rest) = splitJsPrefix(r)
        if (js != null) {
            val itemJson = when (item) {
                is String -> item
                null -> ""
                else -> item.toString()
            }
            val out = evalJs(js, ctx, state, result = itemJson, src = itemJson)
            val s = toJsString(out)
            if (rest.isBlank()) return s
            if (rest.trimStart().startsWith("$.")) return jsonPathString(parseJson(s), rest.trim())
            // v1.5.9（TA P2-7）：`</js>##正则##替换` 是对 <js> 结果的替换步——单行路径
            // 原先直接丢掉（多行链里同款残余已在 evalMultilineChain 里接回队列）。
            if (rest.trimStart().startsWith("##")) {
                val hp = rest.trim().split("##")
                val regex = hp.getOrNull(1).orEmpty()
                val repl = hp.getOrNull(2).orEmpty()
                if (regex.isNotEmpty()) return applyRegex(s, regex, repl)
            }
            return s
        }
        val hashParts = r.split("##")
        val core = hashParts[0]
        val regex = hashParts.getOrNull(1).orEmpty()
        val replacement = hashParts.getOrNull(2).orEmpty()
        val atJs = core.indexOf("@js:")
        var value: String
        if (atJs >= 0) {
            val path = core.substring(0, atJs).trim()
            val code = core.substring(atJs + 4)
            value = jsonPathString(item, path)
            val out = evalJs(code, ctx, state, result = value, src = value)
            value = toJsString(out)
        } else if (core.trimStart().startsWith("$.")) {
            value = jsonPathString(item, core.trim())
        } else if (interpolated && !anyEmpty && !core.contains("{$.") && !core.contains("<js>")
            && (singleJsonPlaceholderRegex.matches(raw.substringBefore("##").trim()) || isUrlLikeTemplate(core.trim())
                || (curliedAny && core.trim().startsWith("<"))
                // v1.5.9（TA P2-4）：单行 `{{}}` 文本模板（如 `{{$.userscore}}分`、
                // `{{java.getString(...)?'已完结':'连载中'}}`）原先不认三种形、走到
                // bareJsonKey 失败回 ""；以块开头的即是文本模板，直接回 core。
                // `div.{{$.x}}` 这类 CSS 形规则（字面量开头）仍不进本分支。
                || raw.trimStart().startsWith("{{"))) {
            // v1.4.26 修（智能体 + GPT 推前审稿）：字面量模板只认两种形——## 之前那段就是一个
            // {{$.x}} 占位，或插值后是 http(s)/相对地址的 URL 模板；任一内嵌字段取空时按旧语义
            // 回 ""（丢弃该条目，不返回带空参数的残 URL）；div.{{$.x}} 这类 CSS 形规则不进本分支。
            // v1.5.8：`{{}}` 求值后剩下的 `<p>...</p>` 形 HTML 模板同样直接返回（正文 JSON 模板即此形）。
            value = core
        } else if (bareJsonKeyRegex.matches(core.trim())) {
            // v1.4.26：裸键按条目同名键取值。
            value = jsonPathString(item, core.trim())
        } else {
            return ""
        }
        if (regex.isNotEmpty()) {
            value = runCatching { value.replace(Regex(regex), replacement) }.getOrDefault(value)
        }
        return value
    }

    /**
     * 登录校验：跑 loginCheckJs，返回最终页面。
     * 自动验证成功或源变量变化时，用 refetch 重取一次（只重取一次，不递归），
     * 对应原版注释“自动验证成功后重新获取 / 搜索时重定向新网址需要重新获取搜索内容”。
     */
    suspend fun runLoginCheck(
        source: JsRuleSource,
        page: PageResult,
        ctx: JsCtx,
        state: JsState,
        refetch: (suspend () -> PageResult?)?,
    ): PageResult = withContext(Dispatchers.IO) {
        // v0.217.0（F50）：Rhino 求值与 java.ajax 都是同步阻塞，调用约束原来
        // 只写在注释里（“调用方必须在 IO 线程”），UI 触发的新调用点一旦
        // 漏包 IO 就直接在主线程跑校验；入口自己包进 IO，已包过的调用点
        // 嵌套进 IO 仍是 IO，无额外代价，约束从此由代码保证。
        val js = substituteTemplates(source.loginCheckJs, ctx)
        if (js.isBlank()) return@withContext page
        state.lastPage = page
        val out = evalJs(
            js,
            ctx.copy(baseUrl = page.url),
            state,
            result = StrResponse(page.body, page.url),
            src = page.body,
        )
        var resultPage = page
        when (out) {
            is StrResponse -> resultPage = PageResult(out.body(), out.url())
            is NativeJavaObject -> {
                (out.unwrap() as? StrResponse)?.let {
                    resultPage = PageResult(it.body(), it.url())
                }
            }
            is String -> if (out.isNotBlank()) resultPage = page.copy(body = out)
            else -> {
                val s = toJsString(out)
                if (s.isNotBlank() && s != page.body) resultPage = page.copy(body = s)
            }
        }
        val needRefetch = state.variableChanged ||
            (resultPage.body != page.body && resultPage.body.length < 200)
        if (needRefetch && refetch != null) {
            state.variableChanged = false
            return@withContext refetch() ?: resultPage
        }
        resultPage
    }

    /**
     * 分页 URL 求值，返回 URL 列：
     * - “第一行\n<js>...</js>”形（目录分页）：先行求值，再把结果数组交 JS；
     * - 纯 <js>：直接求值取数组；
     * - 其余：按链求值取文本列。
     */
    fun evalNextUrls(
        html: String,
        pageUrl: String,
        rule: String,
        ctx: JsCtx,
        state: JsState,
    ): List<String> {
        val t = substituteTemplates(rule.trim(), ctx)
        if (t.isEmpty()) return emptyList()
        val jsStart = t.indexOf("<js>")
        if (jsStart > 0) {
            val first = t.substring(0, jsStart).trim()
            val jsEnd = t.indexOf("</js>", jsStart)
            val js = if (jsEnd < 0) t.substring(jsStart + 4) else t.substring(jsStart + 4, jsEnd)
            val doc = Jsoup.parse(html, pageUrl)
            val stage1 = evalChain(doc, pageUrl, first) { script, input ->
                evalJs(script, ctx, state, result = input, src = html)
            }.firstText()
            val out = evalJs(
                js,
                ctx,
                state,
                result = arrayOf(stage1),
                src = html,
            )
            return toJsStringList(out).filter { it.isNotBlank() }
        }
        val (js, rest) = splitJsPrefix(t)
        if (js != null) {
            if (rest.isBlank()) {
                val out = evalJs(js, ctx, state, result = html, src = html)
                return toJsStringList(out).filter { it.isNotBlank() }
            }
            val s = toJsString(evalJs(js, ctx, state, result = html, src = html))
            val doc = Jsoup.parse(s, pageUrl)
            return evalChain(doc, pageUrl, rest) { script, input ->
                evalJs(script, ctx, state, result = input, src = s)
            }.allTexts().filter { it.isNotBlank() }
        }
        val doc = Jsoup.parse(html, pageUrl)
        return evalChain(doc, pageUrl, t) { script, input ->
            evalJs(script, ctx, state, result = input, src = html)
        }.allTexts().filter { it.isNotBlank() }
    }

    /** 该源是否用到 JS 能力（任一规则含 <js>/@js:，或带登录校验）。 */
    fun isJsSource(source: JsRuleSource): Boolean {
        if (source.loginCheckJs.isNotBlank()) return true
        if (source.searchUrl.trimStart().startsWith("<js>")) return true
        val rules = listOf(
            source.ruleSearchList,
            source.ruleSearchName,
            source.ruleSearchAuthor,
            source.ruleSearchBookUrl,
            source.ruleSearchCover,
            source.ruleTocList,
            source.ruleTocTitle,
            source.ruleTocUrl,
            source.ruleTocNext,
            source.ruleContent,
            source.ruleContentReplace,
            source.ruleContentNext,
        )
        return rules.any { it.contains("<js>") || it.contains("@js:") }
    }
}
