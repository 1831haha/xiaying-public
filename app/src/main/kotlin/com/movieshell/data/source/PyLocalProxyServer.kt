package com.movieshell.data.source

import android.util.Log
import com.movieshell.core.log.LogBus
import com.movieshell.player.MagnetStreamLogic
import fi.iki.elonen.NanoHTTPD
import fi.iki.elonen.NanoHTTPD.Response
import java.io.ByteArrayInputStream
import java.net.URI
import java.net.URLDecoder
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.concurrent.Semaphore
import java.util.concurrent.atomic.AtomicLong
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject

/**
 * 1.5.2：PY 源本机代理服务（TVBox 9978 口的侠影版）。
 *
 * - 只绑 127.0.0.1，端口让系统分（NanoHTTPD("127.0.0.1", 0)，不用
 *   ServicePluginManager.allocatePort——它是 private 的，且端口租约
 *   不认未注册项，TOCTOU 也躲不掉）。
 * - 随 PY 引擎首次使用启动（ChaquopyEngine.python() 前置），进程内常驻
 *   到进程结束；bind 失败不抛，调用方注入空串、规则走直链降级。
 * - 规则身份用随机 sid（桥侧发，见 pyspider_bridge._proxy_sids），
 *   不拼规则路径（中文、+、& 会把缓存键搞丢）；请求再带每进程随机
 *   token（query 参数，常量时间比较，不写日志），防本机其它应用蹭用。
 * - 取流走规则自带的 localProxy（桥 proxy_video，字节直传）；失败
 *   （桥失败/超时/规则回 4xx/5xx/超大）一律 302 回原始直链，不让
 *   能播的变不能播（M9）；code=2/3 按 TVBox 约定 302 到 data。
 * - 目标地址拒绝回环/私网/链路本地（只认字面 IP，不做 DNS 解析）；
 *   并发用 Semaphore(2) 闸，超限 503 + Retry-After。
 * - 日志只记 host + 字节数，不记 token、不记完整 URL。
 */
object PyLocalProxyServer {

    private const val TAG = "PyLocalProxy"

    /** 代理 URL 上的标记参数：AdFilteringDataSource 见它直接透传，不二次过滤（M6）。 */
    const val PROXY_MARKER = "xyproxy"

    /** localProxy 单次调用上限（TA M7：8–10 秒，超时 302 回直链）。 */
    private const val PROXY_TIMEOUT_MS = 10_000L

    /** 并发代理取流上限（TA M7：serve 入口信号量 ≤2~4）。 */
    private const val MAX_CONCURRENT = 2

    /** 单次代理响应上限（与桥侧 _PROXY_MAX_BYTES 一致，超限 413→302 直链）。 */
    private const val MAX_BODY_BYTES = 16 * 1024 * 1024

    private const val MIME_M3U8 = "application/vnd.apple.mpegurl"

    private val tokenBytes = ByteArray(16).also { SecureRandom().nextBytes(it) }
    private val tokenHex = tokenBytes.joinToString("") { "%02x".format(it) }

    private val proxySlots = Semaphore(MAX_CONCURRENT)

    /** 可观测计数（供设置页/日志以后读；本版只记数，不上 UI）。 */
    private val hitCount = AtomicLong(0)
    private val redirectCount = AtomicLong(0)
    private val busyCount = AtomicLong(0)
    fun stats(): Triple<Long, Long, Long> =
        Triple(hitCount.get(), redirectCount.get(), busyCount.get())

    @Volatile
    private var server: NanoHTTPD? = null

    @Volatile
    private var baseUrl: String? = null

    fun isRunning(): Boolean = baseUrl != null

    /**
     * 幂等启动。成功返回注入基址
     * "http://127.0.0.1:<端口>/proxy?token=<token>"（getProxyUrl 再拼
     * &do=py&sid=…&xyproxy=1，规则再拼 &url=）；失败返回 null，调用方
     * 注入空串走直链降级。
     */
    @Synchronized
    fun ensureStarted(): String? {
        baseUrl?.let { return it }
        return try {
            val srv = Server()
            srv.start()
            val port = srv.listeningPort
            val base = "http://127.0.0.1:$port/proxy?token=$tokenHex"
            server = srv
            baseUrl = base
            Log.i(TAG, "PY 本机代理已启动：127.0.0.1:$port（仅本机）")
            LogBus.i(TAG, "PY 本机代理已启动（仅本机）")
            base
        } catch (e: Exception) {
            Log.w(TAG, "PY 本机代理启动失败，规则走直链", e)
            LogBus.w(TAG, "PY 本机代理启动失败，规则走直链：${e.message}")
            null
        }
    }

    private class Server : NanoHTTPD("127.0.0.1", 0) {
        override fun serve(session: IHTTPSession): Response = handle(session)
    }

    private fun handle(session: IHTTPSession): Response {
        if ((session.uri ?: "/") != "/proxy") {
            return text(NanoHTTPD.Response.Status.NOT_FOUND, "not found")
        }
        val rawQuery = session.queryParameterString ?: ""
        // TA M3：取参不走 session.parms（它按 & 切，会把目标 URL 里未编码
        // 的 & 切碎）——从原始 query 取第一个 &url= 之后整段当目标地址。
        val rawTarget = when {
            rawQuery.startsWith("url=") -> rawQuery.removePrefix("url=")
            rawQuery.contains("&url=") -> rawQuery.substringAfter("&url=")
            else -> return text(NanoHTTPD.Response.Status.BAD_REQUEST, "missing url")
        }
        if (rawTarget.isBlank()) {
            return text(NanoHTTPD.Response.Status.BAD_REQUEST, "missing url")
        }
        val head = rawQuery.substringBefore("&url=").substringBefore("url=")
        val params = parseHeadParams(head)
        val token = params["token"]
        if (token == null ||
            !MessageDigest.isEqual(
                token.toByteArray(Charsets.UTF_8),
                tokenHex.toByteArray(Charsets.UTF_8),
            )
        ) {
            return text(NanoHTTPD.Response.Status.FORBIDDEN, "forbidden")
        }
        val sid = params["sid"].orEmpty()
        // 目标地址只在不以 http(s):// 开头时 decode 一次（规则拼的可能
        // 是 quote 编码过的整串）；localProxy 自己还会 unquote 一次，
        // 传给桥的永远是 &url= 后整段原文，不在这里二次解码。
        val target = decodeTargetOnce(rawTarget)
            ?: return text(NanoHTTPD.Response.Status.BAD_REQUEST, "bad url")
        if (!isAllowedTarget(target)) {
            Log.w(TAG, "拒绝代理目标（非公网地址）: ${hostOf(target)}")
            return text(NanoHTTPD.Response.Status.FORBIDDEN, "forbidden")
        }
        if (!proxySlots.tryAcquire()) {
            busyCount.incrementAndGet()
            val r = text(NanoHTTPD.Response.Status.SERVICE_UNAVAILABLE, "busy")
            r.addHeader("Retry-After", "2")
            return r
        }
        try {
            val result = runBlocking { ChaquopyEngine.fetchProxyVideo(sid, rawTarget) }
            return buildResponse(session, target, result)
        } finally {
            proxySlots.release()
        }
    }

    private fun buildResponse(
        session: NanoHTTPD.IHTTPSession,
        target: String,
        result: ChaquopyEngine.ProxyVideoResult?,
    ): NanoHTTPD.Response {
        // M9：桥失败/超时/池毒化 → 302 回原始直链，不断播。
        if (result == null) {
            redirectCount.incrementAndGet()
            return redirect302(target)
        }
        val body = result.body
        val headers = parseHeadersJson(result.headersJson)
        when {
            result.code == 2 || result.code == 3 -> {
                // TVBox 约定：code=2 → 302 带 header 字典；code=3 → 302 到 data。
                // data 为空是规则写错了，仍回原始直链，不给播放器一个空 Location。
                redirectCount.incrementAndGet()
                val location = body.toString(Charsets.UTF_8).ifBlank { target }
                return redirect302(location, headers.takeIf { result.code == 2 })
            }
            result.status in 200..299 -> {
                if (body.size > MAX_BODY_BYTES) {
                    redirectCount.incrementAndGet()
                    return redirect302(target)
                }
                hitCount.incrementAndGet()
                val isPlaylist = body.isPlaylist()
                // M5：正文以 #EXTM3U 开头强制 m3u8 类型（规则回 text/plain 也一样）。
                val mime = if (isPlaylist) MIME_M3U8 else result.mime.ifBlank { "application/octet-stream" }
                LogBus.i(TAG, "代理命中 host=${hostOf(target)} 字节=${body.size} 状态=${result.status}")
                return serveBody(session, mime, body, headers, isPlaylist)
            }
            result.status in 300..399 -> {
                // 规则自己回的 3xx：带 Location 就原样透传，否则回直链。
                val location = headers.entries
                    .firstOrNull { it.key.equals("Location", ignoreCase = true) }?.value
                if (location != null) {
                    redirectCount.incrementAndGet()
                    val status = NanoHTTPD.Response.Status.lookup(result.status)
                        ?: NanoHTTPD.Response.Status.FOUND
                    val r = NanoHTTPD.newFixedLengthResponse(
                        status, result.mime.ifBlank { NanoHTTPD.MIME_PLAINTEXT },
                        ByteArrayInputStream(body), body.size.toLong(),
                    )
                    headers.forEach { (k, v) -> r.addHeader(k, v) }
                    return r
                }
                redirectCount.incrementAndGet()
                return redirect302(target)
            }
            else -> {
                // 4xx/5xx/413：失败一律回直链（M9），不把代理的失败变成播不了。
                redirectCount.incrementAndGet()
                return redirect302(target)
            }
        }
    }

    private fun serveBody(
        session: NanoHTTPD.IHTTPSession,
        mime: String,
        body: ByteArray,
        headers: Map<String, String>,
        isPlaylist: Boolean,
    ): NanoHTTPD.Response {
        // HEAD 只回头（S2 顺手做）：空体，Content-Length 按 0 计。
        if (session.method == NanoHTTPD.Method.HEAD) {
            val r = NanoHTTPD.newFixedLengthResponse(
                NanoHTTPD.Response.Status.OK, mime, ByteArrayInputStream(ByteArray(0)), 0,
            )
            copySafeHeaders(r, headers)
            if (isPlaylist) r.addHeader("Cache-Control", "no-store")
            return r
        }
        // Range 切 206（S2 顺手做；播放列表一般不带 Range，复用磁力同款解析）。
        val range = MagnetStreamLogic.parseRange(session.headers["range"], body.size.toLong())
        if (range != null) {
            val start = range.start.toInt()
            val end = range.end.toInt()
            val slice = body.copyOfRange(start, end + 1)
            val r = NanoHTTPD.newFixedLengthResponse(
                NanoHTTPD.Response.Status.PARTIAL_CONTENT, mime,
                ByteArrayInputStream(slice), slice.size.toLong(),
            )
            r.addHeader("Content-Range", "bytes $start-$end/${body.size}")
            copySafeHeaders(r, headers)
            if (isPlaylist) r.addHeader("Cache-Control", "no-store")
            return r
        }
        val r = NanoHTTPD.newFixedLengthResponse(
            NanoHTTPD.Response.Status.OK, mime,
            ByteArrayInputStream(body), body.size.toLong(),
        )
        copySafeHeaders(r, headers)
        // M5：清单加 Cache-Control: no-store（分片不经过这里，不受影响）。
        if (isPlaylist) r.addHeader("Cache-Control", "no-store")
        return r
    }

    /** 透传规则回的响应头，但 Content-Length/Content-Type 由我们自己定。 */
    private fun copySafeHeaders(r: NanoHTTPD.Response, headers: Map<String, String>) {
        headers.forEach { (k, v) ->
            if (k.equals("Content-Length", ignoreCase = true) ||
                k.equals("Content-Type", ignoreCase = true) ||
                k.equals("Connection", ignoreCase = true) ||
                k.equals("Transfer-Encoding", ignoreCase = true)
            ) return@forEach
            r.addHeader(k, v)
        }
    }

    private fun redirect302(location: String, headers: Map<String, String>? = null): NanoHTTPD.Response {
        val r = NanoHTTPD.newFixedLengthResponse(
            NanoHTTPD.Response.Status.FOUND, NanoHTTPD.MIME_PLAINTEXT, "",
        )
        r.addHeader("Location", location)
        headers?.forEach { (k, v) ->
            if (!k.equals("Location", ignoreCase = true)) r.addHeader(k, v)
        }
        return r
    }

    private fun text(status: NanoHTTPD.Response.IStatus, msg: String): NanoHTTPD.Response =
        NanoHTTPD.newFixedLengthResponse(status, NanoHTTPD.MIME_PLAINTEXT, msg)

    /** &url= 之前的头参数全是安全字符（token hex、sid urlsafe、do、xyproxy），直接切。 */
    private fun parseHeadParams(head: String): Map<String, String> {
        if (head.isBlank()) return emptyMap()
        val out = mutableMapOf<String, String>()
        head.split("&").forEach { part ->
            val eq = part.indexOf('=')
            if (eq > 0) out[part.substring(0, eq)] = part.substring(eq + 1)
        }
        return out
    }

    private fun decodeTargetOnce(rawTarget: String): String? {
        if (rawTarget.startsWith("http://") || rawTarget.startsWith("https://")) return rawTarget
        return runCatching { URLDecoder.decode(rawTarget, Charsets.UTF_8.name()) }.getOrNull()
    }

    /** 拒绝回环/私网/链路本地（只认字面 IP，不做 DNS 解析，避免阻塞与重绑定误判）。 */
    private fun isAllowedTarget(target: String): Boolean {
        val uri = runCatching { URI(target) }.getOrNull() ?: return false
        val scheme = uri.scheme?.lowercase() ?: return false
        if (scheme != "http" && scheme != "https") return false
        val host = uri.host?.lowercase() ?: return false
        if (host == "localhost" || host.endsWith(".localhost")) return false
        return !isPrivateOrLoopbackIp(host)
    }

    private fun isPrivateOrLoopbackIp(host: String): Boolean {
        if (host == "::1" || host == "0:0:0:0:0:0:0:1") return true
        val parts = host.split(".")
        if (parts.size != 4) return false
        val a = parts[0].toIntOrNull() ?: return false
        val b = parts[1].toIntOrNull() ?: return false
        return when {
            a == 127 -> true
            a == 10 -> true
            a == 172 && b in 16..31 -> true
            a == 192 && b == 168 -> true
            a == 169 && b == 254 -> true
            else -> false
        }
    }

    private fun hostOf(target: String): String =
        runCatching { URI(target).host ?: "?" }.getOrDefault("?")

    private fun parseHeadersJson(json: String): Map<String, String> {
        if (json.isBlank()) return emptyMap()
        return runCatching {
            Json.parseToJsonElement(json).jsonObject.entries.associate { (k, v) ->
                k to (v as? JsonPrimitive)?.contentOrNull.orEmpty()
            }
        }.getOrDefault(emptyMap())
    }

    /** 正文去空白/BOM 后以 #EXTM3U 开头即判定为播放列表。 */
    private fun ByteArray.isPlaylist(): Boolean {
        var i = 0
        while (i < size && (this[i] == ' '.code.toByte() || this[i] == '\t'.code.toByte() ||
                this[i] == '\r'.code.toByte() || this[i] == '\n'.code.toByte())
        ) i++
        if (size - i >= 3 && this[i] == 0xEF.toByte() && this[i + 1] == 0xBB.toByte() &&
            this[i + 2] == 0xBF.toByte()
        ) i += 3
        val head = "#EXTM3U".toByteArray(Charsets.UTF_8)
        if (size - i < head.size) return false
        for (j in head.indices) if (this[i + j] != head[j]) return false
        return true
    }
}
