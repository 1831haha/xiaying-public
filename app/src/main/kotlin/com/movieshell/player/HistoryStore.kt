package com.movieshell.player

import android.content.Context
import android.util.Log
import kotlinx.serialization.Serializable
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.util.Locale

/** 一条播放历史记录 */
@Serializable
data class HistoryEntry(
    /** 影片/剧集标题 */
    val title: String,
    /** 播放地址（去重键） */
    val url: String,
    /** 上次播放进度（毫秒） */
    val positionMs: Long,
    /** 媒体总时长（毫秒，未知时为 0） */
    val durationMs: Long = 0L,
    /** 记录时间（毫秒时间戳） */
    val timestamp: Long = System.currentTimeMillis(),
    /** v0.24.0：vod=点播，live=直播（老数据缺字段时默认 vod） */
    val kind: String = "vod",
    /** v0.75.0：剧 ID（老数据缺字段时默认 ""，不可用于继续观看） */
    val vodId: String = "",
    /** v0.75.0：集数下标（老数据缺字段时默认 -1） */
    val episodeIndex: Int = -1,
    /** v0.189.0：继续观看跳源用（sub/drpy/py/php，老数据缺字段时默认 ""，回退当前源） */
    val sourceType: String = "",
    /** v0.189.0：继续观看跳源用（订阅站站点 key 或本地规则名，老数据缺字段时默认 ""） */
    val sourceKey: String = "",
)

/**
 * v1.2.21：历史去重身份——“源 + 剧 + 集”，不是播放地址。
 * 短剧等源的播放地址每次拉取换签名 / 换线路，同一剧同一集会在盘里留下多条
 * 不同 url 的记录（用户实证：同一源同一电影连占 3 张继续观看卡）；只按 url
 * 去重拦不住。vodId 为空的老记录 / 直播退回按 url 去重。
 * 键里带源：不同源的同名 vodId（如两个 CMS 站都用数字 id）不会误并。
 * v1.3.21 M23：url 兜底键也带源与 kind——同一地址被两部剧共用、或同一
 * 地址分属点播与直播时不再撞同一 key。
 * （纯函数，单测见 HistoryDedupTest。）
 */
internal fun historyIdentityKey(
    sourceType: String,
    sourceKey: String,
    vodId: String,
    episodeIndex: Int,
    url: String,
    kind: String = "",
): String =
    if (vodId.isNotBlank()) "vod|$sourceType|$sourceKey|$vodId|$episodeIndex" else "url|$sourceType|$sourceKey|$kind|$url"

/**
 * 播放历史记录，SharedPreferences 持久化。
 *
 * 按身份去重（见 [historyIdentityKey]）、最新记录排在最前面，最多保留 [MAX_SIZE] 条。
 */
object HistoryStore {

    private const val TAG = "HistoryStore"
    private const val PREFS_NAME = "player_history"
    private const val KEY_LIST = "history_list"
    /** v0.170.0：解析失败的原串保全键——读坏的旧数据先留证据，下次写盘不再悄悄清空 */
    private const val KEY_LIST_CORRUPT_BAK = "history_list_corrupt_bak"
    private const val MAX_SIZE = 50

    // v0.170.0：ignoreUnknownKeys——HistoryEntry 加字段后，旧文件/新文件互读不再抛错走清空链；
    // prefs 的 apply 本身是平台级原子写（先写备份文件再改名），文件级 helper 不适用这里。
    private val json = Json { ignoreUnknownKeys = true }

    /**
     * v0.216.0（C5）：读坏标记——解析失败后置 true，此后 saveProgress/delete
     * 一律拒绝写盘，直到用户在历史页点“重新开始”清掉损坏数据。防止
     * “随便播一个视频就把旧的全部历史顶掉”。HistoryStore 无锁，标记用 Volatile。
     */
    @Volatile
    private var corruptLoaded = false

    /** 损坏备份是否还在，供历史页横幅判断。 */
    fun hasCorruptBackup(context: Context): Boolean =
        prefs(context).contains(KEY_LIST_CORRUPT_BAK)

    /** 读坏标记是否立着（备份恢复用：立着时恢复写盘必须拒绝，不能顶掉旧历史）。 */
    fun isCorruptLoaded(): Boolean = corruptLoaded

    /**
     * v1.2.13：备份恢复整表写回（去重按身份取第一条，最多 MAX_SIZE 条）。
     *
     * 读坏守卫与 saveProgress/deleteEntries 同款：本地历史已损坏时拒绝写盘，
     * 返回 false，调用方明确报错、不静默丢数据（用户须先在历史页处理损坏数据）。
     * 写盘走 commit() 同款同步落盘，与 deleteEntries 的持久性口径一致。
     */
    @Synchronized
    fun restoreAll(context: Context, entries: List<HistoryEntry>): Boolean {
        if (corruptLoaded) {
            Log.w(TAG, "历史记录读坏未处理，拒绝恢复写盘（请先在历史页处理损坏数据）")
            return false
        }
        val deduped = entries.filter { it.url.isNotBlank() }
            .distinctBy { historyIdentityKey(it.sourceType, it.sourceKey, it.vodId, it.episodeIndex, it.url, it.kind) }
            .take(MAX_SIZE)
        return prefs(context).edit()
            .putString(KEY_LIST, json.encodeToString(deduped))
            .commit()
    }

    /**
     * 用户在横幅上点的“重新开始”：删掉损坏的历史与备份，标记清零
     * （备份本身就是坏串，无法解析回表，变显式放弃而非静默丢失）。
     */
    @Synchronized
    fun clearCorrupt(context: Context) {
        prefs(context).edit().remove(KEY_LIST).remove(KEY_LIST_CORRUPT_BAK).apply()
        corruptLoaded = false
    }

    private fun prefs(context: Context) =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    /** 保存（或更新）一条播放进度。
     * v1.3.21 L15：写盘路径加锁；saveProgress 改 commit() 同步落盘——
     * apply() 只改内存、写盘异步排队，存完立刻杀进程会丢最后一次进度
     * （与 deleteEntries 用 commit() 的理由同一逻辑）。列表最多 50 条、
     * JSON 只有几 KB，commit 在主线程的代价可忽略，与 deleteEntries
     * 的口径一致；L16 要求写盘切 IO 会把“存完杀进程丢进度”的窗口
     * 重新打开，故不切 IO，见 L15 的取舍。 */
    @Synchronized
    fun saveProgress(
        context: Context,
        title: String,
        url: String,
        positionMs: Long,
        durationMs: Long = 0L,
        kind: String = "vod",
        vodId: String = "",
        episodeIndex: Int = -1,
        sourceType: String = "",
        sourceKey: String = "",
    ) {
        if (url.isBlank()) return
        val list = getHistory(context).toMutableList()
        if (corruptLoaded) {
            // 注意：守卫必须在 getHistory 之后——第一次读坏时标记才刚立起来，
            // 先判后读会漏过第一次覆盖。
            Log.w(TAG, "历史记录读坏未处理，拒绝写盘覆盖（请先在历史页处理损坏数据）")
            return
        }
        // v1.3.21 H12：塌掉的时长不写盘——新 duration 比旧的小、且进度
        // 已超过新 duration（分片展开后分母只剩几秒的特征），沿用旧的
        // 真实 duration，否则百分比算出 100%、继续观看排错、还可能
        // 误触“看完自动删”删掉本地文件。
        val identity = historyIdentityKey(sourceType, sourceKey, vodId, episodeIndex, url, kind)
        val oldDuration = list.firstOrNull {
            historyIdentityKey(it.sourceType, it.sourceKey, it.vodId, it.episodeIndex, it.url, it.kind) == identity
        }?.durationMs ?: 0L
        val fixedDuration = if (durationMs > 0 && oldDuration > durationMs && positionMs > durationMs) {
            oldDuration
        } else {
            durationMs
        }
        // v1.3.21 L18：进度不许超过时长——duration 先大后小、或结束时
        // position 已等于 duration 后又多记，脏数据会长期存在并放大
        // H12 的 95% 误判；仅 duration > 0 时 clamp。
        val fixedPosition = if (fixedDuration > 0) minOf(positionMs, fixedDuration) else positionMs
        // v1.3.21 M22：只按身份键删——url 相等这一项无视源，同一地址被
        // 两源共用时后保存的记录会删掉另一源的整条记录；vodId 为空的
        // 老记录本就由带源的身份键覆盖，url 这一项是多余的。
        list.removeAll { existing ->
            historyIdentityKey(
                existing.sourceType, existing.sourceKey, existing.vodId,
                existing.episodeIndex, existing.url, existing.kind,
            ) == identity
        }
        list.add(
            0,
            HistoryEntry(
                title = title,
                url = url,
                positionMs = fixedPosition.coerceAtLeast(0L),
                durationMs = fixedDuration.coerceAtLeast(0L),
                timestamp = System.currentTimeMillis(),
                kind = kind,
                vodId = vodId,
                episodeIndex = episodeIndex,
                sourceType = sourceType,
                sourceKey = sourceKey,
            ),
        )
        while (list.size > MAX_SIZE) list.removeLast()
        prefs(context).edit()
            .putString(KEY_LIST, json.encodeToString(list))
            .commit()
    }

    /** 读取全部历史记录（按最近播放排序） */
    fun getHistory(context: Context): List<HistoryEntry> {
        val raw = prefs(context).getString(KEY_LIST, null) ?: return emptyList()
        return runCatching { json.decodeFromString<List<HistoryEntry>>(raw) }
            .onFailure {
                Log.w(TAG, "历史记录解析失败", it)
                // v0.170.0：读坏先把原串保全到备份键，下次写盘不再悄悄清空
                runCatching {
                    prefs(context).edit().putString(KEY_LIST_CORRUPT_BAK, raw).apply()
                }
                corruptLoaded = true
            }
            .getOrDefault(emptyList())
            // v1.2.21：读时按身份去重（只留最新一条）——盘里已有的重复卡立刻并成一张，
            // 不必等下次播放才收敛；写回路径（save/delete）读到的已是去重后的表。
            .distinctBy {
                historyIdentityKey(it.sourceType, it.sourceKey, it.vodId, it.episodeIndex, it.url, it.kind)
            }
    }

    /** 取某 url 的上次进度，不存在返回 0 */
    fun getProgress(context: Context, url: String): Long =
        getHistory(context).firstOrNull { it.url == url }?.positionMs ?: 0L

    /**
     * v1.3.21 M25：按“源 + 剧 + 集”取上次进度——去重认“源+剧+集”，断点
     * 续播却只认地址，同一集换签名/换线路拿到新地址后就从头播。
     * vodId 为空时无身份可查，返回 0，调用方退回按 url 查。
     */
    fun getProgress(
        context: Context,
        sourceType: String,
        sourceKey: String,
        vodId: String,
        episodeIndex: Int,
    ): Long {
        if (vodId.isBlank()) return 0L
        val identity = historyIdentityKey(sourceType, sourceKey, vodId, episodeIndex, "")
        return getHistory(context).firstOrNull {
            historyIdentityKey(it.sourceType, it.sourceKey, it.vodId, it.episodeIndex, it.url, it.kind) == identity
        }?.positionMs ?: 0L
    }

    /**
     * 1.5.7 换源对进度：手动换源后按“干净剧名 + 集数”跨源查断点。
     * 历史身份键带源，换了源就查不到旧进度；这里只认剧名（剥掉“第X集”
     * 这类后缀、全角空格归一、不分大小写）+ 集数。电影（episodeIndex<0）
     * 只认剧名。返回最新一条匹配记录的位置，没有返回 0。
     * 纯查，不写盘；调用方在 PlayerScreen 的断点链里排在“按地址查”之后。
     */
    fun getProgressByTitle(context: Context, showName: String, episodeIndex: Int): Long {
        val want = normalizeTitleForMatch(showName)
        if (want.isBlank()) return 0L
        return getHistory(context).firstOrNull { e ->
            e.kind == "vod" && normalizeTitleForMatch(e.title) == want &&
                (episodeIndex < 0 || e.episodeIndex == episodeIndex)
        }?.positionMs ?: 0L
    }

    /** 剧名归一：剥集数后缀、全角空格归一半角、去首尾空白、不分大小写。 */
    private fun normalizeTitleForMatch(raw: String): String =
        CrossSourceResume.stripEpisodeSuffix(raw)
            .replace("　", " ").trim().lowercase(Locale.ROOT)

    private val prettyJson = Json { ignoreUnknownKeys = true; prettyPrint = true }

    /** 1.5.7 历史导出：整表编成 JSON 数组串（与备份 history 段同形）。 */
    fun exportJson(context: Context): String =
        prettyJson.encodeToString(getHistory(context))

    /**
     * 1.5.7 历史导入：解析 JSON 数组，与现有历史合并后按时间戳倒序写回
     * （同身份只留最新一条、最多 50 条，留的是最新的 50 条；同身份新旧
     * 以时间戳为准，旧进度不盖新进度）。返回实际并入/更新的条数；
     * -1 = 文件不是有效的历史记录；-2 = 本地历史已损坏，拒绝写盘
     * （须先在历史页处理损坏数据）。
     */
    fun importJson(context: Context, raw: String): Int {
        val parsed = parseHistoryJson(raw) ?: return -1
        if (parsed.none { it.url.isNotBlank() }) return 0
        val local = getHistory(context)
        val mergedCount = countMergeableEntries(parsed, local)
        // fix1：合并前按时间戳倒序——restoreAll 去重留第一条、take(50) 截尾，
        // 不排序会让导入的旧条目顶掉本地新进度、导入 ≥50 条时本地历史被整体挤掉。
        // fix2：空 url 条目不进合并——countMergeableEntries 本就不算它们，
        // 不过滤的话 Toast 条数会比实际并入数少（WorkBuddy 审稿小瑕疵，实测属实）。
        val ok = restoreAll(context, (parsed.filter { it.url.isNotBlank() } + local).sortedByDescending { it.timestamp })
        return if (ok) mergedCount else -2
    }

    /**
     * 纯函数：文件里实际能并入/更新的条数——本地没有、或文件时间戳比本地
     * 新的身份数（同身份只看文件里时间戳最新的一条；重复导入同一份文件
     * 时返回 0，Toast 不再谎报条数）。单测见 HistoryStoreTest。
     */
    internal fun countMergeableEntries(fileEntries: List<HistoryEntry>, localEntries: List<HistoryEntry>): Int {
        val keyOf: (HistoryEntry) -> String = {
            historyIdentityKey(it.sourceType, it.sourceKey, it.vodId, it.episodeIndex, it.url, it.kind)
        }
        val fileNewest = fileEntries.filter { it.url.isNotBlank() }
            .groupBy(keyOf)
            .mapValues { (_, v) -> v.maxByOrNull { it.timestamp }!! }
        val localByKey = localEntries.distinctBy(keyOf).associateBy(keyOf)
        return fileNewest.count { (key, entry) ->
            val existing = localByKey[key]
            existing == null || entry.timestamp > existing.timestamp
        }
    }

    /** 纯解析：JSON 数组 → 历史条目；不是合法数组返回 null。单测见 HistoryStoreTest。 */
    fun parseHistoryJson(raw: String): List<HistoryEntry>? =
        runCatching { json.decodeFromString<List<HistoryEntry>>(raw) }.getOrNull()

    /**
     * v0.217.0（F61）：删单条记录——按 URL＋时间戳定位（列表 key 本来
     * 就是 url@timestamp）。原来按 URL 删，同一地址的多条记录会被一次
     * 删光；按 tab 清空点播时，同地址的直播记录也会被顺带删掉。
     */
    fun deleteEntry(context: Context, url: String, timestamp: Long) {
        deleteEntries(context, setOf(url to timestamp))
    }

    /** v0.246.0：批量删——原来按 tab 清空时逐条 deleteEntry，每条都全量读 + 全量写，
     * N 条就是 N 次写盘。改一次读、一次滤、一次写。
     * v0.265.0：删必须用 commit() 同步落盘，不能用 apply()——apply() 只改内存、
     * 写盘是异步排队，用户删完立刻按 Home / 划掉 App 把进程杀掉，写盘还没落
     * 地就丢了，下次冷启动读到的还是旧盘，卡片“删了又回来”。列表最多 50 条、
     * JSON 只有几 KB，commit 在主线程的代价可忽略，换删的持久性。
     * 读坏守卫不变：读坏时仍拒绝写盘，防空列表把旧历史全顶掉。
     * v1.3.21 L15：写盘路径加锁。 */
    @Synchronized
    fun deleteEntries(context: Context, keys: Set<Pair<String, Long>>) {
        if (keys.isEmpty()) return
        val list = getHistory(context).filterNot { (it.url to it.timestamp) in keys }
        if (corruptLoaded) {
            Log.w(TAG, "历史记录读坏未处理，拒绝写盘覆盖")
            return
        }
        prefs(context).edit()
            .putString(KEY_LIST, json.encodeToString(list))
            .commit()
    }

    /**
     * v0.265.0：继续观看卡片删除——卡片的身份是“剧 + 集”，不是播放地址。
     * 短剧等源的播放地址会随每次拉取换签名 / 换线路，同一剧同一集可能在盘里
     * 留下多条不同 url 的记录；只按 url + timestamp 删一条，另一条同剧同集
     * 下次 reload 还会以同一张卡片出现，看起来就是“删了又回来”。
     * 所以卡片删除按 (vodId + episodeIndex) 全删，vodId 为空的老记录才退回
     * url + timestamp 精确删；其它集不受影响。写盘走 deleteEntries 的 commit()。
     * v1.3.21 M24：首条件追加源——两个 CMS 站同用数字 vodId 且同集时，
     * 只比 vodId + 集会连另一源的记录一起删掉。
     */
    fun deleteContinueWatch(context: Context, entry: HistoryEntry) {
        val list = getHistory(context)
        val keys = list.filter { e ->
            (entry.vodId.isNotBlank() && e.vodId == entry.vodId && e.episodeIndex == entry.episodeIndex &&
                e.sourceType == entry.sourceType && e.sourceKey == entry.sourceKey) ||
                (e.url == entry.url && e.timestamp == entry.timestamp)
        }.map { it.url to it.timestamp }.toSet()
        if (keys.isEmpty()) return
        deleteEntries(context, keys)
    }

    /** 清空全部历史（显式清空即用户主动放弃，连损坏备份一起清，标记复位） */
    @Synchronized
    fun clear(context: Context) {
        prefs(context).edit().remove(KEY_LIST).remove(KEY_LIST_CORRUPT_BAK).apply()
        corruptLoaded = false
    }
}
