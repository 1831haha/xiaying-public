package com.movieshell.player

import androidx.lifecycle.viewmodel.compose.viewModel
import com.movieshell.ui.theme.MediaProgressFill
import com.movieshell.ui.theme.NeonGlass
import com.movieshell.ui.theme.neonPlayerGlass
import androidx.compose.material.icons.filled.List

import androidx.compose.ui.graphics.Brush

import com.movieshell.ui.theme.V5

import android.app.Activity
import com.movieshell.ui.components.AppToast
import android.content.pm.ActivityInfo
import android.content.res.Configuration
import android.os.Build
import android.os.SystemClock
import com.movieshell.data.source.EmbyApi
import com.movieshell.data.source.PyLocalProxyServer
import com.movieshell.data.source_mgr.ClashProxy
import com.movieshell.data.source_mgr.DrpySourceManager
import com.movieshell.data.source_mgr.SiteRepository
import com.movieshell.data.source_mgr.SubSiteStore
import com.movieshell.data.store.FollowItem
import com.movieshell.data.store.FollowStore
import com.movieshell.core.log.LogBus
import com.movieshell.data.source_mgr.PhpSourceManager
import com.movieshell.data.source_mgr.WebParseSourceManager
import com.movieshell.domain.model.PlayerEngine
import com.movieshell.domain.model.Site
import com.movieshell.domain.model.Vod
import com.movieshell.data.store.PlayerSettings
import com.movieshell.data.store.ChannelPref
import com.movieshell.data.store.LiveStore
import com.movieshell.data.store.SourceHealthStore
import com.movieshell.data.source_mgr.PySourceManager
import com.movieshell.data.source_mgr.ServicePluginManager
import com.movieshell.ui.search.LOCAL_DRPY_PREFIX
import com.movieshell.ui.search.LOCAL_PY_PREFIX
import com.movieshell.ui.search.buildSearchConfigJson
import com.movieshell.ui.components.AppButton
import com.movieshell.ui.components.AppButtonVariant
import com.movieshell.ui.components.AppSwitch
import com.movieshell.ui.components.V5Chip
import com.movieshell.ui.components.TechDialog
import com.movieshell.ui.components.TechTextField
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitTouchSlopOrCancellation
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.FullscreenExit
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.PlaylistAdd
import androidx.compose.material.icons.filled.PlaylistAddCheck
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PictureInPictureAlt
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.ScreenRotation
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.TextButton
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import java.util.Locale
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.style.TextOverflow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.takeWhile
import kotlinx.coroutines.withTimeoutOrNull
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.app.PictureInPictureModeChangedInfo
import androidx.core.util.Consumer
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import kotlin.math.abs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout

private val SPEEDS = PlayerGestureMath.SPEED_CHOICES

// v0.65：循环模式（对标目标界面"顺序播放"按钮）
// v1.2.14 B片（8）：加“播完停止”——播完停住，不切下一集、不循环
private val PLAY_MODES = listOf("顺序播放", "单集循环", "列表循环", "播完停止")

// v0.125.0：下标即持久化档位（PlayerSettings.resizeMode），顺序与菜单文案一致——
// 0=适应 FIT / 1=裁剪 ZOOM / 2=拉伸 FILL；libmpv 的 setAspectMode 同下标同语义
private val RESIZE_MODES = listOf(
    AspectRatioFrameLayout.RESIZE_MODE_FIT to "适应",
    AspectRatioFrameLayout.RESIZE_MODE_ZOOM to "裁剪",
    AspectRatioFrameLayout.RESIZE_MODE_FILL to "拉伸",
)

/** 断点续播阈值：上次进度超过 10 秒才续播 */
private const val RESUME_THRESHOLD_MS = 10_000L

/** 手势：水平滑动每走这么多像素触发一次 ±10 秒快进/快退 */
private const val SEEK_STEP_PX = 60f

/** 手势：垂直滑动每走这么多像素触发一次亮度/音量调节 */
private const val ADJUST_STEP_PX = 50f

/** v0.21.0：手势——按住超过此时长且未滑动视为长按，进 3x 快放 */
private const val LONG_PRESS_MS = 400L

/**
 * 全屏播放器界面。
 *
 * @param url 初始播放地址（详情页已解析好的直链）
 * @param title 标题栏显示的标题
 * @param vodId 剧 ID（按剧取片头片尾/字幕）
 * @param isLive v0.24.0：直播模式——隐藏线路/选集/按剧跳过等点播控件，标题旁加“直播”角标
 * @param onBack 返回回调
 *
 * v0.19.0：线路/选集走 PlaySession（详情页进入前写入），播放器内可切线路；
 * 播放失败自动按线路顺序重试；支持外挂字幕与画中画。
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class, ExperimentalLayoutApi::class) // v0.84.0：Slider 自定义 track 用到实验性 SliderState API；v0.255.0：标题跑马灯 basicMarquee；v0.293.0 修复：Q3 搬移误删了本注解，齿轮弹窗 FlowRow 需 ExperimentalLayoutApi
@Composable
fun PlayerScreen(
    url: String,
    title: String,
    vodId: String? = null,
    // Q3：本播放会话所属详情站的 key（订阅/CMS 站，已按 DetailSiteRoute 解析过）；
    // 本地规则站或非点播入口为 null/空。替代原全局 DetailSiteHolder。
    siteKey: String? = null,
    isLive: Boolean = false,
    // v1.2.14：Emby 自签证书播放（路由 ignoreCert 参数透传；其他入口默认关）。
    ignoreCert: Boolean = false,
    // v1.4.8 A2：直播频道 id（LiveChannel.id，即 sourceKey|url；嵌入页由
    // LiveScreen 传 selected.id，全屏页由路由 ch 参数传）。点播、历史页播
    // 直播、无 id 的旧入口为 null，内核/比例走全局偏好，与今天一致。
    channelId: String? = null,
    onBack: () -> Unit,
    // v1.1.31：libmpv 未安装时跳插件市场（市场页签）装插件；默认空实现
    onOpenPluginCenter: () -> Unit = {},
    // v0.65：嵌入模式——详情页顶部 16:9 直接播；onFullscreen 是嵌入时点全屏的回调
    // （详情页原地放大、直播页跳独立播放页，各入口自己定）
    embedded: Boolean = false,
    onFullscreen: () -> Unit = {},
    // v0.294.45：详情页原地全屏——同一个 PlayerScreen 只换容器（16:9 ↔ 满屏），
    // 不跳独立播放页、不重建画面、不走接力计时。isFullscreen 由详情页持有，
    // onExitFullscreen 只收回容器；直播页等其他嵌入入口不传这两个参数，行为不变。
    isFullscreen: Boolean = false,
    onExitFullscreen: () -> Unit = {},
    // v0.65：集数变化回调（嵌入时详情页高亮跟随）
    onEpisodeChange: (lineIndex: Int, episodeIndex: Int) -> Unit = { _, _ -> },
    // v0.259.0：简介弹窗字段（详情页嵌入时传真实值；独立全屏页传空，
    // 空行在弹窗里隐藏，只留片名与影片 ID，不编造备注/年份/简介）
    // v0.260.0：补 infoName 参数——v0.259.0 只加了其余三字段，漏了片名参数，
    // 导致 PlayerScreen 内 infoName 与详情页调用处双双编译失败。
    infoName: String = "",
    infoRemarks: String = "",
    infoYear: String = "",
    infoDesc: String = "",
    // v0.158.0：直播最终失败回调（同内核重拉 2 次 + 换内核之后才到这里，
    // 直播页用它自动切同名源；null 时走原错误对话框，不改点播行为）
    onLiveError: (() -> Unit)? = null,
    // v1.4.9：直播首次真正播出回调（isPlaying 首次为真时调一次；直播页用它
    // 清掉该源的本会话失败标记；点播不传）
    onLiveFirstPlayed: (() -> Unit)? = null,
    // v1.1.31：播放失败自动换源——全部线路耗尽时搜其他源同名剧，跳详情页同集播；
    // null=不自动换源（直播不传，走原 onLiveError）
    onAutoSwitchSource: ((vodId: String, siteKey: String, episodeIndex: Int) -> Unit)? = null,
    // v0.160.0：直播频道自带的请求头（插件 lives 里 ua 字段，有才传；没有不编 UA/Referer）
    liveHeaders: Map<String, String> = emptyMap(),
    // v1.1.19：画面容器底色——详情页嵌入时传当前剧的种子色（与整页背景同一个
    // animateColorAsState，换剧时一起 0.4 秒交叉淡化）；不传时保持黑色。
    // 有画面时视频盖住它，只在黑边（非 16:9 片源的上下黑条）与首帧未出时可见。
    backgroundSeed: Color? = null,
    // Q3：覆盖层状态改由 PlayerUiViewModel 持有（默认按当前目的地作用域取实例，独立页与详情嵌入页均不改调用处）。
    uiVm: PlayerUiViewModel = viewModel(),
) {
    val context = LocalContext.current
    // v0.186.0：本播放会话的源 key（字幕与片头片尾新 key 用）。
    // 口径与详情页追剧用的 sourceKey 完全一致：订阅站取站点 key，否则取当前激活的
    // drpy、PY、PHP 规则名；全空时为 null（新 key 里按空源处理，不编显示名冒充）。
    // 只在进入播放页时快照一次：源在一次播放会话里不会变，快照保证同一会话内
    // 读与写永远走同一个 key；集数不快照，每次调用点现取 PlaySession.episodeIndex，
    // 切集后读写的就是新集的 key。
    val playSourceKey = remember {
        siteKey?.takeIf { it.isNotBlank() }
            ?: DrpySourceManager.activeRuleName()?.takeIf { it.isNotBlank() }
            ?: PySourceManager.activeRuleName()?.takeIf { it.isNotBlank() }
            ?: PhpSourceManager.activeRuleName()?.takeIf { it.isNotBlank() }
            ?: WebParseSourceManager.activeSite()?.fileName?.takeIf { it.isNotBlank() }
    }
    // v0.189.0：与 playSourceKey 同一次快照的源类型（sub/drpy/py/php），
    // 口径与详情页追剧的 followSourceType 一致；无源时为 ""，不冒充 sub。
    // 只在进入播放页时快照一次，退出保存进度时传快照，不现取已换过的激活规则。
    val playSourceType = remember {
        when {
            !siteKey.isNullOrBlank() -> "sub"
            DrpySourceManager.hasActiveRule() -> "drpy"
            PySourceManager.hasActiveRule() -> "py"
            PhpSourceManager.activeRuleName() != null -> "php"
            WebParseSourceManager.hasActiveSite() -> "webparse"
            else -> ""
        }
    }
    // v1.3.26：本会话走代理用的源 key（与开关的 key 同口径）与是否走代理。
    // JS/CMS/PY 三类：PY v1.3.30 起支持（开关拨动后 Python 侧请求与播放直链
    // 都走代理）；PHP/网页源仍不支持（PHP 走原生 php、网页源走 WebView，
    // 都不经过 OkHttp 选择器）。
    // CMS 站点 key 要先经 SubSiteStore.findSite 还原出订阅 URL 再拼 key。
    val playProxyKey = remember {
        when (playSourceType) {
            "drpy" -> playSourceKey?.let { ClashProxy.jsKey(it) }
            "py" -> playSourceKey?.let { ClashProxy.pyKey(it) }
            "sub" -> runCatching {
                playSourceKey?.let { SubSiteStore.findSite(context, it)?.first }
                    ?.let { ClashProxy.cmsKey(it) }
            }.getOrNull()
            else -> null
        }
    }
    val playUseProxy = remember { playProxyKey?.let { ClashProxy.isSourceProxied(it) } ?: false }
    // v1.4.33：跨源续播搜的目标剧名——详情页内嵌播放器传的 title 带“ 第X集”后缀，
    // 精确片名搜不到；infoName 是详情页传的真片名，优先用，没有时再剥 title 的后缀。
    val resumeShowName = remember(infoName, title) {
        infoName.ifBlank { CrossSourceResume.stripEpisodeSuffix(title) }.trim()
    }
    val scope = rememberCoroutineScope()
    var playerView by remember { mutableStateOf<PlayerView?>(null) }
    // v0.109.0 A2：双引擎画面 View 引用（keepScreenOn 用，Media3/libmpv 统一）
    var videoView by remember { mutableStateOf<View?>(null) }
    // v0.74.0：倍速记忆——从持久化恢复上次的倍速
    // v1.1.19：倍速改走 PlayerSettings.speedFlow 共享流——详情页胶囊与播放器
    // 内倍速菜单/齿轮页共用同一个速度源，任一处改速，另一处立即跟上；
    // speedIndex 由流派生（只读），改速统一走 applySpeed。
    val currentSpeed by PlayerSettings.speedFlow(context).collectAsState()
    val speedIndex = SPEEDS.indexOf(currentSpeed).coerceAtLeast(0)

    /** v1.1.19：改速唯一入口——生效 + 持久化 + 推流，三处同步。 */
    fun applySpeed(v: Float) {
        EngineHost.setPlaybackSpeed(v)
        PlayerSettings.setSpeed(context, v)
    }
    var playModeIndex by remember { mutableIntStateOf(0) } // v0.65：循环模式，默认顺序播放
    // v0.125.0：全屏画面比例偏好（持久化恢复；v0.255.0 起默认适应，见 PlayerSettings）
    // v1.5.6：有本片记忆先用它，没有跟全局（直播走本台偏好，LaunchedEffect(channelId) 里覆盖）。
    var resizeIndex by remember {
        mutableIntStateOf(
            PlayerSettings.getResizeModeFor(context, playSourceKey, vodId)
                ?: PlayerSettings.getResizeMode(context)
        )
    }
    // v1.5.6：本片比例记忆（null = 没记，跟全局；仅点播有意义）。齿轮页“本片”行与恢复按钮读它。
    var videoResizeMode by remember {
        mutableStateOf(PlayerSettings.getResizeModeFor(context, playSourceKey, vodId))
    }
    // v1.5.5：裁剪档对齐偏好（0=贴底 默认 / 1=居中，持久化恢复；见 PlayerSettings）
    var cropAlignIndex by remember { mutableIntStateOf(PlayerSettings.getCropAlign(context)) }
    // v1.5.5：全屏容器尺寸（贴底裁剪算容器比例用；外层 Box 的 onSizeChanged 推进）。
    var containerSize by remember { mutableStateOf(IntSize.Zero) }
    // v1.4.8 A2：本台偏好（直播且有 channelId 时才有；null = 无偏好，跟随全局）。
    // 进页/切台时从 LiveStore 读一次；播放器内改写后这里同步更新，齿轮页
    // “本台偏好”行与内核 chips 的选中态都读它，不直接读盘。
    var channelPref by remember { mutableStateOf<ChannelPref?>(null) }
    // v1.5.4 fix：挂载时消费一次弹幕设置 flag——弹窗开着时播放器被卸载，
    // flag 不会清零，下次挂载会自己弹出来；只在进入组合时跑一次，重组不跑。
    LaunchedEffect(Unit) {
        uiVm.showDanmakuSettings = false
    }
    // v1.4.8 A2：进页/切台时偏好跟台走——有本台比例记它，没有跟全局。
    // 同一 PlayerScreen 实例切台（嵌入页）时 channelId 变了，这里重读，
    // 不用等重建；手动改比例只写盘+改 resizeIndex，不触发本效应重跑。
    LaunchedEffect(channelId) {
        channelPref = channelId?.let { LiveStore.getChannelPref(context, it) }
        resizeIndex = channelPref?.scale ?: PlayerSettings.getResizeMode(context)
    }

    /** v1.4.8 A2：改画面比例唯一入口——直播且有 channelId 时写本台偏好，否则写全局；写哪都 Toast 说清，不许静默改全局。
     * v1.5.6：点播按片记——选得跟全局一样时清掉本片记忆（以后跟全局走），否则记本片；
     * 全局仍跟随本次选择（旧行为：新片没记忆时跟全局），不冻结默认档。 */
    fun applyResizeMode(i: Int) {
        resizeIndex = i
        if (isLive && channelId != null) {
            LiveStore.setChannelPref(context, channelId, engine = null, scale = i)
            channelPref = LiveStore.getChannelPref(context, channelId)
            AppToast.show(context, "画面比例已记为本台：${RESIZE_MODES[i].second}", long = false)
        } else if (!isLive && vodId != null) {
            val global = PlayerSettings.getResizeMode(context)
            PlayerSettings.setResizeMode(context, i)
            if (i == global) {
                PlayerSettings.clearResizeModeFor(context, playSourceKey, vodId)
                videoResizeMode = null
                AppToast.show(context, "画面比例已恢复全局：${RESIZE_MODES[i].second}", long = false)
            } else {
                PlayerSettings.setResizeModeFor(context, playSourceKey, vodId, i)
                videoResizeMode = i
                AppToast.show(context, "画面比例已记为本片：${RESIZE_MODES[i].second}", long = false)
            }
        } else {
            PlayerSettings.setResizeMode(context, i)
            AppToast.show(context, "画面比例已记为全局：${RESIZE_MODES[i].second}", long = false)
        }
    }

    /** v1.5.5：改裁剪对齐唯一入口——只写全局偏好（不对齐做本台偏好），写盘+改 state。 */
    fun applyCropAlign(i: Int) {
        cropAlignIndex = i.coerceIn(0, 1)
        PlayerSettings.setCropAlign(context, cropAlignIndex)
    }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    // v1.4.8 A7：短剧模式状态——进页默认关，不持久化；快照只在模式开着
    // 时有值，退模式时凭它恢复方向。竖屏精简条与底部 40% 切集手势是
    // 现有分支（竖屏即精简条、竖屏全屏即切集区），锁竖屏后自动生效，
    // 不另起一套控制器。
    var dramaState by remember { mutableStateOf(ShortDramaState()) }
    val shortDramaMode = dramaState.isOn
    // v0.124.0：本播放器是否已把窗口切进沉浸式全出血（恢复时凭它守卫，没动过不恢复）
    var immersiveApplied by remember { mutableStateOf(false) }
    // v1.4.6 A1.1：首屏诊断待记解析耗时——切集处解析完成时写入，新会话建立时消费；
    // 详情页带已解析地址进入时不写，解析段记未到该段；预解析命中记 0ms + 备注。
    var pendingResolveMs by remember { mutableStateOf<Long?>(null) }
    var pendingPrefetchHit by remember { mutableStateOf(false) }
    // v1.4.6 A1.1：首屏诊断浮层快照（开关关时恒为 null）。
    val diagSnapshot by PlaybackDiagnostic.snapshotFlow.collectAsState()
    // v0.19.0
    var playUrl by remember { mutableStateOf(url) } // 实际播放地址（切线路/重试时更新）
    val triedLines = remember { mutableSetOf<Int>() } // 已试过的线路下标（声明前置：LaunchedEffect(url) 里引用）
    // v0.109.0 A10：切集代际 guard 的持有量（声明前置：switchEpisode 里引用）
    var resolveGen by remember { mutableIntStateOf(0) }
    var resolveJob by remember { mutableStateOf<Job?>(null) }
    // v1.2.14 B片（2）：下一集预解析结果（声明前置：switchEpisode 里命中即用，
    // 预解析 effect 里写入；切集/换源/退出时由 effect 取消或缓存失效兜底）
    var prefetched by remember { mutableStateOf<EpisodePrefetch.PrefetchedEpisode?>(null) }
    // v0.65：嵌入模式下外部换地址（如详情页点选集）→ 跟随切过去，走已有 LaunchedEffect(playUrl) 起播
    LaunchedEffect(url) {
        if (url.isNotBlank() && url != playUrl) {
            triedLines.clear()
            playUrl = url
        }
    }
    var sessionSubtitle by remember { mutableStateOf<String?>(null) } // 本次字幕覆盖（未设置则按剧记忆）
    // v0.54：弹幕（只看不发；用户明确发送功能永远不做）
    val danmakuEnabled by com.movieshell.player.danmaku.DanmakuSettings.enabled.collectAsState()
    var danmakuList by remember { mutableStateOf(emptyList<com.movieshell.player.danmaku.Danmaku>()) }
    // v0.27.7：自绘控制层显隐（Media3 原生控制器已关闭，双引擎统一）；播放状态从引擎取
    // v1.3.21 L10: 初始值 false——之前是 true，进页前 500ms 中央播放键
    // 短暂不显示、控制条可能提前自动隐藏；首轮 500ms 轮询即纠正。
    var isPlaying by remember { mutableStateOf(false) }
    // v0.40.0：锁屏模式（锁定后只留解锁按钮，防误触）+ 右上角齿轮
    // v0.259.0：追剧开关状态直接读 FollowStore 流，播放器与详情页天然同步；
    // 源 key 为空时不建“|vodId”这种不可靠条目，开关直接隐藏。
    val followList by FollowStore.list.collectAsState()
    val followPlayerKey = playSourceKey?.takeIf { it.isNotBlank() }
    val playerFollowing = followPlayerKey != null && vodId != null &&
        followList.any { it.id == FollowStore.idOf(followPlayerKey, vodId) }
    var autoSwitching by remember { mutableStateOf(false) } // playUrl 变化来自自动重试
    // v0.21.0：同地址已试过的内核（防 Media3↔libmpv 乒乓）
    val triedEngines = remember { mutableSetOf<PlayerEngine>() }
    // v1.1.31：自动换源每集只试一次（换地址时由 LaunchedEffect(playUrl) 复位）
    var autoSourceTried by remember { mutableStateOf(false) }
    // v1.4.33 S3：跨源续播会话内复用的站源仓库（见 tryAutoSwitchSource）。
    var crossSourceRepo by remember { mutableStateOf<SiteRepository?>(null) }
    // v0.123.0：同一内核重拉流重试计数（补充B：IO 错误先同内核自愈，≤2 次）
    val sameEngineRetries = remember { mutableIntStateOf(0) }
    // v1.0.8：同一地址是否已试过“清 Referer 重试”（只试一次，换地址重置）
    var triedNoReferer by remember { mutableStateOf(false) }
    var lastHeaders by remember { mutableStateOf<Map<String, String>>(emptyMap()) }
    // v1.3.21 H5+H6：失败重试代次——延迟重试（同内核重拉/清 Referer/换内核）
    // 发出后若用户已切集、切线路或进了后台，旧重试过期丢弃，不再把已停的
    // 播放拉起来、也不再烧掉新地址的重试次数。
    var failureGen by remember { mutableIntStateOf(0) }
    // v1.3.21 M1：换线路在途标志——快速连点/失败并发时二次调用直接返回，
    // 旧的换线路结果不得覆盖新的选择。
    var lineSwitching by remember { mutableStateOf(false) }
    // v0.96.1：横屏不断流——翻转前快照播放状态，方向变化后若停播则无缝恢复（双引擎通用）
    var rotateWasPlaying by remember { mutableStateOf(false) }
    var rotatePosMs by remember { mutableLongStateOf(0L) }
    // v1.4.7 P0：本页 effect 创建/接管的诊断会话 id——finally 与 onDispose
    // 凭它认领会话，旧 effect 收尾误杀不了新会话；NO_SESSION_ID 表示
    // 尚未建过会话（开关关闭时 beginSession 即返回它）。
    var diagSessionId by remember { mutableLongStateOf(PlaybackDiagnostic.NO_SESSION_ID) }
    var lastSensorLandscape by remember { mutableStateOf<Boolean?>(null) }
    var lastCfgOrientation by remember { mutableStateOf<Int?>(null) }

    /** v0.96.1：横屏/竖屏切换前快照（供方向变化后恢复用）。 */
    fun snapshotForRotation() {
        rotateWasPlaying = EngineHost.isPlayingNow()
        rotatePosMs = EngineHost.currentPosition()
    }

    /**
     * v1.4.8 A7：进短剧模式——按定稿顺序：①全屏 ②锁竖屏 ③置模式开，
     * 顺序不能反（锁方向时容器须已是全屏尺寸）。
     * ① 全屏：详情页嵌入用原地全屏（onFullscreen，同一实例只换容器）；
     * 独立页已是全屏容器时跳过这步；直播不进模式，不走这条路。
     * ② 锁竖屏：复用 toggleOrientation 的锁方向件（manualLocked 置位，
     * 重力感应不再抢回）。不用 toggleOrientation() 本身——它是切换，
     * 已是竖屏时调它会锁横屏；这里要的是无条件锁竖屏。
     * ③ 置模式开：竖屏锁定后，竖屏精简条与底部 40% 切集手势按现有
     * 分支自动生效。进模式前先快照方向，退模式时按快照恢复。
     */
    fun enterShortDramaMode() {
        if (isLive || dramaState.isOn) return
        val activity = context as? Activity ?: return
        val snapshot = DramaOrientationSnapshot(
            requestedOrientation = activity.requestedOrientation,
            manualLocked = OrientationSensor.manualLocked,
        )
        snapshotForRotation()
        if (embedded && !isFullscreen) onFullscreen()
        OrientationSensor.manualLocked = true
        activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
        dramaState = dramaState.enter(snapshot)
        LogBus.i("Player", "短剧模式：已开启")
    }

    /**
     * v1.4.8 A7：退短剧模式——关模式 → 恢复方向快照 → 按来源回目标。
     * 详情页嵌入进入：onExitFullscreen() 回嵌入（同一实例只换容器）；
     * 独立播放页进入：留在独立页，不调 onBack、不调 onExitFullscreen
     * （独立页的 onExitFullscreen 默认空实现，调了也没用）。
     */
    fun exitShortDramaMode() {
        if (!dramaState.isOn) return
        val (next, snapshot) = dramaState.exit()
        dramaState = next
        val activity = context as? Activity
        if (activity != null && snapshot != null) {
            activity.requestedOrientation = snapshot.requestedOrientation
            OrientationSensor.manualLocked = snapshot.manualLocked
        }
        if (embedded) onExitFullscreen()
        LogBus.i("Player", "短剧模式：已关闭")
    }
    val snackbarHostState = remember { SnackbarHostState() }
    // v0.20.0：双引擎——Media3（默认）/ libmpv，记忆选择
    // v0.21.0：engineOverride 为自动换内核的临时覆盖（静默，不持久化），优先于用户设置
    // v1.4.8 A2：有效引擎 = 临时覆盖 > 本台偏好 > 全局偏好（与 EngineHost.play 的
    // 决策同序；channelPref 为空时退回全局，点播/无 id 入口与今天一致）。
    val engineSetting by PlayerSettings.engine.collectAsState()
    val engineOverride by EngineHost.engineOverride.collectAsState()
    val engine = engineOverride ?: channelPref?.engine ?: engineSetting
    // v1.3.25 合并 7：音轨——当前流的音频轨道（双引擎都推到这里）。
    // 手动选过音轨的地址 / 已自动按偏好选过的地址（切集后比对失效，旧选择不串到新集）。
    val audioTracks by EngineHost.audioTracks.collectAsState()
    val preferredAudioLang by PlayerSettings.audioLanguage.collectAsState()
    // v1.3.25 合并 5：Anime4K 档位（齿轮页屏显组快速切换用）。
    val anime4kKey by PlayerSettings.anime4kMode.collectAsState()
    var manualAudioTrackUrl by remember { mutableStateOf<String?>(null) }
    var audioAutoPickUrl by remember { mutableStateOf<String?>(null) }
    // v0.21.0：定时关闭状态
    val sleepRemaining by VideoSleepTimer.remainingMs.collectAsState()
    val sleepArmed by VideoSleepTimer.afterEpisodeArmed.collectAsState()

    // v0.294.45：原地全屏时返回键先收回容器，不退出详情页；其他情况走原来的 onBack。
    // v1.4.8 A7：模式开时返回键＝关模式；模式关后返回键＝现有行为。
    BackHandler(onBack = {
        if (shortDramaMode) exitShortDramaMode()
        else if (embedded && isFullscreen) onExitFullscreen()
        else onBack()
    })

    // v1.4.9：短剧模式全屏不变量——模式开着时全屏不能丢：顶栏返回箭头、底栏
    // 退出全屏等路只收容器不关模式，守卫发现 embedded 且未全屏就补调
    // onFullscreen()。退出模式先关模式再调 onExitFullscreen，守卫条件已
    // 不满足，不打架。onFullscreen 经 rememberUpdatedState 取最新值，不进 key。
    val currentOnFullscreen by rememberUpdatedState(onFullscreen)
    LaunchedEffect(shortDramaMode, embedded, isFullscreen) {
        if (shortDramaMode && embedded && !isFullscreen) currentOnFullscreen()
    }

    // DisposableEffect 的 onDispose 闭包捕获的是首次组合的值，
    // 用 rememberUpdatedState 保证退出时存的是最新的 url/title。
    val currentPlayUrl by rememberUpdatedState(playUrl)
    val currentTitle by rememberUpdatedState(title)

    /**
     * v0.124.0：全屏真全出血的窗口层所有权（黑边第二轮真凶定位）——v0.123.0 只把
     * resizeMode 换成 ZOOM，但容器没占满物理屏：①窗口从没设 edge-to-edge/cutout
     * 模式，横屏时窗口被挖孔与系统栏 insets 挤出黑带；②嵌入直播横屏从不
     * 隐藏系统栏；③LiveScreen 的 Scaffold inner padding 又在容器外圈套了 insets
     * （该处在 LiveScreen 改）。这里统一：进入全屏（独立页恒全屏 / 嵌入横屏）时
     * decor 不避让系统栏 + cutout SHORT_EDGES + 隐藏系统栏，一次设齐；退出恢复。
     * 由 fullscreenNow 的 LaunchedEffect 驱动，本函数只管"设"，恢复走 restorePlayerWindow。
     */
    fun applyImmersiveFullscreen() {
        val window = (context as? Activity)?.window ?: return
        WindowCompat.setDecorFitsSystemWindows(window, false)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            window.attributes = window.attributes.apply {
                layoutInDisplayCutoutMode =
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
        }
        WindowInsetsControllerCompat(window, window.decorView).apply {
            hide(WindowInsetsCompat.Type.systemBars())
            systemBarsBehavior =
                WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        }
        immersiveApplied = true
    }

    /** v0.124.0：恢复窗口默认状态；没进过沉浸式（immersiveApplied=false）时是 no-op。 */
    fun restorePlayerWindow() {
        // B4：手势调过的亮度不跟沉浸式守卫走——只要调过窗口，退出/切出全屏
        // 就先复位到系统亮度（-1f），否则整个 App 一直停在调过的亮度。
        (context as? Activity)?.window?.let {
            it.attributes = it.attributes.apply {
                screenBrightness = -1f
            }
        }
        if (!immersiveApplied) return
        immersiveApplied = false
        val window = (context as? Activity)?.window ?: return
        WindowInsetsControllerCompat(window, window.decorView)
            .show(WindowInsetsCompat.Type.systemBars())
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            window.attributes = window.attributes.apply {
                layoutInDisplayCutoutMode =
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_DEFAULT
            }
        }
        WindowCompat.setDecorFitsSystemWindows(window, true)
    }

    // 退出时保存进度、清理播放会话（沉浸式窗口驱动见 fullscreenNow 的 LaunchedEffect；
    // 离页时 restorePlayerWindow 有守卫——嵌入竖屏从没动过窗口，不会重现 v0.84.0
    // 「切 tab 把手机底部导航栏弹出来」的问题）
    // v0.217.0（F16）：嵌入模式的退出不做会话／引擎清理——跳全屏时独立播放页
    // 正是同一会话的延续，清掉会导致切集／换线路失效、甚至新页黑屏；
    // 真离开详情页的停播由详情页自己的 dispose 负责。
    // v0.294.45：详情全屏已改为原地放大，不再跳独立页，上面这条只适用于
    // 嵌入播放器本身被详情页一起 dispose 的情况；独立播放页退出即真离开，
    // 立刻停播、清会话，不再用 400ms 延迟猜详情页有没有接手——猜错就是
    // 「退出了还在响」或「小窗刚接上又被停掉」。
    DisposableEffect(Unit) {
        PlaySession.playerVisible = true
        onDispose {
            if (!embedded) MagnetRemote.releaseAsync(context)
            restorePlayerWindow()
            savePlayerProgress(
                context, currentTitle, currentPlayUrl, isLive,
                vodId, PlaySession.episodeIndex,
                playSourceType, playSourceKey.orEmpty(),
            )
            // 1.5.7 异常恢复：正常离开播放器，清掉脏标记。
            PlaybackSessionStore.clearDirty(context)
            // v0.63.0：看完自动删——本地下载文件播到 95% 以上且开关开着，删文件+清任务
            maybeAutoDeleteWatched(context, currentPlayUrl, isLive)
            // v1.3.15：退出播放页清掉本集 libmpv 失败记录——下次再进同一集重新试，
            // 免得一次失败把这集的 libmpv 永久钉死。
            EngineHost.clearLibmpvFailed()
            // v1.3.21 L7: 定时关闭到期回调持有播放页 context，退出不清会空跑
            // （误停后进的另一播放、用已销毁 Activity 弹 Toast）。
            VideoSleepTimer.cancel()
            if (!embedded) {
                // v0.294.51：直播全屏回小窗时跳过停播——直播页已置
                // returnToEmbedded，下面就是等着接续的嵌入播放器，停掉
                // 就是 294.50 用户报的“回小窗暂停、播放键没反应”；
                // 标记消费一次后清掉，其他入口退出照旧停播。
                if (PlaySession.returnToEmbedded) {
                    PlaySession.returnToEmbedded = false
                } else {
                    // v0.294.45：真离开，立刻停，不等、不猜。
                    PlaySession.playerVisible = false
                    PlaySession.clear()
                    // v0.78.1：退出播放页必须停播放器，否则退到后台还在响
                    EngineHost.stop()
                    // v1.4.7：真离开才收尾诊断会话——effect 的 finally 可能
                    // 先于 stop 跑（那时播放器还在服务地址、会跳过收尾），
                    // 这里补上，免得会话靠 30 秒超时收尾、汇总错标成超时。
                    // 回小窗（returnToEmbedded）那支不走这里，会话延续。
                    // v1.4.7 P0：凭本页 effect 记下的会话 id 收尾（id 不符
                    // 是 no-op）。NO_SESSION_ID 表示本页从未拥有过会话——
                    // 进页时开关关着，beginSession 没建会话——此时什么都
                    // 不做：若开关后来打开、play() 建了隐式会话，它由 30 秒
                    // 超时终结 Attempt 并打汇总行，会话本身由下一次
                    // beginSession 收尾（Attempt 已终结，不重复打行）；
                    // 无条件走无参版会误杀别的页面后来建的会话，宁可不收。
                    if (diagSessionId != PlaybackDiagnostic.NO_SESSION_ID) {
                        PlaybackDiagnostic.endSession(diagSessionId)
                    }
                }
            }
            // v0.27.7：退出播放器恢复系统默认方向 + 停重力感应（仅全屏页；嵌入不碰）
            if (!embedded) {
                OrientationSensor.stop()
                (context as? Activity)?.let {
                    if (it.requestedOrientation != ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED) {
                        it.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
                    }
                }
            }
        }
    }

    // v0.19.0：画中画模式监听，小窗时隐藏自绘 UI（只留播放画面）
    // 签名以编译器为准：Consumer<PictureInPictureModeChangedInfo>
    DisposableEffect(Unit) {
        val activity = context as? ComponentActivity
        if (activity == null) return@DisposableEffect onDispose {}
        uiVm.pipMode = activity.isInPictureInPictureMode
        val listener = Consumer<PictureInPictureModeChangedInfo> { info ->
            uiVm.pipMode = info.isInPictureInPictureMode
        }
        activity.addOnPictureInPictureModeChangedListener(listener)
        onDispose { activity.removeOnPictureInPictureModeChangedListener(listener) }
    }

    // v1.3.17：切后台自动暂停——按 Home/手势退出 App 时播放页不 dispose，
    // 之前没有任何生命周期处理，mpv 在后台继续播（分片列表还会自推进），
    // 正是「退出了还在响」。画中画不触发 onStop，另加 isInPictureInPictureMode
    // 双保险；回到前台清掉后台标记，失败重试的延迟任务才允许再起播。
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_STOP -> {
                    val activity = context as? Activity
                    if (activity?.isInPictureInPictureMode != true) {
                        // v1.3.21 H11: 系统旋转（Activity 重建）同样走 ON_STOP，
                        // sensor/手动切换外的旋转没有任何快照，旋转后恢复直接
                        // 返回；只在配置变更时快照，真后台不污染 rotateWasPlaying。
                        if (activity?.isChangingConfigurations == true) snapshotForRotation()
                        EngineHost.backgrounded = true
                        EngineHost.pauseAll()
                    }
                }
                Lifecycle.Event.ON_START -> EngineHost.backgrounded = false
                else -> {}
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    // v0.27.7：重力感应自动横屏（设置→播放→开关，默认开）。sensor 监听收敛在
    // OrientationSensor 单例里，这里只消费方向变化。
    val gravityRotate by PlayerSettings.gravityRotate.collectAsState()
    val sensorLandscape by OrientationSensor.isLandscape.collectAsState()
    // v0.84.0：嵌入模式（直播页顶部）不启动重力感应——之前在直播页转手机会被强制全 App 横屏
    LaunchedEffect(gravityRotate, embedded) {
        if (embedded) return@LaunchedEffect
        if (gravityRotate) OrientationSensor.start(context) else OrientationSensor.stop()
    }
    LaunchedEffect(sensorLandscape, gravityRotate, embedded) {
        if (embedded || !gravityRotate) return@LaunchedEffect
        // v0.96.1：sensor 首次读数只记录不下发——进页时手机本来就横着属于"现状"而非"翻转"，
        // 之前进页 0.5 秒就"切横屏"锁方向是一次误触发
        val prev = lastSensorLandscape
        lastSensorLandscape = sensorLandscape
        // v0.261.0：手动强制切换后，重力感应不再抢方向（手动锁优先于 sensor 翻转）。
        if (OrientationSensor.manualLocked) return@LaunchedEffect
        if (prev == null || prev == sensorLandscape) return@LaunchedEffect
        // v0.96.1：真翻转才锁方向，锁之前快照播放状态
        snapshotForRotation()
        val activity = context as? Activity ?: return@LaunchedEffect
        activity.requestedOrientation = if (sensorLandscape) {
            LogBus.i("Player", "重力感应：切横屏")
            ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
        } else {
            LogBus.i("Player", "重力感应：切竖屏")
            ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
        }
    }

    // v1.2.14 B片（9）：默认播放方向——进播放器时按设置锁方向（只锁一次，
    // 之后顶栏切屏按钮与重力感应按既有规则接管；嵌入模式不碰方向）。
    // 跟随重力感应时什么都不做，沿用上面的 sensor 逻辑。
    val defaultOrientation by PlayerSettings.defaultOrientation.collectAsState()
    LaunchedEffect(defaultOrientation, embedded) {
        if (embedded) return@LaunchedEffect
        val activity = context as? Activity ?: return@LaunchedEffect
        when (defaultOrientation) {
            PlayerSettings.ORIENTATION_LANDSCAPE -> {
                OrientationSensor.manualLocked = true
                activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
            }
            PlayerSettings.ORIENTATION_PORTRAIT -> {
                OrientationSensor.manualLocked = true
                activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
            }
        }
    }

    /** v0.27.7：手动横竖屏切换（控制条全屏按钮）。 */
    fun toggleOrientation() {
        val activity = context as? Activity ?: return
        // v0.96.1：手动切换也先快照，保证不断流
        // v0.261.0：手动 = 强制，设锁后 sensor 不再抢回去。
        OrientationSensor.manualLocked = true
        snapshotForRotation()
        val landscape =
            context.resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
        activity.requestedOrientation = if (landscape) {
            LogBus.i("Player", "手动：切竖屏")
            ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
        } else {
            LogBus.i("Player", "手动：切横屏")
            ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
        }
    }

    /**
     * v0.96.2：嵌入模式手动横竖屏切换（直播页控制条横屏按钮）。
     * 嵌入模式不启动重力感应（v0.84.0），手动按钮是直播页唯一的旋转控制，
     * 不会和 sensor 打架；切之前先快照，复用 v0.96.1 的不断流恢复逻辑。
     * 方向走 Activity 显式锁定，双引擎统一走 EngineHost。
     */
    fun toggleEmbeddedLandscape() {
        val activity = context as? Activity ?: return
        // v0.96.1：手动切换先快照，保证不断流
        // v0.261.0：手动 = 强制，设锁后 sensor 不再抢回去。
        OrientationSensor.manualLocked = true
        snapshotForRotation()
        val landscape =
            context.resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
        activity.requestedOrientation = if (landscape) {
            LogBus.i("Player", "手动：嵌入切回竖屏")
            ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
        } else {
            LogBus.i("Player", "手动：嵌入切横屏")
            ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
        }
    }

    /**
     * v0.261.0：嵌入点播的横竖屏切换——原来只调 onFullscreen() 跳独立页，
     * 不改方向，手机竖着就还是竖屏，用户反馈“点击还是竖屏”。
     * 先强制锁横屏、设手动锁，再跳页，独立页进页就是横屏。
     */
    /**
     * v0.264.0（GPT 对齐后）：纯全屏——只跳独立页，不改方向、不锁方向。
     * 竖屏点全屏进独立页仍是竖屏，横屏点全屏进独立页仍是横屏；快照只保不断流，
     * 不设 manualLocked，退出独立页时 OrientationSensor.stop() 本就会清锁复位。
     * 旧的 forceLandscapeAndFullscreen()（强制横屏+跳页）已删除：全网已无调用，
     * 留着就是死代码，顶栏/底栏切屏与全屏从此分开。
     */
    fun goFullscreenOnly() {
        snapshotForRotation()
        LogBus.i("Player", "手动：纯全屏跳页，不改方向")
        onFullscreen()
    }

    /**
     * v0.21.0：当前字幕地址（含时间偏移处理）。双引擎统一走 SubtitleKit 单入口：
     * 偏移为 0 直接返回原地址；非 0 则下载移位后返回 file:// 本地地址。
     * 含网络 IO，必须在协程里调用。
     */
    suspend fun currentSubtitleUrl(): String? {
        val raw = (sessionSubtitle
            ?: vodId?.let {
                PlayerSettings.getSubtitleFor(context, playSourceKey, it, PlaySession.episodeIndex)
            }.orEmpty())
            .ifBlank { null }
        return SubtitleKit.prepare(
            context, raw, lastHeaders, PlayerSettings.subtitleStyle.value.offsetMs
        )
    }

    /**
     * v0.96.1：方向变化后若在播状态丢了→无缝恢复（双引擎通用）。
     * v0.121.0：直播走 resume-only 策略——直播没有进度概念，旋转时 Media3 只是
     *   surface 重建短暂缓冲，老逻辑 1.6s 内没恢复就 EngineHost.play 重拉流，
     *   这就是真机"横屏断流"（同一 m3u8 被重播 4 次）的触发点。直播绝不重拉流，
     *   resume 后等 3s；真停了留给用户手动点（点播的无缝重播逻辑不动）。
     */
    fun restoreAfterRotation() {
        if (!rotateWasPlaying || EngineHost.isPlayingNow()) return
        scope.launch {
            // v1.3.21 L8：点播把断点带进 resume——IDLE/ENDED 时 prepare 会丢
            // 位置；直播没有进度概念，不传。
            if (isLive) EngineHost.resume() else EngineHost.resume(rotatePosMs)
            if (isLive) {
                repeat(6) {
                    delay(500)
                    if (EngineHost.isPlayingNow()) {
                        LogBus.i("Player", "横屏后直播 resume 恢复成功")
                        return@launch
                    }
                }
                LogBus.w("Player", "横屏后直播仍未恢复（未重拉流），等待用户手动操作")
                return@launch
            }
            delay(900)
            if (EngineHost.isPlayingNow()) {
                LogBus.i("Player", "横屏后 resume 恢复成功")
                return@launch
            }
            // v0.294.40：内核仍加载着同一地址（只是暂时在缓冲 / 换画面）→ 不重开、不回退进度
            if (EngineHost.isActiveFor(playUrl)) {
                LogBus.i("Player", "横屏后仍是同一播放器，只恢复播放，不重新打开")
                return@launch
            }
            // 真停了（IDLE）→ 按原地址/原进度无缝重播；磁力链路不走 EngineHost，只到 resume 为止
            if (MagnetPlayer.isMagnet(playUrl)) {
                LogBus.w("Player", "横屏后磁力链路未恢复，请手动点播")
                return@launch
            }
            val sub = runCatching { currentSubtitleUrl() }.getOrNull()
            val ok = EngineHost.play(
                context, playUrl, headers = lastHeaders,
                startPositionMs = rotatePosMs, subtitleUrl = sub, live = isLive,
                ignoreCert = ignoreCert, useProxy = playUseProxy,
                // v1.4.8 A2：旋转不换台，透传本页 channelId。
                channelId = channelId,
            )
            if (ok) {
                EngineHost.applySubtitleStyle(PlayerSettings.subtitleStyle.value, playerView)
                LogBus.i("Player", "横屏后无缝重播成功")
            } else {
                LogBus.w("Player", "横屏后恢复播放失败")
            }
        }
    }

    // v0.96.1：系统方向变化后做一次"在播连续性"检查——翻转导致停播则无缝恢复；
    // 首次组合只记录不动作。v0.96.2：嵌入模式也参与（直播页手动横屏按钮要不断流），
    // sensor 本身依然只在独立页跑（上面的 LaunchedEffect 有 embedded 守卫）。
    val cfgOrientation = LocalConfiguration.current.orientation
    // v1.5.5：320dp 窄屏标志——单行控制栏隐藏上一集/下一集（见下面单行栏）；
    // 判定照 LiveScreen.kt 的 isNarrow 现成写法（screenWidthDp 阈值比较）。
    // 320dp 上两颗 36dp 钮 + 间距占约 76dp，进度条只剩约 30dp、拖不动；
    // 360dp 及以上保持原样。
    val isNarrowScreen = LocalConfiguration.current.screenWidthDp <= 320
    LaunchedEffect(cfgOrientation) {
        val prev = lastCfgOrientation
        lastCfgOrientation = cfgOrientation
        if (prev == null || prev == cfgOrientation) return@LaunchedEffect
        LogBus.i("Player", "屏幕方向变化：$prev → $cfgOrientation")
        delay(700)
        restoreAfterRotation()
    }

    // v0.125.0：全屏画面档位——应用值 = 全屏时用用户偏好 resizeIndex（持久化，
    // v0.255.0 起默认适应 FIT：拉伸会把竖屏剧竖屏拉长、横屏拉宽，横屏更吓人；
    // v0.123/124 无条件 ZOOM 裁掉上下约两成被反馈"卡边"，所以裁剪只留给用户
    // 手动选，不做默认），非全屏（竖屏小窗）恒适应 FIT。resizeIndex 只由
    // 「画面比例」菜单修改并落盘，本效应只负责应用，不再覆盖用户选择。
    // v1.4.9：短剧模式是唯一例外——模式开时有效比例恒为裁剪（见
    // effectiveResizeIndex），不写盘，退出即恢复原来的比例。
    // v0.294.45：原地全屏也算全屏——沉浸式窗口和画面档位都按全屏走，
    // 方向、沉浸式、档位仍只有这一处说了算，不再另起一套控制器。
    val fullscreenNow = !embedded || isFullscreen || cfgOrientation == Configuration.ORIENTATION_LANDSCAPE
    // v1.5.5：贴底裁剪的尺寸输入——当前流的真实画面比例。Media3 读
    // PlayerManager.videoSize，libmpv 读 MpvPlayerManager.videoSize
    //（video-params 观察）；尺寸未到时沿用上次缓存的比例，避免换集间隙
    // 反复跳回居中裁剪；两路都长期无尺寸时不启动贴底。
    val media3VideoSize by PlayerManager.videoSize.collectAsState()
    val mpvVideoSize by MpvPlayerManager.videoSize.collectAsState()
    val currentVideoAspect: Float? = when (engine) {
        // v1.5.5 fix1：Media3 画面比例乘 pixelWidthHeightRatio——变形像素
        // 源只算宽高会把比例算错，贴底跟着错。
        PlayerEngine.MEDIA3 -> media3VideoSize
            ?.takeIf { it.width > 0 && it.height > 0 }
            ?.let { it.width.toFloat() * it.pixelWidthHeightRatio / it.height }
        else -> mpvVideoSize
            ?.takeIf { it.first > 0 && it.second > 0 }
            ?.let { it.first.toFloat() / it.second }
    }
    var cachedVideoAspect by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(currentVideoAspect) {
        if (currentVideoAspect != null) cachedVideoAspect = currentVideoAspect
    }
    // v1.5.5 fix1：换媒体即清缓存——旧比例不能沿用到新流，新尺寸未到前
    // 不按旧比例算贴底（否则换集瞬间按错比例撑高贴底，闪一下）。
    LaunchedEffect(playUrl, engine) {
        cachedVideoAspect = 0f
    }
    val videoAspect: Float? = currentVideoAspect
        ?: cachedVideoAspect.takeIf { it > 0f }
    // v1.5.5：两处应用点（本效应与 PlayerView 工厂）共用的有效档位——内层
    // resizeMode 在贴底裁剪时仍保持 ZOOM：外层布局已按视频比例撑高做
    // 裁剪，内层 FIT 会在比例有零头/变形像素时上下留黑边、破坏贴底；
    // ZOOM 则始终填满视图，比例误差只变成多裁一点边，不动底边。
    val appliedResizeIdx = effectiveResizeIndex(shortDramaMode, fullscreenNow, resizeIndex)
    // v1.5.5：贴底裁剪是否生效——只在全屏裁剪档、贴底选项、视频比容器
    // 更“瘦高”（纵向溢出）时生效；短剧模式强制裁剪（竖屏源横向溢出）与
    // 竖屏小窗恒适应都不走这里；尺寸未就绪时先回落居中裁剪，尺寸一到
    // 再切贴底（一次布局跳变，上次比例有缓存不反复跳）。
    // v1.5.5 fix1：竖屏/近方形源（比例 < 1）不贴底——9:16 源在 2.172:1
    // 屏上贴底只露底部约 26%，比原来居中裁剪更差。
    val containerAspect = if (containerSize.height > 0) {
        containerSize.width.toFloat() / containerSize.height
    } else {
        0f
    }
    val useBottomCrop = fullscreenNow && appliedResizeIdx == 1 && !shortDramaMode &&
        cropAlignIndex == PlayerSettings.CROP_ALIGN_BOTTOM &&
        videoAspect != null && containerAspect > 0f && videoAspect < containerAspect &&
        videoAspect >= 1f
    // v0.124.0：全屏状态驱动窗口沉浸式（全出血），与上面的方向/恢复逻辑互不干涉
    LaunchedEffect(fullscreenNow) {
        if (fullscreenNow) applyImmersiveFullscreen() else restorePlayerWindow()
        // v1.0.6：全屏状态发给全局，日志气泡全屏时隐藏（横/竖屏全屏都算）。
        PlayerManager.setPlayerFullscreen(fullscreenNow)
    }
    // v1.0.6：退出播放页时把全屏状态清掉，日志气泡恢复显示。
    DisposableEffect(Unit) {
        onDispose {
            PlayerManager.setPlayerFullscreen(false)
            EngineHost.setBottomCropActive(false)
        }
    }
    LaunchedEffect(fullscreenNow, playerView, engine, resizeIndex, shortDramaMode) {
        if (engine == PlayerEngine.MEDIA3) {
            playerView?.resizeMode = RESIZE_MODES[appliedResizeIdx].first
        } else {
            EngineHost.setAspectMode(appliedResizeIdx)
        }
    }
    // v1.5.5：贴底裁剪状态同步给 EngineHost（字幕样式 choke 点：贴底时
    // 置顶字幕强制落到底部），并把当前样式按生效值重应用一次；退出播放页
    // 时复位，免得残留状态影响下次进页。重应用本身是幂等的（只设字幕
    // 大小/颜色/描边/位置），贴底开关切换时字幕位置立即跟上，不等重播。
    LaunchedEffect(useBottomCrop, playerView, engine) {
        EngineHost.setBottomCropActive(useBottomCrop)
        EngineHost.applySubtitleStyle(PlayerSettings.subtitleStyle.value, playerView)
    }

    // 播放 / 切集：先保存上一集进度，再播新地址（带断点续播）
    // playUrl 为空表示暂无可播放地址，不启动播放器
    // magnet: 地址不直接播，走 MagnetPlayer 探测本机转播服务后再起播；
    // 历史记录一律用原始 url（磁力链接本身）做 key，保证磁力也能断点续播
    var lastUrl by remember { mutableStateOf<String?>(null) }
    // v0.75.0：存 prev 进度时用旧集数（PlaySession.episodeIndex 已先更新到新集）
    var lastEpIdx by remember { mutableIntStateOf(PlaySession.episodeIndex) }
    // 上滑切集覆盖层认领标志（只在手势处理里读写，不进组合订阅）：
    // 控制栏可见时覆盖层先于手势层收到事件，认领后手势层的 slop 随即失败，
    // 若照旧走轻点切换会把控制栏藏掉、覆盖层随之解散导致切集流产。
    var swipeNextOverlayClaimed by remember { mutableStateOf(false) }
    // v0.25.0：起播链路顶层兜底——任何未预期异常转 Toast，绝不崩
    // v0.54：弹幕开关变化时按需加载/清空（不重进播放器也能开关）
    LaunchedEffect(danmakuEnabled) {
        if (danmakuEnabled && title.isNotBlank() && !isLive && danmakuList.isEmpty()) {
            danmakuList = com.movieshell.player.danmaku.DanmakuSource.fetchMerged(title)
        } else if (!danmakuEnabled) {
            danmakuList = emptyList()
        }
    }

    // v0.107.0 P0-4：重试统一入口——magnet: 地址不直接喂 EngineHost（ExoPlayer 必失败），
    // 重走 MagnetPlayer.playIfReady 探测本机转播服务链路。
    // 注意声明位置：LaunchedEffect(playUrl) 的初始失败与错误回调都要调它，
    // 局部函数没有提升，必须放在这两个调用点之前。
    suspend fun playCurrentUrl(startPositionMs: Long): Boolean {
        val sub = runCatching { currentSubtitleUrl() }.getOrNull()
        return if (MagnetPlayer.isMagnet(playUrl)) {
            MagnetPlayer.playIfReady(
                context, magnet = playUrl, title = title,
                startPositionMs = startPositionMs,
            )
        } else {
            EngineHost.play(
                context, playUrl, headers = lastHeaders,
                startPositionMs = startPositionMs, subtitleUrl = sub, live = isLive,
                ignoreCert = ignoreCert, useProxy = playUseProxy,
                // v1.4.8 A2：重试同一地址，透传本页 channelId。
                channelId = channelId,
            )
        }
    }

    /**
     * v1.1.31：播放失败自动换源——当前源全部线路耗尽时，在其他源里搜同名剧（精确片名），
     * 按健康分取最稳的一个，跳它的详情页同集播。找不到/搜不到就落回原报错。
     * 直播、没标题、没回调时不走这条路。
     * v1.4.33：搜目标改干净剧名（resumeShowName）——之前直接拿 title，
     * 详情页内嵌播放器的 title 带“ 第X集”后缀，精确片名永远匹配不上，
     * 自动换源等于没接线；同剧同集连续失败时走 CrossSourceResume 会话，
     * 排除已试过的源往下顺延、上限 3 跳，跳满落回原报错。
     */
    fun tryAutoSwitchSource(fallbackMsg: String) {
        val target = resumeShowName
        val cb = onAutoSwitchSource
        if (cb == null || isLive || target.isBlank() || autoSourceTried) {
            errorMsg = fallbackMsg
            return
        }
        autoSourceTried = true
        // v1.4.33 M2：跳转前快照一集数——begin 与 12 秒后的 cb 都用它，
        // 实时读 PlaySession.episodeIndex 会在用户中途切集时对不上。
        val epIdx = PlaySession.episodeIndex
        val currentKeys = buildSet {
            siteKey?.takeIf { it.isNotBlank() }?.let { add(it) }
            DrpySourceManager.activeRuleName()?.let { add("$LOCAL_DRPY_PREFIX$it") }
            PySourceManager.activeRuleName()?.let { add("$LOCAL_PY_PREFIX$it") }
            PhpSourceManager.activeRuleName()?.let { add("php:$it") }
        }
        // v1.4.33：同一链跳满 3 个源即停，不死循环；当前源一并记进已试集合。
        if (!CrossSourceResume.begin(target, epIdx, currentKeys)) {
            AppToast.show(context, "刚换过多个源，请稍后再试", long = false)
            errorMsg = fallbackMsg
            return
        }
        val excludedKeys = CrossSourceResume.excludedKeys()
        AppToast.show(context, "当前源播不了，正在找其他源…", long = false)
        scope.launch {
            // v1.4.33 S3：会话内复用同一个 SiteRepository——每跳都 new +
            // 全量 loadFromConfig 会重解析整份订阅 JSON；新会话（hopCount==0）
            // 或 repo 为空时才重建加载。注意：每跳都是新详情页，remember
            // 带不过去，跨页不生效，只有同页二次换源才命中复用。
            val repo = crossSourceRepo.takeIf { CrossSourceResume.hopCount() > 0 }
                ?: SiteRepository(
                    drpyEngine = DrpySourceManager.drpyEngineAdapter,
                    pyEngine = PySourceManager.engineAdapter,
                ).also { fresh ->
                    runCatching {
                        withContext(Dispatchers.IO) { fresh.loadFromConfig(buildSearchConfigJson(context)) }
                    }
                    crossSourceRepo = fresh
                }
            var bestSite: Site? = null
            var bestVod: Vod? = null
            var bestScore = -1
            withTimeoutOrNull(12_000) {
                repo.searchAllFlow(target).takeWhile { group ->
                    // v1.4.33：当前源与本轮已跳过的源都不再候选，往下顺延。
                    if (group.site.key in excludedKeys) return@takeWhile true
                    val exact = group.vods.firstOrNull { it.vodName.trim() == target }
                    if (exact != null) {
                        val s = SourceHealthStore.score(group.site.key)
                        if (s > bestScore) {
                            bestScore = s
                            bestSite = group.site
                            bestVod = exact
                        }
                        // 够稳的源一到就停，不等慢源跑完
                        if (s >= 70) return@takeWhile false
                    }
                    true
                }.collect {}
            }
            val site = bestSite
            val vod = bestVod
            if (site != null && vod != null && bestScore >= 30) {
                // v1.4.33 M3：跳之前记进已试集合，并把当前位置带过去——新源播失败
                // 回来续搜时不再回跳它；新页面用 pendingPosMs 兜底续播。
                CrossSourceResume.recordHop(site.key, EngineHost.currentPosition())
                LogBus.i("Player", "播放失败，自动换源：${site.name}（健康分 $bestScore）")
                AppToast.show(context, "已自动换源：${site.name}", long = false)
                cb(vod.vodId, site.key, epIdx)
            } else {
                // v1.1.31：剩下的全是常年失败的源（未试过的源是 50 分，不受这条影响），
                // 换过去大概率再失败——不如直接报原错误，省一次换源等待
                if (site != null) LogBus.i("Player", "自动换源放弃：最好源 ${site.name} 仅 $bestScore 分")
                errorMsg = fallbackMsg
            }
        }
    }

    /**
     * v0.19.0：播放错误 → 按线路顺序自动重试（同集换线路）。
     * v0.25.0：抽成独立函数，自动换内核失败时复用；全部试完仍失败才置 errorMsg。
     * 注意声明位置：同 playCurrentUrl，初始失败链与错误回调都要调它。
     */
    /** v0.294.7（H7）：本集原始地址（规则给的网页地址），可用于网页手动嗅探；不是网页返回 null */
    fun currentEpisodePage(): String? {
        val ep = PlaySession.lines.getOrNull(PlaySession.lineIndex)?.episodes?.getOrNull(PlaySession.episodeIndex)
        val u = ep?.url?.substringAfter('$')?.trim().orEmpty().ifBlank { playUrl }
        if (!(u.startsWith("http://", true) || u.startsWith("https://", true))) return null
        return u
    }

    fun openManualSniff() {
        val page = currentEpisodePage() ?: run {
            AppToast.show(context, "本集没有可嗅探的网页地址", long = false)
            return
        }
        runCatching { EngineHost.pause() }
        com.movieshell.data.source.ParseProgressBus.requestManualSniff(page)
    }

    fun tryNextLine(fallbackMsg: String) {
        // v1.3.21 M1：换线路在途时二次调用直接返回——快速连点/失败并发
        // 时旧的换线路结果不得覆盖新的选择。
        if (lineSwitching) {
            LogBus.i("Player", "换线路进行中，忽略本次调用")
            return
        }
        // v1.2.8：到这一步说明当前地址彻底播不了（同内核重拉/清 Referer/换内核都试过），
        // 按结果地址反查记死给出这条死链的解析线路；之后重解析跳过它，换下一条线出结果。
        // 直链/嗅探地址查不到解析记录，返回 false、什么都不记。
        com.movieshell.data.source.ParseDeadLines.markDeadByResult(playUrl)
        // v1.3.21 M1：换线快照——解析是异步的，完成时若用户已切集/切线
        // 或地址已变，旧结果直接丢弃，不覆盖新选择。
        val urlAtEntry = playUrl
        val epAtEntry = PlaySession.episodeIndex
        val lines = PlaySession.lines
        val resolver = PlaySession.resolver
        val curLine = PlaySession.lineIndex
        // v1.2.8：单视频线路的源以前直接走自动换源，现在也先同线路重解析一次
        // （记死的解析线已被跳过，可能拿到另一条解析线的结果）。
        if (resolver == null || lines.isEmpty() || curLine in triedLines) {
            tryAutoSwitchSource(fallbackMsg)
            return
        }
        lineSwitching = true
        triedLines.add(curLine)
        scope.launch {
            try {
                var next = (curLine + 1) % lines.size
                var link = ""
                var targetLine = -1
                var targetEpIdx = 0
                var guard = 0
                var lastResolveMs: Long? = null
                while (guard < lines.size && link.isBlank()) {
                    if (next !in triedLines) {
                        triedLines.add(next)
                        val line = lines[next]
                        val epIdx = PlaySession.episodeIndex
                            .coerceIn(0, (line.episodes.size - 1).coerceAtLeast(0))
                        val ep = line.episodes.getOrNull(epIdx)
                        // 磁力不参与自动重试（走 MagnetPlayer 分支，无播放器错误可重试）
                        if (ep != null && !MagnetPlayer.isMagnet(ep.url)) {
                            val resolveStartMs = SystemClock.elapsedRealtime()
                            val resolved = resolver(context, ep, false)
                            if (resolved.isNotBlank() && resolved != playUrl) {
                                link = resolved
                                targetLine = next
                                targetEpIdx = epIdx
                                // v1.4.6 A1.1：解析实测耗时——只在真正换地址时写入待记值。
                                lastResolveMs = SystemClock.elapsedRealtime() - resolveStartMs
                            }
                        }
                    }
                    next = (next + 1) % lines.size
                    guard++
                }
                if (link.isNotBlank()) {
                    if (urlAtEntry != playUrl || epAtEntry != PlaySession.episodeIndex) return@launch
                    PlaySession.moveTo(targetLine, targetEpIdx)
                    // v0.175.0：自动换线路也要通知外部——之前只改了 PlaySession，
                    // 详情页的选中线路没收到通知，Tab 和源胶囊还停在旧线路上。
                    onEpisodeChange(targetLine, targetEpIdx)
                    AppToast.show(context, "已自动切换到「${lines[targetLine].name}」", long = false)
                    LogBus.i("Player", "播放失败，自动换线路：${lines[targetLine].name}")
                    autoSwitching = true
                    pendingResolveMs = lastResolveMs
                    playUrl = link
                } else {
                    // v1.2.8：没有别的视频线路可试时，同线路重解析一次——记死的解析线
                    // 已被跳过，可能拿到另一条解析线的结果；拿不到或还是同一条死链
                    // 才走自动换源。每条视频线路每集只重解析一次（triedLines 守卫），
                    // 不会在死解析线之间来回空转。
                    val curEp = lines.getOrNull(curLine)?.episodes?.getOrNull(PlaySession.episodeIndex)
                    val relinkStartMs = SystemClock.elapsedRealtime()
                    val relink = if (curEp != null && !MagnetPlayer.isMagnet(curEp.url)) {
                        resolver(context, curEp, false)
                    } else ""
                    if (relink.isNotBlank() && relink != playUrl) {
                        if (urlAtEntry != playUrl || epAtEntry != PlaySession.episodeIndex) return@launch
                        LogBus.i("Player", "播放失败，同线路换解析线路重试")
                        AppToast.show(context, "已切换解析线路，正在重试", long = false)
                        sameEngineRetries.intValue = 0
                        autoSwitching = true
                        // v1.4.6 A1.1：解析实测耗时——只在真正换地址时写入待记值。
                        pendingResolveMs = SystemClock.elapsedRealtime() - relinkStartMs
                        playUrl = relink
                    } else {
                        tryAutoSwitchSource("所有线路均播放失败")
                    }
                }
            } finally {
                lineSwitching = false
            }
        }
    }

    /**
     * v0.186.0 第 5 组：播放失败统一自动链，初始起播失败与播放中错误回调共用。
     * 顺序固定：同内核重拉（≤2 次）→ 自动清 Referer 重试（1 次，仅带 Referer 时，
     * v1.0.8）→ 换内核 → 换线路，链耗尽才置 errorMsg
     * （点播走错误对话框，直播经 errorMsg 效应走原 onLiveError 切源，语义不变）。
     * 起播提交失败（playCurrentUrl 返回 false）同样计一次同内核重试，
     * 不得直接跳步到换线路；换内核后新内核重新给同内核重试机会，
     * 但已试过的内核不再回切。
     * 换内核三步固定：旧引擎 currentPosition() 取断点 → stop() → 改覆盖 →
     * 新引擎 play(pos)，不得改覆盖后才读新引擎位置当断点。
     */
    fun handlePlayFailure(msg: String) {
        // v1.3.21：展开检测的错误带标记——剥掉标记再用，日志与后续链路
        // 只认剥掉后的正文；标记只在入口读一次。
        // v1.3.25 合并 6：解码失败也是确定性失败（同编解码器再试也解不出来），
        // 与展开同款处理：跳过同内核重拉与清 Referer，直换内核（Media3 硬解
        // 失败 → libmpv 软解；libmpv 解码失败 → Media3 试一次）。标记来源：
        // Media3 由 EngineHost 在错误串前拼 errorCodeName，libmpv 由
        // MpvPlayerManager 按 mpv 日志尾打 decode-failed 标记。
        val isExpansion = msg.startsWith(MpvPlayerManager.PLAYLIST_EXPANDED_MARKER)
        val isDecodeFailure = PlayFailureClass.isDecodeFailure(msg)
        val cleanMsg = when {
            isExpansion -> msg.substringAfter("|", msg)
            msg.startsWith(PlayFailureClass.DECODE_FAILED_MARKER + "|") -> msg.substringAfter("|", msg)
            else -> msg
        }
        // v1.3.21 H6：后台时不推进重试链——延迟任务在后台把已暂停的播放
        // 重新拉起来、把重试次数烧光，回来只剩报错。只记日志，等用户
        // 回前台手动重试。
        if (EngineHost.backgrounded) {
            LogBus.i("Player", "后台中，播放失败重试挂起（不烧重试次数）：$cleanMsg")
            return
        }
        // v1.3.21 H5：失败代次快照——延迟重试发出后若用户已切集、切线
        // 或地址已变，旧重试过期丢弃。
        val myGen = ++failureGen
        val urlAtEntry = playUrl
        // v1.1.31：健康分记账——播放失败（同地址 10 分钟内只记一次）
        if (!isLive && !playSourceKey.isNullOrBlank()) {
            SourceHealthStore.recordPlayFailureOnce(playUrl, playSourceKey)
        }
        // v0.294.7（L1）：解析结果缓存里这条地址播不了，作废，下次重新解析
        com.movieshell.data.source.ParseCache.invalidateResult(playUrl)
        // v1.3.21：展开是确定性失败（分片拉不到），同内核重拉/清 Referer
        // 都只会再展开一次，直接跳到换内核。
        // v1.3.25 合并 6：解码失败同款——确定性失败不烧重试预算。
        if (isExpansion || isDecodeFailure) {
            sameEngineRetries.intValue = 2
            triedNoReferer = true
            if (isDecodeFailure && !isExpansion) {
                LogBus.i("Player", "解码失败（确定性），跳过同内核重拉/清 Referer，直换内核：$cleanMsg")
            }
        }
        if (sameEngineRetries.intValue < 2) {
            sameEngineRetries.intValue++
            LogBus.i(
                "Player",
                "播放失败，当前内核重拉重试 ${sameEngineRetries.intValue}/2：$cleanMsg",
            )
            scope.launch {
                delay(600)
                if (myGen != failureGen || urlAtEntry != playUrl || EngineHost.backgrounded) return@launch
                val ok = playCurrentUrl(
                    if (isLive) 0L else EngineHost.currentPosition()
                )
                if (!ok) handlePlayFailure(cleanMsg)
            }
            return
        }
        // v1.0.8：Referer 导致播不了时自动清一次再试——原来只能在报错弹窗里手动点
        // “清除 Referer 后重试”，每集都要点一次（2026-11-07 日志实证：douyinvod
        // 直链带 Referer 回 403、清掉即播 1080p）。放在同内核重拉耗尽后、换内核前：
        // 同内核重拉已证明“带 Referer 重试没用”，换内核前先试“去掉 Referer”这一招。
        // 只试一次：起播成功则 lastHeaders 保持无 Referer（本次会话后续重试沿用，
        // 与手动点那一下的行为一致），并把同内核重试计数清零——无 Referer 的流是新
        // 的重试对象，播中再失败应重新给两次重拉机会；起播提交失败则恢复原请求头
        // 再走换内核/换线路。
        if (!triedNoReferer && !MagnetPlayer.isMagnet(playUrl) &&
            lastHeaders.containsKey("Referer")
        ) {
            triedNoReferer = true
            val savedHeaders = lastHeaders
            // v1.3.21 H3：Referer 置空串是“显式清掉”信号——直接删键会
            // 被 withSiteDefaults 当成“没给”又补回默认 Referer。
            lastHeaders = lastHeaders + ("Referer" to "")
            LogBus.i("Player", "播放失败，自动清除 Referer 重试：${PyLocalProxyServer.logUrl(playUrl)}")
            scope.launch {
                if (myGen != failureGen || urlAtEntry != playUrl || EngineHost.backgrounded) return@launch
                val ok = playCurrentUrl(
                    if (isLive) 0L else EngineHost.currentPosition()
                )
                if (ok) {
                    sameEngineRetries.intValue = 0
                } else {
                    lastHeaders = savedHeaders
                    handlePlayFailure(cleanMsg)
                }
            }
            return
        }
        // v1.4.8 A2：失败换内核的决策引擎——带本页 channelId，直播且有
        // 偏好时按本台偏好认当前内核，否则按全局（与 play 决策同序）。
        val cur = EngineHost.engine(channelId, context)
        // v1.3.15：libmpv 在此地址上已彻底失败（同内核重拉耗尽）——记下来，
        // Media3 侧的编码 fallback 不再把它切回去空转。按 path 记，同一集换
        // 解析（只换 auth_key）仍认得；退出播放页时清空。
        if (cur == PlayerEngine.LIBMPV) EngineHost.markLibmpvFailed(playUrl)
        val other =
            if (cur == PlayerEngine.MEDIA3) PlayerEngine.LIBMPV else PlayerEngine.MEDIA3
        // v0.186.0 第 5 组：RTMP 与 RTP 只能走 libmpv，与 EngineHost 强制路由一致。
        // v1.2.2：RTSP 同理。
        // Media3 在此不是可用目标，直接跳过，不走“切到 Media3 又被强制改回
        // libmpv”的空转；此时 other 视为不可用，落到换线路。
        val isMpvOnly = playUrl.trim().startsWith("rtmp://", true) ||
            playUrl.trim().startsWith("rtp://", true) ||
            playUrl.trim().startsWith("rtsp://", true)
        val otherUsable = other != PlayerEngine.MEDIA3 || !isMpvOnly
        val otherUsableWithInstall = otherUsable && (other == PlayerEngine.MEDIA3 ||
            (MpvPluginLoader.isInstalled(context) && !MpvPlayerManager.initFailed))
        if (!otherUsableWithInstall) {
            LogBus.w("Player", "跳过自动换内核：$other 不可用（未安装、初始化失败过或 RTMP/RTP/RTSP 不走 Media3）")
        }
        val alreadyTried = triedEngines + EngineHost.fallbackTriedEngines()
        // v1.3.15：libmpv 已在本集失败过，不再切回去——直接走换线路，免得原地空转。
        val libmpvBlocked = other == PlayerEngine.LIBMPV && EngineHost.libmpvFailed(playUrl)
        if (libmpvBlocked) {
            LogBus.i("Player", "跳过自动换内核：libmpv 已在本集失败过")
        }
        if (!libmpvBlocked && otherUsableWithInstall && other !in alreadyTried) {
            triedEngines.add(cur)
            triedEngines.add(other)
            try {
                LogBus.i("Player", "播放失败，自动换内核重试：$cur → $other")
                // 三步固定：先取旧引擎断点，再停旧引擎，再改覆盖，最后新引擎起播。
                val pos = EngineHost.currentPosition()
                EngineHost.stop()
                EngineHost.setEngineOverride(other)
                sameEngineRetries.intValue = 0 // 新内核重新给同内核重试机会
                scope.launch {
                    if (myGen != failureGen || urlAtEntry != playUrl || EngineHost.backgrounded) return@launch
                    val ok = playCurrentUrl(pos)
                    if (ok) {
                        EngineHost.applySubtitleStyle(
                            PlayerSettings.subtitleStyle.value, playerView
                        )
                    } else {
                        handlePlayFailure(cleanMsg)
                    }
                }
            } catch (t: Throwable) {
                if (t is CancellationException) throw t
                LogBus.e(
                    "Player",
                    "自动换内核异常：${t::class.java.simpleName}: ${t.message}",
                )
                AppToast.show(context, "切换内核失败，尝试换线路", long = false)
                // v1.3.25 合并 6：走剥掉标记后的 cleanMsg，别把 decode-failed
                // 标记与 ERROR_CODE_ 前缀带进错误弹窗的分类输入。
                tryNextLine(cleanMsg)
            }
            return
        }
        // v0.294.9：同页嗅探备选——换线路前先试同一页面嗅出的其它地址
        val alt = com.movieshell.data.source.SniffAlternates.next(playUrl)
        if (alt != null && alt.url != playUrl) {
            LogBus.i("Player", "播放失败，改用同页另一个嗅探地址：${alt.url.take(100)}")
            AppToast.show(context, "换用同页另一个视频地址", long = false)
            if (alt.headers.isNotEmpty()) SniffPlayHeaders.put(alt.url, alt.headers)
            sameEngineRetries.intValue = 0
            autoSwitching = true
            playUrl = alt.url
            return
        }
        tryNextLine(cleanMsg)
    }

    LaunchedEffect(playUrl) {
        // v1.3.21 M2: 入口快照——地址快速连变时中间一次 effect 被取消，
        // PlaySession.episodeIndex 已先更新到新集，末尾再读会把旧地址
        // 的进度记到新集名下；finally 里用入口快照落账，取消也保存。
        val urlAtEntry = playUrl
        val epAtEntry = PlaySession.episodeIndex
        // v1.5.6：换地址（切集/换剧）时按新剧重读比例记忆——同剧读回同一值；换剧读到新剧的记忆或全局。
        // applyResizeMode 不改 playUrl，不会把刚记的本片记忆冲掉。
        if (!isLive) {
            val remembered = PlayerSettings.getResizeModeFor(context, playSourceKey, vodId)
            videoResizeMode = remembered
            resizeIndex = remembered ?: PlayerSettings.getResizeMode(context)
        }
        // v1.4.6 A1.1：新会话（每次播放/重播/切集一次）；解析耗时由切集处的
        // 待记值带入，用完即清。
        // v1.4.7：把地址带给 beginSession——同一地址的 effect 重入（全屏跳页/
        // 返回小窗）不重建会话，否则接续播放时 Attempt 被置空、后续打点全丢。
        // v1.4.7 P1：接续判断在 beginSession 之前算——播放器当时是否正在服务
        // 该地址。全屏跳页/返回小窗接续同一播放器时为真；真正新播（切集、
        // 重播、换线）时为假。只凭 URL 分不清“同地址重入”与“同地址重播”，
        // Attempt 是否已终结也不能当信号（首帧一到 Attempt 即终结）。
        val diagContinuation = playUrl.isNotBlank() && EngineHost.isActiveFor(playUrl)
        // v1.4.7 P0：beginSession 返回会话 id，effect 入口捕获它（局部量，
        // finally 用它认领）；同时记到 remember 里供本页 onDispose 用。
        val diagSessionIdAtEntry = PlaybackDiagnostic.beginSession(
            playUrl, isLive, diagContinuation, pendingResolveMs, pendingPrefetchHit,
        )
        diagSessionId = diagSessionIdAtEntry
        pendingResolveMs = null
        pendingPrefetchHit = false
        // v0.188.0 M03：换地址先清上一集残留，再拉新——上一集手动选的
        // 字幕覆盖（sessionSubtitle）与旧弹幕列表，否则同标题切集时旧
        // 字幕/旧弹幕会带到下一集。安全说明：字幕选择走 replayWithSubtitle，
        // 它只重播当前 playUrl、不改 playUrl，本效应不会因此重跑，
        // 刚选的字幕不会被这里清掉；清掉后本效应内仍按标题拉新弹幕。
        sessionSubtitle = null
        danmakuList = emptyList()
        // v0.54：弹幕预加载（按标题搜，不阻塞播放；失败静默无弹幕）
        if (danmakuEnabled && title.isNotBlank() && !isLive) {
            launch {
                danmakuList = com.movieshell.player.danmaku.DanmakuSource.fetchMerged(title)
            }
        } else if (!danmakuEnabled) {
            danmakuList = emptyList()
        }
        try {
            if (!autoSwitching) triedLines.clear() else autoSwitching = false
            autoSourceTried = false
            // v0.186.0 第 5 组：先保存上一地址进度，再清自动换内核覆盖。
            // savePlayerProgress 经 EngineHost.currentPosition() 按当前覆盖
            // 路由读位置，先清覆盖会读成用户设置引擎的位置而非实际在播
            // 的覆盖引擎位置，所以顺序不得颠倒。
            lastUrl?.let { prev ->
                savePlayerProgress(
                    context, title, prev, isLive,
                    vodId, lastEpIdx,
                    playSourceType, playSourceKey.orEmpty(),
                )
            }
            // v1.3.21 H7：先判是不是接续同一播放器——接续时不清覆盖、
            // 不重置重试计数，否则全屏跳页/返回小窗会把自动换内核的成果
            // 与重试预算清掉，再失败就从头烧一遍。
            val resuming = playUrl.isNotBlank() && EngineHost.isActiveFor(playUrl)
            if (EngineHost.shouldClearOverrideOnAddressChange(resuming)) {
                // v0.21.0：换地址清除自动换内核覆盖，回到用户持久化选择
                // v1.4.8 A2：切台必换地址，覆盖不跨台（单测锁定本条）；
                // 接续同一播放器（全屏跳页/返回小窗）时不清，见 resuming 分支。
                EngineHost.setEngineOverride(null)
                triedEngines.clear()
                EngineHost.clearFallbackTriedEngines()
                sameEngineRetries.intValue = 0
                triedNoReferer = false
            } else {
                LogBus.i("Player", "接续正在播放的同一播放器，保留自动换内核覆盖与重试计数")
            }
            if (playUrl.isNotBlank()) {
                // v1.3.21 M25：先按“源 + 剧 + 集”查断点——同一集换签名/换线路
                // 拿到新地址后按 url 查不到旧进度会从头播；vodId 为空时重载
                // 返回 0，退回按 url 查，行为与之前一致。
                val resumeAt = (
                    HistoryStore.getProgress(context, playSourceType, playSourceKey.orEmpty(), vodId.orEmpty(), lastEpIdx)
                        .takeIf { it > 0 }
                        ?: HistoryStore.getProgress(context, playUrl).takeIf { it > 0 }
                        // v1.4.33 M3 / fix1：换源时记下的精确位置优先于按剧名找的旧进度
                        // （后者是心跳历史，最多落后 30 秒）；consumePendingPos 只消费
                        // 一次，对不上剧集返回 0 且不消费；≤10 秒时让位给按剧名找的进度。
                        ?: CrossSourceResume.consumePendingPos(resumeShowName, PlaySession.episodeIndex)
                            .takeIf { it > RESUME_THRESHOLD_MS }
                        // 1.5.7 换源对进度：新源/新地址查不到历史时，按干净剧名+集数
                        // 跨源找旧进度（手动换源）。
                        ?: HistoryStore.getProgressByTitle(context, resumeShowName, lastEpIdx)
                ).takeIf { it > RESUME_THRESHOLD_MS } ?: 0L
                if (EngineHost.isActiveFor(playUrl)) {
                    // v0.294.40：同一地址已在播（全屏跳页 / 返回小窗）：接续同一个播放器，不重新打开。
                    // 重新打开会从 0 秒起播（进度还没写进历史），迅雷本地服务也受不了旧连接未断就再连。
                    LogBus.i("Player", "接续正在播放的同一播放器（${if (embedded) "小窗" else "全屏"}），不重新打开地址")
                } else if (MagnetPlayer.isMagnet(playUrl)) {
                    // v0.25.0：服务缺失对话框只属于磁力分支，不与普通起播失败混用
                    uiVm.showServiceMissingDialog = !MagnetPlayer.playIfReady(
                        context = context,
                        magnet = playUrl,
                        title = title,
                        startPositionMs = resumeAt,
                    )
                } else {
                    // 网页嗅探命中的直链自带 Referer/UA（SniffPlayHeaders 一次性取出）；
                    // 其他来源没有记录则为空 map，行为与之前一致。
                    // v0.14.0：片头跳过（非续播时从 skipIntroSec 开始）
                    // v0.16.2：按源取片头（siteKey 区分源）
                    // v0.20.0：走 EngineHost，按当前内核（Media3/libmpv）起播
                    // v0.160.0：直播频道自带 ua 先打底，嗅探头优先覆盖；无 ua 时不编
                    // v0.294.7：忽略大小写合并（嗅探头优先，直播 ua 补缺）
                    val headers = PlayHeaders.merge(SniffPlayHeaders.take(playUrl), liveHeaders)
                    lastHeaders = headers
                    // v0.294.7（H6）：URL 看不出类型时起播前探测一次（≤3 秒），无后缀 m3u8 直接按 HLS 起播
                    MediaTypeSniffer.ensureHint(playUrl, headers)
                    // v0.294.9：订阅 rules（含 m3u8 正文去广告正则）在起播前就绪
                    runCatching { com.movieshell.data.source.SniffRules.ensureLoaded(context) }
                    val skipIntro = PlayerSettings.getSkipIntroFor(
                        context, playSourceKey, vodId, PlaySession.episodeIndex,
                    )
                    val startPos = if (resumeAt > 0) resumeAt
                    else if (skipIntro > 0) skipIntro * 1000L else 0L
                    // v0.19.0：外挂字幕（本次覆盖优先，否则按剧记忆）
                    // v0.21.0：走 SubtitleKit（含时间偏移），双引擎统一
                    // v0.25.0：字幕是独立子系统，坏了不影响主链路（无字幕起播）
                    val subtitleUrl = runCatching { currentSubtitleUrl() }
                        .onFailure {
                            LogBus.w("Player", "字幕准备失败，不挂字幕：${it.message}")
                        }
                        .getOrNull()
                    // v1.3.26：走代理时把播放地址 host 记进该源的 host 集（分片/CDN host
                    // 与源站 host 常不同，只靠源站 host 的话播单能走代理、分片仍直连；
                    // 记一次后同会话重试/切集都受益）。
                    if (playUseProxy) playProxyKey?.let { ClashProxy.registerUrls(it, playUrl) }
                    val ok = EngineHost.play(
                        context,
                        playUrl,
                        headers = headers,
                        startPositionMs = startPos,
                        subtitleUrl = subtitleUrl, live = isLive,
                        ignoreCert = ignoreCert,
                        useProxy = playUseProxy,
                        // v1.4.8 A2：切台/换地址的新起播，频道身份由此进入决策。
                        channelId = channelId,
                    )
                    // v0.21.0：应用字幕样式
                    if (ok) {
                        EngineHost.applySubtitleStyle(
                            PlayerSettings.subtitleStyle.value, playerView
                        )
                        // v0.74.0：应用记忆的倍速
                        EngineHost.setPlaybackSpeed(SPEEDS[speedIndex])
                    } else {
                        // v0.186.0 第 5 组：初始起播失败同样走完整自动链
                        // （同内核重拉 → 换内核 → 换线路），错误对话框只在
                        // 链耗尽后由 tryNextLine 置 errorMsg 时出现；直播
                        // 链耗尽后仍经 errorMsg 效应走原 onLiveError 切源。
                        handlePlayFailure("播放启动失败，请检查地址或换线路")
                    }
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (t: Throwable) {
            LogBus.e("Player", "起播链路异常：${t::class.java.simpleName}: ${t.message}")
            AppToast.show(context, "播放启动失败，请重试", long = false)
        } finally {
            lastUrl = urlAtEntry
            lastEpIdx = epAtEntry
            // v1.4.7：finally 不只在取消时跑——effect 体是“一发即走”：
            // play() 只是分发起播，返回后 effect 体即跑完走 finally，会话在起播
            // 后数毫秒就被收尾（1.4.6 真机丢点的真凶）。isActiveFor 门挡住的
            // 正是这次正常跑完；只有播放器确实不再服务该地址时才收尾——换地址
            // 由新 effect 的 beginSession 收尾旧 Attempt，真离开由 dispose 处
            // 的 endSession 收尾。
            // v1.4.7 P0：只收尾本次 effect 入口捕获的会话 id——旧 effect 的
            // finally 可能晚于新 effect 的 beginSession 跑，凭 id 认领才不会
            // 误杀新会话；id 不符时 endSession 是 no-op。注意这里不能现读
            // 当前会话 id 再传，必须用入口捕获的局部量。
            if (!EngineHost.isActiveFor(urlAtEntry)) {
                PlaybackDiagnostic.endSession(diagSessionIdAtEntry)
            }
        }
    }

    // v1.3.21 M5: 单集长播周期保存——进度之前只在切地址与退出时存，
    // 单集看 40 分钟后被杀/闪退会丢断点；每 30 秒（仅播放中）存一次。
    LaunchedEffect(playUrl) {
        while (true) {
            delay(30_000)
            if (!isLive && playUrl.isNotBlank() && EngineHost.isPlayingNow()) {
                savePlayerProgress(
                    context, title, playUrl, isLive,
                    vodId, PlaySession.episodeIndex,
                    playSourceType, playSourceKey.orEmpty(),
                )
            }
        }
    }

    /**
     * v0.19.0：切到指定线路/选集（线路抽屉、片尾自动下一集共用）。
     * 解析失败由 resolvePlayUrl 内部 Toast，不切。
     */
    fun switchEpisode(lineIdx: Int, epIdx: Int) {
        val ep = PlaySession.lines.getOrNull(lineIdx)?.episodes?.getOrNull(epIdx) ?: return
        // v1.2.14 B片（2）：预解析命中直接用（地址新鲜才算命中，见 EpisodePrefetch），
        // 不再走一次解析；命中后清掉缓存，同一地址不重复用。
        if (EpisodePrefetch.isPrefetchUsable(prefetched, lineIdx, epIdx, System.currentTimeMillis())) {
            val cached = prefetched!!
            val link = cached.url
            prefetched = null
            // v1.3.21 M19：把预解析时抓到的请求头重新放回 side-channel——
            // 解析时 put 的头与预解析缓存是两个 10 分钟时钟，边界处头可能
            // 已过期；命中时重放一次，起播的 take() 才能拿到新鲜头。
            if (cached.headers.isNotEmpty()) SniffPlayHeaders.put(link, cached.headers)
            // v1.3.21 H15：预解析命中也先停旧解析、抬代次——否则在途的
            // 旧解析完成后会把 playUrl 盖回旧集。
            resolveJob?.cancel()
            resolveGen++
            PlaySession.moveTo(lineIdx, epIdx)
            triedLines.clear()
            // v1.4.6 A1.1：预解析命中——新会话的解析段记 0ms + 备注。
            pendingPrefetchHit = true
            playUrl = link
            // v0.65：通知外部（嵌入时详情页高亮跟随）
            onEpisodeChange(lineIdx, epIdx)
            return
        }
        val resolver = PlaySession.resolver ?: return
        // v0.109.0 A10：切集代际 guard——快速连点不同选集，慢的旧解析后完成会覆盖新选择。
        // 先 cancel 旧 Job；不合作的解析器再靠代际计数兜底，过期结果直接丢弃（v0.106.0 的
        // 应用级 scope 本意是"切页不中断解析"，切集时旧解析该停——cancel 只针对上一次切集）
        resolveJob?.cancel()
        val myGen = ++resolveGen
        resolveJob = PlayResolveScope.launch {
            val resolveStartMs = SystemClock.elapsedRealtime()
            val link = resolver(context, ep, false)
            if (myGen != resolveGen) return@launch // 已被更新的切集取代，丢弃
            if (link.isNotBlank()) {
                PlaySession.moveTo(lineIdx, epIdx)
                triedLines.clear()
                // v1.4.6 A1.1：解析实测耗时——新会话的解析段记实测值。
                pendingResolveMs = SystemClock.elapsedRealtime() - resolveStartMs
                playUrl = link
                // v0.65：通知外部（嵌入时详情页高亮跟随）
                onEpisodeChange(lineIdx, epIdx)
            }
        }
    }

    // v1.3.25 合并 3（AI Agent 工具化操控）：订阅播放器命令通道。
    // switchEpisode / applySpeed 是局部函数，收集器必须放在它们声明之后；
    // 切集先按 PlaySession 校验边界（Bus 侧已拦过一次，这里再拦一次防竞态）。
    LaunchedEffect(Unit) {
        PlayerCommands.commands.collect { cmd ->
            when (cmd) {
                is PlayerCommands.Command.Pause -> EngineHost.pause()
                is PlayerCommands.Command.Resume -> EngineHost.resume()
                is PlayerCommands.Command.NextEpisode -> {
                    val line = PlaySession.lineIndex
                    val ep = PlaySession.episodeIndex + 1
                    if (PlaySession.lines.getOrNull(line)?.episodes?.getOrNull(ep) != null) {
                        switchEpisode(line, ep)
                    }
                }
                is PlayerCommands.Command.PrevEpisode -> {
                    val line = PlaySession.lineIndex
                    val ep = PlaySession.episodeIndex - 1
                    if (ep >= 0) switchEpisode(line, ep)
                }
                is PlayerCommands.Command.SeekTo -> EngineHost.seekTo(cmd.ms.coerceAtLeast(0L))
                is PlayerCommands.Command.SetSpeed -> applySpeed(cmd.speed)
            }
        }
    }

    // v1.2.14 B片（2）：当前集播放时后台预解析下一集——解析结果缓存起来，
    // 切集时直接用。effect 跟 playUrl 走：切集/换源时旧预解析自动取消；
    // 退出播放器时 composition 离开，effect 一并取消，不留后台任务。
    // 静默解析（quiet=true）：失败只记日志，不弹 Toast、不开嗅探、不报失败。
    LaunchedEffect(playUrl) {
        if (isLive || playUrl.isBlank()) return@LaunchedEffect
        val target = EpisodePrefetch.nextEpisodeToPrefetch(
            PlaySession.lineIndex, PlaySession.episodeIndex,
            PlaySession.currentLine()?.episodes?.size ?: 0, isLive,
        ) ?: return@LaunchedEffect
        // 起播后等 2 秒再动手，让当前集先出画面，不跟起播抢资源。
        delay(EpisodePrefetch.START_DELAY_MS)
        val resolver = PlaySession.resolver ?: return@LaunchedEffect
        val ep = PlaySession.lines.getOrNull(target.first)?.episodes?.getOrNull(target.second)
            ?: return@LaunchedEffect
        val link = try {
            resolver(context, ep, true)
        } catch (e: CancellationException) {
            throw e
        } catch (t: Throwable) {
            LogBus.w("Player", "下一集预解析失败（不影响当前播放）：${t.message}")
            ""
        }
        if (link.isBlank()) return@LaunchedEffect
        // 切集发生在预解析期间时，目标已不是当初那一集——过期结果直接丢弃。
        if (PlaySession.lineIndex != target.first ||
            PlaySession.episodeIndex != target.second - 1
        ) return@LaunchedEffect
        prefetched = EpisodePrefetch.PrefetchedEpisode(
            target.first, target.second, link, System.currentTimeMillis(),
            // v1.3.21 M19：解析器已把头 put 进 side-channel，顺手抄一份进
            // 缓存（peek 不消费）；命中时再放回去，刷新 10 分钟有效期。
            headers = SniffPlayHeaders.peek(link),
        )
        LogBus.i("Player", "下一集预解析完成：第 ${target.second + 1} 集")
    }

    // v1.2.14 B片（3）：多音轨时按首选语言自动选轨——只在轨道刚到、用户没手动
    // 选过、本地址没自动选过时跑一次；单音轨/无偏好/无匹配时什么都不做。
    // v1.3.25 合并 7：双引擎通用（libmpv 的轨道表由 track-list 推上来）。
    LaunchedEffect(playUrl, audioTracks) {
        if (isLive) return@LaunchedEffect
        if (audioTracks.size <= 1) return@LaunchedEffect
        if (manualAudioTrackUrl == playUrl || audioAutoPickUrl == playUrl) return@LaunchedEffect
        val picked = TrackLanguage.pickPreferredAudioTrack(audioTracks, preferredAudioLang)
            ?: return@LaunchedEffect
        if (audioTracks.any { it.selected && it.id == picked.id }) {
            audioAutoPickUrl = playUrl
            return@LaunchedEffect
        }
        EngineHost.selectAudioTrack(picked.id)
        audioAutoPickUrl = playUrl
    }

    /**
     * v0.19.0：字幕变更后按当前位置重播（字幕需要重建 MediaSource 才能生效）。
     * v0.21.0：含时间偏移处理 + 样式应用，走协程（SubtitleKit 可能下载）。
     * v0.25.0：try/catch 兜底，失败 Toast 不崩。
     */
    // v0.57：播放失败改走友好错误对话框（原来只 Snackbar 一闪而过，看不清也点不了）
    // 注意：状态声明必须放在引用它的局部函数（retryCurrent）之前，Kotlin 局部函数看不到后声明的局部变量
    var playError by remember { mutableStateOf<PlayError?>(null) }
    LaunchedEffect(errorMsg) {
        errorMsg?.let {
            // v0.158.0：直播页接管最终失败（自动切源），不弹原错误框；
            // 直播页切完仍失败时由它自己给“同名源均播放失败”提示。
            if (isLive && onLiveError != null) {
                errorMsg = null
                onLiveError()
            } else {
                playError = PlayError.classify(it)
                errorMsg = null
            }
        }
    }
    // v0.160.0：直播 8 秒无画面切源——黑屏挂起不报错时 158 的自动切源永远触发不了，
    // 这里只看“自起播以来有没有真正播过”：播过后用户手动暂停不触发，换地址后计时重置
    var liveEverPlayed by remember { mutableStateOf(false) }
    LaunchedEffect(playUrl) {
        liveEverPlayed = false
        if (isLive && onLiveError != null && playUrl.isNotBlank()) {
            kotlinx.coroutines.delay(8000)
            // v1.3.21 L2: 暂停时挂起——用户在等待期手动暂停不是“无画面”，
            // 等恢复播放再判；Media3 用 playWhenReady 区分暂停与缓冲卡住
            // （缓冲时 isPlaying 为假但 playWhenReady 为真），libmpv 的
            // isPlaying 即 pause 取反，缓冲时仍为真。
            while (!liveEverPlayed) {
                val paused = if (engine == PlayerEngine.MEDIA3) {
                    PlayerManager.player?.playWhenReady == false
                } else {
                    !EngineHost.isPlayingNow()
                }
                if (!paused) break
                kotlinx.coroutines.delay(1000)
            }
            if (!liveEverPlayed) {
                LogBus.i("Player", "直播 8 秒无画面，触发自动切源")
                errorMsg = "直播 8 秒无画面"
            }
        }
    }
    // v0.57：错误对话框的"重试"——按当前进度重播当前地址
    // v0.186.0 第 5 组：playCurrentUrl 已前移至 LaunchedEffect(playUrl) 之前，
    // 初始失败与错误回调共用同一 handlePlayFailure 链，此处不再重复定义。
    fun retryCurrent() {
        scope.launch {
            try {
                val pos = EngineHost.currentPosition()
                val ok = playCurrentUrl(pos)
                if (ok) {
                    // v1.3.21 M3：手动重试成功是新的重试对象——重试预算清零，
                    // 播中再失败重新给完整链路。
                    sameEngineRetries.intValue = 0
                    triedEngines.clear()
                    triedNoReferer = false
                } else {
                    playError = PlayError.classify("重试失败")
                }
            } catch (t: Throwable) {
                LogBus.e("Player", "重试异常：${t.message}")
                playError = PlayError.classify(t.message.orEmpty())
            }
        }
    }

    fun replayWithSubtitle() {
        scope.launch {
            try {
                val pos = EngineHost.currentPosition()
                val sub = runCatching { currentSubtitleUrl() }.getOrNull()
                val ok = EngineHost.play(
                    context, playUrl, headers = lastHeaders,
                    startPositionMs = pos, subtitleUrl = sub, live = isLive,
                    ignoreCert = ignoreCert, useProxy = playUseProxy,
                    // v1.4.8 A2：挂字幕后同一地址重播，透传本页 channelId。
                    channelId = channelId,
                )
                if (ok) EngineHost.applySubtitleStyle(PlayerSettings.subtitleStyle.value, playerView)
                else AppToast.show(context, "字幕应用失败", long = false)
            } catch (t: Throwable) {
                if (t is CancellationException) throw t
                LogBus.e("Player", "重播异常：${t.message}")
                AppToast.show(context, "操作失败，请重试", long = false)
            }
        }
    }

    // v0.25.0：切换中防抖（快速连点不叠请求）
    var switchingEngine by remember { mutableStateOf(false) }
    // v1.1.31：libmpv 插件未安装时弹安装入口（手动切内核 / 报错弹窗共用跳转）
    var showMpvInstallDialog by remember { mutableStateOf(false) }
    var showSpeedMenu by remember { mutableStateOf(false) }
    // v0.294.21：切内核时定格的最后一帧（新内核出画前盖在画面上，不黑屏）
    var frozenFrame by remember { mutableStateOf<androidx.compose.ui.graphics.ImageBitmap?>(null) }
    /**
     * v0.209.0：播放器内点选切换内核（菜单直选 Exo/mpv，点谁切谁）。
     * v0.255.0：底部引擎/清晰度菜单已收进顶部更多菜单，旧的两个显隐状态删掉。
     * 停掉旧引擎、持久化选择、按当前进度重播；AndroidView 用 key(engine) 重建对应画面。
     * v0.21.0：手动切换先清掉自动换内核覆盖；字幕走 SubtitleKit。
     * v0.25.0：try/catch 兜底 + 防抖，切换失败 Toast 不崩。
     */
    // v0.294.25：竖屏全屏上下滑切集——先定格当前帧再切，新集出画后撤掉，不黑屏
    fun swipeToEpisode(epIdx: Int) {
        val line = PlaySession.lineIndex
        if (PlaySession.lines.getOrNull(line)?.episodes?.getOrNull(epIdx) == null) return
        scope.launch {
            frozenFrame = runCatching { FrameGrab.capture(videoView) }.getOrNull()
            try {
                val oldUrl = playUrl
                switchEpisode(line, epIdx)
                withTimeoutOrNull(10000) {
                    while (playUrl == oldUrl) delay(100)
                    while (!(EngineHost.isPlayingNow() && EngineHost.currentPosition() > 0)) delay(100)
                    delay(150)
                }
            } finally { frozenFrame = null }
        }
    }

    fun switchToEngine(target: PlayerEngine) {
        if (switchingEngine) return
        switchingEngine = true
        scope.launch {
            try {
                val pos = EngineHost.currentPosition()
                frozenFrame = FrameGrab.capture(videoView)
                // v1.1.31：手动切 libmpv 前先查插件在不在——没装弹安装入口，
                // 不再只 Toast 一句让用户自己去市场找
                if (target == PlayerEngine.LIBMPV && !MpvPluginLoader.isInstalled(context)) {
                    showMpvInstallDialog = true
                    return@launch
                }
                EngineHost.stop()
                EngineHost.setEngineOverride(null)
                // v1.4.8 A2：直播且有 channelId 时写本台偏好，否则写全局；
                // 写哪都 Toast 说清，不许静默改全局。
                if (isLive && channelId != null) {
                    LiveStore.setChannelPref(context, channelId, engine = target, scale = null)
                    channelPref = LiveStore.getChannelPref(context, channelId)
                    AppToast.show(context, "播放内核已切换为 ${if (target == PlayerEngine.MEDIA3) "Media3" else "libmpv"}（本台）", long = false)
                } else {
                    PlayerSettings.setEngine(context, target)
                    AppToast.show(context, "播放内核已切换为 ${if (target == PlayerEngine.MEDIA3) "Media3" else "libmpv"}（全局）", long = false)
                }
                LogBus.i("Player", "切换播放内核 → $target")
                val sub = runCatching { currentSubtitleUrl() }.getOrNull()
                val ok = EngineHost.play(
                    context, playUrl, headers = lastHeaders,
                    startPositionMs = pos, subtitleUrl = sub, live = isLive,
                    ignoreCert = ignoreCert, useProxy = playUseProxy,
                    // v1.4.8 A2：必须透传——切核写入的是本台偏好（直播且有
                    // channelId 时），此次 play 不带 channelId 就会读全局，
                    // 切换看起来“没切上”。
                    channelId = channelId,
                )
                if (ok) {
                    // v1.3.21 M3：手动切内核成功是新的重试对象——已试过的
                    // 内核、重试计数、清 Referer 标记都清零，播中再失败
                    // 重新给完整链路。
                    sameEngineRetries.intValue = 0
                    triedEngines.clear()
                    triedNoReferer = false
                    EngineHost.applySubtitleStyle(PlayerSettings.subtitleStyle.value, playerView)
                    EngineHost.setPlaybackSpeed(SPEEDS[speedIndex])
                    // 新内核真正出画（开始播放且进度走动）或超时后撤掉定格帧
                    withTimeoutOrNull(8000) {
                        while (!(EngineHost.isPlayingNow() && EngineHost.currentPosition() > pos)) delay(100)
                        delay(150)
                    }
                } else AppToast.show(context, "切换后起播失败", long = false)
            } catch (t: Throwable) {
                if (t is CancellationException) throw t
                LogBus.e("Player", "手动切换内核异常：${t::class.java.simpleName}: ${t.message}")
                AppToast.show(context, "切换内核失败", long = false)
            } finally {
                frozenFrame = null
                switchingEngine = false
            }
        }
    }

    // v0.19.0：播放错误 -> 按线路顺序自动重试（同集换线路）；
    // 全部线路试完仍失败才 Snackbar 提示。无 PlaySession（嗅探页直进）时保持原行为。
    // v0.20.0：错误回调走 EngineHost，Media3/libmpv 双引擎统一消息字符串。
    // v0.123.0（补充B）：恢复顺序重排——①当前内核重拉同一地址（≤2 次，直播 IO
    // 抖动多半自愈，别一出错就换内核）②换内核（目标不可用直接跳过：libmpv 未安装/
    // 初始化失败过不许切，v0.122.0 真机实锤切过去后黑屏死胡同）③换线路。
    // v1.3.21 M7: 错误监听按实例 token 注册——单槽监听会被共存的
    // 第二个 PlayerScreen 实例在 onDispose 时清掉；token 版只注销自己。
    val errorListenerToken = remember { Any() }
    DisposableEffect(Unit) {
        // v0.186.0 第 5 组：播放中错误回调复用 handlePlayFailure 统一链，
        // 与初始起播失败同一顺序、同一记账，不再另写一套链。
        EngineHost.setOnErrorListener(errorListenerToken) { msg ->
            handlePlayFailure(msg)
        }
        onDispose { EngineHost.clearOnErrorListener(errorListenerToken) }
    }
    playError?.let { err ->
        TechDialog(
            onDismissRequest = { playError = null },
            title = err.title,
            confirmText = "重试",
            onConfirm = {
                playError = null
                // 重试当前地址
                scope.launch { retryCurrent() }
            },
            dismissText = "关闭",
        ) {
                androidx.compose.foundation.layout.Column {
                    Text(err.reason)
                    Spacer(
                        Modifier.size(8.dp)
                    )
                    err.suggestions.forEach { s ->
                        Text(
                            text = "• $s",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    // v0.149 DS 案例 4：源侧 Referer 导致换流后播不了时，给一条
                    // "Referer 全链路清零"的验证式重试——只在嗅探直链带 Referer 时出现；
                    // 点后本次会话的后续重试也沿用无 Referer 请求头（lastHeaders 已改写）
                    if (!MagnetPlayer.isMagnet(playUrl) && lastHeaders.containsKey("Referer")) {
                        androidx.compose.material3.TextButton(
                            onClick = {
                                playError = null
                                scope.launch {
                                    try {
                                        val pos = EngineHost.currentPosition()
                                        // v1.3.21 H3：Referer 置空串是“显式清掉”信号——
                                        // 直接删键会被 withSiteDefaults 当成“没给”又补回默认。
                                        val noRefHeaders = lastHeaders + ("Referer" to "")
                                        lastHeaders = noRefHeaders
                                        LogBus.i("Player", "清除 Referer 后重试：${PyLocalProxyServer.logUrl(playUrl)}")
                                        val sub = runCatching { currentSubtitleUrl() }.getOrNull()
                                        val ok = EngineHost.play(
                                            context, playUrl, headers = noRefHeaders,
                                            startPositionMs = pos, subtitleUrl = sub, live = isLive,
                                            ignoreCert = ignoreCert, useProxy = playUseProxy,
                                            // v1.4.8 A2：清 Referer 后同一地址重试，透传本页 channelId。
                                            channelId = channelId,
                                        )
                                        if (!ok) playError = PlayError.classify("重试失败")
                                    } catch (t: Throwable) {
                                        LogBus.e("Player", "无 Referer 重试异常：${t.message}")
                                        playError = PlayError.classify(t.message.orEmpty())
                                    }
                                }
                            },
                        ) {
                            Text("清除 Referer 后重试")
                        }
                    }
                    // v0.294.7（H7）：播不了时可直接打开原网页手动嗅探
                    if (!isLive && currentEpisodePage() != null) {
                        androidx.compose.material3.TextButton(
                            onClick = {
                                playError = null
                                openManualSniff()
                            },
                        ) {
                            Text("网页嗅探本集")
                        }
                    }
                    // v1.1.31：Media3 播不了时，libmpv（FFmpeg 软解）可能播得了——
                    // 未安装时在报错弹窗里给一键装插件入口
                    // v1.4.8 A2：带本页 channelId，按有效引擎（本台偏好优先）判断。
                    if (EngineHost.engine(channelId, context) == PlayerEngine.MEDIA3 &&
                        !MpvPluginLoader.isInstalled(context) && !MpvPlayerManager.initFailed
                    ) {
                        androidx.compose.material3.TextButton(
                            onClick = {
                                playError = null
                                onOpenPluginCenter()
                            },
                        ) {
                            Text("安装 libmpv 插件试试")
                        }
                    }
                }
            }
    }
    // v1.1.31：libmpv 插件未安装——装完在播放页更多菜单里切到 libmpv
    if (showMpvInstallDialog) {
        TechDialog(
            onDismissRequest = { showMpvInstallDialog = false },
            title = "libmpv 插件未安装",
            subtitle = "FFmpeg 软解内核",
            confirmText = "去插件市场安装",
            onConfirm = {
                showMpvInstallDialog = false
                onOpenPluginCenter()
            },
            dismissText = "以后再说",
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Box(
                    modifier = Modifier.size(52.dp).clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primaryContainer),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        Icons.Filled.Download, null,
                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.size(26.dp),
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.Check, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("能播 Media3 播不了的格式")
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.Check, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("AC3 · DTS · TrueHD · AV1 · 杜比视界")
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.Check, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("装完在播放页右上角「更多」里切换内核")
                }
            }
        }
    }

    // v0.14.0：片尾跳过——距离结尾 skipOutroSec 时自动下一集（无下一集则暂停）
    // v0.16.2：按源取片尾；v0.19.0：下一集走 PlaySession（播放器内线路/选集）
    // v0.20.0：进度/时长走 EngineHost，双引擎统一
    // v0.21.0：定时关闭「播完本集」布防时，集尾暂停而非切下一集
    // v0.150.0：v0.65 的循环模式按钮此前只换文案、从不生效，本版让它真正管事；
    // 同时补上 DS 的 autoNextEpisode：没设片尾跳过时，自然播完也自动下一集，
    // 不再播完就停在黑屏上。定时关闭优先级最高，任何模式都不越过它。
    LaunchedEffect(playUrl, sleepArmed, playModeIndex) {
        // v0.24.0：直播无“集”概念，跳过片尾下一集/播完暂停逻辑
        if (isLive) return@LaunchedEffect
        val skipOutro = PlayerSettings.getSkipOutroFor(
            context, playSourceKey, vodId, PlaySession.episodeIndex,
        )
        while (true) {
            delay(1000)
            val dur = EngineHost.duration()
            if (dur <= 0) continue
            val pos = EngineHost.currentPosition()
            // v1.3.21 H16：触发点走 computeEndAtMs——塌掉的时长（<2 秒）
            // 永不触发，定时关闭也不再被 4 秒分母提前点着。
            val endAt = PlayEndMode.computeEndAtMs(dur, skipOutro)
            // v1.3.21 L2: 暂停时挂起——位置没到结尾就不做播完判定，
            // 轮询降到约 5 秒一次；自然播完时 isPlaying 同样为假，
            // 但位置已到结尾，仍要走播完逻辑，不能一律跳过。
            if (!EngineHost.isPlayingNow() && pos < endAt) {
                delay(4000)
                continue
            }
            if (sleepArmed && pos >= endAt) {
                if (VideoSleepTimer.consumeAfterEpisode()) {
                    EngineHost.pause()
                    AppToast.show(context, "定时关闭：本集播完已暂停", long = false)
                    LogBus.i("Player", "定时关闭触发：播完本集暂停")
                }
                break
            }
            // 有片尾跳过时提前触发，否则自然播完（留 1 秒余量，防时长抖动）才触发
            if (pos < endAt) continue
            // v1.2.14 B片（8）：播完行为走 PlayEndMode 纯决策——3=播完停止，停住不切集；
            // 定时关闭优先级最高（上面已先处理，任何模式都不越过它）。
            val count = PlaySession.currentLine()?.episodes?.size ?: 0
            when (val action = PlayEndMode.action(playModeIndex, PlaySession.episodeIndex, count)) {
                PlayEndMode.PlayEndAction.ReplayCurrent -> {
                    // 单集循环：回到开头继续播，不切集、不 break——下次到结尾会再触发
                    EngineHost.seekTo(0L)
                    EngineHost.resume()
                    LogBus.i("Player", "单集循环：回到开头重播")
                    delay(2000)
                }
                is PlayEndMode.PlayEndAction.PlayNext -> {
                    switchEpisode(PlaySession.lineIndex, action.episodeIndex)
                    break
                }
                PlayEndMode.PlayEndAction.Pause -> {
                    EngineHost.pause()
                    // v1.3.21 H16：不 break——break 后循环退出，用户拖回
                    // 开头也不会再布防；改为等用户把进度拖回 endAt 之前
                    // 再继续轮询。
                    while (EngineHost.currentPosition() >= endAt) delay(1000)
                }
            }
        }
    }

    // 手势指示条：显示约 0.9 秒后自动隐藏
    LaunchedEffect(uiVm.gestureHint) {
        if (uiVm.gestureHint != null) {
            delay(900)
            uiVm.gestureHint = null
        }
    }

    // v0.65：嵌入模式用 16:9 盒子（详情页顶部），独立模式全屏；
    // v0.96.2：嵌入横屏时占满（直播页手动横屏按钮 / 物理横屏），cfgOrientation 上面已读
    // 底部上滑切下一集·控制栏可见时（v0.294.0 引入）：手势层在控制栏之下，控制栏显示时
    // 从控制区起手的竖滑到不了手势层（进度条/按钮先消费）。
    // v0.294.2：原实现是盖在控制栏之上的 fillMaxSize 兄弟覆盖层——Compose（ui 1.6.8）
    // 命中测试对重叠兄弟只派发给最上面那个，覆盖层不消费也会把事件“吃掉”，
    // 控制栏一显示，全屏、选集、播放等按钮全部点不动（详情页小窗点全屏没反应即此）。
    // 改为挂在播放器外层 Box 上、走 PointerEventPass.Initial 先看事件：只在越过
    // touch slop 且竖向时才认领并消费，轻点/横滑/长按一律不碰，按钮与进度条照常收到。
    val swipeNextEnabled by rememberUpdatedState(
        playUrl.isNotBlank() && !isLive &&
            cfgOrientation == Configuration.ORIENTATION_PORTRAIT
    )
    // v1.5.5：全屏竖条底色——种子色往黑兑 80%，只动全屏路径；竖屏内嵌
    // 保持原来的种子色（圆角遮罩与 Tab 栏共用同一 seedColor，不动）。
    // 灰绿/灰蓝竖条难看即种子色原样透出，兑黑后只剩淡淡的色调。
    val pillarboxColor = if (fullscreenNow) {
        lerp(backgroundSeed ?: Color.Black, Color.Black, 0.8f)
    } else {
        backgroundSeed ?: Color.Black
    }
    // v1.5.4：NEON GLASS 2.0——嵌入 16:9 容器 24dp 圆角（视频与控制层一起裁圆，
    // 悬浮玻璃栏与诊断浮层都落在圆角内）；全屏/满屏保持满幅，不裁角。
    Box(
        modifier = (if (embedded && !isFullscreen && cfgOrientation != Configuration.ORIENTATION_LANDSCAPE)
            Modifier.fillMaxWidth().aspectRatio(16f / 9f).clip(RoundedCornerShape(NeonGlass.CardRadius))
        else Modifier.fillMaxSize()).background(pillarboxColor)
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                    val candidate = swipeNextEnabled && uiVm.controlsVisible && !uiVm.locked &&
                        !uiVm.showLines && !uiVm.showGearSheet &&
                        (PlaySession.currentLine()?.episodes?.size ?: 0) > 1 &&
                        EpisodeSwipe.isPortraitFullscreen(true, size.width, size.height) &&
                        EpisodeSwipe.inZone(down.position.y, size.height)
                    if (!candidate) return@awaitEachGesture
                    val slop = viewConfiguration.touchSlop
                    // 在 Initial 阶段自己判 slop：未越过 slop 前不消费任何事件。
                    val slopChange = withTimeoutOrNull(LONG_PRESS_MS) {
                        var hit: PointerInputChange? = null
                        while (hit == null) {
                            val ev = awaitPointerEvent(PointerEventPass.Initial)
                            val ch = ev.changes.firstOrNull { it.id == down.id } ?: break
                            if (!ch.pressed || ch.isConsumed) break
                            val dx = ch.position.x - down.position.x
                            val dy = ch.position.y - down.position.y
                            if (abs(dx) > slop || abs(dy) > slop) {
                                // v0.294.5：只认领“上滑”；底部 140dp 内的下滑原来也被认领吃掉，
                                // 下滑亮度/音量等手势失灵。下滑一律放行给手势层。
                                if (EpisodeSwipe.isVerticalStart(dx, dy)) hit = ch else break
                            }
                        }
                        hit
                    }
                    // 长按（超时）/ 轻点 / 横滑：不认领，交给按钮、进度条与手势层
                    if (slopChange == null) return@awaitEachGesture
                    slopChange.consume()
                    swipeNextOverlayClaimed = true
                    try {
                        val intent0 = if (slopChange.position.y < down.position.y) 1 else -1
                        var dyAll = slopChange.position.y - down.position.y
                        val swipeThresholdPx = 80.dp.toPx()
                        val count = PlaySession.currentLine()?.episodes?.size ?: 0
                        while (true) {
                            val event = awaitPointerEvent(PointerEventPass.Initial)
                            val change = event.changes.firstOrNull { it.id == down.id } ?: break
                            dyAll = change.position.y - down.position.y
                            val d = EpisodeSwipe.direction(dyAll, swipeThresholdPx)
                            uiVm.gestureHint = EpisodeSwipe.hint(if (d != 0) d else intent0,
                                PlaySession.episodeIndex, count, d != 0)
                            change.consume()
                            if (!change.pressed) break
                        }
                        uiVm.gestureHint = null
                        val d = EpisodeSwipe.direction(dyAll, swipeThresholdPx)
                        val t = EpisodeSwipe.target(d, PlaySession.episodeIndex, count)
                        if (t != null) swipeToEpisode(t)
                        else if (d != 0) AppToast.show(context, EpisodeSwipe.hint(d, PlaySession.episodeIndex, count, false), long = false)
                    } finally {
                        uiVm.gestureHint = null
                        swipeNextOverlayClaimed = false
                    }
                }
            }
            .onSizeChanged { containerSize = it }
    ) {
        if (playUrl.isBlank()) {
            // v1.1.12：播不了别只剩一行“没有”——给一句指引和返回换线路的入口。
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.align(Alignment.Center),
            ) {
                Text(
                    text = "暂无可播放地址",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodyMedium,
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    text = "这个地址播不了，返回换条线路再试试",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodySmall,
                )
                Spacer(Modifier.height(12.dp))
                TextButton(onClick = onBack) {
                    Text("返回换线路重试")
                }
            }
        } else {
            // v1.5.5：贴底裁剪——视频视图按真实比例撑高（高 = 宽 / 视频比例）、
            // 贴底对齐，顶部溢出由全屏父容器（即屏幕）裁掉；其余情况保持满幅。
            // SurfaceView 的画面由 SurfaceFlinger 单独合成，Compose 的 clip
            // 裁不到视频层（见 v1.5.4 四角遮罩注释），全屏时容器即屏幕、溢出
            // 在屏外，不另加 clip；字幕层见 EngineHost.setBottomCropActive。
            // v1.5.5 fix1：顺序锁死——fillMaxWidth() 必须在 aspectRatio()
            // 之前：先把宽度钉到容器宽，aspectRatio 收到的约束里
            // minWidth==maxWidth，才会落到“按 maxWidth 定尺寸”的兜底
            // 分支；调过来它收到的约束不同，会静默退回“适配进容器”、
            // 贴底失效且无任何报错，别改顺序。
            val videoModifier = if (useBottomCrop && videoAspect != null) {
                Modifier.align(Alignment.BottomCenter).fillMaxWidth().aspectRatio(videoAspect)
            } else {
                Modifier.fillMaxSize()
            }
            // v0.20.0：双引擎渲染二选一——Media3 用 PlayerView，libmpv 用 MpvVideoView（SurfaceView）；
            // key(engine) 保证切换内核时重建画面
            key(engine) {
                AndroidView(
                    factory = { ctx ->
                        if (engine == PlayerEngine.LIBMPV) {
                            EngineHost.initIfNeeded(ctx)
                            MpvVideoView(ctx).also { videoView = it }
                        } else {
                            PlayerView(ctx).apply {
                                // v0.27.7：关闭 Media3 原生控制器，走自绘统一控制层（中央播放键+底部条），
                                // 双引擎 UI 一致，之前用户反馈找不到暂停/播放
                                useController = false
                                setShowNextButton(false)
                                setShowPreviousButton(false)
                                // v1.4.9：建画笔即按有效比例走（短剧模式强制裁剪），
                                // 不先写死 FIT 再等应用效应纠正；换内核重建后仍是裁剪。
                                // v1.5.5：与档位应用效应共用 appliedResizeIdx，两处同步。
                                resizeMode = RESIZE_MODES[appliedResizeIdx].first
                                layoutParams = ViewGroup.LayoutParams(
                                    ViewGroup.LayoutParams.MATCH_PARENT,
                                    ViewGroup.LayoutParams.MATCH_PARENT,
                                )
                            }.also { neu ->
                                // v0.294.42：全屏↔小窗跨页时用进程级 currentPlayerView + switchTargetView，
                                // 避免旧页 onRelease setPlayer(null) 清掉新页刚接上的画面
                                val pl = PlayerManager.player
                                val prev = PlayerManager.currentPlayerView
                                if (pl != null && prev != null && prev !== neu) {
                                    PlayerView.switchTargetView(pl, prev, neu)
                                } else {
                                    neu.player = pl
                                }
                                PlayerManager.currentPlayerView = neu
                                playerView = neu
                                videoView = neu
                            }
                        }
                    },
                    onRelease = { v ->
                        // v0.294.42：只有仍是「当前画面」时才摘；已被 switchTargetView 交给新视图则不动
                        if (v is PlayerView) {
                            if (PlayerManager.currentPlayerView === v) {
                                v.player = null
                                PlayerManager.currentPlayerView = null
                            }
                            if (playerView === v) playerView = null
                        }
                    },
                    modifier = videoModifier,
                )
                // v0.109.0 A2：播放中屏幕常亮（keepScreenOn=true），暂停/切内核/退出时恢复 false，
                // 否则视频播放时按系统息屏设置熄屏；key videoView 保证切内核时先清旧画面再置新画面
                DisposableEffect(isPlaying, videoView) {
                    val v = videoView
                    v?.keepScreenOn = isPlaying
                    onDispose { v?.keepScreenOn = false }
                }
            }
            // v0.54：弹幕覆盖层（视频画面之上，手势层之下）
            // v0.272.0（T9）：暂停时帧时钟停转，传 isPlaying 进去。
            com.movieshell.player.danmaku.DanmakuOverlay(
                danmakus = danmakuList,
                positionMs = EngineHost.currentPosition(),
                enabled = danmakuEnabled && !playUrl.isBlank(),
                isPlaying = isPlaying,
                modifier = Modifier.fillMaxSize(),
            )
        }
        // v1.5.4 fix（TA P0）：视频四角圆角——两引擎都是 SurfaceView（Media3 的
        // PlayerView 默认 surface_view、libmpv 的 MpvVideoView : SurfaceView），画面由
        // SurfaceFlinger 单独合成，Compose 的 .clip 裁不到视频层。在视频之上叠一层
        // 四角遮罩：只画圆角之外的四个角落（EvenOdd），颜色与容器底色一致；Compose
        // 浮层本身已被外层 clip 裁圆，不会被遮住。只在嵌入 16:9 裁角分支生效。
        if (embedded && !isFullscreen && cfgOrientation != Configuration.ORIENTATION_LANDSCAPE) {
            Box(
                Modifier
                    .matchParentSize()
                    .drawBehind {
                        val r = NeonGlass.CardRadius.toPx()
                        val cornerPath = Path().apply {
                            addRect(Rect(Offset.Zero, size))
                            addRoundRect(RoundRect(Rect(Offset.Zero, size), CornerRadius(r, r)))
                            fillType = PathFillType.EvenOdd
                        }
                        drawPath(cornerPath, backgroundSeed ?: Color.Black)
                    },
            )
        }

        frozenFrame?.let { bmp ->
            androidx.compose.foundation.Image(
                bitmap = bmp,
                contentDescription = null,
                contentScale = androidx.compose.ui.layout.ContentScale.Fit,
                modifier = Modifier.fillMaxSize(),
            )
            CircularProgressIndicator(
                color = Color.White.copy(alpha = 0.85f),
                strokeWidth = 3.dp,
                modifier = Modifier.align(Alignment.Center).size(36.dp),
            )
        }
        // v0.294.34：磁力播放时显示引擎实时缓冲信息（节点 / 百分比 / 速度）
        if (MagnetPlayer.isMagnet(playUrl)) {
            var magnetLive by remember { mutableStateOf("") }
            LaunchedEffect(playUrl, isPlaying) {
                if (isPlaying) { magnetLive = ""; return@LaunchedEffect }
                // v1.3.21 L2: 只在磁力尚未播出过时轮询缓冲信息——播出后
                // 用户手动暂停不是“缓冲中”，不再每秒请求 liveInfo。
                while (!liveEverPlayed) {
                    magnetLive = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                        MagnetRemote.liveInfo(context)
                    }
                    kotlinx.coroutines.delay(1000)
                }
                magnetLive = ""
            }
            if (magnetLive.isNotBlank() && !isPlaying) {
                Text(
                    magnetLive,
                    color = Color.White,
                    fontSize = 13.sp,
                    modifier = Modifier.align(Alignment.Center).padding(top = 72.dp)
                        .background(Color.Black.copy(alpha = 0.5f), RoundedCornerShape(6.dp))
                        .padding(horizontal = 10.dp, vertical = 4.dp),
                )
            }
        }
        // v0.19.0：画中画时只留播放画面，全部自绘 UI 隐藏
        if (!uiVm.pipMode) {
        // 手势层：左右滑动=±10 秒快进/快退；左半屏上下=亮度；右半屏上下=音量。
        // v0.27.7：轻点切换自绘控制层显隐（Media3 原生控制器已关闭，不再透传）。
        Box(
            Modifier
                .fillMaxSize()
                .pointerInput(Unit) {
                    // v1.5.11：双击三区 seek——第一次轻点先等 300ms 看有没有
                    // 第二击（有则按区快退/快进/播停，无则按旧逻辑切控制层），
                    // 300ms 内的第二击直接消费，不再切控制层。
                    var lastTapUpTime = 0L
                    var pendingTapJob: Job? = null
                    awaitEachGesture {
                        val down = awaitFirstDown()
                        // v1.5.11 fix1（WorkBuddy P2-1）：新一手势一开始就取消上一击
                        // 挂起的控制栏切换——否则 300ms 内接着横滑/长按，job 会在
                        // 手势中途翻控制栏。双击判定只看 lastTapUpTime，不受影响。
                        pendingTapJob?.cancel()
                        pendingTapJob = null
                        var mode = 0 // 0=未定 1=水平 2=垂直
                        // v0.21.0：400ms 内无滑动视为长按 → 3x 快放，松手恢复原倍速
                        var longPressed = false
                        val slopChange = try {
                            withTimeout(LONG_PRESS_MS) {
                                awaitTouchSlopOrCancellation(down.id) { change, _ ->
                                    val dx = change.position.x - down.position.x
                                    val dy = change.position.y - down.position.y
                                    mode = if (abs(dx) > abs(dy)) 1 else 2
                                }
                            }
                        } catch (e: TimeoutCancellationException) {
                            longPressed = true
                            null
                        }
                        if (longPressed) {
                            if (playUrl.isNotBlank()) {
                                // v0.294.21：长按 = 3 倍速；按住不放左右拖 = 跳进度（右进左退），
                                // 进度条与时间跟手，松手才真正 seek，并恢复原倍速
                                EngineHost.setPlaybackSpeed(PlayerGestureMath.BOOST_SPEED)
                                try {
                                    uiVm.gestureHint = "3X 快进中 ▶▶  左右拖动调进度" // ▶▶ 是排版符号，豁免（1.4.32 TA 审码）
                                    val startMs = EngineHost.currentPosition()
                                    val durMs = EngineHost.duration()
                                    val slopPx = viewConfiguration.touchSlop * 2
                                    var dragging = false
                                    var target = startMs
                                    while (true) {
                                        val event = awaitPointerEvent()
                                        val c = event.changes.firstOrNull { it.id == down.id }
                                        c?.consume()
                                        if (c == null || !c.pressed) break
                                        val dx = c.position.x - down.position.x
                                        if (!dragging && abs(dx) > slopPx && !isLive) {
                                            dragging = true
                                            uiVm.controlsVisible = true
                                        }
                                        if (dragging) {
                                            target = PlayerGestureMath.scrubTarget(startMs, dx, size.width.toFloat(), durMs)
                                            uiVm.gestureScrubMs = target
                                            uiVm.gestureHint = PlayerGestureMath.scrubHint(startMs, target, durMs)
                                        }
                                    }
                                    if (dragging) EngineHost.seekTo(target)
                                } finally {
                                    // v1.3.21 M10: pointerInput 取消（切集/退页/旋转）
                                    // 也要恢复原倍速，否则下次播放仍钉在 3x。
                                    uiVm.gestureScrubMs = null
                                    EngineHost.setPlaybackSpeed(SPEEDS[speedIndex])
                                    uiVm.gestureHint = null
                                }
                            }
                            // v1.5.11 fix1（TA P2-1）：非 tap 手势结束清双击状态——
                            // 否则“轻点 → 300ms 内长按 → 再轻点”会拿第一击的旧
                            // 时间戳被 isDoubleTap 误判为双击而 seek（长按本身
                            // 400ms 才触发、窗口其实已过，这里是显式兜底）。
                            lastTapUpTime = 0L
                            return@awaitEachGesture
                        }
                        if (slopChange == null || mode == 0) {
                            // v0.27.7：轻点切换自绘控制层显隐（Media3 原生控制器已关闭）
                            // v0.40.0：锁定时轻点不切换控制层（防误触，只留解锁按钮）
                            // 覆盖层已认领上滑切集时不切换：覆盖层先消费竖滑，手势层
                            // 的 slop 随即失败，若照旧切换会把控制栏藏掉、覆盖层随
                            // 控制栏消失而中途解散，切集流产。
                            // v1.5.11：双击三区 seek——300ms 内的第二击按区处理，
                            // 不切控制层；第一击先挂起，等超时窗过了再切控制层。
                            if (!swipeNextOverlayClaimed && !uiVm.locked) {
                                val now = SystemClock.uptimeMillis()
                                if (PlayerGestureMath.isDoubleTap(now, lastTapUpTime)) {
                                    pendingTapJob?.cancel()
                                    pendingTapJob = null
                                    lastTapUpTime = 0L
                                    val zone = PlayerGestureMath.doubleTapZone(down.position.x, size.width.toFloat())
                                    when (zone) {
                                        PlayerGestureMath.DoubleTapZone.LEFT,
                                        PlayerGestureMath.DoubleTapZone.RIGHT -> {
                                            if (!isLive && playUrl.isNotBlank()) {
                                                val target = PlayerGestureMath.doubleTapSeekTarget(
                                                    EngineHost.currentPosition(),
                                                    EngineHost.duration(),
                                                    zone,
                                                )
                                                if (target != null) {
                                                    EngineHost.seekTo(target)
                                                    uiVm.gestureHint =
                                                        if (zone == PlayerGestureMath.DoubleTapZone.LEFT) "« 快退 10 秒" else "快进 10 秒 »"
                                                }
                                            }
                                        }
                                        PlayerGestureMath.DoubleTapZone.CENTER -> {
                                            if (playUrl.isNotBlank()) {
                                                val wasPlaying = EngineHost.isPlayingNow()
                                                EngineHost.togglePlayPause()
                                                uiVm.gestureHint = if (wasPlaying) "已暂停" else "开始播放"
                                            }
                                        }
                                    }
                                } else {
                                    lastTapUpTime = now
                                    pendingTapJob?.cancel()
                                    // v1.5.11 fix2：awaitEachGesture 是受限作用域，
                                    // 裸 launch/delay 编不过，改走外层 scope。
                                    pendingTapJob = scope.launch {
                                        delay(PlayerGestureMath.DOUBLE_TAP_TIMEOUT_MS)
                                        if (!swipeNextOverlayClaimed && !uiVm.locked) {
                                            uiVm.controlsVisible = !uiVm.controlsVisible
                                        }
                                    }
                                }
                            }
                            return@awaitEachGesture
                        }
                        // v1.5.11 fix1（TA P2-1）：一旦确认是滑动（非 tap），清双击
                        // 状态——否则“轻点 → 300ms 内极速横滑 → 再轻点”会拿第一击
                        // 的旧时间戳被 isDoubleTap 误判为双击而 seek。
                        lastTapUpTime = 0L
                        var last = slopChange.position
                        var accX = 0f
                        var accY = 0f
                        val leftHalf = down.position.x < size.width / 2
                        // v0.256.0：竖屏全屏底部上滑切下一集——只认独立播放页竖屏、
                        // 非直播、有下一集、起点在底部 140dp 内；该区域手势不再
                        // 走亮度/音量分支，起点区域本身就是区分依据，不再另设
                        // 速度阈值（慢拖 100dp 松手也是明确意图，速度门槛只会
                        // 让慢拖用户觉得“滑了没反应”）。
                        // v0.294.25：竖屏全屏（含详情页全屏）下方 40% 上滑下一集/下滑上一集；
                        // 上方区域左亮度右音量不变
                        val epCount = PlaySession.currentLine()?.episodes?.size ?: 0
                        val swipeNextCandidate = !isLive && !uiVm.locked && epCount > 1 &&
                            cfgOrientation == Configuration.ORIENTATION_PORTRAIT &&
                            EpisodeSwipe.isPortraitFullscreen(true, size.width, size.height) &&
                            EpisodeSwipe.inZone(down.position.y, size.height)
                        val intent0 = if (slopChange.position.y < down.position.y) 1 else -1
                        var swipeUpPx = 0f
                        val swipeThresholdPx = 80.dp.toPx()
                        do {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull { it.id == down.id }
                                ?: break
                            val dx = change.position.x - last.x
                            val dy = change.position.y - last.y
                            last = change.position
                            when (mode) {
                                1 -> {
                                    // v1.3.21 M9: 直播禁横滑快进——长按拖动已有 !isLive
                                    // 守卫，普通横滑没有；直播只给提示，不 seekTo。
                                    if (isLive) {
                                        uiVm.gestureHint = "直播不支持快进"
                                    } else {
                                        accX += dx
                                        if (abs(accX) >= SEEK_STEP_PX) {
                                            val dir = if (accX > 0) 1 else -1
                                            accX = 0f
                                            // v0.20.0：走 EngineHost，双引擎统一
                                            val end = EngineHost.duration().takeIf { it > 0 } ?: Long.MAX_VALUE
                                            EngineHost.seekTo(
                                                (EngineHost.currentPosition() + dir * 10_000L)
                                                    .coerceIn(0L, end)
                                            )
                                            uiVm.gestureHint =
                                                if (dir > 0) "快进 10 秒 »" else "« 快退 10 秒" // »/« 是排版符号，豁免（1.4.32 TA 审码）
                                        }
                                    }
                                }
                                2 -> {
                                    if (swipeNextCandidate) {
                                        // 净上滑距离（起点 y 减当前 y）；先上后下会
                                        // 抵消，不到阈值松手回弹，提示只说意图，
                                        // 不在拖动中切集。
                                        swipeUpPx = down.position.y - last.y
                                        val dd = EpisodeSwipe.direction(-swipeUpPx, swipeThresholdPx)
                                        uiVm.gestureHint = EpisodeSwipe.hint(if (dd != 0) dd else intent0,
                                            PlaySession.episodeIndex, epCount, dd != 0)
                                    } else {
                                        accY += dy
                                        if (abs(accY) >= ADJUST_STEP_PX) {
                                            val up = accY < 0
                                            accY = 0f
                                            uiVm.gestureHint = if (leftHalf) {
                                                val pct = adjustBrightness(context, up)
                                                if (pct >= 0) "亮度 $pct%" else null
                                            } else {
                                                val pct = adjustVolume(context, up)
                                                if (pct >= 0) "音量 $pct%" else null
                                            }
                                        }
                                    }
                                }
                            }
                            change.consume()
                        } while (change.pressed)
                        // v0.256.0：上滑切集只在松手时判定一次——达到阈值走
                        // 现有 switchEpisode（保存当前进度、不套用到下一集
                        // 由 switchEpisode/起播链路处理），不到阈值只清提示
                        // 回弹，不切集；同一次拖动绝不触发两次。
                        if (mode == 2 && swipeNextCandidate) {
                            uiVm.gestureHint = null
                            val dd = EpisodeSwipe.direction(-swipeUpPx, swipeThresholdPx)
                            val t = EpisodeSwipe.target(dd, PlaySession.episodeIndex, epCount)
                            if (t != null) swipeToEpisode(t)
                            else if (dd != 0) AppToast.show(context, EpisodeSwipe.hint(dd, PlaySession.episodeIndex, epCount, false), long = false)
                        }
                    }
                },
        )

        // 手势指示条：中央临时小胶囊（半透明黑底 + 12sp 白字）
        uiVm.gestureHint?.let { hint ->
            Box(
                modifier = Modifier
                    .align(Alignment.Center)
                    .background(
                        Color.Black.copy(alpha = 0.55f),
                        RoundedCornerShape(V5.CornerMd),
                    )
                    // v0.294.21：指示胶囊收小
                    .padding(horizontal = 14.dp, vertical = 8.dp),
            ) {
                Text(hint, color = Color.White, style = MaterialTheme.typography.bodySmall)
            }
        }

        // v0.27.7：播放中 4 秒无操作自动隐藏控制层（暂停时保持显示）
        // v0.40.0：锁定时不自动隐藏（解锁按钮常显）
        // v1.5.4 fix（TA P1-2）：倍速菜单打开时不自动隐藏——菜单是挂在控制栏里的
        // Popup，栏一走菜单跟着销毁，但 showSpeedMenu 还残留 true，下次一点画面
        // 菜单就自己弹出来。showSpeedMenu 进 key：开菜单重启计时、关菜单重计时。
        LaunchedEffect(uiVm.controlsVisible, isPlaying, uiVm.locked, uiVm.gestureScrubMs == null, showSpeedMenu) {
            if (uiVm.controlsVisible && isPlaying && !uiVm.locked && uiVm.gestureScrubMs == null && !showSpeedMenu) {
                delay(4000)
                uiVm.controlsVisible = false
            }
        }
        // v1.5.4 fix（TA P1-2 兜底）：控制层隐藏时清掉倍速菜单状态，防残留。
        LaunchedEffect(uiVm.controlsVisible) {
            if (!uiVm.controlsVisible) showSpeedMenu = false
        }

        // v0.27.7：中央大播放键——暂停时显示；点后恢复播放并带出控制层
        // v0.40.0：锁定时隐藏（防误触）
        if (!isPlaying && playUrl.isNotBlank() && !uiVm.locked) {
            IconButton(
                onClick = {
                    EngineHost.togglePlayPause()
                    uiVm.controlsVisible = true
                },
                modifier = Modifier
                    .align(Alignment.Center)
                    .zIndex(1f)
                    // v0.292.0 V5：中央播放键 80dp、28 圆角 primaryContainer
                    .size(if (embedded) 64.dp else 80.dp)
                    // v0.294.21：半透明深色底，画面透出来
                    // v1.5.4：NEON GLASS 2.0——圆形玻璃底 + 细白光晕描边。
                    .background(Color.Black.copy(alpha = 0.42f), CircleShape)
                    .border(1.dp, Color.White.copy(alpha = 0.35f), CircleShape),
            ) {
                Icon(
                    Icons.Filled.PlayArrow,
                    contentDescription = "播放",
                    tint = Color.White.copy(alpha = 0.9f),
                    modifier = Modifier.size(40.dp),
                )
            }
        }

        // v0.40.0：顶部栏按目标界面重做——返回 + 标题 + 画中画 + 投屏 + 齿轮
        // 锁定时隐藏顶栏（只留解锁按钮防误触）
        // v0.65：加时钟（对标目标界面）
        var clockText by remember { mutableStateOf("") }
        // v1.1.19：真实画面尺寸与实测码率改走 PlayerManager 的流（尺寸变化即推，
        // 不再 10 秒轮询）；时钟仍 10 秒一刷。
        val realVideoSize by PlayerManager.videoSize.collectAsState()
        val bitrateBps by PlayerManager.bitrateEstimate.collectAsState()
        LaunchedEffect(uiVm.controlsVisible) {
            if (!uiVm.controlsVisible) return@LaunchedEffect
            while (true) {
                clockText = java.text.SimpleDateFormat("HH:mm", Locale.getDefault())
                    .format(java.util.Date())
                kotlinx.coroutines.delay(10_000)
            }
        }
        if (uiVm.controlsVisible && !uiVm.locked) {
            Column(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    // v0.123.0：控制层显式置于手势层之上（zIndex 分层），防横屏时 tap 被
                    // 全屏手势层会话抢走、按钮点了没反应（用户反馈横屏返回/暂停失效）
                    .zIndex(1f)
                    .let { if (embedded) it else it.statusBarsPadding() }
                    // v0.292.0 V5：顶栏改上→下渐隐遮罩（黑 62% → 透明），不再整条实黑
                    .background(Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.62f), Color.Transparent))),
            ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    // v0.69.1：嵌入模式收窄上下黑边——顶栏只留一行，纵向 padding 置 0
                    .padding(horizontal = 4.dp, vertical = if (embedded) 0.dp else 2.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                RoundControlButton(
                    icon = Icons.AutoMirrored.Filled.ArrowBack,
                    desc = "返回",
                    // v1.5.4：NEON GLASS 2.0——返回键玻璃圆底（B 图左上圆钮）。
                    modifier = Modifier
                        .background(Color.Black.copy(alpha = 0.35f), CircleShape)
                        .border(1.dp, Color.White.copy(alpha = 0.25f), CircleShape),
                    onClick = {
                        // v1.4.9：短剧模式开着时顶栏返回＝关模式，不要只收全屏
                        // （只收全屏会触发全屏守卫立刻再进全屏，闪一下）。
                        if (shortDramaMode) {
                            exitShortDramaMode()
                        } else if (embedded && isLive &&
                            cfgOrientation == Configuration.ORIENTATION_LANDSCAPE
                        ) {
                            toggleEmbeddedLandscape()
                        } else {
                            onBack()
                        }
                    },
                )
                Text(
                    text = title,
                    color = Color.White,
                    style = MaterialTheme.typography.bodyLarge,
                    maxLines = 1,
                    softWrap = false,
                    // v0.255.0：标题超长跑马灯（basicMarquee 只在溢出时滚，短标题不动；
                    // weight 在顶栏 Row 里有明确宽度，溢出判断才准）
                    modifier = Modifier.weight(1f).basicMarquee(),
                )
                // v1.3.32：顶栏右侧一整条细边小胶囊——清晰度小字 + 网速 + 时钟 + 图标放一起；
                // “1920×1080”字样去掉（嵌入行与全屏分辨率行一并删），1080P 不再是单独大药丸。
                // 清晰度按真实流尺寸定（拿不到时退线路名推测）；点它轮换到下一条线路，
                // 同集重播；只有一条线路时只提示，不做假切换。直播没有线路概念，不显示。
                // v0.24.0：直播角标（v0.27.0：柔和错误色胶囊）
                if (isLive) {
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = MaterialTheme.colorScheme.errorContainer,
                    ) {
                        Text(
                            text = "直播",
                            // v0.292.0 V5：直播角标 errorContainer / onErrorContainer（M3 配对色，对比度有保证）
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                        )
                    }
                    Spacer(Modifier.width(4.dp))
                }
                Row(
                    modifier = Modifier
                        .height(28.dp)
                        .clip(RoundedCornerShape(50))
                        .background(Color.Black.copy(alpha = 0.4f))
                        .border(1.dp, Color.White.copy(alpha = 0.25f), RoundedCornerShape(50))
                        .padding(horizontal = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (!isLive) {
                        val lineName = PlaySession.currentLine()?.name
                        val quality = VideoQuality.label(
                            realVideoSize?.width ?: 0, realVideoSize?.height ?: 0, lineName,
                        )
                        Box(
                            modifier = Modifier
                                .clickable {
                                    val lines = PlaySession.lines
                                    if (lines.size <= 1) {
                                        AppToast.show(context, "当前只有一条线路", long = false)
                                    } else {
                                        val next = (PlaySession.lineIndex + 1) % lines.size
                                        val nextName = lines[next].name
                                        switchEpisode(next, PlaySession.episodeIndex)
                                        val nextQ = VideoQuality.parseLineHint(nextName) ?: "自动"
                                        AppToast.show(context, "已切换到「$nextName」线路 · $nextQ", long = false)
                                    }
                                }
                                .padding(horizontal = 2.dp, vertical = 4.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = quality,
                                color = Color.White,
                                style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp),
                                maxLines = 1,
                            )
                        }
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = VideoQuality.bitrateText(bitrateBps),
                            color = Color.White.copy(alpha = 0.7f),
                            style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp),
                            maxLines = 1,
                        )
                        Spacer(Modifier.width(6.dp))
                    }
                    // v0.65：时钟（对标目标界面右上角时间）
                    if (clockText.isNotBlank()) {
                        Text(
                            text = clockText,
                            color = Color.White,
                            style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp),
                            maxLines = 1,
                        )
                        Spacer(Modifier.width(6.dp))
                    }
                    // F1：投屏是占位按钮（v0.40.0 起只弹“开发中”），未实现前隐藏，
                    // 不占顶栏位置；真要做时接 DLNA 或 Cast 再加回。
                    // 画中画
                    CapsuleIconButton(
                        icon = Icons.Filled.PictureInPictureAlt,
                        desc = "画中画",
                        onClick = { enterPip(context) },
                    )
                    // v0.121.0：嵌入模式横屏入口——用户反馈详情页"没有切横屏的按钮"（底栏全屏键
                    // 在窄屏上会被挤出可视区）。点播跳独立播放页，直播原地旋转（与底栏逻辑一致）。
                    // v0.264.0：顶栏是切屏，不是全屏——嵌入点播与直播都只原地翻转，
                    // 不跳页；嵌入点播原地横屏的容器问题由 DetailScreen 横屏分支处理
                    // （横屏时嵌入容器改 fillMaxSize、不再套 16:9 + 滚动偏移）。
                    if (embedded) {
                        CapsuleIconButton(
                            icon = Icons.Filled.ScreenRotation,
                            desc = "切屏",
                            onClick = { toggleEmbeddedLandscape() },
                        )
                    } else {
                        // v0.264.0：独立页顶栏补切屏按钮——旋转图标、按方向给目标文案，
                        // 只调 toggleOrientation()，不跳页、不退出全屏。
                        CapsuleIconButton(
                            icon = Icons.Filled.ScreenRotation,
                            desc = if (cfgOrientation == Configuration.ORIENTATION_LANDSCAPE) "切换竖屏" else "切换横屏",
                            onClick = { toggleOrientation() },
                        )
                    }
                    // v0.259.0：三个点菜单整体删除，改成信息 + 追剧开关 + 齿轮；
                    // 追剧开关紧邻齿轮左侧，齿轮点开底部页（六组），信息点开简介弹窗。
                    // 音轨选择在齿轮页轨道组里（多音轨时出选项，单音轨明示）；
                    // 片头/片尾在齿轮播放组里用跳过设置管理，不在顶栏单独造开关。
                    CapsuleIconButton(
                        icon = Icons.Filled.Info,
                        desc = "简介",
                        onClick = { uiVm.showInfoDialog = true },
                    )
                    if (!isLive && followPlayerKey != null && vodId != null) {
                        CapsuleIconButton(
                            icon = if (playerFollowing) Icons.Filled.PlaylistAddCheck
                            else Icons.Filled.PlaylistAdd,
                            desc = if (playerFollowing) "已追剧" else "追剧",
                            tint = if (playerFollowing) MediaProgressFill else Color.White,
                            onClick = {
                                val key = followPlayerKey
                                val id = vodId
                                scope.launch {
                                    if (playerFollowing) {
                                        if (FollowStore.unfollow(context, FollowStore.idOf(key, id))) {
                                            AppToast.show(context, "已取消追剧", long = false)
                                        } else {
                                            AppToast.show(context, "取消追剧失败，请重试", long = false)
                                        }
                                    } else {
                                        // 封面为空是允许的：FollowStore.follow 会保留库内已有封面，
                                        // 全新记录无封面时下次进详情页由详情加载回填，不编造封面。
                                        val ok = FollowStore.follow(
                                            context,
                                            FollowItem(
                                                id = FollowStore.idOf(key, id),
                                                vodId = id,
                                                name = title,
                                                pic = "",
                                                sourceType = playSourceType,
                                                sourceKey = key,
                                                episodeCount = PlaySession.lines.sumOf { it.episodes.size },
                                            ),
                                        )
                                        AppToast.show(
                                            context,
                                            if (ok) "已追剧，有更新会提醒你" else "追剧失败，请重试",
                                            long = false,
                                        )
                                    }
                                }
                            },
                        )
                    }
                    // v0.261.0：横屏不需要齿轮按钮——常用功能已在横屏底栏，
                    // 不常用的回竖屏点齿轮调；竖屏才显示齿轮。
                    if (cfgOrientation != Configuration.ORIENTATION_LANDSCAPE) {
                        CapsuleIconButton(
                            icon = Icons.Filled.Settings,
                            desc = "设置",
                            onClick = { uiVm.showGearSheet = true },
                        )
                    }
                }
            }
            } // Column：顶栏区
        } // if (uiVm.controlsVisible && !uiVm.locked)：顶部栏

        // v1.4.6 A1.1：首屏分段诊断浮层——贴顶栏下方右上角；不跟随控制层自动隐藏，
        // 只在开关开且本次 Attempt 已有数据时出现（组件内部再判）；点本体折叠，点 × 关闭。
        // 顶栏高约 30dp（嵌入）/ 状态栏 + 约 56dp（独立页），按嵌入与否取对应偏移。
        FirstScreenTraceOverlay(
            snapshot = diagSnapshot,
            modifier = Modifier
                .align(Alignment.TopEnd)
                .let { if (embedded) it.padding(top = 30.dp) else it.statusBarsPadding().padding(top = 56.dp) },
        )

        // v0.40.0：悬浮按钮——锁定 + 截图（目标界面：圆形半透明黑底）
        // v0.65：移到右侧（对标目标界面）
        // 锁定时只显示解锁按钮（常显，不跟随控制层自动隐藏）
        if (uiVm.locked) {
            RoundControlButton(
                icon = Icons.Filled.LockOpen,
                desc = "解锁",
                onClick = {
                    uiVm.locked = false
                    uiVm.controlsVisible = true
                },
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .zIndex(1f)
                    .padding(end = 16.dp),
            )
        } else if (uiVm.controlsVisible) {
            Column(
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .zIndex(1f)
                    .padding(end = 16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                RoundControlButton(
                    icon = Icons.Filled.Lock,
                    desc = "锁定",
                    onClick = { uiVm.locked = true },
                )
                RoundControlButton(
                    icon = Icons.Filled.CameraAlt,
                    desc = "截图",
                    onClick = {
                        scope.launch {
                            // v0.261.0：相机闪退根因——原来在 Dispatchers.IO 里调
                            // EngineHost.currentPosition()，Media3 Player 要求主线程访问，
                            // 抛 IllegalStateException: Player is accessed on the wrong thread
                            //（DefaultDispatcher-worker-5）。先在主线程取进度，再切 IO 只做落盘。
                            val pos = EngineHost.currentPosition()
                            val file = runCatching {
                                withContext(Dispatchers.IO) {
                                    EngineHost.screenshot(
                                        context, title, playUrl, lastHeaders, pos,
                                    )
                                }
                            }.getOrNull()
                            AppToast.show(context, if (file != null) "截图已保存：${file.name}" else "截图失败", long = false)
                        }
                    },
                )
            }
        }

        // v0.27.0：播放错误提示走柔和错误色，不用刺眼红
        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 96.dp),
            snackbar = { data ->
                Snackbar(
                    snackbarData = data,
                    shape = RoundedCornerShape(V5.CornerMd),
                    containerColor = MaterialTheme.colorScheme.surface,
                    contentColor = MaterialTheme.colorScheme.error,
                    actionColor = MaterialTheme.colorScheme.primary,
                )
            },
        )

        // v0.27.7：双引擎统一底部控制条（播放/暂停 + 进度拖动 + 横竖屏切换）。
        // 之前只有 libmpv 有自绘条，Media3 靠原生控制器；用户反馈找不到暂停/播放，
        // 现关闭原生控制器，双引擎共用这一套。轮询放条件外，显隐切换不丢进度。
        var pos by remember { mutableLongStateOf(0L) }
        var dur by remember { mutableLongStateOf(0L) }
        var scrubbing by remember { mutableStateOf(false) }
        var scrubPos by remember { mutableLongStateOf(0L) }
        // v1.4.33 M1：连续播稳的轮询次数（40×500ms=20s 才算播稳，见下方轮询块）。
        var playTicks by remember { mutableIntStateOf(0) }
        // v1.4.33 TA 复核 1b：上一次轮询读到的位置（毫秒），播稳计数看增量。
        var lastPos by remember { mutableLongStateOf(0L) }
        LaunchedEffect(engine, playUrl) {
            while (true) {
                delay(500)
                isPlaying = EngineHost.isPlayingNow()
                // v1.4.9：首次真正播出即记 liveEverPlayed（8 秒无画面守卫用），
                // 直播同时调一次 onLiveFirstPlayed（直播页清本会话失败标记）。
                if (isPlaying && !liveEverPlayed) {
                    liveEverPlayed = true
                    if (isLive) onLiveFirstPlayed?.invoke()
                }
                // v1.4.33 M1：连续播稳 20 秒才清会话——isPlaying 只代表已进入
                // READY，不等于播稳了；目标源播几秒又挂（限速/分片 403）时不
                // 清会话，否则下次失败重开会话、已试源全部回候选，3 跳上限
                // 被绕过。断点续播第一帧 pos 就 >15s，不能用 pos 绝对值判播稳。
                // TA 复核 1b：libmpv 下 isPlaying 卡住也不变 false（paused 只在
                // 用户暂停/EOF/异常时置位，缓冲或卡住不置 false），光数
                // isPlaying 会把卡 20 秒误判成播稳。改看位置是否在推进：
                // 每 500ms 读一次位置，只有 isPlaying 且位置前进（增量 <2s，
                // 过滤 seek 跳变）才计数，否则清零。断点续播第一帧 pos 大
                // 不受影响（看增量不看绝对值）。
                val p = EngineHost.currentPosition()
                val advancing = isPlaying && !isLive && p > lastPos && p - lastPos < 2000
                if (advancing) playTicks++ else playTicks = 0
                lastPos = p
                if (playTicks >= 40) {
                    // TA 复核 1a：只认“本轮链还在”（hops>0），不比片名/集数——
                    // 跨站改名或集数被限定后 clearIfActiveFor 逐字比对不上。
                    CrossSourceResume.clearIfChainActive()
                    playTicks = 0
                }
                if (!scrubbing) pos = p
                dur = EngineHost.duration()
            }
        }
        // v0.40.0：底部控制条按目标界面重做——两行式：进度行 + 控制行
        // 锁定时隐藏（只留解锁按钮）
        if (playUrl.isNotBlank() && uiVm.controlsVisible && !uiVm.locked) {
            Column(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .zIndex(1f)
                    .fillMaxWidth()
                    // v0.84.0：半透明，少遮挡画面；用户反馈再调低一点
                    // v0.292.0 V5：底栏改下→上渐隐遮罩（透明 → 黑 60%）
                    // v1.5.4 fix（TA P1-5）：嵌入分支里玻璃栏（scrim 0.55）叠在 60% 黑渐变
                    // 上合成约 82% 黑，玻璃效果没了——该分支渐变降到 0.25f，让玻璃栏自己
                    // 压暗；全屏/直播分支保持 0.6f 不动。
                    .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = if (embedded && !isFullscreen && !isLive) 0.25f else 0.6f))))
                    // v0.69.1：嵌入模式收窄底部黑边
                    .padding(horizontal = 12.dp, vertical = if (embedded) 0.dp else 2.dp),
            ) {
                // v1.2.13：Emby 章节跳过——当前进度落在片头/片尾章节内时，进度行上方出跳过按钮
                // （实底 primary 色，视频上对比度够；不挡下面的弹幕/倍速等控件；底栏底边锚定，
                // 按钮出现只向上扩展，进度行与控制行不动）。淡入展开进场不闪；点按立即 seek 并
                // 当场消失（dismissedTarget 记下已点的目标，500ms 轮询到新进度前不再冒出来）。
                val embyChapters = remember { PlaySession.chapters }
                val skipTarget = if (!isLive && embyChapters.isNotEmpty() && dur > 0L) {
                    EmbyApi.findSkipTarget(embyChapters, if (scrubbing) scrubPos else pos, dur)
                } else {
                    null
                }
                var dismissedTarget by remember { mutableStateOf<EmbyApi.SkipTarget?>(null) }
                LaunchedEffect(skipTarget) {
                    if (skipTarget != dismissedTarget) dismissedTarget = null
                }
                val visibleTarget = if (skipTarget != null && skipTarget != dismissedTarget) skipTarget else null
                AnimatedVisibility(
                    visible = visibleTarget != null,
                    enter = fadeIn(tween(200)) + expandVertically(tween(200)),
                    exit = ExitTransition.None,
                ) {
                    val target = visibleTarget ?: return@AnimatedVisibility
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End,
                    ) {
                        AppButton(
                            text = target.label,
                            onClick = {
                                dismissedTarget = target
                                EngineHost.seekTo(target.seekToMs)
                            },
                            variant = AppButtonVariant.Primary,
                        )
                    }
                }
                // 第一行：当前时间 + 进度条 + 总时长；v0.86.0：直播没有进度可言，直接隐藏
                // v1.1.19：单行控制时这行隐藏，进度条改放单行控制行里。
                if (!isLive && !(embedded && !isFullscreen)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = fmtTime(uiVm.gestureScrubMs ?: if (scrubbing) scrubPos else pos),
                        color = Color.White,
                        style = MaterialTheme.typography.bodySmall,
                    )
                    // v0.125.0：进度条抽成 PlayerSeekBar 组件（内部关掉 48dp 最小
                    // 交互高度、行高压到 28dp），进度线贴到按钮行正上方、落在视频
                    // 底边附近（用户反馈"进度条太高卡视角"）；拖动行为不变。
                    // v1.3.21 L12: 进度条走 0..1 比值——Float 存毫秒在超 4.6 小时
                    // 后丢精度，毫秒保持 Long，只在拖动换算时走比值。
                    PlayerSeekBar(
                        value = PlayerGestureMath.progressRatioMs(
                            uiVm.gestureScrubMs ?: if (scrubbing) scrubPos else pos, dur
                        ),
                        valueRange = 0f..1f,
                        onValueChange = {
                            scrubPos = PlayerGestureMath.ratioToMs(it, dur)
                            scrubbing = true
                        },
                        onValueChangeFinished = {
                            EngineHost.seekTo(scrubPos)
                            scrubbing = false
                        },
                        modifier = Modifier.weight(1f).padding(horizontal = 8.dp),
                    )
                    Text(
                        text = fmtTime(dur),
                        color = Color.White,
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
                }
                // v1.5.4：NEON GLASS 2.0（B 图）——详情页竖屏点播单行控制（用户定“一行搞定”）：
                // 时间 + 进度 + 暂停/上一集/下一集/选集/倍速/全屏全塞进悬浮玻璃栏，总高 48dp
                // （倍速胶囊外层 48dp 触摸区撑高，视觉仍 36dp）。倍速胶囊入口点选弹菜单，
                // 逻辑不变；弹幕开关与设置齿轮收到 Tab 行，见 DetailScreen.DetailTabBar。
                // 直播、全屏、独立页仍走下面原有两行式。
                if (embedded && !isFullscreen && !isLive) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(2.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .neonPlayerGlass()
                            .padding(horizontal = 8.dp),
                    ) {
                        Text(
                            // v1.1.22：用户反馈仍显大——嵌入单行时间字 11sp→10sp（全屏两行式不动）。
                            // v1.5.4 fix：单行里只留当前时间——“当前 / 总时长”在 360dp 上会把进度条
                            // 挤到只剩约 30dp，拖不动；总时长在全屏两行式里仍显示。
                            text = fmtTime(uiVm.gestureScrubMs ?: if (scrubbing) scrubPos else pos),
                            color = Color.White,
                            style = MaterialTheme.typography.bodySmall.copy(fontSize = 10.sp),
                            maxLines = 1,
                        )
                        // v1.3.21 L12: 进度条走 0..1 比值——Float 存毫秒在超 4.6 小时
                        // 后丢精度，毫秒保持 Long，只在拖动换算时走比值。
                        PlayerSeekBar(
                            value = PlayerGestureMath.progressRatioMs(
                                uiVm.gestureScrubMs ?: if (scrubbing) scrubPos else pos, dur
                            ),
                            valueRange = 0f..1f,
                            onValueChange = {
                                scrubPos = PlayerGestureMath.ratioToMs(it, dur)
                                scrubbing = true
                            },
                            onValueChangeFinished = {
                                EngineHost.seekTo(scrubPos)
                                scrubbing = false
                            },
                            modifier = Modifier.weight(1f),
                        )
                        RoundControlButton(
                            icon = if (isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                            desc = if (isPlaying) "暂停" else "播放",
                            onClick = { EngineHost.togglePlayPause() },
                            size = 36.dp,
                        )
                        // v1.5.5：320dp 窄屏隐藏上一集/下一集——两颗 36dp 钮 +
                        // 间距约 76dp 让给进度条；切集仍可走选集、片尾自动下一集
                        // 与手势，不丢入口。360dp 及以上保持原样。
                        if (!isNarrowScreen) {
                            val hasPrev = PlaySession.episodeIndex > 0
                            val hasNext = PlaySession.currentLine()?.episodes
                                ?.getOrNull(PlaySession.episodeIndex + 1) != null
                            RoundControlButton(
                                icon = Icons.Filled.SkipPrevious,
                                desc = "上一集",
                                onClick = {
                                    if (hasPrev) switchEpisode(
                                        PlaySession.lineIndex,
                                        PlaySession.episodeIndex - 1,
                                    )
                                },
                                tint = if (hasPrev) Color.White else Color.White.copy(alpha = 0.5f),
                                size = 36.dp,
                            )
                            RoundControlButton(
                                icon = Icons.Filled.SkipNext,
                                desc = "下一集",
                                onClick = {
                                    if (hasNext) switchEpisode(
                                        PlaySession.lineIndex,
                                        PlaySession.episodeIndex + 1,
                                    )
                                },
                                tint = if (hasNext) Color.White else Color.White.copy(alpha = 0.5f),
                                size = 36.dp,
                            )
                        }
                        RoundControlButton(
                            icon = Icons.Filled.List,
                            desc = "选集",
                            onClick = { uiVm.showLines = true },
                            size = 36.dp,
                        )
                        // 倍速胶囊入口：点选弹菜单（持久化、长按 3x、直播隐藏均在原逻辑里）。
                        // v1.5.4 fix（GPT P1-6）：外层 48dp 触摸区（点按接外层，顺带重置自动隐藏
                        // 计时），内层 36dp 视觉胶囊；下拉箭头省掉——360dp 上一行已很挤，
                        // 全屏分支的倍速入口同样只有“1.0X”文字。
                        Box(
                            modifier = Modifier
                                .height(48.dp)
                                .clickable {
                                    uiVm.controlsVisible = true
                                    showSpeedMenu = true
                                },
                            contentAlignment = Alignment.Center,
                        ) {
                            Box(
                                modifier = Modifier
                                    .height(36.dp)
                                    .clip(NeonGlass.PillShape)
                                    .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.18f))
                                    .border(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f), NeonGlass.PillShape)
                                    .padding(horizontal = 6.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    "${SPEEDS[speedIndex]}X",
                                    color = Color.White,
                                    style = MaterialTheme.typography.bodyMedium,
                                )
                                SpeedPickerMenu(
                                    expanded = showSpeedMenu,
                                    current = SPEEDS[speedIndex],
                                    onDismiss = { showSpeedMenu = false },
                                    onPick = { v ->
                                        showSpeedMenu = false
                                        applySpeed(v)
                                    },
                                )
                            }
                        }
                        // v1.3.33：投屏未实现，底栏投屏按钮隐藏（顶栏已按“未实现前
                        // 隐藏”处理，底栏保持一致）；DLNA/Cast 真接好后再加回。
                        RoundControlButton(
                            icon = Icons.Filled.Fullscreen,
                            desc = "全屏",
                            onClick = { goFullscreenOnly() },
                            size = 36.dp,
                        )
                    }
                }
                // 第二行：暂停 + 上一集/下一集 + 倍速 + 选集 + 自动 + 引擎 + 全屏（固定右端）
                // v0.255.0：外层不滚动、左区可滚动、右区只放全屏——v0.221 的整行
                // 横向滚动 + Spacer(weight) 结构在窄屏上把全屏推出屏外（得横滑才
                // 找得到），且 weight 在滚动容器里剩余空间分配不可靠，正是小窗
                // 切全屏回来图标看着变形的嫌疑点；顺序播放/自动/引擎收进顶部
                // 更多菜单，底部只留高频项，全屏 36dp 图标 20dp 全程固定尺寸。
                // v1.1.19：单行控制时（详情页竖屏点播）下面这行整行隐藏，改走上面
                // 的单行控制行；直播/全屏/独立页仍走这里。
                if (!(embedded && !isFullscreen && !isLive)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    // v1.5.4：NEON GLASS 2.0——全屏/独立页/直播的控制行同样包进悬浮玻璃栏。
                    modifier = Modifier
                        .fillMaxWidth()
                        .neonPlayerGlass()
                        .padding(horizontal = 8.dp, vertical = 2.dp),
                ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f).horizontalScroll(rememberScrollState()),
                ) {
                    RoundControlButton(
                        icon = if (isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                        desc = if (isPlaying) "暂停" else "播放",
                        onClick = { EngineHost.togglePlayPause() },
                        size = 36.dp,
                    )
                    // v0.228.0：第二行时间文本删掉——进度行已有当前/总时长，
                    // 重复占约 80dp，正是尾巴（自动、引擎、全屏）被推出屏外的
                    // 主因之一；嵌入与直播本来就不显示它。
                    if (!isLive) {
                        val hasPrev = PlaySession.episodeIndex > 0
                        val hasNext = PlaySession.currentLine()?.episodes
                            ?.getOrNull(PlaySession.episodeIndex + 1) != null
                        RoundControlButton(
                            icon = Icons.Filled.SkipPrevious,
                            desc = "上一集",
                            onClick = {
                                if (hasPrev) switchEpisode(
                                    PlaySession.lineIndex,
                                    PlaySession.episodeIndex - 1,
                                )
                            },
                            tint = if (hasPrev) Color.White else Color.White.copy(alpha = 0.5f), // v1.2.14 E片：禁用上一集图标 0.3 黑底只有约 2.6:1，改 0.5（约 5.3:1），仍明显暗于启用态
                            size = 36.dp,
                        )
                        RoundControlButton(
                            icon = Icons.Filled.SkipNext,
                            desc = "下一集",
                            onClick = {
                                if (hasNext) switchEpisode(
                                    PlaySession.lineIndex,
                                    PlaySession.episodeIndex + 1,
                                )
                            },
                            tint = if (hasNext) Color.White else Color.White.copy(alpha = 0.5f), // v1.2.14 E片：禁用下一集图标 0.3 黑底只有约 2.6:1，改 0.5（约 5.3:1），仍明显暗于启用态
                            size = 36.dp,
                        )
                    }
                    // v0.121.0：直播隐藏倍速（用户反馈"直播不需要倍速"；直播流也不允许变速）
                    if (!isLive) {
                        TextButton(
                            // v0.294.21：点击弹出倍速选择（不再循环切换）
                            // v1.5.4 fix（TA P1-2）：点按同时置 controlsVisible = true，
                            // 重置 4 秒自动隐藏计时；菜单打开期间自动隐藏本身也被拦住。
                            onClick = { uiVm.controlsVisible = true; showSpeedMenu = true },
                            modifier = Modifier.height(48.dp),
                            contentPadding = PaddingValues(horizontal = 6.dp),
                        ) {
                            // 目标界面样式：1.0X（大写 X）
                            Text(
                                "${SPEEDS[speedIndex]}X",
                                color = Color.White,
                                style = MaterialTheme.typography.bodyMedium,
                            )
                            SpeedPickerMenu(
                                expanded = showSpeedMenu,
                                current = SPEEDS[speedIndex],
                                onDismiss = { showSpeedMenu = false },
                                onPick = { v ->
                                    showSpeedMenu = false
                                    applySpeed(v)
                                },
                            )
                        }
                    }
                    if (!isLive) {
                        TextButton(
                            onClick = { uiVm.showLines = true },
                            modifier = Modifier.height(48.dp),
                            contentPadding = PaddingValues(horizontal = 6.dp),
                        ) {
                            // v0.228.0：选集图标去掉只留文字——图标+文字占 72dp，
                            // “选集”两字自明，省 20dp 给尾巴的按钮。
                            Text("选集", color = Color.White, style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                    // v0.259.0：横屏完整条、竖屏精简条。竖屏只留暂停/上一集/
                    // 下一集/倍速/选集（上面已渲染），引擎/画面比例/刷新/
                    // 循环/字幕/片头/片尾收进齿轮；横屏在选集后追加这些项。
                    // “自动”已移到顶栏标题旁只读显示，底部不再重复放；
                    // 底部“刷新”定义为重播当前集（retryCurrent，按当前进度
                    // 重拉流），不重抓详情——详情刷新按钮已砍掉，不换名复活。
                    if (!isLive && cfgOrientation == Configuration.ORIENTATION_LANDSCAPE) {
                        TextButton(
                            onClick = {
                                switchToEngine(
                                    if (engine == PlayerEngine.MEDIA3) PlayerEngine.LIBMPV
                                    else PlayerEngine.MEDIA3
                                )
                            },
                            modifier = Modifier.height(48.dp),
                            contentPadding = PaddingValues(horizontal = 6.dp),
                        ) {
                            Text(
                                if (engine == PlayerEngine.MEDIA3) "Media3" else "libmpv",
                                color = Color.White, style = MaterialTheme.typography.bodyMedium,
                            )
                        }
                        TextButton(
                            onClick = {
                                // v1.4.8 A2：直播且有 channelId 时记本台，否则记全局（见 applyResizeMode）。
                                applyResizeMode((resizeIndex + 1) % RESIZE_MODES.size)
                            },
                            modifier = Modifier.height(48.dp),
                            contentPadding = PaddingValues(horizontal = 6.dp),
                        ) {
                            Text(RESIZE_MODES[resizeIndex].second, color = Color.White, style = MaterialTheme.typography.bodyMedium)
                        }
                        RoundControlButton(
                            icon = Icons.Filled.Refresh,
                            desc = "刷新",
                            onClick = { retryCurrent() },
                            size = 36.dp,
                        )
                        TextButton(
                            onClick = { playModeIndex = (playModeIndex + 1) % PLAY_MODES.size },
                            modifier = Modifier.height(48.dp),
                            contentPadding = PaddingValues(horizontal = 6.dp),
                        ) {
                            Text(PLAY_MODES[playModeIndex], color = Color.White, style = MaterialTheme.typography.bodyMedium)
                        }
                        TextButton(
                            onClick = { uiVm.showSubtitleDialog = true },
                            modifier = Modifier.height(48.dp),
                            contentPadding = PaddingValues(horizontal = 6.dp),
                        ) {
                            Text("字幕", color = Color.White, style = MaterialTheme.typography.bodyMedium)
                        }
                        if (vodId != null) {
                            TextButton(
                                onClick = { uiVm.showSkipSettings = true },
                                modifier = Modifier.height(48.dp),
                                contentPadding = PaddingValues(horizontal = 6.dp),
                            ) {
                                Text("片头", color = Color.White, style = MaterialTheme.typography.bodyMedium)
                            }
                            TextButton(
                                onClick = { uiVm.showSkipSettings = true },
                                modifier = Modifier.height(48.dp),
                                contentPadding = PaddingValues(horizontal = 6.dp),
                            ) {
                                Text("片尾", color = Color.White, style = MaterialTheme.typography.bodyMedium)
                            }
                        }
                    }
                }
                // v0.264.0：底栏是全屏，不是切屏——嵌入时恒为“全屏”
                // （Fullscreen 图标，只跳独立页、不改方向、不锁方向）；独立时恒为“退出全屏”
                // （FullscreenExit 图标，只调 onBack 回详情页、不改方向）。
                // 切屏只在顶栏（ScreenRotation 图标），两者图标、文案、onClick 全部分开。
                // v0.294.45：详情页嵌入的全屏改为原地放大——同一个画面只换容器，
                // 全屏态下底栏按钮变回“退出全屏”，点它只收回容器，不 dispose、不停播；
                // 直播页等其他嵌入入口不传 isFullscreen，仍走原来的 onFullscreen 回调。
                if (embedded) {
                    RoundControlButton(
                        icon = if (isFullscreen) Icons.Filled.FullscreenExit else Icons.Filled.Fullscreen,
                        desc = if (isFullscreen) "退出全屏" else "全屏",
                        // v1.4.9：短剧模式开着时点它＝关模式（同顶栏返回箭头）；
                        // 只收全屏会触发全屏守卫立刻再进全屏，闪一下。
                        onClick = { if (shortDramaMode) exitShortDramaMode() else if (isFullscreen) onExitFullscreen() else goFullscreenOnly() },
                        size = 36.dp,
                    )
                } else {
                    RoundControlButton(
                        icon = Icons.Filled.FullscreenExit,
                        desc = "退出全屏",
                        onClick = { onBack() },
                        size = 36.dp,
                    )
                }
                }
                }
                // v0.259.0：清晰度“自动”已移到顶栏标题旁只读显示；
                // 引擎等横屏完整条项只在横屏追加，竖屏收进齿轮。
            }
        }

        // v0.19.0：线路+选集抽屉；v0.24.0：直播不显示
        if (uiVm.showLines && !isLive) {
            LineSheet(
                lines = PlaySession.lines,
                lineIndex = PlaySession.lineIndex,
                episodeIndex = PlaySession.episodeIndex,
                onDismiss = { uiVm.showLines = false },
                onPick = { lineIdx, epIdx ->
                    uiVm.showLines = false
                    switchEpisode(lineIdx, epIdx)
                },
            )
        }

        // v0.259.0：齿轮底部页（六组），替代三个点菜单，是播放器唯一设置入口；
        // v1.3.25 合并 7：音轨选择已实现（双引擎：多音轨时出选项，单音轨明示）；视轨仍无选择能力，不做假按钮。
        // 时间/标题/进度已在顶栏与进度条显示，屏显组只留真实画中画开关。
        // v0.262.0：齿轮页必须落在屏幕下半部分（参考图2）——原来是 PlayerScreen
        // 内部的内联 Box，嵌入详情页时它的 fillMaxSize 只是顶部 16:9 播放盒子，
        // 齿轮页就贴在播放盒子底部、压住控制条，根本不到屏幕下半部分。
        // 改成 Dialog（usePlatformDefaultWidth=false），Dialog 自带全屏窗口，
        // 不受父盒子尺寸限制，页体才能真正贴屏幕底部、占下半屏。
        // v0.263.0：这页不能是半成品——①页体颜色原来写死深色，浅色主题下组标题
        // 是深色字、贴深底根本看不见，改跟主题 surface 走；②倍速/缩放/循环原来是
        // LazyRow 横向藏着，2.0X 等选项要横滑才看得到，改 FlowRow 一次全露；
        // ③窄屏下轨道/其它行的 Row 会溢出，改 FlowRow 自动换行；④补顶部拖拽条
        // 与关闭键的正常着色，页体不再是“只有一排芯片、标题看不见”的样子。
        if (uiVm.showGearSheet) {
            Dialog(
                onDismissRequest = { uiVm.showGearSheet = false },
                properties = DialogProperties(usePlatformDefaultWidth = false),
            ) {
            // v0.294.3：齿轮页改用 PlayerPanel——横屏是右侧抽屉（不再整宽底板盖住画面），竖屏仍是底部面板
            // v1.0.8：竖屏高度 0.75→0.65，面板不再占满下半屏
            PlayerPanel(onDismiss = { uiVm.showGearSheet = false }, portraitHeightFraction = 0.65f) {
                    PlayerPanelHeader(title = "设置", onDismiss = { uiVm.showGearSheet = false })
                    Column(
                        Modifier
                            .fillMaxSize()
                            .verticalScroll(rememberScrollState())
                    ) {
                        Spacer(Modifier.height(4.dp))
                        Text("倍速", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface)
                        Spacer(Modifier.height(4.dp))
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            SPEEDS.forEachIndexed { i, v ->
                                V5Chip(
                                    text = "${v}X",
                                    selected = i == speedIndex,
                                    onClick = { applySpeed(v) },
                                )
                            }
                        }
                        Spacer(Modifier.height(12.dp))
                        Text("缩放", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface)
                        Spacer(Modifier.height(4.dp))
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            RESIZE_MODES.forEachIndexed { i, mode ->
                                V5Chip(
                                    text = mode.second,
                                    selected = i == resizeIndex,
                                    onClick = {
                                        // v1.4.8 A2：直播且有 channelId 时记本台，否则记全局（见 applyResizeMode）。
                                        applyResizeMode(i)
                                    },
                                )
                            }
                        }
                        // v1.5.5：裁剪对齐——只在裁剪档有意义；贴底（默认）保底部字幕，
                        // 居中与原来完全一致。显式双选项（倍速菜单同款做法），不做隐藏手势。
                        // 短剧模式强制裁剪不走贴底逻辑（竖屏源横向溢出），行不显示。
                        if (appliedResizeIdx == 1 && !shortDramaMode) {
                            Spacer(Modifier.height(8.dp))
                            Text("裁剪对齐", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface)
                            Spacer(Modifier.height(4.dp))
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                V5Chip(
                                    text = "贴底",
                                    selected = cropAlignIndex == PlayerSettings.CROP_ALIGN_BOTTOM,
                                    onClick = { applyCropAlign(PlayerSettings.CROP_ALIGN_BOTTOM) },
                                )
                                V5Chip(
                                    text = "居中",
                                    selected = cropAlignIndex == PlayerSettings.CROP_ALIGN_CENTER,
                                    onClick = { applyCropAlign(PlayerSettings.CROP_ALIGN_CENTER) },
                                )
                            }
                        }
                        // v1.5.6：“本片”行——仅点播、且本片记了比例时显示；点恢复只删本片记忆，不动全局；resizeIndex 回到全局值。
                        val rememberedMode = videoResizeMode
                        if (!isLive && vodId != null && rememberedMode != null) {
                            Spacer(Modifier.height(8.dp))
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = "本片：${RESIZE_MODES[rememberedMode].second}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.weight(1f),
                                )
                                AppButton(
                                    text = "恢复跟随全局",
                                    onClick = {
                                        PlayerSettings.clearResizeModeFor(context, playSourceKey, vodId)
                                        videoResizeMode = null
                                        resizeIndex = PlayerSettings.getResizeMode(context)
                                        AppToast.show(context, "已恢复跟随全局", long = false)
                                    },
                                    variant = AppButtonVariant.Ghost,
                                )
                            }
                        }
                        Spacer(Modifier.height(12.dp))
                        Text("播放", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface)
                        Spacer(Modifier.height(4.dp))
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            V5Chip(
                                text = "Media3",
                                selected = engine == PlayerEngine.MEDIA3,
                                onClick = { switchToEngine(PlayerEngine.MEDIA3) },
                            )
                            V5Chip(
                                text = "libmpv",
                                selected = engine == PlayerEngine.LIBMPV,
                                onClick = { switchToEngine(PlayerEngine.LIBMPV) },
                            )
                        }
                        // v1.4.8 A2：“本台偏好”行——仅直播且有 channelId、且本台
                        // 记了偏好时显示；文案按实际记了哪项拼；点恢复只删该台
                        // 偏好条目，不动全局与其他台；resizeIndex/engine 回到全局值。
                        val channelPrefText = channelPref?.let { pref ->
                            listOfNotNull(
                                pref.engine?.let { if (it == PlayerEngine.MEDIA3) "Media3" else "libmpv" },
                                pref.scale?.let { RESIZE_MODES[it].second },
                            ).joinToString(" / ")
                        }.orEmpty()
                        if (isLive && channelId != null && channelPrefText.isNotBlank()) {
                            Spacer(Modifier.height(8.dp))
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = "本台：${channelPrefText}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.weight(1f),
                                )
                                AppButton(
                                    text = "恢复跟随全局",
                                    onClick = {
                                        LiveStore.clearChannelPref(context, channelId)
                                        channelPref = null
                                        resizeIndex = PlayerSettings.getResizeMode(context)
                                        AppToast.show(context, "已恢复跟随全局", long = false)
                                    },
                                    variant = AppButtonVariant.Ghost,
                                )
                            }
                        }
                        // v1.4.8 A7：“短剧模式”开关——仅点播、集数 > 1 时可见，
                        // 直播不显示；齿轮按钮仅竖屏显示，横屏下入口不可见。
                        // 开：按“全屏 → 锁竖屏 → 置模式开”顺序进模式；关：恢复
                        // 方向快照后按来源回目标（嵌入回小窗，独立页留在本页）。
                        if (ShortDramaState.isVisible(isLive, PlaySession.currentLine()?.episodes?.size ?: 0)) {
                            Spacer(Modifier.height(8.dp))
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "短剧模式",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurface,
                                    )
                                    Text(
                                        text = "竖屏全屏 · 上下滑切集 · 播完自动下一集",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                AppSwitch(
                                    checked = shortDramaMode,
                                    onCheckedChange = { on ->
                                        if (on) enterShortDramaMode() else exitShortDramaMode()
                                    },
                                )
                            }
                        }
                        if (!isLive && vodId != null) {
                            Spacer(Modifier.height(8.dp))
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = "片头 ${PlayerSettings.getSkipIntroFor(context, playSourceKey, vodId, PlaySession.episodeIndex)} 秒 / " +
                                        "片尾 ${PlayerSettings.getSkipOutroFor(context, playSourceKey, vodId, PlaySession.episodeIndex)} 秒",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.weight(1f),
                                )
                                AppButton(
                                    text = "跳过设置",
                                    onClick = { uiVm.showSkipSettings = true },
                                    variant = AppButtonVariant.Ghost,
                                )
                            }
                        }
                        Spacer(Modifier.height(12.dp))
                        Text("轨道", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface)
                        Spacer(Modifier.height(4.dp))
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            AppButton(
                                text = "字幕设置",
                                onClick = { uiVm.showSubtitleDialog = true },
                                variant = AppButtonVariant.Ghost,
                            )
                            AppButton(
                                text = "在线字幕",
                                onClick = { uiVm.showOnlineSubtitle = true },
                                variant = AppButtonVariant.Ghost,
                            )
                        }
                        // v1.2.14 B片（3）：音轨选择（多音轨时才出选项；单音轨只明示）。
                        // v1.3.25 合并 7：双引擎通用（libmpv 的轨道表由 track-list 推上来）。
                        // 手动选轨只对当前地址生效，切集后按首选语言重新自动选。
                        when {
                            audioTracks.size > 1 -> {
                                Spacer(Modifier.height(8.dp))
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    V5Chip(
                                        text = "自动",
                                        selected = manualAudioTrackUrl != playUrl,
                                        onClick = {
                                            manualAudioTrackUrl = null
                                            audioAutoPickUrl = null
                                            EngineHost.selectAudioTrack(null)
                                        },
                                    )
                                    audioTracks.forEach { track ->
                                        V5Chip(
                                            text = TrackLanguage.displayName(track),
                                            selected = manualAudioTrackUrl == playUrl && track.selected,
                                            onClick = {
                                                manualAudioTrackUrl = playUrl
                                                EngineHost.selectAudioTrack(track.id)
                                            },
                                        )
                                    }
                                }
                            }
                            audioTracks.size == 1 -> {
                                Text(
                                    text = "仅 1 条音轨（${TrackLanguage.displayName(audioTracks[0])}）",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            else -> {
                                Text(
                                    text = "当前片源暂无可切换的音轨",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                        Spacer(Modifier.height(12.dp))
                        Text("屏显", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface)
                        Spacer(Modifier.height(4.dp))
                        AppButton(
                            text = "进入画中画",
                            onClick = { enterPip(context) },
                            variant = AppButtonVariant.Ghost,
                        )
                        // v1.3.25 合并 5：Anime4K 画质增强快速切换（仅 libmpv 引擎生效）。
                        // v1.3.25 UI 优化：补组标题（与“屏显”“其它”同款）；Media3 引擎下
                        // 点档位仍存偏好（切回 libmpv 即生效），但要 Toast 明说，否则点了没反应。
                        Text("画质增强", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface)
                        Spacer(Modifier.height(4.dp))
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Anime4K.Mode.values().forEach { mode ->
                                V5Chip(
                                    text = mode.label,
                                    selected = Anime4K.fromKey(anime4kKey) == mode,
                                    onClick = {
                                        PlayerSettings.setAnime4KMode(context, mode.key)
                                        EngineHost.setAnime4K(mode)
                                        // v1.4.8 A2：带本页 channelId，按有效引擎判断。
                                        if (EngineHost.engine(channelId, context) != PlayerEngine.LIBMPV) {
                                            AppToast.show(context, "当前是 Media3 引擎，切 libmpv 后生效", long = false)
                                        }
                                    },
                                )
                            }
                        }
                        Text(
                            text = "画质增强仅 libmpv 引擎生效",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(Modifier.height(12.dp))
                        Text("其它", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface)
                        Spacer(Modifier.height(4.dp))
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            PLAY_MODES.forEachIndexed { i, mode ->
                                V5Chip(
                                    text = mode,
                                    selected = i == playModeIndex,
                                    onClick = { playModeIndex = i },
                                )
                            }
                        }
                        Spacer(Modifier.height(8.dp))
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            if (!isLive) {
                                AppButton(
                                    text = "网页嗅探本集",
                                    onClick = {
                                        uiVm.showGearSheet = false
                                        openManualSniff()
                                    },
                                    variant = AppButtonVariant.Ghost,
                                )
                            }
                            AppButton(
                                text = if (sleepRemaining > 0 || sleepArmed) "定时关闭（进行中）" else "定时关闭",
                                onClick = { uiVm.showSleepDialog = true },
                                variant = AppButtonVariant.Ghost,
                            )
                            AppButton(
                                text = if (danmakuEnabled) "关闭弹幕" else "打开弹幕",
                                onClick = {
                                    com.movieshell.player.danmaku.DanmakuSettings.setEnabled(
                                        context, !danmakuEnabled
                                    )
                                },
                                variant = AppButtonVariant.Ghost,
                            )
                            if (danmakuEnabled) {
                                AppButton(
                                    text = "弹幕设置",
                                    onClick = { uiVm.showDanmakuSettings = true },
                                    variant = AppButtonVariant.Ghost,
                                )
                            }
                        }
                        Spacer(Modifier.height(12.dp))
                    }
            }
            }
        }

        // v0.259.0：简介弹窗（五字段，详情页与播放器共用 InfoPopupDialog）
        if (uiVm.showInfoDialog) {
            InfoPopupDialog(
                name = infoName.ifBlank { title },
                remarks = infoRemarks,
                year = infoYear,
                desc = infoDesc,
                vodId = vodId,
                onDismiss = { uiVm.showInfoDialog = false },
            )
        }

        // v0.19.0：外挂字幕设置
        // v0.21.0：升级为样式面板（大小/颜色/描边/位置）+ 时间偏移 ±10s
        // v0.56：弹幕设置对话框
        if (uiVm.showDanmakuSettings) {
            val ds = com.movieshell.player.danmaku.DanmakuSettings
            val sizeIdx by ds.textSize.collectAsState()
            val alphaV by ds.alpha.collectAsState()
            val speedIdx by ds.speed.collectAsState()
            val areaIdx by ds.area.collectAsState()
            val lineHeightIdx by ds.lineHeight.collectAsState()
            // v1.2.22：自定义弹幕接口（LogVar 站）编辑态
            val customHostsRaw by ds.customHostsRaw.collectAsState()
            val customHosts by ds.customHosts.collectAsState()
            // v1.5.5：编辑草稿与子弹窗开关改 rememberSaveable——外层弹窗开关在
            // ViewModel 里（重建不丢），但这里的草稿是 remember，重建即丢；
            // 改后旋转/系统回收回来，子弹窗与未确认的草稿都在。进行中的保存/
            // 重启标志（pluginSaving 等）与插件状态重读项不持久化——重建后
            // LaunchedEffect 会重读，飞行中的操作重建即失效，留 true 会卡死 UI。
            var showCustomHostsDialog by rememberSaveable { mutableStateOf(false) }
            var customHostsDraft by rememberSaveable { mutableStateOf("") }
            // v1.3.25 合并 8：内置弹幕接口编辑态
            val builtinHost by ds.builtinHost.collectAsState()
            var showBuiltinHostDialog by rememberSaveable { mutableStateOf(false) }
            var builtinHostDraft by rememberSaveable { mutableStateOf("") }
            // v1.4.8 A5：插件弹幕源（danmu-service CUSTOM_HOSTS env）编辑态
            var showPluginHostsDialog by rememberSaveable { mutableStateOf(false) }
            var pluginHostsDraft by rememberSaveable { mutableStateOf("") }
            var pluginHostsSaved by remember { mutableStateOf("") }
            // v1.4.8 A5：上次保存失败的草稿——失败时保留，重开编辑弹窗时优先恢复，
            // 否则会被 pluginHostsSaved 覆盖、用户得重输。
            var pluginHostsFailedDraft by rememberSaveable { mutableStateOf<String?>(null) }
            var pluginDefVersion by remember { mutableStateOf<String?>(null) }
            var pluginInstalled by remember { mutableStateOf(false) }
            var pluginRunning by remember { mutableStateOf(false) }
            var pluginStateLoaded by remember { mutableStateOf(false) }
            var pluginSaving by remember { mutableStateOf(false) }
            var pluginRestarting by remember { mutableStateOf(false) }
            var pluginPendingRestart by remember { mutableStateOf(false) }
            // v1.4.8 A5：打开弹幕设置时读一次插件状态（版本门 + 是否在运行）；
            // 读不到不崩，只置灰编辑区。
            LaunchedEffect(Unit) {
                try {
                    val def = withContext(Dispatchers.IO) {
                        ServicePluginManager.serviceDef(
                            context,
                            com.movieshell.player.danmaku.DANMU_SERVICE_ID,
                        )
                    }
                    pluginInstalled = def != null
                    pluginDefVersion = def?.version
                    pluginRunning = ServicePluginManager.isRunning(
                        com.movieshell.player.danmaku.DANMU_SERVICE_ID,
                    )
                    pluginHostsSaved = def?.env?.firstOrNull {
                        it.first == com.movieshell.player.danmaku.DANMU_SERVICE_CUSTOM_HOSTS_KEY
                    }?.second ?: ""
                    pluginStateLoaded = true
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    pluginStateLoaded = true
                    LogBus.w("Danmaku", "读弹幕服务状态失败：${e.message}")
                }
            }
            TechDialog(
                onDismissRequest = { uiVm.showDanmakuSettings = false },
                title = "弹幕设置",
                confirmText = "确定",
                onConfirm = { uiVm.showDanmakuSettings = false },
            ) {
                    androidx.compose.foundation.layout.Column {
                        // 字号
                        Text("字号", style = MaterialTheme.typography.labelLarge)
                        androidx.compose.foundation.layout.Row {
                            listOf("小", "中", "大").forEachIndexed { i, label ->
                                androidx.compose.material3.FilterChip(
                                    selected = sizeIdx == i,
                                    onClick = { ds.setTextSize(context, i) },
                                    label = { Text(label) },
                                    modifier = Modifier.padding(end = 8.dp),
                                )
                            }
                        }
                        Spacer(Modifier.size(8.dp))
                        // 透明度
                        Text("透明度：$alphaV%", style = MaterialTheme.typography.labelLarge)
                        androidx.compose.material3.Slider(
                            value = alphaV.toFloat(),
                            onValueChange = { ds.setAlpha(context, it.toInt()) },
                            valueRange = 30f..100f,
                        )
                        // 速度
                        Text("速度", style = MaterialTheme.typography.labelLarge)
                        androidx.compose.foundation.layout.Row {
                            listOf("慢", "中", "快").forEachIndexed { i, label ->
                                androidx.compose.material3.FilterChip(
                                    selected = speedIdx == i,
                                    onClick = { ds.setSpeed(context, i) },
                                    label = { Text(label) },
                                    modifier = Modifier.padding(end = 8.dp),
                                )
                            }
                        }
                        Spacer(Modifier.size(8.dp))
                        // 区域
                        Text("显示区域", style = MaterialTheme.typography.labelLarge)
                        androidx.compose.foundation.layout.Row {
                            listOf("全屏", "上半屏").forEachIndexed { i, label ->
                                androidx.compose.material3.FilterChip(
                                    selected = areaIdx == i,
                                    onClick = { ds.setArea(context, i) },
                                    label = { Text(label) },
                                    modifier = Modifier.padding(end = 8.dp),
                                )
                            }
                        }
                        Spacer(Modifier.size(8.dp))
                        // 行高（v0.150.0：对标 DS danmakuLineHeight）
                        Text("行高", style = MaterialTheme.typography.labelLarge)
                        androidx.compose.foundation.layout.Row {
                            listOf("紧凑", "标准", "宽松").forEachIndexed { i, label ->
                                androidx.compose.material3.FilterChip(
                                    selected = lineHeightIdx == i,
                                    onClick = { ds.setLineHeight(context, i) },
                                    label = { Text(label) },
                                    modifier = Modifier.padding(end = 8.dp),
                                )
                            }
                        }
                        Spacer(Modifier.size(8.dp))
                        // v1.2.22：自定义弹幕接口——用户在 TG 频道看到的 LogVar 站可贴进来，
                        // App 直接按弹弹play 协议拉，与内置源、本地服务三路合并显示。
                        Text("自定义弹幕接口", style = MaterialTheme.typography.labelLarge)
                        Text(
                            "每行一个 LogVar 弹幕站地址，如 dm.999.team；只取 host 部分。图里那 8 个站已在插件内置的 14 家里，不用重复贴。",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = if (customHosts.isEmpty()) "未添加" else "已加 ${customHosts.size} 个",
                                style = MaterialTheme.typography.bodyMedium,
                                modifier = Modifier.weight(1f),
                            )
                            AppButton(
                                text = "编辑",
                                onClick = {
                                    customHostsDraft = customHostsRaw
                                    showCustomHostsDialog = true
                                },
                                variant = AppButtonVariant.Ghost,
                            )
                        }
                        Spacer(Modifier.size(8.dp))
                        // v1.3.25 合并 8：内置弹幕接口可配——默认弹弹play 官方站，
                        // 官方站不可用时可填镜像站 host，留空恢复默认。
                        // v1.3.25 UI 优化：全限定名收回 import；host 单行截断不挤“编辑”；
                        // 说明缩短。
                        Text("内置弹幕接口", style = MaterialTheme.typography.labelLarge)
                        Text(
                            "默认官方站；不可用时可填镜像站 host，留空恢复默认。",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = builtinHost,
                                style = MaterialTheme.typography.bodyMedium,
                                modifier = Modifier.weight(1f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            AppButton(
                                text = "编辑",
                                onClick = {
                                    builtinHostDraft = builtinHost
                                    showBuiltinHostDialog = true
                                },
                                variant = AppButtonVariant.Ghost,
                            )
                        }
                        Spacer(Modifier.size(8.dp))
                        // v1.4.8 A5：插件弹幕源——写 danmu-service 的 CUSTOM_HOSTS env，
                        // 追加到插件内置 14 家之后；只在插件已安装、版本 1.0.2 及以上、
                        // 正在运行时可编辑（版本门：旧插件不读 env，写了也无效）。
                        Text("插件弹幕源", style = MaterialTheme.typography.labelLarge)
                        val pluginVersionOk =
                            com.movieshell.player.danmaku.isDanmakuPluginVersionSupported(pluginDefVersion)
                        val pluginEditable = pluginInstalled && pluginVersionOk && pluginRunning
                        val pluginVersionText = pluginDefVersion ?: "未知"
                        val pluginSavedHosts =
                            com.movieshell.player.danmaku.serializePluginDanmakuHosts(pluginHostsSaved)
                        val pluginSavedCount =
                            if (pluginSavedHosts.isEmpty()) 0 else pluginSavedHosts.split(",").size
                        Text(
                            text = when {
                                !pluginStateLoaded -> "正在读取插件状态…"
                                !pluginInstalled -> "未安装弹幕服务插件，请先在服务市场安装 danmu-service。"
                                !pluginVersionOk -> "插件版本 ${pluginVersionText} 过低，请更新到 1.0.2 及以上；旧插件不读该配置。"
                                !pluginRunning -> "弹幕服务未启动，请先在服务市场启动 danmu-service。"
                                else -> "追加到插件内置 14 家之后，最多 10 个；保存后重启服务生效。"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = if (!pluginStateLoaded) "…" else if (pluginSavedCount == 0) "未添加" else "已加 ${pluginSavedCount} 个",
                                style = MaterialTheme.typography.bodyMedium,
                                modifier = Modifier.weight(1f),
                            )
                            AppButton(
                                text = "编辑",
                                onClick = {
                                    pluginHostsDraft = pluginHostsFailedDraft
                                        ?: pluginHostsSaved.replace(",", "\n")
                                    showPluginHostsDialog = true
                                },
                                variant = AppButtonVariant.Ghost,
                                enabled = pluginEditable && !pluginSaving,
                            )
                        }
                        // v1.4.8 A5：保存后才出现的一键重启——saveService 落盘后
                        // 再 stop/start，start 才读到新 env；重启失败不谎报成功。
                        if (pluginPendingRestart && pluginEditable) {
                            Spacer(Modifier.size(8.dp))
                            AppButton(
                                text = if (pluginRestarting) "重启中…" else "重启弹幕服务",
                                onClick = {
                                    if (!pluginRestarting) {
                                        pluginRestarting = true
                                        scope.launch {
                                            try {
                                                withContext(Dispatchers.IO) {
                                                    ServicePluginManager.stop(
                                                        context,
                                                        com.movieshell.player.danmaku.DANMU_SERVICE_ID,
                                                    )
                                                    ServicePluginManager.start(
                                                        context,
                                                        com.movieshell.player.danmaku.DANMU_SERVICE_ID,
                                                    )
                                                }
                                                pluginPendingRestart = false
                                                pluginRunning = ServicePluginManager.isRunning(
                                                    com.movieshell.player.danmaku.DANMU_SERVICE_ID,
                                                )
                                                AppToast.show(context, "弹幕服务已重启，新配置生效", long = false)
                                            } catch (e: CancellationException) {
                                                throw e
                                            } catch (e: Exception) {
                                                AppToast.show(context, "重启失败：${e.message}", long = false)
                                            } finally {
                                                pluginRestarting = false
                                            }
                                        }
                                    }
                                },
                                variant = AppButtonVariant.Secondary,
                                enabled = !pluginRestarting,
                            )
                        }
                    }
                }
            // v1.2.22：自定义弹幕接口编辑弹窗（嵌在弹幕设置里，同 AI 设置嵌服务商弹窗的做法）。
            if (showCustomHostsDialog) {
                TechDialog(
                    onDismissRequest = { showCustomHostsDialog = false },
                    title = "自定义弹幕接口",
                    subtitle = "每行一个 LogVar 弹幕站地址，如 dm.999.team",
                    confirmText = "保存",
                    onConfirm = {
                        com.movieshell.player.danmaku.DanmakuSettings.setCustomHosts(
                            context, customHostsDraft,
                        )
                        showCustomHostsDialog = false
                    },
                ) {
                    TechTextField(
                        value = customHostsDraft,
                        onValueChange = { customHostsDraft = it },
                        placeholder = "dm.999.team",
                        modifier = Modifier.fillMaxWidth().height(160.dp),
                        singleLine = false,
                        shape = RoundedCornerShape(12.dp),
                    )
                }
            }
            // v1.3.25 合并 8：内置弹幕接口编辑弹窗。
            if (showBuiltinHostDialog) {
                TechDialog(
                    onDismissRequest = { showBuiltinHostDialog = false },
                    title = "内置弹幕接口",
                    subtitle = "填弹弹play 镜像站 host，如 dandan.example.com；留空恢复默认",
                    confirmText = "保存",
                    onConfirm = {
                        if (com.movieshell.player.danmaku.DanmakuSettings.setBuiltinHost(context, builtinHostDraft)) {
                            showBuiltinHostDialog = false
                        } else {
                            AppToast.show(context, "地址无效，已保留原接口", long = false)
                        }
                    },
                ) {
                    TechTextField(
                        value = builtinHostDraft,
                        onValueChange = { builtinHostDraft = it },
                        placeholder = "api.dandanplay.net",
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                    )
                }
            }
            // v1.4.8 A5：插件弹幕源编辑弹窗。保存只写 env（其余 env 项原样保留），
            // 不在这里重启——保存后主弹窗里出现“一键重启”按钮。
            if (showPluginHostsDialog) {
                TechDialog(
                    onDismissRequest = { showPluginHostsDialog = false },
                    title = "插件弹幕源",
                    subtitle = "每行一个弹幕站 host，追加到插件内置 14 家之后，最多 10 个",
                    confirmText = "保存",
                    onConfirm = {
                        if (!pluginSaving) {
                            pluginSaving = true
                            showPluginHostsDialog = false
                            val draft = pluginHostsDraft
                            scope.launch {
                                try {
                                    val saved = withContext(Dispatchers.IO) {
                                        val current = ServicePluginManager.serviceDef(
                                            context,
                                            com.movieshell.player.danmaku.DANMU_SERVICE_ID,
                                        ) ?: throw IllegalStateException("未安装弹幕服务")
                                        if (!com.movieshell.player.danmaku.isDanmakuPluginVersionSupported(current.version)) {
                                            throw IllegalStateException("插件版本过低，请更新到 1.0.2 及以上")
                                        }
                                        val serialized = com.movieshell.player.danmaku.serializePluginDanmakuHosts(draft)
                                        val newEnv = current.env.filter {
                                            it.first != com.movieshell.player.danmaku.DANMU_SERVICE_CUSTOM_HOSTS_KEY
                                        } + (com.movieshell.player.danmaku.DANMU_SERVICE_CUSTOM_HOSTS_KEY to serialized)
                                        ServicePluginManager.saveService(context, current.copy(env = newEnv))
                                        serialized
                                    }
                                    pluginHostsSaved = saved
                                    pluginHostsFailedDraft = null
                                    pluginPendingRestart = true
                                    AppToast.show(context, "已保存，重启弹幕服务后生效", long = false)
                                } catch (e: CancellationException) {
                                    throw e
                                } catch (e: Exception) {
                                    pluginHostsFailedDraft = draft
                                    AppToast.show(context, "保存失败：${e.message}", long = false)
                                } finally {
                                    pluginSaving = false
                                }
                            }
                        }
                    },
                ) {
                    TechTextField(
                        value = pluginHostsDraft,
                        onValueChange = { pluginHostsDraft = it },
                        placeholder = "dm.999.team",
                        modifier = Modifier.fillMaxWidth().height(160.dp),
                        singleLine = false,
                        shape = RoundedCornerShape(12.dp),
                    )
                }
            }
        }

        if (uiVm.showSubtitleDialog) {
            SubtitleDialog(
                initial = sessionSubtitle
                    ?: vodId?.let {
                        PlayerSettings.getSubtitleFor(
                            context, playSourceKey, it, PlaySession.episodeIndex,
                        )
                    }.orEmpty(),
                initialStyle = PlayerSettings.subtitleStyle.collectAsState().value,
                onDismiss = { uiVm.showSubtitleDialog = false },
                onSave = { url, style ->
                    val clean = url.trim()
                    sessionSubtitle = clean.ifBlank { null }
                    if (vodId != null) PlayerSettings.setSubtitleFor(
                        context, playSourceKey, vodId, PlaySession.episodeIndex, clean,
                    )
                    PlayerSettings.setSubtitleStyle(context, style)
                    uiVm.showSubtitleDialog = false
                    replayWithSubtitle()
                },
                onOnlineSearch = { uiVm.showOnlineSubtitle = true },
            )
        }

        // v0.28.0：在线字幕搜索（搜当前标题，下载后自动应用+按剧记忆）
        if (uiVm.showOnlineSubtitle) {
            com.movieshell.ui.subtitle.OnlineSubtitleSearchDialog(
                keyword = title,
                vodId = vodId,
                // Q3 回归补点：Grok 原版此处漏传 sourceKey，删 holder 后订阅站字幕
                // 会回落到激活规则名；这里显式传播放会话快照的源 key 与集数。
                sourceKey = playSourceKey,
                episodeIndex = PlaySession.episodeIndex,
                onPick = { url ->
                    sessionSubtitle = url
                    uiVm.showOnlineSubtitle = false
                    uiVm.showSubtitleDialog = false
                    replayWithSubtitle()
                },
                onDismiss = { uiVm.showOnlineSubtitle = false },
            )
        }

        // v0.21.0：定时关闭
        if (uiVm.showSleepDialog) {
            SleepTimerDialog(
                onDismiss = { uiVm.showSleepDialog = false },
                onPickMinutes = { m ->
                    uiVm.showSleepDialog = false
                    VideoSleepTimer.startMinutes(m) {
                        EngineHost.pause()
                        AppToast.show(context, "定时关闭：已暂停播放", long = false)
                        LogBus.i("Player", "定时关闭触发：${m}分钟到，暂停")
                    }
                    AppToast.show(context, "将在 $m 分钟后停止播放", long = false)
                },
                onPickAfterEpisode = {
                    uiVm.showSleepDialog = false
                    VideoSleepTimer.armAfterEpisode()
                    AppToast.show(context, "本集播完后将停止播放", long = false)
                },
                onCancelTimer = {
                    uiVm.showSleepDialog = false
                    VideoSleepTimer.cancel()
                    AppToast.show(context, "定时关闭已取消", long = false)
                },
            )
        }

        // v0.16.3：按剧片头片尾设置
        if (uiVm.showSkipSettings && vodId != null) {
            SkipSettingsDialog(
                vodId = vodId,
                sourceKey = playSourceKey,
                episodeIndex = PlaySession.episodeIndex,
                onDismiss = { uiVm.showSkipSettings = false },
                currentPositionMs = { EngineHost.currentPosition() },
                durationMs = { EngineHost.duration() },
            )
        }

        } // if (!uiVm.pipMode)：画中画时只留播放画面

        // v1.2.14 B片（9）：转场动画“海报碎片”——进场碎片拼贴揭示（仅独立播放页，
        // 嵌入小窗不做）。单进度驱动 5×8 碎片依次淡出+缩小，约 550ms 后撤掉；
        // 覆盖层不消费触摸，退场仍走导航淡出。Activity 重建（如旋转）时会重播
        // 一次，是已知的小瑕疵，不影响播放。
        val transitionMode by PlayerSettings.transitionMode.collectAsState()
        var showShards by remember {
            mutableStateOf(transitionMode == PlayerSettings.TRANSITION_SHARDS && !embedded)
        }
        if (showShards) {
            val shardProgress by animateFloatAsState(
                targetValue = 1f,
                animationSpec = tween(550),
                label = "shards",
            )
            LaunchedEffect(shardProgress) {
                if (shardProgress >= 1f) showShards = false
            }
            Box(Modifier.fillMaxSize().zIndex(10f)) {
                Column(Modifier.fillMaxSize()) {
                    repeat(8) { row ->
                        Row(Modifier.weight(1f).fillMaxWidth()) {
                            repeat(5) { col ->
                                val index = row * 5 + col
                                val start = index * 0.012f
                                val t = ((shardProgress - start) / 0.3f).coerceIn(0f, 1f)
                                Box(
                                    Modifier.weight(1f).fillMaxHeight()
                                        .graphicsLayer {
                                            alpha = 1f - t
                                            scaleX = 1f - 0.12f * t
                                            scaleY = 1f - 0.12f * t
                                        }
                                        .background(Color.Black),
                                )
                            }
                        }
                    }
                }
            }
        }

        // v0.294.23：磁力转播不可用提示（自动拉起失败后的中文说明，去掉 DsPlayer 字样）
        if (uiVm.showServiceMissingDialog) {
            PlayerDialogCard(
                title = "磁力还不能播",
                titleColor = MaterialTheme.colorScheme.error,
                onDismiss = { uiVm.showServiceMissingDialog = false },
                buttons = {
                    AppButton(
                        text = "用其他应用打开",
                        onClick = {
                            MagnetPlayer.openExternally(context, playUrl)
                            uiVm.showServiceMissingDialog = false
                        },
                        variant = AppButtonVariant.Secondary,
                    )
                    AppButton(
                        text = "知道了",
                        onClick = { uiVm.showServiceMissingDialog = false },
                        variant = AppButtonVariant.Ghost,
                    )
                },
            ) {
                Text(
                    MagnetPlayer.lastFailMessage
                        ?: "磁力起播失败。侠影会尝试自建转播；若仍失败请换网络重试，或用其他应用打开。",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
        }
    }
}

