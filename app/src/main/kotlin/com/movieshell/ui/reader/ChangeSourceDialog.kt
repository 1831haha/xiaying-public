package com.movieshell.ui.reader

import com.movieshell.util.safeIndex

import com.movieshell.ui.components.AppSearchBar
import androidx.compose.foundation.clickable
import com.movieshell.ui.components.AppToast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import com.movieshell.ui.components.TechDialog
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.movieshell.domain.model.Chapter
import com.movieshell.domain.model.Novel
import com.movieshell.data.novel.BookSourceManager
import com.movieshell.data.novel.NovelSearchPipeline
import com.movieshell.data.novel.NovelTitleMatch
import com.movieshell.data.novel.NovelSourceEngine
import com.movieshell.data.novel.NovelTocService
import com.movieshell.domain.model.NovelSearchResult
import com.movieshell.data.novel.PyBookSourceManager
import com.movieshell.data.store.NovelStore
import com.movieshell.ui.components.AppCard
import com.movieshell.ui.components.LoadingRing
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch

/**
 * v0.83.0：换源弹窗——用书名在所有启用书源重搜，选一条替换当前书的目录。
 *
 * 进度尽量保留：按当前章节标题在新目录里找同名章节，找不到就按原下标兜底。
 * onSwitched(newChapterIndex)：切源成功后阅读器跳到该章节并重载。
 */
@Composable
fun ChangeSourceDialog(
    novel: Novel,
    currentChapterTitle: String,
    currentChapterIndex: Int,
    onDismiss: () -> Unit,
    onSwitched: (Int) -> Unit,
    /** v0.245.0：阅读页传阅读背景深浅，其他调用方不传、跟系统主题。 */
    forceDark: Boolean? = null,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val keyboard = LocalSoftwareKeyboardController.current

    var keyword by remember { mutableStateOf(novel.title) }
    var searching by remember { mutableStateOf(false) }
    var searched by remember { mutableStateOf(false) }
    var groups by remember { mutableStateOf<List<ChangeSourceGroup>>(emptyList()) }
    var switching by remember { mutableStateOf<String?>(null) }

    // v0.247.0 第 2 轮：书源载入是否失败——载入失败时表是空的，搜空不能
    // 说成“没搜到”（与找书页的误判同类）；有结果时照常显示结果。
    var loadFailed by remember { mutableStateOf(false) }

    // v1.5.3：换源严格匹配——本轮被书名过滤掉的条数；“显示全部结果”只对
    // 当前这一轮生效，改关键词即重新严格过滤。
    var filteredOut by remember { mutableStateOf(0) }
    var showAll by remember { mutableStateOf(false) }

    fun doSearch() {
        val kw = keyword.trim()
        if (kw.isBlank() || searching) return
        keyboard?.hide()
        searching = true
        searched = true
        // v1.5.3：换源只留书名一致的候选——过滤基准固定当前书名，不跟搜索词走
        // （改词搜作者名不该把书换掉）；“显示全部结果”只对当前这一轮生效。
        // 重搜先清空旧组与过滤计数，避免新旧结果混在一起。
        val showAllNow = showAll
        groups = emptyList()
        filteredOut = 0
        scope.launch {
            // v0.217.0（F38）：读管理器实时值，不读组合快照——载入完成到组合
            // 重组有延迟，快照里还是空表，搜出来永远是空。
            val enabledSources = BookSourceManager.sources.value.filter { it.enabled }
            val enabledPy = PyBookSourceManager.rules.value.filter {
                it.name in PyBookSourceManager.enabled.value
            }
            // v1.2.23：流式搜——每源出结果就地追加、当前源置顶，不等全轮跑完
            //（聚合搜索永不弹验证窗，见 NovelSourceEngine.searchAll）。
            val currentFirst = { list: List<ChangeSourceGroup> ->
                list.sortedByDescending { it.key == novel.sourceKey }
            }
            // v1.4.27 解缠④：与找书页共用搜书管线（不开精准过滤，与改版前一致）。
            NovelSearchPipeline.groups(context, enabledSources, enabledPy, kw).collect { hit ->
                val kept = if (showAllNow) hit.books
                else hit.books.filter { NovelTitleMatch.matches(it.title, novel.title) }
                filteredOut += hit.books.size - kept.size
                if (kept.isNotEmpty()) {
                    groups = currentFirst(groups + ChangeSourceGroup(hit.key, hit.name, kept))
                }
            }
            searching = false
        }
    }

    fun switchTo(group: ChangeSourceGroup, item: NovelSearchResult) {
        if (switching != null) return
        switching = group.key + item.remoteId
        scope.launch {
            val ok = runCatching {
                val engine = NovelSourceEngine.novelEngineForKey(context, group.key)
                    ?: return@runCatching -1
                // v1.4.27 解缠⑤：目录抓取统一走目录服务（换源要现抓，不读缓存）。
                val metas = NovelTocService.fetchChapters(engine, group.key, item)
                if (metas.isEmpty()) return@runCatching -1
                val chapters = metas.map {
                    Chapter(novelId = novel.id, index = it.index, title = it.title, url = it.url, commentUrl = it.commentUrl)
                }
                val updated = NovelStore.updateSource(context, novel.id, group.key, chapters)
                if (!updated) return@runCatching -1
                // 章节对齐：同名优先，其次原下标兜底
                val titles = chapters.map { it.title }
                val byName = titles.indexOfFirst { it == currentChapterTitle }
                    .takeIf { it >= 0 }
                    ?: titles.indexOfFirst {
                        it.contains(currentChapterTitle) || currentChapterTitle.contains(it)
                    }.takeIf { it >= 0 }
                    ?: currentChapterIndex.safeIndex(chapters.size)
                byName
            }.getOrDefault(-1)
            switching = null
            if (ok >= 0) {
                AppToast.show(context, "已换源", long = false)
                onSwitched(ok)
            } else {
                AppToast.show(context, "换源失败（目录拉取失败）", long = false)
            }
        }
    }

    // v0.217.0（F38）：载入与首搜串成一个协程——原来两个 LaunchedEffect(Unit)
    // 并发跑，搜索读的是载入前的空快照，第一次必定搜空；现在先 load 再搜。
    LaunchedEffect(Unit) {
        val okJson = BookSourceManager.load(context)
        val okPy = PyBookSourceManager.load(context)
        loadFailed = !(okJson && okPy)
        doSearch()
    }

    TechDialog(
        onDismissRequest = onDismiss,
        title = "换源",
        // v1.3.33：搜索结果长列表走宽松模式。
        compact = false,
        forceDark = forceDark,
        // v1.2.15：内容含 LazyColumn 自己滚，TechDialog 内容区不套滚动。
        scrollable = false,
    ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    // v0.294.6：统一 AppSearchBar（回车/放大镜即搜）
                    AppSearchBar(
                        value = keyword,
                        onValueChange = {
                            keyword = it
                            showAll = false
                            // v1.5.3（TA 复审 P2）：改词后旧的“已过滤 N 条”也要清，
                            // 不然旧列表上方还挂着上次的过滤数。
                            filteredOut = 0
                        },
                        modifier = Modifier.weight(1f),
                        placeholder = "书名",
                        onSearch = { doSearch() },
                    )
                }
                Spacer(Modifier.height(8.dp))
                Box(modifier = Modifier.fillMaxWidth().height(320.dp)) {
                    when {
                        searching -> Box(
                            modifier = Modifier.fillMaxSize(),
                            contentAlignment = Alignment.Center,
                        ) {
                            // v1.4.30：整区加载圈改 E 双环 LoadingRing。
                            LoadingRing(diameter = 40.dp, caption = "正在搜索…")
                        }
                        !searched || groups.isEmpty() -> Box(
                            modifier = Modifier.fillMaxSize(),
                            contentAlignment = Alignment.Center,
                        ) {
                            // v1.5.3：空态分三种——书源加载失败 / 搜到了但书名全不一致
                            // （给“显示全部结果”入口）/ 真没搜到。
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(
                                    // v0.247.0 第 2 轮：载入失败导致的空结果不说“没搜到”。
                                    if (searched) {
                                        when {
                                            loadFailed -> "书源加载失败，去书源管理查看"
                                            filteredOut > 0 -> "搜到 $filteredOut 条，但书名与「${novel.title}」都不一致"
                                            else -> "没搜到，换个关键词"
                                        }
                                    } else {
                                        ""
                                    },
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                if (searched && !loadFailed && filteredOut > 0) {
                                    Spacer(Modifier.height(8.dp))
                                    TextButton(onClick = { showAll = true; doSearch() }) {
                                        Text("显示全部结果")
                                    }
                                }
                            }
                        }
                        else -> LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            // v1.5.3：过滤规则可见——只显示书名一致的结果时，告诉用户滤掉了多少条。
                            if (filteredOut > 0 && !showAll) {
                                item(key = "filter_hint") {
                                    Text(
                                        text = "仅显示书名与「${novel.title}」一致的结果，已过滤 $filteredOut 条",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                            groups.forEach { group ->
                                item(key = "h_${group.key}") {
                                    Text(
                                        text = (if (group.key == novel.sourceKey) "● " else "") +
                                            group.name,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = if (group.key == novel.sourceKey) {
                                            MaterialTheme.colorScheme.primary
                                        } else {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        },
                                    )
                                }
                                // v1.5.3：组内按作者匹配度降序——同作者在前，作者冲突的排最后。
                                val sortedBooks = group.books
                                    .sortedByDescending { NovelTitleMatch.authorRank(it.author, novel.author) }
                                    .distinctBy { it.remoteId }
                                items(sortedBooks, key = { "b_${group.key}_${it.remoteId}" }) { book ->
                                    val key = group.key + book.remoteId
                                    AppCard(
                                        modifier = Modifier.fillMaxWidth()
                                            .clickable { switchTo(group, book) },
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(12.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = book.title,
                                                    style = MaterialTheme.typography.bodyMedium,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                )
                                                if (!book.author.isNullOrBlank()) {
                                                    Text(
                                                        text = book.author!!,
                                                        style = MaterialTheme.typography.bodySmall,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis,
                                                    )
                                                }
                                                // v1.5.3：作者明确冲突的候选保留但标出来，由用户自己选。
                                                if (NovelTitleMatch.authorRank(book.author, novel.author) == 0) {
                                                    Text(
                                                        text = "作者不一致",
                                                        style = MaterialTheme.typography.bodySmall,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                        maxLines = 1,
                                                    )
                                                }
                                            }
                                            if (switching == key) {
                                                CircularProgressIndicator(
                                                    modifier = Modifier.size(20.dp),
                                                    strokeWidth = 2.dp,
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
    }
}

private data class ChangeSourceGroup(
    val key: String,
    val name: String,
    val books: List<NovelSearchResult>,
)
