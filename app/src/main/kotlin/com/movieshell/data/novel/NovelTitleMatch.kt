package com.movieshell.data.novel

/**
 * 1.5.3 换源严格匹配：书名归一化相等（非严格 ==）。
 *
 * 找书页的“精准”是包含语义（书名/作者含关键词即留），换源是全等语义
 * （必须是同一本书）。过滤点在换源弹窗本地，不进共用管线。
 *
 * 归一化规则（写死，配单测 NovelTitleMatchTest）：
 * - 去首尾书名号与包裹符：《》〈〉「」『』“”——在循环里重复剥，
 *   营销词剥掉后露出的书名号也要剥（如《夜无疆》无弹窗）；
 * - 全角 ASCII 转半角（仅 U+FF01–U+FF5E 与 U+3000，不做全量 NFKC，
 *   避免“①”→“1”这类误合并）；
 * - 去全部空白（含全角空格、&nbsp; 实体）；
 * - 小写折叠（中文无副作用，英文名有效）；
 * - 循环剥离末尾括注：圆括号 / 方括号整段（如“全本”“校对版”）；整包
 *   （如【夜无疆】、（夜无疆））剥掉外层一对，前缀（如（精校版）夜无疆）
 *   也剥；但“第X部/卷/季/册/集/篇”不剥（续集误合并，见 TA 复审 P1-4）；
 * - 去尾部营销词：最新章节 / 全文阅读 / 免费阅读 / 无弹窗 / txt下载；
 * - 不剥离冒号后的副标题（“书名：卷一”视为不同书，防误合并的安全侧）。
 */
object NovelTitleMatch {

    /** 书名号与包裹符：首尾剥离用。 */
    private val WRAPPERS = charArrayOf(
        '《', '》', '〈', '〉', '「', '」', '『', '』', '“', '”', '"', '\'',
    )

    /** 末尾括注：左括号 -> 右括号。 */
    private val BRACKET_PAIRS = listOf(
        '(' to ')', '（' to '）', '[' to ']', '\u3010' to '\u3011',
    )

    /** 尾部营销词（已小写，normalize 里先做小写折叠再比）。 */
    private val MARKETING_TAILS = listOf(
        "最新章节", "全文阅读", "免费阅读", "无弹窗", "txt下载",
    )

    /** 作者未知标记：视同缺失，不扣分（只收通用占位写法，不收真笔名）。 */
    private val UNKNOWN_AUTHORS = setOf("佚名", "未知", "unknown", "未知作者", "不详", "暂无作者", "作者未知", "匿名")

    /** 续集标记：括注内容是“第X部/卷/季/册/集/篇”时不剥，防续集误合并。 */
    private fun isSequelMarker(inner: String): Boolean =
        inner.contains('第') && inner.any { it in "部卷季册集篇" }

    /** 全角 ASCII（含全角空格）转半角；其他字符原样。 */
    private fun toHalfWidth(ch: Char): Char = when {
        ch == '　' -> ' '
        ch in '！'..'～' -> (ch.code - 0xFEE0).toChar()
        else -> ch
    }

    fun normalize(title: String): String {
        var s = title.replace("&nbsp;", "").trim().trim(*WRAPPERS)
        s = s.map(::toHalfWidth).joinToString("")
        s = s.filterNot { it.isWhitespace() }.lowercase()
        // 循环剥离首尾包裹符、末尾括注、开头括注与营销词，直到一轮无变化。
        // 包裹符必须在循环里剥：营销词在包裹符外面时（如《夜无疆》无弹窗），
        // 先剥营销词才会露出书名号，只在开头剥一次就漏了（GPT 复审 P1-1）。
        // 注意：（ ）【 】不进 WRAPPERS——放进去会把“夜无疆（全本）”尾巴的
        // ）先吃掉，括注就剥不下来了；整包/前缀走下面的括注分支（TA 复审 P1-4）。
        var changed: Boolean
        do {
            changed = false
            val unwrapped = s.trim(*WRAPPERS)
            if (unwrapped != s) {
                s = unwrapped
                changed = true
            }
            for ((open, close) in BRACKET_PAIRS) {
                if (s.endsWith(close)) {
                    val idx = s.lastIndexOf(open)
                    if (idx > 0) {
                        // 末尾括注：续集标记不剥（斗罗大陆（第二部）≠斗罗大陆）。
                        if (!isSequelMarker(s.substring(idx + 1, s.length - 1))) {
                            s = s.substring(0, idx)
                            changed = true
                        }
                    } else if (idx == 0 && s.length >= 2) {
                        // 整包：【夜无疆】/（夜无疆）剥掉外层一对。
                        s = s.substring(1, s.length - 1)
                        changed = true
                    }
                } else if (s.startsWith(open)) {
                    // 开头括注：（精校版）夜无疆 → 夜无疆；续集前缀不剥。
                    val closeIdx = s.indexOf(close)
                    if (closeIdx > 0 && closeIdx < s.length - 1 &&
                        !isSequelMarker(s.substring(1, closeIdx))
                    ) {
                        s = s.substring(closeIdx + 1)
                        changed = true
                    }
                }
            }
            for (tail in MARKETING_TAILS) {
                if (s.endsWith(tail)) {
                    s = s.dropLast(tail.length)
                    changed = true
                }
            }
        } while (changed)
        return s
    }

    /** 两书名归一化后相等，且归一化结果非空。 */
    fun matches(title: String, target: String): Boolean {
        val a = normalize(title)
        val b = normalize(target)
        return a.isNotEmpty() && a == b
    }

    /**
     * 作者比对：2=相同，1=未知（任一侧空/佚名），0=明确冲突。
     * 作者归一化只做格式处理（全半角/空白/大小写），不合并笔名。
     */
    fun authorRank(a: String?, b: String?): Int {
        val na = normalizeAuthor(a)
        val nb = normalizeAuthor(b)
        if (na.isEmpty() || nb.isEmpty()) return 1
        return if (na == nb) 2 else 0
    }

    private fun normalizeAuthor(author: String?): String {
        if (author.isNullOrBlank()) return ""
        var s = author.replace("&nbsp;", "")
            .map(::toHalfWidth).joinToString("")
            .filterNot { it.isWhitespace() }.lowercase()
        // TA 复审 P2：去“作者：”前缀与尾部“著”，减少“作者不一致”误标。
        s = s.removePrefix("作者:")
        if (s.endsWith("著") && s.length > 1) s = s.dropLast(1)
        return if (s in UNKNOWN_AUTHORS) "" else s
    }
}
