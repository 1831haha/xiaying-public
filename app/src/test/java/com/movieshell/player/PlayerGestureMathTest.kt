package com.movieshell.player

import org.junit.Assert.assertEquals
import org.junit.Test

class PlayerGestureMathTest {
    @Test
    fun dragRightSeeksForwardLeftBackward() {
        val dur = 40 * 60_000L // span = 10 min (capped)
        assertEquals(600_000L, PlayerGestureMath.scrubSpanMs(dur))
        assertEquals(60_000L + 300_000L, PlayerGestureMath.scrubTarget(60_000L, 500f, 1000f, dur))
        assertEquals(0L, PlayerGestureMath.scrubTarget(60_000L, -500f, 1000f, dur))
        assertEquals(dur, PlayerGestureMath.scrubTarget(dur - 1000, 1000f, 1000f, dur))
    }

    @Test
    fun shortVideoSpanAndHint() {
        assertEquals(60_000L, PlayerGestureMath.scrubSpanMs(30_000L))
        assertEquals("« 00:50 / 05:00（-00:10）", PlayerGestureMath.scrubHint(60_000L, 50_000L, 300_000L))
        assertEquals("» 1:00:00（+00:30）", PlayerGestureMath.scrubHint(3_570_000L, 3_600_000L, 0L))
    }

    @Test
    fun progressRatioRoundTripKeepsLongPrecision() {
        // v1.3.21 L12：比值驱动进度条——10 小时视频的毫秒不再进 Float。
        val dur = 10 * 3600_000L
        assertEquals(0.5f, PlayerGestureMath.progressRatioMs(5 * 3600_000L, dur))
        assertEquals(0f, PlayerGestureMath.progressRatioMs(0L, dur))
        assertEquals(0f, PlayerGestureMath.progressRatioMs(123L, 0L))
        assertEquals(1f, PlayerGestureMath.progressRatioMs(dur + 1000L, dur))
        // 往返误差只剩 Float 比值本身的尾数（10 小时约 2ms），不是毫秒转 Float 的丢精度。
        val pos = 12_345_678L
        val back = PlayerGestureMath.ratioToMs(PlayerGestureMath.progressRatioMs(pos, dur), dur)
        org.junit.Assert.assertTrue(kotlin.math.abs(back - pos) <= 5L)
        assertEquals(0L, PlayerGestureMath.ratioToMs(0.5f, 0L))
        assertEquals(dur, PlayerGestureMath.ratioToMs(1.5f, dur))
    }

    @Test
    fun scrubTargetLongVideoStaysExact() {
        // v1.3.21 L12：10 小时视频拖满一屏仍是整 10 分钟跨度，不被 Float 截断。
        val dur = 10 * 3600_000L
        assertEquals(600_000L + 60_000L, PlayerGestureMath.scrubTarget(60_000L, 1000f, 1000f, dur))
        assertEquals(dur, PlayerGestureMath.scrubTarget(dur - 1000L, 1000f, 1000f, dur))
        assertEquals(60_600L, PlayerGestureMath.scrubTarget(60_000L, 1f, 1000f, dur))
    }

    @Test
    fun doubleTapZoneSplitsIntoThirds() {
        // v1.5.11：双击三区——左 1/3 快退、右 1/3 快进、中间播停；边界落在中间区。
        assertEquals(PlayerGestureMath.DoubleTapZone.LEFT, PlayerGestureMath.doubleTapZone(0f, 900f))
        assertEquals(PlayerGestureMath.DoubleTapZone.LEFT, PlayerGestureMath.doubleTapZone(299f, 900f))
        assertEquals(PlayerGestureMath.DoubleTapZone.CENTER, PlayerGestureMath.doubleTapZone(300f, 900f))
        assertEquals(PlayerGestureMath.DoubleTapZone.CENTER, PlayerGestureMath.doubleTapZone(450f, 900f))
        assertEquals(PlayerGestureMath.DoubleTapZone.CENTER, PlayerGestureMath.doubleTapZone(600f, 900f))
        assertEquals(PlayerGestureMath.DoubleTapZone.RIGHT, PlayerGestureMath.doubleTapZone(601f, 900f))
        assertEquals(PlayerGestureMath.DoubleTapZone.RIGHT, PlayerGestureMath.doubleTapZone(900f, 900f))
        assertEquals(PlayerGestureMath.DoubleTapZone.CENTER, PlayerGestureMath.doubleTapZone(100f, 0f))
    }

    @Test
    fun doubleTapWindowOnlyCountsSecondTapInTime() {
        // v1.5.11：300ms 内第二击才算双击；无上一击、超窗一律不算。
        assertEquals(true, PlayerGestureMath.isDoubleTap(1300L, 1000L))
        assertEquals(true, PlayerGestureMath.isDoubleTap(1300L, 1000L, 300L))
        assertEquals(false, PlayerGestureMath.isDoubleTap(1301L, 1000L))
        assertEquals(false, PlayerGestureMath.isDoubleTap(1000L, 0L))
        assertEquals(false, PlayerGestureMath.isDoubleTap(500L, 1000L))
    }

    @Test
    fun doubleTapSeekStepsTenSecondsAndClamps() {
        // v1.5.11：双击步长与横滑一致（10 秒），两端夹住；中间区不 seek。
        val dur = 300_000L
        assertEquals(50_000L, PlayerGestureMath.doubleTapSeekTarget(60_000L, dur, PlayerGestureMath.DoubleTapZone.LEFT))
        assertEquals(70_000L, PlayerGestureMath.doubleTapSeekTarget(60_000L, dur, PlayerGestureMath.DoubleTapZone.RIGHT))
        assertEquals(0L, PlayerGestureMath.doubleTapSeekTarget(5_000L, dur, PlayerGestureMath.DoubleTapZone.LEFT))
        assertEquals(dur, PlayerGestureMath.doubleTapSeekTarget(dur - 5_000L, dur, PlayerGestureMath.DoubleTapZone.RIGHT))
        assertEquals(null, PlayerGestureMath.doubleTapSeekTarget(60_000L, dur, PlayerGestureMath.DoubleTapZone.CENTER))
    }
}
