package com.movieshell.data.store

import android.content.Context
import android.os.SystemClock
import com.movieshell.core.log.LogBus
import com.movieshell.core.util.ExecutableTrust
import com.movieshell.core.util.StoragePaths
import com.movieshell.data.source.CmsApi
import com.movieshell.core.net.DEFAULT_UA_BARE
import com.movieshell.data.source_mgr.SubSiteStore
import okhttp3.Request
import java.io.File
import java.net.URI
import java.security.MessageDigest
import java.util.concurrent.ConcurrentHashMap

/**
 * v0.8.0：订阅 spider jar 包的下载与缓存。
 *
 * TVBox 订阅顶层 `spider` 字段指定 jar（如 "./tvkj.jar"，相对订阅 URL 解析），
 * 里面是 csp_ 站对应的 Java spider 类。下载后缓存在
 * /storage/emulated/0/xiaying/jar/（走 StoragePaths），文件名
 * <订阅短id>_<jar名>，避免多订阅重名冲突。
 *
 * v0.171.0：spider 字段的 md5 段不再被丢弃。字段可能是 "URL;md5;哈希" 形态，
 * resolveJarUrl 解析相对地址时把 md5 段原样带在地址后面（带分号的串本身不是
 * 合法下载地址，下载与校验时由 ensureJar / cachedFile 先拆出 URL 与 md5）；
 * 有 md5 的 jar 下载后必验 md5，不符的直接丢弃不进缓存，残包不再当有效缓存。
 */
object JarSpiderStore {
    private const val TAG = "JarSpider"
    private val client by lazy { CmsApi.defaultClient() }

    /**
     * v1.5.1：md5 失败负缓存——同个 jar 10 分钟内只下一次，不反复拉。
     * 键是缓存文件名＋期望 md5（GPT 复审 M1：同个 jar 地址换订阅版本后
     * 期望 md5 变了，旧失败记录不能拦新版本的下载）；值是最近一次 md5
     * 失败的单调时钟毫秒数（SystemClock，避免系统时间回拨拉长冷却）。
     */
    private const val MD5_FAIL_COOLDOWN_MS = 10 * 60 * 1000L
    private val md5FailAt = ConcurrentHashMap<String, Long>()

    /** 负缓存键（纯函数，可单测）：期望 md5 为空时只按缓存文件名。 */
    fun md5FailureKey(subUrl: String, jarUrl: String, expectMd5: String?): String =
        "${cacheName(subUrl, jarUrl)}:${expectMd5?.lowercase().orEmpty()}"

    private fun inMd5Cooldown(subUrl: String, jarUrl: String, expectMd5: String?): Boolean {
        val at = md5FailAt[md5FailureKey(subUrl, jarUrl, expectMd5)] ?: return false
        return SystemClock.elapsedRealtime() - at < MD5_FAIL_COOLDOWN_MS
    }

    /** 地址中 URL 部分（分号之前）；无分号时原样返回。 */
    fun urlPart(jarUrl: String): String = jarUrl.substringBefore(";").trim()

    /**
     * 从 spider 字段（或已解析的 jar 地址）里取出 md5 段。
     * 支持 "URL;md5;哈希" 与 "URL;md5=哈希" 两种写法；无 md5 段返回 null。
     */
    fun extractMd5(field: String): String? {
        val parts = field.split(";").map { it.trim() }.filter { it.isNotEmpty() }
        if (parts.size < 2) return null
        for (i in 1 until parts.size) {
            val p = parts[i]
            if (p.equals("md5", ignoreCase = true) && i + 1 < parts.size) return parts[i + 1]
            if (p.startsWith("md5=", ignoreCase = true)) return p.substringAfter("=").trim().takeIf { it.isNotEmpty() }
        }
        return null
    }

    private fun md5Of(file: File): String {
        val md = MessageDigest.getInstance("MD5")
        file.inputStream().use { input ->
            val buf = ByteArray(8192)
            var n: Int
            while (input.read(buf).also { n = it } > 0) md.update(buf, 0, n)
        }
        return md.digest().joinToString("") { "%02x".format(it) }
    }

    /**
     * 相对订阅 URL 解析 spider 字段（如 "./tvkj.jar"）；绝对地址原样返回。
     * v0.171.0：分号后的 md5 段不再剥掉丢弃，随解析后的地址一起返回，
     * 供 ensureJar / cachedFile 校验用；下载时只取分号前的 URL 部分。
     */
    fun resolveJarUrl(subUrl: String, spiderField: String): String {
        val field = spiderField.trim()
        if (field.isBlank()) return ""
        // v0.11.5：spider 字段可能是 "URL;md5;哈希" 形态（如 newwex 的 .jpg 伪装 jar），
        // 分号后是校验指示；v0.171.0 起不再丢弃，校验段随地址返回给调用方
        val url = field.substringBefore(";").trim()
        val suffix = field.substringAfter(";", "").trim()
            .takeIf { it.isNotEmpty() }?.let { ";$it" }.orEmpty()
        if (url.startsWith("http", ignoreCase = true)) return url + suffix
        // v0.108.0 A2：同 SubSiteStore.resolveUrl，base path 为空时先补 "/"，否则
        // URI("http://a").resolve("b") 得 "http://ab" 畸形 host。
        return runCatching { SubSiteStore.ensureSlashPath(URI(subUrl.trim())).resolve(url).toString() + suffix }
            .getOrDefault("")
    }

    /** 缓存文件名（纯函数，可单测）。md5 段不参与文件名，换 md5 靠校验失效重下。 */
    fun cacheName(subUrl: String, jarUrl: String): String {
        val raw = urlPart(jarUrl).substringAfterLast('/').substringBefore('?').ifBlank { "spider.jar" }
        val safe = raw.replace(Regex("[^A-Za-z0-9._-]"), "_").takeLast(64)
        return "${SubSiteStore.subId(subUrl)}_$safe"
    }

    /**
     * 已缓存的 jar（不下载），没有返回 null。
     * 有 md5 段时必验 md5：不符说明是残包或被替换过的旧包，返回 null 让
     * 调用方重新下载；v1.5.1 起不符的文件不再直接删掉——订阅快照里的 md5
     * 可能是旧的（源端更新后配置没跟上），删了旧包站就全灭；旧包留着当
     * ensureJar 的降级 fallback，成功下载的新包会覆盖它。
     */
    fun cachedFile(context: Context, subUrl: String, jarUrl: String): File? {
        if (jarUrl.isBlank()) return null
        val f = File(StoragePaths.jarDir(context), cacheName(subUrl, jarUrl))
        if (!f.isFile || f.length() == 0L) return null
        val expect = extractMd5(jarUrl)
        if (expect != null) {
            val actual = runCatching { md5Of(f) }.getOrNull()
            if (actual == null || !actual.equals(expect, ignoreCase = true)) {
                LogBus.w(TAG, "jar 缓存 md5 不符，已留作降级、待重下：${f.name} 期望=$expect 实际=$actual 字节=${f.length()}")
                return null
            }
        }
        return f
    }

    /**
     * v1.5.1：下载重试用的破缓存地址（纯函数，可单测；nowMs 供测试固定）。
     * CDN 边缘可能缓存旧 jar，换个查询参数再下一次。
     */
    fun cacheBustingUrl(url: String, nowMs: Long = System.currentTimeMillis()): String {
        val sep = if (url.contains("?")) "&" else "?"
        return "$url${sep}cb=$nowMs"
    }

    /**
     * v1.5.1：下载失败时的降级旧包——缓存文件还在且是合法 zip 魔数就返回，
     * 让站先用上次验过的好 jar 顶着（订阅快照 md5 旧、源端刚换 jar 时，
     * 删旧包等于站直接全灭）。没有旧包返回 null。
     * v1.5.1（GPT 复审 staleFallback 条件）：降级文件本身不是信任凭证，
     * 真正的执行信任在 SpiderEngine.privateJarFile 的 ExecutableTrust
     * 锚定里——已有锚定时公开文件变了也不进执行，降级只负责把文件递过去；
     * 但无锚定（首次安装）且订阅带 md5 时，md5 不符的公开文件绝不能当
     * 第一份可信副本锚定，直接返回 null，让站空着等下次成功下载。
     * 调用前提（GPT 复审注记）：本函数只在 ensureJar 里 cachedFile()
     * 已验过 md5 并判不符后才调——闸门本身不重算文件 md5，别从别的
     * 路径直接调它，否则会误拒一个 md5 实际正确、只是还没锚定的文件。
     */
    private fun staleFallback(context: Context, subUrl: String, jarUrl: String): File? {
        val f = File(StoragePaths.jarDir(context), cacheName(subUrl, jarUrl))
        if (!f.isFile || f.length() == 0L || !fileHasJarMagic(f)) return null
        if (extractMd5(jarUrl) != null &&
            ExecutableTrust.registeredSha(context.filesDir, "jar:${f.name}") == null
        ) {
            LogBus.w(TAG, "jar 降级拒绝：无可信锚定且 md5 不符，首次安装不锚定旧包：${f.name}")
            return null
        }
        LogBus.w(TAG, "jar 下载失败，仍用旧缓存降级：${f.name}（md5 与当前订阅不符）")
        return f
    }

    /**
     * v1.4.20：http jar 地址改 https（纯函数，可单测）。
     * 只换 scheme，显式 :80 端口去掉，其余 host/path/query/fragment 原样。
     * 字符串级手术：URI 七参构造器会把已编码的百分号再编成 %25、把解码后
     * 的中文原样留下，两种都走样，所以只动 scheme 与末尾端口，不重组 URI。
     * 非 http 地址或解析失败返回 null。
     */
    fun toHttpsUrl(httpUrl: String): String? {
        val url = httpUrl.trim()
        if (!url.startsWith("http://", ignoreCase = true)) return null
        val uri = runCatching { URI(url) }.getOrNull() ?: return null
        if (!uri.scheme.equals("http", ignoreCase = true) || uri.host == null) return null
        val rest = url.substring(7) // 去掉 http://
        val authEnd = rest.indexOfFirst { it == '/' || it == '?' || it == '#' }
            .takeIf { it >= 0 } ?: rest.length
        val authority = rest.substring(0, authEnd)
        val tail = rest.substring(authEnd)
        // 端口只会出现在 authority 末尾（IPv6 的 ] 之后也一样）；uri.port 已
        // 确认是 80 时，最后一个冒号就是端口冒号，直接截掉。
        val fixedAuth = if (uri.port == 80) {
            val colon = authority.lastIndexOf(':')
            if (colon >= 0) authority.substring(0, colon) else authority
        } else {
            authority
        }
        return "https://${fixedAuth}${tail}"
    }

    /**
     * v1.4.20：jar 实际下载地址（纯函数，可单测）。
     * http 地址升级成 https 再下；升级失败返回 null，调用方拒绝下载，
     * 绝不回落去下 http 的 jar；https 与其他地址原样返回。
     */
    fun effectiveJarDownloadUrl(downloadUrl: String): String? {
        if (downloadUrl.startsWith("http://", ignoreCase = true)) return toHttpsUrl(downloadUrl)
        return downloadUrl
    }

    /** v1.4.20：zip 文件头魔数 PK\x03\x04（纯函数，可单测）。jar 本身就是 zip。 */
    fun isJarMagic(header: ByteArray): Boolean =
        header.size >= 4 && header[0] == 0x50.toByte() && header[1] == 0x4B.toByte() &&
            header[2] == 0x03.toByte() && header[3] == 0x04.toByte()

    /** v1.4.20：文件头 4 字节是不是 zip 魔数（纯 JVM，可单测）。 */
    fun fileHasJarMagic(file: File): Boolean {
        if (!file.isFile || file.length() < 4) return false
        val head = ByteArray(4)
        val n = runCatching { file.inputStream().use { it.read(head) } }.getOrDefault(-1)
        return n == 4 && isJarMagic(head)
    }

    /**
     * 确保 jar 在本地：有缓存直接用，否则下载。
     * v1.4.20：http 地址先改 https 试一次（只换 scheme，不动订阅 JSON
     * 本身的下载，也不放宽其他明文策略）；https 拿不到合法 jar 时仍拒绝，
     * 绝不回落去下 http 的 jar。必须在 IO 线程调用（同步网络 + 写文件）。
     * v1.5.1：下载失败重试一次（破缓存参数再下，CDN 边缘可能挂着旧 jar）；
     * 仍失败则降级用旧缓存（见 staleFallback），不让站直接全灭；md5
     * 失败 10 分钟内不再重复下载（负缓存），直接走降级。
     */
    fun ensureJar(context: Context, subUrl: String, jarUrl: String): File? {
        if (jarUrl.isBlank()) return null
        cachedFile(context, subUrl, jarUrl)?.let { return it }
        val downloadUrl = urlPart(jarUrl)
        val expectMd5 = extractMd5(jarUrl)
        if (downloadUrl.isBlank()) return null
        // S3：jar 是要进 DexClassLoader 的可执行代码，md5 也来自同一份订阅，
        // 中间人能同时换 jar 和 md5，所以明文 http 下载一律拒绝，不靠 md5 兜底。
        // 已缓存的旧 jar 不受影响（走 S2 的私有可信副本与摘要复验）。
        val effectiveUrl = effectiveJarDownloadUrl(downloadUrl) ?: run {
            LogBus.e(TAG, "jar 明文下载已拒绝（请改用 https 订阅地址）：$downloadUrl")
            return staleFallback(context, subUrl, jarUrl)
        }
        if (inMd5Cooldown(subUrl, jarUrl, expectMd5)) {
            LogBus.i(TAG, "jar md5 失败冷却中，跳过下载直接降级：$downloadUrl")
            return staleFallback(context, subUrl, jarUrl)
        }
        downloadJar(context, subUrl, jarUrl, effectiveUrl, expectMd5)?.let { return it }
        downloadJar(context, subUrl, jarUrl, cacheBustingUrl(effectiveUrl), expectMd5)?.let { return it }
        if (effectiveUrl != downloadUrl) {
            LogBus.e(TAG, "jar https 重试失败，仍拒绝明文下载：${downloadUrl}")
        }
        return staleFallback(context, subUrl, jarUrl)
    }

    /**
     * 从指定地址下载 jar 到缓存。调用方保证地址已是 https 或已处理过升级；
     * 本函数只下载这一个地址，失败不重试、不回落（重试由 ensureJar 做）。
     * 下载先写同目录临时文件，成功且 zip 魔数与 md5（有的话）通过后才改名进缓存；
     * 中途断网/被杀只留临时文件，正式缓存绝不会是半截包。
     * 必须在 IO 线程调用（同步网络 + 写文件）。
     */
    private fun downloadJar(
        context: Context,
        subUrl: String,
        jarUrl: String,
        downloadUrl: String,
        expectMd5: String?,
    ): File? {
        return runCatching {
            val req = Request.Builder().url(downloadUrl)
                .header("User-Agent", DEFAULT_UA_BARE).build()
            client.newCall(req).execute().use { resp ->
                // S3：https 被重定向降级到 http 同样拒绝，防中间人借重定向换包。
                if (resp.request.url.scheme.equals("http", ignoreCase = true)) {
                    LogBus.e(TAG, "jar 下载被重定向到明文，已拒绝：$downloadUrl")
                    return null
                }
                if (!resp.isSuccessful) {
                    LogBus.e(TAG, "jar 下载 HTTP ${resp.code}：$downloadUrl")
                    return null
                }
                val body = resp.body ?: return null
                val dir = StoragePaths.jarDir(context)
                val f = File(dir, cacheName(subUrl, jarUrl))
                val tmp = File(dir, "${f.name}.tmp")
                try {
                    tmp.outputStream().use { out -> body.byteStream().copyTo(out) }
                    if (tmp.length() == 0L) {
                        LogBus.e(TAG, "jar 下载为空：$downloadUrl")
                        return null
                    }
                    // v1.4.20：jar 必须是 zip；非 jar 内容（如 HTML 落地页）直接丢弃不进缓存。
                    if (!fileHasJarMagic(tmp)) {
                        LogBus.e(TAG, "jar 内容不是合法 zip，已丢弃：${downloadUrl}")
                        return null
                    }
                    if (expectMd5 != null) {
                        val actual = md5Of(tmp)
                        if (!actual.equals(expectMd5, ignoreCase = true)) {
                            // v1.5.1：md5 失败记期望/实际/字节数（取证：cycod 案里日志只有
                            // 一句话，分不清是快照 md5 旧还是 CDN 旧 jar），并进 10 分钟负缓存。
                            // 键带期望 md5（GPT 复审 M1），时间用单调时钟。
                            md5FailAt[md5FailureKey(subUrl, jarUrl, expectMd5)] = SystemClock.elapsedRealtime()
                            LogBus.e(TAG, "jar md5 校验失败，已丢弃：$downloadUrl 期望=$expectMd5 实际=$actual 字节=${tmp.length()}")
                            return null
                        }
                    }
                    if (!tmp.renameTo(f)) {
                        LogBus.e(TAG, "jar 落盘改名失败：${f.name}")
                        return null
                    }
                    // v1.5.1（GPT 复审 M2）：下载成功清掉该版本的失败记录，
                    // 否则旧负缓存会在订阅再换版本时拦住新下载。
                    md5FailAt.remove(md5FailureKey(subUrl, jarUrl, expectMd5))
                    LogBus.i(TAG, "jar 下载成功：${f.name}（${f.length()} 字节）")
                    f
                } finally {
                    runCatching { tmp.delete() }
                }
            }
        }.onFailure { LogBus.e(TAG, "jar 下载失败 $downloadUrl：${it.message}") }
            .getOrNull()
    }
}
