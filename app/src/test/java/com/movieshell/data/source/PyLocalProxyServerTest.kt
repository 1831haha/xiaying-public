package com.movieshell.data.source

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PyLocalProxyServerTest {
    @Test
    fun shouldStopIdleOnlyAfterTimeout() {
        // v1.5.11：空闲停服阈值 10 分钟；边界内不算，超限才停。
        assertEquals(10 * 60 * 1000L, PyLocalProxyServer.IDLE_STOP_TIMEOUT_MS)
        val timeout = PyLocalProxyServer.IDLE_STOP_TIMEOUT_MS
        assertFalse(PyLocalProxyServer.shouldStopIdle(1_000_000L, 1_000_000L))
        assertFalse(PyLocalProxyServer.shouldStopIdle(1_000_000L + timeout, 1_000_000L))
        assertTrue(PyLocalProxyServer.shouldStopIdle(1_000_000L + timeout + 1, 1_000_000L))
        // 从未用过（lastUsed=0）与时间倒流都不停。
        assertFalse(PyLocalProxyServer.shouldStopIdle(1_000_000L, 0L))
        assertFalse(PyLocalProxyServer.shouldStopIdle(999_999L, 1_000_000L))
    }

    @Test
    fun shouldStopIdleSkipsWhilePlaybackActive() {
        // v1.5.11 fix1（WorkBuddy P1-1）：播放会话存活（含暂停）时不算空闲，
        // 暂停超 10 分钟也不停服；会话结束恢复正常空闲停服。
        val timeout = PyLocalProxyServer.IDLE_STOP_TIMEOUT_MS
        assertFalse(PyLocalProxyServer.shouldStopIdle(1_000_000L + timeout + 1, 1_000_000L, playbackActive = true))
        assertTrue(PyLocalProxyServer.shouldStopIdle(1_000_000L + timeout + 1, 1_000_000L, playbackActive = false))
    }

    @Test
    fun playbackActiveFlagRoundTrip() {
        PyLocalProxyServer.setPlaybackActive(true)
        assertTrue(PyLocalProxyServer.isPlaybackActive())
        PyLocalProxyServer.setPlaybackActive(false)
        assertFalse(PyLocalProxyServer.isPlaybackActive())
    }
}
