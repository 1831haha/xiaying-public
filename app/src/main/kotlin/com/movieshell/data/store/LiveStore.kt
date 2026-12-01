package com.movieshell.data.store

import android.content.Context
import com.movieshell.core.log.LogBus
import com.movieshell.core.util.AtomicFile
import com.movieshell.core.util.StoragePaths
import com.movieshell.data.source.CmsApi
import com.movieshell.core.net.DEFAULT_UA
import com.movieshell.data.source.EpgFetcher
import com.movieshell.domain.model.PlayerEngine
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.supervisorScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.SetSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.URI

/** v1.4.8 A2：单频道偏好——只记与全局不同的项，缺省字段 = 跟随全局，不存默认值。 */
data class ChannelPref(
    val engine: PlayerEngine? = null,
    val scale: Int? = null,
    val lastUsed: Long = 0L,
)

/** 直播频道 */
@Serializable
data class LiveChannel(
    /** 稳定 id：sourceKey|url（跨刷新不变，收藏键用它） */
    val id: String = "",
    val name: String = "",
    val logo: String = "",
    val url: String = "",
    val group: String = "",
    val ua: String = "",
    val referer: String = "",
    val epgUrl: String = "",
    /**
     * v1.4.12 第 2 步：列表级 EPG（#EXTM3U x-tvg-url），频道无 epg 属性时用。
     * 与 epgUrl 分开存——订阅级 EPG 优先于它，合并不了就排不了序；
     * 老缓存 JSON 缺字段时取默认值，刷新后回填。
     */
    val playlistEpgUrl: String = "",
    val favorite: Boolean = false,
    /** manual / m3u:<订阅名> / plugin:<文件名> */
    val sourceKey: String = "",
    /** 手动添加的频道可删除 */
    val manual: Boolean = false,
    /**
     * v0.188.0 M29：过期标记。刷新失败的源不再直接消失，旧频道保留
     * 并标 stale=true（UI 侧据此展示“过期”徽标，见任务说明；字段带
     * 默认值，老缓存 JSON 缺字段时照常解析）。下次该源刷新成功即被
     * 新频道替换，stale 自然清除。
     */
    val stale: Boolean = false,
)

/** 直播订阅：M3U 订阅地址 / 本地 M3U 文件 */
@Serializable
data class LiveSource(
    val name: String = "",
    /** M3U_URL / LOCAL_FILE */
    val type: String = "M3U_URL",
    /** 地址或本地绝对路径 */
    val url: String = "",
    /** v1.4.12 第 2 步：该订阅的节目单地址（用户自填），空则用列表自带的 */
    val epg: String = "",
) {
    companion object {
        const val M3U_URL = "M3U_URL"
        const val LOCAL_FILE = "LOCAL_FILE"
    }
}

private val liveJson = Json { ignoreUnknownKeys = true; isLenient = true }

/**
 * 直播源管理（v0.24.0，单一 Store）。
 *
 * 来源：① M3U 订阅 URL（#EXTINF 解析台名/tvg-logo/group-title；#EXTM3U 的
 * x-tvg-url 做播放列表级 EPG；非 #EXTM3U 文本按 TXT“台名,地址”兜底）
 * ② 插件市场装的 live 插件：xiaying/live/ 目录下的 json 文件，顶层 lives 数组
 * （DsPlayer live 规范：{name,url,ua,epg}，url 必填）
 * ③ 手动添加的单个频道 ④ 本地 M3U 文件（SAF 导入，拷进 liveDir）。
 *
 * 频道 id = "sourceKey|url"，跨刷新稳定，收藏按 id 存。
 */
object LiveStore {

    private const val PREFS = "live_prefs"
    private const val KEY_SOURCES = "live_sources"
    private const val KEY_MANUAL = "live_manual"
    private const val KEY_FAVS = "live_favs"
    private const val KEY_GLOBAL_EPG = "live_global_epg"
    private const val KEY_FOLLOW_SOURCE_EPG = "live_follow_source_epg"

    private val _channels = MutableStateFlow<List<LiveChannel>>(emptyList())
    val channels: StateFlow<List<LiveChannel>> = _channels

    private val _sources = MutableStateFlow<List<LiveSource>>(emptyList())
    val sources: StateFlow<List<LiveSource>> = _sources

    // v0.158.0：全局节目单兜底（用户自填 XMLTV 地址，不内置任何源）；
    // 本源无 epg 时用它查正在播/下一档，填空则不兜底。
    private val _globalEpg = MutableStateFlow("")
    val globalEpg: StateFlow<String> = _globalEpg

    // v1.4.12 第 2 步：跟随电视源的 EPG（默认开，仿 globalEpg 的 KEY＋StateFlow
    // 写法）；关时不用电视源自带的节目单，只用全局兜底。
    private val _followSourceEpg = MutableStateFlow(true)
    val followSourceEpg: StateFlow<Boolean> = _followSourceEpg

    private var inited = false

    @Synchronized
    fun init(context: Context) {
        if (inited) return
        inited = true
        _sources.value = readSources(context)
        _globalEpg.value = prefs(context).getString(KEY_GLOBAL_EPG, "").orEmpty()
        _followSourceEpg.value = prefs(context).getBoolean(KEY_FOLLOW_SOURCE_EPG, true)
        // v0.188.0 M29：EPG 磁盘缓存目录（私有 filesDir，无需存储权限）。
        EpgFetcher.setCacheDir(File(context.filesDir, "epg_cache").also { it.mkdirs() })
    }

    fun globalEpgUrl(context: Context): String =
        prefs(context).getString(KEY_GLOBAL_EPG, "").orEmpty()

    fun setGlobalEpgUrl(context: Context, url: String) {
        val v = url.trim()
        _globalEpg.value = v
        prefs(context).edit().putString(KEY_GLOBAL_EPG, v).apply()
    }

    fun setFollowSourceEpg(context: Context, follow: Boolean) {
        _followSourceEpg.value = follow
        prefs(context).edit().putBoolean(KEY_FOLLOW_SOURCE_EPG, follow).apply()
    }

    /**
     * v1.4.12 第 2 步：本源 EPG 地址解析——频道 epg 属性 ＞ 订阅级 EPG ＞
     * 列表 x-tvg-url；跟随关时返回 ""（只用全局）。订阅按 sourceKey
     * "m3u:<订阅名>" 找 LiveSource.epg；插件/手动频道无订阅级地址。
     * 纯函数（不碰 prefs），单测直接验。
     */
    internal fun resolveSourceEpgUrl(
        channel: LiveChannel,
        sources: List<LiveSource>,
        followSourceEpg: Boolean,
    ): String {
        if (!followSourceEpg) return ""
        if (channel.epgUrl.isNotBlank()) return channel.epgUrl
        val sub = sources.firstOrNull { "m3u:${it.name}" == channel.sourceKey }
            ?.epg.orEmpty()
        if (sub.isNotBlank()) return sub
        return channel.playlistEpgUrl
    }

    /** v1.4.13 第 3 步：套用候选——其它源下发的 {name}/{date} 模板。 */
    data class EpgTemplate(val template: String, val fromLabel: String)

    /**
     * 收集可套用的模板：全局地址、订阅级地址、频道 epg 属性、列表 x-tvg-url，
     * 按模板去重（先出现者赢）、排除本行自己的当前值、最多 3 条。
     * 纯函数，单测直接验。
     */
    internal fun collectEpgTemplates(
        sources: List<LiveSource>,
        channels: List<LiveChannel>,
        globalEpg: String,
        excludeUrl: String,
    ): List<EpgTemplate> {
        val found = linkedMapOf<String, String>()
        fun add(template: String, label: String) {
            if (!EpgFetcher.isTemplate(template)) return
            if (template == excludeUrl) return
            found.putIfAbsent(template, label)
        }
        if (globalEpg.isNotBlank()) add(globalEpg, "全局节目单")
        for (s in sources) {
            if (s.epg.isNotBlank()) add(s.epg, "订阅「${s.name}」")
        }
        for (c in channels) {
            if (c.epgUrl.isNotBlank()) add(c.epgUrl, "频道「${c.name}」")
            if (c.playlistEpgUrl.isNotBlank()) {
                val owner = c.sourceKey.removePrefix("m3u:").ifBlank { c.sourceKey }
                add(c.playlistEpgUrl, "列表「$owner」")
            }
        }
        return found.entries.take(3).map { EpgTemplate(it.key, it.value) }
    }

    // ---------------- 订阅管理 ----------------

    fun addSource(context: Context, name: String, type: String, url: String): Boolean {
        val n = name.trim().ifBlank { return false }
        val u = url.trim().ifBlank { return false }
        if (_sources.value.any { it.url == u }) return false
        _sources.value = _sources.value + LiveSource(n, type, u)
        persistSources(context)
        return true
    }

    /** v1.4.12 第 2 步：改某订阅的节目单地址（按 url 找，找不到不做事）。 */
    fun setSourceEpg(context: Context, url: String, epg: String) {
        val v = epg.trim()
        val list = _sources.value
        val idx = list.indexOfFirst { it.url == url }
        if (idx < 0) return
        _sources.value = list.toMutableList().also { it[idx] = list[idx].copy(epg = v) }
        persistSources(context)
    }

    fun removeSource(context: Context, url: String) {
        val src = _sources.value.firstOrNull { it.url == url }
        val name = src?.name
        // v1.4.34 B-P1-11：删源同步清 EPG 熔断残留——该源频道 epg/列表
        // x-tvg-url/订阅级地址，删源前先收（删完频道就找不到了）。
        if (name != null) {
            val epgUrls = _channels.value
                .filter { it.sourceKey == "m3u:$name" }
                .flatMap { listOf(it.epgUrl, it.playlistEpgUrl) }
                .filter { it.isNotBlank() } + listOfNotNull(src?.epg?.takeIf { it.isNotBlank() })
            EpgFetcher.purgeUrls(epgUrls)
        }
        _sources.value = _sources.value.filterNot { it.url == url }
        persistSources(context)
        // v0.218.0（S11）：删源即清掉该源频道并重写缓存——原来只删
        // 订阅记录，频道还留在内存和盘上，全靠调用方事后补一次刷新兜底。
        // 订阅频道的 sourceKey 就是 "m3u:<订阅名>"（见 fetchSource）。
        if (name != null) {
            _channels.value = _channels.value.filterNot { it.sourceKey == "m3u:$name" }
            saveCachedChannels(context, _channels.value)
        }
    }

    /** 本地 M3U 文件导入：拷进 liveDir 当 LOCAL_FILE 订阅 */
    fun importLocalFile(context: Context, src: File, displayName: String): Boolean {
        // v1.1.21：无授权时不许再静默写进私有回退目录。
        if (!StoragePaths.hasAccess(context)) return false
        val dst = File(
            StoragePaths.liveDir(context),
            "import_${System.currentTimeMillis()}.m3u",
        )
        if (!runCatching { src.copyTo(dst, overwrite = true); true }.getOrDefault(false)) return false
        return addSource(context, displayName, LiveSource.LOCAL_FILE, dst.absolutePath)
    }

    // ---------------- 手动频道 ----------------

    fun addManual(
        context: Context,
        name: String,
        url: String,
        logo: String = "",
        group: String = "",
    ): Boolean {
        val n = name.trim().ifBlank { return false }
        val u = url.trim().ifBlank { return false }
        val list = readManual(context).toMutableList()
        if (list.any { it.url == u }) return false
        val key = "manual"
        list.add(
            LiveChannel(
                id = "$key|$u", name = n, logo = logo.trim(), url = u,
                group = group.trim().ifBlank { "手动添加" },
                sourceKey = key, manual = true,
                favorite = readFavs(context).contains("$key|$u"),
            ),
        )
        persistManual(context, list)
        return true
    }

    fun removeManual(context: Context, id: String) {
        // v1.4.34 B-P1-11：同 removeSource，删手动频道也清其 EPG 熔断残留。
        _channels.value.firstOrNull { it.id == id }?.let { ch ->
            EpgFetcher.purgeUrls(listOf(ch.epgUrl, ch.playlistEpgUrl).filter { it.isNotBlank() })
        }
        persistManual(context, readManual(context).filterNot { it.id == id })
        // v0.218.0（S11）：同 removeSource，手动频道删除也同步清内存与盘上缓存。
        _channels.value = _channels.value.filterNot { it.id == id }
        saveCachedChannels(context, _channels.value)
    }

    // ---------------- 收藏 ----------------

    fun toggleFavorite(context: Context, id: String) {
        val favs = readFavs(context).toMutableSet()
        if (!favs.add(id)) favs.remove(id)
        persistFavs(context, favs)
        _channels.value = _channels.value.map {
            if (it.id == id) it.copy(favorite = favs.contains(id)) else it
        }
    }

    // ---------------- 按频道偏好（v1.4.8 A2） ----------------
    //
    // 存哪：live_prefs 下单个 JSON 键 live_channel_prefs，值是
    // {频道 id: {engine, scale, lastUsed}} 的映射表（形态照抄
    // LiveSelection.sourceByName 的 JSON 存盘先例）。缺省 = 该频道
    // 无条目 = 跟随全局，不存默认值；engine 存 PlayerEngine.name，
    // scale 存 0/1/2，lastUsed 存毫秒时间戳（淘汰用）。
    // 膨胀控制：整表上限 200 条，超了按 lastUsed 最旧淘汰。
    // 读写只走这里的单一同步入口，LiveScreen 与 PlayerScreen 都调它，
    // 不直接碰 SharedPreferences（整表 JSON + apply 异步落盘，
    // 两处各写各的会互相覆盖）。

    private const val KEY_CHANNEL_PREFS = "live_channel_prefs"

    /** 频道偏好表上限（条）。 */
    const val MAX_CHANNEL_PREFS = 200

    /** 解析偏好表 JSON：坏串/坏条目只跳过，不抛（纯函数，可单测）。 */
    fun parseChannelPrefsJson(raw: String?): Map<String, ChannelPref> {
        if (raw.isNullOrBlank()) return emptyMap()
        return runCatching {
            val obj = JSONObject(raw)
            val out = LinkedHashMap<String, ChannelPref>()
            obj.keys().forEach { id ->
                val entry = obj.optJSONObject(id) ?: return@forEach
                val engine = entry.optString("engine").takeIf { it.isNotBlank() }
                    ?.let { runCatching { PlayerEngine.valueOf(it) }.getOrNull() }
                val scale = if (entry.has("scale")) {
                    entry.optInt("scale", -1).takeIf { it in 0..2 }
                } else {
                    null
                }
                val lastUsed = entry.optLong("lastUsed", 0L)
                if (engine == null && scale == null) return@forEach
                out[id] = ChannelPref(engine, scale, lastUsed)
            }
            out
        }.getOrDefault(emptyMap())
    }

    /** 偏好表写 JSON（纯函数，可单测）。 */
    fun serializeChannelPrefsJson(prefs: Map<String, ChannelPref>): String {
        val obj = JSONObject()
        prefs.forEach { (id, pref) ->
            val entry = JSONObject()
            pref.engine?.let { entry.put("engine", it.name) }
            pref.scale?.let { entry.put("scale", it) }
            entry.put("lastUsed", pref.lastUsed)
            obj.put(id, entry)
        }
        return obj.toString()
    }

    /** 按 lastUsed 最旧淘汰，只留最新的 max 条（纯函数，可单测）。 */
    fun pruneChannelPrefs(
        prefs: Map<String, ChannelPref>,
        max: Int = MAX_CHANNEL_PREFS,
    ): Map<String, ChannelPref> {
        if (prefs.size <= max) return prefs
        return prefs.entries.sortedByDescending { it.value.lastUsed }
            .take(max).associate { it.key to it.value }
    }

    /** 读某台偏好：无条目返回 null = 跟随全局。 */
    @Synchronized
    fun getChannelPref(context: Context, channelId: String): ChannelPref? =
        parseChannelPrefsJson(prefs(context).getString(KEY_CHANNEL_PREFS, null))[channelId]

    /**
     * 写某台偏好（部分更新：传 null 的字段保留旧值；两项都空时删条目）。
     * 每次写都刷新 lastUsed；写完超上限按最旧淘汰；单次 apply 写整表。
     */
    @Synchronized
    fun setChannelPref(
        context: Context,
        channelId: String,
        engine: PlayerEngine?,
        scale: Int?,
    ) {
        val table = parseChannelPrefsJson(
            prefs(context).getString(KEY_CHANNEL_PREFS, null),
        ).toMutableMap()
        val prev = table[channelId]
        val mergedEngine = engine ?: prev?.engine
        val mergedScale = scale ?: prev?.scale
        if (mergedEngine == null && mergedScale == null) {
            table.remove(channelId)
        } else {
            table[channelId] = ChannelPref(
                mergedEngine, mergedScale, System.currentTimeMillis(),
            )
        }
        persistChannelPrefs(context, pruneChannelPrefs(table))
    }

    /** 删某台偏好条目（只删该台，不动全局与别的台）= 恢复跟随全局。 */
    @Synchronized
    fun clearChannelPref(context: Context, channelId: String) {
        val table = parseChannelPrefsJson(
            prefs(context).getString(KEY_CHANNEL_PREFS, null),
        ).toMutableMap()
        if (table.remove(channelId) == null) return
        persistChannelPrefs(context, table)
    }

    /** 播放时刷新 lastUsed（纯函数）：无条目时原样返回，不新建条目。 */
    fun touchChannelPref(
        prefs: Map<String, ChannelPref>,
        channelId: String,
        now: Long = System.currentTimeMillis(),
    ): Map<String, ChannelPref> {
        val prev = prefs[channelId] ?: return prefs
        if (prev.lastUsed == now) return prefs
        return prefs + (channelId to prev.copy(lastUsed = now))
    }

    /**
     * 播放某台时刷新该台偏好的 lastUsed（无条目时不动，不新建）。
     * 只在写偏好时刷新 lastUsed，会让“常看但很久没改过偏好”的台在
     * 200 条淘汰时先被误淘汰；起播即最近使用，刷新后淘汰按最近
     * 使用排（§2.5 真机验点）。
     */
    @Synchronized
    fun touchChannelPref(context: Context, channelId: String) {
        val table = parseChannelPrefsJson(
            prefs(context).getString(KEY_CHANNEL_PREFS, null),
        )
        val touched = touchChannelPref(table, channelId)
        if (touched !== table) persistChannelPrefs(context, touched)
    }

    private fun persistChannelPrefs(context: Context, prefs: Map<String, ChannelPref>) {
        prefs(context).edit()
            .putString(KEY_CHANNEL_PREFS, serializeChannelPrefsJson(prefs))
            .apply()
    }

    // ---------------- 已隐藏的直播流（v1.4.9） ----------------
    //
    // 存哪：live_prefs 下单个 JSON 键 live_hidden_streams，值是流 URL 的 JSON
    // 数组（形态照抄频道偏好表的单键 JSON 口径）。隐藏粒度按流 URL：同一条
    // 流挂在多个台名下时删一次全干净。刷新聚合与缓存加载都过滤，隐藏后
    // 刷新不复活；恢复只删记录，频道要下次刷新才回来。

    private const val KEY_HIDDEN_STREAMS = "live_hidden_streams"

    /** 已隐藏流上限（条），超了按先藏先删。 */
    const val MAX_HIDDEN_STREAMS = 500

    /** 解析已隐藏流 JSON：坏串只返回空集，不抛（纯函数，可单测）。 */
    fun parseHiddenStreamsJson(raw: String?): LinkedHashSet<String> {
        val out = LinkedHashSet<String>()
        if (raw.isNullOrBlank()) return out
        runCatching {
            val arr = JSONArray(raw)
            for (i in 0 until arr.length()) {
                arr.optString(i).takeIf { it.isNotBlank() }?.let { out.add(it) }
            }
        }
        return out
    }

    /** 已隐藏流写 JSON（纯函数，可单测）。 */
    fun serializeHiddenStreamsJson(urls: Collection<String>): String {
        val arr = JSONArray()
        urls.forEach { arr.put(it) }
        return arr.toString()
    }

    /** 滤掉已隐藏的流（纯函数，可单测）：隐藏集为空时原样返回。 */
    fun filterHiddenChannels(
        channels: List<LiveChannel>,
        hidden: Set<String>,
    ): List<LiveChannel> =
        if (hidden.isEmpty()) channels else channels.filterNot { it.url in hidden }

    /** 取流 URL 的 host（纯函数，可单测）：解析失败返回 ""。 */
    fun hostOfUrl(url: String): String =
        runCatching { URI(url.trim()).host.orEmpty() }.getOrDefault("")

    /** 读已隐藏流 URL（插入序）。 */
    @Synchronized
    fun hiddenStreamUrls(context: Context): List<String> =
        parseHiddenStreamsJson(prefs(context).getString(KEY_HIDDEN_STREAMS, null)).toList()

    /**
     * 隐藏一条流：写盘 + 立即从内存与缓存清掉，刷新不再拉回。
     * @return 已隐藏返回 true；空白或已隐藏过返回 false。
     */
    @Synchronized
    fun hideStream(context: Context, url: String): Boolean {
        val u = url.trim()
        if (u.isBlank()) return false
        val set = parseHiddenStreamsJson(prefs(context).getString(KEY_HIDDEN_STREAMS, null))
        if (!set.add(u)) return false
        while (set.size > MAX_HIDDEN_STREAMS) set.remove(set.first())
        persistHiddenStreams(context, set)
        _channels.value = _channels.value.filterNot { it.url == u }
        saveCachedChannels(context, _channels.value)
        return true
    }

    /**
     * 恢复一条流：只删隐藏记录，频道要下次刷新才回来（调用方刷新）。
     * @return 删掉记录返回 true；本来就没藏返回 false。
     */
    @Synchronized
    fun unhideStream(context: Context, url: String): Boolean {
        val set = parseHiddenStreamsJson(prefs(context).getString(KEY_HIDDEN_STREAMS, null))
        if (!set.remove(url.trim())) return false
        persistHiddenStreams(context, set)
        return true
    }

    private fun persistHiddenStreams(context: Context, urls: Collection<String>) {
        prefs(context).edit()
            .putString(KEY_HIDDEN_STREAMS, serializeHiddenStreamsJson(urls))
            .apply()
    }

    // ---------------- 刷新聚合 ----------------

    /** 单源拉取结果：channels=null 表示下载/解析失败（failReason 带原因）。 */
    private data class SourceFetch(
        val key: String,
        val channels: List<LiveChannel>?,
        val failReason: String?,
    )

    /** 频道列表落盘缓存文件（私有 filesDir，可再生数据，损坏不保全）。 */
    private fun channelsCacheFile(context: Context): File =
        File(context.filesDir, "live_channels_cache.json")

    /** 冷启动/内存为空时先读盘顶上，刷新完成后再替换；损坏返回 null。 */
    private fun loadCachedChannels(context: Context): List<LiveChannel>? {
        val f = channelsCacheFile(context)
        if (!f.isFile) return null
        return runCatching {
            liveJson.decodeFromString(
                ListSerializer(LiveChannel.serializer()),
                f.readText(),
            )
        }.onFailure { LogBus.w("Live", "频道缓存读坏，已忽略：${it.message}") }
            .getOrNull()
    }

    private fun saveCachedChannels(context: Context, list: List<LiveChannel>) {
        runCatching {
            AtomicFile.writeText(
                channelsCacheFile(context),
                liveJson.encodeToString(ListSerializer(LiveChannel.serializer()), list),
            )
        }.onFailure { LogBus.w("Live", "频道缓存写盘失败：${it.message}") }
    }

    /**
     * 重拉所有来源并聚合；IO 线程调用。
     * @return 未解析出频道的订阅名（含原因），调用方可给用户可见提示。
     * v0.107.0 P0-9：之前 0 频道静默无提示。
     * v0.188.0 M29：三点改动——① 订阅并行拉取（Semaphore 限流 4，
     * 与聚合搜索同档，N 个订阅不再 N×15 秒串行）；② 频道列表落盘缓存，
     * 内存为空时先读盘顶上、刷新完写盘；③ 刷新失败的源保留旧频道并标
     * stale=true（过期），不再直接消失；解析出 0 频道同样按失败保留旧频道。
     */
    suspend fun refresh(context: Context): List<String> = withContext(Dispatchers.IO) {
        val favs = readFavs(context)
        // 内存为空时先读盘：进程重建后不等刷新完也有频道可看。
        if (_channels.value.isEmpty()) {
            loadCachedChannels(context)?.let { cached ->
                // v1.4.9 DeepSeek 审稿：缓存分支也重读隐藏集，与聚合出口同口径，
                // 刷新进行中藏流不从缓存拉回内存。
                val hiddenForCache = parseHiddenStreamsJson(prefs(context).getString(KEY_HIDDEN_STREAMS, null))
                _channels.value = filterHiddenChannels(
                    cached.map { it.copy(favorite = favs.contains(it.id)) },
                    hiddenForCache,
                )
            }
        }
        // 合并前的旧频道快照（按 sourceKey 分组），失败源从这里取旧频道。
        val oldBySource = _channels.value.groupBy { it.sourceKey }
        val out = mutableListOf<LiveChannel>()
        val emptySources = mutableListOf<String>()
        out += readManual(context).map { it.copy(favorite = favs.contains(it.id), stale = false) }
        val semaphore = Semaphore(4)
        // 订阅列表快照一次：并行任务与合并都用同一份，刷新中途增删源
        // 不会导致任务与结果错位配对（zip 按位置配对，源变了就全错位）。
        val sources = _sources.value
        val fetches = supervisorScope {
            sources.map { s ->
                async {
                    fetchSource(context, s, favs, semaphore)
                }
            }.awaitAll()
        }
        for ((s, fetch) in sources.zip(fetches)) {
            if (fetch.channels != null && fetch.channels.isNotEmpty()) {
                out += fetch.channels
            } else {
                // 下载失败或解析出 0 频道：旧频道保留并标过期，不直接消失。
                val reason = fetch.failReason ?: "未解析出频道"
                emptySources += "${s.name}（$reason）"
                LogBus.e("Live", "订阅 ${s.name} 拉取失败：$reason，地址 ${s.url}，旧频道保留并标过期")
                out += oldBySource[fetch.key].orEmpty()
                    .map { it.copy(favorite = favs.contains(it.id), stale = true) }
            }
        }
        // live 插件（v0.23.0 安装时已校验 lives 数组）
        // v0.173.0：单个插件文件读不出也只跳过，不让 refresh 整体抛。
        // v1.1.21：liveDir 下的 .json 全是本地文件，无授权时不读；手动频道
        // 与远程订阅不受影响，上面已照常聚合。
        if (StoragePaths.hasAccess(context)) {
            StoragePaths.liveDir(context).listFiles { f -> f.isFile && f.name.endsWith(".json") }
                .orEmpty().sortedBy { it.name }.forEach { f ->
                    val key = "plugin:${f.nameWithoutExtension}"
                    val pluginText = runCatching { f.readText() }.getOrNull() ?: return@forEach
                    out += parseLiveJson(pluginText, key).map { it.copy(favorite = favs.contains(it.id)) }
                }
        }
        // v1.4.9 审稿：刷新进行中藏流，结尾须重读隐藏集再过滤，
        // 否则 hideStream 刚清掉的流会被旧集写回内存与盘上。
        val hiddenNow = parseHiddenStreamsJson(prefs(context).getString(KEY_HIDDEN_STREAMS, null))
        _channels.value = filterHiddenChannels(out, hiddenNow)
        saveCachedChannels(context, _channels.value)
        LogBus.i("Live", "聚合 ${_channels.value.size} 个频道（手动/订阅/插件）")
        emptySources
    }

    /**
     * 单源拉取（并行任务内执行，Semaphore 限流）。
     * v0.173.0 的单源失败隔离口径不变：下载失败只记原因、不抛异常，
     * 其余正常源不受连坐；协程取消原样抛出，不当成单源失败吞掉。
     */
    private suspend fun fetchSource(
        context: Context,
        s: LiveSource,
        favs: Set<String>,
        semaphore: Semaphore,
    ): SourceFetch {
        val key = "m3u:${s.name}"
        return try {
            semaphore.withPermit {
                var text: String?
                var failReason: String? = null
                try {
                    text = when (s.type) {
                        // v1.1.21：本地文件源无授权时不读，原因写明是权限。
                        LiveSource.LOCAL_FILE -> if (!StoragePaths.hasAccess(context)) {
                            failReason = "需要存储权限"
                            null
                        } else {
                            runCatching { File(s.url).readText() }.getOrNull()
                        }
                        else -> withTimeoutOrNull(15_000) { downloadText(s.url) }
                    }
                    if (text == null && s.type != LiveSource.LOCAL_FILE) failReason = "超时"
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    text = null
                    failReason = e.message ?: e.javaClass.simpleName
                }
                if (text == null) {
                    SourceFetch(key, null, failReason ?: "下载失败")
                } else {
                    val parsed = parseM3u(text, key)
                        .map { it.copy(favorite = favs.contains(it.id), stale = false) }
                    // 解析出 0 频道也按失败处理（channels 为空列表时调用方
                    // 保留旧频道），但要与下载失败区分原因文案。
                    if (parsed.isEmpty()) SourceFetch(key, emptyList(), null)
                    else SourceFetch(key, parsed, null)
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            SourceFetch(key, null, e.message ?: e.javaClass.simpleName)
        }
    }

    // ---------------- 解析 ----------------

    private val attrRe = Regex("""([\w-]+)="([^"]*)"""")
    private val extinfRe = Regex("""^#EXTINF:[^,]*,(.*)$""")

    /**
     * M3U 解析：#EXTINF 取台名/tvg-logo/group-title，下
     * 一行非 # 开头即播放地址；#EXTM3U 行的 x-tvg-url 做列表级 EPG。
     * 非 #EXTM3U 文本按 TXT 兜底（每行“台名,地址”）。
     */
    fun parseM3u(text: String, sourceKey: String): List<LiveChannel> {
        val lines = text.lineSequence().map { it.trim() }.filter { it.isNotEmpty() }.toList()
        // v0.107.0 P0-9：无 #EXTM3U 头但有 #EXTINF 的也按 M3U 解析（现实中常见）；
        // 之前直接走 parseTxt 兜底，而 parseTxt 会过滤所有 # 开头行 → 确定性 0 频道且静默。
        // 两者都没有才走 TXT 兜底。
        if (lines.none { it.startsWith("#EXTM3U") } && lines.none { it.startsWith("#EXTINF") }) {
            return parseTxt(lines, sourceKey)
        }
        // v1.4.34 B-P1-5：x-tvg-url 从 #EXTM3U 头行解析，不再取文件第一行——
        // 头行之前可能有注释行/空行（空行已滤掉，注释行还在），第一行未必是头行。
        // 无 #EXTM3U 头时（如只有 #EXTINF 的文件）列表级 EPG 为空，符合预期。
        val playlistEpg = lines.firstOrNull { it.startsWith("#EXTM3U") }?.let { h ->
            attrRe.findAll(h).firstOrNull { it.groupValues[1] == "x-tvg-url" }
                ?.groupValues?.get(2).orEmpty()
        }.orEmpty()
        val out = mutableListOf<LiveChannel>()
        var i = 0
        while (i < lines.size) {
            val m = extinfRe.matchEntire(lines[i])
            if (m != null) {
                val attrs = attrRe.findAll(lines[i]).associate { it.groupValues[1] to it.groupValues[2] }
                val name = m.groupValues[1].trim().ifBlank { "未知频道" }
                var j = i + 1
                // v0.217.0（F20）：找地址时遇到下一个 #EXTINF 就停——无地址的频道
                // 直接丢弃并记日志，不许越过下一台的台名行偷它的地址（原来跳所有
                // # 行，一行脏数据污染两台：本台拿错地址、下台直接消失）。
                while (j < lines.size && lines[j].startsWith("#") && !lines[j].startsWith("#EXTINF")) j++
                if (j < lines.size && !lines[j].startsWith("#")) {
                    val url = lines[j]
                    val id = "$sourceKey|$url"
                    out.add(
                        LiveChannel(
                            id = id, name = name, url = url,
                            logo = attrs["tvg-logo"].orEmpty(),
                            // v1.5.5：group-title 前后空白 trim——订阅里常带空格，
                            // 不 trim 会拼出“央视 ”与“央视”两个重复分组。
                            group = attrs["group-title"].orEmpty().trim().ifBlank { "未分组" },
                            ua = attrs["ua"].orEmpty(),
                            // v1.4.12 第 2 步：频道属性与列表地址分开存，
                            // 订阅级 EPG 插在两者之间（见 resolveSourceEpgUrl）。
                            epgUrl = attrs["epg"].orEmpty(),
                            playlistEpgUrl = playlistEpg,
                            sourceKey = sourceKey,
                        ),
                    )
                    i = j + 1
                } else {
                    LogBus.w("Live", "M3U 频道无地址已丢弃：$name（源 $sourceKey）")
                    // j 处若是下一个 #EXTINF，下一轮重新处理它；若已到末尾，循环自然结束
                    i = j
                }
            } else i++
        }
        return out
    }

    /** TXT 兜底：每行“台名,地址” */
    private fun parseTxt(lines: List<String>, sourceKey: String): List<LiveChannel> =
        lines.filterNot { it.startsWith("#") }.mapNotNull { line ->
            val parts = line.split(',', '，', ';', '；', limit = 2)
            if (parts.size < 2) return@mapNotNull null
            val name = parts[0].trim()
            val url = parts[1].trim()
            if (name.isBlank() || url.isBlank()) return@mapNotNull null
            LiveChannel(
                id = "$sourceKey|$url", name = name, url = url,
                group = "未分组", sourceKey = sourceKey,
            )
        }

    /** DsPlayer live 插件规范：顶层 lives 数组，{name,url,ua,epg}，url 必填 */
    fun parseLiveJson(text: String, sourceKey: String): List<LiveChannel> {
        return runCatching {
            val root = liveJson.parseToJsonElement(text).jsonObject
            val lives = root["lives"]?.jsonArray ?: return emptyList()
            lives.mapNotNull { el ->
                val o = el.jsonObject
                val url = o["url"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
                if (url.isBlank()) return@mapNotNull null
                // v0.95.0：过滤已下线的虎牙总站入口（huya:// 无播放器承载，v0.91.0 已删入口；
                // cctv-live 1.0.3 残留的 huya://portal 条目会形成"虎牙直播"空分组）
                if (url.startsWith("huya://", ignoreCase = true)) return@mapNotNull null
                val name = o["name"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
                    .ifBlank { "未知频道" }
                LiveChannel(
                    id = "$sourceKey|$url", name = name, url = url,
                    logo = o["logo"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                    group = o["group"]?.jsonPrimitive?.contentOrNull.orEmpty().ifBlank { "本地源" },
                    ua = o["ua"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                    epgUrl = o["epg"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                    sourceKey = sourceKey,
                )
            }
        }.getOrDefault(emptyList())
    }

    // ---------------- 持久化 ----------------

    private fun prefs(context: Context) =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    private fun readSources(context: Context): List<LiveSource> =
        runCatching {
            liveJson.decodeFromString(
                ListSerializer(LiveSource.serializer()),
                prefs(context).getString(KEY_SOURCES, "[]") ?: "[]",
            )
        }.getOrDefault(emptyList())

    private fun persistSources(context: Context) {
        prefs(context).edit()
            .putString(
                KEY_SOURCES,
                liveJson.encodeToString(ListSerializer(LiveSource.serializer()), _sources.value),
            )
            .apply()
    }

    private fun readManual(context: Context): List<LiveChannel> =
        runCatching {
            liveJson.decodeFromString(
                ListSerializer(LiveChannel.serializer()),
                prefs(context).getString(KEY_MANUAL, "[]") ?: "[]",
            )
        }.getOrDefault(emptyList())

    private fun persistManual(context: Context, list: List<LiveChannel>) {
        prefs(context).edit()
            .putString(
                KEY_MANUAL,
                liveJson.encodeToString(ListSerializer(LiveChannel.serializer()), list),
            )
            .apply()
    }

    private fun readFavs(context: Context): Set<String> =
        runCatching {
            liveJson.decodeFromString(
                SetSerializer(String.serializer()),
                prefs(context).getString(KEY_FAVS, "[]") ?: "[]",
            )
        }.getOrDefault(emptySet())

    private fun persistFavs(context: Context, favs: Set<String>) {
        prefs(context).edit()
            .putString(
                KEY_FAVS,
                liveJson.encodeToString(SetSerializer(String.serializer()), favs),
            )
            .apply()
    }

    /**
     * v0.188.0 M29：与 EpgFetcher 同款可取消调用。单源 15 秒超时此前
     * 取消不掉阻塞中的同步 execute，线程实际仍被占用；现取消即
     * cancel 底层 call，超时真正起效。调用方取消时抛取消，不吞成下载失败。
     */
    private suspend fun downloadText(url: String): String {
        val req = Request.Builder()
            .url(url)
            .header("User-Agent", DEFAULT_UA)
            .build()
        val call = CmsApi.defaultClient().newCall(req)
        val job = currentCoroutineContext()[Job]
        job?.invokeOnCompletion { call.cancel() }
        try {
            call.execute().use { resp ->
                if (!resp.isSuccessful) throw IllegalStateException("HTTP ${resp.code}")
                return resp.body?.string() ?: throw IllegalStateException("空响应")
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // 取消时抛回 job 自身的取消异常（超时触发的是
            // TimeoutCancellationException，withTimeoutOrNull 认它才返回 null；
            // 外部取消的 JobCancellationException 原样透传，不当单源失败吞掉）。
            if (job?.isCancelled == true) currentCoroutineContext().ensureActive()
            throw e
        }
    }

}
