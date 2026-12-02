package com.movieshell.data.download

import android.app.DownloadManager as SystemDownloadManager
import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import com.movieshell.core.log.LogBus
import com.movieshell.data.source.CmsApi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Request
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.InputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * v1.5.11：详情页封面存相册。
 *
 * - http(s) 图：先用 OkHttp 下字节（走壳子现有 client：代理与 Cookie 由
 *   client 拦截器提供；请求另带本站 origin 作 Referer，防盗链），
 *   再经 MediaStore 写进系统相册（Pictures/侠影），同步知道成败；
 *   API 26–28 不支持 MediaStore 相对路径，改走系统 DownloadManager
 *   入队（无须存储权限，请求同样带 Referer；成败以入队为准，文案如实说
 *   “已加入下载”，不承诺已存好）。
 * - file:// 与 content://：直接读字节，同样经 MediaStore 写相册；
 *   API 26–28 无此路，明确报不支持，不静默失败。
 * - 绝不自己写文件到公开目录；文件名只取 URL 尾段并消毒，防路径穿越。
 */
object CoverSaver {
    private const val TAG = "CoverSaver"

    /** 单张封面字节上限（20MB；超限拒绝，不把大图读进内存）。 */
    internal const val MAX_IMAGE_BYTES = 20 * 1024 * 1024

    sealed interface SaveResult {
        /** queued=true：只入了系统下载队列（API 26–28 的 DownloadManager 路）。 */
        data class Ok(val fileName: String, val queued: Boolean = false) : SaveResult
        data class Failed(val reason: String) : SaveResult
    }

    suspend fun saveToGallery(context: Context, url: String): SaveResult =
        withContext(Dispatchers.IO) {
            if (url.isBlank()) return@withContext SaveResult.Failed("没有可保存的封面")
            val fileName = fileNameFromUrl(url)
            val bytes = runCatching { readImageBytes(context, url) }.getOrElse { e ->
                // v1.5.11 fix1（WorkBuddy P2-3）：只把 HTTP 状态码带给用户
                //（反盗链 403 之类才有排查意义）；其他异常（含本地路径）不原样外露。
                val httpCode = e.message?.takeIf { it.startsWith("HTTP ") }
                return@withContext SaveResult.Failed(
                    if (httpCode != null) "封面下载失败：$httpCode" else "封面下载失败",
                )
            }
            if (bytes.isEmpty() || bytes.size > MAX_IMAGE_BYTES) {
                return@withContext SaveResult.Failed("封面过大或为空，无法保存")
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                saveViaMediaStore(context, fileName, bytes)
            } else {
                saveViaSystemDownloadManager(context, url, fileName)
            }
        }

    /** URL 尾段消毒成文件名：只留字母数字与 ._-，无可用名时按时间生成。 */
    internal fun fileNameFromUrl(url: String): String {
        // java.net.URI（不用 android.net.Uri，纯函数才能进 JVM 单测）。
        val raw = runCatching { java.net.URI(url).path }.getOrNull()
            .orEmpty().substringAfterLast('/').substringBefore("?").substringBefore("#")
        val cleaned = raw.filter { it.isLetterOrDigit() || it == '.' || it == '-' || it == '_' }
            .take(80)
        val ext = cleaned.substringAfterLast('.', "").lowercase()
        val imageExt = when (ext) {
            "jpg", "jpeg", "png", "webp", "gif" -> ext
            else -> "jpg"
        }
        val base = cleaned.substringBeforeLast('.').ifBlank { "cover" }
        val ts = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        return if (cleaned.isBlank()) "cover_$ts.jpg" else "${base}_$ts.$imageExt"
    }

    /** 按扩展名取 MIME（MediaStore 写盘用）。 */
    internal fun mimeFromFileName(fileName: String): String =
        when (fileName.substringAfterLast('.', "").lowercase()) {
            "png" -> "image/png"
            "webp" -> "image/webp"
            "gif" -> "image/gif"
            else -> "image/jpeg"
        }

    /** 封面 URL 自身的 origin（scheme + host + "/"，有端口时带端口），作 Referer
     * 防盗链；非 http(s) 或解析失败回 null。纯函数，可单测。 */
    internal fun refererFor(url: String): String? {
        val uri = runCatching { java.net.URI(url) }.getOrNull() ?: return null
        val scheme = uri.scheme?.lowercase() ?: return null
        if (scheme != "http" && scheme != "https") return null
        val host = uri.host?.lowercase() ?: return null
        val authority = if (uri.port == -1) host else "$host:${uri.port}"
        return "$scheme://$authority/"
    }

    /** 限量流式读：最多读 maxBytes 字节，读到第 maxBytes+1 字节即抛“图片过大”，
     * 不把超大响应全量读进内存。纯函数（InputStream），可单测。 */
    internal fun readCappedBytes(stream: InputStream, maxBytes: Int = MAX_IMAGE_BYTES): ByteArray {
        val out = ByteArrayOutputStream()
        val buf = ByteArray(8192)
        var total = 0L
        while (true) {
            val n = stream.read(buf)
            if (n < 0) break
            total += n
            if (total > maxBytes) throw IllegalStateException("图片过大")
            out.write(buf, 0, n)
        }
        return out.toByteArray()
    }

    private fun readImageBytes(context: Context, url: String): ByteArray {
        return when {
            url.startsWith("http://") || url.startsWith("https://") -> {
                val builder = Request.Builder().url(url)
                // v1.5.11 fix1（WorkBuddy P2-3）：HttpClient 拦截器链只有 UA/
                // 重试/日志 + 内存 CookieJar，没有 Referer 拦截器——反盗链的
                // 封面站不带 Referer 会 403；这里显式带本站 origin。
                refererFor(url)?.let { builder.header("Referer", it) }
                val req = builder.build()
                CmsApi.defaultClient().newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) throw IllegalStateException("HTTP ${resp.code}")
                    val body = resp.body ?: throw IllegalStateException("空响应")
                    val len = body.contentLength()
                    if (len > MAX_IMAGE_BYTES) throw IllegalStateException("图片过大")
                    // v1.5.11 fix1（TA P2-4）：contentLength=-1（chunked/无头）时
                    // 前置检查失效，body.bytes() 会全量入内存；改流式限量读，
                    // 超 MAX 即停，超大响应到不了 OOM。
                    body.byteStream().use { readCappedBytes(it) }
                }
            }
            url.startsWith("file://") -> {
                File(java.net.URI(url).path ?: throw IllegalStateException("无效地址")).readBytes()
            }
            url.startsWith("content://") -> {
                context.contentResolver.openInputStream(Uri.parse(url))?.use { it.readBytes() }
                    ?: throw IllegalStateException("无法读取图片")
            }
            else -> throw IllegalStateException("不支持的图片地址")
        }
    }

    private fun saveViaMediaStore(context: Context, fileName: String, bytes: ByteArray): SaveResult {
        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, fileName)
            put(MediaStore.Images.Media.MIME_TYPE, mimeFromFileName(fileName))
            put(MediaStore.Images.Media.RELATIVE_PATH, Environment.DIRECTORY_PICTURES + "/侠影")
            put(MediaStore.Images.Media.IS_PENDING, 1)
        }
        val uri = context.contentResolver.insert(
            MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values,
        ) ?: return SaveResult.Failed("保存失败：无法创建相册文件")
        return try {
            context.contentResolver.openOutputStream(uri)?.use { it.write(bytes) }
                ?: run {
                    runCatching { context.contentResolver.delete(uri, null, null) }
                    return SaveResult.Failed("保存失败：无法写入相册")
                }
            values.clear()
            values.put(MediaStore.Images.Media.IS_PENDING, 0)
            context.contentResolver.update(uri, values, null, null)
            SaveResult.Ok(fileName)
        } catch (e: Exception) {
            LogBus.w(TAG, "封面保存失败：${e.message}")
            runCatching { context.contentResolver.delete(uri, null, null) }
            SaveResult.Failed("保存失败：${e.message}")
        }
    }

    /** API 26–28：系统 DownloadManager 入队（只支持 http(s) 图）。 */
    private fun saveViaSystemDownloadManager(context: Context, url: String, fileName: String): SaveResult {
        if (!url.startsWith("http://") && !url.startsWith("https://")) {
            return SaveResult.Failed("该图片地址暂不支持保存")
        }
        return runCatching {
            val req = SystemDownloadManager.Request(Uri.parse(url))
                .setTitle(fileName)
                .setDestinationInExternalPublicDir(Environment.DIRECTORY_PICTURES, "侠影/$fileName")
                .setNotificationVisibility(SystemDownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
            // v1.5.11 fix1（WorkBuddy P2-2）：带本站 origin 作 Referer，CMS 封面
            // 多有 Referer 反盗链，不带大概率 403；入队只代表进了队列，失败
            // 只有系统通知栏一条记录，文案仍按“已加入下载”说，不承诺已存好。
            refererFor(url)?.let { req.addRequestHeader("Referer", it) }
            val dm = context.getSystemService(Context.DOWNLOAD_SERVICE) as SystemDownloadManager
            dm.enqueue(req)
            SaveResult.Ok(fileName, queued = true)
        }.getOrElse { e ->
            LogBus.w(TAG, "封面保存入队失败：${e.message}")
            SaveResult.Failed("保存失败：${e.message}")
        }
    }
}
