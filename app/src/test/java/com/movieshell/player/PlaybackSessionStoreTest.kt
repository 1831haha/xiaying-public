package com.movieshell.player

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 1.5.7 异常恢复候选判定：点播、有剧 id、有进度、没看完（95% 口径
 * 与首页继续观看一致）。纯函数，不碰 SharedPreferences。
 * 本地 harness 不编 player/，只走云构建（与 HistoryDedupTest 同口径）。
 */
class PlaybackSessionStoreTest {

    private fun entry(
        kind: String = "vod",
        vodId: String = "123",
        positionMs: Long = 60_000L,
        durationMs: Long = 600_000L,
    ) = HistoryEntry(
        title = "T", url = "https://x/1.m3u8",
        positionMs = positionMs, durationMs = durationMs,
        kind = kind, vodId = vodId,
    )

    @Test
    fun normalUnfinished_isCandidate() {
        assertTrue(isCrashResumeCandidate(entry()))
    }

    @Test
    fun finishedOver95_notCandidate() {
        assertFalse(isCrashResumeCandidate(entry(positionMs = 580_000L)))
    }

    @Test
    fun noVodId_notCandidate() {
        assertFalse(isCrashResumeCandidate(entry(vodId = "")))
    }

    @Test
    fun zeroPosition_notCandidate() {
        assertFalse(isCrashResumeCandidate(entry(positionMs = 0L)))
    }

    @Test
    fun live_notCandidate() {
        assertFalse(isCrashResumeCandidate(entry(kind = "live")))
    }

    @Test
    fun unknownDuration_withPosition_isCandidate() {
        assertTrue(isCrashResumeCandidate(entry(durationMs = 0L)))
    }
}
