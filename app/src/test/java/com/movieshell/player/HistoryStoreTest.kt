package com.movieshell.player

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 1.5.7 历史导入解析：纯函数，不碰 SharedPreferences。
 * 本地 harness 不编 player/，只走云构建（与 HistoryDedupTest 同口径）。
 */
class HistoryStoreTest {

    @Test
    fun validArray_parses() {
        val raw = """[{"title":"斗破苍穹","url":"https://x/1.m3u8","positionMs":60000,"durationMs":600000,"kind":"vod","vodId":"123","episodeIndex":4,"sourceType":"sub","sourceKey":"k"}]"""
        val list = HistoryStore.parseHistoryJson(raw)
        assertEquals(1, list?.size)
        assertEquals("斗破苍穹", list?.first()?.title)
        assertEquals(4, list?.first()?.episodeIndex)
    }

    @Test
    fun invalidJson_returnsNull() {
        assertNull(HistoryStore.parseHistoryJson("{not json"))
    }

    @Test
    fun objectNotArray_returnsNull() {
        assertNull(HistoryStore.parseHistoryJson("""{"title":"x"}"""))
    }

    @Test
    fun unknownFields_tolerated() {
        val raw = """[{"title":"T","url":"https://x/1","positionMs":1,"futureField":"zzz"}]"""
        assertEquals(1, HistoryStore.parseHistoryJson(raw)?.size)
    }

    @Test
    fun emptyArray_parsesEmpty() {
        assertTrue(HistoryStore.parseHistoryJson("[]")?.isEmpty() == true)
    }

    private fun entry(url: String, timestamp: Long, vodId: String = "v1", episodeIndex: Int = 0) =
        HistoryEntry(
            title = "T", url = url, positionMs = 1000L, timestamp = timestamp,
            vodId = vodId, episodeIndex = episodeIndex, sourceType = "sub", sourceKey = "k",
        )

    @Test
    fun mergeCount_newEntry_counts() {
        assertEquals(1, HistoryStore.countMergeableEntries(listOf(entry("https://x/1", 2000L)), emptyList()))
    }

    @Test
    fun mergeCount_olderFileEntry_notCounted() {
        val local = listOf(entry("https://x/1", 3000L))
        assertEquals(0, HistoryStore.countMergeableEntries(listOf(entry("https://x/1", 2000L)), local))
    }

    @Test
    fun mergeCount_newerFileEntry_countsAsUpdate() {
        val local = listOf(entry("https://x/1", 2000L))
        assertEquals(1, HistoryStore.countMergeableEntries(listOf(entry("https://x/1", 3000L)), local))
    }

    @Test
    fun mergeCount_sameTimestamp_reimport_countsZero() {
        val local = listOf(entry("https://x/1", 2000L))
        assertEquals(0, HistoryStore.countMergeableEntries(listOf(entry("https://x/1", 2000L)), local))
    }

    @Test
    fun mergeCount_duplicateInFile_countsOnce() {
        // 同身份（同源同剧同集）两条不同 url：文件内只留时间戳最新的一条，只算 1 条。
        val file = listOf(entry("https://x/1", 2000L), entry("https://x/2", 3000L))
        assertEquals(1, HistoryStore.countMergeableEntries(file, emptyList()))
    }
}
