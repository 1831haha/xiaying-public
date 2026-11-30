package com.movieshell.data.novel

import android.util.Log
import com.movieshell.core.log.LogBus
import com.movieshell.data.source.ChaquopyEngine
import com.movieshell.data.source.PyEngine
import com.movieshell.domain.model.ChapterMeta
import com.movieshell.domain.model.NovelSearchResult
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put

/**
 * v0.64.0 PY 书源客户端：经 book_call 调书源规则文件的书源方法。
 *
 * 书源规则约定（.py 文件里的类）：
 * - bookSearch(key)      -> {"list": [{"book_id","book_name","author","cover"}]}
 * - bookDetail(book_id)   -> {"book_name","author","intro","cover",
 *                             "chapters": [{"title","url"}]}
 * - bookChapter(url)      -> {"content": "正文"}
 */
class PyBookApi(private val engine: PyEngine = ChaquopyEngine) {

    private val jsonLenient = Json { ignoreUnknownKeys = true; isLenient = true }

    /** 书籍信息（bookDetail 返回）。 */
    data class BookDetail(
        val name: String = "",
        val author: String? = null,
        val intro: String = "",
        val cover: String? = null,
        val chapters: List<ChapterMeta> = emptyList(),
    )

    /** 解开 {"ok":true,"data":{...}} 信封；失败返回 null。 */
    private fun envelope(text: String): JsonObject? = runCatching {
        val root = jsonLenient.parseToJsonElement(text).jsonObject
        if ((root["ok"] as? JsonPrimitive)?.contentOrNull != "true") {
            val err = root["error"]?.toString() ?: "未知错误"
            Log.w(TAG, "PY 书源返回失败: $err")
            LogBus.e(TAG, "PY 书源失败: $err")
            return null
        }
        (root["data"] as? JsonObject)
    }.getOrNull()

    private fun JsonObject.opt(key: String): String =
        (this[key] as? JsonPrimitive)?.contentOrNull.orEmpty()

    /** 搜书：信封失败返回空列表（老口径，供目录/详情等调用方；bookInvoke 抛异常时原样外抛，由上层 runCatching 记失败）。 */
    suspend fun search(rulePath: String, key: String): List<NovelSearchResult> {
        val args = buildJsonObject { put("key", key) }.toString()
        val data = envelope(engine.bookInvoke(rulePath, "bookSearch", args)) ?: return emptyList()
        return mapSearchList(data)
    }

    /**
     * 搜书（信封失败时抛异常，供 searchAllPy 轮次统计区分“失败”与“真没书”）——
     * TA 复审 P1-3：原来信封失败也回空列表，PY 规则坏了/网断了/桥超时全落
     * markEmpty，统计的 failed/timeout 在 PY 上永远是 0。
     */
    suspend fun searchOrThrow(rulePath: String, key: String): List<NovelSearchResult> {
        val args = buildJsonObject { put("key", key) }.toString()
        val data = envelope(engine.bookInvoke(rulePath, "bookSearch", args))
            ?: throw IllegalStateException("PY 书源返回失败")
        return mapSearchList(data)
    }

    private fun mapSearchList(data: JsonObject): List<NovelSearchResult> =
        (data["list"] as? JsonArray).orEmpty().mapNotNull { e ->
            val o = e as? JsonObject ?: return@mapNotNull null
            val name = o.opt("book_name")
            val id = o.opt("book_id")
            if (name.isBlank() || id.isBlank()) return@mapNotNull null
            NovelSearchResult(
                remoteId = id,
                title = name,
                author = o.opt("author").ifBlank { null },
                cover = o.opt("cover").ifBlank { null },
            )
        }

    /** 取书详情（含目录）。 */
    suspend fun detail(rulePath: String, bookId: String): BookDetail? {
        val args = buildJsonObject { put("book_id", bookId) }.toString()
        val data = envelope(engine.bookInvoke(rulePath, "bookDetail", args)) ?: return null
        val chapters = (data["chapters"] as? JsonArray).orEmpty().mapIndexedNotNull { i, e ->
            val o = e as? JsonObject ?: return@mapIndexedNotNull null
            val title = o.opt("title")
            val url = o.opt("url")
            if (title.isBlank() || url.isBlank()) return@mapIndexedNotNull null
            ChapterMeta(index = i, title = title, url = url)
        }
        return BookDetail(
            name = data.opt("book_name"),
            author = data.opt("author").ifBlank { null },
            intro = data.opt("intro"),
            cover = data.opt("cover").ifBlank { null },
            chapters = chapters,
        )
    }

    /** 取单章正文。 */
    suspend fun chapter(rulePath: String, url: String): String {
        val args = buildJsonObject { put("url", url) }.toString()
        val data = envelope(engine.bookInvoke(rulePath, "bookChapter", args)) ?: return ""
        return data.opt("content")
    }

    /**
     * v0.67.0：测试搜索连通性。
     * 成功返回书数；失败返回异常（携带桥返回的 error 信息，便于定位是文件坏了、方法缺失还是没结果）。
     */
    suspend fun testSearch(rulePath: String, key: String = "斗罗"): Result<Int> = runCatching {
        val args = buildJsonObject { put("key", key) }.toString()
        val raw = engine.bookInvoke(rulePath, "bookSearch", args)
        val root = jsonLenient.parseToJsonElement(raw).jsonObject
        val ok = (root["ok"] as? JsonPrimitive)?.contentOrNull == "true"
        if (!ok) {
            val err = (root["error"] as? JsonPrimitive)?.contentOrNull
                ?: root["error"]?.toString()
                ?: "未知错误"
            throw IllegalStateException(err.take(200))
        }
        val data = root["data"] as? JsonObject
            ?: throw IllegalStateException("返回格式异常：没有 data")
        (data["list"] as? JsonArray).orEmpty().size
    }

    companion object {
        private const val TAG = "PyBookApi"
    }
}
