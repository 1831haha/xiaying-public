package com.movieshell.data.novel

import com.movieshell.core.js.LegadoJsEngine
import com.movieshell.domain.model.BookSource
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * v1.5.8：小说源兼容——原版 Legado 写法（多行链 + {{}} 表达式模板）不改写直接跑。
 * 规则原文取自 💰QQ阅读[浏览器] 的原版规则（2026-12-01 沙箱实抓响应结构验证过，
 * 见 /tmp/fixverify/qqbrowser_orig.json）；夹具为该站真实响应裁剪。
 */
class NovelCompat158Test {

    private val searchItemJson = """
        {"author":"辰东","bid":"50765373","categoryInfoV4":"20000:小说:小说,20001:玄幻:玄幻,20002:东方玄幻:东方玄幻","intro":"那一天太阳落下再也没有升起…………………","title":"夜无疆","totalWords":"4329580","updateInfo":"已更新至886章"}
    """.trimIndent()

    private val bookInfoJson = """
        {"resourceID":"1150765373","resourceName":"夜无疆","author":"辰东","summary":"那一天太阳落下再也没有升起…………………","picurl":"https://qbnovel.qq.com/static/5006a9fd0011c4ed4bf0855ecc11dd","tag":"杀伐果断|热血|升级流","subject":"玄幻","userscore":9.5,"isfinish":false,"lastUpdatetime":1796042614,"lastSerialname":"第884章 一夜暴富","contentsize":4344718}
    """.trimIndent()

    private val tocRowJson = """{"serialID":1,"serialName":"第1章 永夜","serialUniqID":"1","isFree":true}"""

    private val adsReadJson = """
        {"ret":0,"errMsg":"","data":{"Content":[{"ContentAnchor":{"BookID":"1150765373","ChapterSeqNo":1},"ChapterInfo":{"Title":"第1章 永夜","ChapterID":"1","IsFree":true},"Content":["那一天太阳落下再也没有升起……\r\n  ***\r\n  永夜，天地漆黑。"]}]}}
    """.trimIndent()

    private fun ctx(baseUrl: String = "https://newopensearch.reader.qq.com/wechat"): LegadoJsEngine.JsCtx {
        val src = BookSource(name = "QQ阅读[浏览器]", url = "https://newopensearch.reader.qq.com")
        return LegadoJsEngine.JsCtx(src.toJsRuleSource(), baseUrl)
    }

    private fun state() = LegadoJsEngine.JsState("newopensearch.reader.qq.com")

    private fun searchItem() =
        LegadoJsEngine.parseJson(searchItemJson)!!

    private fun bookInfo() =
        LegadoJsEngine.parseJson(bookInfoJson)!!

    @Test fun bookUrlMultilineChain() {
        val rule = "\$.bid\n<js>1100000000+parseInt(result)</js>\nhttps://bookshelf.html5.qq.com/qbread/api/novel/intro-info?bookid={{result}}"
        assertEquals(
            "https://bookshelf.html5.qq.com/qbread/api/novel/intro-info?bookid=1150765373",
            LegadoJsEngine.evalJsonField(searchItem(), rule, ctx(), state()),
        )
    }

    @Test fun coverUrlMultilineAtJs() {
        val rule = """
            $.bid
            @js:
            var s = result
            function gt(s){
            	let a = s.slice(-3)
            	if(a<10){
            			n = s.slice(-1)
            		}
            	else if(a<100){
            			n = s.slice(-2)
            		}
            	else{
            			n = a
            		}
            	return n
            }
            "http://wfqqreader-1252317822.image.myqcloud.com/cover/"+gt(s)+"/"+s+"/b_"+s+".jpg"
        """.trimIndent()
        assertEquals(
            "http://wfqqreader-1252317822.image.myqcloud.com/cover/373/50765373/b_50765373.jpg",
            LegadoJsEngine.evalJsonField(searchItem(), rule, ctx(), state()),
        )
    }

    @Test fun kindMultilineCurlyBlocks() {
        val rule = """
            {{$.categoryInfoV4
            ##\d.*?\:(.*?)\:.*?(,|$)##$1$2}}
            {{$.updateInfo##已更新至.*##连载中}}
            ##小说,
        """.trimIndent()
        val v = LegadoJsEngine.evalJsonField(searchItem(), rule, ctx(), state())
        assertTrue("kind 应含连载中，实际：$v", v.contains("连载中"))
        assertTrue("kind 不应残留“小说”，实际：$v", !v.contains("小说"))
    }

    @Test fun introCurlyBlocksWithJavaBridge() {
        val rule = """
            <p>{{(t=String(java.getString('$.tag'))).length?'🏷️   标签：'+t.replace(/\|/g,', '):''}}</p>{{'\n&lrm;'}}
            <p>🔖   简介：{{$.summary}}</p>
        """.trimIndent()
        val v = LegadoJsEngine.evalJsonField(bookInfo(), rule, ctx(), state())
        assertTrue("intro 应含标签，实际：$v", v.contains("标签：杀伐果断, 热血, 升级流"))
        assertTrue("intro 应含简介，实际：$v", v.contains("简介：那一天太阳落下"))
    }

    @Test fun kindJavaPutAndTimeFormat() {
        val rule = """
            {{$.userscore}}分
            {{$.subject}}
            {{java.getString('$.isfinish')=='true'?'已完结':'连载中'}}
            {{java.put('time',String(java.timeFormat(java.getString('$.lastUpdatetime')*1000)).replace(/\//g,'-').replace(/\s.*/,' '))}}
        """.trimIndent()
        val v = LegadoJsEngine.evalJsonField(bookInfo(), rule, ctx(), state())
        assertTrue("kind 应以 9.5分 开头，实际：$v", v.startsWith("9.5分"))
        assertTrue("kind 应含玄幻与连载中，实际：$v", v.contains("玄幻") && v.contains("连载中"))
        // 1796042614 秒 = 2026-12-01 01:23 CST / 2026-11-30 17:23 UTC，时区不同日期差一天，只断言日期形。
        assertTrue("kind 末行应为日期，实际：$v", Regex("2026-11-30|2026-12-01").containsMatchIn(v))
    }

    @Test fun tocUrlSingleLineCurly() {
        val rule = "https://bookshelf.html5.qq.com/qbread/api/book/all-chapter?bookId={{$.resourceID}}"
        assertEquals(
            "https://bookshelf.html5.qq.com/qbread/api/book/all-chapter?bookId=1150765373",
            LegadoJsEngine.evalJsonField(bookInfo(), rule, ctx(), state()),
        )
    }

    @Test fun chapterUrlPostTemplate() {
        val rule = """
            https://novel.html5.qq.com/be-api/content/ads-read,{
            	"method": "POST",
            	"body": {
            		"Scene": "chapter",
            		"ContentAnchorBatch": [
            				{
            				"BookID": "{{baseUrl.match(/bookId=(\d+)/)[1]}}",
            				"ChapterSeqNo": [{{$.serialID}}]
            				}
            			]
            	},
            	"headers": {
            		"Q-GUID": "4aa27c7cf2d9aca3359656ea186488cb"
            	}
            }
        """.trimIndent()
        val tocCtx = ctx("https://bookshelf.html5.qq.com/qbread/api/book/all-chapter?bookId=1150765373")
        val v = LegadoJsEngine.evalJsonField(
            LegadoJsEngine.parseJson(tocRowJson)!!, rule, tocCtx, state(),
        )
        assertTrue("章节地址应为 ads-read POST 模板，实际：$v", v.startsWith("https://novel.html5.qq.com/be-api/content/ads-read,{"))
        assertTrue("BookID 应为 1150765373，实际：$v", v.contains("\"BookID\": \"1150765373\""))
        assertTrue("ChapterSeqNo 应为 [1]，实际：$v", v.contains("\"ChapterSeqNo\": [1]"))
        assertTrue("Q-GUID 头应保留，实际：$v", v.contains("4aa27c7cf2d9aca3359656ea186488cb"))
    }

    @Test fun contentJsonTemplate() {
        val rule = "<p>{{$.data.Content[0].Content}}</p>"
        val v = LegadoJsEngine.evalJsonField(LegadoJsEngine.parseJson(adsReadJson)!!, rule, ctx(), state())
        assertTrue("正文模板应返回 <p> 包裹的正文，实际：$v", v.startsWith("<p>那一天太阳落下"))
        assertTrue("正文应含永夜，实际：$v", v.contains("永夜"))
    }

    @Test fun jsonPathAtJsMultilineCode() {
        // `$.path@js:` 后代码跨行：旧单行路径本来就支持，新多行链不能把它拆坏。
        val rule = "\$.bid@js:\nvar s = result\ns + '!'"
        assertEquals(
            "50765373!",
            LegadoJsEngine.evalJsonField(searchItem(), rule, ctx(), state()),
        )
    }

    @Test fun leadingJsBlockMultilineStillWorks() {
        // 行首 <js> 块内换行：旧行为（result=条目 JSON 文本）不能丢。
        val rule = "<js>\nvar o = JSON.parse(result);\no.title + '|' + o.author\n</js>"
        assertEquals(
            "夜无疆|辰东",
            LegadoJsEngine.evalJsonField(searchItem(), rule, ctx(), state()),
        )
    }

    @Test fun drillDownAfterJsonStep() {
        // `$.data` 后跟 `$.bookInfo`：第二步对上一步的 JSON 产物钻取并替换。
        val root = LegadoJsEngine.parseJson("""{"data":{"bookInfo":{"author":"辰东"}}}""")!!
        assertEquals(
            "辰东",
            LegadoJsEngine.evalJsonField(root, "\$.data\n\$.bookInfo\n\$.author", ctx(), state()),
        )
    }

    @Test fun classPrefixSelectsElements() {
        val html = """
            <html><body>
            <div class="book-img-text"><ul><li><a>第一本</a></li><li><a>第二本</a></li></ul></div>
            <div class="other"><ul><li><a>不算</a></li></ul></div>
            </body></html>
        """.trimIndent()
        val els = LegadoJsEngine.evalListRule(html, "https://m.qidian.com/search", "class.book-img-text@tag.li", ctx(), state())
        assertEquals(2, els.size)
        assertEquals("第一本", els[0].text())
    }

    @Test fun textRulePureCurlyTemplate() {
        val doc = org.jsoup.Jsoup.parse("<html><body></body></html>", "https://bookshelf.html5.qq.com/qbread/api/book/all-chapter?bookId=1150765373")
        val v = LegadoJsEngine.evalTextRule(
            doc,
            "https://bookshelf.html5.qq.com/qbread/api/book/all-chapter?bookId=1150765373",
            "{{baseUrl.match(/bookId=(\\d+)/)[1]}}",
            ctx("https://bookshelf.html5.qq.com/qbread/api/book/all-chapter?bookId=1150765373"),
            state(),
        )
        assertEquals("1150765373", v)
    }

    // ===== v1.5.8 第二块：JSON 详情 + init、JSON 目录 + Referer、POST 章节地址、正文 JSON 模板 =====
    // 原版 💰QQ阅读[浏览器] 规则（见设计简报），地址指到本地 MockWebServer；夹具为 2026-12-01 沙箱实抓响应裁剪。

    private lateinit var server: okhttp3.mockwebserver.MockWebServer

    @org.junit.Before
    fun setUpServer() {
        server = okhttp3.mockwebserver.MockWebServer()
        server.start()
    }

    @org.junit.After
    fun tearDownServer() {
        server.shutdown()
    }

    private fun base() = server.url("/").toString().trimEnd('/')

    private fun json(body: String) = okhttp3.mockwebserver.MockResponse().setBody(body)
        .setHeader("Content-Type", "application/json; charset=utf-8")

    private val introFixture = """
        {"ret":0,"data":{"bookInfo":{"resourceID":"1150765373","resourceName":"夜无疆","author":"辰东","summary":"那一天太阳落下再也没有升起…………………","picurl":"https://qbnovel.qq.com/static/5006a9fd0011c4ed4bf0855ecc11dd","tag":"杀伐果断|热血|升级流","subject":"玄幻","userscore":9.5,"isfinish":false,"lastUpdatetime":1796042614,"lastSerialname":"第884章 一夜暴富","contentsize":4344718}}}
    """.trimIndent()

    private val tocFixture = """
        {"ret":0,"rows":[{"serialID":1,"serialName":"第1章 永夜","serialUniqID":"1","isFree":true},{"serialID":2,"serialName":"第2章 归来","serialUniqID":"2","isFree":true},{"serialID":3,"serialName":"第3章 旧事","serialUniqID":"3","isFree":true}]}
    """.trimIndent()

    /** 原版规则：仅把三个接口地址指到 MockWebServer；ruleSearch.bookUrl 保留原版 `<js>` 段（isJsSource 靠它判 JS 源）。 */
    private fun qqBrowserSource() = BookSource(
        name = "QQ阅读[浏览器]",
        url = "https://newopensearch.reader.qq.com",
        ruleSearchBookUrl = "\$.bid\n<js>1100000000+parseInt(result)</js>\nhttps://bookshelf.html5.qq.com/qbread/api/novel/intro-info?bookid={{result}}",
        ruleBookInit = "\$.data.bookInfo",
        ruleBookName = "\$.resourceName",
        ruleBookAuthor = "\$.author",
        ruleBookCover = "\$.picurl",
        ruleBookIntro = """
            <p>{{(t=String(java.getString('$.tag'))).length?'🏷️   标签：'+t.replace(/\|/g,', '):''}}</p>{{'\n&lrm;'}}
            <p>🔖   简介：{{$.summary}}</p>
        """.trimIndent(),
        ruleBookKind = """
            {{$.userscore}}分
            {{$.subject}}
            {{java.getString('$.isfinish')=='true'?'已完结':'连载中'}}
            {{java.put('time',String(java.timeFormat(java.getString('$.lastUpdatetime')*1000)).replace(/\//g,'-').replace(/\s.*/,' '))}}
        """.trimIndent(),
        ruleBookTocUrl = "${base()}/all-chapter?bookId={{$.resourceID}}",
        ruleTocList = "\$.rows",
        ruleTocTitle = "\$.serialName",
        ruleTocUrl = """
            ${base()}/ads-read,{
            	"method": "POST",
            	"body": {
            		"Scene": "chapter",
            		"ContentAnchorBatch": [
            				{
            				"BookID": "{{baseUrl.match(/bookId=(\d+)/)[1]}}",
            				"ChapterSeqNo": [{{$.serialID}}]
            				}
            			]
            	},
            	"headers": {
            		"Q-GUID": "4aa27c7cf2d9aca3359656ea186488cb"
            	}
            }
        """.trimIndent(),
        ruleContent = "<p>{{$.data.Content[0].Content}}</p>",
    )

    private fun qqBook() = com.movieshell.domain.model.NovelSearchResult(
        sourceKey = "qq-browser",
        remoteId = "${base()}/intro-info?bookid=1150765373",
        title = "夜无疆",
        author = "辰东",
    )

    @Test fun bookSourceInitRoundTrip() {
        val s = qqBrowserSource()
        assertEquals("\$.data.bookInfo", s.ruleBookInit)
        val back = BookSource.fromJson(s.toJson().toString())!!
        assertEquals("\$.data.bookInfo", back.ruleBookInit)
        assertEquals("\$.resourceName", back.ruleBookName)
    }

    @Test fun bookDetailJsonBranchWithInit() = kotlinx.coroutines.runBlocking {
        server.enqueue(json(introFixture))
        val d = NovelSourceEngine.bookDetail(qqBrowserSource(), qqBook())
        assertEquals("夜无疆", d.name)
        assertEquals("辰东", d.author)
        assertTrue("封面应为 picurl，实际：${d.cover}", d.cover.startsWith("https://qbnovel.qq.com/static/"))
        assertTrue("kind 应含 9.5分/玄幻/连载中，实际：${d.kind}", d.kind.contains("9.5分") && d.kind.contains("玄幻") && d.kind.contains("连载中"))
        assertTrue("intro 应含标签与简介，实际：${d.intro}", d.intro.contains("标签：杀伐果断, 热血, 升级流") && d.intro.contains("简介：那一天太阳落下"))
        // v1.5.8 fix1（TA P1-1）：intro 的 <p> 模板与 &lrm; 实体不得原样上屏。
        assertTrue("intro 不应含 <p> 与 &lrm;，实际：${d.intro}", !d.intro.contains("<p>") && !d.intro.contains("&lrm;"))
    }

    @Test fun chaptersJsonBranchWithReferer() = kotlinx.coroutines.runBlocking {
        server.enqueue(json(introFixture))
        server.enqueue(json(tocFixture))
        val chapters = NovelSourceEngine.chapters(qqBrowserSource(), qqBook())
        assertEquals(3, chapters.size)
        assertEquals("第1章 永夜", chapters[0].title)
        assertEquals("第2章 归来", chapters[1].title)
        assertTrue("章节地址应为 ads-read POST 模板，实际：${chapters[0].url}", chapters[0].url.startsWith("${base()}/ads-read,{"))
        assertTrue("BookID 应为 1150765373，实际：${chapters[0].url}", chapters[0].url.contains("\"BookID\": \"1150765373\""))
        assertTrue("ChapterSeqNo 应为 [2]，实际：${chapters[1].url}", chapters[1].url.contains("\"ChapterSeqNo\": [2]"))
        // 请求顺序：详情页（tocUrl 求值）→ 目录页；目录请求带 Referer=详情页 origin+path（fix1：不带查询串）。
        val detailReq = server.takeRequest(5, java.util.concurrent.TimeUnit.SECONDS)!!
        assertTrue(detailReq.path!!.contains("/intro-info"))
        val tocReq = server.takeRequest(5, java.util.concurrent.TimeUnit.SECONDS)!!
        assertTrue(tocReq.path!!.contains("/all-chapter?bookId=1150765373"))
        assertEquals("${base()}/intro-info", tocReq.getHeader("Referer"))
    }

    @Test fun contentPostJsonBody() = kotlinx.coroutines.runBlocking {
        server.enqueue(json(adsReadJson))
        val chapterUrl = """${base()}/ads-read,{
        	"method": "POST",
        	"body": {
        		"Scene": "chapter",
        		"ContentAnchorBatch": [
        				{
        				"BookID": "1150765373",
        				"ChapterSeqNo": [1]
        				}
        			]
        	},
        	"headers": {
        		"Q-GUID": "4aa27c7cf2d9aca3359656ea186488cb"
        	}
        }"""
        val chapter = com.movieshell.domain.model.ChapterMeta(0, "第1章 永夜", chapterUrl)
        val r = NovelSourceEngine.content(qqBrowserSource(), chapter)
        assertTrue("正文应成功，实际：$r", r is com.movieshell.domain.model.ContentResult.Ok)
        val text = (r as com.movieshell.domain.model.ContentResult.Ok).text
        assertTrue("正文应含开头，实际：$text", text.contains("那一天太阳落下再也没有升起"))
        assertTrue("正文应含永夜，实际：$text", text.contains("永夜"))
        val req = server.takeRequest(5, java.util.concurrent.TimeUnit.SECONDS)!!
        assertEquals("POST", req.method)
        assertTrue("POST 体应按 JSON 发，实际：${req.getHeader("Content-Type")}", req.getHeader("Content-Type")!!.startsWith("application/json"))
        val body = req.body.readUtf8()
        assertTrue("POST 体应含 BookID，实际：$body", body.contains("1150765373"))
        assertTrue("POST 体应含 ChapterSeqNo，实际：$body", body.contains("ChapterSeqNo"))
        // v1.5.8 fix1（TA P2-3）：POST 链路透传 referer（原先 POST 分支丢掉）。
        assertEquals("${base()}/", req.getHeader("Referer"))
    }

    @Test fun chaptersRelativeUrlsCompletedAndSameHostReferer() = kotlinx.coroutines.runBlocking {
        // v1.5.8 fix1（TA P1-2 + P2-2）：相对 tocUrl/章节地址按详情页/目录页补全；
        // 目录 Referer 只同 host 带、只带 origin+path。走非 JS 路径（ruleSearchBookUrl 去掉 <js> 段）。
        val detail = """{"ret":0,"data":{"bookInfo":{"resourceID":"1150765373","resourceName":"夜无疆","author":"辰东","summary":"简介文本","picurl":"https://qbnovel.qq.com/static/x.jpg","tag":"热血|升级流","subject":"玄幻","userscore":9.5,"isfinish":false,"lastUpdatetime":1796042614,"lastSerialname":"第1章","toc":"/toc-rel"}}}"""
        val toc = """{"ret":0,"rows":[{"serialID":1,"serialName":"第1章 永夜","relUrl":"/c/1.html"},{"serialID":2,"serialName":"第2章 归来","relUrl":"/c/2.html"}]}"""
        server.enqueue(json(detail))
        server.enqueue(json(toc))
        val source = qqBrowserSource().copy(
            ruleSearchBookUrl = "\$.bid",
            ruleBookTocUrl = "{{$.toc}}",
            ruleTocList = "\$.rows",
            ruleTocTitle = "\$.serialName",
            ruleTocUrl = "\$.relUrl",
        )
        val chapters = NovelSourceEngine.chapters(source, qqBook())
        assertEquals(2, chapters.size)
        assertEquals("${base()}/c/1.html", chapters[0].url)
        assertEquals("${base()}/c/2.html", chapters[1].url)
        val detailReq = server.takeRequest(5, java.util.concurrent.TimeUnit.SECONDS)!!
        assertTrue(detailReq.path!!.contains("/intro-info"))
        val tocReq = server.takeRequest(5, java.util.concurrent.TimeUnit.SECONDS)!!
        assertEquals("/toc-rel", tocReq.path)
        assertEquals("${base()}/intro-info", tocReq.getHeader("Referer"))
    }

    @Test fun chaptersJsRuleRenderingHtmlFallsBackToCss() = kotlinx.coroutines.runBlocking {
        // v1.5.8 fix1（TA P2-1）：<js> 把 JSON 渲染成 HTML 再走 CSS 的老源，目录门控
        // 不再误判进 JSON 分支，应落回 HTML 路径解析出章节。走 JS 路径（原版 <js> 段保留）。
        val toc = """{"html":"<ul><li><a href=\"/c/1.html\">第1章 永夜</a></li><li><a href=\"/c/2.html\">第2章 归来</a></li></ul>"}"""
        server.enqueue(json(introFixture))
        server.enqueue(json(toc))
        val source = qqBrowserSource().copy(
            ruleBookTocUrl = "${base()}/toc-js?bookId={{$.resourceID}}",
            ruleTocList = "<js>JSON.parse(result).html</js>ul li",
            ruleTocTitle = "a@text",
            ruleTocUrl = "a@href",
        )
        val chapters = NovelSourceEngine.chapters(source, qqBook())
        assertEquals(2, chapters.size)
        assertEquals("第1章 永夜", chapters[0].title)
        assertEquals("${base()}/c/1.html", chapters[0].url)
        assertEquals("第2章 归来", chapters[1].title)
        assertEquals("${base()}/c/2.html", chapters[1].url)
    }
}
