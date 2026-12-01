package com.movieshell.data.store

import android.content.Context
import android.util.Log
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/**
 * 订阅自动刷新状态（v0.46.0）。
 *
 * - 开关：默认开，设置页可关。
 * - 每次后台刷新后记：最后检查时间 + 是否成功。订阅管理页据此标"已失效"。
 */
object SubRefreshStore {
    private const val TAG = "SubRefresh"
    private const val PREFS = "sub_refresh_store"
    private const val KEY_ENABLED = "auto_refresh_enabled"
    private const val KEY_STATUS = "status_json"

    /** v1.5.6：导入状态常量——success 全成、partial 部分展开失败（旧站已保留）、failed 整单失败（旧缓存未动）。 */
    const val STATUS_SUCCESS = "success"
    const val STATUS_PARTIAL = "partial"
    const val STATUS_FAILED = "failed"

    /**
     * 单订阅刷新状态：ok=true 成功；false=失败（标"已失效"）。
     * v1.5.6：加导入明细字段（全带默认值，旧存量 JSON 照常解码）——
     * total 订阅条目数、expanded 本轮新展开数、carriedOver 展开失败沿用旧站数、
     * failed 展开失败且无旧站可沿用的新站数、failedKeys 失败站名（最多 10 个，
     * 只作参考）、invalidEntries 无法解析/缺 key 的条目数、warehouses 多仓子仓数、
     * error 失败原因（截断 120 字）。
     */
    @kotlinx.serialization.Serializable
    data class SubStatus(
        val checkedAt: Long = 0L,
        val ok: Boolean = true,
        val status: String = STATUS_SUCCESS,
        val total: Int = 0,
        val expanded: Int = 0,
        val carriedOver: Int = 0,
        val failed: Int = 0,
        val failedKeys: List<String> = emptyList(),
        val invalidEntries: Int = 0,
        val warehouses: Int = 0,
        val error: String = "",
    )

    private fun prefs(context: Context) =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun isEnabled(context: Context): Boolean =
        prefs(context).getBoolean(KEY_ENABLED, true)

    fun setEnabled(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(KEY_ENABLED, enabled).apply()
    }

    fun recordResult(context: Context, url: String, ok: Boolean) {
        val all = loadAll(context).toMutableMap()
        val prev = all[url]
        // v1.5.6：只更新检查时间与成败，保留 refreshInternal 刚写的导入明细
        // （status/站数/失败站），不许整条覆盖——否则明细刚写完就被这句抹掉。
        all[url] = (prev ?: SubStatus()).copy(checkedAt = System.currentTimeMillis(), ok = ok)
        saveAll(context, all)
    }

    /**
     * v1.5.6：记一条带明细的导入记录（refreshInternal 在成功/部分成功/失败时都写）。
     * 写记录本身失败静默吞掉，不影响导入结果。
     */
    fun recordImport(context: Context, url: String, record: SubStatus) {
        runCatching {
            val all = loadAll(context).toMutableMap()
            all[url] = record
            saveAll(context, all)
        }
    }

    fun statusOf(context: Context, url: String): SubStatus? = loadAll(context)[url]

    private fun loadAll(context: Context): Map<String, SubStatus> = try {
        prefs(context).getString(KEY_STATUS, null)
            ?.let { Json.decodeFromString<Map<String, SubStatus>>(it) }
            .orEmpty()
    } catch (e: Exception) {
        Log.w(TAG, "读刷新状态失败", e)
        emptyMap()
    }

    private fun saveAll(context: Context, all: Map<String, SubStatus>) {
        // 只留最近 100 条，防无限膨胀
        val trimmed = all.entries
            .sortedByDescending { it.value.checkedAt }
            .take(100)
            .associate { it.key to it.value }
        prefs(context).edit()
            .putString(KEY_STATUS, Json.encodeToString(trimmed))
            .apply()
    }
}
