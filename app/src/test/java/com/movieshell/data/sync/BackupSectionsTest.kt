package com.movieshell.data.sync

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 1.5.7 分层恢复：列出备份文件里实际带有的段。纯函数，不碰 Context。
 * 本地 harness 不编 data/sync，只走云构建（与 BackupV2Test 同口径）。
 */
class BackupSectionsTest {

    private fun backupJson(vararg keys: String): String {
        val body = keys.joinToString(",") { "\"$it\": []" }
        return """{"version": 2, $body}"""
    }

    @Test
    fun allSections_listedInOrder() {
        val json = backupJson(
            "apiSources", "activeRules", "follow", "bookshelf", "music",
            "live", "history", "bookSources", "musicSources", "ruleFiles",
        )
        assertEquals(BackupManager.BackupSection.values().toList(), BackupManager.listSections(json))
    }

    @Test
    fun partialSections_onlyPresentListed() {
        val json = backupJson("apiSources", "history")
        assertEquals(
            listOf(BackupManager.BackupSection.API_SOURCES, BackupManager.BackupSection.HISTORY),
            BackupManager.listSections(json),
        )
    }

    @Test
    fun invalidJson_emptyList() {
        assertTrue(BackupManager.listSections("{not json").isEmpty())
        assertTrue(BackupManager.listSections("{}").isEmpty())
    }

    @Test
    fun unsupportedVersion_emptyList() {
        assertTrue(BackupManager.listSections("""{"version": 3, "apiSources": []}""").isEmpty())
    }
}
