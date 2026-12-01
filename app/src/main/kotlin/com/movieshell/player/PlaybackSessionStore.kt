package com.movieshell.player

import android.content.Context

/**
 * 1.5.7 异常恢复：播放中会话脏标记。
 *
 * 原理很简单：播着的时候把标记写成脏（每次存进度都顺手标一次），
 * 正常离开播放器时清掉。下次冷启动发现标记还是脏的，说明上次是被杀/
 * 闪退、不是用户正常退出，就弹一次恢复提示。
 * 标记用 commit() 同步落盘——apply() 只改内存，被杀时可能还没写盘，
 * 标记就丢了（与 HistoryStore.saveProgress 用 commit() 是同一理由）。
 */
object PlaybackSessionStore {

    private const val PREFS_NAME = "playback_session"
    private const val KEY_DIRTY = "dirty"

    private fun prefs(context: Context) =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    /** 标脏：正在播。只在非直播存进度时调（直播没有进度，恢复它没意义）。 */
    fun markDirty(context: Context) {
        prefs(context).edit().putBoolean(KEY_DIRTY, true).commit()
    }

    /** 清掉：正常离开播放器，或恢复提示已弹过一次。 */
    fun clearDirty(context: Context) {
        prefs(context).edit().putBoolean(KEY_DIRTY, false).commit()
    }

    /** 上次是不是没正常退出就没了（被杀/闪退）。 */
    fun isDirty(context: Context): Boolean =
        prefs(context).getBoolean(KEY_DIRTY, false)
}

/**
 * 异常恢复候选：点播、有剧 id、有进度、没看完。
 * 95% 口径与首页继续观看的过滤一致（HomeScreen.reloadWatchHistory）。
 * 纯函数，单测见 PlaybackSessionStoreTest。
 */
fun isCrashResumeCandidate(entry: HistoryEntry): Boolean =
    entry.kind == "vod" && entry.vodId.isNotBlank() && entry.positionMs > 0L &&
        !(entry.durationMs > 0 && entry.positionMs >= entry.durationMs * 0.95)
