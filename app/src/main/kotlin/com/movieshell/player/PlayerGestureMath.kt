package com.movieshell.player

import java.util.Locale
import kotlin.math.abs

/**
 * v0.294.21：长按 3 倍速 + 拖动跳进度的纯计算（无 Android 依赖，单测覆盖）。
 * 横向拖满一屏宽 = 跳 [scrubSpanMs]（片长的一半，限 1~10 分钟），往右前进、往左后退。
 */
object PlayerGestureMath {
    const val BOOST_SPEED = 3.0f
    val SPEED_CHOICES = listOf(0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 2.0f, 2.5f, 3.0f)

    fun scrubSpanMs(durationMs: Long): Long =
        if (durationMs <= 0) 120_000L else (durationMs / 2).coerceIn(60_000L, 600_000L)

    /** 起点 + 拖动距离 → 目标进度（夹在 0..片长）。 */
    fun scrubTarget(startMs: Long, dxPx: Float, widthPx: Float, durationMs: Long): Long {
        if (widthPx <= 0f) return startMs
        // v1.3.21 L12: 比值走 Double——Float 存毫秒在超长视频上丢精度，
        // 起点与增量保持 Long，只在最后一步截断（误差小于 1ms）。
        val delta = (dxPx.toDouble() / widthPx.toDouble() * scrubSpanMs(durationMs)).toLong()
        val end = if (durationMs > 0) durationMs else Long.MAX_VALUE
        return (startMs + delta).coerceIn(0L, end)
    }

    /** v1.3.21 L12: 进度比值 0..1——Float 只存比值，毫秒保持 Long。 */
    fun progressRatioMs(posMs: Long, durationMs: Long): Float =
        if (durationMs <= 0) 0f
        else (posMs.toDouble() / durationMs.toDouble()).toFloat().coerceIn(0f, 1f)

    /** v1.3.21 L12: 比值还原毫秒（拖动落点）。 */
    fun ratioToMs(ratio: Float, durationMs: Long): Long =
        if (durationMs <= 0) 0L
        else (ratio.toDouble() * durationMs.toDouble()).toLong().coerceIn(0L, durationMs)

    fun fmt(ms: Long): String {
        val s = (ms / 1000).coerceAtLeast(0)
        return if (s >= 3600) String.format(Locale.US, "%d:%02d:%02d", s / 3600, s % 3600 / 60, s % 60)
        else String.format(Locale.US, "%02d:%02d", s / 60, s % 60)
    }

    /** 拖动提示：「» 12:30 / 45:00（+1:20）」。»/« 是排版方向符号，豁免字形图标规则（1.4.32 TA 审码）。 */
    fun scrubHint(startMs: Long, targetMs: Long, durationMs: Long): String {
        val d = targetMs - startMs
        val arrow = if (d >= 0) "»" else "«"
        val sign = if (d >= 0) "+" else "-"
        val total = if (durationMs > 0) " / ${fmt(durationMs)}" else ""
        return "$arrow ${fmt(targetMs)}$total（$sign${fmt(abs(d))}）"
    }

    /** 速度标签：1.0X / 0.75X / 3.0X。 */
    fun speedLabel(v: Float): String = "${v}X"

    /** v1.5.11：双击三区 seek——左快退 / 右快进 / 中间播停，步长与横滑一致（10 秒）。 */
    const val DOUBLE_TAP_TIMEOUT_MS = 300L
    const val DOUBLE_TAP_SEEK_MS = 10_000L

    enum class DoubleTapZone { LEFT, CENTER, RIGHT }

    /** 横坐标落在哪区：左 1/3 快退、右 1/3 快进、中间播停。 */
    fun doubleTapZone(x: Float, width: Float): DoubleTapZone {
        if (width <= 0f) return DoubleTapZone.CENTER
        val ratio = x / width
        return when {
            ratio < 1f / 3f -> DoubleTapZone.LEFT
            ratio > 2f / 3f -> DoubleTapZone.RIGHT
            else -> DoubleTapZone.CENTER
        }
    }

    /** 两次轻点是否构成双击（第二次落在超时窗内；时间倒流不算）。 */
    fun isDoubleTap(nowMs: Long, lastTapMs: Long, timeoutMs: Long = DOUBLE_TAP_TIMEOUT_MS): Boolean =
        lastTapMs > 0L && nowMs >= lastTapMs && nowMs - lastTapMs <= timeoutMs

    /** 双击 seek 目标进度（夹在 0..片长）；中间区返回 null（播停，不 seek）。 */
    fun doubleTapSeekTarget(
        currentMs: Long,
        durationMs: Long,
        zone: DoubleTapZone,
        stepMs: Long = DOUBLE_TAP_SEEK_MS,
    ): Long? {
        val end = if (durationMs > 0) durationMs else Long.MAX_VALUE
        return when (zone) {
            DoubleTapZone.LEFT -> (currentMs - stepMs).coerceIn(0L, end)
            DoubleTapZone.RIGHT -> (currentMs + stepMs).coerceIn(0L, end)
            DoubleTapZone.CENTER -> null
        }
    }
}
