package com.movieshell.ui.follow

import com.movieshell.ui.theme.V5
import com.movieshell.ui.theme.MediaProgressFill
import androidx.compose.material3.MaterialTheme

import androidx.compose.foundation.ExperimentalFoundationApi
import com.movieshell.ui.components.AppToast
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.PlaylistAddCheck
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import com.movieshell.ui.components.TechDialog
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.movieshell.data.download.Notify
import com.movieshell.data.store.FollowItem
import com.movieshell.data.store.FollowStore
import com.movieshell.player.HistoryEntry
import com.movieshell.player.HistoryStore
import com.movieshell.player.historyIdentityKey
import com.movieshell.ui.components.TabTopBar
import com.movieshell.ui.components.EmptyKind
import com.movieshell.ui.components.EmptyState
import com.movieshell.ui.components.PosterCard
import com.movieshell.ui.components.V5Art
import com.movieshell.ui.components.V5SectionHeader
import kotlinx.coroutines.launch

/**
 * 追更中心（v1.5.6 由“我的追剧”并页而来）：一页里收齐继续观看 + 追剧 + 更新状态。
 *
 * 上：继续观看——历史里没看完的点播（取数口径与首页一致：有 vodId、未看完 95%，
 * 按身份去重，最新 10 条），点卡进详情续播；右上角“历史 ›”进播放历史页。
 * 下：我的追剧——原来那面海报墙（按最近更新排，NEW/已完结角标），点进详情，长按取消追剧。
 * 两边都空才显示空态；只有一边空时另一边正常显示，追剧空时给一句引导。
 *
 * v0.27.0 Soft Tech 换皮：卡片走公共 PosterCard（NEW 角标用其主色样式），
 * 空态走 EmptyState，对话框 20dp 圆角。逻辑与文案零变更。
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun FollowScreen(
    onBack: () -> Unit,
    onHistoryClick: () -> Unit,
    onContinueWatch: (HistoryEntry) -> Unit,
    onVodClick: (FollowItem) -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    Notify.RequestNotificationPermissionOnce()
    val items by FollowStore.list.collectAsState()
    var confirmUnfollow by remember { mutableStateOf<FollowItem?>(null) }

    // v1.5.6：继续观看取数口径与首页一致（见 HomeScreen.reloadWatchHistory），
    // 进页读一次，回到页时再读一次（见下面的 ON_RESUME）。
    var watchList by remember { mutableStateOf<List<HistoryEntry>>(emptyList()) }
    fun reloadWatch() {
        watchList = HistoryStore.getHistory(context)
            .filter { e ->
                e.kind == "vod" && e.vodId.isNotBlank() &&
                    !(e.durationMs > 0 && e.positionMs >= e.durationMs * 0.95)
            }
            .distinctBy { historyIdentityKey(it.sourceType, it.sourceKey, it.vodId, it.episodeIndex, it.url, it.kind) }
            .take(10)
    }
    LaunchedEffect(Unit) { reloadWatch() }

    // v1.5.6 fix1：底部导航切 tab 用 saveState/restoreState 保活页面，
    // LaunchedEffect(Unit) 只在首次创建跑一次；回到页时也要重读，
    // 否则看完回来继续观看还是旧的（首页 reloadWatchHistory 就是 ON_RESUME 触发，这里同口径）。
    val followLifecycle = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(followLifecycle) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) reloadWatch()
        }
        followLifecycle.addObserver(observer)
        onDispose { followLifecycle.removeObserver(observer) }
    }

    // v0.294.5：弹窗内容用捕获的本地值，确认时先判空再关——连点两下不再因 !! 崩溃
    confirmUnfollow?.let { shown ->
        TechDialog(
            onDismissRequest = { confirmUnfollow = null },
            title = "取消追剧",
            confirmText = "确定",
            onConfirm = {
                val item = confirmUnfollow
                confirmUnfollow = null
                if (item != null) scope.launch {
                    if (FollowStore.unfollow(context, item.id)) {
                        AppToast.show(context, "已取消追剧", long = false)
                    } else {
                        // v0.269.0（T36）：取消失败原来无反馈，用户以为已取消。
                        AppToast.show(context, "取消失败，请重试", long = false)
                    }
                }
            },
            dismissText = "取消",
        ) {
            Text("不再追《${shown.name}》？", style = MaterialTheme.typography.bodyMedium)
        }
    }

    Scaffold(
        topBar = {
            TabTopBar(
                title = "追更中心",
                onBack = onBack,
            )
        },
    ) { inner ->
        if (items.isEmpty() && watchList.isEmpty()) {
            Box(
                modifier = Modifier.fillMaxSize().padding(inner),
                contentAlignment = Alignment.Center,
            ) {
                EmptyState(
                    kind = EmptyKind.Empty,
                    icon = Icons.Filled.PlaylistAddCheck,
                    title = "还没有追剧",
                    hint = "在详情页点“追剧”即可跟更",
                )
            }
        } else {
            LazyVerticalGrid(
                columns = GridCells.Fixed(3),
                modifier = Modifier.fillMaxSize().padding(inner),
                contentPadding = PaddingValues(V5.Gutter),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                // v1.5.6：继续观看区——横滑一排（与首页同款卡片尺寸），点卡进详情续播。
                if (watchList.isNotEmpty()) {
                    item(span = { GridItemSpan(maxLineSpan) }) {
                        Column {
                            V5SectionHeader(
                                title = "继续观看",
                                count = "${watchList.size}",
                                actionText = "历史",
                                trailingChevron = true,
                                onAction = onHistoryClick,
                            )
                            LazyRow(
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                contentPadding = PaddingValues(vertical = 4.dp),
                            ) {
                                items(
                                    watchList,
                                    key = { historyIdentityKey(it.sourceType, it.sourceKey, it.vodId, it.episodeIndex, it.url, it.kind) },
                                ) { h ->
                                    ContinueWatchCard(
                                        entry = h,
                                        onClick = { onContinueWatch(h) },
                                    )
                                }
                            }
                            Spacer(Modifier.height(4.dp))
                        }
                    }
                }
                item(span = { GridItemSpan(maxLineSpan) }) {
                    V5SectionHeader(
                        title = "我的追剧",
                        count = if (items.isEmpty()) null else "${items.size}",
                    )
                }
                if (items.isEmpty()) {
                    item(span = { GridItemSpan(maxLineSpan) }) {
                        Text(
                            text = "还没有追剧，在详情页点“追剧”即可跟更",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(vertical = 8.dp),
                        )
                    }
                } else {
                    items(items, key = { it.id }) { item ->
                        FollowCard(
                            item = item,
                            onClick = { onVodClick(item) },
                            onLongClick = { confirmUnfollow = item },
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun FollowCard(
    item: FollowItem,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
) {
    val subtitle = buildString {
        append("更新至 ${item.episodeCount} 集")
        if (item.watchedEpisode >= 0) {
            append(" · 看到第 ${item.watchedEpisode + 1} 集")
        }
    }
    Box(
        modifier = Modifier.combinedClickable(
            onClick = onClick,
            onLongClick = onLongClick,
        ),
    ) {
        PosterCard(
            title = item.name,
            subtitle = subtitle,
            // v0.87.0：已完结也打角标（NEW 优先）
            badge = if (item.hasNew) "NEW" else if (item.finished) "已完结" else null,
            posterUrl = item.pic,
            modifier = Modifier.aspectRatio(0.55f),
        )
    }
}

/**
 * v1.5.6：继续观看小卡（与首页同款尺寸与样式：172dp 宽、98dp 图、底部 4dp 进度）。
 * 历史记录不存海报，图区只用种子色占位 V5Art，不借推荐流的海报（本页没有推荐流）。
 * 文案与首页同口径：第 X 集 · 已看 N% · 来源名；时长未知不显示百分比。
 */
@Composable
private fun ContinueWatchCard(
    entry: HistoryEntry,
    onClick: () -> Unit,
) {
    val progress = if (entry.durationMs > 0) {
        (entry.positionMs.toFloat() / entry.durationMs).coerceIn(0f, 1f)
    } else 0f
    Column(
        modifier = Modifier
            .width(172.dp)
            .clip(RoundedCornerShape(V5.CornerLg))
            .clickable(onClick = onClick),
    ) {
        V5Art(
            seed = entry.title,
            modifier = Modifier
                .fillMaxWidth()
                .height(98.dp),
            shape = RoundedCornerShape(V5.CornerLg),
            ring = true,
        ) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(8.dp)
                    .size(28.dp)
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.85f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    Icons.Filled.PlayArrow,
                    contentDescription = null,
                    modifier = Modifier.size(20.dp),
                    tint = Color(0xFF221A14),
                )
            }
            if (entry.durationMs > 0) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(horizontal = 12.dp, vertical = 10.dp)
                        .fillMaxWidth()
                        .height(4.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(Color.White.copy(alpha = 0.35f)),
                ) {
                    Box(
                        Modifier
                            .fillMaxWidth(progress)
                            .height(4.dp)
                            .clip(RoundedCornerShape(2.dp))
                            .background(MediaProgressFill),
                    )
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        Text(
            text = entry.title,
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        val sourceName = entry.sourceKey
            .removeSuffix(".js").removeSuffix(".py").removeSuffix(".php")
            .takeIf { it.isNotBlank() }
        Text(
            text = buildString {
                if (entry.episodeIndex >= 0) append("第${entry.episodeIndex + 1}集")
                if (entry.durationMs > 0) {
                    if (isNotEmpty()) append(" · ")
                    append("${(progress * 100).toInt()}%")
                }
                if (sourceName != null) {
                    if (isNotEmpty()) append(" · ")
                    append(sourceName)
                }
            }.ifBlank { "继续观看" },
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
