package com.movieshell.data.source_mgr

import com.movieshell.core.log.LogBus
import com.movieshell.data.source.PhpCliEngine
import com.movieshell.core.util.SearchSlowSourceFilter
import com.movieshell.domain.model.CategoryType
import com.movieshell.domain.model.Episode
import com.movieshell.domain.model.FilterGroup
import com.movieshell.domain.model.Site
import com.movieshell.domain.model.Vod
import com.movieshell.domain.model.VodDetail
import com.movieshell.domain.model.isCmsSite
import com.movieshell.domain.model.isJavaSpider
import com.movieshell.domain.model.isNovelOrComic
import com.movieshell.domain.model.isPhpSite
import com.movieshell.domain.model.isPySite
import com.movieshell.domain.model.isType4Site
import com.movieshell.domain.model.isUnsupportedSite
import com.movieshell.domain.model.isWebParseSite
import com.movieshell.domain.model.WebParseSiteKeyPrefix
import com.movieshell.domain.model.toSite
import com.movieshell.data.source.CmsApi
import com.movieshell.data.store.SourceHealthStore
import com.movieshell.data.source.ParseApi
import com.movieshell.data.source.TvBoxConfigParser
import com.movieshell.data.source.Type4Api
import com.movieshell.data.source.Type4PlayResult
import com.movieshell.data.source.Type4SourceEngine
import com.movieshell.domain.source.SourceEngine
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.launch
import kotlinx.coroutines.supervisorScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withTimeout
import java.util.concurrent.ConcurrentHashMap

/**
 * 聚合搜索的单站点结果分组：站点 + 该站点的搜索结果。
 */
data class SiteSearchResult(val site: Site, val vods: List<Vod>)

/**
 * 站源聚合层：UI / ViewModel 只跟这个类打交道。
 *
 * 职责：
 *  1. loadFromConfig() 解析 TVBox 订阅 JSON，沉淀可用站源列表；
 *  2. 按 site 把 home/category/detail/search 分发："php:" 走 PhpCliEngine（零端口 CLI，
 *     有请求才跑 php，跑完退出，解析复用 Type4Api）、csp_ 开头的 Java spider 站走 SpiderEngine
 *     （v0.8.0：按订阅下载 jar，DexClassLoader 动态加载执行）、type=0/1 走 CmsApi、type=4 走 Type4Api（api 是 PHP 脚本的
 *     HTTP 地址，壳子只发 HTTP 解析 JSON）、PY 站（type=3 且 api 以 .py 结尾）走 PY 引擎、
 *     drpy 站（api 以 .js 结尾）走 drpy 引擎；小说/漫画站（扩展字段"类型"）跳过 home/search；
 *     订阅展开的子站点（key 前缀 "sub:"）走 SubSiteEngines 的按站引擎；
 *  3. parseEpisodes() 把详情里的 vod_play_from / vod_play_url 对齐成 Episode 列表。
 */
class SiteRepository(
    private val cmsApi: CmsApi = CmsApi(),
    private val drpyEngine: SourceEngine? = null,
    private val pyEngine: SourceEngine? = null,
    private val type4Api: Type4Api = Type4Api()
) {

    private val sites = mutableListOf<Site>()

    companion object {
        private const val TAG = "SiteRepo"

        /** v0.101.0：聚合搜索并发上限，20 个源齐发会被反爬封 IP。 */
        private const val SEARCH_MAX_CONCURRENCY = 4

        /**
         * v0.187.0 H04：按站 key 记最近一次失败原因（内存态，不落盘）。
         * 放伴生对象：调用方常新建 SiteRepository 实例，实例字段会在实例间丢原因，
         * 伴生 map 才能让“这次调用空结果有没有原因”在不同实例间也可查。
         * 语义是最近一次：每次入口调用先清、本次失败再记；空结果且查无原因 =
         * 源确实没数据，空结果且有原因 = 执行失败（UI 空态展示延期，见任务说明）。
         */
        private val lastFailureBySite = ConcurrentHashMap<String, String>()

        /**
         * v0.188.0 M28：最近一次 searchAll 里失败的源（超时 + 普通失败，
         * 去重按源名）。供结果页脚汇总“X 个源失败”用，口径与
         * SearchSlowSourceFilter 的 skippedLabel 同款（VM 侧拼进页脚文案）。
         * 注意：无结果但无失败原因的源是“确实没数据”，不计入失败。
         */
        @Volatile
        var lastSearchFailedCount: Int = 0
            private set
        @Volatile
        var lastSearchFailedNames: List<String> = emptyList()
            private set

        /** 最近一次聚合搜索的失败汇总文案，null=本次无源失败。 */
        fun failedSearchLabel(): String? =
            if (lastSearchFailedCount > 0) "$lastSearchFailedCount 个源失败" else null

        /** searchAll 内部写失败汇总的唯一入口（private set 只能由伴生内写）。 */
        internal fun recordSearchFailed(names: Set<String>) {
            lastSearchFailedNames = names.sorted()
            lastSearchFailedCount = names.size
        }
    }

    /** 最近一次失败原因（按站）：null = 最近一次调用无失败（或未跑过）。 */
    fun lastFailureReason(site: Site): String? = lastFailureBySite[site.key]

    /** 最近一次失败原因（按站 key）。 */
    fun lastFailureReason(siteKey: String): String? = lastFailureBySite[siteKey]

    /** v0.101.0：聚合搜索并发限流（与小说/音乐模块各自独立）。 */
    private val searchSemaphore = Semaphore(SEARCH_MAX_CONCURRENCY)

    /**
     * v0.7.2：带日志的 runCatching。失败记 LogBus.E，返回 null。
     * v0.187.0 H04：失败同时按站 key 记进 [lastFailureBySite]，不再只记日志、
     * 调用方仍对空结果一无所知；异常没带 message 时用类名兜底，不记空原因。
     */
    private inline fun <T> logged(site: Site, op: String, block: () -> T): T? =
        runCatching(block)
            .onFailure {
                val reason = it.message?.takeIf { m -> m.isNotBlank() }
                    ?: it::class.java.simpleName
                lastFailureBySite[site.key] = reason
                LogBus.e(TAG, "$op 失败：$reason")
            }
            .getOrNull()

    /**
     * v0.218.0（S23）：按站取引擎的唯一分发——原来 home／category／detail／
     * search 各写一遍 if-else 链，分支必须处处对齐（注释里 M15 就是补漏的
     * 证据）；现在分发只此一处，五路＋失败原因桥接都调它。
     * 顺序与原来一致：PHP → spider → 小说漫画（跳过）→ 本地 drpy 合成站
     * （search 的 local:drpy: 规则，home／category／detail／filters 一并对齐，
     * 原来这些路把本地规则误走到 Type4Api）→ type4 → CMS → PY →
     * 不支持（跳过）→ 其余 drpy。
     */
    private enum class EngineRoute { Php, JavaSpider, SkipNovel, Drpy, Type4, Cms, Py, SkipUnsupported }

    private fun route(site: Site): EngineRoute = when {
        site.isPhpSite() -> EngineRoute.Php
        site.isJavaSpider() -> EngineRoute.JavaSpider
        site.isNovelOrComic() -> EngineRoute.SkipNovel
        site.key == "drpy:active" || site.key.startsWith("local:drpy:") -> EngineRoute.Drpy
        site.isType4Site() -> EngineRoute.Type4
        site.isCmsSite() -> EngineRoute.Cms
        site.isPySite() -> EngineRoute.Py
        site.isUnsupportedSite() -> EngineRoute.SkipUnsupported
        else -> EngineRoute.Drpy
    }

    private fun logSkipUnsupported(site: Site) {
        LogBus.w(TAG, "不支持的站源，已跳过：${site.name} type=${site.type} api=${site.api.take(80)}")
    }

    /**
     * v1.1.5 分层第 1 批：按站取 SourceEngine（Drpy/Py/Type4 三路）。
     * 分辨率与 [route] 共用：订阅子站优先用 SubSiteEngines 的专属引擎，否则回退
     * 构造时传入的默认引擎；Type4 用共享 [type4Api] 绑站适配器。
     * Cms/Php/JavaSpider/小说/不支持站不在本接口覆盖内，返回 null，调用方走原有分支。
     * home/category/detail/search/filters 与失败原因桥接都调它，引擎分辨率只此一处。
     */
    private fun engineFor(site: Site): SourceEngine? = when (route(site)) {
        EngineRoute.Drpy -> subOr(drpyEngine) { drpyEngineFor(site) }
        EngineRoute.Py -> subOr(pyEngine) { pyEngineFor(site) }
        EngineRoute.Type4 -> Type4SourceEngine(site, type4Api)
        else -> null
    }

    /**
     * v0.187.0 H04：引擎“没抛异常但交了空结果”时的原因桥接。
     * 引擎内部失败（如 V8 超时、Type4 请求失败、PHP 退出码）只写自家 lastError、
     * 不抛异常，logged 抓不到；空结果时把对应引擎的 lastError 记进按站 map，
     * 已有 logged 记的原因不覆盖（putIfAbsent）。非空结果不记。
     */
    private fun recordEngineFailureIfEmpty(site: Site, isEmpty: Boolean) {
        if (!isEmpty) return
        // v0.218.0（S23）：与五路共用 route()——原来这里另写一串 when，
        // 注释还得提醒“必须与分流严格对齐”；现在对齐由构造保证。
        // CMS 站没有 lastError 载体、小说站是主动跳过，都不能误读默认
        // drpy 引擎的旧原因；JavaSpider v1.5.1 起走 SpiderEngine.lastErrorFor。
        val reason = when (route(site)) {
            EngineRoute.Php -> PhpCliEngine.lastErrorFor(PhpCliEngine.scriptNameForSite(site.key, site.api))
            EngineRoute.Type4, EngineRoute.Py, EngineRoute.Drpy -> engineFor(site)?.lastError
            EngineRoute.JavaSpider -> SpiderEngine.lastErrorFor(site.key)
            EngineRoute.Cms, EngineRoute.SkipNovel, EngineRoute.SkipUnsupported -> null
        } ?: return
        lastFailureBySite.putIfAbsent(site.key, reason)
    }

    /**
     * 从 TVBox 订阅 JSON 载入站源。
     * 过滤掉 api/key 为空的无效条目；返回本次载入的有效站源。
     *
     * v0.171.0：先载入到临时结构、校验通过才替换现有列表——非法订阅
     * （顶层无 sites 数组）直接保留旧站源并返回旧列表，不再先 clear 再载入
     * 导致旧站源被清空。合法订阅里的重复站源按 key 与归一化 URL 去重
     * （key 相同、或 URL 仅差尾斜杠/域名大小写/默认端口时算同一站源，首条胜出）。
     */
    @Synchronized
    fun loadFromConfig(json: String): List<Site> {
        if (!TvBoxConfigParser.hasSitesArray(json)) {
            LogBus.w(TAG, "非法订阅：顶层无 sites 数组，已保留现有 ${sites.size} 个站源")
            return getEnabledSites()
        }
        val config = TvBoxConfigParser.parseConfig(json)
        val fresh = config.sites
            .filter { it.api.isNotBlank() && it.key.isNotBlank() }
            .map { it.toSite() }
            .distinctBy { normalizeSiteKey(it) }
        if (fresh.isEmpty()) {
            // sites 数组合法但过滤后一条有效站源都没有：同样不清空旧列表，
            // 否则一次残缺订阅就能把现有站源全部抹掉
            LogBus.w(TAG, "订阅 sites 数组无有效条目，已保留现有 ${sites.size} 个站源")
            return getEnabledSites()
        }
        sites.clear()
        sites += fresh
        return getEnabledSites()
    }

    /** 去重键：key（去空白）+ 归一化 URL；同一站源的不同写法落到同一键。 */
    private fun normalizeSiteKey(site: Site): String {
        val key = site.key.trim()
        val url = site.api.trim().removeSuffix("/").let { raw ->
            runCatching {
                val schemeEnd = raw.indexOf("://")
                if (schemeEnd < 0) return@let raw
                val scheme = raw.substring(0, schemeEnd).lowercase()
                val rest = raw.substring(schemeEnd + 3)
                val hostEnd = rest.indexOf('/')
                val hostPort = if (hostEnd < 0) rest else rest.substring(0, hostEnd)
                val path = if (hostEnd < 0) "" else rest.substring(hostEnd)
                val host = hostPort.substringBefore(':').lowercase()
                val port = hostPort.substringAfter(':', "")
                val defaultPort = if (scheme == "https") "443" else "80"
                val hostPart = if (port.isBlank() || port == defaultPort) host else "$host:$port"
                "$scheme://$hostPart$path"
            }.getOrDefault(raw)
        }
        return "$key|$url"
    }

    /** 当前可用的全部站源。 */
    @Synchronized
    fun getEnabledSites(): List<Site> = sites.toList()

    /** 按 key 取站源，找不到返回 null。 */
    @Synchronized
    fun findSite(key: String): Site? = sites.find { it.key == key }

    /** 首页推荐/最新：PHP 走 CLI 引擎；小说漫画站明确不支持，返回空；csp_ 站走 SpiderEngine。 */
    suspend fun home(site: Site): List<Vod> {
        lastFailureBySite.remove(site.key)
        LogBus.i(TAG, "home site=${site.name}")
        val r = when (route(site)) {
            EngineRoute.Php -> logged(site, "php.home ${site.name}") { PhpCliEngine.home(scriptName = PhpCliEngine.scriptNameForSite(site.key, site.api)) }.orEmpty()
            EngineRoute.JavaSpider -> logged(site, "spider.home ${site.name}") { SpiderEngine.home(site) }.orEmpty()
            EngineRoute.SkipNovel -> emptyList() // 小说/漫画站：只做视频点播，跳过
            EngineRoute.Type4 -> logged(site, "type4.home ${site.name}") { engineFor(site)?.home() }.orEmpty()
            EngineRoute.Cms -> logged(site, "cms.home ${site.name}") { cmsApi.home(site) }.orEmpty()
            EngineRoute.Py -> logged(site, "py.home ${site.name}") { engineFor(site)?.home() }.orEmpty()
            // v0.188.0 M15：未知类型/地址不再静默按 drpy 跑，明确走不支持空态。
            EngineRoute.SkipUnsupported -> {
                logSkipUnsupported(site)
                emptyList()
            }
            EngineRoute.Drpy -> logged(site, "drpy.home ${site.name}") { engineFor(site)?.home() }.orEmpty()
        }
        recordEngineFailureIfEmpty(site, r.isEmpty())
        LogBus.i(TAG, "home site=${site.name} 结果 ${r.size} 条")
        return r
    }

    /**
     * 分类：Pair(分类列表, 当前分类第 pg 页)。
     * @param filter drpy 站筛选键→选中值（对应规则 filter_url 里 {{fl.键名}} 的键名）；
     * UI 筛选器后续接入后传入，当前调用方传空 map 即按规则默认值渲染。
     */
    suspend fun category(
        site: Site,
        tid: String,
        pg: Int,
        filter: Map<String, String> = emptyMap()
    ): Pair<List<CategoryType>, List<Vod>> {
        lastFailureBySite.remove(site.key)
        LogBus.i(TAG, "category site=${site.name} tid=$tid pg=$pg")
        val r = when (route(site)) {
            EngineRoute.Php -> run {
                val script = PhpCliEngine.scriptNameForSite(site.key, site.api)
                val types = logged(site, "php.categories ${site.name}") { PhpCliEngine.categories(scriptName = script) }.orEmpty()
                if (tid.isBlank()) types to emptyList()
                else types to (logged(site, "php.category ${site.name}") { PhpCliEngine.category(tid = tid, pg = pg, scriptName = script) }.orEmpty())
            }
            EngineRoute.JavaSpider -> logged(site, "spider.category ${site.name}") { SpiderEngine.category(site, tid, pg) }
                .orEmptyCategory()
            // v0.188.0 M15：category 补小说站跳过分支，与 home/search 口径对齐
            // （此前小说站进分类仍走引擎链路）。
            EngineRoute.SkipNovel -> emptyList<CategoryType>() to emptyList()
            EngineRoute.Type4 -> {
                val engine = engineFor(site)
                logged(site, "type4.categories ${site.name}") { engine?.categories() }.orEmpty() to
                    logged(site, "type4.category ${site.name}") { engine?.category(tid, pg, filter) }.orEmpty()
            }
            EngineRoute.Cms -> logged(site, "cms.category ${site.name}") { cmsApi.category(site, tid, pg) }
                .orEmptyCategory()
            EngineRoute.Py -> {
                val engine = engineFor(site)
                logged(site, "py.categories ${site.name}") { engine?.categories() }.orEmpty() to
                    logged(site, "py.category ${site.name}") { engine?.category(tid, pg, filter) }.orEmpty()
            }
            EngineRoute.SkipUnsupported -> {
                logSkipUnsupported(site)
                emptyList<CategoryType>() to emptyList()
            }
            EngineRoute.Drpy -> emptyList<CategoryType>() to
                logged(site, "drpy.category ${site.name}") { engineFor(site)?.category(tid, pg, filter) }.orEmpty()
        }
        recordEngineFailureIfEmpty(site, r.second.isEmpty())
        LogBus.i(TAG, "category site=${site.name} 结果 ${r.second.size} 条")
        return r
    }

    private fun Pair<List<CategoryType>, List<Vod>>?.orEmptyCategory(): Pair<List<CategoryType>, List<Vod>> =
        this ?: (emptyList<CategoryType>() to emptyList())

    /**
     * drpy 站某分类的筛选定义（规则 filter 分组），给 UI 筛选器用。
     * 非 drpy 站 / 规则没配 filter 时返回空列表。
     * v0.188.0 M15：filters 口径与 home/search 对齐——小说/漫画站明确跳过
     * （此前小说站 api 若以 .js 结尾会走到 drpy 筛选，与 home/search 的
     * 跳过口径不一致）。UI 侧说明：筛选入口只在 filters 非空时展示，
     * 非 drpy 站本来就没有筛选定义，返回空即等于隐藏筛选入口，不另起一套 UI。
     */
    suspend fun filters(site: Site, tid: String): List<FilterGroup> {
        // v0.218.0（S23）：drpy 判定与 search 的 local:drpy: 分流对齐——
        // 原来 isDrpySite 排除 type=4，local:drpy: 站（type=4、api 是 .js 路径）
        // 能搜能播却拿不到筛选定义；现在 route() 统一认 drpy。
        if (route(site) != EngineRoute.Drpy) return emptyList()
        lastFailureBySite.remove(site.key)
        val result = runCatching { engineFor(site)?.filters(tid) }
            .onFailure {
                val reason = it.message?.takeIf { m -> m.isNotBlank() } ?: it::class.java.simpleName
                lastFailureBySite[site.key] = reason
                LogBus.e(TAG, "drpy.filters ${site.name} 失败：$reason")
            }
            .getOrNull().orEmpty()
        recordEngineFailureIfEmpty(site, result.isEmpty())
        return result
    }

    /** 详情。 */
    suspend fun detail(site: Site, vodId: String): VodDetail {
        lastFailureBySite.remove(site.key)
        LogBus.i(TAG, "detail site=${site.name} id=$vodId")
        val r = when (route(site)) {
            EngineRoute.Php -> logged(site, "php.detail ${site.name}") { PhpCliEngine.detail(vodId = vodId, scriptName = PhpCliEngine.scriptNameForSite(site.key, site.api)) }
                ?: VodDetail(vodId = vodId)
            EngineRoute.JavaSpider -> logged(site, "spider.detail ${site.name}") { SpiderEngine.detail(site, vodId) }
                ?: VodDetail(vodId = vodId)
            // v0.188.0 M15：detail 补小说站跳过分支，与 home/search 口径对齐。
            EngineRoute.SkipNovel -> VodDetail(vodId = vodId)
            EngineRoute.Type4 -> logged(site, "type4.detail ${site.name}") { engineFor(site)?.detail(vodId) }
                ?: VodDetail(vodId = vodId)
            EngineRoute.Cms -> logged(site, "cms.detail ${site.name}") { cmsApi.detail(site, vodId) }
                ?: VodDetail(vodId = vodId)
            EngineRoute.Py -> logged(site, "py.detail ${site.name}") { engineFor(site)?.detail(vodId) }
                ?: VodDetail(vodId = vodId)
            EngineRoute.SkipUnsupported -> {
                logSkipUnsupported(site)
                VodDetail(vodId = vodId)
            }
            EngineRoute.Drpy -> logged(site, "drpy.detail ${site.name}") { engineFor(site)?.detail(vodId) }
                ?: VodDetail(vodId = vodId)
        }
        recordEngineFailureIfEmpty(site, r.vodName.isBlank() && r.vodPlayUrl.isBlank())
        LogBus.i(TAG, "detail site=${site.name} 播放源 ${if (r.vodPlayUrl.isBlank()) "空" else "有数据"}")
        // v0.14.5：详情播放地址明细（截断）
        if (r.vodPlayUrl.isNotBlank()) {
            LogBus.i(TAG, "detail playUrl: ${r.vodPlayUrl.take(150)}${if (r.vodPlayUrl.length > 150) "..." else ""}")
        }
        if (r.vodPlayFrom.isNotBlank()) {
            LogBus.i(TAG, "detail playFrom: ${r.vodPlayFrom.take(100)}")
        }
        // v1.1.31：健康分记账——有剧名或播放地址=成功；空详情且有失败原因=失败
        if (r.vodName.isNotBlank() || r.vodPlayUrl.isNotBlank()) SourceHealthStore.recordSuccess(site.key)
        else if (lastFailureReason(site) != null) SourceHealthStore.recordFailure(site.key)
        return r
    }

    /** 搜索；站源声明 searchable=0 时直接返回空，不发请求。非 CMS 站走 drpy/PY 引擎。 */
    suspend fun search(site: Site, wd: String): List<Vod> {
        lastFailureBySite.remove(site.key)
        if (!site.searchable || wd.isBlank()) return emptyList()
        LogBus.i(TAG, "search site=${site.name} wd=$wd")
        // v1.1.0：通用网页源合成站（key=webparse:）不走 route() 五路分发——
        // 网页源只进聚合搜索，不进首页/分类/详情的 SiteRepository 链路
        // （详情走 WebParseSourceManager 的激活站链路，见 goDetail）。
        val r = if (site.isWebParseSite()) {
            logged(site, "webparse.search ${site.name}") {
                val fileName = site.key.removePrefix(WebParseSiteKeyPrefix)
                WebParseSourceManager.listSites().firstOrNull { it.fileName == fileName }
                    ?.let { WebParseSourceManager.searchSite(it, wd) }
                    .orEmpty()
            }.orEmpty()
        } else when (route(site)) {
            EngineRoute.Php -> logged(site, "php.search ${site.name}") { PhpCliEngine.search(wd = wd, scriptName = PhpCliEngine.scriptNameForSite(site.key, site.api)) }.orEmpty()
            EngineRoute.JavaSpider -> logged(site, "spider.search ${site.name}") { SpiderEngine.search(site, wd) }.orEmpty()
            EngineRoute.SkipNovel -> emptyList() // 小说/漫画站：只做视频点播，跳过
            EngineRoute.Type4 -> logged(site, "type4.search ${site.name}") { engineFor(site)?.search(wd) }.orEmpty()
            EngineRoute.Cms -> logged(site, "cms.search ${site.name}") { cmsApi.search(site, wd) }.orEmpty()
            EngineRoute.Py -> logged(site, "py.search ${site.name}") { engineFor(site)?.search(wd) }.orEmpty()
            EngineRoute.SkipUnsupported -> {
                logSkipUnsupported(site)
                emptyList()
            }
            // v0.189.0／v0.190.0：本地 drpy 合成站（key=drpy:active，type=4）
            // 与逐条搜本地规则的 local:drpy: 站先于 type4 分发（见 route()），
            // 否则会被当成 PHP 远端站走 Type4Api、建不出 URL。
            EngineRoute.Drpy -> logged(site, "drpy.search ${site.name}") { engineFor(site)?.search(wd) }.orEmpty()
        }
        recordEngineFailureIfEmpty(site, r.isEmpty())
        LogBus.i(TAG, "search site=${site.name} 结果 ${r.size} 条")
        return r
    }

    /**
     * v0.191.0：单源聚合搜索（searchAll / searchAllFlow 共用，禁各写一份）。
     * 语义与旧 searchAll 内联版逐字一致：限流 + 单源 15 秒超时 + 超时才计慢源 +
     * 调用方取消透传 + 内部失败（logged 吞成空）按失败原因计入失败源。
     */
    private suspend fun searchOneSite(
        site: Site,
        wd: String,
        timeoutMs: Long,
        failedNames: MutableSet<String>,
    ): SiteSearchResult {
        var failed = false
        val vods = try {
            searchSemaphore.withPermit {
                withTimeout(timeoutMs) { search(site, wd) }
            }.also { SearchSlowSourceFilter.onSuccess(site.key) }
        } catch (e: TimeoutCancellationException) {
            // v0.162.0：只有超时才计入慢源，普通失败不计
            SearchSlowSourceFilter.onTimeout(site.key)
            LogBus.w(TAG, "聚合搜索源超时：${site.name}")
            failedNames += site.name
            failed = true
            emptyList()
        } catch (e: CancellationException) {
            // 调用方取消（切页/新搜索）不是源失败：透传，不记失败、不吞。
            throw e
        } catch (e: Exception) {
            // v0.188.0 M28：普通失败此前直接 emptyList() 且无日志，
            // 失败源在聚合搜索里静默消失。现记带源名的 warning 并计入失败。
            LogBus.w(TAG, "聚合搜索源失败：${site.name}：${e.message ?: e::class.java.simpleName}")
            failedNames += site.name
            failed = true
            emptyList()
        }
        // search() 内部失败不抛异常（logged 吞成空结果）：空结果且
        // 按站留有失败原因的，同样是失败源，记 warning 并计入失败；
        // 空结果且无原因的，是源确实没数据，不计。
        if (vods.isEmpty()) {
            lastFailureReason(site)?.let { reason ->
                LogBus.w(TAG, "聚合搜索源失败：${site.name}：$reason")
                failedNames += site.name
                failed = true
            }
        }
        // v1.1.31：健康分记账——有结果=成功；空结果且失败（超时/异常/有失败原因）=失败；
        // 空结果无原因=源确实没数据，不记
        if (vods.isNotEmpty()) SourceHealthStore.recordSuccess(site.key)
        else if (failed) SourceHealthStore.recordFailure(site.key)
        return SiteSearchResult(site, vods)
    }

    /** 聚合搜索目标站：启用站去黑名单，跳过数记 filter 供结果页提示（两路共用）。 */
    private fun searchTargets(): List<Site> {
        val all = getEnabledSites()
        val targets = all.filter { !SearchSlowSourceFilter.shouldSkip(it.key) }
        val webAll = WebParseSourceManager.listSites()
        val webTargets = webParseTargets(webAll)
        SearchSlowSourceFilter.setLastSkipped(
            (all.size - targets.size) + (webAll.size - webTargets.size),
        )
        return targets + webTargets
    }

    /**
     * v1.1.0：通用网页源进聚合搜索——用户加的每个网页源各成一组，
     * 与 CMS/drpy/PY 同走限流 + 单源 15 秒超时（见 searchOneSite）。
     * 网页源无启用开关，全部参与；慢源过滤同样适用（key 带 webparse: 前缀）。
     * 合成站 type=5，不撞 CMS（0/1）/ PY（3）/ Type4（4）；分发不靠 type，
     * 靠 key 前缀（见 search() 的 isWebParseSite 分支）。
     */
    private fun webParseTargets(all: List<WebParseSourceManager.WebParseSite>): List<Site> =
        all.filter { !SearchSlowSourceFilter.shouldSkip(WebParseSiteKeyPrefix + it.fileName) }
            .map { web ->
                Site(
                    key = WebParseSiteKeyPrefix + web.fileName,
                    name = web.name,
                    type = 5,
                    api = web.url,
                    searchable = true,
                )
            }

    /**
     * 聚合搜索：对所有已启用站源并发搜索。
     *
     * - 复用单源 search()（CMS / drpy / PY 各走原实现，不重写）；
     * - 每个站源独立协程 + supervisorScope：单个源失败/超时只跳过该源，不影响其他源；
     * - 每个源超时 timeoutMs（默认 15 秒），超时/失败静默返回空；
     * - v0.101.0：Semaphore(4) 限流，个人家用 20 个源齐发易被反爬封 IP；
     *   结果先到先等，awaitAll 返回后按原顺序展示，流式行为不变；
     * - 网页源是 URL 直达形态、无搜索接口，天然不在 sites 列表中（已跳过）；
     * - 返回按站源原顺序排列的分组，只含结果非空的站源。
     * - v0.191.0：搜索页不再用本函数（见 searchAllFlow），演员作品页仍用本函数
     *   （跨源去重需要一次性全量，按原顺序取首个，不跟流式抢顺序）。
     */
    suspend fun searchAll(wd: String, timeoutMs: Long = 15_000): List<SiteSearchResult> {
        if (wd.isBlank()) return emptyList()
        val targets = searchTargets()
        // v0.188.0 M28：本轮失败源集合（并发写，用并发 set 去重）。
        val failedNames = ConcurrentHashMap.newKeySet<String>()
        val results = supervisorScope {
            targets.map { site ->
                async { searchOneSite(site, wd, timeoutMs, failedNames) }
            }.awaitAll()
        }
        recordSearchFailed(failedNames)
        if (failedNames.isNotEmpty()) {
            LogBus.w(TAG, "聚合搜索失败源 ${failedNames.size} 个：${failedNames.sorted().joinToString()}")
        }
        return results.filter { it.vods.isNotEmpty() }
    }

    /**
     * v0.192.0：左栏用的本次搜索目标站（启用站去黑名单后）。
     * ViewModel 在 loadFromConfig 后立刻调它，先把左栏站名列出来；
     * searchAllFlow 里会再算一次同一集合（两次调用之间没有搜索在跑，
     * 黑名单是会话态、不会自己变，所以两次结果一致，不会错位）。
     */
    fun searchTargetSites(): List<Site> = searchTargets()

    /**
     * v0.191.0：流式聚合搜索，搜索页专用。
     * 根因：旧 searchAll 用 awaitAll 等全部源跑完才一次性返回，SearchViewModel
     * 拿到结果前 groupedResults 一直是 null，搜索页只能干放骨架屏——日志里
     * 早已回来的几十个源（本轮“手”：275听书 50 条、8j 40 条等）用户一个都看不到，
     * 150+ 个源 × 4 并发 × 单源 15 秒超时，全跑完要几分钟。
     * 改：每源一跑完就 send 一个分组，调用方先到先显示；失败汇总
     * 仍在全部跑完后才记（joinAll 后），搜中途不给“X 个源失败”半截数。
     * 分组按先到先出，不再按站源原顺序——这是流式显示的代价，页脚会写明。
     * 取消语义与 searchAll 同款：调用方取消透传，不记失败。
     * v0.192.0：空结果也发（调用方只把非空的放进展示列表，空的只计
     * “已搜数”与左栏状态），否则左栏里没结果的源永远停在“搜索中…”。
     */
    fun searchAllFlow(wd: String, timeoutMs: Long = 15_000): Flow<SiteSearchResult> = channelFlow {
        if (wd.isBlank()) return@channelFlow
        val targets = searchTargets()
        val failedNames = ConcurrentHashMap.newKeySet<String>()
        val jobs = targets.map { site ->
            launch {
                val result = searchOneSite(site, wd, timeoutMs, failedNames)
                send(result)
            }
        }
        jobs.joinAll()
        recordSearchFailed(failedNames)
        if (failedNames.isNotEmpty()) {
            LogBus.w(TAG, "聚合搜索失败源 ${failedNames.size} 个：${failedNames.sorted().joinToString()}")
        }
    }

    /**
     * 播放分集：将 vodPlayFrom 的来源名与 vodPlayUrl 的分组按 $$$ 顺序对齐。
     * playFrom 为空时来源自动编号为 线路1/2…。
     */
    fun parseEpisodes(detail: VodDetail): List<Episode> =
        cmsApi.parsePlayUrl(detail.vodPlayUrl, detail.vodPlayFrom)


    /**
     * type=4 播放：GET {api}?ac=play&flag={flag}&id={id}，返回 (直链, parse 标记, header)。
     * parse=1 的站走订阅 parses 解析链路；
     * 本函数是"无 parses 上下文"时的直链版本（parse=1 时按 v0.6 老行为原样返回）。
     * header 由调用方（DetailScreen）经 SniffPlayHeaders.put 透传给播放器。
     * 任何失败返回空结果，不抛异常。
     */
    suspend fun type4Play(site: Site, flag: String, id: String): Type4PlayResult {
        lastFailureBySite.remove(site.key)
        val result = runCatching { type4Api.play(site, flag, id) }
            .onFailure {
                val reason = it.message?.takeIf { m -> m.isNotBlank() } ?: it::class.java.simpleName
                lastFailureBySite[site.key] = reason
                LogBus.e(TAG, "type4.play ${site.name} 失败：$reason")
            }
            .getOrNull() ?: Type4PlayResult()
        // 本函数恒走 type4Api，不按站类型分流，直接读它（不用通用桥接）。
        if (result.url.isBlank()) {
            type4Api.lastErrorFor(site.key)?.let { lastFailureBySite.putIfAbsent(site.key, it) }
        }
        return result
    }

    /**
     * 订阅子站点优先用其专属引擎（SubSiteEngines 按 key 前缀 "sub:" 识别），
     * 非订阅站 / 识别失败时回退到构造时传入的默认引擎。
     */
    private fun subOr(
        default: SourceEngine?,
        sub: SubSiteEngines.() -> SourceEngine?,
    ): SourceEngine? = try {
        SubSiteEngines.sub() ?: default
    } catch (e: Exception) {
        default
    }
}
