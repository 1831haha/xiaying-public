package com.movieshell.ui.novel

import com.movieshell.ui.components.AppSearchBar
import com.movieshell.ui.theme.StaticGlowBackground
import com.movieshell.ui.components.AppHistoryChip
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.ImeAction
import com.movieshell.ui.components.AppToast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import coil.compose.AsyncImage
import com.movieshell.ui.components.AppButton
import com.movieshell.ui.components.AppButtonVariant
import com.movieshell.ui.components.AppCard
import com.movieshell.ui.components.LoadingRing
import com.movieshell.ui.components.TechDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.activity.ComponentActivity
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.movieshell.data.novel.BookSourceManager
import com.movieshell.domain.model.NovelSearchResult
import com.movieshell.data.novel.PyBookSourceManager
import com.movieshell.data.store.NovelStore
import kotlinx.coroutines.launch
import java.text.Collator
import java.util.Locale

/**
 * v0.61.0 找书页：多书源并发真搜 → 加入书架（只拉目录，正文阅读时按需拉取）。
 * v0.64.0：JSON 书源 + 本地 PY 书源一起搜。
 * v0.66.0：支持锁定单个 PY 源（pySourceName 非空时只搜该源，用于书源管理点源直达）。
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun NovelSearchScreen(
    onBack: () -> Unit = {},
    onManageSources: () -> Unit = {},
    pySourceName: String? = null,
    embedded: Boolean = false, // v0.79.0：嵌入书架子 tab 时隐藏头部
    autoFocus: Boolean = false, // v0.195.0：书架内嵌搜索时打开即聚焦键盘，直接输
    hideSearchField: Boolean = false, // v0.196.0：搜索框已上移到书架的“找书”标题行，这里不再重复画框
    // v0.229.0：点结果卡片进书籍信息整页（卡片里的加入书架钮自己消费点击，不触发它）。
    onOpenDetail: (SourceGroup, NovelSearchResult) -> Unit = { _, _ -> },
) {
    // v0.103.0：activity 级 VM——切后台/切 tab 不销毁，viewModelScope 里的多书源搜索不中断、结果保留
    val activity = LocalContext.current as ComponentActivity
    val vm: NovelSearchViewModel = viewModel(activity)
    // v0.221.0：离页清搜索框——活动级 VM 的 keyword 切 tab/切页也不销毁，
    // 回找书页框里还留着上次的词；离页时清掉。只清框里的词，搜索历史
    // （下方历史记录）与已出结果不动；独立找书页与书架内嵌共用此屏，
    // 两处宿主离页都会走到这个 dispose。
    DisposableEffect(Unit) {
        onDispose { vm.setKeyword("") }
    }
    // v0.109.0 A9：亮色主题白底青字按底色明度自适应
    val accent = MaterialTheme.colorScheme.onSurface

    val sources by BookSourceManager.sources.collectAsState()
    val pyRules by PyBookSourceManager.rules.collectAsState()
    val pyEnabled by PyBookSourceManager.enabled.collectAsState()
    val keyword by vm.keyword.collectAsState()
    val loading by vm.loading.collectAsState()
    val results by vm.results.collectAsState()
    val searched by vm.searched.collectAsState()
    // v1.1.12：本次搜书的失败汇总（null=本次无书源失败），失败与“真没书”分开说。
    val failedLabel by vm.failedLabel.collectAsState()
    // v1.2.24：精准开关、过滤条数、单源加载更多状态。
    val precisionSearch by vm.precisionSearch.collectAsState()
    val filteredCount by vm.filteredCount.collectAsState()
    // v1.5.3：本轮搜索统计（null=本轮尚未开始）、本轮是否收到新结果。
    val roundStats by vm.roundStats.collectAsState()
    val newResultsThisRound by vm.newResultsThisRound.collectAsState()
    val loadingMore by vm.loadingMore.collectAsState()
    val exhaustedGroups by vm.exhaustedGroups.collectAsState()
    val joining by vm.joining.collectAsState()
    // v0.67.0：小说搜索历史（独立作用域）
    val history by vm.history.collectAsState()

    // v0.108.0 B4：书架成员 id 快照——按钮按此切换"加入书架"/"已在书架"
    var shelfIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    val scope = rememberCoroutineScope()
    val appCtx = LocalContext.current.applicationContext
    LaunchedEffect(results, joining) {
        // 结果刷新或一次加入结束 → 重拉书架成员，按钮状态实时跟上
        if (results.isNotEmpty() && joining.isEmpty()) {
            shelfIds = NovelStore.list(appCtx).map { it.id }.toSet()
        }
    }
    // v0.108.0 B4：已在书架时点按钮 → 二次确认移出的目标
    var removeTarget by remember { mutableStateOf<Pair<SourceGroup, NovelSearchResult>?>(null) }
    // v1.2.1：搜书结果按源分组可折叠——默认全展开，点组头收起/展开；
    // 折叠态按源 key 记在本次页面内，组头始终显示本数，收起也不会悄悄藏结果。
    // v1.4.35：进书详情再返回不丢折叠态——原来 remember，进页重建就全展开；
    // LaunchedEffect(results) 的“新结果复位”不动，新搜到结果仍复位。
    var collapsedGroups by rememberSaveable(
        stateSaver = Saver<Set<String>, List<String>>(save = { it.toList() }, restore = { it.toSet() }),
    ) { mutableStateOf(emptySet<String>()) }
    // v1.2.1：新结果一到就复位折叠态——上次的折叠不带到新结果上；
    // 搜失败时结果不换（留着旧结果＋顶行明说），折叠也不动，正好对上。
    // v1.4.35：复位只在结果集内容真正变化时做（内容指纹比对）——
    // LaunchedEffect 进页重跑会把 rememberSaveable 恢复的折叠清掉。
    var foldedFor by rememberSaveable { mutableIntStateOf(0) }
    LaunchedEffect(results) {
        val fp = results.hashCode()
        if (foldedFor != fp) {
            foldedFor = fp
            collapsedGroups = emptySet()
        }
    }
    // v1.5.3：两种视图切换——按源分组（可折叠）/ 全部合并按书名排序；状态上提 VM，
    // 与精准开关同款走 searchPrefs 持久化（merge_mode，默认 false，只在用户切换时写盘）。
    val mergeMode by vm.mergeMode.collectAsState()
    // v1.2.24：合并视图按阅读 rebuildAggregate 分层排序去重——同名同作者只留
    // 一行（记它来自几个源），精确等于关键词的在最前，其次含关键词，最后其他；
    // 同层源多的排前面（越多源有这本书越可能是正版/热门），再按书名拼音。
    val mergedBooks = remember(results, keyword) {
        val kw = keyword.trim()
        val collator = Collator.getInstance(Locale.CHINA)
        val byIdentity = linkedMapOf<Pair<String, String>, MutableList<Pair<SourceGroup, NovelSearchResult>>>()
        results.forEach { group ->
            group.books.distinctBy { it.remoteId }.forEach { book ->
                byIdentity.getOrPut(book.title to (book.author ?: "")) { mutableListOf() }
                    .add(group to book)
            }
        }
        byIdentity.values.map { origins ->
            val first = origins.first().second
            MergedBook(first.title, first.author, first.cover, origins)
        }.sortedWith(
            compareByDescending<MergedBook> {
                when {
                    it.title == kw || it.author == kw -> 2
                    it.title.contains(kw) || (it.author?.contains(kw) == true) -> 1
                    else -> 0
                }
            }.thenByDescending { it.origins.size }
                .thenBy(collator) { it.title },
        )
    }
    // v1.5.3：统计行“共 N 本”——按当前视图算，跟列表实际画出的行数一致
    // （合并视图按合并后行数，分组视图按各组去重后之和）。
    val bookCount = if (mergeMode) mergedBooks.size
    else results.sumOf { it.books.distinctBy { book -> book.remoteId }.size }
    // v1.2.1：两种视图共用的结果卡片——合并视图多一行“来自某源”，分组视图不画。
    // 局部函数先声明后调用（声明在 LazyColumn 之前）。
    // v1.2.24：sourceLabel 供合并视图用（“来自 A 等 N 个源”），不传时沿用“来自某源”。
    @Composable
    fun BookCard(group: SourceGroup, item: NovelSearchResult, showSource: Boolean, sourceLabel: String? = null) {
        AppCard {
            Row(
                modifier = Modifier.fillMaxWidth()
                    .clickable { onOpenDetail(group, item) }
                    .padding(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                // v0.211.0：结果卡片补封面——之前只画标题/作者，
                // 截图里那种“左图右文”才是用户一眼能认的书。无封面时
                // 用书名首字占位，不留空白方块。
                // v0.227.0：卡片瘦身——封面 56×76→48×64、内边距
                // 14→10dp，单卡约 104→84dp，一屏多看两本左右。
                val coverShape = RoundedCornerShape(10.dp)
                if (!item.cover.isNullOrBlank()) {
                    AsyncImage(
                        model = item.cover,
                        contentDescription = null,
                        modifier = Modifier.size(48.dp, 64.dp).clip(coverShape),
                        contentScale = ContentScale.Crop,
                    )
                } else {
                    Box(
                        modifier = Modifier.size(48.dp, 64.dp)
                            .clip(coverShape)
                            .background(MaterialTheme.colorScheme.surfaceVariant),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            item.title.firstOrNull()?.toString() ?: "书",
                            fontSize = 20.sp,
                            fontWeight = FontWeight.Bold,
                            color = accent,
                        )
                    }
                }
                Spacer(Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    // v0.227.0：标题最多两行（长书名不断尾），
                    // 作者仍一行；卡片不再被三四行撑高。
                    Text(
                        item.title,
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        item.author ?: "佚名",
                        fontSize = 13.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (showSource) {
                        Spacer(Modifier.height(2.dp))
                        Text(
                            sourceLabel ?: "来自 ${group.name}",
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                Spacer(Modifier.width(8.dp))
                val onShelf = shelfNovelIds(group, item).any { it in shelfIds }
                val busy = (group.key + item.remoteId) in joining
                // v0.211.0：原生 Button（系统紫）改统一 AppButton；
                // 已在书架仍走 Secondary 灰底（v0.193.0 口径不变）。
                AppButton(
                    text = if (busy) "加入中" else if (onShelf) "已在书架" else "加入书架",
                    onClick = {
                        if (onShelf) removeTarget = group to item
                        else vm.joinShelf(group, item)
                    },
                    enabled = !busy,
                    variant = if (onShelf) AppButtonVariant.Secondary else AppButtonVariant.Primary,
                )
            }
        }
    }

    // v0.66.0：锁定单 PY 源时只搜它（书源管理点源直达）；锁变化时 VM 清空旧结果
    val lockedPyRule = remember(pyRules, pySourceName) {
        pySourceName?.let { name -> pyRules.find { it.name == name } }
    }
    val totalEnabled = remember(sources, pyRules, pyEnabled) {
        sources.count { it.enabled } + pyRules.count { it.name in pyEnabled }
    }
    LaunchedEffect(pySourceName) { vm.setLockPyName(pySourceName) }

    // v1.3.33：二级页静态渐变底。
    Box(Modifier.fillMaxSize()) {
        if (!embedded) StaticGlowBackground(Modifier.fillMaxSize())
        Column(modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 16.dp)) {
            if (!embedded) {
            // v1.5.3：GPT v3 轻量返回栏（40dp）——返回箭头 +「搜索」，不复用 SlimGlassBar，
            // 不抢视觉；书源管理入口移进空态（去书源管理按钮），顶栏不再放“书源(N)”。
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth().height(40.dp),
            ) {
                Box(
                    modifier = Modifier.size(40.dp)
                        .clip(RoundedCornerShape(50))
                        .clickable { onBack() },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        Icons.AutoMirrored.Filled.ArrowBack, "返回",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp),
                    )
                }
                Spacer(Modifier.width(8.dp))
                Text(
                    // v0.66.0：锁定单源时标题显示源名
                    if (lockedPyRule != null) lockedPyRule.title else "搜索",
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                )
            }
            Spacer(Modifier.height(8.dp))
            }
            // v0.195.0：自动聚焦（书架点搜索即输，不用再点一次框；框已外移到标题行时由外层聚焦）
            val searchFocus = remember { FocusRequester() }
            LaunchedEffect(autoFocus) {
                if (autoFocus && !hideSearchField) searchFocus.requestFocus()
            }
            if (!hideSearchField) {
            // v1.5.3：GPT v3 搜索框——44dp 全圆角，尾部 56×28dp 蓝渐变「搜索」钮；
            // 仍走统一 AppSearchBar（回车/放大镜/尾部「搜索」都触发并收键盘）。
            val kbNovel = androidx.compose.ui.platform.LocalSoftwareKeyboardController.current
            AppSearchBar(
                value = keyword,
                onValueChange = { vm.setKeyword(it) },
                placeholder = "书名或作者",
                onSearch = { vm.doSearch() },
                focusRequester = searchFocus,
                modifier = Modifier.fillMaxWidth(),
                height = 44.dp,
                trailing = {
                    Box(
                        modifier = Modifier.size(56.dp, 28.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(
                                Brush.horizontalGradient(
                                    listOf(Color(0xFF2E6BFF), Color(0xFF4A8CFF)),
                                ),
                            )
                            .clickable { kbNovel?.hide(); vm.doSearch() },
                        contentAlignment = Alignment.Center,
                    ) {
                        Text("搜索", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                },
            )
            Spacer(Modifier.height(8.dp))
            }
            // v1.5.3：GPT v3——胶囊行只在搜过后出现（没搜过不显示），淡入 + 轻微上移 4dp，
            // 180ms；加载中 / 有结果 / 搜完 0 条三态下都在，可点。
            AnimatedVisibility(
                visible = searched,
                enter = fadeIn(animationSpec = tween(180)) + slideInVertically(
                    animationSpec = tween(180),
                    initialOffsetY = { it / 7 },
                ),
                exit = fadeOut(animationSpec = tween(180)),
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    SearchViewCapsule(
                        text = "精准",
                        selected = precisionSearch,
                        onClick = { vm.setPrecision(!precisionSearch) },
                    )
                    SearchViewCapsule(
                        text = "按源分组",
                        selected = !mergeMode,
                        onClick = { vm.setMergeMode(false) },
                    )
                    SearchViewCapsule(
                        text = "合并排序",
                        selected = mergeMode,
                        onClick = { vm.setMergeMode(true) },
                    )
                }
            }
            // v1.5.3：加载行 / 统计行也提到 when 之前——搜完 0 条的空态上照样看得到进度与统计。
            if (searched && loading) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
                ) {
                    // v1.4.30：行内细圈改 E 双环 LoadingRing（文案在行内已有，不另加）。
                    LoadingRing(diameter = 16.dp, strokeWidth = 2.dp)
                    Spacer(Modifier.width(8.dp))
                    Text(
                        // v1.5.3：加载中进度按轮次统计——已搜 done/total · ok 个出结果。
                        // （started 不用：launch 是 eager 的，started 瞬间就满 total。）
                        roundStats?.let { "正在搜索… 已搜 ${it.done}/${it.total} · ${it.ok} 个出结果" }
                            ?: "正在搜索… 已出 ${results.size} 个源",
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f),
                    )
                    TextButton(onClick = { vm.stopSearch() }) {
                        Text("停止", fontSize = 13.sp)
                    }
                }
            }
            if (searched && !loading) {
                roundStats?.let { stats ->
                    Text(
                        // v1.5.3（TA 复审 P1-6）：没跑完时别说“搜了全部”——
                        // 手动停止走“已停止”分支，120 秒截断（aborted>0）走“已搜 done”。
                        if (stats.cancelled) "已停止：共 $bookCount 本 · 已搜 ${stats.done}/${stats.total} · ${stats.ok} 个出结果"
                        else if (stats.aborted > 0) "共 $bookCount 本 · 共启用 ${stats.total} 个书源 · 已搜 ${stats.done} 个 · ${stats.ok} 个出结果"
                        else "共 $bookCount 本 · 搜了 ${stats.total} 个书源 · ${stats.ok} 个出结果",
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 12.dp),
                    )
                    val details = buildList {
                        if (stats.failed > 0) add("失败 ${stats.failed}")
                        if (stats.empty > 0) add("无结果 ${stats.empty}")
                        if (stats.timeout > 0) add("超时 ${stats.timeout}")
                        if (stats.aborted > 0) add("未跑完 ${stats.aborted}")
                    }
                    if (details.isNotEmpty()) {
                        Text(
                            details.joinToString(" · "),
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(top = 2.dp),
                        )
                    }
                } ?: Text(
                    "共 $bookCount 本",
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 12.dp),
                )
            }
            when {
                // v1.2.24：搜完且 0 条才进空态——之前 loading 时整屏转圈，流式回来的
                // 结果要等全轮跑完才看得见，1.2.23 的流式白做了；加载中改走结果区的顶行细状态。
                // searched 守门：没搜过时走历史臂，不进空态。
                searched && !loading && results.isEmpty() -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.padding(horizontal = 32.dp),
                    ) {
                        // v1.5.3：空态优先给解法——精准过滤掉了全部结果时，先说这句，
                        // 不再被失败分支藏掉（11-30 真机正是精准全滤 + 部分源失败）。
                        if (precisionSearch && filteredCount > 0) {
                            Text(
                                "精准过滤掉了 $filteredCount 条（含全部结果）",
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Spacer(Modifier.height(8.dp))
                            TextButton(onClick = { vm.setPrecision(false) }) {
                                Text("关闭精准搜索再试一次")
                            }
                        } else if (failedLabel != null) {
                            // v1.1.12：失败和“真没书”分开说——失败不叫“没找到”。
                            Text(
                                "这次搜索失败了，书源没有返回结果",
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(
                                // v1.5.3：失败明细在上方的统计行里，这里只说结论，不重复报数。
                                "换个关键词或稍后再试",
                                fontSize = 13.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Spacer(Modifier.height(8.dp))
                            TextButton(onClick = { vm.doSearch() }) {
                                Text("重新搜索")
                            }
                        } else {
                            Text(
                                // v1.5.3：0 失败时按统计说结论；停了/截断了就别说“都没找到”——
                                // 没跑完的源里可能有这本书（TA 复审 P1-6）。
                                roundStats?.let {
                                    when {
                                        it.cancelled -> "已停止搜索，已完成的 ${it.done} 个源里没找到这本书"
                                        it.aborted > 0 -> "已完成的 ${it.done} 个源里没找到这本书（还有 ${it.aborted} 个没跑完）"
                                        else -> "${it.total} 个书源都没找到这本书"
                                    }
                                }
                                    ?: "没找到，换个关键词或换个书源试试",
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            // v1.2.24：精准开着搜不到，先给一键关精准再搜（阅读空结果确认同款）。
                            if (precisionSearch) {
                                Spacer(Modifier.height(8.dp))
                                TextButton(onClick = { vm.setPrecision(false) }) {
                                    Text("关闭精准搜索再试一次")
                                }
                            }
                        }
                        TextButton(onClick = onManageSources) {
                            Text("去书源管理")
                        }
                    }
                }
                !searched -> {
                    // v0.67.0：搜索历史（一点即搜，X 单删）
                    if (history.isEmpty()) {
                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(
                                    if (totalEnabled == 0) "还没有启用的书源"
                                    else "输入书名或作者开始搜索",
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                // v1.5.3：顶栏不再放“书源(N)”入口，0 源时这里给去书源管理。
                                if (totalEnabled == 0) {
                                    Spacer(Modifier.height(8.dp))
                                    TextButton(onClick = onManageSources) {
                                        Text("去书源管理")
                                    }
                                }
                            }
                        }
                    } else {
                        LazyColumn(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            // v1.5.3（GPT 复审 P2-3）：有搜索历史、0 个书源时也要能进书源管理，
                            // 不能只在历史为空的分支里给入口。
                            if (totalEnabled == 0) {
                                item(key = "no_source_manage") {
                                    TextButton(onClick = onManageSources) {
                                        Text("去书源管理")
                                    }
                                }
                            }
                            item(key = "history_header") {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Text(
                                        "搜索历史",
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = accent,
                                        modifier = Modifier.weight(1f),
                                    )
                                    TextButton(onClick = {
                                        vm.clearHistory()
                                    }) { Text("清空", fontSize = 13.sp) }
                                }
                            }
                            // v0.294.6：历史改紧凑 InputChip 流式排布
                            item(key = "history_chips") {
                                FlowRow(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp),
                                ) {
                                    history.distinct().forEach { h ->
                                        AppHistoryChip(
                                            text = h,
                                            onClick = {
                                                vm.setKeyword(h)
                                                vm.doSearch()
                                            },
                                            onRemove = { vm.removeHistory(h) },
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
                // v0.211.0：底部留 96dp，最后一行不再被底部 dock / 精致提示盖住。
                // v1.5.3：胶囊行、加载行、统计行已提到 when 之前（搜完 0 条也看得到），
                // 这里只剩列表；精准过滤行仍留在这里（0 条空态有自己的精准提示）。
                else -> Column(modifier = Modifier.fillMaxSize()) {
                    // v1.2.24：精准过滤掉的条数（阅读完成时 Toast 同款口径，改顶行常驻）。
                    if (filteredCount > 0) {
                        Text(
                            "精准搜索已过滤掉 $filteredCount 条不相关结果",
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(bottom = 4.dp),
                        )
                    }
                    LazyColumn(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        contentPadding = PaddingValues(bottom = 96.dp),
                    ) {
                    // v1.1.12：这次搜失败了，顶行明说、下面显示的是上次的结果。
                    // v1.5.3：本轮已收到新结果时不显示——列表就是本轮的，不是“上次的”。
                    if (!newResultsThisRound) {
                        failedLabel?.let { label ->
                            item(key = "search_failed_banner") {
                                Text(
                                    text = "刚才那次搜索失败，显示的是上次的结果（$label）",
                                    fontSize = 13.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(top = 4.dp),
                                )
                            }
                        }
                    }
                    if (!mergeMode) {
                        results.forEach { group ->
                            // v1.2.1：组头可点折叠——整行点一下收起/展开该源的全部结果，
                            // 图标跟更新日志同款（ExpandLess/ExpandMore），默认全展开。
                            val collapsed = group.key in collapsedGroups
                            item(key = "header_${group.key}") {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.fillMaxWidth()
                                        .clickable {
                                            collapsedGroups = if (collapsed) collapsedGroups - group.key
                                            else collapsedGroups + group.key
                                        }
                                        // v1.2.1：组头上下各留 6dp——整行点按面积够大，不止一行字高。
                                        .padding(vertical = 6.dp),
                                ) {
                                    Text(
                                        "来自 ${group.name}（${group.books.size} 本）",
                                        fontSize = 13.sp,
                                        color = accent,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.weight(1f),
                                    )
                                    Icon(
                                        imageVector = if (collapsed) Icons.Filled.ExpandMore else Icons.Filled.ExpandLess,
                                        contentDescription = if (collapsed) "展开" else "收起",
                                        tint = accent,
                                        modifier = Modifier.size(20.dp),
                                    )
                                }
                            }
                            if (!collapsed) {
                                items(group.books.distinctBy { it.remoteId }, key = { "${group.key}_${it.remoteId}" }) { item ->
                                    BookCard(group, item, showSource = false)
                                }
                                // v1.2.24：组底加载更多（阅读触底续搜的单源版）——取该源下一页
                                // 追加到组尾；已到底的源不显示，正在加载时显示细文案。
                                if (vm.canLoadMore(group.key)) {
                                    item(key = "more_${group.key}") {
                                        Row(
                                            Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.Center,
                                        ) {
                                            if (group.key in loadingMore) {
                                                Text(
                                                    "正在加载更多…",
                                                    fontSize = 13.sp,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    modifier = Modifier.padding(vertical = 8.dp),
                                                )
                                            } else {
                                                TextButton(onClick = { vm.loadMore(group.key) }) {
                                                    Text("加载更多", fontSize = 13.sp)
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    } else {
                        // v1.2.24：合并视图——同名同作者只留一行，标它来自几个源；点行进第一个源。
                        items(mergedBooks, key = { it.title + "|" + (it.author ?: "") }) { merged ->
                            val (group, book) = merged.origins.first()
                            val label = if (merged.origins.size > 1) {
                                "来自 ${group.name} 等 ${merged.origins.size} 个源"
                            } else {
                                "来自 ${group.name}"
                            }
                            BookCard(group, book, showSource = true, sourceLabel = label)
                        }
                    }
                }
                }
            }
            // v0.108.0 B4：已在书架点按钮 → 二次确认移出（影图风 TechDialog，文案走主题色）
            removeTarget?.let { (g, it) ->
                TechDialog(
                    onDismissRequest = { removeTarget = null },
                    title = "移出《${it.title}》？",
                    confirmText = "移出",
                    onConfirm = {
                        removeTarget = null
                        scope.launch {
                            val rid = shelfNovelIds(g, it).firstOrNull { id -> id in shelfIds }
                                ?: shelfNovelId(g, it)
                            val ok = NovelStore.deleteNovelCascade(appCtx, rid)
                            if (ok) shelfIds = shelfIds - rid
                            AppToast.show(appCtx, if (ok) "已移出书架" else "移出失败", long = false)
                        }
                    },
                ) {
                    Text("将从书架移除，阅读进度、书签与追更标记也会清除，本书已缓存的章节正文与段评缓存也会一并清除。")
                }
            }
        }
    }
}

/** v1.5.3：GPT v3 胶囊——28dp 高、11.5sp、左右 10dp 内边距、6dp 间距（调用处排）；
 * 选中蓝底蓝字、未选灰底灰字，1dp 描边；颜色走主题色（亮色主题也不翻车）。 */
@Composable
private fun SearchViewCapsule(
    text: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val cs = MaterialTheme.colorScheme
    val bg = if (selected) cs.primaryContainer else cs.surfaceContainerHighest
    val fg = if (selected) cs.onPrimaryContainer else cs.onSurfaceVariant
    val borderColor = if (selected) cs.primary.copy(alpha = 0.45f) else cs.outlineVariant
    Box(
        modifier = Modifier
            .height(28.dp)
            .clip(RoundedCornerShape(50))
            .background(bg)
            .border(1.dp, borderColor, RoundedCornerShape(50))
            .clickable { onClick() }
            .padding(horizontal = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            fontSize = 11.5.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
            color = fg,
        )
    }
}

/** v0.64.0：找书结果分组（JSON 书源 / 本地 PY 书源统一展示）。v0.103.1：去 internal——
 * NovelSearchViewModel 的 public 成员 results/joinShelf 暴露它，internal 会编译失败。 */
data class SourceGroup(
    val key: String,
    val name: String,
    val books: List<NovelSearchResult>,
)

/**
 * v1.2.24：合并视图的一行——同名同作者只留一行，origins 记它来自的所有源
 * （阅读聚合去重同款）；点行进第一个源，行尾标“来自 A 等 N 个源”。
 */
data class MergedBook(
    val title: String,
    val author: String?,
    val cover: String?,
    val origins: List<Pair<SourceGroup, NovelSearchResult>>,
)

/** v0.216.0（C10）：书架小说 id——旧拼法是两个 hashCode，撞了会互相覆盖。
 * 新拼法用净化后的源 key + 远端 id 全量拼接（只留字母数字与 - _ .，其余转 _），
 * 超长时截断并缀一段 hash 作区分；老 id 仍认（见 shelfNovelIds），旧书不受影响。 */
fun shelfNovelId(group: SourceGroup, item: NovelSearchResult): String {
    val raw = "${group.key}__${item.remoteId}"
    val safe = raw.map {
        if (it.isLetterOrDigit() || it == '-' || it == '_' || it == '.') it else '_'
    }.joinToString("")
    val body = if (safe.length > 150) {
        safe.take(120) + "_" + safe.hashCode().toString().replace("-", "m")
    } else {
        safe
    }
    return "bs_$body"
}

/** 新旧两种 id——书架里已有的老书仍用老 hash 拼法，判“已在书架”与移出时两边都要认。 */
fun shelfNovelIds(group: SourceGroup, item: NovelSearchResult): List<String> =
    listOf(
        shelfNovelId(group, item),
        "bs_${group.key.hashCode()}_${item.remoteId.hashCode()}",
    )
