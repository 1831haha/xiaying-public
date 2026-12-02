package com.movieshell.data.source

import android.util.Log
import com.movieshell.core.log.LogBus
import com.movieshell.player.MagnetStreamLogic
import fi.iki.elonen.NanoHTTPD
import fi.iki.elonen.NanoHTTPD.IHTTPSession
import fi.iki.elonen.NanoHTTPD.Response
import java.io.ByteArrayInputStream
import java.net.InetAddress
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
 *   开关关时服务进直通模式（只验 token、不调桥，直接 302 回直链），
 *   不推空串——推空串会让规则拼出 "&url=https://…" 被白名单拒绝，
 *   等于回到 1.5.1 的病态（TA 复审 M13）。直通只是兜底：关开关时
 *   真正走壳子过滤的是解析出口的 unwrap（PlayResolver.resolvePlayUrl）。
 * - 规则身份用随机 sid（桥侧发，见 pyspider_bridge._proxy_sids），
 *   不拼规则路径（中文、+、& 会把缓存键搞丢）；请求再带每进程随机
 *   token（query 参数，常量时间比较，不写日志），防本机其它应用蹭用。
 * - 取流走规则自带的 localProxy（桥 proxy_video，字节直传）；失败
 *   （桥失败/超时/规则回 4xx/5xx/超大）一律 302 回原始直链，不让
 *   能播的变不能播（M9）；code=2/3 按 TVBox 约定 302 到 data。
 * - 目标地址拒绝回环/私网/链路本地（字面 IP 直接判；域名解析全部
 *   A/AAAA，任一非公网即拒绝，防 DNS 重绑定；解析失败时放行，失败
 *   由 localProxy→302 兜底）；并发用 Semaphore(2) 闸，超限 503 + Retry-After。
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
    private val errorCount = AtomicLong(0)
    fun stats(): Triple<Long, Long, Long> =
        Triple(hitCount.get(), redirectCount.get(), busyCount.get())

    /** 代理取流失败次数（桥失败/超时/协议错，统一 302 回直链的那些）。 */
    fun errorCount(): Long = errorCount.get()

    @Volatile
    private var server: NanoHTTPD? = null

    @Volatile
    private var baseUrl: String? = null

    /** v1.5.11：懒启动＋崩溃自愈——上次被用到的时间（epoch 毫秒；0=从未用过）。 */
    @Volatile
    private var lastUsedAt: Long = 0L

    /**
     * v1.5.11 fix1（WorkBuddy P1-1）：播放会话是否存活。EngineHost.play()
     * 提交起播时置 true，EngineHost.stop() 时清 false。会话存活（含暂停、
     * 后台暂停）期间清扫线程不得停服——播放器手里已下发的代理 URL 是
     * 规则执行时一次性拼出的，播放中不再重取；停服会让暂停超 10 分钟再按
     * 播放打到死端口报错（旧版常驻无此问题，是懒启动引入的回归）。
     * 只认“会话存活”，不认“正在出声”：暂停、全量缓冲后无请求时也保住。
     */
    @Volatile
    private var playbackActive = false

    fun setPlaybackActive(active: Boolean) {
        playbackActive = active
    }

    fun isPlaybackActive(): Boolean = playbackActive

    /** v1.5.11：空闲多久停服（10 分钟不用就停，下次播放再起）。 */
    const val IDLE_STOP_TIMEOUT_MS = 10 * 60 * 1000L

    /** v1.5.11：清扫线程巡查间隔（60 秒）。 */
    private const val SWEEP_INTERVAL_MS = 60_000L

    @Volatile
    private var sweeperStarted = false

    /** v1.5.11：纯函数——服务存活且空闲超限即该停（单测覆盖）。
     * fix1：播放会话存活时不算空闲（见 playbackActive 注释）。 */
    fun shouldStopIdle(
        nowMs: Long,
        lastUsedMs: Long,
        timeoutMs: Long = IDLE_STOP_TIMEOUT_MS,
        playbackActive: Boolean = false,
    ): Boolean =
        !playbackActive && lastUsedMs > 0L && nowMs >= lastUsedMs && nowMs - lastUsedMs > timeoutMs

    /**
     * TA 复审 M13：开关关 ≠ 不注入。关掉时规则照旧拼出代理地址，服务
     * 改走直通模式——只验 token、不调桥，直接 302 回原始直链。开关只
     * 决定“规则去广告与否”，不决定服务起不起、基址推不推。
     * 注意直通不是完整的“关”：302 在 HTTP 层内部跟随，外层
     * AdFiltering 只看到带 xyproxy=1 的原地址、会直接透传——关开关时
     * 真正走壳子过滤的是解析出口的 unwrap（PlayResolver.resolvePlayUrl），
     * 直通分支只是不经解析的重播/重试路径的兜底。
     */
    @Volatile
    private var passThrough = false

    fun setPassThrough(value: Boolean) {
        passThrough = value
    }

    /** GPT 复审 F9：只看 baseUrl != null 不够——服务异常死亡后旧基址还在，
     * 调用方会继续注入一个连不上的端口。按线程实际存活检查。 */
    fun isRunning(): Boolean = server?.isAlive() == true && baseUrl != null

    /**
     * TA 复审 M8：把代理地址还原成原始直链，供播放历史落库与身份键用。
     * 代理 URL 的端口与 token 每次启动都变，直接存会让「继续观看」
     * 打开死链、vodId 为空时身份键也对不上。非代理地址或解析失败原样返回。
     */
    fun unwrap(url: String): String {
        val uri = runCatching { URI(url) }.getOrNull() ?: return url
        val host = uri.host?.lowercase() ?: return url
        if (host != "127.0.0.1" && host != "::1" && host != "localhost") return url
        if ((uri.path ?: "/") != "/proxy") return url
        val rawQuery = uri.rawQuery ?: return url
        if (!rawQuery.contains("$PROXY_MARKER=1")) return url
        val rawTarget = when {
            rawQuery.startsWith("url=") -> rawQuery.removePrefix("url=")
            rawQuery.contains("&url=") -> rawQuery.substringAfter("&url=")
            else -> return url
        }
        if (rawTarget.isBlank()) return url
        return decodeTargetOnce(rawTarget) ?: url
    }

    /**
     * 打日志用的地址：先 unwrap；unwrap 没变化且仍是代理地址时只打 host，
     * 不把 token 打进日志（TA 二轮 P2：unwrap 失败分支会漏 token）。
     */
    fun logUrl(url: String): String {
        val unwrapped = unwrap(url)
        if (unwrapped != url) return unwrapped
        val uri = runCatching { URI(url) }.getOrNull() ?: return url
        val host = uri.host?.lowercase() ?: return url
        return if ((host == "127.0.0.1" || host == "::1" || host == "localhost") &&
            (uri.path ?: "/") == "/proxy"
        ) "本机代理地址" else url
    }

    /**
     * 幂等启动。成功返回注入基址
     * "http://127.0.0.1:<端口>/proxy?token=<token>"（getProxyUrl 再拼
     * &do=py&sid=…&xyproxy=1，规则再拼 &url=）；失败返回 null，调用方
     * 注入空串走直链降级。
     * v1.5.11：懒启动——空闲超 10 分钟由清扫线程停服，下次播放再起；
     * 崩溃自愈——服务死了清陈旧引用，下次调用重绑。
     */
    @Synchronized
    fun ensureStarted(): String? {
        // GPT 复审 F9：服务死了就清理并重绑（端口会变，Python 侧下次
        // python() 见基址变了会重推新基址；在播的旧端口 URL 无法挽回，
        // 但新播放不再拿死端口）。
        val alive = server
        if (alive != null && baseUrl != null) {
            if (alive.isAlive()) {
                lastUsedAt = System.currentTimeMillis()
                return baseUrl
            }
            Log.w(TAG, "PY 本机代理服务已停止，重绑")
            LogBus.w(TAG, "PY 本机代理服务已停止，重绑")
            server = null
            baseUrl = null
        }
        return try {
            val srv = Server()
            srv.start()
            val port = srv.listeningPort
            val base = "http://127.0.0.1:$port/proxy?token=$tokenHex"
            server = srv
            baseUrl = base
            lastUsedAt = System.currentTimeMillis()
            startSweeperOnce()
            Log.i(TAG, "PY 本机代理已启动：127.0.0.1:$port（仅本机）")
            LogBus.i(TAG, "PY 本机代理已启动（仅本机）")
            base
        } catch (e: Exception) {
            Log.w(TAG, "PY 本机代理启动失败，规则走直链", e)
            LogBus.w(TAG, "PY 本机代理启动失败，规则走直链：${e.message}")
            null
        }
    }

    /** v1.5.11：停服并清基址（空闲清扫与崩溃清理共用；下次 ensureStarted() 重绑）。
     * fix1（TA P2-3）：只停“观测到的那一个”——若调用时 server 已被重建
     * （新播放调 ensureStarted 换了新实例），不动新服务。 */
    @Synchronized
    private fun stopServerLocked(expected: NanoHTTPD? = null) {
        val srv = server
        if (expected != null && srv !== expected) return
        server = null
        baseUrl = null
        runCatching { srv?.stop() }.onFailure { Log.w(TAG, "PY 本机代理停服失败", it) }
    }

    /** v1.5.11：清扫线程（daemon，首次启动时起一次）：每 60 秒查一次——
     * 存活且空闲超 10 分钟则停服（不用时不常驻）；server 非空但已死
     * 则清陈旧引用并记日志，下次 ensureStarted() 重绑。 */
    private fun startSweeperOnce() {
        if (sweeperStarted) return
        sweeperStarted = true
        Thread({
            while (true) {
                try {
                    Thread.sleep(SWEEP_INTERVAL_MS)
                } catch (e: InterruptedException) {
                    return@Thread
                }
                sweepOnce()
            }
        }, "py-proxy-sweeper").apply {
            isDaemon = true
            start()
        }
    }

    /** v1.5.11：一次清扫（供清扫线程调用）。
     * fix1（TA P2-3）：观测（读 server/lastUsedAt）与停服分两步走有竞态——
     * 判后、停前可能有新播放拿锁刷新 lastUsedAt 并拿到基址；停服动作一律
     * 走锁内复验的 stopIfIdleLocked()，不直接停。 */
    private fun sweepOnce() {
        val srv = server ?: return
        if (!srv.isAlive()) {
            Log.w(TAG, "PY 本机代理已死，清陈旧引用，下次播放重建")
            LogBus.w(TAG, "PY 本机代理已死，清陈旧引用，下次播放重建")
            stopServerLocked(expected = srv)
            return
        }
        stopIfIdleLocked()
    }

    /** 锁内复验空闲才停（供清扫线程调用；判与停同一把锁，堵住竞态）。 */
    @Synchronized
    private fun stopIfIdleLocked() {
        val srv = server ?: return
        if (!srv.isAlive()) {
            stopServerLocked(expected = srv)
            return
        }
        if (!shouldStopIdle(System.currentTimeMillis(), lastUsedAt, playbackActive = playbackActive)) return
        Log.i(TAG, "PY 本机代理空闲超 10 分钟，停服")
        LogBus.i(TAG, "PY 本机代理空闲超 10 分钟，停服")
        stopServerLocked(expected = srv)
    }

    private class Server : NanoHTTPD("127.0.0.1", 0) {
        override fun serve(session: IHTTPSession): Response = handle(session)
    }

    private fun handle(session: IHTTPSession): Response {
        // v1.5.11：任何一次请求都算“在用”，刷新空闲计时（清扫线程据此停服）。
        lastUsedAt = System.currentTimeMillis()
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
        // TA 复审 M3：目标地址在这里 decode 一次再传给桥——TVBox 的
        // localProxy 拿到的是解码后的地址，不 unquote 的规则也能用；
        // 榴莲自己的 unquote 对解码后的地址是 no-op。旧写法传编码原文，
        // quote 过的目标地址在不 unquote 的规则里取流失败、每次 302 直链，
        // 去广告等于没开。
        val target = decodeTargetOnce(rawTarget)
            ?: return text(NanoHTTPD.Response.Status.BAD_REQUEST, "bad url")
        // TA 复审 M13 直通模式：开关关时不调桥，直接 302 回直链。
        // token 照验（不做开放重定向）；不取流就不用验目标、不用占槽。
        // GPT 二轮 R4 附带：直通也不做开放重定向——只认 http(s) 目标。
        // 注意：直通的 302 在 HTTP 层内部跟随，外层 AdFiltering 只看到带
        // xyproxy=1 的原地址、会直接透传——所以开关关时真正走壳子过滤
        // 的是解析出口的 unwrap（PlayResolver.resolvePlayUrl），这里只是
        // 不经解析的重播/重试路径的兜底。
        if (passThrough) {
            val scheme = runCatching { URI(target).scheme?.lowercase() }.getOrNull()
            if (scheme != "http" && scheme != "https") {
                return text(NanoHTTPD.Response.Status.BAD_REQUEST, "bad url")
            }
            redirectCount.incrementAndGet()
            return redirect302(target)
        }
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
            val result = runBlocking { ChaquopyEngine.fetchProxyVideo(sid, target) }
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
            errorCount.incrementAndGet()
            Log.w(TAG, "代理取流失败，已 302 回直链 host=${hostOf(target)}")
            redirectCount.incrementAndGet()
            return redirect302(target)
        }
        val body = result.body
        val headers = parseHeadersJson(result.headersJson)
        when {
            result.code == 2 || result.code == 3 -> {
                // TVBox 约定：code=2 → 302 带 header 字典；code=3 → 302 到 data。
                // data 为空是规则写错了，仍回原始直链，不给播放器一个空 Location。
                // GPT 复审 F3：Location 必须过目标检查、且不能指回本代理（自循环）。
                // GPT 二轮 R2：相对 Location 先 resolve 成绝对地址再校验、再回。
                val location = body.toString(Charsets.UTF_8).ifBlank { target }
                val allowed = resolveRedirectTarget(location, target)
                if (allowed == null) {
                    errorCount.incrementAndGet()
                    Log.w(TAG, "拒绝非法重定向目标 host=${hostOf(location)}，302 回直链")
                    redirectCount.incrementAndGet()
                    return redirect302(target)
                }
                redirectCount.incrementAndGet()
                return redirect302(allowed, headers.takeIf { result.code == 2 })
            }
            result.status in 200..299 -> {
                if (body.size > MAX_BODY_BYTES) {
                    errorCount.incrementAndGet()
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
                // GPT 复审 F3 同类：自带 Location 也要过目标检查。
                // GPT 二轮 R2：相对 Location 先 resolve 成绝对地址，
                // 透传时把 Location 头也改写成绝对地址（原样回相对地址，
                // 播放器会按本代理 /proxy 去解，走到错误路径）。
                val location = headers.entries
                    .firstOrNull { it.key.equals("Location", ignoreCase = true) }?.value
                if (location != null) {
                    val allowed = resolveRedirectTarget(location, target)
                    if (allowed == null) {
                        errorCount.incrementAndGet()
                        Log.w(TAG, "拒绝规则自带 3xx 非法 Location host=${hostOf(location)}，302 回直链")
                        redirectCount.incrementAndGet()
                        return redirect302(target)
                    }
                    redirectCount.incrementAndGet()
                    val status = NanoHTTPD.Response.Status.lookup(result.status)
                        ?: NanoHTTPD.Response.Status.FOUND
                    val r = NanoHTTPD.newFixedLengthResponse(
                        status, result.mime.ifBlank { NanoHTTPD.MIME_PLAINTEXT },
                        ByteArrayInputStream(body), body.size.toLong(),
                    )
                    headers.forEach { (k, v) ->
                        if (k.equals("Location", ignoreCase = true)) r.addHeader(k, allowed)
                        else r.addHeader(k, v)
                    }
                    return r
                }
                redirectCount.incrementAndGet()
                return redirect302(target)
            }
            else -> {
                // 4xx/5xx/413：失败一律回直链（M9），不把代理的失败变成播不了。
                errorCount.incrementAndGet()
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
        val rangeHeader = session.headers["range"]
        // GPT 复审注记：范围起点超出正文是 416，不是 200 整段。
        if (isUnsatisfiableRange(rangeHeader, body.size.toLong())) {
            val r = NanoHTTPD.newFixedLengthResponse(
                NanoHTTPD.Response.Status.RANGE_NOT_SATISFIABLE, NanoHTTPD.MIME_PLAINTEXT, "",
            )
            r.addHeader("Content-Range", "bytes */${body.size}")
            copySafeHeaders(r, headers)
            return r
        }
        val range = MagnetStreamLogic.parseRange(rangeHeader, body.size.toLong())
        // GPT 复审 F7：HEAD 只回头，但 Content-Length 必须与 GET 一致
        // （整段或切片长度），原来无条件写 0，播放器按 0 会判空。
        // NanoHTTPD 实测：空流 + 声明长度只写头不写体，正合 HEAD 语义。
        if (session.method == NanoHTTPD.Method.HEAD) {
            val len = range?.let { it.end - it.start + 1 } ?: body.size.toLong()
            val status = if (range != null) NanoHTTPD.Response.Status.PARTIAL_CONTENT
                else NanoHTTPD.Response.Status.OK
            val r = NanoHTTPD.newFixedLengthResponse(
                status, mime, ByteArrayInputStream(ByteArray(0)), len,
            )
            r.addHeader("Accept-Ranges", "bytes")
            if (range != null) {
                r.addHeader("Content-Range", "bytes ${range.start}-${range.end}/${body.size}")
            }
            copySafeHeaders(r, headers)
            if (isPlaylist) r.addHeader("Cache-Control", "no-store")
            return r
        }
        // Range 切 206（S2 顺手做；播放列表一般不带 Range，复用磁力同款解析）。
        if (range != null) {
            val start = range.start.toInt()
            val end = range.end.toInt()
            val slice = body.copyOfRange(start, end + 1)
            val r = NanoHTTPD.newFixedLengthResponse(
                NanoHTTPD.Response.Status.PARTIAL_CONTENT, mime,
                ByteArrayInputStream(slice), slice.size.toLong(),
            )
            r.addHeader("Accept-Ranges", "bytes")
            r.addHeader("Content-Range", "bytes $start-$end/${body.size}")
            copySafeHeaders(r, headers)
            if (isPlaylist) r.addHeader("Cache-Control", "no-store")
            return r
        }
        val r = NanoHTTPD.newFixedLengthResponse(
            NanoHTTPD.Response.Status.OK, mime,
            ByteArrayInputStream(body), body.size.toLong(),
        )
        r.addHeader("Accept-Ranges", "bytes")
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

    /** Range 头语法合法且起点 ≥ 正文长度 → 416；语法不合法的按无 Range 处理。 */
    private fun isUnsatisfiableRange(header: String?, total: Long): Boolean {
        if (header.isNullOrBlank() || total <= 0) return false
        val m = Regex("""bytes=(\d*)-(\d*)""").find(header.trim()) ?: return false
        val a = m.groupValues[1]
        if (a.isEmpty()) return false // 后缀范围（bytes=-N）：parseRange 当整段，不判 416
        val start = a.toLongOrNull() ?: return false
        return start >= total
    }

    /** code=2/3 与规则自带 3xx 的 Location 必须过同一道目标检查，且绝不能指回本代理（自循环）。 */

    /**
     * GPT 二轮 R2：相对 Location 先按原始目标地址 resolve 成绝对地址再校验——
     * 直接拒掉会把 CDN/代理回的合法相对跳转也断掉（回落 302 直链丢去广告）。
     * 注意返回的是 resolve 后的绝对地址：原样回相对 Location 的话，播放器
     * 会按请求地址（本代理 /proxy）去解，走到错误路径。非法返回 null，
     * 调用方 302 回直链。
     */
    private fun resolveRedirectTarget(location: String, base: String): String? {
        val resolved = runCatching { URI(base).resolve(location) }.getOrNull() ?: return null
        val absolute = resolved.toString()
        if (!isAllowedTarget(absolute)) return null
        val host = resolved.host?.lowercase() ?: return null
        val port = server?.listeningPort ?: -1
        val isLoopbackHost = host == "127.0.0.1" || host == "::1" || host == "localhost"
        if (isLoopbackHost && port > 0 && resolved.port == port &&
            (resolved.path ?: "/") == "/proxy"
        ) return null
        return absolute
    }

    /**
     * 拒绝回环/私网/链路本地。GPT 复审 F2：只认字面 IP 不够——域名解析到
     * 私网就绕过去了。字面 IP 直接判；域名解析全部 A/AAAA，任一非公网
     * 即拒绝（防 DNS 重绑定到私网）。解析失败时放行：localProxy 自己
     * 取也会失败，随后 302 回直链，不把一次 DNS 抖动变成播不了。
     * 残留 TOCTOU（检查与取流两次解析结果可能不同）已知：规则本身在
     * 进程内就有完整联网能力，这道检查只是纵深防御，见设计文档。
     */
    private fun isAllowedTarget(target: String): Boolean {
        val uri = runCatching { URI(target) }.getOrNull() ?: return false
        val scheme = uri.scheme?.lowercase() ?: return false
        if (scheme != "http" && scheme != "https") return false
        val host = uri.host?.lowercase() ?: return false
        if (host == "localhost" || host.endsWith(".localhost")) return false
        // GPT 二轮 R1：DNS 解析失败必须拒绝，不能放行——放行等于把安全检查
        // 交给规则自己的客户端二次解析，第二次解析到私网就绕过去了。
        // 解析失败（DNS 故障）与解析到私网（命中拦截）分开记。
        val addrs = runCatching { InetAddress.getAllByName(host) }.getOrNull()
            ?: run {
                Log.w(TAG, "代理目标 DNS 解析失败，拒绝：$host")
                return false
            }
        // GPT 三轮备注：解析成功但命中非公网地址时也记一条，否则拦截是静默的。
        val blocked = addrs.firstOrNull { isNonPublicIp(it) }
        if (blocked != null) {
            Log.w(TAG, "拒绝代理目标（非公网地址）：$host -> ${blocked.hostAddress}")
            return false
        }
        return true
    }

    /** 任一谓词命中即非公网；另补 isSiteLocalAddress 不认的 ULA 与 CGNAT。 */
    private fun isNonPublicIp(addr: InetAddress): Boolean {
        if (addr.isLoopbackAddress || addr.isLinkLocalAddress || addr.isSiteLocalAddress ||
            addr.isMulticastAddress || addr.isAnyLocalAddress
        ) return true
        val raw = addr.address
        // IPv4-mapped IPv6 ::ffff:a.b.c.d：按内嵌 IPv4 再判。
        if (raw.size == 16 && raw.slice(0..9).all { it == 0.toByte() } &&
            raw[10] == 0xFF.toByte() && raw[11] == 0xFF.toByte()
        ) {
            return isNonPublicIpv4(raw.copyOfRange(12, 16))
        }
        // ULA fc00::/7（isSiteLocalAddress 只认 fec0::/10，不含 ULA）。
        if (raw.size == 16 && (raw[0].toInt() and 0xFE) == 0xFC) return true
        if (raw.size == 4) return isNonPublicIpv4(raw)
        return false
    }

    private fun isNonPublicIpv4(raw: ByteArray): Boolean {
        val a = raw[0].toInt() and 0xFF
        val b = raw[1].toInt() and 0xFF
        return when {
            a == 0 -> true // 0.0.0.0/8
            a == 10 -> true
            a == 127 -> true
            a == 100 && b in 64..127 -> true // CGNAT 100.64/10
            a == 169 && b == 254 -> true
            a == 172 && b in 16..31 -> true
            a == 192 && b == 168 -> true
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
