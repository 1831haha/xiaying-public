package com.movieshell.data.novel

import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger

/**
 * 1.5.3 搜索轮次统计：一轮搜索里每个源的明确结局。
 *
 * 背景：此前只有全局 failedSearchNames（NovelSourceEngine.failedSearchLabel），
 * 且单源超时只回空不记失败、120 秒截断后没轮到的源静默丢弃、0 结果 0 过滤的源
 * 根本不发事件——UI 层拼不出“本轮搜了多少源”。改走引擎层轮次统计。
 *
 * 口径（每源恰好定档一次）：
 * - ok：精准过滤后仍有结果；
 * - empty：精准过滤后 0 条（含源本身 0 结果、与结果全被精准滤掉）；
 * - failed：搜索抛异常（取消不算）；
 * - timeout：单源 30 秒 withTimeoutOrNull 回 null；
 * - aborted：被取消 / 整轮 120 秒截断时还没定档的源（不算失败）。
 *
 * 线程：2000+ 源并发写同一份计数，必须用 AtomicInteger；快照不可变，
 * 推给 Compose 前再 copy。started 只记“进了轮次”，launch 是 eager 的、
 * started 瞬间就满 total——加载中进度看 done/total，不看 started/total。
 */
class SearchRoundStats(val total: Int) {

    private val started = AtomicInteger(0)
    private val ok = AtomicInteger(0)
    private val empty = AtomicInteger(0)
    private val failed = AtomicInteger(0)
    private val timeout = AtomicInteger(0)
    private val aborted = AtomicInteger(0)
    private val failedNames = ConcurrentHashMap.newKeySet<String>()
    // GPT 复审 P2-1：size 判断 + add 不是原子的，并发失败会超 50 上限。
    // 用原子配额发号：getAndDecrement 返回旧值，>0 才有名额，最多恰好 50 个名字入库。
    private val failedNameQuota = AtomicInteger(MAX_FAILED_NAMES)

    fun markStarted() {
        started.incrementAndGet()
    }

    fun markOk() {
        ok.incrementAndGet()
    }

    fun markEmpty() {
        empty.incrementAndGet()
    }

    fun markFailed(name: String) {
        failed.incrementAndGet()
        if (failedNameQuota.getAndDecrement() > 0) failedNames.add(name)
    }

    fun markTimeout() {
        timeout.incrementAndGet()
    }

    fun markAborted() {
        aborted.incrementAndGet()
    }

    fun snapshot(cancelled: Boolean = false): Snapshot = Snapshot(
        total = total,
        started = started.get(),
        ok = ok.get(),
        empty = empty.get(),
        failed = failed.get(),
        timeout = timeout.get(),
        aborted = aborted.get(),
        failedNames = failedNames.toList(),
        cancelled = cancelled,
    )

    data class Snapshot(
        val total: Int,
        val started: Int,
        val ok: Int,
        val empty: Int,
        val failed: Int,
        val timeout: Int,
        val aborted: Int,
        val failedNames: List<String>,
        val cancelled: Boolean,
    ) {
        /** 已定档的源数（不含未跑完）。 */
        val done: Int get() = ok + empty + failed + timeout

        /** 本轮是否已无进行中的源。 */
        val finished: Boolean get() = done + aborted >= total
    }

    companion object {
        /** 失败源名留档上限——界面只列明细，不存全量。 */
        const val MAX_FAILED_NAMES = 50
    }
}
