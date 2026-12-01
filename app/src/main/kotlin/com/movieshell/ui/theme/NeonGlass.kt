package com.movieshell.ui.theme

import android.animation.ValueAnimator
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner

/**
 * v1.5.4：NEON GLASS 2.0 流动圆润版共享 token（GPT 设计稿定版，用户选 B 图）。
 *
 * - 圆角：容器 24dp、海报 20dp、芯片/胶囊全圆（50%）；所有矩形容器连续圆角，不许尖角。
 * - 流动光：primary 冰蓝 → secondary 紫的斜向渐变，只用主题色派生，不写死色值。
 * - 玻璃分两种：页面上的卡片走 [neonGlass]（半透 surfaceContainer + 主题描边）；
 *   盖在视频画面上的浮层走 [neonPlayerGlass]（主题 scrim 半透 + 细白描边，深浅主题通用，
 *   不做实时模糊，低端设备也一样是静态渐变加描边）。
 * - 持续流动动画一律经 [rememberNeonFlowFraction]，减动效开时恒为静态。
 */
object NeonGlass {
    /** 容器圆角：播放器、功能舱、Tab 栏、信息卡、选集卡、同名剧卡、诊断面板、倍速菜单。 */
    val CardRadius: Dp = 24.dp

    /** 海报圆角。 */
    val PosterRadius: Dp = 20.dp

    /** 容器形状。 */
    val CardShape: RoundedCornerShape = RoundedCornerShape(24.dp)

    /** 海报形状。 */
    val PosterShape: RoundedCornerShape = RoundedCornerShape(20.dp)

    /** 芯片/胶囊全圆形状。 */
    val PillShape: RoundedCornerShape = RoundedCornerShape(50)
}

/**
 * 页面玻璃卡：半透 surfaceContainer + 主题描边，形状默认 24dp 圆角。
 * 只用在页面背景上（Tab 栏、信息卡、选集卡、同名剧卡），不盖视频画面。
 */
@Composable
fun Modifier.neonGlass(shape: RoundedCornerShape = NeonGlass.CardShape): Modifier {
    val cs = MaterialTheme.colorScheme
    return this
        .clip(shape)
        .background(cs.surfaceContainer.copy(alpha = 0.78f))
        .border(1.dp, cs.outlineVariant.copy(alpha = 0.55f), shape)
}

/**
 * 播放器浮层玻璃：主题 scrim 半透底 + 细白描边，形状默认 24dp 圆角。
 * 只用在视频画面之上（悬浮控制栏），深浅主题通用；静态，不做实时模糊。
 */
@Composable
fun Modifier.neonPlayerGlass(shape: RoundedCornerShape = NeonGlass.CardShape): Modifier {
    val cs = MaterialTheme.colorScheme
    return this
        .clip(shape)
        .background(cs.scrim.copy(alpha = 0.55f))
        .border(1.dp, Color.White.copy(alpha = 0.15f), shape)
}

/** 流动渐变：primary 冰蓝 → secondary 紫（斜向，主题色派生）。 */
fun ColorScheme.neonFlowBrush(): Brush =
    Brush.linearGradient(listOf(primary, secondary))

/**
 * 系统减动效——照抄 V5Components.kt 的 rememberReducedMotion（v0.248.0），
 * v1.5.4 从 DetailScreen.kt 挪到这里共享：用平台标准接口（动画时长缩放为 0
 * 或无障碍移除动画时均返回 true），进页读一次、每次回到前台重读。
 */
@Composable
fun rememberReducedMotion(): Boolean {
    var reducedMotion by remember { mutableStateOf(!ValueAnimator.areAnimatorsEnabled()) }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(lifecycle) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                reducedMotion = !ValueAnimator.areAnimatorsEnabled()
            }
        }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer) }
    }
    return reducedMotion
}

/**
 * 流动光点相位：0→1 循环 2.8 秒（设计稿 2.4–3.2 秒区间）；减动效开时恒为 0（静态）。
 * 供进度条流动亮点用，调用方按相位把亮点画在已播区间内。
 *
 * v1.5.5（TA 非阻塞备忘）：返回 State<Float> 而不是 Float——相位每帧都变，
 * 在 composition 里读 phase.value 会让调用方每帧重组；State 交给调用方，
 * 只在 draw 作用域（Canvas onDraw）里读 .value，状态变化只触发重绘、不重组。
 */
@Composable
fun rememberNeonFlowFraction(reducedMotion: Boolean): State<Float> {
    // v1.5.4 fix（GPT/TA P0）：snap() 是有限规格，塞不进 InfiniteTransition.animateFloat
    //（形参要求 InfiniteRepeatableSpec<Float>），改走 Animatable + LaunchedEffect(reducedMotion)，
    // 两者都无条件声明；减动效时 snapTo(0f) 停住、正常时 2800ms 无限循环，开关翻转时
    // effect 重启、旧循环被取消。if 分支条件组合是合法语义（编译器自动插 composition
    // group），真正危险的是无组边界的非对称 remember 序列。
    val phase = remember { Animatable(0f) }
    // v1.5.5：减动效的零值 State 也无条件声明——不放在 if 分支里（见上条），
    // 返回时按 reducedMotion 二选一，语义与原来 `if (reducedMotion) 0f else phase.value` 一致。
    val zero = remember { mutableStateOf(0f) }
    LaunchedEffect(reducedMotion) {
        if (reducedMotion) {
            phase.snapTo(0f)
        } else {
            phase.animateTo(
                1f,
                infiniteRepeatable(
                    animation = tween(durationMillis = 2800),
                    repeatMode = RepeatMode.Restart,
                ),
            )
        }
    }
    // v1.5.5：Animatable 本身不是 State（只有 asState() 返回 State<Float>），
    // 这里返回 asState()——读 .value 与直接读 phase.value 同源（内部快照态），
    // 在 draw 里读只触发重绘。asState() 每次调用都新建包装对象，用 remember
    // 固定成同一个（phase 本身是 remember 出来的稳定实例）。
    val phaseState = remember(phase) { phase.asState() }
    return if (reducedMotion) zero else phaseState
}
