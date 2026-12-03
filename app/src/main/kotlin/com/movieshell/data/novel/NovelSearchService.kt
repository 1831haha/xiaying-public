package com.movieshell.data.novel

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.os.IBinder
import android.os.PowerManager
import com.movieshell.core.log.LogBus

/**
 * v1.5.12：搜书前台服务——找书页默认跑完全部书源（无 120 秒封顶），1639 个
 * 源一轮可能跑几分钟；息屏后只持 partial wake lock 跑不完：
 * - Doze 会掐网且无视唤醒锁（Android 官方文档 Doze restrictions：
 *   "Suspends network access"、"Ignores wake locks"；Android 7+ 息屏
 *   即进轻度 Doze，静置再进深度 Doze，网络只在维护窗口放行）；
 * - 前台服务是正路：进程进前台态、联网不受限（官方 Power management
 *   resource limits，app state 表：running a foreground service →
 *   Network "No restrictions"），且免于 App Standby 判闲置。
 * 所以服务内再持 partial wake lock（保 CPU 不睡、协程真在跑），双保险。
 * 搜索进行中常驻通知一条，跑完/取消/离页即撤（VM 在轮次 finally 里停）。
 * dataSync 类型：API 34+ 单次最长 6 小时，本轮最长约 80 分钟（1639 源 /
 * 10 并发 × 30 秒单源超时），够用。
 * 注意：本文件只用 framework API（不用 androidx / Notify / MainActivity），
 * 小说本地单测 harness 能直接编它，别把新依赖引进来。
 */
class NovelSearchService : Service() {

    private var wakeLock: PowerManager.WakeLock? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        // v1.5.12（WorkBuddy 审稿 P2）：一进门就先拉起前台——旧写法只在
        // ACTION_START 时才 startForeground，搜索极快结束或用户秒退时
        // VM 的 stopService 可能先于 onStartCommand 跑到，系统侧可能抛
        // ForegroundServiceDidNotStartInTimeException（start/stop 的
        // runCatching 拦不住系统侧抛错）。intent 为空时关键词用空串。
        acquireWakeLock()
        startForeground(
            NOTIFICATION_ID,
            buildNotification(intent?.getStringExtra(EXTRA_KEYWORD).orEmpty()),
        )
        if (intent?.action != ACTION_START) stopSelf()
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        releaseWakeLock()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun acquireWakeLock() {
        if (wakeLock?.isHeld == true) return
        val pm = getSystemService(POWER_SERVICE) as PowerManager
        wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "movieshell:novel-search").apply {
            setReferenceCounted(false)
            acquire()
        }
    }

    private fun releaseWakeLock() {
        runCatching { wakeLock?.takeIf { it.isHeld }?.release() }
        wakeLock = null
    }

    /** 常驻通知：点通知回 App（只用 launcher 入口，不依赖 MainActivity/路由）。 */
    private fun buildNotification(keyword: String): Notification {
        val nm = getSystemService(NOTIFICATION_SERVICE) as NotificationManager
        if (nm.getNotificationChannel(CHANNEL_ID) == null) {
            nm.createNotificationChannel(
                NotificationChannel(CHANNEL_ID, "搜书", NotificationManager.IMPORTANCE_LOW),
            )
        }
        val builder = Notification.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_menu_search)
            .setContentTitle("正在搜书")
            .setContentText("搜「$keyword」中，跑完全部书源后自动消失")
            .setOngoing(true)
        packageManager.getLaunchIntentForPackage(packageName)?.let { launchIntent ->
            builder.setContentIntent(
                PendingIntent.getActivity(
                    this, 0, launchIntent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
                ),
            )
        }
        return builder.build()
    }

    companion object {
        private const val TAG = "NovelSearchService"
        private const val NOTIFICATION_ID = 9005
        private const val CHANNEL_ID = "novel_search"
        private const val ACTION_START = "com.movieshell.data.novel.NovelSearchService.START"
        private const val EXTRA_KEYWORD = "keyword"

        /** 搜索开始时拉起前台服务（常驻通知 + 唤醒锁）；失败不抛，搜索本身继续跑。 */
        fun start(context: Context, keyword: String) {
            runCatching {
                // minSdk 26，Context.startForegroundService 直接可用，不用 ContextCompat。
                context.startForegroundService(
                    Intent(context, NovelSearchService::class.java).apply {
                        action = ACTION_START
                        putExtra(EXTRA_KEYWORD, keyword)
                    },
                )
            }.onFailure { LogBus.w(TAG, "搜书前台服务启动失败（息屏可能跑不完）：${it.message}") }
        }

        /** 搜索结束/取消/离页时撤掉前台服务（通知与唤醒锁随 onDestroy 释放）。 */
        fun stop(context: Context) {
            runCatching { context.stopService(Intent(context, NovelSearchService::class.java)) }
                .onFailure { LogBus.w(TAG, "搜书前台服务停止失败：${it.message}") }
        }
    }
}
