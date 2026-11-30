package com.movieshell.data.novel

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** 1.5.3 搜索轮次统计：计数、快照不可变、失败名上限。 */
class NovelSearchRoundTest {

    @Test fun countsOutcomes() {
        val round = SearchRoundStats(5)
        repeat(5) { round.markStarted() }
        round.markOk()
        round.markEmpty()
        round.markFailed("A")
        round.markTimeout()
        val snap = round.snapshot()
        assertEquals(5, snap.total)
        assertEquals(5, snap.started)
        assertEquals(1, snap.ok)
        assertEquals(1, snap.empty)
        assertEquals(1, snap.failed)
        assertEquals(1, snap.timeout)
        assertEquals(0, snap.aborted)
        assertEquals(4, snap.done)
        assertFalse(snap.finished)
        assertEquals(listOf("A"), snap.failedNames)
    }

    @Test fun abortedCompletesRound() {
        val round = SearchRoundStats(2)
        round.markOk()
        round.markAborted()
        val snap = round.snapshot()
        assertTrue(snap.finished)
        assertEquals(1, snap.done)
    }

    @Test fun snapshotIsImmutable() {
        val round = SearchRoundStats(2)
        round.markOk()
        val snap = round.snapshot()
        round.markOk()
        assertEquals(1, snap.ok)
        assertEquals(2, round.snapshot().ok)
    }

    @Test fun failedNamesCappedAt50() {
        val round = SearchRoundStats(60)
        repeat(60) { round.markFailed("源$it") }
        assertEquals(50, round.snapshot().failedNames.size)
        assertEquals(60, round.snapshot().failed)
    }

    // GPT 复审 P2-1：20 线程各报 10 次失败，入库的名字仍不多于 50 个。
    @Test fun failedNamesCappedUnderConcurrency() {
        val round = SearchRoundStats(200)
        val threads = (0 until 20).map { t ->
            Thread { repeat(10) { round.markFailed("源${t}_$it") } }
        }
        threads.forEach { it.start() }
        threads.forEach { it.join() }
        assertEquals(200, round.snapshot().failed)
        assertTrue(round.snapshot().failedNames.size <= 50)
    }

    @Test fun cancelledFlag() {
        val round = SearchRoundStats(3)
        assertFalse(round.snapshot().cancelled)
        assertTrue(round.snapshot(cancelled = true).cancelled)
    }
}
