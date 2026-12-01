package com.movieshell.ui.reader

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.material.icons.automirrored.filled.Comment
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.automirrored.filled.Article
import androidx.compose.material.icons.filled.MoreVert
import com.movieshell.ui.novel.GlassMenu
import com.movieshell.ui.novel.NovelMotion
import com.movieshell.ui.novel.novelClickable
import com.movieshell.ui.novel.GlassMenuItem
import com.movieshell.ui.novel.rememberReduceMotion
import com.movieshell.ui.components.AppSearchBar
import android.app.Activity
import android.graphics.Typeface
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Slider
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.ModalBottomSheet
import com.movieshell.ui.components.sheetListScrollGuard
import androidx.compose.material3.SliderDefaults
import com.movieshell.ui.components.AppToast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.Comment
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.List
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.ManageSearch
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import com.movieshell.ui.components.TechDialog
import com.movieshell.ui.components.TechTextField
import com.movieshell.ui.novel.ChapterCommentDialog
import com.movieshell.ui.novel.ParagraphCommentSheet
import com.movieshell.ui.novel.chapterParagraphCommentTotal
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.activity.compose.BackHandler
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.movieshell.domain.model.Chapter
import com.movieshell.domain.model.Novel
import com.movieshell.domain.model.ParagraphComment
import com.movieshell.domain.model.ReadingProgress
import com.movieshell.data.novel.BookSourceManager
import com.movieshell.domain.model.ChapterMeta
import com.movieshell.domain.model.ContentFail
import com.movieshell.data.novel.NovelBookCache
import com.movieshell.data.novel.NovelBookSearch
import com.movieshell.data.novel.NovelContentService
import com.movieshell.data.novel.NovelSourceEngine
import com.movieshell.data.novel.PyBookSourceManager
import com.movieshell.data.store.Bookmark
import com.movieshell.data.store.BookmarkStore
import com.movieshell.core.log.LogBus
import com.movieshell.data.store.NovelStore
import com.movieshell.data.store.ReadingProgressStore
import com.movieshell.data.store.ReadingStatsStore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.isActive
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.absoluteValue
import androidx.compose.material.icons.filled.SwapHoriz

/**
 * v0.35.0 基础阅读器。
 *
 * - 打开恢复进度（章 + 章内字符偏移估算），无进度从第 0 章起；
 * - 退出（Dispose）时自动保存进度；
 * - 字号 14~24sp、夜间模式切换；目录弹窗可跳转。
 *
 * v0.89.0：背景主题四档（白/米黄/护眼绿/夜间黑，替代旧夜间开关）；
 * 翻页模式三档（上下滚动/左右覆盖/仿真翻页，默认左右覆盖）；书签。
 */
// v0.211.0 审计修复：不随组合销毁的写盘作用域（退出保存用）。
private val readerIoScope = kotlinx.coroutines.CoroutineScope(
    kotlinx.coroutines.SupervisorJob() + kotlinx.coroutines.Dispatchers.IO,
)

/** v1.2.14：小说向前预载章数——从当前章起往后预载这么多章（不含当前章）。 */
const val PRELOAD_AHEAD_COUNT = 10

/** v1.2.14：向前预载窗口（纯函数）：只往后、不往前、不含当前章；越界截断。 */
fun preloadIndices(center: Int, total: Int, ahead: Int = PRELOAD_AHEAD_COUNT): List<Int> {
    if (total <= 0 || ahead <= 0) return emptyList()
    val start = (center + 1).coerceAtLeast(0)
    val end = minOf(center + ahead, total - 1)
    if (start > end) return emptyList()
    return (start..end).toList()
}

/** v1.4.34 D-P2-9：正文在内存里往前留几章（滚动模式窗口化用）。 */
const val CONTENT_WINDOW_BEHIND = 2

/**
 * v1.4.34 D-P2-9：正文内存窗口（纯函数）——只保留 [center] 前后窗口内
 * 章节的 content，窗口外置空（目录、标题、下标、地址一律不动）。
 * 无内容被清掉时原样返回同一列表，调用方可用 `!==` 判是否要写回状态。
 * 窗口外章节的正文下次进窗口时由 fetchChapter 从磁盘缓存补回，不走网络。
 */
fun retainContentWindow(
    chapters: List<Chapter>,
    center: Int,
    behind: Int = CONTENT_WINDOW_BEHIND,
    ahead: Int = PRELOAD_AHEAD_COUNT,
): List<Chapter> {
    if (chapters.isEmpty()) return chapters
    val lo = (center - behind).coerceAtLeast(0)
    val hi = minOf(center + ahead, chapters.size - 1)
    var changed = false
    val out = chapters.mapIndexed { i, c ->
        if (i in lo..hi || c.content.isBlank()) c
        else {
            changed = true
            c.copy(content = "")
        }
    }
    return if (changed) out else chapters
}

/** v0.211.0 审计修复：详情目录点某章要直达该章——路由只带
 *  书 id、不带章节参数，原来目录点击只能按旧进度打开。书架点
 *  目录时先把目标章写进这个一次性请求，阅读器载入时消费它
 *  （消费后立即清零，别的入口进阅读器不受影响）。 */
object ReaderJumpRequest {
    var chapter: Int? = null
}

/**
 * v0.244.0：定位目标（目录/书签/滑杆/上下章/恢复共用）。
 * Offset = 章内字符位置；Title = 章首（标题锚点）；LastText = 上一章末页
 * （该章最后一个正文字符所在的全局页）。三者分开定义、分开映射，不混用。
 */
private sealed class LandingTarget {
    abstract val chapter: Int
    data class Offset(override val chapter: Int, val offset: Int) : LandingTarget()
    data class Title(override val chapter: Int) : LandingTarget()
    data class LastText(override val chapter: Int) : LandingTarget()
}

/** v1.4.34 B-P1-3：分页前沿章停滞上限与退避基数（见 ReaderScreen 分页 effect）。 */
private const val MAX_PAGINATION_STALLS = 3
private const val PAGINATION_STALL_BACKOFF_MS = 1000L
/** v1.4.34 第二轮（GPT 复审 B-P1-3）：结果驱动重试时，等在途请求出结果的轮询间隔。 */
private const val PAGINATION_STALL_POLL_MS = 100L

/** v1.4.34 B-P1-3：分页前沿章停滞计数（chapter=-1 表示无停滞）。 */
private class PaginationStallTracker(var chapter: Int = -1, var count: Int = 0)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReaderScreen(
    novelId: String,
    onBack: () -> Unit = {},
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var novel by remember { mutableStateOf<Novel?>(null) }

    // v0.214.0：顶栏来源名（JSON 查名、PY 查标题、本地直显；查不到回落 key）。
    val jsonSources by BookSourceManager.sources.collectAsState()
    val pyRules by PyBookSourceManager.rules.collectAsState()
    LaunchedEffect(Unit) {
        withContext(Dispatchers.IO) {
            BookSourceManager.load(context)
            PyBookSourceManager.load(context)
        }
    }
    val readerSourceName = when (val k = novel?.sourceKey) {
        null -> ""
        "local" -> "本地"
        else -> jsonSources.firstOrNull { it.key == k }?.name
            ?: pyRules.firstOrNull { it.name == k.removePrefix(PyBookSourceManager.SOURCE_KEY_PREFIX) }?.title
            ?: k
    }
    var chapters by remember { mutableStateOf<List<Chapter>>(emptyList()) }
    // v0.84.0：换源
    var showChangeSource by remember { mutableStateOf(false) }
    var sourceVersion by remember { mutableIntStateOf(0) }
    var chapterIndex by remember { mutableIntStateOf(0) }
    // v0.98.0：阅读统计——会话开始时间 + 看过的章节集合（退出时记时长/章节数）
    val sessionStartMs = remember(novelId) { System.currentTimeMillis() }
    val chaptersSeen = remember(novelId) { mutableSetOf<Int>() }
    LaunchedEffect(chapterIndex) { chaptersSeen.add(chapterIndex) }
    var loaded by remember { mutableStateOf(false) }
    // v0.61.0：设置持久化，打开即读档
    val savedSettings = remember { ReaderSettings.load(context) }
    var fontSize by remember { mutableIntStateOf(savedSettings.fontSize) }
    // v0.89.0：背景主题 0=白 1=米黄 2=护眼绿 3=夜间黑（替代旧 nightMode 开关）
    var bgTheme by remember { mutableIntStateOf(savedSettings.bgTheme) }
    // v0.89.0：翻页模式 0=上下滚动 1=左右覆盖 2=仿真翻页
    var pageMode by remember { mutableIntStateOf(savedSettings.pageMode) }
    // v0.294.5：正文左右边距（持久化）；夜间切换前的日间背景（夜间钮切回用）
    var marginDp by remember { mutableIntStateOf(savedSettings.marginDp) }
    var lastDayTheme by remember {
        mutableIntStateOf(savedSettings.bgTheme.takeIf { it != 3 && it != 7 && it != 10 } ?: 1)
    }
    var showToc by remember { mutableStateOf(false) }
    var showSettings by remember { mutableStateOf(false) }
    // v0.36.0：行距三档、亮度（-1=跟随系统）
    // v0.194.0追加：字体五档（0=系统默认 1=无衬线 2=衬线 3=等宽 4=手写），
    // 旧版衬线开关迁移见 ReaderSettings.load；胶囊字本身用对应字体渲染。
    var fontFamily by remember { mutableIntStateOf(savedSettings.fontFamily) }
    val readerFont = readerFontFamilyOf(fontFamily)
    var wasImmersiveBeforeSettings by remember { mutableStateOf(false) }
    var lineHeightRatio by remember { mutableStateOf(savedSettings.lineHeightRatio) }
    var brightness by remember { mutableStateOf(savedSettings.brightness) }
    // v0.61.0：沉浸模式（点按正文切换顶底栏；195 恢复，194 的点击分区已撤掉）
    var immersive by remember { mutableStateOf(false) }
    var contentLoading by remember { mutableStateOf(false) }
    // v0.270.0（T20）：正文拉取的 job 与世代号——原来每次 scope.launch 各管各，
    // 旧章的 finally 会把新章的 contentLoading 提前灭掉；现在只认最新一单。
    var contentJob by remember { mutableStateOf<Job?>(null) }
    var contentLoadGen by remember { mutableIntStateOf(0) }
    // v1.2.14：预载任务集——切书/退出时取消未完成的预载（正文主任务 contentJob 不在此列，
    // 当前章优先：主任务照常跑，预载只在主任务成功后才启动，不抢当前章）。
    val preloadJobs = remember { mutableSetOf<Job>() }
    fun cancelPreloads() {
        preloadJobs.toList().forEach { it.cancel() }
        preloadJobs.clear()
    }
    // v0.109.0 A7：正文拉取失败给可见反馈——Toast + 正文区重试入口，不许静默空白页
    var contentLoadError by remember { mutableStateOf(false) }
    // v0.250.0：失败原因与错误态同进退，错误区标题与 Toast 用同一套短提示。
    var contentLoadReason by remember { mutableStateOf<ContentFail?>(null) }
    // v0.251.0：会话内失败记忆——自动加载不再重拉失败章，手动重试才解除；离开阅读器即清零。
    val failedChapters = remember { mutableStateMapOf<Int, ContentFail>() }
    // v0.251.0：净化后空白时的原文暂存——仅本次会话临时查看用，绝不写盘。
    var purifyFallbackText by remember { mutableStateOf<String?>(null) }
    var purifyFallbackIndex by remember { mutableIntStateOf(-1) }
    // v0.72.0：音量键翻页
    var volumePageTurn by remember { mutableStateOf(savedSettings.volumePageTurn) }
    var pageHeight by remember { mutableIntStateOf(0) }
    // v0.89.0：翻页模式分页用正文区宽
    var pageWidth by remember { mutableIntStateOf(0) }

    // v0.244.0：连续阅读——视口状态（两种模式统一）：视口顶部所在章节 + 该章字符偏移。
    // chapterIndex 跟随视口走；进度保存/书签/底栏/顶栏都读这一组，不再各算各的。
    var viewportChapter by remember { mutableIntStateOf(0) }
    var viewportOffset by remember { mutableIntStateOf(0) }
    // v0.244.0：定位请求（目录/书签/滑杆/上下章/恢复共用）：发请求只立 landing，
    // 落点由履行效果在内容与排版就绪、滚动停稳后执行；用户中途换目标直接覆盖。
    var landing by remember { mutableStateOf<LandingTarget?>(null) }
    // v0.244.0：全局分页布局版本——字号/行距/字体/屏宽高/刷新本章时 +1，
    // 分页整体重建，落点按视口章节 + 偏移重新定位。
    var layoutVersion by remember { mutableIntStateOf(0) }
    // v0.244.0：滚动模式布局缓存（非 state，不触发重组）：章内正文布局与标题高度，
    // 供视口换算与精确定位校准用；内容一变 onTextLayout 就会刷新。
    val chapterLayouts = remember { mutableMapOf<Int, TextLayoutResult>() }
    val titleHeights = remember { mutableMapOf<Int, Float>() }
    // v0.244.0：加载中章节集合（去重用）：同一章并发只拉一次。
    val loadingChapters = remember { mutableSetOf<Int>() }
    var locateJob by remember { mutableStateOf<Job?>(null) }

    // v0.89.0：书签
    var showBookmarks by remember { mutableStateOf(false) }
    var bookmarks by remember { mutableStateOf<List<Bookmark>>(emptyList()) }
    // v0.215.0：章内搜索（本章正文内找词、点结果跳转；滚动模式按恢复同款公式换算像素，翻页模式按页首偏移跳页）。
    var showChapterSearch by remember { mutableStateOf(false) }
    var chapterSearchQuery by remember { mutableStateOf("") }
    // v1.4.28：书内搜索（全书正文内找词，只搜已缓存章节；提交时跑一次、点结果跳转）。
    var showBookSearch by remember { mutableStateOf(false) }
    var bookSearchQuery by remember { mutableStateOf("") }
    var bookSearchResults by remember { mutableStateOf<NovelBookSearch.BookSearchResult?>(null) }
    var bookSearchDone by remember { mutableStateOf(false) }
    var bookSearching by remember { mutableStateOf(false) }
    var bookSearchJob by remember { mutableStateOf<Job?>(null) }
    // v1.1.3：段评入口开关（只有本章带评论链接时才点亮图标）。
    var showComment by remember { mutableStateOf(false) }
    // v1.1.10：结构化段评——按章缓存的评论（数据层自带 24 小时 sidecar 缓存，
    // UI 只记本会话已拉到的章，不再自己做缓存）；底弹目标章与默认展开段。
    val paraCommentsByChapter = remember { mutableStateMapOf<Int, List<ParagraphComment>>() }
    var paraCommentsLoadingChapter by remember { mutableIntStateOf(-1) }
    var showParaSheet by remember { mutableStateOf(false) }
    var paraSheetChapter by remember { mutableIntStateOf(-1) }
    var paraSheetPara by remember { mutableStateOf<Int?>(null) }
    // v0.61.0：设置变化即存档（v0.89.0：加 bgTheme/pageMode；nightMode 按 bgTheme 回填做兼容）
    LaunchedEffect(fontSize, bgTheme, fontFamily, lineHeightRatio, brightness, volumePageTurn, pageMode, marginDp) {
        ReaderSettings.save(
            context,
            ReaderSettings.Settings(
                fontSize = fontSize,
                nightMode = bgTheme == 3,
                fontFamily = fontFamily,
                lineHeightRatio = lineHeightRatio,
                brightness = brightness,
                volumePageTurn = volumePageTurn,
                bgTheme = bgTheme,
                pageMode = pageMode,
                marginDp = marginDp,
            ),
        )
    }

    // v0.36.0：亮度 Slider 直接写 Activity 的 Window
    val activity = context as? Activity
    LaunchedEffect(brightness) {
        activity?.let {
            val lp = it.window.attributes
            lp.screenBrightness = brightness
            it.window.attributes = lp
        }
    }
    // 退出阅读器时恢复系统亮度
    DisposableEffect(Unit) {
        onDispose {
            activity?.let {
                val lp = it.window.attributes
                lp.screenBrightness = -1f
                it.window.attributes = lp
            }
        }
    }

    // v0.61.0：在线书源章节正文按需拉取（本地 TXT 导入的 content 本来就有，不走这里）
    // v0.64.0：本地 PY 书源的书（sourceKey 以 "pybook:" 开头）走 PY 链路
    // v0.99.0 P1-8/P1-9：预加载任务与翻页自动存档任务，翻章时取消上一次
    var saveJob by remember { mutableStateOf<Job?>(null) }
    // 注意：局部 fun 必须先声明后调用，故放在 LaunchedEffect 之前
    /** v0.250.0：正文失败原因→用户提示（短句，诊断细节进日志，不猜限流）。 */
    fun failText(f: ContentFail): String = when (f) {
        ContentFail.VERIFY -> "当前章节需要验证，请完成验证后重试"
        ContentFail.TIMEOUT -> "正文加载超时，请稍后重试"
        ContentFail.DNS -> "网络连接异常，请检查网络后重试"
        ContentFail.FORBIDDEN -> "章节暂时无法访问，请稍后重试"
        ContentFail.PARSE_EMPTY -> "正文解析失败，可重试或反馈问题"
        ContentFail.PURIFY_EMPTY -> "正文净化后为空，可能是净化规则过宽"
        else -> "正文加载失败，请点击重试"
    }

    /** v0.72.0：拉取章节正文并写库（纯 IO，不碰 UI 状态），返回失败原因，null=成功。
     * v0.250.0：allowGate 区分主动读与预加载——预加载绝不弹验证页。
     * v0.251.0：force 供刷新本章绕过“已有正文跳过”；净化后空白不写盘、不覆盖旧正文。 */
    suspend fun fetchChapter(index: Int, allowGate: Boolean, force: Boolean = false): ContentFail? {
        val c = chapters.getOrNull(index) ?: return ContentFail.UNKNOWN
        if (!force && c.content.isNotBlank()) return null
        val n = novel ?: return ContentFail.UNKNOWN
        // v1.4.34 D-P2-9：先读磁盘缓存——窗口化后内存里只有窗口内正文，
        // 窗口外章节（尤其本地书、已缓存的在线章节）先从磁盘补，不直接
        // 走网络；磁盘也没有才往下走网络拉取。force（刷新本章）跳过这步。
        if (!force) {
            val disk = runCatching {
                withContext(Dispatchers.IO) { NovelStore.chapter(context, n.id, index)?.content }
            }.onFailure { if (it is CancellationException) throw it }.getOrNull().orEmpty()
            if (disk.isNotBlank()) {
                chapters = chapters.map { if (it.index == index) it.copy(content = disk) else it }
                return null
            }
        }
        if (c.url.isBlank()) return null
        // v1.4.27 解缠③：拉正文→全局净化→空白保护→写盘统一走 NovelContentService（单入口），
        // 本处只管把结果落到阅读器内存态；顺序与口径见 NovelContentService 注释。
        val engine = runCatching { NovelSourceEngine.novelEngineForKey(context, n.sourceKey) }
            .onFailure { if (it is CancellationException) throw it }
            .getOrNull() ?: return ContentFail.UNKNOWN
        return when (
            val r = NovelContentService.fetchAndStore(
                context, engine, n.id, n.sourceKey, ChapterMeta(index, c.title, c.url), allowGate,
            )
        ) {
            is NovelContentService.Outcome.Ok -> {
                chapters = chapters.map { if (it.index == index) it.copy(content = r.text) else it }
                null
            }
            is NovelContentService.Outcome.PurifyEmpty -> {
                // 原文只暂存本次会话，查看原文入口用，绝不写回缓存。
                purifyFallbackText = r.raw
                purifyFallbackIndex = index
                ContentFail.PURIFY_EMPTY
            }
            is NovelContentService.Outcome.Failed -> r.reason
        }
    }

    // v0.251.0：force 供刷新本章；onSuccess 供窗口加载在当前章成功后触发邻章预载。
    fun ensureContent(index: Int, force: Boolean = false, onSuccess: (() -> Unit)? = null) {
        val c = chapters.getOrNull(index) ?: return
        // v1.4.34 D-P2-9：url 为空也不再直接跳过——本地书正文在磁盘，
        // fetchChapter 会先从磁盘补（窗口化后内存里可能没它）。
        if (!force && c.content.isNotBlank()) return
        if (!force && failedChapters.containsKey(index)) return
        if (!loadingChapters.add(index)) return
        // v0.270.0（T20）：新一单先取消旧一单，世代号只认最新——旧单的
        // finally / 错误态 / onSuccess 不再碰新单的状态。
        contentJob?.cancel()
        contentLoadGen += 1
        val myGen = contentLoadGen
        contentJob = scope.launch {
            try {
                contentLoading = true
                contentLoadError = false
                contentLoadReason = null
                // v0.109.0 A7：fetchChapter 返回值别再丢掉——失败时 Toast + 置错误态给重试入口
                val fail = fetchChapter(index, allowGate = true, force = force)
                if (fail != null) {
                    // v0.250.0：任务已取消（用户已离开）时不置错误态、不弹 Toast。
                    if (!isActive) return@launch
                    if (myGen != contentLoadGen) return@launch
                    failedChapters[index] = fail
                    contentLoadError = true
                    contentLoadReason = fail
                    AppToast.show(context, failText(fail), long = false)
                    // v0.244.0：正对着这章的定位请求别让用户空等——退回当前视口位置。
                    if (landing?.chapter == index) {
                        landing = LandingTarget.Offset(viewportChapter, viewportOffset)
                    }
                    return@launch
                }
                failedChapters.remove(index)
                if (myGen == contentLoadGen) onSuccess?.invoke()
            } finally {
                loadingChapters.remove(index)
                if (myGen == contentLoadGen) contentLoading = false
            }
        }
    }

    /** v0.244.0：静默拉一章（窗口预加载用）：不碰 contentLoading、不 Toast，失败就失败。
     * v0.251.0：失败章记入会话失败记忆，本次会话不再自动重拉。
     * v1.4.34 修复轮（GPT 审码 B-P1-3）：force 供分页前沿停滞重试——失败记忆
     * 只拦普通预载，不拦分页的受控重试；force 时先清失败记忆再拉，加载中
     * 仍不重复发请求（loadingChapters 守卫不变）。 */
    fun loadChapterSilent(index: Int, force: Boolean = false) {
        val c = chapters.getOrNull(index) ?: return
        // v1.4.34 D-P2-9：url 为空也不再直接跳过——本地书正文在磁盘，
        // fetchChapter 会先从磁盘补（窗口化后内存里可能没它）。
        if (c.content.isNotBlank()) return
        if (!force && failedChapters.containsKey(index)) return
        if (force) failedChapters.remove(index)
        if (!loadingChapters.add(index)) return
        // v1.2.14：Job 在 launch 返回后同步登记——登记与启动之间没有挂起点，
        // 切书取消不可能漏掉刚启动的预载；finally 里摘掉自己，跑完与取消都不残留。
        var job: Job? = null
        job = scope.launch {
            try {
                val fail = fetchChapter(index, allowGate = false)
                if (fail != null) failedChapters[index] = fail else failedChapters.remove(index)
            } finally {
                loadingChapters.remove(index)
                job?.let { preloadJobs.remove(it) }
            }
        }
        preloadJobs.add(job)
    }

    /** v1.2.14：向前静默预载——只往后 PRELOAD_AHEAD_COUNT 章，不含当前章；
     * 失败章、已加载章、加载中章自动跳过（见 loadChapterSilent）。 */
    fun preloadWindow(center: Int) {
        for (i in preloadIndices(center, chapters.size)) loadChapterSilent(i)
    }

    /** v0.244.0：窗口加载——当前章走 ensureContent（带失败反馈），往后 10 章静默预载。
     * v0.251.0：当前章优先——当前章没好之前不启动新的预加载，当前章成功后再预载；
     * 当前章已加载则直接预载；失败章本次会话不再自动重试。
     * v1.2.14：窗口由前后各 2 章改成只往后 10 章（PRELOAD_AHEAD_COUNT）。 */
    fun ensureContentWindow(center: Int) {
        val c = chapters.getOrNull(center)
        if (c != null && c.content.isNotBlank()) {
            preloadWindow(center)
        } else {
            ensureContent(center) {
                preloadWindow(center)
                // v0.251.0：加载中窗口又变了时，成功后也按最新视口补预载，不依赖过期窗口。
                if (chapterIndex != center) preloadWindow(chapterIndex)
            }
        }
    }

    // v1.4.27 Step 4c：「查看原文」常驻——顶栏「更多 → 查看原文」任何一章都可看未净化原文。
    // 净化后为空的章直接用本次会话暂存的原文；其他章用现有引擎接口 content() 现拉一次，
    // 只进对话框内存显示，不写盘、不改缓存、不改正文（与 v0.251.0 临时查看原文同口径）。
    var rawDialog by remember { mutableStateOf<ReaderRawState?>(null) }
    var showTopMore by remember { mutableStateOf(false) }
    fun openRawText() {
        val idx = chapterIndex
        val c = chapters.getOrNull(idx) ?: return
        val fallback = purifyFallbackText
        if (purifyFallbackIndex == idx && fallback != null) {
            rawDialog = ReaderRawState(idx, c.title, fallback, null)
            return
        }
        val n = novel
        if (n == null || n.sourceKey == "local" || c.url.isBlank()) {
            rawDialog = ReaderRawState(idx, c.title, null, "本地导入的书没有网页原文，正文就是导入时的文本。")
            return
        }
        rawDialog = ReaderRawState(idx, c.title, null, null)
        scope.launch {
            val engine = runCatching { NovelSourceEngine.novelEngineForKey(context, n.sourceKey) }
                .onFailure { if (it is CancellationException) throw it }
                .getOrNull()
            val r = engine?.let { e ->
                runCatching { e.content(ChapterMeta(idx, c.title, c.url), true) }
                    .onFailure { if (it is CancellationException) throw it }
                    .getOrNull()
            }
            val next = rawStateOf(idx, c.title, r) { failText(it) }
            // 用户已关掉或换了章再开的，不覆盖
            if (rawDialog?.let { it.index == idx && it.raw == null && it.error == null } == true) rawDialog = next
        }
    }

    // v0.242.0：重读本章（图2顶栏/悬浮刷新钮）——强制重拉；页码/滚动位置不动
    // （恢复效果认领过本章会直接放行，不重定位）。本地 TXT 书没有可拉的链接，直接返回。
    // v0.251.0：不再先清正文——失败时保留旧正文＋Toast，不清空正文区。
    fun refreshChapter() {
        val idx = chapterIndex
        val c = chapters.getOrNull(idx) ?: return
        if (c.url.isBlank()) return
        failedChapters.remove(idx)
        contentLoadError = false
        contentLoadReason = null
        // v0.244.0：正文换了，全局分页整体重建（布局版本 +1），落点按视口重定位。
        layoutVersion++
        ensureContent(idx, force = true) { preloadWindow(chapterIndex) }
    }

    // 载入书 + 章节 + 进度（v0.84.0：换源后 sourceVersion 递增触发重载）
    LaunchedEffect(novelId, sourceVersion) {
        // v1.2.14：切书/换源先取消旧书未完成的预载，旧书的失败记忆也清掉——
        // 失败记忆按章下标记，留着会让新书同下标的章被误判为失败章而跳过预载。
        cancelPreloads()
        failedChapters.clear()
        val n = withContext(Dispatchers.IO) { NovelStore.get(context, novelId) }
        val cs = withContext(Dispatchers.IO) { NovelStore.chapters(context, novelId) }
        val p = withContext(Dispatchers.IO) { ReadingProgressStore.load(context, novelId) }
        // v0.61.0：直进阅读器时书源可能还没载入，先载入再按需拉正文
        if (BookSourceManager.sources.value.isEmpty()) {
            BookSourceManager.load(context)
        }
        novel = n
        // v1.1.10：换源重载后旧源的段评作废——不清会把旧源评论挂在新源章节下。
        paraCommentsByChapter.clear()
        // v0.211.0 审计修复：目录直达——有一次性跳转请求时优先用它，
        // 而不是按旧进度恢复；无请求时走原有进度恢复。
        val jump = ReaderJumpRequest.chapter
        ReaderJumpRequest.chapter = null
        // v1.4.34 D-P2-9：起始章先算出来再落内存——滚动模式只留起始章
        // 窗口内的正文在内存（数千章全书正文常驻是 GC 压力来源），窗口外
        // 章节的正文由 fetchChapter 按需从磁盘补；翻页模式不动，全局分页
        // 要顺序排全书，窗口化会逼它逐章现拉。
        val start = when {
            jump != null && jump in cs.indices -> jump
            p != null && p.chapterIndex in cs.indices -> p.chapterIndex
            else -> 0
        }
        if (jump != null && jump in cs.indices) {
            chapterIndex = jump
            landing = LandingTarget.Title(jump)
        } else if (p != null && p.chapterIndex in cs.indices) {
            chapterIndex = p.chapterIndex
            // v0.244.0：offset 0 就是章首（标题可见），大于 0 才按字符偏移落点。
            landing = if (p.charOffset <= 0) LandingTarget.Title(p.chapterIndex)
                else LandingTarget.Offset(p.chapterIndex, p.charOffset)
        }
        chapters = if (pageMode == 0) retainContentWindow(cs, start) else cs
        loaded = true
        ensureContentWindow(chapterIndex)
    }

    val chapter = chapters.getOrNull(chapterIndex)

    // v1.1.10：本站支不支持结构化段评——只看书源规则字段，不看有没有拉到评论。
    val structuredCommentsSupported = novel?.sourceKey?.let { k ->
        jsonSources.firstOrNull { it.key == k }?.ruleParagraphComments?.isNotBlank() == true
    } ?: false
    // v1.1.10：当前章已拉到的结构化评论与本章总数（total 求和，未知时按条数算）。
    val curParaComments = paraCommentsByChapter[chapterIndex].orEmpty()
    val curParaTotal = chapterParagraphCommentTotal(curParaComments)

    // v0.244.0：连续阅读——滚动模式用 LazyColumn 连续流，不再按章切页；
    // 翻页模式用全局分页（见 ContinuousBookLayout），页表来自实测排版。
    val density = LocalDensity.current
    val continuousListState = rememberLazyListState()
    // 正文区内边距与旧分支一致：左右 20dp、上下 12dp。
    val bodyStyle = TextStyle(
        fontSize = fontSize.sp,
        lineHeight = (fontSize * lineHeightRatio).sp,
        fontFamily = readerFont,
    )
    val titleStyle = TextStyle(
        fontSize = (fontSize + 2).sp,
        fontWeight = FontWeight.Bold,
    )
    val titleBottomPx = with(density) { 16.dp.toPx() }
    val innerWidthPx = (pageWidth - with(density) { (marginDp * 2).dp.toPx() }).toInt().coerceAtLeast(0)
    val innerHeightPx = (pageHeight - with(density) { 24.dp.toPx() }).coerceAtLeast(0f)
    // v0.194.0追加：一屏步长（屏高减一行）——音量键与点击分区共用。
    val pageStep = remember(pageHeight, fontSize, lineHeightRatio, density) {
        val linePx = with(density) { (fontSize * lineHeightRatio).sp.toPx() }.toInt()
        (pageHeight - linePx).coerceAtLeast(pageHeight / 2)
    }
    var pagination by remember { mutableStateOf(BookPagination.empty(0)) }
    val pagerState = rememberPagerState(pageCount = { pagination.displayPageCount.coerceAtLeast(1) })
    val textMeasurer = rememberTextMeasurer()
    // v1.4.34 B-P1-3：分页前沿章停滞计数（remember 存活，effect 重启不丢；
    // 非 State，不触发重组）。前沿章一有正文进展即清零（见循环内复位）。
    // v1.5.5（TA S2）：键上 novelId——切书后旧书的停滞章/计数不能串到新书
    //（同章序号会直接命中“已停滞 3 次”提前收手）。
    val paginationStall = remember(novelId) { PaginationStallTracker() }
    // v0.244.0：全局分页增量构建（只翻页模式跑）：从 frontier 起每帧排 5 章，
    // 遇到未到正文的章先静默拉取、等正文到了再续；样式/尺寸/布局版本一变
    // 就整体重建（key 对不上时先清零再排，不把新旧样式的页混在一起）。
    var paginationBuiltKey by remember { mutableStateOf("") }
    LaunchedEffect(pageMode, layoutVersion, pageWidth, pageHeight, fontSize, lineHeightRatio, readerFont, chapters, marginDp) {
        if (pageMode == 0) return@LaunchedEffect
        val key = "$fontSize|$lineHeightRatio|$fontFamily|$pageWidth|$pageHeight|$marginDp|$layoutVersion"
        if (paginationBuiltKey != key) {
            pagination = BookPagination.empty(layoutVersion)
            paginationBuiltKey = key
        }
        while (true) {
            val cur = pagination
            if (cur.fullyDone || innerWidthPx <= 0 || innerHeightPx <= 0f) break
            val next = chapters.getOrNull(cur.frontierChapter) ?: break
            if (next.content.isBlank() && next.url.isNotBlank()) {
                // v1.4.34 B-P1-3：前沿章未缓存时退避重试。核实：报告称“近零间隔
                // 忙轮询”不准确——本循环每批以 withFrameNanos 让出一帧，且
                // 拉取失败不改 chapters、effect 不会因此重启；真正的缺口是
                // 无退避、无上限。
                // v1.4.34 修复轮（GPT 审码 B-P1-3）：重试必须用 force=true——
                // 不带 force 时 loadChapterSilent 会被失败记忆（failedChapters）
                // 直接拦掉；force 只清本章的失败记忆、加载中仍不重复发请求
                // （loadingChapters 守卫不变）。
                // v1.4.34 第二轮（GPT 复审 B-P1-3 未通过）：计数必须按真实
                // 失败次数，不能按调用次数——上轮先 count++ 再调函数，慢失败
                // （一次请求 8 秒才失败）时后两次调用全被“加载中”拦掉，次数
                // 用完、实际只发了一次请求。本轮改为结果驱动：发一次请求后等
                // 在途请求出结果（loadingChapters 里没这章了才算一轮结束），
                // 正文到了走循环顶排版，仍无正文才计一次失败、退避 1s/2s 再
                // 发下一次；三次真实失败后本轮收手。delay 只挂起协程，不占主线程。
                if (paginationStall.chapter != next.index) {
                    paginationStall.chapter = next.index
                    paginationStall.count = 0
                }
                // v1.4.34 第二轮补（TA 复审 S1）：恢复前置检查——tracker 是
                // remember 持久、chapters 又是 effect key：本章 3 次真实失败
                // 收手后，任何其他章正文到达都会重启 effect；没这行，每次重启
                // 都会对同一停滞章再发一次注定失败的请求。加回后“每次停滞总共
                // 3 次”，结果驱动计数本身不受影响（计数仍发生在真实失败后）。
                if (paginationStall.count >= MAX_PAGINATION_STALLS) break
                loadChapterSilent(next.index, force = true)
                // 等本轮请求出结果：在途请求完成才算一次重试。
                while (next.index in loadingChapters) delay(PAGINATION_STALL_POLL_MS)
                val reloaded = chapters.getOrNull(next.index) ?: break
                if (reloaded.content.isNotBlank()) continue
                // 仍无正文：这是一次真实失败，计数、退避、再试。
                paginationStall.count++
                if (paginationStall.count >= MAX_PAGINATION_STALLS) break
                delay(PAGINATION_STALL_BACKOFF_MS * paginationStall.count.toLong())
                continue
            }
            // 有进展即清零：前沿章已排或已换章，旧停滞计数作废。
            paginationStall.chapter = -1
            paginationStall.count = 0
            pagination = paginateChapterRange(
                measurer = textMeasurer,
                chapters = chapters,
                base = cur,
                maxChapters = 5,
                bodyStyle = bodyStyle,
                titleStyle = titleStyle,
                titleBottomPx = titleBottomPx,
                innerWidthPx = innerWidthPx,
                innerHeightPx = innerHeightPx,
            )
            withFrameNanos { }
        }
    }
    // v0.247.0（DS20）：翻页模式末页点下一页不再静默吞掉——排版未完
    // 时记下待翻页，页数一长出来就自动翻过去；排版已完（真书末）或
    // 用户已手动翻页时清除，不乱跳。
    // 第 2 轮：currentPage 必须进 key——只在效果内读它不会订阅变化，
    // 手动翻页后待翻页要立刻失效，不能等到别的 key 变化才清除；
    // 自动翻页先把待翻页清零再翻，不会把自己的翻页误判成手动操作。
    // 第 3 轮：isScrollInProgress 也进 key——滚动中效果只提前返回不清除，
    // 滚动结束本身必须触发重跑，否则停在原页且无其他 key 变化时待翻页
    // 永远等不到结算；滚动结束重跑后按页码比对决定清除还是翻页。
    var pendingPageDownFrom by remember { mutableIntStateOf(-1) }
    LaunchedEffect(pageMode, pagination.displayPageCount, pagination.fullyDone, pendingPageDownFrom, pagerState.currentPage, pagerState.isScrollInProgress) {
        if (pageMode == 0 || pendingPageDownFrom < 0) {
            pendingPageDownFrom = -1
            return@LaunchedEffect
        }
        if (pagerState.isScrollInProgress) return@LaunchedEffect
        if (pagerState.currentPage != pendingPageDownFrom) {
            pendingPageDownFrom = -1
            return@LaunchedEffect
        }
        if (pagerState.currentPage < (pagerState.pageCount - 1).coerceAtLeast(0)) {
            pendingPageDownFrom = -1
            pagerState.animateScrollToPage(pagerState.currentPage + 1)
        } else if (pagination.fullyDone) {
            // 排完了仍停在待翻页：真书末，清除
            pendingPageDownFrom = -1
        }
        // 否则仍在末页且排版未完：留着待翻页，等下一批页
    }
    // v0.244.0：显示条件一变（字号/行距/字体/屏尺寸），布局版本 +1——分页
    // 整体重建，落点按视口重新定位（下面的 layoutVersion 效果接管）。
    LaunchedEffect(fontSize, lineHeightRatio, fontFamily, pageWidth, pageHeight, marginDp) {
        if (loaded) layoutVersion++
    }

    /** v0.244.0：当前阅读位置换算成字符偏移（进度保存/书签用，两种模式统一）。
     * 视口状态就是唯一事实源：滚动模式由连续流视口跟踪写，翻页模式由
     * 全局页切换写，不再用像素比例或单章页码反推。 */
    fun computeOffset(): Int = viewportOffset


    /** v0.244.0：滚动模式章首定位：把目标章顶（标题）带到视口顶。 */
    suspend fun scrollToChapterTop(index: Int) {
        continuousListState.scrollToItem(index)
        var frames = 0
        while (frames < 30) {
            val hasItem = continuousListState.layoutInfo.visibleItemsInfo.any { it.index == index }
            if (hasItem) break
            withFrameNanos { }
            frames++
        }
    }

    // v0.244.0：定位履行——滚动模式：目标章正文未到先拉取，等到了再精确定位。
    // 滚动停稳才落点（241/243 的守门原则保留）；新请求直接覆盖旧请求。
    LaunchedEffect(landing, pageMode, loaded, chapters, continuousListState.isScrollInProgress) {
        val target = landing ?: return@LaunchedEffect
        if (!loaded || pageMode != 0) return@LaunchedEffect
        if (continuousListState.isScrollInProgress) return@LaunchedEffect
        val tc = chapters.getOrNull(target.chapter) ?: return@LaunchedEffect
        if (tc.content.isBlank()) {
            if (tc.url.isNotBlank()) ensureContentWindow(target.chapter)
            return@LaunchedEffect
        }
        locateJob?.cancel()
        locateJob = scope.launch {
            val len = tc.content.length
            val linePx = with(density) { (fontSize * lineHeightRatio).sp.toPx() }
            val ok = when (target) {
                is LandingTarget.Offset -> if (target.offset <= 0) {
                    scrollToChapterTop(target.chapter)
                    true
                } else {
                    calibrateScrollToChar(
                        continuousListState, target.chapter, target.offset, len,
                        { chapterLayouts[it] }, { titleHeights[it] ?: 0f }, 0f,
                    )
                }
                is LandingTarget.Title -> {
                    scrollToChapterTop(target.chapter)
                    true
                }
                is LandingTarget.LastText -> calibrateScrollToChar(
                    continuousListState, target.chapter, len, len,
                    { chapterLayouts[it] }, { titleHeights[it] ?: 0f },
                    (pageHeight - linePx).coerceAtLeast(0f),
                )
            }
            if (ok) landing = null
        }
    }

    // v0.244.0：定位履行——翻页模式：目标页没排出来先等（分页效果在向后排，
    // 目标章正文未到时先拉取）；滚动停稳才跳页；布局版本对不上时等重建。
    LaunchedEffect(landing, pageMode, loaded, pagination.displayPageCount, pagination.frontierChapter, pagination.fullyDone, pagerState.isScrollInProgress) {
        val target = landing ?: return@LaunchedEffect
        if (!loaded || pageMode == 0) return@LaunchedEffect
        if (pagerState.isScrollInProgress) return@LaunchedEffect
        if (pagination.layoutVersion != layoutVersion) return@LaunchedEffect
        val page = when (target) {
            is LandingTarget.Offset -> pagination.pageIndexForPosition(target.chapter, target.offset)
            is LandingTarget.Title -> pagination.titlePage(target.chapter)
            is LandingTarget.LastText -> pagination.lastTextPage(target.chapter)
        }
        if (page == null) {
            val tc = chapters.getOrNull(target.chapter)
            if (tc != null && tc.content.isBlank() && tc.url.isNotBlank()) {
                ensureContentWindow(target.chapter)
            }
            return@LaunchedEffect
        }
        pagerState.scrollToPage(page)
        // 落点后视口直接跟新页走，不依赖页码变化触发跟随效果。
        pagination.displayPages.getOrNull(page)?.firstPosition()?.let { (ch, off) ->
            viewportChapter = ch
            viewportOffset = off
            chapterIndex = ch
        }
        landing = null
    }

    // v0.244.0：布局版本一变（字号/行距/字体/屏尺寸/刷新本章），按视口章节 +
    // 偏移重新定位——分页重建后履行效果按新布局落点，滚动模式同理校准。
    LaunchedEffect(layoutVersion) {
        if (!loaded) return@LaunchedEffect
        if (landing != null) return@LaunchedEffect
        val ch = viewportChapter
        if (ch !in chapters.indices) return@LaunchedEffect
        landing = if (viewportOffset <= 0) LandingTarget.Title(ch)
            else LandingTarget.Offset(ch, viewportOffset)
    }

    // v0.244.0：翻页 2 秒 debounce 自动存进度（只翻页模式）：页一切换就重计时，
    // 存的是视口章节 + 偏移（全局页只是排版结果，不进进度文件）。
    LaunchedEffect(pagerState.currentPage) {
        if (pageMode == 0 || !loaded) return@LaunchedEffect
        saveJob?.cancel()
        saveJob = scope.launch {
            delay(2000)
            if (pageMode == 0 || !loaded) return@launch
            ReadingProgressStore.save(
                context,
                ReadingProgress(novelId, viewportChapter, viewportOffset, chapterTitle = chapters.getOrNull(viewportChapter)?.title.orEmpty()),
            )
        }
    }

    // v0.244.0：滚动停止即存（只滚动模式）：isScrollInProgress 一次手势只变两次，
    // 不拿滚动像素当 key，避免每滚一像素就重组。
    LaunchedEffect(continuousListState.isScrollInProgress) {
        if (pageMode != 0 || continuousListState.isScrollInProgress || !loaded || chapter == null) return@LaunchedEffect
        ReadingProgressStore.save(
            context,
            ReadingProgress(novelId, viewportChapter, viewportOffset, chapterTitle = chapters.getOrNull(viewportChapter)?.title.orEmpty()),
        )
    }

    // v0.244.0：翻页模式视口跟随全局页：页一切换，视口章节 + 偏移就取该页
    // 首个片段位置；定位进行中（landing 非空）时不抢，由履行效果统一落点。
    LaunchedEffect(pagerState.currentPage) {
        if (pageMode == 0 || landing != null) return@LaunchedEffect
        val page = pagination.displayPages.getOrNull(pagerState.currentPage) ?: return@LaunchedEffect
        val (ch, off) = page.firstPosition()
        viewportChapter = ch
        viewportOffset = off
        chapterIndex = ch
    }

    // v0.244.0：视口章节一切换就保证往后 10 章正文在手（滚动模式跟随手指，
    // 翻页模式跟随页码；定位目标章由 locate 另外保证）。v1.2.14：窗口由前后各 2 章改成只往后 10 章。
    // v1.4.34 D-P2-9：滚动模式下先清窗口外正文再补窗口——长会话里内存只留
    // 当前章前后窗口；翻页模式不动（全局分页要顺序排全书、往回翻也要正文在手）。
    LaunchedEffect(chapterIndex, loaded) {
        if (!loaded) return@LaunchedEffect
        if (pageMode == 0) {
            val stripped = retainContentWindow(chapters, chapterIndex)
            if (stripped !== chapters) chapters = stripped
        }
        ensureContentWindow(chapterIndex)
    }

    // v1.4.34 D-P2-9：滚动切翻页时一次把窗口外正文从磁盘补回内存——全局分页
    // 要顺序排全书，窗口化留下的空白章会逼它逐章现拉（每章一次整文件解析）；
    // 磁盘是事实源（拉到的正文都先写盘才进内存），一次全量读盘即补齐。
    // 切回滚动模式时不主动清，章切换效果会按窗口收掉。
    LaunchedEffect(pageMode, loaded) {
        if (!loaded || pageMode == 0) return@LaunchedEffect
        if (chapters.none { it.content.isBlank() }) return@LaunchedEffect
        val disk = runCatching {
            withContext(Dispatchers.IO) { NovelStore.chapters(context, novelId) }
        }.onFailure { if (it is CancellationException) throw it }.getOrNull().orEmpty()
        if (disk.isEmpty()) return@LaunchedEffect
        val diskByIndex = disk.associateBy { it.index }
        chapters = chapters.map { c ->
            val d = diskByIndex[c.index]
            if (c.content.isBlank() && d != null && d.content.isNotBlank()) c.copy(content = d.content) else c
        }
    }

    // v1.1.10：结构化段评——章切换时源支持就后台拉一次；失败静默（入口不显示，
    // 不 Toast、不报错）；同一章只拉一次，换源后由重载效果清表再拉。
    LaunchedEffect(chapterIndex, structuredCommentsSupported, loaded, sourceVersion) {
        if (!loaded || !structuredCommentsSupported) return@LaunchedEffect
        val c = chapters.getOrNull(chapterIndex) ?: return@LaunchedEffect
        if (paraCommentsByChapter.containsKey(c.index)) return@LaunchedEffect
        val n = novel ?: return@LaunchedEffect
        paraCommentsLoadingChapter = c.index
        try {
            val engine = NovelSourceEngine.novelEngineForKey(context, n.sourceKey)
                ?: return@LaunchedEffect
            val list = engine.paragraphComments(
                novelId,
                ChapterMeta(c.index, c.title, c.url, c.commentUrl),
                allowGate = true,
            )
            if (list.isNotEmpty()) paraCommentsByChapter[c.index] = list
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            // 静默：入口不显示
        } finally {
            if (paraCommentsLoadingChapter == c.index) paraCommentsLoadingChapter = -1
        }
    }

    /** v0.244.0：定位总入口（目录/书签/滑杆/上下章/恢复共用）：只立请求 + 即时存进度，落点归履行效果。 */
    fun locate(target: LandingTarget) {
        if (target.chapter !in chapters.indices) return
        // 即时存进度（旧 jumpTo 同款）：目标章位置先写盘，落点随后跟上。
        val len = chapters.getOrNull(target.chapter)?.content?.length ?: 0
        val off = when (target) {
            is LandingTarget.Offset -> target.offset.coerceIn(0, len)
            is LandingTarget.Title -> 0
            is LandingTarget.LastText -> len
        }
        scope.launch {
            ReadingProgressStore.save(
                context,
                ReadingProgress(novelId, target.chapter, off, chapterTitle = chapters.getOrNull(target.chapter)?.title.orEmpty()),
            )
        }
        landing = target
        showToc = false
        showBookmarks = false
        ensureContentWindow(target.chapter)
    }

    /** offset 0 就是章首（标题可见），大于 0 按字符偏移落点。 */
    fun locateChapterOffset(chapter: Int, offset: Int) {
        if (offset <= 0) locate(LandingTarget.Title(chapter))
        else locate(LandingTarget.Offset(chapter, offset))
    }

    /** v1.4.28：书内搜索点结果——①-R1：内存快照可能落后于磁盘（后台整本缓存只写盘），先把磁盘正文补进内存再跳。 */
    fun openBookSearchHit(hit: NovelBookSearch.BookHit) {
        showBookSearch = false
        scope.launch {
            val mem = chapters.getOrNull(hit.chapterIndex)
            if (mem != null && mem.content.isBlank()) {
                val diskContent = runCatching {
                    NovelStore.chapters(context, novelId).getOrNull(hit.chapterIndex)?.content
                }.onFailure { if (it is CancellationException) throw it }.getOrNull()
                if (!diskContent.isNullOrBlank()) {
                    chapters = chapters.map {
                        if (it.index == hit.chapterIndex) it.copy(content = diskContent) else it
                    }
                }
            }
            locateChapterOffset(hit.chapterIndex, hit.offset)
        }
    }

    /** 上一章按钮：回上一章末页（233 定论，GPT 第三轮的标题页说法已纠正）。 */
    fun locatePrevChapter() {
        if (chapterIndex > 0) locate(LandingTarget.LastText(chapterIndex - 1))
    }

    /** 下一章按钮：进下一章章首（标题锚点）。 */
    fun locateNextChapter() {
        if (chapterIndex < chapters.size - 1) locate(LandingTarget.Title(chapterIndex + 1))
    }

    // 退出时保存进度。用 rememberUpdatedState 保证 onDispose 拿到最新的章节和偏移值。
    val latestIndex by rememberUpdatedState(chapterIndex)
    val latestTitle by rememberUpdatedState(chapter?.title.orEmpty())
    val latestOffset by rememberUpdatedState(computeOffset())
    val latestLen by rememberUpdatedState(chapter?.content?.length ?: 0)
    // v0.216.0（C7）：退出保存沿用滚动停存同款守卫——没载入完、或 chapter
    // 为空（书坏了／被删了）时不写盘，否则一次空打开就把真进度洗成第 0 章。
    val latestLoaded by rememberUpdatedState(loaded)
    val latestChapter by rememberUpdatedState(chapter)
    DisposableEffect(novelId) {
        onDispose {
            // v1.2.14：退出/切书时取消未完成的预载任务，不让旧书的拉取继续跑。
            cancelPreloads()
            val len = latestLen
            // v0.98.0：阅读统计（时长按天切分，章节记去重后的看过数）
            val statStart = sessionStartMs
            val statChapters = chaptersSeen.size
            val statEnd = System.currentTimeMillis()
            // v0.211.0 审计修复：退出保存原来用随组合销毁的 scope，
            // 组合销毁时该 scope 可能已被取消，正常退出也可能丢最后
            // 一段进度；改走不随组合销毁的应用级作用域。
            readerIoScope.launch {
                // v0.188.0 M25：进度只写 ReadingProgressStore 一处；书架 lastReadChapter
                // 由 NovelStore 读侧派生，不再双写 index，中间崩溃不再两处各说各话。
                if (latestLoaded && latestChapter != null) {
                    ReadingProgressStore.save(
                        context,
                        ReadingProgress(novelId, latestIndex, latestOffset.coerceIn(0, len), chapterTitle = latestTitle),
                    )
                }
                ReadingStatsStore.recordSession(context, statStart, statEnd, statChapters)
            }
        }
    }


    /** v0.194.0追加：统一翻页动作——音量键与点击分区共用同一套逻辑。 */
    fun pageUp() {
        if (pageMode == 0) {
            val info = continuousListState.layoutInfo
            val first = info.visibleItemsInfo.minByOrNull { it.offset }
            val atTop = first == null || (first.index == 0 && first.offset >= 0)
            if (atTop) {
                locatePrevChapter()
            } else {
                scope.launch { continuousListState.scroll { scrollBy(-pageStep.toFloat()) } }
            }
        } else {
            if (pagerState.currentPage > 0) {
                scope.launch { pagerState.animateScrollToPage(pagerState.currentPage - 1) }
            }
            // 翻页模式已是整本全局页：第 0 页就是书首，停住，不再跨章跳。
        }
    }

    fun pageDown() {
        if (pageMode == 0) {
            val info = continuousListState.layoutInfo
            val last = info.visibleItemsInfo.maxByOrNull { it.offset }
            val atEnd = last != null && last.index == chapters.size - 1 &&
                last.offset + last.size <= info.viewportSize.height
            if (atEnd) {
                locateNextChapter()
            } else {
                scope.launch { continuousListState.scroll { scrollBy(pageStep.toFloat()) } }
            }
        } else {
            if (pagerState.currentPage < (pagerState.pageCount - 1).coerceAtLeast(0)) {
                scope.launch { pagerState.animateScrollToPage(pagerState.currentPage + 1) }
            } else if (!pagination.fullyDone) {
                // 排版未完的末页：这次按压记下待翻页，页一排出来就自动翻，
                // 不再让用户对着没反应的末页空按。
                pendingPageDownFrom = pagerState.currentPage
            }
            // 已到已确认末页且排版已完：全书排完就是书末，停住。
        }
    }

    /** v0.194.0追加：开设置时先把顶底栏叫出来（设置面板本身就是菜单），关时恢复原样。 */
    /** v0.195.0：194 的点击分区已撤掉（点按恢复只出菜单），onContentTap 随之删除。 */
    // v0.242.0：界面面板（图2底栏“界面”）与设置面板分开——界面只放
    // 显示组（字号/字体/行距/背景），设置只放阅读组+管理组；两个面板
    // 各自不到半屏，互不重复入口。
    // 局部变量必须先声明后使用：openSettings 要读它，故声明放在 openSettings 之前，
    // 不能放在 openDisplaySettings 之前（v0.145.0 同类教训，v0.251.0 构建 #466 即此挂掉）。
    var showDisplaySettings by remember { mutableStateOf(false) }
    // v0.251.0：两面板互斥＋只在“都没开→开一个”时保存沉浸态——双面板叠开会覆盖
    // wasImmersiveBeforeSettings，关完恢复不到原来的沉浸态（复核必改条件）。
    fun openSettings() {
        if (!showSettings && !showDisplaySettings) wasImmersiveBeforeSettings = immersive
        showDisplaySettings = false
        immersive = false
        showSettings = true
    }

    fun closeSettings() {
        showSettings = false
        immersive = wasImmersiveBeforeSettings
    }

    // v0.251.0：同上，互斥＋只在都没开时保存沉浸态。
    fun openDisplaySettings() {
        if (!showSettings && !showDisplaySettings) wasImmersiveBeforeSettings = immersive
        showSettings = false
        immersive = false
        showDisplaySettings = true
    }
    fun closeDisplaySettings() {
        showDisplaySettings = false
        immersive = wasImmersiveBeforeSettings
    }

    // v0.251.0：面板打开时点正文先收面板，不切换沉浸式栏；面板关了再点才切换。
    fun onContentTap() {
        when {
            showDisplaySettings -> closeDisplaySettings()
            showSettings -> closeSettings()
            else -> immersive = !immersive
        }
    }

    // v0.245.0：悬浮夜间钮已删——夜间只走背景档里的夜间黑/深灰/墨绿，
    // toggleNight 随悬浮钮一并删除，不再留第二条夜间入口。

    // v0.72.0：音量键翻页注册（开着才接管音量键，离开页面/关掉即释放）
    // v0.89.0：翻页模式下音量键改为前后翻页
    // v0.193.0：滚动模式按页滚时留一行重叠（上一页末行 = 下一页首行），
    // 免得翻页后接不上；步长随字号/行距/屏高变，故都进 key。
    // v0.194.0：章末/章首跨章——滚动模式到头/到底进上下章（上一章末页/
    // 下一章章首），翻页模式全局页到头/到底即停；handler 走 rememberUpdatedState，
    // 不用靠一长串 key 重注册。局部函数先声明后调用，故必须放在 pageUp 定义之后。
    // v0.244.0：音量键 handler 改走 rememberUpdatedState——pageUp/pageDown 每帧
    // 都是新闭包，旧写法靠一长串 key 重注册才拿到当前章，新写法注册一次即可。
    val latestPageUp by rememberUpdatedState { pageUp() }
    val latestPageDown by rememberUpdatedState { pageDown() }
    DisposableEffect(volumePageTurn) {
        if (volumePageTurn) {
            VolumeKeyRouter.onVolumeUp = { latestPageUp(); true }
            VolumeKeyRouter.onVolumeDown = { latestPageDown(); true }
        }
        onDispose {
            VolumeKeyRouter.onVolumeUp = null
            VolumeKeyRouter.onVolumeDown = null
        }
    }

    // v0.89.0：书签
    fun refreshBookmarks() {
        scope.launch { bookmarks = BookmarkStore.list(context, novelId) }
    }

    fun addBookmark() {
        val c = chapter ?: return
        scope.launch {
            // v0.246.0：写盘失败要反馈——原来不管成败都提示“已添加书签”并刷新列表，
            // 失败时用户以为加上了，重启后书签没了。
            val ok = BookmarkStore.add(
                context,
                novelId,
                Bookmark(
                    chapterIndex = chapterIndex,
                    charOffset = computeOffset(),
                    chapterTitle = c.title,
                    createdAt = System.currentTimeMillis(),
                ),
            )
            if (ok) {
                refreshBookmarks()
                AppToast.show(context, "已添加书签", long = false)
            } else {
                AppToast.show(context, "书签保存失败，请重试", long = false)
            }
        }
    }

    // v0.61.0：阅读进度百分比（按章节）
    val progressPct = if (chapters.isNotEmpty()) {
        ((chapterIndex + 1) * 100 / chapters.size).coerceIn(0, 100)
    } else 0

    // v0.89.0：背景主题配色 0=白 1=米黄 2=护眼绿 3=夜间黑
    // v0.193.0：4=跟随系统——之前背景是写死的米黄/白，手机切深浅色主题时
    // 阅读页纹丝不动（用户原话“为什么都不变化”）；跟随档取 App 主题的
    // 实际深浅（App 主题默认就是跟随系统），深→夜间黑、浅→白。
    val followDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    // v1.3.1：底色映射抽到 ReaderSystemBars（可单测），此处只调。
    val bg = ReaderSystemBars.readerBgColor(bgTheme, followDark)
    // v1.3.1：系统栏跟随阅读页底色——发布给 MainActivity，离页清掉。
    SideEffect { ReaderSystemBars.publish(bg) }
    DisposableEffect(Unit) { onDispose { ReaderSystemBars.clear() } }
    val fg = when (bgTheme) {
        2 -> Color(0xFF2E3B2E)
        3 -> Color(0xFFD8D8D8)
        4 -> if (followDark) Color(0xFFD8D8D8) else Color(0xFF2B2B2B)
        5 -> Color(0xFF263746)
        6 -> Color(0xFF34322E)
        7 -> Color(0xFFD9DEE7)
        8 -> Color(0xFF4A3238)
        9 -> Color(0xFF38324A)
        10 -> Color(0xFFD6E2D8)
        else -> Color(0xFF2B2B2B)
    }
    // v0.245.0：阅读背景的实际深浅——弹窗/面板跟它走，不跟系统主题走。
    // 深色档：3 夜间黑、7 深灰、10 墨绿；4 跟随系统档按系统深浅算。
    val isReaderDark = bgTheme == 3 || bgTheme == 7 || bgTheme == 10 ||
        (bgTheme == 4 && followDark)
    // 跟阅读背景走的配色副本：深浅与系统一致时原样用系统配色，不一致时
    // 只换底/字/次要字/描边/主按钮这几项，弹窗和面板不再发白或发黑。
    val readerScheme = if (isReaderDark == followDark) {
        MaterialTheme.colorScheme
    } else if (isReaderDark) {
        MaterialTheme.colorScheme.copy(
            background = Color(0xFF171B28),
            surface = Color(0xFF232839),
            surfaceVariant = Color(0xFF2E3342),
            onSurface = Color(0xFFE8EAF0),
            onSurfaceVariant = Color(0xFFB0B7C3),
            outline = Color(0xFF7A8290), // v1.2.14 E片：深色阅读配色描边 #454B56 只有约 1.7:1，改 #7A8290（3.78:1）
            primary = Color(0xFF7AA7F7),
            onPrimary = Color(0xFF18243A),
        )
    } else {
        MaterialTheme.colorScheme.copy(
            background = Color.White,
            surface = Color.White,
            surfaceVariant = Color(0xFFF0F0F0),
            onSurface = Color(0xFF242424),
            onSurfaceVariant = Color(0xFF666666),
            outline = Color(0xFF757575), // v1.2.14 E片：浅色阅读配色描边 #E0E0E0 只有 1.43:1，改 #757575（4.61:1）
        )
    }

    // v0.241.0：根布局改 Box 包 Column——设置面板要贴底悬浮且不遮罩
    // （边调边看正文实时变化），Column 里贴不了底，改由 Box 承接。
    Box(modifier = Modifier.fillMaxSize()) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(bg),
    ) {
        // v1.4.27 Step 4c：顶栏挪出 Column，改为悬浮玻璃栏（见 Column 之后的 ReaderChromeFade），
        // 不再占正文高度——点按切换显隐时正文不跳动、不重新分页。
        // v1.1.3：段评——半屏看站方评论页（只看，不解析不存）。
        if (showComment) {
            val url = chapter?.commentUrl.orEmpty()
            if (url.isNotBlank()) {
                ChapterCommentDialog(
                    chapterTitle = chapter?.title.orEmpty(),
                    commentUrl = url,
                    onDismiss = { showComment = false },
                )
            }
        }

        // v1.1.10：结构化段评底弹（只看不写）——跟阅读背景深浅走 readerScheme，
        // 与目录底弹同款包法；滚动模式点分段入口时只展开该段，翻页模式默认展开第一段。
        if (showParaSheet) {
            val targetComments = paraCommentsByChapter[paraSheetChapter].orEmpty()
            MaterialTheme(
                colorScheme = readerScheme,
                typography = MaterialTheme.typography,
                shapes = MaterialTheme.shapes,
            ) {
                ParagraphCommentSheet(
                    chapterTitle = chapters.getOrNull(paraSheetChapter)?.title.orEmpty(),
                    comments = targetComments,
                    loading = paraCommentsLoadingChapter == paraSheetChapter && targetComments.isEmpty(),
                    initialParaIndex = paraSheetPara,
                    onDismiss = { showParaSheet = false },
                )
            }
        }

        // v0.84.0：换源弹窗
        val curNovel = novel
        if (showChangeSource && curNovel != null) {
            ChangeSourceDialog(
                novel = curNovel,
                currentChapterTitle = chapter?.title.orEmpty(),
                currentChapterIndex = chapterIndex,
                forceDark = isReaderDark,
                onDismiss = { showChangeSource = false },
                onSwitched = { newIndex ->
                    showChangeSource = false
                    // v0.84.0：先存新进度再重载，否则重载会被旧进度覆盖
                    scope.launch {
                        // v0.217.0（F44）：标题按新目录算——原来拿旧目录列表取
                        // newIndex 处的标题，换源后书架行显示的是旧源章名；
                        // 新目录刚由换源写盘，从盘上取最准。
                        val newTitle = runCatching { NovelStore.chapters(context, novelId) }
                            .getOrNull()?.getOrNull(newIndex)?.title.orEmpty()
                        // v0.188.0 M25：只写进度事实源，不再双写 index（派生读跟随）。
                        ReadingProgressStore.save(
                            context,
                            ReadingProgress(novelId, newIndex, 0, chapterTitle = newTitle),
                        )
                        chapterIndex = newIndex
                        sourceVersion++
                    }
                },
            )
        }

        // v0.215.0：章内搜索弹窗——本章正文内找词，点结果跳转（不跨章）。
        if (showChapterSearch) {
            val content = chapter?.content.orEmpty()
            val matches = remember(chapterSearchQuery, content) {
                val q = chapterSearchQuery.trim()
                if (q.isEmpty() || content.isEmpty()) emptyList()
                else {
                    val hits = mutableListOf<Int>()
                    var from = 0
                    while (true) {
                        val i = content.indexOf(q, from, ignoreCase = true)
                        if (i < 0) break
                        hits += i
                        from = i + q.length.coerceAtLeast(1)
                    }
                    hits
                }
            }
            TechDialog(
                onDismissRequest = { showChapterSearch = false },
                title = "章内搜索",
                // v1.3.33：搜索结果长列表走宽松模式。
                compact = false,
                subtitle = chapter?.title.orEmpty(),
                forceDark = isReaderDark,
            ) {
                // v0.294.6：统一 AppSearchBar（实时匹配，回车收键盘）
                AppSearchBar(
                    value = chapterSearchQuery,
                    onValueChange = { chapterSearchQuery = it },
                    placeholder = "输入要找的词",
                    modifier = Modifier.fillMaxWidth(),
                    autoFocus = true,
                )
                Spacer(Modifier.height(8.dp))
                if (chapterSearchQuery.isNotBlank()) {
                    Text(
                        if (matches.isEmpty()) "本章没有找到" else "找到 ${matches.size} 处，点一条跳过去",
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(4.dp))
                }
                Column(
                    Modifier
                        .fillMaxWidth()
                        .heightIn(max = 320.dp)
                        .verticalScroll(rememberScrollState()),
                ) {
                    matches.take(50).forEachIndexed { mi, off ->
                        val q = chapterSearchQuery.trim()
                        val start = (off - 12).coerceAtLeast(0)
                        val end = (off + q.length + 12).coerceAtMost(content.length)
                        Text(
                            "…${content.substring(start, end).replace("\n", " ")}…",
                            fontSize = 13.sp,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    showChapterSearch = false
                                    locateChapterOffset(chapterIndex, off)
                                    AppToast.show(context, "第 ${mi + 1} / ${matches.size} 处", long = false)
                                }
                                .padding(vertical = 6.dp),
                        )
                    }
                    if (matches.size > 50) {
                        Text("只列出前 50 处", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }

        // v1.4.28：书内搜索——只搜已缓存正文章节，未缓存不拉取；提交时跑一次。
        if (showBookSearch) {
            // 覆盖行口径抄 BookDetailDialog 的缓存行：订阅 NovelBookCache.progress，
            // 运行中显示实时 done/total，停下时重算 cachedCount。
            val cacheMap by NovelBookCache.progress.collectAsState()
            val live = cacheMap[novelId]
            var bookCached by remember(novelId) { mutableStateOf<Pair<Int, Int>?>(null) }
            LaunchedEffect(novelId, live?.running) {
                bookCached = runCatching { NovelBookCache.cachedCount(context, novelId) }.onFailure { if (it is CancellationException) throw it }.getOrNull()
            }
            val cacheRunning = live?.running == true
            val (cachedDone, cachedTotal) = if (live != null) live.done to live.total else bookCached ?: (0 to 0)
            TechDialog(
                onDismissRequest = {
                    bookSearchJob?.cancel()
                    showBookSearch = false
                },
                title = "书内搜索",
                // v1.3.33：搜索结果长列表走宽松模式。
                compact = false,
                subtitle = novel?.title.orEmpty(),
                forceDark = isReaderDark,
            ) {
                AppSearchBar(
                    value = bookSearchQuery,
                    onValueChange = { bookSearchQuery = it },
                    placeholder = "输入要找的词",
                    modifier = Modifier.fillMaxWidth(),
                    autoFocus = true,
                    // ①-R2：AppSearchBar 自带 onSearch（回车/点放大镜触发），不用另写输入框。
                    onSearch = { q ->
                        val query = q.trim()
                        if (query.isEmpty()) return@AppSearchBar
                        bookSearching = true
                        bookSearchDone = false
                        bookSearchJob?.cancel()
                        bookSearchJob = scope.launch {
                            // 搜磁盘章节（内存快照可能落后于后台整本缓存的写盘）。
                            val disk = runCatching { NovelStore.chapters(context, novelId) }.onFailure { if (it is CancellationException) throw it }.getOrNull().orEmpty()
                            bookSearchResults = NovelBookSearch.searchInBook(disk, query)
                            bookCached = runCatching { NovelBookCache.cachedCount(context, novelId) }.onFailure { if (it is CancellationException) throw it }.getOrNull()
                            bookSearching = false
                            bookSearchDone = true
                        }
                    },
                )
                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        if (cachedTotal > 0) "已缓存 $cachedDone/$cachedTotal 章，仅搜已缓存章节"
                        else "仅搜已缓存章节",
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f),
                    )
                    if (novel?.sourceKey != "local" && !(cachedTotal > 0 && cachedDone >= cachedTotal)) {
                        TextButton(onClick = {
                            if (cacheRunning) NovelBookCache.cancel(novelId)
                            else NovelBookCache.start(context, novelId)
                        }) {
                            Text(
                                if (cacheRunning) "取消"
                                else if (cachedDone > 0) "继续缓存" else "缓存全本",
                                fontSize = 12.sp,
                            )
                        }
                    }
                }
                Spacer(Modifier.height(4.dp))
                if (bookSearching) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        CircularProgressIndicator(
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp,
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            "正在搜索…",
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                } else if (bookSearchDone) {
                    val result = bookSearchResults
                    if (result == null || result.totalHits == 0) {
                        Text(
                            "没有找到",
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    } else {
                        Text(
                            "在 ${result.chaptersWithHits} 章中找到 ${result.totalHits} 处" +
                                if (result.listedHits < result.totalHits) "，只列出前 ${result.listedHits} 处" else "",
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(Modifier.height(4.dp))
                        Column(
                            Modifier
                                .fillMaxWidth()
                                .heightIn(max = 320.dp)
                                .verticalScroll(rememberScrollState()),
                        ) {
                            result.chapters.forEach { group ->
                                Text(
                                    "${group.chapterTitle}（${group.total} 处）",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(top = 6.dp, bottom = 2.dp),
                                )
                                group.hits.forEach { hit ->
                                    Text(
                                        hit.snippet,
                                        fontSize = 13.sp,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable { openBookSearchHit(hit) }
                                            .padding(vertical = 6.dp),
                                    )
                                }
                                if (group.total > group.hits.size) {
                                    Text(
                                        "本章共 ${group.total} 处，只列出前 ${group.hits.size} 处",
                                        fontSize = 12.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // 正文（v0.61.0：点中央切换沉浸模式；章节标题印在正文顶部）
        // v0.89.0：翻页模式 1/2 用 HorizontalPager，点按中央切换沉浸（drag 留给 pager）
        Box(
            modifier = Modifier
                .weight(1f)
                // v0.72.0：记下可视宽高（音量键按页滚 / 翻页模式粗分页）
                .onSizeChanged {
                    pageHeight = it.height
                    pageWidth = it.width
                },
        ) {
            if (!loaded) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text("载入中…", color = fg.copy(alpha = 0.75f)) // v1.2.14 E片：加载提示 0.6 浅底只有 3.81:1，改 0.75（5.94:1）
                }
            } else if (chapter == null) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text("没有章节内容", color = fg.copy(alpha = 0.75f)) // v1.2.14 E片：空态提示 0.6 浅底只有 3.81:1，改 0.75（5.94:1）
                }
            } else if (contentLoading && chapter.content.isBlank()) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        CircularProgressIndicator(color = fg.copy(alpha = 0.75f)) // v1.2.14 E片：加载圈 0.6 改 0.75，与提示字同口径
                        Spacer(Modifier.height(8.dp))
                        Text("正文加载中…", color = fg.copy(alpha = 0.75f), fontSize = 13.sp) // v1.2.14 E片：加载提示 0.6 浅底只有 3.81:1，改 0.75（5.94:1）
                    }
                }
            // v0.109.0 A7：正文拉取失败——可见错误态 + 点任意处重试，不许静默空白页
            } else if (contentLoadError && chapter.content.isBlank()) {
                Box(
                    Modifier
                        .fillMaxSize()
                        .clickable {
                            contentLoadError = false
                            contentLoadReason = null
                            failedChapters.remove(chapterIndex)
                            ensureContent(chapterIndex) { preloadWindow(chapterIndex) }
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            contentLoadReason?.let { failText(it) } ?: "正文拉取失败",
                            color = fg, fontSize = 14.sp, fontWeight = FontWeight.Bold,
                        )
                        Spacer(Modifier.height(8.dp))
                        if (contentLoadReason == ContentFail.PURIFY_EMPTY &&
                            purifyFallbackIndex == chapterIndex && purifyFallbackText != null
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                TextButton(
                                    onClick = {
                                        contentLoadError = false
                                        contentLoadReason = null
                                        failedChapters.remove(chapterIndex)
                                        ensureContent(chapterIndex) { preloadWindow(chapterIndex) }
                                    },
                                ) {
                                    Text("点击重试", color = fg.copy(alpha = 0.8f), fontSize = 14.sp)
                                }
                                TextButton(
                                    onClick = {
                                        // v0.251.0：临时查看原文——只进内存显示，不写盘。
                                        val raw = purifyFallbackText ?: return@TextButton
                                        chapters = chapters.map {
                                            if (it.index == chapterIndex) it.copy(content = raw) else it
                                        }
                                        contentLoadError = false
                                        contentLoadReason = null
                                    },
                                ) {
                                    Text("查看原文（临时）", color = fg.copy(alpha = 0.8f), fontSize = 14.sp)
                                }
                            }
                        } else {
                            TextButton(
                                onClick = {
                                    contentLoadError = false
                                    contentLoadReason = null
                                    failedChapters.remove(chapterIndex)
                                    ensureContent(chapterIndex) { preloadWindow(chapterIndex) }
                                },
                            ) {
                                Text("点击重试", color = fg.copy(alpha = 0.8f), fontSize = 14.sp)
                            }
                        }
                    }
                }
            } else if (pageMode == 0) {
                ContinuousReaderFlow(
                    chapters = chapters,
                    listState = continuousListState,
                    fontSize = fontSize,
                    lineHeightRatio = lineHeightRatio,
                    readerFont = readerFont,
                    fg = fg,
                    background = bg,
                    onToggleImmersive = { onContentTap() },
                    getBodyLayout = { chapterLayouts[it] },
                    getTitleHeight = { titleHeights[it] ?: 0f },
                    onChapterLayout = { idx, layout, titleH ->
                        chapterLayouts[idx] = layout
                        titleHeights[idx] = titleH
                    },
                    onViewportChanged = { idx, off ->
                        viewportChapter = idx
                        viewportOffset = off
                        chapterIndex = idx
                    },
                    horizontalPadding = marginDp.dp,
                    paragraphCommentsByChapter = paraCommentsByChapter,
                    onParagraphCommentClick = { chIdx, paraIdx ->
                        paraSheetChapter = chIdx
                        paraSheetPara = paraIdx
                        showParaSheet = true
                    },
                )
            } else {
                HorizontalPager(
                    state = pagerState,
                    modifier = Modifier
                        .fillMaxSize()
                        .pointerInput(Unit) {
                            detectTapGestures(onTap = { onContentTap() })
                        },
                ) { page ->
                    val pageOffset =
                        (pagerState.currentPage - page) + pagerState.currentPageOffsetFraction
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .then(
                                if (pageMode == 2) {
                                    // v0.89.0 仿真翻页：书页翻动旋转
                                    Modifier.graphicsLayer {
                                        rotationY = -30f * pageOffset
                                        cameraDistance = 12f
                                    }
                                } else Modifier,
                            ),
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(horizontal = marginDp.dp, vertical = 12.dp),
                        ) {
                            // v0.244.0：全局页按片段渲染——标题与正文同属一页时
                            // 自然同页，标题不再只挂在每章第 0 页；定位进行中
                            // （landing 非空）或页表未建好时先显示加载态，别闪旧章。
                            val gpages = pagination.displayPages
                            if (landing != null || gpages.isEmpty()) {
                                Text(
                                    text = "正文加载中…",
                                    color = fg.copy(alpha = 0.75f), // v1.2.14 E片：加载提示 0.6 浅底只有 3.81:1，改 0.75（5.94:1）
                                    fontSize = 13.sp,
                                )
                            } else {
                                gpages.getOrNull(page)?.fragments?.forEach { frag ->
                                    val fch = chapters.getOrNull(frag.chapterIndex)
                                    if (frag.isTitle) {
                                        Text(
                                            text = fch?.title.orEmpty(),
                                            color = fg,
                                            fontSize = (fontSize + 2).sp,
                                            fontWeight = FontWeight.Bold,
                                            modifier = Modifier.padding(bottom = 16.dp),
                                        )
                                    } else {
                                        val content = fch?.content.orEmpty()
                                        val start = frag.startOffset.coerceIn(0, content.length)
                                        val end = frag.endOffset.coerceIn(start, content.length)
                                        Text(
                                            text = content.substring(start, end),
                                            color = fg,
                                            fontSize = fontSize.sp,
                                            lineHeight = (fontSize * lineHeightRatio).sp,
                                            fontFamily = readerFont,
                                        )
                                    }
                                }
                            }
                        }
                        // v0.89.0 仿真翻页：翻页中的页面叠一层随偏移渐变的黑色遮罩
                        if (pageMode == 2 && pageOffset != 0f) {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(
                                        Color.Black.copy(
                                            alpha = (0.3f * pageOffset.absoluteValue)
                                                .coerceIn(0f, 0.3f),
                                        ),
                                    ),
                            )
                        }
                    }
                }
            }
        }

        // v0.242.0：沉浸页脚（对标图 1 底部）——沉浸时正文底下只留
        // 一行小字：章节名 + 页码/全书进度；点一下正文就出图 2 那套
        // chrome（顶栏 + 悬浮圆钮 + 底栏），再点收回。
        // v1.4.27 Step 4c：页脚常驻占位（只随栏显隐淡入淡出，不增删）——正文高度在两态下一致。
        val footerAlpha by animateFloatAsState(
            if (immersive) 1f else 0f,
            tween(readerChromeFadeMs(rememberReduceMotion())),
            label = "footerAlpha",
        )
        run {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .graphicsLayer { alpha = footerAlpha }
                    .padding(horizontal = marginDp.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                // v0.294.5：沉浸页脚加时间与电量（每 30 秒刷新一次）
                val (clockText, batteryPct) = rememberClockAndBattery()
                Text(
                    if (batteryPct >= 0) "$clockText  $batteryPct%" else clockText,
                    color = fg.copy(alpha = 0.75f), // v1.2.14 E片：页脚小字 0.6 浅底只有 3.81:1，改 0.75（5.94:1）
                    fontSize = ReaderChromeTokens.InfoSize, // v1.4.27 Step 4c：页码/章节信息 10sp（原 12sp）
                    maxLines = 1,
                    modifier = Modifier.padding(end = 12.dp),
                )
                Text(
                    chapter?.title ?: "",
                    color = fg.copy(alpha = 0.75f), // v1.2.14 E片：页脚小字 0.6 浅底只有 3.81:1，改 0.75（5.94:1）
                    fontSize = ReaderChromeTokens.InfoSize, // v1.4.27 Step 4c：页码/章节信息 10sp（原 12sp）
                    maxLines = 1,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    if (pageMode == 0) {
                        val len = chapter?.content?.length ?: 0
                        "本章 " + (if (len > 0) viewportOffset * 100 / len else 0) + "%"
                    } else if (pagination.fullyDone) {
                        "${pagerState.currentPage + 1}/${pagerState.pageCount}  $progressPct%"
                    } else {
                        "${pagerState.currentPage + 1}/计算中  $progressPct%"
                    },
                    color = fg.copy(alpha = 0.75f), // v1.2.14 E片：页脚小字 0.6 浅底只有 3.81:1，改 0.75（5.94:1）
                    fontSize = ReaderChromeTokens.InfoSize, // v1.4.27 Step 4c：页码/章节信息 10sp（原 12sp）
                    maxLines = 1,
                )
            }
        }

    }

    // v1.4.27 Step 4c：顶栏 / 底栏悬浮在正文之上（同一玻璃材质，跟阅读背景色），淡入淡出切换。
    ReaderChromeFade(
        visible = !immersive,
        modifier = Modifier.align(Alignment.TopCenter).padding(top = ReaderChromeTokens.BarGap),
    ) {
        ReaderTopBar(
            title = novel?.title ?: "",
            info = listOf(
                "${chapter?.title ?: ""}  $progressPct%",
                readerSourceName,
            ).filter { it.isNotBlank() }.joinToString(" · "),
            bg = bg,
            fg = fg,
            onBack = onBack,
        ) {
            // 段评：结构化段评带数角标（总定稿）；没拉到结构化评论但有评论链接时走 WebView 入口。
            if (curParaTotal > 0) {
                ReaderBarIcon(
                    Icons.AutoMirrored.Filled.Comment, "本章段评（$curParaTotal）", fg,
                    onClick = {
                        paraSheetChapter = chapterIndex
                        paraSheetPara = null
                        showParaSheet = true
                    },
                    badge = readerBadgeText(curParaTotal),
                )
            } else if (curParaComments.isEmpty() && chapter?.commentUrl?.isNotBlank() == true) {
                ReaderBarIcon(Icons.AutoMirrored.Filled.Comment, "段评", fg, onClick = { showComment = true })
            }
            ReaderBarIcon(Icons.AutoMirrored.Filled.List, "目录", fg, onClick = { showToc = true })
            Box {
                ReaderBarIcon(Icons.Filled.MoreVert, "更多", fg, onClick = { showTopMore = true })
                MaterialTheme(colorScheme = readerScheme) {
                    GlassMenu(expanded = showTopMore, onDismissRequest = { showTopMore = false }) {
                        // 原顶栏的 换源 / 书签 / 章内搜索 / 刷新 收进「更多」，功能与条件不变。
                        if (novel?.sourceKey != "local") {
                            GlassMenuItem(Icons.Filled.SwapHoriz, "换源", onClick = {
                                showTopMore = false
                                showChangeSource = true
                            })
                        }
                        GlassMenuItem(Icons.Filled.Bookmark, "书签", onClick = {
                            showTopMore = false
                            showBookmarks = true
                        })
                        GlassMenuItem(Icons.Filled.Search, "章内搜索", onClick = {
                            showTopMore = false
                            showChapterSearch = true
                        })
                        // v1.4.28：书内搜索放「章内搜索」旁边；图标换 ManageSearch，不与章内搜索同图标。
                        GlassMenuItem(Icons.Filled.ManageSearch, "书内搜索", onClick = {
                            showTopMore = false
                            showBookSearch = true
                        })
                        if (novel?.sourceKey != "local") {
                            GlassMenuItem(Icons.Filled.Refresh, "刷新本章", onClick = {
                                showTopMore = false
                                refreshChapter()
                            })
                        }
                        // v1.4.27 Step 4c：「查看原文」常驻——任何一章都能看未净化原文（只读、不写盘）。
                        GlassMenuItem(Icons.AutoMirrored.Filled.Article, "查看原文", onClick = {
                            showTopMore = false
                            openRawText()
                        })
                    }
                }
            }
        }
    }
    ReaderChromeFade(
        visible = !immersive,
        modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = ReaderChromeTokens.BarGap),
    ) {
        ReaderBottomGlass(bg = bg, fg = fg) {
            ReaderBottomBar(
                fg = fg,
                chapterIndex = chapterIndex,
                chapterCount = chapters.size,
                chapterFraction = run {
                    val len = chapter?.content?.length ?: 0
                    if (len > 0) (viewportOffset.toFloat() / len).coerceIn(0f, 1f) else 0f
                },
                // v0.233.0：上一章必须回上一章尾页（244 起走 LAST_TEXT 锚点，不再用哨兵）。
                onPrevChapter = { locatePrevChapter() },
                onNextChapter = { locateNextChapter() },
                onChapterFractionCommit = { frac ->
                    val len = chapter?.content?.length ?: 0
                    locateChapterOffset(chapterIndex, (frac * len).toInt())
                },
                onShowToc = { showToc = true },
                onOpenSettings = { openSettings() },
                onOpenDisplaySettings = { openDisplaySettings() },
                // v0.294.5：底栏夜间一键切换（夜间黑 ↔ 上次的日间背景）
                isNight = isReaderDark,
                onToggleNight = {
                    if (isReaderDark) {
                        bgTheme = lastDayTheme
                    } else {
                        lastDayTheme = bgTheme
                        bgTheme = 3
                    }
                },
            )
        }
    }
    rawDialog?.let { st ->
        ReaderRawTextDialog(
            chapterTitle = st.title,
            raw = st.raw,
            error = st.error,
            bg = bg,
            fg = fg,
            onDismiss = { rawDialog = null },
        )
    }

    // 界面面板（v0.242.0：图 2 底栏“界面”）——只放显示组（字号/
    // 字体/行距/背景），与设置面板分开；同样贴底、最高占屏高 45%、
    // 无遮罩，改动实时映在上面的正文里。
    if (showDisplaySettings) {
        BackHandler { closeDisplaySettings() }
        // v0.245.0：面板跟阅读背景深浅走（readerScheme），不再跟系统主题。
        // 注意：Box 的 align 只能在根 Box 作用域里用，MaterialTheme 不能包
        // 在 Box 外面；所以面板底色直接取 readerScheme.surface，内容再包
        // MaterialTheme，胶囊和文字才跟着深浅走。
        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .heightIn(max = (LocalConfiguration.current.screenHeightDp * 0.45f).dp)
                .clip(RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp))
                .background(readerScheme.surface),
        ) {
        MaterialTheme(
            colorScheme = readerScheme,
            typography = MaterialTheme.typography,
            shapes = MaterialTheme.shapes,
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 8.dp, bottom = 4.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Box(
                        modifier = Modifier
                            .size(36.dp, 4.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.2f)),
                    )
                }
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    val previewText = chapter?.content
                        ?.split("\n")
                        ?.firstOrNull { it.isNotBlank() }
                        ?.trim()
                        ?.takeIf { it.isNotEmpty() }
                        ?: chapter?.title.orEmpty()
                    Text(
                        previewText.ifBlank { "暂无正文预览" },
                        fontSize = fontSize.sp,
                        lineHeight = (fontSize * lineHeightRatio).sp,
                        fontFamily = readerFont,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    ReaderSectionHeader("显示")
                    // v1.1.3：阅读预设——一键套用配色＋亮度（字号/行距/边距不动，
                    // 仍是各人偏好）。改完走现有存档（LaunchedEffect 监听 bgTheme/brightness）。
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("预设", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
                        listOf(
                            "米黄护眼" to 1,
                            "夜间黑" to 3,
                            "羊皮纸" to 6,
                            "跟随系统" to 4,
                        ).forEachIndexed { i, (label, theme) ->
                            if (i > 0) Spacer(Modifier.width(4.dp))
                            ReaderPill(label, bgTheme == theme) {
                                bgTheme = theme
                                brightness = -1f
                            }
                        }
                    }
                    // 字号：步进器（去滑杆）
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("字号", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
                        ReaderStepper(
                            valueText = "${fontSize}sp",
                            onMinus = { if (fontSize > 14) fontSize-- },
                            onPlus = { if (fontSize < 24) fontSize++ },
                        )
                    }
                    // 字体：八档，胶囊字本身就用对应字体渲染
                    ReaderFontRow(fontFamily) { fontFamily = it }
                    // 行距
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("行距", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
                        listOf(1.2f to "紧凑", 1.8f to "适中", 2.4f to "疏朗").forEachIndexed { i, (ratio, label) ->
                            if (i > 0) Spacer(Modifier.width(4.dp))
                            ReaderPill(label, lineHeightRatio == ratio) { lineHeightRatio = ratio }
                        }
                    }
                    // v0.294.5：边距三档（左右留白），改完实时重排
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("边距", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
                        listOf(14 to "窄", 20 to "适中", 28 to "宽").forEachIndexed { i, (dp, label) ->
                            if (i > 0) Spacer(Modifier.width(4.dp))
                            ReaderPill(label, marginDp == dp) { marginDp = dp }
                        }
                    }
                    // 背景：十一档色块，最后一档跟随系统（深浅渐变）
                    ReaderBgRow(bgTheme) { bgTheme = it }
                }
                // v0.251.0：完成按钮去掉（设置即改即保存，完成只有关闭作用）；
                // 底部留 12dp 呼吸空间，点正文区收面板。
                Spacer(Modifier.height(12.dp))
            }
        }
        }
    }

    // 设置面板（v0.241.0：195 的居中大弹窗改回底部面板——用户要边调
    // 边看正文变化。贴底悬浮、最高只占屏高 45%、无遮罩，正文区
    // 全程可见且实时跟随字号/字体/行距/背景；内容超高时面板内滚，
    // 不再把整页盖住。完成在面板底行，返回键同样关闭。
    // v0.242.0：显示组拆到界面面板，这里只剩阅读组 + 管理组。
    // v0.245.0：面板跟阅读背景深浅走（readerScheme），同界面面板。）
    if (showSettings) {
        BackHandler { closeSettings() }
        // v0.245.0：同界面面板，align 只能在根 Box 作用域里，MaterialTheme
        // 包在 Box 里面，面板底色直接取 readerScheme.surface。
        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .heightIn(max = (LocalConfiguration.current.screenHeightDp * 0.45f).dp)
                .clip(RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp))
                .background(readerScheme.surface),
        ) {
        MaterialTheme(
            colorScheme = readerScheme,
            typography = MaterialTheme.typography,
            shapes = MaterialTheme.shapes,
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 8.dp, bottom = 4.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Box(
                        modifier = Modifier
                            .size(36.dp, 4.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.2f)),
                    )
                }
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    ReaderSectionHeader("阅读")
                    // 翻页模式
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("翻页", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
                        listOf(0 to "上下滚动", 1 to "左右覆盖", 2 to "仿真翻页").forEachIndexed { i, (mode, label) ->
                            if (i > 0) Spacer(Modifier.width(4.dp))
                            ReaderPill(label, pageMode == mode) { pageMode = mode }
                        }
                    }
                    // 音量键翻页
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("音量键翻页", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
                        ReaderPill("开", volumePageTurn) { volumePageTurn = true }
                        Spacer(Modifier.width(4.dp))
                        ReaderPill("关", !volumePageTurn) { volumePageTurn = false }
                    }
                    // 亮度（-1=跟随系统）：自动档 + 步进器（去滑杆）
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            if (brightness < 0) "亮度：跟随系统" else "亮度",
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.weight(1f),
                        )
                        ReaderPill("自动", brightness < 0, accent = true) { brightness = -1f }
                        Spacer(Modifier.width(4.dp))
                        ReaderStepper(
                            valueText = if (brightness < 0) "—" else "${(brightness * 100).toInt()}%",
                            onMinus = {
                                brightness = (if (brightness < 0) 0.5f else brightness)
                                    .minus(0.05f).coerceIn(0.05f, 1f)
                            },
                            onPlus = {
                                brightness = (if (brightness < 0) 0.5f else brightness)
                                    .plus(0.05f).coerceIn(0.05f, 1f)
                            },
                        )
                    }
                    // v0.251.0：净化规则入口移到书架更多菜单，管理组随之整组删除。
                }
                // v0.251.0：完成按钮去掉（设置即改即保存，完成只有关闭作用）；
                // 底部留 12dp 呼吸空间，点正文区收面板。
                Spacer(Modifier.height(12.dp))
            }
        }
        }
    }
    // v0.245.0：左下悬浮圆钮已整体删除——搜索、刷新只留顶栏，夜间只走
    // 背景档；悬浮钮压正文左边缘的问题随之消失，不再留占位。
    } // v0.241.0：根 Box 闭合

    // 目录弹窗（v0.61.0：打开自动滚到当前章节）
    if (showToc) {
        val tocListState = rememberLazyListState()
        LaunchedEffect(showToc) {
            if (chapterIndex in chapters.indices) {
                tocListState.scrollToItem((chapterIndex - 3).coerceAtLeast(0))
            }
        }
        // v0.294.5：目录改紧凑底部面板（跟阅读背景深浅走），打开即滚到当前章；
        // 列表挂嵌套滚动守卫——列表不在顶时下滑只滚列表，到顶再下滑才收起。
        ModalBottomSheet(
            onDismissRequest = { showToc = false },
            shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
            containerColor = readerScheme.surface,
            contentColor = readerScheme.onSurface,
            dragHandle = {
                Box(
                    modifier = Modifier
                        .padding(top = 8.dp, bottom = 4.dp)
                        .size(36.dp, 4.dp)
                        .clip(CircleShape)
                        .background(readerScheme.onSurface.copy(alpha = 0.2f)),
                )
            },
        ) {
            MaterialTheme(
                colorScheme = readerScheme,
                typography = MaterialTheme.typography,
                shapes = MaterialTheme.shapes,
            ) {
                Column(modifier = Modifier.padding(horizontal = 16.dp).padding(bottom = 12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            "目录",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            "共 ${chapters.size} 章",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.weight(1f),
                        )
                        TextButton(onClick = {
                            scope.launch {
                                if (chapterIndex in chapters.indices) {
                                    tocListState.animateScrollToItem((chapterIndex - 3).coerceAtLeast(0))
                                }
                            }
                        }) { Text("定位当前") }
                    }
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = (LocalConfiguration.current.screenHeightDp * 0.6f).dp)
                            .sheetListScrollGuard { tocListState.canScrollBackward },
                        state = tocListState,
                    ) {
                        items(chapters) { c ->
                            val isCur = c.index == chapterIndex
                            Text(
                                text = c.title,
                                fontSize = 14.sp,
                                fontWeight = if (isCur) FontWeight.SemiBold else FontWeight.Normal,
                                color = if (isCur) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.onSurface
                                },
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(
                                        if (isCur) MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)
                                        else Color.Transparent,
                                    )
                                    .clickable { locate(LandingTarget.Title(c.index)) }
                                    .padding(vertical = 10.dp, horizontal = 10.dp),
                            )
                        }
                    }
                }
            }
        }
    }

    // v0.89.0：书签列表（TechDialog）
    if (showBookmarks) {
        val dateFmt = remember { SimpleDateFormat("MM-dd HH:mm", Locale.getDefault()) }
        LaunchedEffect(showBookmarks) { refreshBookmarks() }
        TechDialog(
            onDismissRequest = { showBookmarks = false },
            title = "书签",
            subtitle = novel?.title,
            dismissText = "关闭",
            forceDark = isReaderDark,
            // v1.3.33：书签列表是长列表，走宽松模式。
            compact = false,
            // v1.2.15：内容含 LazyColumn 自己滚，TechDialog 内容区不套滚动。
            scrollable = false,
        ) {
            Button(
                onClick = { addBookmark() },
                modifier = Modifier.fillMaxWidth(),
            ) { Text("＋ 添加当前进度") }
            Spacer(Modifier.height(8.dp))
            if (bookmarks.isEmpty()) {
                Text(
                    "暂无书签",
                    fontSize = 14.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 380.dp),
                ) {
                    // v0.133.0：createdAt 是毫秒时间戳非强唯一，key 复合章节与偏移兜底防同毫秒撞车
                    items(bookmarks, key = { "${it.createdAt}_${it.chapterIndex}_${it.charOffset}" }) { b ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .clickable {
                                        locateChapterOffset(b.chapterIndex, b.charOffset)
                                    }
                                    .padding(vertical = 10.dp, horizontal = 4.dp),
                            ) {
                                Text(b.chapterTitle, fontSize = 14.sp, maxLines = 1)
                                Text(
                                    dateFmt.format(Date(b.createdAt)),
                                    fontSize = 12.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            IconButton(onClick = {
                                scope.launch {
                                    // v0.246.0：删失败不从列表里去掉——原来不管成败都先去掉，
                                    // 失败时用户以为删了，刷新后书签又回来。
                                    if (BookmarkStore.remove(context, novelId, b.createdAt)) {
                                        bookmarks = bookmarks.filterNot { it.createdAt == b.createdAt }
                                    } else {
                                        AppToast.show(context, "删除书签失败，请重试", long = false)
                                    }
                                }
                            }) {
                                Icon(
                                    Icons.Filled.Delete,
                                    "删除书签",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    }

/** v0.245.0：悬浮圆钮已随去重删除，此处不再留占位组件。 */

/** v0.196.0：设置弹窗组标题——紧凑一页版，11sp。 */
@Composable
private fun ReaderSectionHeader(text: String) {
    Text(
        text = text,
        fontSize = 11.sp,
        fontWeight = FontWeight.Bold,
        color = MaterialTheme.colorScheme.primary,
    )
}

/**
 * v0.193.0：设置页胶囊选项——替代原来一排系统味 TextButton（只变字色、无选中态，
 * 用户原话“还是系统的界面、太丑了”）。选中：主题色底 + 白字加粗；未选中：
 * 半透明浅底 + 浅灰紫字；accent 档（管理/自动）：主题色淡底 + 主题色字。
 * v0.194.0追加：font 参数——字体档的胶囊字本身用对应字体渲染，所见即所得。
 */
@Composable
private fun ReaderPill(
    text: String,
    selected: Boolean,
    accent: Boolean = false,
    dotColor: Color? = null,
    dotFollowSystem: Boolean = false,
    font: FontFamily = FontFamily.Default,
    onClick: () -> Unit,
) {
    val bg = when {
        selected -> MaterialTheme.colorScheme.primary
        accent -> MaterialTheme.colorScheme.primary.copy(alpha = 0.18f)
        else -> MaterialTheme.colorScheme.surfaceVariant
    }
    val fg = when {
        selected -> MaterialTheme.colorScheme.onPrimary
        accent -> MaterialTheme.colorScheme.primary
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(bg)
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (dotColor != null || dotFollowSystem) {
            Box(
                modifier = Modifier
                    .size(10.dp)
                    .clip(CircleShape)
                    .then(
                        if (dotFollowSystem) {
                            Modifier.background(Brush.horizontalGradient(listOf(Color.White, Color(0xFF121212))))
                        } else {
                            Modifier.background(dotColor ?: Color.Transparent)
                        },
                    )
                    .border(1.dp, MaterialTheme.colorScheme.onSurface.copy(alpha = 0.25f), CircleShape),
            )
            Spacer(Modifier.width(5.dp))
        }
        Text(
            text = text,
            fontSize = 12.sp,
            color = fg,
            fontFamily = font,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
            maxLines = 1,
        )
    }
}

/** v0.194.0追加：字体档位 → Compose 字体（系统自带五种，不用外挂字体文件）。
 * v0.245.0追加：5/6/7 走 Android 系统字体名（FontFamily(Typeface)，
 * ui-text 1.7.2  sources 已核实该构造存在），仍不打包字体文件；
 * 中文字形在部分机型上可能回退到默认中文字体，以真机为准。 */
private fun readerFontFamilyOf(v: Int): FontFamily = when (v) {
    0 -> FontFamily.Default
    2 -> FontFamily.Serif
    3 -> FontFamily.Monospace
    4 -> FontFamily.Cursive
    5 -> FontFamily(Typeface.create("sans-serif-light", Typeface.NORMAL))
    6 -> FontFamily(Typeface.create("sans-serif-condensed", Typeface.NORMAL))
    7 -> FontFamily(Typeface.create("sans-serif-medium", Typeface.NORMAL))
    else -> FontFamily.SansSerif
}

/** v0.196.0：字体行——标签定宽 + 胶囊右对齐单行排，窄屏自动折行（仍在一页内，不滚动）。 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ReaderFontRow(
    selected: Int,
    onSelect: (Int) -> Unit,
) {
    Row(verticalAlignment = Alignment.Top) {
        Text(
            "字体",
            fontSize = 12.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.width(40.dp).padding(top = 5.dp),
        )
        FlowRow(
            modifier = Modifier.weight(1f),
            horizontalArrangement = Arrangement.spacedBy(4.dp, Alignment.End),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            listOf(
                0 to "系统默认", 1 to "无衬线", 2 to "衬线", 3 to "等宽", 4 to "手写",
                5 to "细体", 6 to "紧凑", 7 to "中粗",
            ).forEach { (v, label) ->
                ReaderPill(label, selected == v, font = readerFontFamilyOf(v)) { onSelect(v) }
            }
        }
    }
}

/**
 * v0.196.0：步进器——圆形描边加减钮 + 居中数值，替代原生 Slider（字号/亮度共用）。
 * 滑杆拖动换成了点按步进，弹窗里不再有任何原生控件。
 */
@Composable
private fun ReaderStepper(
    valueText: String,
    onMinus: () -> Unit,
    onPlus: () -> Unit,
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        ReaderRoundIconButton(Icons.Filled.Remove, "减小", onMinus)
        Text(
            valueText,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.width(44.dp),
            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
            maxLines = 1,
        )
        ReaderRoundIconButton(Icons.Filled.Add, "增大", onPlus)
    }
}

@Composable
private fun ReaderRoundIconButton(icon: ImageVector, desc: String, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .size(24.dp)
            .clip(CircleShape)
            .border(1.dp, MaterialTheme.colorScheme.onSurface.copy(alpha = 0.25f), CircleShape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, desc, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(14.dp))
    }
}

/**
 * v0.196.0：背景行——标签定宽 + 胶囊右对齐单行排，窄屏自动折行（仍在一页内，不滚动）。
 * 跟随系统档带深浅渐变点，一眼认得出。
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ReaderBgRow(selected: Int, onSelect: (Int) -> Unit) {
    Row(verticalAlignment = Alignment.Top) {
        Text(
            "背景",
            fontSize = 12.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier
                .width(40.dp)
                .padding(top = 5.dp),
        )
        // v0.294.5：背景改圆形色块（下方小字名），选中描主题色边 + 勾；档位 ID 不变
        FlowRow(
            modifier = Modifier.weight(1f),
            horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.End),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            listOf(
                0 to ("白" to Color.White),
                1 to ("米黄" to Color(0xFFF7F3E8)),
                2 to ("护眼绿" to Color(0xFFE8F0E4)),
                5 to ("雾蓝" to Color(0xFFDCE8EF)),
                6 to ("暖灰" to Color(0xFFD8D4CA)),
                8 to ("樱粉" to Color(0xFFFBE9EC)),
                9 to ("淡紫" to Color(0xFFE9E4F3)),
                3 to ("夜间黑" to Color(0xFF121212)),
                7 to ("深灰" to Color(0xFF20242B)),
                10 to ("墨绿" to Color(0xFF1E2B26)),
                4 to ("跟随系统" to Color.Unspecified),
            ).forEach { (id, pair) ->
                val (label, color) = pair
                val isSel = selected == id
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier
                        .width(44.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .clickable { onSelect(id) },
                ) {
                    Box(
                        modifier = Modifier
                            .size(30.dp)
                            .clip(CircleShape)
                            .then(
                                if (color == Color.Unspecified) {
                                    Modifier.background(Brush.horizontalGradient(listOf(Color.White, Color(0xFF121212))))
                                } else {
                                    Modifier.background(color)
                                },
                            )
                            .border(
                                if (isSel) 2.dp else 1.dp,
                                if (isSel) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.2f),
                                CircleShape,
                            ),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (isSel) {
                            Icon(
                                Icons.Filled.Check,
                                contentDescription = "已选",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(16.dp),
                            )
                        }
                    }
                    Text(
                        label,
                        fontSize = 10.sp,
                        maxLines = 1,
                        color = if (isSel) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

/**
 * 阅读器底栏——第一行 上一章 / 进度条 / 下一章，第二行 目录 / 设置。
 * v0.240.0：滑杆改回本章进度——v0.239.0 把它改成全本位置，
 * 是理解错了用户原话（用户要的是本章进度，不是全本）。
 * 本版：滑杆即本章进度（视口章节内比例，两种模式统一），
 * 拖动松手只在本章内定位，不跨章；换章仍走上一章/下一章按钮。
 * 单抽成独立 composable：视口状态只传给底栏这一小块，不触发整页重组。
 * v0.245.0：进度条改细轨道 + 轨道上小球——Material3 1.3.1 的默认 Slider
 * 是 16dp 粗轨道 + 4×44dp 竖线滑块（截图里那根竖线就是它），且带末尾
 * 圆点；现改走自定义 thumb/track：轨道 4dp、无刻度无末尾
 * 圆点、滑块 12dp 圆球居中在轨道上；拖动松手才定位的语义不变。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ReaderBottomBar(
    fg: Color,
    chapterIndex: Int,
    chapterCount: Int,
    chapterFraction: Float,
    onPrevChapter: () -> Unit,
    onNextChapter: () -> Unit,
    onChapterFractionCommit: (Float) -> Unit,
    onShowToc: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenDisplaySettings: () -> Unit,
    isNight: Boolean = false,
    onToggleNight: () -> Unit = {},
) {
    // 拖动进度条只跟手，松手才定位，避免拖动中反复加载。
    // v0.245.0 修复：SliderState.isDragging 是 Material3 内部属性，外部访问
    // 编译失败；改用公开的 value 版 Slider，自己记拖动值：拖动时显示
    // 拖动值、不被外部视口进度拽回去，松手才提交定位，语义与原版一致。
    var dragValue by remember { mutableStateOf<Float?>(null) }
    val sliderValue = dragValue ?: chapterFraction
    Column(modifier = Modifier.fillMaxWidth()) {
        // v0.240.0：底栏精细化——原来是两排裸文字按钮加一根深色粗滑杆，
        // 糊在正文底下没分隔，看着生硬；现加顶部细分隔线、滑杆改柔和
        // 轨道色、上下章加小箭头、设置补图标，底栏自成一块。
        // v1.4.27 Step 4c：底栏改玻璃卡（ReaderBottomGlass 自带描边），顶部细分隔线去掉。
        // v0.294.5：章节位置小字（第 x / y 章 · 本章 %）
        if (chapterCount > 0) {
            Text(
                "第 ${chapterIndex + 1} / $chapterCount 章 · 本章 ${(sliderValue * 100).toInt()}%",
                color = fg.copy(alpha = 0.75f), // v1.2.14 E片：章节位置小字 0.55 浅底只有约 3.3:1，改 0.75（5.94:1）
                fontSize = ReaderChromeTokens.InfoSize, // v1.4.27 Step 4c：章节信息 10sp（原 11sp）
                maxLines = 1,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp),
                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
            )
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TextButton(
                onClick = onPrevChapter,
                enabled = chapterIndex > 0,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.ChevronLeft, "上一章", tint = fg, modifier = Modifier.size(ReaderChromeTokens.Icon))
                    Text("上一章", color = fg, fontSize = 12.sp)
                }
            }
            Slider(
                value = sliderValue,
                onValueChange = { dragValue = it },
                onValueChangeFinished = {
                    dragValue?.let { onChapterFractionCommit(it) }
                    dragValue = null
                },
                modifier = Modifier
                    .weight(1f)
                    .height(36.dp),
                colors = SliderDefaults.colors(
                    thumbColor = MaterialTheme.colorScheme.primary,
                    activeTrackColor = MaterialTheme.colorScheme.primary,
                    inactiveTrackColor = fg.copy(alpha = 0.55f), // v1.2.14 E片：章节滑块未播轨 0.15 浅底只有约 1.6:1，改 0.55（3.32/4.68）
                ),
                thumb = {
                    Box(
                        modifier = Modifier
                            .size(12.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primary),
                    )
                },
                track = { state ->
                    val frac = state.value.coerceIn(0f, 1f)
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(4.dp)
                            .clip(RoundedCornerShape(50))
                            .background(fg.copy(alpha = 0.15f)),
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(frac)
                                .height(4.dp)
                                .clip(RoundedCornerShape(50))
                                .background(MaterialTheme.colorScheme.primary),
                        )
                    }
                },
            )
            TextButton(
                onClick = onNextChapter,
                enabled = chapterIndex < chapterCount - 1,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("下一章", color = fg, fontSize = 12.sp)
                    Icon(Icons.Filled.ChevronRight, "下一章", tint = fg, modifier = Modifier.size(ReaderChromeTokens.Icon))
                }
            }
        }
        // v0.294.5：第二行改为图标在上、小字在下的紧凑四钮：目录 / 界面 / 夜间 / 设置（无底圈）
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ReaderBarAction(fg = fg, label = "目录", onClick = onShowToc) {
                Icon(Icons.AutoMirrored.Filled.List, null, tint = fg, modifier = Modifier.size(ReaderChromeTokens.Icon))
            }
            // v0.242.0：界面用 Aa 字样（与图 2 一致），开显示面板。
            ReaderBarAction(fg = fg, label = "界面", onClick = onOpenDisplaySettings) {
                Text("Aa", color = fg, fontWeight = FontWeight.Bold, fontSize = 14.sp)
            }
            ReaderBarAction(fg = fg, label = if (isNight) "日间" else "夜间", onClick = onToggleNight) {
                Icon(
                    if (isNight) Icons.Filled.LightMode else Icons.Filled.DarkMode,
                    null,
                    tint = fg,
                    modifier = Modifier.size(ReaderChromeTokens.Icon),
                )
            }
            ReaderBarAction(fg = fg, label = "设置", onClick = onOpenSettings) {
                Icon(Icons.Filled.Settings, null, tint = fg, modifier = Modifier.size(ReaderChromeTokens.Icon))
            }
        }
    }
}

/** v0.294.5：阅读底栏单钮——图标在上、11sp 小字在下，圆角点按区，无底圈。 */
@Composable
private fun ReaderBarAction(
    fg: Color,
    label: String,
    onClick: () -> Unit,
    icon: @Composable () -> Unit,
) {
    Column(
        modifier = Modifier
            .clip(RoundedCornerShape(12.dp))
            .novelClickable(kind = NovelMotion.Press.SMALL, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        // v1.4.27 Step 4c：图标 18dp（与顶栏统一）、小字 10sp
        Box(modifier = Modifier.height(22.dp), contentAlignment = Alignment.Center) { icon() }
        Text(label, color = fg.copy(alpha = 0.85f), fontSize = ReaderChromeTokens.ActionLabelSize, maxLines = 1)
    }
}

/** v0.294.5：沉浸页脚的时间（HH:mm）与电量百分比（读不到为 -1），30 秒刷新一次。 */
@Composable
private fun rememberClockAndBattery(): Pair<String, Int> {
    val ctx = LocalContext.current
    val fmt = remember { SimpleDateFormat("HH:mm", Locale.getDefault()) }
    var clock by remember { mutableStateOf(fmt.format(Date())) }
    var battery by remember { mutableIntStateOf(-1) }
    LaunchedEffect(Unit) {
        while (true) {
            clock = fmt.format(Date())
            battery = runCatching {
                val bm = ctx.getSystemService(android.content.Context.BATTERY_SERVICE) as android.os.BatteryManager
                bm.getIntProperty(android.os.BatteryManager.BATTERY_PROPERTY_CAPACITY)
            }.getOrDefault(-1).takeIf { it in 0..100 } ?: -1
            kotlinx.coroutines.delay(30_000)
        }
    }
    return clock to battery
}
