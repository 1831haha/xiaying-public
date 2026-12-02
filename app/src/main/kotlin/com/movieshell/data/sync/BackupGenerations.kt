package com.movieshell.data.sync

import java.io.File

/**
 * v1.5.11：每日自动备份多代滚动（DsPlayer 三层备份思路）。
 *
 * 世代文件（全部在 filesDir 私有目录内）：
 * [最新] backup_daily.json、[第 1 代] backup_daily_1.json、[第 2 代] backup_daily_2.json。
 * 每天写新备份前先滚动：最新 → 第 1 代，第 1 代 → 第 2 代，第 2 代删掉。
 * 纯文件操作，无 Android 依赖，可独立单测。
 */
object BackupGenerations {
    /** 保留代数（含最新）。 */
    const val MAX_GENERATIONS = 3

    const val LATEST_FILE_NAME = "backup_daily.json"

    fun generationFileName(index: Int): String =
        if (index == 0) LATEST_FILE_NAME else "backup_daily_$index.json"

    /** 文件名反推代号：最新=0，第 1 代=1，第 2 代=2，其他=-1。 */
    fun generationIndex(file: File): Int {
        if (file.name == LATEST_FILE_NAME) return 0
        val i = file.name.removePrefix("backup_daily_").removeSuffix(".json").toIntOrNull() ?: -1
        return if (i in 1 until MAX_GENERATIONS) i else -1
    }

    /** 展示用代标签（最新/第 1 代/第 2 代）。 */
    fun generationLabel(file: File): String =
        when (generationIndex(file)) {
            0 -> "最新"
            1 -> "第 1 代"
            2 -> "第 2 代"
            else -> file.name
        }

    /** 世代文件（新→旧，按代号排，只含已存在的文件）。 */
    fun listGenerations(dir: File): List<File> =
        (0 until MAX_GENERATIONS)
            .map { File(dir, generationFileName(it)) }
            .filter { it.isFile }
            .sortedBy { generationIndex(it) }

    /** 滚动一代：删掉最老代，其余各后移一代；最新位置空出来给新备份写。 */
    fun rotate(dir: File) {
        val oldest = File(dir, generationFileName(MAX_GENERATIONS - 1))
        if (oldest.isFile) oldest.delete()
        for (index in MAX_GENERATIONS - 2 downTo 1) {
            val src = File(dir, generationFileName(index))
            if (src.isFile) src.renameTo(File(dir, generationFileName(index + 1)))
        }
        val latest = File(dir, LATEST_FILE_NAME)
        if (latest.isFile) latest.renameTo(File(dir, generationFileName(1)))
    }

    /**
     * v1.5.11 fix1（TA P2-2）：新一代落盘——调用方先把新备份写进同目录临时文件
     * 再调这里：先滚动旧代，再把临时文件改名成最新。写失败时不调这里，
     * 世代链不动（旧写法先滚后写，写失败 + WorkManager retry 会一轮轮
     * 滚掉三代）。改名失败返回 false：旧最新已滚成第 1 代，数据不丢，
     * 只是整体后移一代（同目录改名失败极罕见）。
     */
    fun commitNewGeneration(dir: File, tmp: File): Boolean {
        rotate(dir)
        return tmp.renameTo(File(dir, LATEST_FILE_NAME))
    }
}
