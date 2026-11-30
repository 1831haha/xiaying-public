package com.movieshell.data.novel

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** 1.5.3 换源严格匹配：书名归一化相等 + 作者软条件。 */
class NovelTitleMatchTest {

    @Test fun matchesPlainAndWrapped() {
        assertTrue(NovelTitleMatch.matches("夜无疆", "夜无疆"))
        assertTrue(NovelTitleMatch.matches("《夜无疆》", "夜无疆"))
        assertTrue(NovelTitleMatch.matches("夜 无疆", "夜无疆"))
        assertTrue(NovelTitleMatch.matches("夜　无疆", "夜无疆"))
        assertTrue(NovelTitleMatch.matches("Ｎｉｇｈｔ", "Night"))
    }

    @Test fun matchesStripsTrailingParenAndMarketing() {
        assertTrue(NovelTitleMatch.matches("夜无疆（全本）", "夜无疆"))
        assertTrue(NovelTitleMatch.matches("夜无疆（全本）（校对版）", "夜无疆"))
        assertTrue(NovelTitleMatch.matches("夜无疆无弹窗", "夜无疆"))
        assertTrue(NovelTitleMatch.matches("夜无疆TXT下载", "夜无疆"))
    }

    // GPT 复审 P1-1：书名号在营销词外面时，剥完营销词要再剥一次书名号。
    @Test fun matchesWrappedWithMarketingSuffix() {
        assertTrue(NovelTitleMatch.matches("《夜无疆》无弹窗", "夜无疆"))
        assertTrue(NovelTitleMatch.matches("《夜无疆》最新章节", "夜无疆"))
        assertTrue(NovelTitleMatch.matches("《夜无疆》（全本）", "夜无疆"))
        assertTrue(NovelTitleMatch.matches("《夜无疆》最新章节无弹窗", "夜无疆"))
        assertTrue(NovelTitleMatch.matches("“夜无疆”无弹窗", "夜无疆"))
        assertTrue(NovelTitleMatch.matches("《夜无疆》（全本）免费阅读", "夜无疆"))
        assertFalse(NovelTitleMatch.matches("《长夜无疆》无弹窗", "夜无疆"))
    }

    // TA 复审 P1-4：整包/开头括注也剥；续集标记不剥，防续集误合并。
    @Test fun matchesWholeWrappedAndPrefixParen() {
        assertTrue(NovelTitleMatch.matches("【夜无疆】", "夜无疆"))
        assertTrue(NovelTitleMatch.matches("（夜无疆）", "夜无疆"))
        assertTrue(NovelTitleMatch.matches("（精校版）夜无疆", "夜无疆"))
        assertTrue(NovelTitleMatch.matches("夜无疆【全本】", "夜无疆"))
        assertFalse(NovelTitleMatch.matches("斗罗大陆（第二部）", "斗罗大陆"))
        assertFalse(NovelTitleMatch.matches("斗罗大陆（第一卷）", "斗罗大陆"))
        assertFalse(NovelTitleMatch.matches("（第二部）夜无疆", "夜无疆"))
    }

    @Test fun rejectsDifferentBookAndVolume() {
        assertFalse(NovelTitleMatch.matches("长夜无疆", "夜无疆"))
        assertFalse(NovelTitleMatch.matches("夜无疆：第一卷", "夜无疆"))
        assertFalse(NovelTitleMatch.matches("夜无疆之…", "夜无疆"))
        assertFalse(NovelTitleMatch.matches("", "夜无疆"))
        assertFalse(NovelTitleMatch.matches("（全本）", "夜无疆"))
    }

    @Test fun authorRankSameUnknownConflict() {
        assertEquals(2, NovelTitleMatch.authorRank("辰东", "辰东"))
        assertEquals(2, NovelTitleMatch.authorRank("辰 东", "辰东"))
        assertEquals(1, NovelTitleMatch.authorRank(null, "辰东"))
        assertEquals(1, NovelTitleMatch.authorRank("", "辰东"))
        assertEquals(1, NovelTitleMatch.authorRank("佚名", "辰东"))
        // GPT 复审 P2-2：通用占位写法也视同未知，不判冲突。
        assertEquals(1, NovelTitleMatch.authorRank("未知作者", "辰东"))
        assertEquals(1, NovelTitleMatch.authorRank("不详", "辰东"))
        assertEquals(1, NovelTitleMatch.authorRank("暂无作者", "辰东"))
        assertEquals(1, NovelTitleMatch.authorRank("作者未知", "辰东"))
        // TA 复审 P2：“匿名”也视同未知；“作者：”前缀与尾部“著”不算名字。
        assertEquals(1, NovelTitleMatch.authorRank("匿名", "辰东"))
        assertEquals(2, NovelTitleMatch.authorRank("作者：辰东", "辰东"))
        assertEquals(2, NovelTitleMatch.authorRank("辰东著", "辰东"))
        assertEquals(0, NovelTitleMatch.authorRank("辰东", "天蚕土豆"))
    }
}
