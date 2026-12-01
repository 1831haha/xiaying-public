package com.movieshell.data.store

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * 1.5.7：按片比例记忆顺序索引的纯函数。
 * SharedPreferences 部分（读写索引、重建、删旧键）只走云构建的整包单测；
 * 这里只钉 trim 的顺序语义。
 */
class PlayerSettingsResizeOrderTest {

    @Test
    fun `trim_appendsNewKeyToTail`() {
        assertEquals(
            listOf("a", "b", "c"),
            PlayerSettings.trimResizeModeOrder(listOf("a", "b"), "c", 50),
        )
    }

    @Test
    fun `trim_movesExistingKeyToTail`() {
        // 再次设置同一部片：它变最新，不再是最旧的。
        assertEquals(
            listOf("b", "c", "a"),
            PlayerSettings.trimResizeModeOrder(listOf("a", "b", "c"), "a", 50),
        )
    }

    @Test
    fun `trim_dropsOldestOverMax`() {
        assertEquals(
            listOf("b", "c", "d"),
            PlayerSettings.trimResizeModeOrder(listOf("a", "b", "c"), "d", 3),
        )
    }

    @Test
    fun `trim_maxOneKeepsOnlyLatest`() {
        assertEquals(
            listOf("b"),
            PlayerSettings.trimResizeModeOrder(listOf("a"), "b", 1),
        )
    }

    @Test
    fun `trim_reSettingAtMaxDoesNotDropOthers`() {
        assertEquals(
            listOf("a", "c", "b"),
            PlayerSettings.trimResizeModeOrder(listOf("a", "b", "c"), "b", 3),
        )
    }
}
