package com.movieshell.ui.sources

import com.movieshell.core.log.LogBus
import com.movieshell.core.util.SafeFileName
import com.movieshell.ui.components.AppSearchBar
import com.movieshell.ui.theme.V5
import com.movieshell.ui.theme.ok

import android.app.Activity
import android.content.Context
import com.movieshell.ui.components.AppToast
import com.movieshell.ui.components.AppSwitch
import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import com.movieshell.ui.components.TechDialog
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.compose.runtime.snapshots.SnapshotStateMap
import androidx.compose.runtime.toMutableStateList
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.movieshell.data.store.AiChatStore
import com.movieshell.data.ai.AiRepairEngine
import com.movieshell.data.ai.AiRepairSettings
import com.movieshell.data.source_mgr.ApiSource
import com.movieshell.data.store.RuleInfo
import com.movieshell.data.store.ApiSourceStore
import com.movieshell.data.source_mgr.DrpySourceManager
import com.movieshell.data.store.HomeCache
import com.movieshell.data.source_mgr.PhpSourceManager
import com.movieshell.data.source.PluginMarket
import com.movieshell.data.source.SourceRiskScanner
import com.movieshell.data.source_mgr.PySourceManager
import com.movieshell.core.util.SourceDeleteCleanup
import com.movieshell.data.source_mgr.SourceProbe
import com.movieshell.data.source_mgr.needsCheerioEngine
import com.movieshell.data.store.toResult
import com.movieshell.data.store.SourceProbeStore
import com.movieshell.data.store.SourceStateStore
import com.movieshell.core.util.StoragePaths
import com.movieshell.data.source_mgr.SubCache
import com.movieshell.data.source_mgr.SubSiteRecord
import com.movieshell.data.store.SubRefreshStore
import com.movieshell.data.source_mgr.SubSiteStore
import com.movieshell.data.source_mgr.SubscriptionAdder
import com.movieshell.data.store.TrashStore
import com.movieshell.data.sync.WarehouseSync
import com.movieshell.data.source_mgr.WebSourceManager
import com.movieshell.data.source_mgr.WebParseSourceManager
import com.movieshell.data.source_mgr.ZipPySourceStore
import com.movieshell.ui.components.AppButton
import com.movieshell.ui.components.AppButtonVariant
import com.movieshell.ui.components.AppCard
import com.movieshell.ui.components.CapsuleTabBar
import com.movieshell.ui.components.V5Chip
import com.movieshell.ui.components.TechTextField
import com.movieshell.ui.components.EmptyKind
import com.movieshell.ui.components.EmptyState
import com.movieshell.ui.components.V5SectionTitle
import com.movieshell.ui.components.siteLogoUrl
import com.movieshell.ui.home.SourceLogo
import com.movieshell.ui.trash.TrashScreen
import com.movieshell.ui.preview.openFileWithEditor
import com.movieshell.ui.preview.previewKindDir
import com.movieshell.ui.preview.shareFile
import com.movieshell.ui.theme.LocalBrandGradient
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.withContext
import kotlinx.coroutines.launch
import androidx.work.WorkInfo
import androidx.work.WorkManager
import com.movieshell.data.source.SourceProbeWorker

/** 站源条目：开关/备注/分组状态用 mutableStateOf 包裹，保证变更即时刷新 */
class SourceEntry(
    val name: String,
    val detail: String,
    enabled: Boolean = true,
    note: String = "",
    group: String = "",
    /** v0.122.0：多仓自动子仓的父仓 URL；空串=顶层订阅 */
    val parentUrl: String = "",
) {
    var enabled by mutableStateOf(enabled)
    var note by mutableStateOf(note)
    var group by mutableStateOf(group)
}

/** 站源分组 */
class SourceGroup(
    val id: String,
    val name: String,
    val icon: ImageVector,
    val entries: SnapshotStateList<SourceEntry>,
) {
    var expanded by mutableStateOf(true)
}

/** v0.7.2：规则目录统一走 StoragePaths（/storage/emulated/0/xiaying/ 下） */
private fun targetDir(context: Context, dirName: String): File = when (dirName) {
    "drpy" -> StoragePaths.jsDir(context)
    "py" -> StoragePaths.pyDir(context)
    "php" -> PhpSourceManager.rulesDir(context)
    "web" -> StoragePaths.webDir(context)
    else -> File(context.filesDir, dirName)
}

/** 文件导入目标：规则子目录 + 允许的后缀（目录实际位置见 targetDir，走 StoragePaths） */
internal data class ImportTarget(
    val dirName: String,          // 逻辑子目录：drpy / py / php
    val extensions: List<String>, // 允许的后缀，带点，如 ".js"
    val label: String,            // 分组名，用于 Toast 提示
)

private val IMPORT_DPRY = ImportTarget("drpy", listOf(".js"), "JS文件夹")
internal val IMPORT_PY = ImportTarget("py", listOf(".py"), "PY文件夹")
private val IMPORT_PHP = ImportTarget("php", listOf(".php"), "PHP文件夹")
private val IMPORT_WEB = ImportTarget("web", listOf(".html", ".htm"), "网页源")

/** 导入结果 */
internal sealed interface ImportResult {
    /**
     * v1.3.33：unsupportedCheerio=true 时文件已写入（保留），但它是 cheerio
     * 类 drpy 规则、当前引擎不支持，调用方只提示、不自动设为当前源。
     * 用标志位而不用新变体——MainActivity 分享导入的 when 是穷尽匹配，
     * 加变体会逼改非本组文件。
     */
    data class Ok(val fileName: String, val unsupportedCheerio: Boolean = false) : ImportResult
    object WrongExt : ImportResult
    data class Failed(val reason: String) : ImportResult
    /** v1.3.25 合并 2：扫出高危风险——未写入，等用户在弹窗里确认后重调（skipRiskScan=true）。 */
    data class Risky(val report: SourceRiskScanner.Report, val fileName: String) : ImportResult
}

/**
 * 把用户选中的文件拷贝到规则目录（见 targetDir）。
 * - 文件名取原名（重名则加时间戳后缀避免覆盖）
 * - 后缀不在允许列表内 -> WrongExt
 * - v1.3.25 合并 2：先读字节（上限 4MB）扫风险，高危返回 Risky 不写盘；
 *   网页源只是嗅探书签、不执行规则，不扫；中危只记日志，不拦路。
 */
internal fun importRuleFile(context: Context, uri: Uri, target: ImportTarget, skipRiskScan: Boolean = false): ImportResult {
    // v1.1.21：无授权时不许再静默写进私有回退目录，先拦下来。
    if (!StoragePaths.hasAccess(context)) {
        return ImportResult.Failed("需要先授予存储权限，才能导入本地规则")
    }
    val rawName = context.contentResolver.query(uri, null, null, null, null)?.use { c ->
        val idx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
        if (idx >= 0 && c.moveToFirst()) c.getString(idx) else null
    } ?: return ImportResult.Failed("读取文件名失败")
    val ext = "." + rawName.substringAfterLast('.', "").lowercase()
    // v0.294.5：文件名清洗 + 规范路径校验，防「../」穿越写到规则目录外
    val displayName = SafeFileName.importName(rawName, "rule_${System.currentTimeMillis()}$ext")
    if (target.extensions.none { it.equals(ext, ignoreCase = true) }) {
        return ImportResult.WrongExt
    }
    val bytes = context.contentResolver.openInputStream(uri)?.use { input ->
        SourceRiskScanner.readCappedBytes(input)
    } ?: return ImportResult.Failed("无法读取所选文件，或文件超过 4MB")
    if (!skipRiskScan && target.dirName != "web") {
        val report = SourceRiskScanner.scanText(bytes.toString(Charsets.UTF_8))
        if (report.hasHighRisk) return ImportResult.Risky(report, displayName)
        report.findings.forEach { finding ->
            LogBus.w("SourceRisk", "导入 $displayName 中危：" + finding.title)
        }
    }
    // v1.3.33：cheerio 类 drpy 规则先记下来——文件照常写入（保留），但 Ok
    // 里带 unsupportedCheerio 标志，调用方只提示、不自动设为当前源。
    val cheerio = target.dirName == "drpy" &&
        needsCheerioEngine(bytes.toString(Charsets.UTF_8))
    return try {
        val dir = targetDir(context, target.dirName)
        var dst = SafeFileName.childInside(dir, displayName)
            ?: return ImportResult.Failed("文件名非法")
        if (dst.exists()) {
            val base = displayName.substringBeforeLast('.')
            dst = SafeFileName.childInside(dir, "${base}_${System.currentTimeMillis()}$ext")
                ?: return ImportResult.Failed("文件名非法")
        }
        dst.writeBytes(bytes)
        ImportResult.Ok(dst.name, cheerio)
    } catch (e: Exception) {
        ImportResult.Failed(e.message ?: "未知错误")
    }
}

/** v1.1.1：分享导入——按文件名后缀认目标文件夹（.js→JS、.py→PY、.php→PHP、.html/.htm→网页源）；认不出返回 null。 */
internal fun importTargetForFileName(fileName: String): ImportTarget? {
    val ext = "." + fileName.substringAfterLast('.', "").lowercase()
    if (ext == ".") return null
    return listOf(IMPORT_DPRY, IMPORT_PY, IMPORT_PHP, IMPORT_WEB)
        .firstOrNull { target -> target.extensions.any { it.equals(ext, ignoreCase = true) } }
}

/** 扫描规则目录下的文件，转成 SourceEntry 列表（给 PHP 分组用）；activeName 命中的条目 enabled=true（高亮为当前激活） */
private fun listLocalFolderEntries(
    context: Context,
    dirName: String,
    desc: String,
    activeName: String? = null,
    filter: ((File) -> Boolean)? = null,
): List<SourceEntry> {
    // v1.1.21：PHP 分组直扫规则目录，门禁落在这里，无授权时读空。
    if (!StoragePaths.hasAccess(context)) return emptyList()
    val dir = targetDir(context, dirName)
    return dir.listFiles { f -> f.isFile && (filter?.invoke(f) ?: true) }
        .orEmpty()
        .sortedBy { it.name }
        .map { f -> SourceEntry(f.name, "$desc · ${f.length() / 1024} KB", enabled = f.name == activeName) }
}

// ---------- v0.9.0：文件网格 tab（JS / PY / PHP / 网页源） ----------

/** 置顶顺序存 prefs（见 SourceDeleteCleanup.PIN_PREFS），每个 tab 一个 key，值是文件名按顺序 \n 拼接 */
private const val TAB_JS = "js"
private const val TAB_PY = "py"
private const val TAB_PHP = "php"
private const val TAB_WEB = "web"
private const val TAB_WEBPARSE = "webparse"

private fun loadPins(context: Context, tab: String): MutableList<String> {
    val raw = context.getSharedPreferences(SourceDeleteCleanup.PIN_PREFS, Context.MODE_PRIVATE)
        .getString(tab, "").orEmpty()
    return raw.split('\n').filter { it.isNotBlank() }.toMutableList()
}

private fun savePins(context: Context, tab: String, pins: List<String>) {
    context.getSharedPreferences(SourceDeleteCleanup.PIN_PREFS, Context.MODE_PRIVATE)
        .edit().putString(tab, pins.joinToString("\n")).apply()
}

/** 网格文件条目（各 tab 统一模型） */
private data class GridFileItem(
    val kind: String,       // js / py / php / web
    val fileName: String,   // 文件名（定位文件用）
    val displayName: String, // 展示名（规则 title / 站点名）
    val detail: String,     // 副标题（大小 / url）
    val isActive: Boolean,
    val isPinned: Boolean,
    /** v0.24.0：启停开关（禁用的源首页/搜索/检测跳过） */
    val enabled: Boolean = true,
    /** v0.24.0：批量检测结果徽标 */
    val probe: SourceProbe.Result? = null,
    /** v1.5.11：该条探活结果的检测时间（epoch 毫秒；0 表示未知） */
    val probeCheckedAt: Long = 0L,
)

/** v0.86.0：批量检测目标（检测 tab 列表展示用） */
private data class ProbeTarget(
    val kind: String,
    val name: String,
    val label: String,
)

/** 探活徽标颜色（Soft Tech 柔和版） */
@Composable
private fun ProbeDot(probe: SourceProbe.Result?) {
        val color = when (probe) {
        is SourceProbe.Result.Ok -> MaterialTheme.colorScheme.ok
        is SourceProbe.Result.Slow -> MaterialTheme.colorScheme.tertiary
        is SourceProbe.Result.Fail -> MaterialTheme.colorScheme.error
        is SourceProbe.Result.Unsupported ->
            MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
        null -> return
    }
    Box(
        modifier = Modifier
            .size(10.dp)
            .background(color, CircleShape),
    )
    Spacer(Modifier.width(4.dp))
}

/** v1.5.11：探活状态文案（结果＋上次检测时间；老记录无时间时只显示结果）。 */
private fun probeStatusText(probe: SourceProbe.Result?, checkedAt: Long): String {
    val status = when (probe) {
        is SourceProbe.Result.Ok -> "正常"
        is SourceProbe.Result.Slow -> "缓慢"
        is SourceProbe.Result.Fail -> "失败"
        is SourceProbe.Result.Unsupported -> "不支持"
        null -> return ""
    }
    return if (checkedAt > 0) "$status · ${SourceProbeStore.agoText(checkedAt)}" else status
}

/** v0.86.0：检测 tab 的逐源结果行——名称 + 状态徽标 + 耗时/失败原因 */
@Composable
private fun ProbeResultRow(
    target: ProbeTarget,
    result: SourceProbe.Result?,
    checkedAt: Long = 0L,
    onAiChatClick: () -> Unit = {},
) {
        val color = when (result) {
        is SourceProbe.Result.Ok -> MaterialTheme.colorScheme.ok
        is SourceProbe.Result.Slow -> MaterialTheme.colorScheme.tertiary
        is SourceProbe.Result.Fail -> MaterialTheme.colorScheme.error
        else -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
    }
    // v1.3.34：耗时与失败原因分开——耗时仍跟状态同行，失败原因另起一行。
    // 根因：旧版把长原因与源名放在同一 Row 里，无权重的长原因先占满整行，
    // 带 weight(1f) 的源名被挤到 0 宽，失败行看不到是哪个源。
    val msText = when (result) {
        is SourceProbe.Result.Ok -> "${result.ms}ms"
        is SourceProbe.Result.Slow -> "${result.ms}ms"
        else -> null
    }
    val reasonText = when (result) {
        is SourceProbe.Result.Fail -> {
            // v1.0.9：失效分类打头（未知分类只显示原因，不加“未知 · ”噪音）。
            if (result.category == SourceProbe.FailCategory.UNKNOWN) result.reason
            else "${result.category.label} · ${result.reason}"
        }
        else -> null
    }
    val statusText = when (result) {
        is SourceProbe.Result.Ok -> "正常"
        is SourceProbe.Result.Slow -> "缓慢"
        is SourceProbe.Result.Fail -> "失败"
        is SourceProbe.Result.Unsupported -> "不支持"
        null -> "待检测"
    }
    // v1.0.9：一键 AI 修源——只给“结构变了”的本地规则文件（js / py / php）显示按钮；
    // 站挂了、超时、被拦了、本地问题的 AI 修不了，不给按钮。
    val fail = result as? SourceProbe.Result.Fail
    val repairable = fail != null &&
        fail.category == SourceProbe.FailCategory.STRUCTURE_CHANGED &&
        AiRepairEngine.canRepair(target.kind)
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var repairing by remember { mutableStateOf(false) }
    var repairText by remember { mutableStateOf<String?>(null) }
    AppCard(
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .size(10.dp)
                        .background(color, CircleShape),
                )
                Spacer(Modifier.width(10.dp))
                Text(
                    text = target.label.ifBlank { target.name },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    text = statusText,
                    style = MaterialTheme.typography.bodySmall,
                    color = color,
                    fontWeight = FontWeight.Bold,
                )
                if (msText != null) {
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = msText,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                // v1.5.11：单条检测时间（老记录无时间时不显示）。
                if (checkedAt > 0) {
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = SourceProbeStore.agoText(checkedAt),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            if (reasonText != null) {
                Spacer(Modifier.height(4.dp))
                Text(
                    text = reasonText,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (repairable) {
                Spacer(Modifier.height(8.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    val text = repairText
                    if (text != null) {
                        Text(
                            text = text,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                    } else {
                        Spacer(Modifier.weight(1f))
                    }
                    AppButton(
                        text = if (repairing) "修复中…" else "AI 助手",
                        variant = AppButtonVariant.Ghost,
                        enabled = !repairing,
                        onClick = {
                            if (AiRepairSettings.apiKey(context).isBlank()) {
                                AppToast.show(context, "先去设置 - AI 助手里填 API Key", long = true)
                                return@AppButton
                            }
                            repairing = true
                            repairText = null
                            scope.launch {
                                val r = AiRepairEngine.repair(
                                    context, target.kind, target.name, fail?.reason.orEmpty(),
                                )
                                repairing = false
                                repairText = when (r) {
                                    is AiRepairEngine.RepairResult.Ok ->
                                        "修复成功（${r.ms}ms），已替换规则，重新检测验证"
                                    is AiRepairEngine.RepairResult.Fail ->
                                        "修复失败：${r.reason}"
                                }
                            }
                        },
                    )
                    Spacer(Modifier.width(8.dp))
                    // v1.1.3：去对话里改——把规则原文 + 失败原因种进对话，进 AI TAB 接着改。
                    AppButton(
                        text = "去对话里改",
                        variant = AppButtonVariant.Ghost,
                        enabled = !repairing,
                        onClick = {
                            scope.launch {
                                val text = withContext(Dispatchers.IO) {
                                    AiRepairEngine.readRuleText(context, target.kind, target.name)
                                }
                                if (text.isNullOrBlank()) {
                                    AppToast.show(context, "规则文件读不出来", long = true)
                                    return@launch
                                }
                                AiChatStore.seedFromRepair(target.kind, target.name, text, fail?.reason.orEmpty())
                                onAiChatClick()
                            }
                        },
                    )
                }
            }
        }
    }
}

/** v1.3.34：批量检测分组头——状态色圆点 + “失败 · 52” + 展开/收起箭头 */
@Composable
private fun ProbeGroupHeader(
    title: String,
    color: Color,
    expanded: Boolean,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(10.dp)
                .background(color, CircleShape),
        )
        Spacer(Modifier.width(10.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f),
        )
        Icon(
            imageVector = if (expanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
            contentDescription = if (expanded) "收起" else "展开",
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** 探活排序分：正常在前、未测/不支持居中、慢次之、失败沉底但不隐藏 */
private fun probeRank(probe: SourceProbe.Result?): Int = when (probe) {
    is SourceProbe.Result.Ok -> 0
    is SourceProbe.Result.Slow -> 2
    is SourceProbe.Result.Fail -> 3
    else -> 1
}

/** 置顶优先（按置顶顺序，用户手动置顶不受探活影响），其余按探活分、展示名排序 */
private fun sortWithPins(items: List<GridFileItem>, pins: List<String>): List<GridFileItem> {    val order = pins.withIndex().associate { it.value to it.index }
    return items.sortedWith(
        compareBy(
            { order[it.fileName] ?: Int.MAX_VALUE },
            { probeRank(it.probe) },
            { it.displayName.lowercase() },
        ),
    )
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class, ExperimentalLayoutApi::class)
@Composable
fun SourcesScreen(
    onWebSniff: (name: String, url: String) -> Unit = { _, _ -> },
    onPreview: (kind: String, fileName: String) -> Unit = { _, _ -> },
    // v0.90.0：通知点进来可直达检测 tab（MainActivity 传 tab 参数）
    initialTab: Int = 0,
    // v0.108.0：点站点设为当前源后顺手切回主页 tab（待 MainActivity 接线：navController.navigateTab("home")）
    onGoHome: () -> Unit = {},
    // v1.1.3：检测页“去对话里改”跳 AI TAB
    onAiChatClick: () -> Unit = {},
    // v1.3.33：小说/漫画类子站分流“去书源页”直达导航
    onOpenBookSource: () -> Unit = {},
) {
    val context = LocalContext.current
    // v0.246.0：refresh 内部协程用——读盘放 IO，列表更新回主线程
    val refreshScope = rememberCoroutineScope()
    // v0.271.0（T25）：切源单飞——快速连点两个源时，旧一单取消，不留假失败提示。
    var switchJob by remember { mutableStateOf<Job?>(null) }

    // v0.27.4：单页两 section（订阅源 / 本地源），不再分 tab

    // 各 tab 的真实数据
    val drpyRules = remember { mutableStateListOf<RuleInfo>() }
    val pyRules = remember { mutableStateListOf<RuleInfo>() }
    // v1.1.14：压缩包里的 PY 源（A 组 PySourceManager.listZipRules 供给）
    val zipRules = remember { mutableStateListOf<RuleInfo>() }
    val phpEntries = remember { mutableStateListOf<SourceEntry>() }
    val webSites = remember { mutableStateListOf<WebSourceManager.WebSite>() }
    val webParseSites = remember { mutableStateListOf<WebParseSourceManager.WebParseSite>() }
    // 各 tab 置顶列表
    val pins = remember { mutableStateMapOf<String, MutableList<String>>() }

    val apiGroup = remember {
        SourceGroup(
            id = "api", name = "接口站源", icon = Icons.Filled.Language,
            entries = ApiSourceStore.load(context)
                .map { SourceEntry(it.name, it.url, it.enabled, it.note, it.group, it.parentUrl) }
                .toMutableStateList(),
        )
    }

    /** 接口站源持久化：增删/开关/备注分组后写回 filesDir/api_sources.json，供备份使用 */
    fun persistApiGroup() {
        ApiSourceStore.save(
            context,
            apiGroup.entries.map {
                ApiSource(it.name, it.detail, it.enabled, it.note, it.group, it.parentUrl)
            },
        )
    }

    /** v0.122.0：多仓同步直接改了 ApiSourceStore，UI 列表从存储重读对齐 */
    fun reloadApiGroup() {
        apiGroup.entries.clear()
        apiGroup.entries.addAll(
            ApiSourceStore.load(context).map {
                SourceEntry(it.name, it.url, it.enabled, it.note, it.group, it.parentUrl)
            },
        )
    }

    // ---- v0.5.1 订阅站点展开 ----
    /** subUrl -> 展开缓存 */
    val subCaches = remember { mutableStateMapOf<String, SubCache>() }
    /** subUrl -> 是否正在解析 */
    val subParsing = remember { mutableStateMapOf<String, Boolean>() }
    /** subUrl -> 站点列表是否展开 */
    // v1.5.13：rememberSaveable 逐卡记（Map<String, Boolean> 可存 Bundle），
    // 旋转/进程重建后展开态不丢；一卡一键，不会一展开全展开。
    val subExpanded = rememberSaveable(
        saver = Saver<SnapshotStateMap<String, Boolean>, Map<String, Boolean>>(
            save = { it.toMap() },
            restore = { mutableStateMapOf<String, Boolean>().apply { putAll(it) } },
        ),
    ) { mutableStateMapOf<String, Boolean>() }
    /** 点播页当前源的完整 site key（"sub:…"），null=未设置 */
    var currentSubSiteKey by remember { mutableStateOf<String?>(null) }

    // 1.5.7 订阅配置回滚：上一份配置存在时才显示“恢复上一份”按钮。
    var hasPrevSubConfig by remember { mutableStateOf(false) }
    var showRollbackSubConfirm by remember { mutableStateOf(false) }
    fun refreshPrevSubConfig() {
        hasPrevSubConfig = SubSiteStore.hasPrevConfig(context)
    }

    /** 1.5.7：重读订阅展开缓存（回滚后刷新界面用，与初次加载同一口径）。 */
    fun reloadSubCaches() {
        refreshScope.launch {
            val caches = withContext(Dispatchers.IO) {
                apiGroup.entries.mapNotNull { e ->
                    SubSiteStore.getCached(context, e.detail)?.let { e.detail to it }
                }
            }
            subCaches.clear()
            caches.forEach { (k, v) -> subCaches[k] = v }
            currentSubSiteKey = withContext(Dispatchers.IO) { SubSiteStore.currentSiteKey(context) }
            refreshPrevSubConfig()
        }
    }

    /** 1.5.7：把订阅配置滚回上一份，成功后重读缓存刷新界面。 */
    fun doRollbackSubConfig() {
        refreshScope.launch {
            val ok = withContext(Dispatchers.IO) { SubSiteStore.rollbackPrevConfig(context) }
            if (ok) {
                AppToast.show(context, "已恢复到上一份订阅配置", long = false)
                reloadSubCaches()
            } else {
                AppToast.show(context, "恢复失败：上一份配置不可用", long = true)
            }
        }
    }

    /** 解析订阅：下载 TVBox JSON，展开站点并落盘。quiet=true 不弹结果 Toast（多仓子仓自动解析用，避免连环弹） */
    fun parseSubscription(subUrl: String, quiet: Boolean = false) {
        if (subParsing[subUrl] == true) return
        // 刷新本体在 SubscriptionAdder 里（与详情页指针卡片共用入口）；这里只留 UI 态回填。
        val parentEntry = apiGroup.entries.firstOrNull { it.detail == subUrl }
        val parent = parentEntry?.let {
            ApiSource(it.name, it.detail, it.enabled, it.note, it.group, it.parentUrl)
        }
        SubscriptionAdder.refresh(
            context = context,
            subUrl = subUrl,
            parent = parent,
            quiet = quiet,
            onCache = { u, cache -> subCaches[u] = cache },
            onParsing = { u, parsing -> subParsing[u] = parsing },
            onChildrenSynced = { reloadApiGroup() },
        )
    }

    /** 设为点播页当前源（v0.108.0：成功后顺手切回主页 tab） */
    fun setCurrentSubSite(subUrl: String, siteKey: String, siteName: String) {
        if (SubSiteStore.setCurrent(context, subUrl, siteKey)) {
            currentSubSiteKey = SubSiteStore.currentSiteKey(context)
            AppToast.show(context, "点播页当前源：$siteName", long = false)
            onGoHome()
        } else {
            AppToast.show(context, "设置失败：该站点不可用", long = false)
        }
    }

    fun removeSubscription(entry: SourceEntry) {
        // v0.24.0：软删除进回收站
        TrashStore.trashSubscription(context, entry.name, entry.detail)
        apiGroup.entries.remove(entry)
        // v0.122.0：删父仓连带删其自动子仓（随父删，记录+缓存一起清）；
        // 删的若是子仓本身，removeChildren 按它的 URL 找不到子记录，无副作用
        WarehouseSync.removeChildren(context, entry.detail)
        apiGroup.entries.removeAll { it.parentUrl == entry.detail }
        // v0.186.0 M20：removeCache 内已跑删订阅五项清理（文件/探活/active，
        // 启停随缓存条目与本站源页条目消失）；本站源页条目由 persistApiGroup 落盘删掉
        SubSiteStore.removeCache(context, entry.detail)
        currentSubSiteKey = SubSiteStore.currentSiteKey(context)
        persistApiGroup()
    }

    fun toggleSubscription() {
        persistApiGroup()
        // 被关掉的订阅若正好是当前源 -> 清掉，避免点播页读到无效源
        val cur = SubSiteStore.getCurrent(context)
        if (cur != null) {
            val stillOn = apiGroup.entries.any { it.detail == cur.subUrl && it.enabled }
            if (!stillOn) {
                SubSiteStore.clearCurrent(context)
                currentSubSiteKey = null
            }
        }
    }

    // ---------- 各 tab 刷新 ----------
    // v0.246.0：读盘放 IO 线程——原来点击回调里直接 listRules()/listSites() 扫目录读文件，
    // 主线程卡顿。IO 读完回主线程原子更新列表（clear+addAll 间无挂起点，主线程协程不交错）。
    fun refreshDrpyRules() {
        refreshScope.launch {
            val rules = withContext(Dispatchers.IO) { DrpySourceManager.listRules() }
            drpyRules.clear()
            drpyRules.addAll(rules)
        }
    }

    fun refreshPyRules() {
        refreshScope.launch {
            val rules = withContext(Dispatchers.IO) { PySourceManager.listRules() }
            pyRules.clear()
            pyRules.addAll(rules)
        }
    }

    fun refreshZipRules() {
        refreshScope.launch {
            val rules = withContext(Dispatchers.IO) { PySourceManager.listZipRules() }
            zipRules.clear()
            zipRules.addAll(rules)
        }
    }

    fun refreshPhpEntries() {
        refreshScope.launch {
            val entries = withContext(Dispatchers.IO) {
                listLocalFolderEntries(context, "php", "PHP 规则", PhpSourceManager.activeRuleName(), PhpSourceManager::isSourceFile)
            }
            phpEntries.clear()
            phpEntries.addAll(entries)
        }
    }

    fun refreshWebSites() {
        refreshScope.launch {
            val sites = withContext(Dispatchers.IO) { WebSourceManager.listSites() }
            webSites.clear()
            webSites.addAll(sites)
        }
    }

    fun refreshWebParseSites() {
        refreshScope.launch {
            val sites = withContext(Dispatchers.IO) { WebParseSourceManager.listSites() }
            webParseSites.clear()
            webParseSites.addAll(sites)
        }
    }

    fun refreshTab(tab: String) {
        when (tab) {
            TAB_JS -> refreshDrpyRules()
            TAB_PY -> refreshPyRules()
            TAB_PHP -> refreshPhpEntries()
            TAB_WEB -> refreshWebSites()
            TAB_WEBPARSE -> refreshWebParseSites()
        }
    }

    // ---------- v0.90.0：批量检测后台化（SourceProbeWorker 跑，结果落 SourceProbeStore） ----------
    /** 探活徽标：key="kind:name" -> Result（Worker 写 store，这里只读） */
    val probeMap by SourceProbeStore.map.collectAsState()
    val probeReport by SourceProbeStore.report.collectAsState()

    /** 取某源的检测结果（各 tab 徽标用） */
    fun probeOf(kind: String, name: String): SourceProbe.Result? =
        probeMap[SourceProbeStore.probeKey(kind, name)]?.toResult()

    /** v1.5.11：取某源的检测时间（各 tab 状态文案用，老记录为 0） */
    fun probeCheckedAtOf(kind: String, name: String): Long =
        probeMap[SourceProbeStore.probeKey(kind, name)]?.checkedAt ?: 0L

    /** 派生给 SubscriptionCard 的只读视图（key -> Result） */
    val probeResultView = remember(probeMap) {
        probeMap.mapValues { it.value.toResult() }
    }

    LaunchedEffect(Unit) { SourceProbeStore.load(context) }

    // Worker 运行状态（后台检测进度：done/total/label）
    val wm = remember { WorkManager.getInstance(context) }
    val probeWorkInfos by remember(wm) {
        wm.getWorkInfosForUniqueWorkFlow(SourceProbeWorker.WORK_NAME)
    }.collectAsState(initial = emptyList())
    val probeWork = probeWorkInfos.firstOrNull {
        it.state == WorkInfo.State.RUNNING || it.state == WorkInfo.State.ENQUEUED
    }
    val probeRunning = probeWork != null
    val probeDone = probeWork?.progress?.getInt("done", 0) ?: 0
    val probeTotal = probeWork?.progress?.getInt("total", 0) ?: 0
    val probeLabel = probeWork?.progress?.getString("label").orEmpty()
    var showProbeDialog by remember { mutableStateOf(false) }

    /**
     * 开始检测：已在跑则提示，否则 enqueue 唯一任务并弹出进度框。
     * isRunningBlocking 是阻塞读，放 IO 线程。
     */
    fun startProbe() {
        SubSiteStore.appScope.launch(Dispatchers.IO) {
            if (SourceProbeWorker.isRunningBlocking(context)) {
                withContext(Dispatchers.Main) {
                    AppToast.show(context, "检测正在进行中", long = false)
                }
                return@launch
            }
            SourceProbeWorker.start(context)
            withContext(Dispatchers.Main) { showProbeDialog = true }
        }
    }
    /** 启停状态流：toggle 后自动重组，无需手动刷新 */
    val disabledRules by SourceStateStore.disabled.collectAsState()

    /** 规则文件启停开关（单点：首页/搜索/检测统一走 SourceStateStore） */
    fun toggleRuleEnabled(item: GridFileItem, enabled: Boolean) {
        SourceStateStore.setRuleEnabled(context, item.kind, item.fileName, enabled)
    }

    // ---------- 激活逻辑：照抄 HomeScreen 切源 BottomSheet ----------
    // v0.217.0（F51）：三入口消费 setActiveRule 的 Boolean——原来失败也照常
    // 写激活态、弹“已切换”，下次进首页拿着个不存在的规则；失败时 toast、
    // 不保存激活态，并尽量恢复切换前的规则。
    fun activateDrpy(name: String) {
        // v0.271.0（T25）：Drpy 切源走 suspend 版，整个切换序列放 refreshScope.launch。
        switchJob?.cancel()
        switchJob = refreshScope.launch {
        // v1.3.33：cheerio 类规则不许误设为当前源——先读文件判一次，命中
        // 直接提示并返回，之前激活的源一个不动。
        val isCheerio = runCatching {
            needsCheerioEngine(File(StoragePaths.jsDir(context), name).readText())
        }.getOrDefault(false)
        if (isCheerio) {
            LogBus.w("Cheerio", "激活 $name 被拦：cheerio 类规则，当前引擎不支持")
            AppToast.show(context, "当前引擎不支持 cheerio 类规则（缺少 HTML 解析能力），未切换", long = true)
            return@launch
        }
        val prevDrpy = DrpySourceManager.activeRuleName()
        val prevPy = PySourceManager.activeRuleName()
        val prevPhp = PhpSourceManager.activeRuleName()
        val prevWebParse = WebParseSourceManager.activeSite()?.fileName
        SubSiteStore.clearCurrent(context)
        PySourceManager.setActiveRule(null)
        PhpSourceManager.setActiveRule(null)
        WebParseSourceManager.setActiveSite(null)
        if (!DrpySourceManager.setActiveRuleAsync(name)) {
            if (prevPy != null) PySourceManager.setActiveRule(prevPy)
            else if (prevPhp != null) PhpSourceManager.setActiveRule(prevPhp)
            else if (prevDrpy != null && prevDrpy != name) DrpySourceManager.setActiveRuleAsync(prevDrpy)
            else if (prevWebParse != null) WebParseSourceManager.setActiveByFileName(prevWebParse)
            AppToast.show(context, "切换失败：规则文件不存在或加载失败", long = false)
            return@launch
        }
        SourceStateStore.setRuleEnabled(context, TAB_JS, name, true)
        SourceStateStore.saveActiveRule(context, TAB_JS, name)
        refreshDrpyRules()
        AppToast.show(context, "已切换为 $name", long = false)
        }
    }

    fun activatePy(name: String, displayName: String? = null) {
        // v0.271.0（T25）：回滚里的 Drpy 恢复走 suspend 版。
        switchJob?.cancel()
        switchJob = refreshScope.launch {
        val prevPy = PySourceManager.activeRuleName()
        val prevDrpy = DrpySourceManager.activeRuleName()
        val prevPhp = PhpSourceManager.activeRuleName()
        val prevWebParse = WebParseSourceManager.activeSite()?.fileName
        SubSiteStore.clearCurrent(context)
        DrpySourceManager.setActiveRule(null)
        PhpSourceManager.setActiveRule(null)
        WebParseSourceManager.setActiveSite(null)
        if (!PySourceManager.setActiveRule(name)) {
            if (prevDrpy != null) DrpySourceManager.setActiveRuleAsync(prevDrpy)
            else if (prevPhp != null) PhpSourceManager.setActiveRule(prevPhp)
            else if (prevPy != null && prevPy != name) PySourceManager.setActiveRule(prevPy)
            else if (prevWebParse != null) WebParseSourceManager.setActiveByFileName(prevWebParse)
            AppToast.show(context, "切换失败：规则文件不存在或加载失败", long = false)
            return@launch
        }
        SourceStateStore.setRuleEnabled(context, TAB_PY, name, true)
        SourceStateStore.saveActiveRule(context, TAB_PY, name)
        refreshPyRules()
        AppToast.show(context, "已切换为 ${displayName ?: name}", long = false)
        }
    }

    /** PHP 规则选中：v0.151.0 起走 CLI 引擎，选中后首页/详情/播放直接出内容。
     * v0.217.0（F52）：与 drpy／PY 入口对齐——原来只设 PHP、不清其他，
     * 内存里 drpy／PY／PHP 可以同时“激活”，首页按哪路出内容全看调用方
     * 优先级；现在先清订阅当前源与 drpy／PY，再设 PHP。 */
    fun selectPhpRule(name: String) {
        // v0.271.0（T25）：回滚里的 Drpy 恢复走 suspend 版。
        switchJob?.cancel()
        switchJob = refreshScope.launch {
        val prev = PhpSourceManager.activeRuleName()
        val prevDrpy = DrpySourceManager.activeRuleName()
        val prevPy = PySourceManager.activeRuleName()
        val prevWebParse = WebParseSourceManager.activeSite()?.fileName
        SubSiteStore.clearCurrent(context)
        DrpySourceManager.setActiveRule(null)
        PySourceManager.setActiveRule(null)
        WebParseSourceManager.setActiveSite(null)
        if (!PhpSourceManager.setActiveRule(name)) {
            if (prevDrpy != null) DrpySourceManager.setActiveRuleAsync(prevDrpy)
            else if (prevPy != null) PySourceManager.setActiveRule(prevPy)
            else if (prev != null && prev != name) PhpSourceManager.setActiveRule(prev)
            else if (prevWebParse != null) WebParseSourceManager.setActiveByFileName(prevWebParse)
            AppToast.show(context, "选中失败：规则文件不存在或加载失败", long = false)
            return@launch
        }
        SourceStateStore.setRuleEnabled(context, TAB_PHP, name, true)
        SourceStateStore.saveActiveRule(context, TAB_PHP, name)
        refreshPhpEntries()
        AppToast.show(context, "已选中 $name", long = false)
        }
    }

    fun activateWeb(site: WebSourceManager.WebSite) {
        WebSourceManager.setActiveSite(site.fileName)
        refreshWebSites()
        AppToast.show(context, "已切换为 ${site.name}", long = false)
    }

    fun activateWebParse(site: WebParseSourceManager.WebParseSite) {
        switchJob?.cancel()
        switchJob = refreshScope.launch {
            val prevDrpy = DrpySourceManager.activeRuleName()
            val prevPy = PySourceManager.activeRuleName()
            val prevPhp = PhpSourceManager.activeRuleName()
            val prevWebParse = WebParseSourceManager.activeSite()?.fileName
            SubSiteStore.clearCurrent(context)
            DrpySourceManager.setActiveRule(null)
            PySourceManager.setActiveRule(null)
            PhpSourceManager.setActiveRule(null)
            if (!WebParseSourceManager.setActiveSite(site)) {
                if (prevDrpy != null) DrpySourceManager.setActiveRuleAsync(prevDrpy)
                else if (prevPy != null) PySourceManager.setActiveRule(prevPy)
                else if (prevPhp != null) PhpSourceManager.setActiveRule(prevPhp)
                else if (prevWebParse != null && prevWebParse != site.fileName) {
                    WebParseSourceManager.setActiveByFileName(prevWebParse)
                }
                AppToast.show(context, "切换失败：通用网页源不存在", long = false)
                return@launch
            }
            SourceStateStore.setRuleEnabled(context, TAB_WEBPARSE, site.fileName, true)
            SourceStateStore.saveActiveRule(context, TAB_WEBPARSE, site.fileName)
            refreshWebParseSites()
            AppToast.show(context, "已切换为 ${site.name}", long = false)
        }
    }

    fun openWebSniff(site: WebSourceManager.WebSite) {
        WebSourceManager.setActiveSite(site.fileName)
        refreshWebSites()
        onWebSniff(site.name, site.url)
    }

    // ---------- 网格条目组装（含激活态/置顶排序） ----------
    fun tabItems(tab: String): List<GridFileItem> {
        val tabPins = pins[tab].orEmpty()
        val subActive = SubSiteStore.getCurrent(context) != null
        fun itemEnabled(kind: String, fileName: String) =
            !disabledRules.getOrDefault(kind, emptySet()).contains(fileName)
        val raw: List<GridFileItem> = when (tab) {
            TAB_JS -> {
                val active = if (subActive) null else DrpySourceManager.activeRuleName()
                drpyRules.map {
                    GridFileItem(
                        TAB_JS, it.name, it.title.ifBlank { it.name },
                        "drpy 规则 · ${it.sizeKb} KB", it.name == active, false,
                        enabled = itemEnabled(TAB_JS, it.name),
                        probe = probeOf(TAB_JS, it.name),
                        probeCheckedAt = probeCheckedAtOf(TAB_JS, it.name),
                    )
                }
            }
            TAB_PY -> {
                val active = if (subActive) null else PySourceManager.activeRuleName()
                pyRules.map {
                    GridFileItem(
                        TAB_PY, it.name, it.title.ifBlank { it.name },
                        "hipy 规则 · ${it.sizeKb} KB", it.name == active, false,
                        enabled = itemEnabled(TAB_PY, it.name),
                        probe = probeOf(TAB_PY, it.name),
                        probeCheckedAt = probeCheckedAtOf(TAB_PY, it.name),
                    )
                }
            }
            TAB_PHP -> phpEntries.map {
                GridFileItem(
                    TAB_PHP, it.name, it.name, it.detail, it.enabled, false,
                    enabled = itemEnabled(TAB_PHP, it.name),
                    probe = probeOf(TAB_PHP, it.name),
                    probeCheckedAt = probeCheckedAtOf(TAB_PHP, it.name),
                )
            }
            TAB_WEB -> {
                val active = WebSourceManager.activeSiteName()
                webSites.map {
                    GridFileItem(
                        TAB_WEB, it.fileName, it.name, it.url, it.fileName == active, false,
                        enabled = itemEnabled(TAB_WEB, it.fileName),
                        probe = probeOf(TAB_WEB, it.fileName),
                        probeCheckedAt = probeCheckedAtOf(TAB_WEB, it.fileName),
                    )
                }
            }
            TAB_WEBPARSE -> {
                val active = WebParseSourceManager.activeSite()?.fileName
                webParseSites.map {
                    GridFileItem(
                        TAB_WEBPARSE, it.fileName, it.name, it.url, it.fileName == active, false,
                        enabled = itemEnabled(TAB_WEBPARSE, it.fileName),
                        probe = probeOf(TAB_WEBPARSE, it.fileName),
                        probeCheckedAt = probeCheckedAtOf(TAB_WEBPARSE, it.fileName),
                    )
                }
            }
            else -> emptyList()
        }
        return sortWithPins(raw, tabPins).map { it.copy(isPinned = tabPins.contains(it.fileName)) }
    }

    // ---------- 删除（v0.24.0：软删除进回收站，可恢复） ----------
    fun deleteItem(item: GridFileItem) {
        val dir = when (item.kind) {
            TAB_JS -> StoragePaths.jsDir(context)
            TAB_PY -> StoragePaths.pyDir(context)
            TAB_PHP -> PhpSourceManager.rulesDir(context)
            TAB_WEBPARSE -> StoragePaths.webParseDir(context)
            else -> StoragePaths.webDir(context)
        }
        // v0.217.0（F55）：回收站返回值原来被丢弃，文件因被占用／权限
        // 问题没删掉也照常清状态、报成功，列表刷新后源又出现、状态却全
        // 没了；失败时直接提示并 return，后续清理一律不跑。
        // 文件已不存在是另一回事：源反正已经没了，清理照常跑，只是
        // 不再谎报“已移入回收站”。
        val target = File(dir, item.fileName)
        val trashed = if (!target.isFile) {
            null
        } else {
            TrashStore.trashFile(context, item.kind, target, item.displayName)
        }
        if (trashed == false) {
            AppToast.show(context, "删除失败：文件未能移入回收站，状态未动", long = false)
            return
        }
        // v0.217.0（F57）：六项清理走共用入口，与市场卸载同一套口径。
        SourceDeleteCleanup.run(context, item.kind, item.fileName)
        // 内存置顶同步清掉（持久化已由共用入口写盘）。
        pins[item.kind]?.remove(item.fileName)
        refreshTab(item.kind)
        AppToast.show(
            context,
            if (trashed == null) "源文件已不存在，已清理相关状态" else "已移入回收站",
            long = false,
        )
    }

    /** v1.1.14：删除压缩包整包（含其中全部源），确认弹窗在外层，删完刷新压缩包组。 */
    fun deleteZip(zipName: String) {
        refreshScope.launch {
            val ok = withContext(Dispatchers.IO) { ZipPySourceStore.deleteZip(context, zipName) }
            if (ok) {
                AppToast.show(context, "已删除 $zipName", long = false)
            } else {
                AppToast.show(context, "删除失败", long = false)
            }
            refreshZipRules()
        }
    }

    /** v1.1.14：压缩包条目启停——身份串直接当键，口径与本地 PY 行一致。 */
    fun toggleZipRuleEnabled(identity: String, enabled: Boolean) {
        SourceStateStore.setRuleEnabled(context, TAB_PY, identity, enabled)
    }

    // ---------- 置顶 ----------
    fun togglePin(item: GridFileItem) {
        val tabPins = pins.getOrPut(item.kind) { mutableListOf() }
        if (tabPins.contains(item.fileName)) {
            tabPins.remove(item.fileName)
            AppToast.show(context, "已取消置顶", long = false)
        } else {
            tabPins.add(item.fileName)
            AppToast.show(context, "已置顶到首", long = false)
        }
        savePins(context, item.kind, tabPins)
    }

    // ---------- 长按菜单 / 信息 / 删除确认 ----------
    var menuItem by remember { mutableStateOf<GridFileItem?>(null) }
    // v1.5.11：站内规则编辑器——正在编辑的规则（js / py / php 走 App 内编辑器）。
    var editItem by remember { mutableStateOf<GridFileItem?>(null) }
    var infoItem by remember { mutableStateOf<GridFileItem?>(null) }
    var deleteItemState by remember { mutableStateOf<GridFileItem?>(null) }
    // v1.1.14：待删压缩包（zip 文件名），弹窗确认后调 ZipPySourceStore.deleteZip，整包删除
    var pendingDeleteZip by remember { mutableStateOf<String?>(null) }
    // v0.108.0：订阅删除二次确认（挂起的待删订阅，弹窗确认后才进回收站）
    var pendingDeleteSub by remember { mutableStateOf<SourceEntry?>(null) }
    // v0.112.0：订阅级备注/分组编辑（挂起的待编辑订阅）
    var pendingEditSub by remember { mutableStateOf<SourceEntry?>(null) }

    // ---------- 文件导入 ----------
    // v0.294.5：导入目标改 rememberSaveable（存 dirName）——系统选择器期间 Activity 被回收/转屏，
    // 回来时 remember 已重置，选好的文件被静默丢弃。
    var pendingImportDir by rememberSaveable { mutableStateOf<String?>(null) }
    // v1.3.25 合并 2：扫出高危的待确认导入（uri + 报告 + 目标），弹窗确认后重调一次。
    var pendingRiskyImport by remember { mutableStateOf<Triple<Uri, ImportResult.Risky, ImportTarget>?>(null) }
    // v1.3.25 审查修（TeleAgent L4）：转屏恢复标记——pendingRiskyImport 含
    // Report 塞不进 saved state；只存 (uri, dirName, fileName)，回来后重读重扫重建。
    var pendingRiskyResume by rememberSaveable { mutableStateOf<Triple<String, String, String>?>(null) }
    LaunchedEffect(pendingRiskyResume) {
        val resume = pendingRiskyResume ?: return@LaunchedEffect
        if (pendingRiskyImport != null) return@LaunchedEffect
        val (uriString, dirName, fileName) = resume
        val target = listOf(IMPORT_DPRY, IMPORT_PY, IMPORT_PHP, IMPORT_WEB)
            .firstOrNull { it.dirName == dirName }
        val uri = runCatching { Uri.parse(uriString) }.getOrNull()
        if (target == null || uri == null) {
            pendingRiskyResume = null
            return@LaunchedEffect
        }
        val bytes = withContext(Dispatchers.IO) {
            runCatching {
                context.contentResolver.openInputStream(uri)?.use {
                    SourceRiskScanner.readCappedBytes(it)
                }
            }.getOrNull()
        }
        if (bytes == null) {
            pendingRiskyResume = null
            return@LaunchedEffect
        }
        val report = SourceRiskScanner.scanText(bytes.toString(Charsets.UTF_8))
        if (report.hasHighRisk) {
            pendingRiskyImport = Triple(uri, ImportResult.Risky(report, fileName), target)
        } else {
            pendingRiskyResume = null
        }
    }
    // v1.1.21：无授权时点导入先弹去授权（不直接跳系统设置页，先讲清原因）。
    var showStoragePermDialog by remember { mutableStateOf(false) }
    // v1.3.25 合并 2：导入结果统一处理（文件选择器与风险弹窗确认共用）。
    fun onImportResult(r: ImportResult, target: ImportTarget, uri: Uri) {
        when (r) {
            is ImportResult.Ok -> {
                when (target.dirName) {
                    "drpy" -> {
                        refreshDrpyRules()
                        // v1.3.33：cheerio 类规则不自动设为当前源（当前引擎不
                        // 支持，缺少 HTML 解析能力），只提示；用户点它激活时
                        // activateDrpy 里同样会被拦下来。
                        if (r.unsupportedCheerio) {
                            LogBus.w("Cheerio", "导入 ${r.fileName}：cheerio 类规则，当前引擎不支持，未设为当前源")
                            AppToast.show(context, "已导入 ${r.fileName}，但当前引擎不支持 cheerio 类规则（缺少 HTML 解析能力），未设为当前源", long = true)
                        } else {
                            if (DrpySourceManager.activeRuleName() == null) {
                                activateDrpy(r.fileName)
                            }
                            AppToast.show(context, "已导入 ${r.fileName}", long = false)
                        }
                    }
                    "py" -> {
                        refreshPyRules()
                        if (PySourceManager.activeRuleName() == null) {
                            activatePy(r.fileName)
                        }
                        AppToast.show(context, "已导入 ${r.fileName}", long = false)
                    }
                    "php" -> {
                        refreshPhpEntries()
                        AppToast.show(context, "已保存到PHP文件夹", long = false)
                    }
                    "web" -> {
                        refreshWebSites()
                        AppToast.show(context, "已导入 ${r.fileName}，可直接打开嗅探", long = false)
                    }
                    else -> {
                        // v1.3.33：防御分支——当前导入目标只有 drpy/py/php/web
                        // 四种，走到这里说明以后加了新目标但没接处理；不再谎报
                        // “已保存”，记日志并明确告诉用户导入失败。
                        // target.dirName 是字符串、不是可穷尽 sealed 类型，
                        // 直接抛 IllegalStateException 会把以后加目标的路堵死。
                        LogBus.w("Import", "未知导入目标 ${target.dirName}，文件未保存")
                        AppToast.show(context, "导入失败：未知的导入目标 ${target.dirName}，文件未保存", long = true)
                    }
                }
            }
            is ImportResult.WrongExt ->
                AppToast.show(context, "请选择 ${target.extensions.joinToString(" / ")} 文件", long = true)
            is ImportResult.Failed ->
                AppToast.show(context, "导入失败：${r.reason}", long = true)
            is ImportResult.Risky -> {
                pendingRiskyImport = Triple(uri, r, target)
                pendingRiskyResume = Triple(uri.toString(), target.dirName, r.fileName)
            }
        }
    }
    val importLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.GetContent(),
    ) { uri ->
        val target = listOf(IMPORT_DPRY, IMPORT_PY, IMPORT_PHP, IMPORT_WEB)
            .firstOrNull { it.dirName == pendingImportDir }
        pendingImportDir = null
        if (target == null || uri == null) return@rememberLauncherForActivityResult
        // v0.294.5：拷文件放 IO 线程（原来在主线程拷，大文件/慢存储会卡顿甚至 ANR）
        refreshScope.launch {
            val r = withContext(Dispatchers.IO) { importRuleFile(context, uri, target) }
            onImportResult(r, target, uri)
        }
    }

    fun requestImport(target: ImportTarget) {
        // v1.1.21：无授权时不打开文件选择器，先去授权。
        if (!StoragePaths.hasAccess(context)) {
            showStoragePermDialog = true
            return
        }
        pendingImportDir = target.dirName
        importLauncher.launch("*/*")
    }

    // v1.1.14：压缩包导入——选 .zip 文件走 ZipPySourceStore.importZip，成功按
    // 导入源数 Toast 并刷新压缩包组，失败 Toast 原因；入口在本地源导入行。
    val zipImportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.GetContent(),
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        refreshScope.launch {
            val result = withContext(Dispatchers.IO) { ZipPySourceStore.importZip(context, uri) }
            if (result.ok) {
                AppToast.show(context, "已导入 ${result.count} 个源", long = false)
            } else {
                AppToast.show(context, result.reason ?: "导入失败", long = true)
            }
            refreshZipRules()
        }
    }

    // v1.1.21：无授权时导入/压缩包入口弹的去授权提示（只讲清原因，不堵操作）。
    if (showStoragePermDialog) {
        TechDialog(
            onDismissRequest = { showStoragePermDialog = false },
            title = "需要存储权限",
            confirmText = "去授权",
            onConfirm = {
                showStoragePermDialog = false
                (context as? Activity)?.let { StoragePaths.requestAccess(it) }
            },
            dismissText = "稍后",
        ) {
            Text("导入本地规则要先授予「所有文件访问权限」，文件存在 /storage/emulated/0/xiaying/ 里。不授权也能用订阅源和内置源。")
        }
    }

    LaunchedEffect(Unit) {
        refreshDrpyRules()
        refreshPyRules()
        refreshZipRules()
        refreshPhpEntries()
        refreshWebSites()
        refreshWebParseSites()
        listOf(TAB_JS, TAB_PY, TAB_PHP, TAB_WEB, TAB_WEBPARSE).forEach { pins[it] = loadPins(context, it) }
        // v0.5.1：读订阅展开缓存 + 点播页当前源
        // v0.246.0：缓存读盘放 IO——原来主线程逐条 getCached（loadAll 读 JSON 文件），
        // currentSiteKey 也读缓存文件；IO 读完回主线程更新状态。
        val caches = withContext(Dispatchers.IO) {
            apiGroup.entries.mapNotNull { e ->
                SubSiteStore.getCached(context, e.detail)?.let { e.detail to it }
            }
        }
        caches.forEach { (k, v) -> subCaches[k] = v }
        currentSubSiteKey = withContext(Dispatchers.IO) { SubSiteStore.currentSiteKey(context) }
        // 1.5.7：初次加载也查一次上一份配置，按钮按需出现。
        refreshPrevSubConfig()
    }

    var showAddDialog by remember { mutableStateOf(false) }
    var nameInput by remember { mutableStateOf("") }
    var urlInput by remember { mutableStateOf("") }
    var urlError by remember { mutableStateOf(false) }
    // v0.112.0：订阅级备注/分组（添加时可填）
    var noteInput by remember { mutableStateOf("") }
    var groupInput by remember { mutableStateOf("") }

    // 网页站源添加对话框：名称 + URL（URL 必须 http(s) 开头）
    var showWebAddDialog by remember { mutableStateOf(false) }
    var webNameInput by remember { mutableStateOf("") }
    var webUrlInput by remember { mutableStateOf("") }
    var webUrlError by remember { mutableStateOf(false) }
    // 通用网页源添加对话框：网址必填，名称空则自动取域名
    var showWebParseAddDialog by remember { mutableStateOf(false) }
    var webParseNameInput by remember { mutableStateOf("") }
    var webParseUrlInput by remember { mutableStateOf("") }
    var webParseUrlError by remember { mutableStateOf(false) }

    fun addWebSite() {
        val url = webUrlInput.trim()
        if (!(url.startsWith("http://") || url.startsWith("https://"))) {
            webUrlError = true
            return
        }
        val site = WebSourceManager.addSite(webNameInput, url)
        if (site == null) {
            webUrlError = true
            return
        }
        refreshWebSites()
        webNameInput = ""
        webUrlInput = ""
        webUrlError = false
        showWebAddDialog = false
        AppToast.show(context, "已添加 ${site.name}", long = false)
    }

    fun addWebParseSite() {
        if (webParseUrlInput.trim().isBlank()) {
            webParseUrlError = true
            return
        }
        // 网址归一化在 WebParseSourceManager.addSite 里做：直接输 www 开头即可，自动补 https://
        val site = WebParseSourceManager.addSite(webParseNameInput, webParseUrlInput)
        if (site == null) {
            webParseUrlError = true
            return
        }
        refreshWebParseSites()
        webParseNameInput = ""
        webParseUrlInput = ""
        webParseUrlError = false
        showWebParseAddDialog = false
        AppToast.show(context, "已添加 ${site.name}", long = false)
        activateWebParse(site)
    }

    fun addSubscription() {
        val url = urlInput.trim()
        // 加订阅走 SubscriptionAdder（与详情页指针卡片共用入口）；非法地址返回 null 置错误态。
        val source = SubscriptionAdder.addAndRefresh(
            context, url,
            name = nameInput.trim().ifBlank { null },
            note = noteInput.trim(),
            group = groupInput.trim(),
            onCache = { u, cache -> subCaches[u] = cache },
            onParsing = { u, parsing -> subParsing[u] = parsing },
            onChildrenSynced = { reloadApiGroup() },
        ) ?: run {
            urlError = true
            return
        }
        apiGroup.entries.add(0, SourceEntry(source.name, source.url, source.enabled, source.note, source.group, source.parentUrl))
        nameInput = ""
        urlInput = ""
        noteInput = ""
        groupInput = ""
        urlError = false
        showAddDialog = false
    }

    // v0.27.4：本地源引擎筛选（全部/JS/PY/PHP）
    var localEngine by remember { mutableStateOf("all") }

    val webItems = tabItems(TAB_WEB)
    val webParseItems = tabItems(TAB_WEBPARSE)
    val localItems = when (localEngine) {
        TAB_JS -> tabItems(TAB_JS)
        TAB_PY -> tabItems(TAB_PY)
        TAB_PHP -> tabItems(TAB_PHP)
        else -> tabItems(TAB_JS) + tabItems(TAB_PY) + tabItems(TAB_PHP)
    }
    val onLocalClick: (GridFileItem) -> Unit = { item ->
        when (item.kind) {
            TAB_JS -> activateDrpy(item.fileName)
            TAB_PY -> activatePy(item.fileName)
            TAB_PHP -> selectPhpRule(item.fileName)
        }
    }
    fun localBadge(item: GridFileItem) = when (item.kind) {
        TAB_JS -> "JS"
        TAB_PY -> "PY"
        TAB_PHP -> "PHP"
        else -> "？"
    }

    // v0.86.0：四 tab——订阅源 / 本地源 / 批量检测 / 回收站（检测与回收站收进页内）
    // 网页源 tab 插入后为五 tab：订阅源 / 本地源 / 网页源 / 批量检测 / 回收站，检测通知 tab 同步改为 3
    // v0.90.0：通知可带 tab 参数直达（如检测 tab）
    var subTab by rememberSaveable { mutableIntStateOf(initialTab) }

    // v0.188.0：站源管理页搜索（订阅源、本地源与网页源三个列表共用一处），
    // 样式复用换源器搜索框：浅灰 pill 加单行提示，不另起一套搜索 UI。
    // 批量检测与回收站不走源列表，搜不到东西时不显示该框。
    var sourceQuery by remember { mutableStateOf("") }
    fun matchesSourceQuery(vararg texts: String): Boolean {
        val q = sourceQuery.trim()
        if (q.isBlank()) return true
        return texts.any { it.contains(q, ignoreCase = true) }
    }

    /** 订阅源 tab：v0.104.0 订阅 2 列卡片（对标 DsPlayer 资源页）；网页源另有独立 tab */
    @Composable
    fun SubscriptionTab() {
        // v0.112.0：订阅分组筛选（分组改名/删光后过滤自动回退到全部）
        var subGroupFilter by remember { mutableStateOf("") }
        val subGroups =
            apiGroup.entries.map { it.group.trim() }.filter { it.isNotBlank() }.distinct()
        val effectiveFilter =
            if (subGroupFilter.isNotBlank() && subGroups.none { it == subGroupFilter }) ""
            else subGroupFilter
        // v0.133.0：同一 URL 可重复入列（手动添加不查重、备份恢复不去重；
        // WarehouseSync 只防自己新增子仓），渲染前按 URL 去重，防 LazyGrid key 撞车
        val visibleSubs = (if (effectiveFilter.isBlank()) apiGroup.entries
        else apiGroup.entries.filter { it.group.trim() == effectiveFilter })
            .distinctBy { it.detail }
            .filter { matchesSourceQuery(it.name, it.detail, it.note, it.group) }
        LazyVerticalGrid(
            columns = GridCells.Fixed(2),
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            // v1.5.13：截图风短卡——纵向间距 8dp → 4dp；横向 8dp、横边距 16dp 不变。
            verticalArrangement = Arrangement.spacedBy(4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
        // ===== 订阅源 =====
        item(span = { GridItemSpan(maxLineSpan) }) {
            // v1.0.4：五页统一页头——V5SectionTitle + 个数，操作放右侧；
            // 添加订阅仍是 Primary 自然宽度不拉满（与批量检测页签重复的快捷按钮已删，检测只走页签）
            V5SectionTitle(
                title = "订阅源 · ${visibleSubs.size} 个",
                action = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        // 1.5.7 订阅配置回滚：上一份存在时才出现，点开先确认再回滚。
                        if (hasPrevSubConfig) {
                            TextButton(onClick = { showRollbackSubConfirm = true }) { Text("恢复上一份") }
                        }
                        AppButton(
                            text = "添加订阅",
                            onClick = { showAddDialog = true },
                            variant = AppButtonVariant.Primary,
                        )
                    }
                },
            )
        }
        // v0.112.0：订阅分组 chips 筛选（只有订阅被标过分组才出现）
        if (subGroups.isNotEmpty()) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    V5Chip(
                        text = "全部",
                        small = true,
                        selected = effectiveFilter.isBlank(),
                        onClick = { subGroupFilter = "" },
                    )
                    subGroups.forEach { g ->
                        V5Chip(
                            text = g,
                            small = true,
                            selected = effectiveFilter == g,
                            onClick = { subGroupFilter = if (effectiveFilter == g) "" else g },
                        )
                    }
                }
            }
        }
        // v0.104.0：检测状态行
        item(span = { GridItemSpan(maxLineSpan) }) {
            val statusText = when {
                probeRunning -> "检测中 $probeDone/$probeTotal…"
                probeReport.time > 0 -> {
                    val rs = probeReport.records
                    "上次检测：${SourceProbeStore.agoText(probeReport.time)} · " +
                        "正常 ${rs.count { it.status == "OK" }} / " +
                        "缓慢 ${rs.count { it.status == "SLOW" }} / " +
                        "失败 ${rs.count { it.status == "FAIL" }}"
                }
                else -> "尚未检测"
            }
            Text(
                text = statusText,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (apiGroup.entries.isEmpty()) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                EmptyState(
                    kind = EmptyKind.Empty,
                    icon = Icons.Filled.Language,
                    title = "暂无订阅",
                    hint = "点「添加订阅」新增",
                )
            }
        } else if (visibleSubs.isEmpty()) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                EmptyState(
                    kind = EmptyKind.Empty,
                    icon = Icons.Filled.Language,
                    title = "没有匹配的源",
                    hint = "换个关键词试试",
                )
            }
        } else {
            // v0.104.0：每张卡片一个订阅；展开态占满整行
            visibleSubs.forEach { entry ->
                val subUrl = entry.detail
                val expanded = subExpanded[subUrl] == true
                if (expanded) {
                    // v1.5.13：探活只在展开态算，收起卡不用，滚动时不白查。
                    val probe = probeResultView[SourceProbeStore.probeKey("sub", subUrl)]
                    val refreshStatus = SubRefreshStore.statusOf(context, subUrl)
                    item(span = { GridItemSpan(maxLineSpan) }, key = "exp:$subUrl") {
                        SubscriptionExpandedCard(
                            entry = entry,
                            subUrl = subUrl,
                            probe = probe,
                            probeTime = probeReport.time,
                            cache = subCaches[subUrl],
                            refreshStatus = refreshStatus,
                            currentSiteKey = currentSubSiteKey,
                            caches = subCaches,
                            parsingMap = subParsing,
                            expandedMap = subExpanded,
                            onToggle = { entry.enabled = it; toggleSubscription() },
                            onRemove = { pendingDeleteSub = entry },
                            onCollapse = { subExpanded[subUrl] = false },
                            onParse = ::parseSubscription,
                            onSetCurrent = ::setCurrentSubSite,
                            onEdit = { pendingEditSub = entry },
                            onOpenBookSource = onOpenBookSource,
                        )
                    }
                } else {
                    item(key = "card:$subUrl") {
                        SubscriptionGridCard(
                            entry = entry,
                            cache = subCaches[subUrl],
                            isParsing = subParsing[subUrl] == true,
                            onExpand = { subExpanded[subUrl] = true },
                        )
                    }
                }
            }
        }
        item(span = { GridItemSpan(maxLineSpan) }) { Spacer(Modifier.height(8.dp)) }
        }
    }

    /** 网页源 tab：通用网页源在前、网页书签在后，不再藏在订阅源页底下。 */
    @Composable
    fun WebTab() {
        val visibleWeb = webItems.filter { matchesSourceQuery(it.displayName, it.fileName, it.detail) }
        val visibleWebParse = webParseItems.filter { matchesSourceQuery(it.displayName, it.fileName, it.detail) }
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            // ===== 通用网页源：输网址自动解析，点卡片即切为首页源 =====
            item {
                // v1.0.4：五页统一页头——V5SectionTitle + 个数，操作放右侧
                V5SectionTitle(
                    title = "通用网页源 · ${visibleWebParse.size} 个",
                    action = {
                        AppButton(
                            text = "添加",
                            onClick = { showWebParseAddDialog = true },
                            variant = AppButtonVariant.Ghost,
                        )
                    },
                )
            }
            item {
                Text(
                    text = "填一个影视站网址就能当首页源用，点卡片即切换，名称选填，空则自动取域名",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (visibleWebParse.isEmpty()) {
                item {
                    // v1.0.4：五页统一空态——EmptyState（图标 + 标题 + 提示），不再用裸文字
                    EmptyState(
                        kind = EmptyKind.Empty,
                        icon = Icons.Filled.Language,
                        title = if (sourceQuery.isBlank()) "暂无通用网页源" else "没有匹配的源",
                        hint = if (sourceQuery.isBlank()) "点右上「添加」新增" else "换个关键词试试",
                    )
                }
            } else {
                visibleWebParse.forEach { item ->
                    item(key = "webparse:${item.fileName}") {
                        FileCard(
                            item = item,
                            badgeLabel = "网页解析",
                            onClick = {
                                webParseSites.firstOrNull { it.fileName == item.fileName }
                                    ?.let(::activateWebParse)
                            },
                            onLongClick = { menuItem = item },
                            onToggleEnabled = ::toggleRuleEnabled,
                        )
                    }
                }
            }
            // ===== 网页源：旧版网页书签，不当首页源，长按可打开嗅探浏览器 =====
            item {
                Spacer(Modifier.height(8.dp))
            }
            item {
                // v1.0.4：五页统一页头——V5SectionTitle + 个数，操作放右侧
                V5SectionTitle(
                    title = "网页源 · ${visibleWeb.size} 个",
                    action = {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            AppButton(
                                text = "添加",
                                onClick = { showWebAddDialog = true },
                                variant = AppButtonVariant.Ghost,
                            )
                            AppButton(
                                text = "导入",
                                onClick = { requestImport(IMPORT_WEB) },
                                variant = AppButtonVariant.Ghost,
                            )
                        }
                    },
                )
            }
            item {
                Text(
                    text = "网页书签，不走首页解析；长按卡片可打开嗅探浏览器",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (visibleWeb.isEmpty()) {
                item {
                    // v1.0.4：五页统一空态——EmptyState（图标 + 标题 + 提示），不再用裸文字
                    EmptyState(
                        kind = EmptyKind.Empty,
                        icon = Icons.Filled.Language,
                        title = if (sourceQuery.isBlank()) "暂无网页源" else "没有匹配的源",
                        hint = if (sourceQuery.isBlank()) "点右上「添加」手动新增" else "换个关键词试试",
                    )
                }
            } else {
                visibleWeb.forEach { item ->
                    item(key = "web:${item.fileName}") {
                        FileCard(
                            item = item,
                            badgeLabel = "网页",
                            onClick = {
                                webSites.firstOrNull { it.fileName == item.fileName }
                                    ?.let(::activateWeb)
                            },
                            onLongClick = { menuItem = item },
                            onToggleEnabled = ::toggleRuleEnabled,
                        )
                    }
                }
            }
            item { Spacer(Modifier.height(8.dp)) }
        }
    }

    /** 本地源 tab：PY / JS / drpy / JAR 文件网格 + 导入入口 */
    @Composable
    fun LocalTab() {
        val visibleLocal = localItems.filter {
            matchesSourceQuery(it.displayName, it.fileName, it.detail)
        }
        // v1.1.14：压缩包的源——按 zip 文件名分组，搜索同样过滤，空组不显示；
        // 当前激活态与本地 PY 同口径（订阅在用时本地规则都不算激活）
        val visibleZipRules = zipRules.filter { matchesSourceQuery(it.title, it.name) }
        val zipGroups = visibleZipRules.groupBy { it.name.removePrefix("zip:").substringBefore('!') }.toList()
        val zipActive = if (SubSiteStore.getCurrent(context) != null) null else PySourceManager.activeRuleName()
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            // v0.141.0：卡片缩成单行后行距同步收紧
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
        // ===== 本地源 =====
        item {
            // v1.0.4：五页统一页头——V5SectionTitle + 个数
            V5SectionTitle(title = "本地源 · ${visibleLocal.size} 个")
        }
        item {
            Text(
                text = "本地规则文件（PY / JS / drpy / JAR），单击设为当前源",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                V5Chip(text = "全部", small = true, selected = localEngine == "all", onClick = { localEngine = "all" })
                V5Chip(text = "JS", small = true, selected = localEngine == TAB_JS, onClick = { localEngine = TAB_JS })
                V5Chip(text = "PY", small = true, selected = localEngine == TAB_PY, onClick = { localEngine = TAB_PY })
                V5Chip(text = "PHP", small = true, selected = localEngine == TAB_PHP, onClick = { localEngine = TAB_PHP })
            }
        }
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "单击激活，长按更多操作",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f),
                )
                when (localEngine) {
                    TAB_JS -> AppButton(text = "导入", onClick = { requestImport(IMPORT_DPRY) }, variant = AppButtonVariant.Ghost)
                    TAB_PY -> AppButton(text = "导入", onClick = { requestImport(IMPORT_PY) }, variant = AppButtonVariant.Ghost)
                    TAB_PHP -> AppButton(text = "导入", onClick = { requestImport(IMPORT_PHP) }, variant = AppButtonVariant.Ghost)
                    else -> {
                        AppButton(text = "JS", onClick = { requestImport(IMPORT_DPRY) }, variant = AppButtonVariant.Ghost)
                        AppButton(text = "PY", onClick = { requestImport(IMPORT_PY) }, variant = AppButtonVariant.Ghost)
                        AppButton(text = "PHP", onClick = { requestImport(IMPORT_PHP) }, variant = AppButtonVariant.Ghost)
                    }
                }
                AppButton(
                    text = "压缩包",
                    onClick = {
                        // v1.1.21：无授权时不打开文件选择器，先去授权。
                        if (!StoragePaths.hasAccess(context)) showStoragePermDialog = true
                        else zipImportLauncher.launch("application/zip")
                    },
                    variant = AppButtonVariant.Ghost,
                )
            }
        }
        // v1.1.21：无授权时本地源不可用的明确提示（不静默空表）。
        if (!StoragePaths.hasAccess(context)) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "未授予存储权限，本地文件源不可用",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f),
                    )
                    AppButton(text = "去授权", onClick = { showStoragePermDialog = true }, variant = AppButtonVariant.Ghost)
                }
            }
        }
        if (visibleLocal.isEmpty()) {
            item {
                val noAccess = sourceQuery.isBlank() && !StoragePaths.hasAccess(context)
                EmptyState(
                    kind = EmptyKind.Empty,
                    icon = Icons.Filled.FolderOpen,
                    title = if (sourceQuery.isBlank()) "暂无本地规则" else "没有匹配的源",
                    hint = if (sourceQuery.isBlank()) {
                        if (noAccess) "未授予存储权限，本地文件源不可用，授权后就能用"
                        else "点「导入」添加 .py / .js / .php 文件"
                    } else "换个关键词试试",
                    actionText = if (noAccess) "去授权" else null,
                    onAction = if (noAccess) ({ showStoragePermDialog = true }) else null,
                )
            }
        } else {
            // v0.188.0：行 key 用行首规则的文件路径（种类加文件名），增删文件时行身份不再移位。
            items(
                visibleLocal.chunked(2),
                key = { row -> row.firstOrNull()?.let { item -> "${item.kind}:${item.fileName}" } ?: "" },
            ) { pair ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    pair.forEach { item ->
                        FileCard(
                            item = item,
                            badgeLabel = localBadge(item),
                            onClick = { onLocalClick(item) },
                            onLongClick = { menuItem = item },
                            onToggleEnabled = ::toggleRuleEnabled,
                            modifier = Modifier.weight(1f),
                        )
                    }
                    if (pair.size == 1) {
                        Spacer(Modifier.weight(1f))
                    }
                }
            }
        }
        // ===== 压缩包的源 =====
        if (zipGroups.isNotEmpty()) {
            item {
                V5SectionTitle(title = "压缩包的源 · ${visibleZipRules.size} 个")
            }
            item {
                Text(
                    text = "压缩包里的 PY 源直接用，不解压；点行切换，开关启停与本地 PY 行一致",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            zipGroups.forEach { (zipName, rules) ->
                item(key = "zip:$zipName") {
                    ZipHeaderRow(
                        zipName = zipName,
                        count = rules.size,
                        onDelete = { pendingDeleteZip = zipName },
                    )
                }
                rules.forEach { rule ->
                    item(key = "zip-rule:${rule.name}") {
                        ZipRuleRow(
                            rule = rule,
                            isActive = rule.name == zipActive,
                            enabled = !disabledRules.getOrDefault(TAB_PY, emptySet()).contains(rule.name),
                            onClick = { activatePy(rule.name, rule.title.ifBlank { rule.name }) },
                            onToggleEnabled = { toggleZipRuleEnabled(rule.name, it) },
                        )
                    }
                }
            }
        }
        item { Spacer(Modifier.height(8.dp)) }
        }
    }

    /** v0.90.0：批量检测 tab——后台 Worker 跑，读 SourceProbeStore 展示上次结果 + 实时进度 */
    @Composable
    fun ProbeTab() {
        // v0.133.0：重复订阅会让探活任务同 kind+name 成对出现，渲染前去重防 key 撞车
        //（与 SourceProbeStore.map 的 associateBy 口径一致，计数随之按去重后计）
        val records = probeReport.records.distinctBy { "${it.kind}:${it.name}" }
        val ok = records.count { it.status == "OK" }
        val slow = records.count { it.status == "SLOW" }
        val fail = records.count { it.status == "FAIL" }
        val unsupported = records.count { it.status == "UNSUPPORTED" }
        // v1.3.34：按状态分组折叠——失败/缓慢默认展开（要修的在眼前），正常/
        // 不支持默认收起；组内按源名排序，好找。空组不出现。
        var expandedGroups by rememberSaveable { mutableStateOf(listOf("FAIL", "SLOW")) }
        fun isGroupExpanded(key: String) = expandedGroups.contains(key)
        fun toggleGroup(key: String) {
            expandedGroups = if (expandedGroups.contains(key)) expandedGroups - key
            else expandedGroups + key
        }
        val probeGroups = listOf(
            Triple("FAIL", "失败", records.filter { it.status == "FAIL" }),
            Triple("SLOW", "缓慢", records.filter { it.status == "SLOW" }),
            Triple("OK", "正常", records.filter { it.status == "OK" }),
            // v1.3.34 审查 P3-1：“不支持”组作兜底——status 非四种值（如老落盘记录缺
            // 字段）的记录也进这组，不静默消失；页头总数与四组数量之和对得上。
            Triple("UNSUPPORTED", "不支持", records.filter { it.status != "OK" && it.status != "SLOW" && it.status != "FAIL" }),
        ).filter { it.third.isNotEmpty() }
        @Composable
        fun groupColor(key: String): Color = when (key) {
            "FAIL" -> MaterialTheme.colorScheme.error
            "SLOW" -> MaterialTheme.colorScheme.tertiary
            "OK" -> MaterialTheme.colorScheme.ok
            else -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
        }
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            item {
                // v1.0.4：五页统一页头——V5SectionTitle + 个数（原来这页没有标题）
                V5SectionTitle(title = "批量检测 · ${records.size} 个")
            }
            item {
                Text(
                    text = "对已启用源调 home() 探活，8 秒超时；绿=正常(≤3s) 黄=缓慢(>3s) 红=失败；" +
                        "开始后可切走/退后台，跑完发通知",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (probeReport.time > 0) {
                item {
                    Text(
                        text = "上次检测：${SourceProbeStore.agoText(probeReport.time)}" +
                            " · 正常 $ok / 缓慢 $slow / 失败 $fail" +
                            if (unsupported > 0) " / 不支持 $unsupported" else "",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    AppButton(
                        text = if (probeRunning) "检测中 $probeDone/$probeTotal…" else "开始检测",
                        onClick = { if (probeRunning) showProbeDialog = true else startProbe() },
                        modifier = Modifier.weight(1f),
                        variant = AppButtonVariant.Primary,
                    )
                    if (probeRunning) {
                        AppButton(
                            text = "取消",
                            onClick = { SourceProbeWorker.cancel(context) },
                            variant = AppButtonVariant.Ghost,
                        )
                    }
                }
            }
            if (probeRunning) {
                item {
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = "正在检测：$probeLabel",
                        style = MaterialTheme.typography.bodyMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "已完成 $probeDone / $probeTotal（后台运行中，可切走）",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            probeGroups.forEach { (key, title, group) ->
                item(key = "probe-group:$key") {
                    ProbeGroupHeader(
                        title = "$title · ${group.size}",
                        color = groupColor(key),
                        expanded = isGroupExpanded(key),
                        onClick = { toggleGroup(key) },
                    )
                }
                if (isGroupExpanded(key)) {
                    items(
                        // v1.3.34 审查 P3-2：先按失败分类、再按源名排，同原因的失败聚成一片。
                        group.sortedWith(compareBy({ it.category }, { it.label.ifBlank { it.name } })),
                        // GPT 审查 P2：行 key 加 probe-row: 前缀，与组头 probe-group: 命名空间隔离。
                        key = { "probe-row:${it.kind}:${it.name}" },
                    ) { r ->
                        ProbeResultRow(
                            target = ProbeTarget(r.kind, r.name, r.label),
                            result = r.toResult(),
                            checkedAt = r.checkedAt,
                            onAiChatClick = onAiChatClick,
                        )
                    }
                }
            }
            if (records.isEmpty() && !probeRunning) {
                item {
                    EmptyState(
                        kind = EmptyKind.Empty,
                        icon = Icons.Filled.Language,
                        title = "还没有检测结果",
                        hint = "点「开始检测」跑一次",
                    )
                }
            }
            if (records.isNotEmpty()) {
                item { Spacer(Modifier.height(8.dp)) }
            }
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        if (subTab == 0 || subTab == 1 || subTab == 2) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                // v0.294.6：统一 AppSearchBar
                AppSearchBar(
                    value = sourceQuery,
                    onValueChange = { sourceQuery = it },
                    placeholder = "搜索站源",
                    modifier = Modifier.weight(1f),
                )
            }
        }
        CapsuleTabBar(
            titles = listOf("订阅源", "本地源", "网页源", "批量检测", "回收站"),
            selected = subTab,
            onSelect = { subTab = it },
        )
        when (subTab) {
            0 -> SubscriptionTab()
            1 -> LocalTab()
            2 -> WebTab()
            3 -> ProbeTab()
            4 -> TrashScreen(embedded = true)
        }
    }
    // ---- 长按操作菜单（ModalBottomSheet） ----
    menuItem?.let { item ->
        ModalBottomSheet(
            onDismissRequest = { menuItem = null },
            shape = RoundedCornerShape(
                topStart = V5.CornerMd,
                topEnd = V5.CornerMd,
            ),
            containerColor = MaterialTheme.colorScheme.surface,
        ) {
            Column(modifier = Modifier.padding(bottom = 24.dp)) {
                Text(
                    text = item.fileName,
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                )
                val file = previewKindDir(context, item.kind)?.let { File(it, item.fileName) }
                MenuRow(Icons.Filled.Visibility, "文件预览") {
                    menuItem = null
                    onPreview(item.kind, item.fileName)
                }
                MenuRow(Icons.Filled.Edit, "文件编辑") {
                    menuItem = null
                    // v1.5.11：js / py / php 走 App 内规则编辑器（可回退 .bak）；
                    // 其他 kind 仍回退到系统文本编辑器。
                    if (item.kind == TAB_JS || item.kind == TAB_PY || item.kind == TAB_PHP) {
                        editItem = item
                    } else if (file == null || !openFileWithEditor(context, file)) {
                        AppToast.show(context, "没有可用的文本编辑器", long = true)
                    }
                }
                MenuRow(Icons.Filled.Share, "分享文件") {
                    menuItem = null
                    if (file == null || !shareFile(context, file)) {
                        AppToast.show(context, "分享失败", long = true)
                    }
                }
                MenuRow(Icons.Filled.Info, "文件信息") {
                    menuItem = null
                    infoItem = item
                }
                if (item.kind == TAB_WEB) {
                    // 网页源额外入口：打开嗅探浏览器（原单击行为）
                    MenuRow(Icons.Filled.Public, "打开嗅探浏览器") {
                        menuItem = null
                        webSites.firstOrNull { it.fileName == item.fileName }
                            ?.let(::openWebSniff)
                    }
                }
                MenuRow(
                    Icons.Filled.PushPin,
                    if (item.isPinned) "取消置顶" else "置顶到首",
                ) {
                    menuItem = null
                    togglePin(item)
                }
                MenuRow(Icons.Filled.Delete, "删除文件", destructive = true) {
                    menuItem = null
                    deleteItemState = item
                }
            }
        }
    }

    // ---- v1.5.11：站内规则编辑器 ----
    editItem?.let { item ->
        val file = previewKindDir(context, item.kind)?.let { File(it, item.fileName) }
        if (file != null) {
            RuleEditorDialog(
                fileName = item.fileName,
                kind = item.kind,
                file = file,
                onDismiss = { editItem = null },
                onSaved = { refreshTab(item.kind) },
            )
        }
    }

    // ---- 文件信息 ----
    infoItem?.let { item ->
        val file = previewKindDir(context, item.kind)?.let { File(it, item.fileName) } ?: return@let
        val modified = remember(item) {
            SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault())
                .format(Date(file.lastModified()))
        }
        TechDialog(
            onDismissRequest = { infoItem = null },
            title = "文件信息",
            dismissText = "关闭",
        ) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("文件名：${item.fileName}", style = MaterialTheme.typography.bodyMedium)
                    Text("大小：${PluginMarket.formatSize(file.length())}", style = MaterialTheme.typography.bodyMedium)
                    Text("修改时间：$modified", style = MaterialTheme.typography.bodyMedium)
                    Text("路径：${file.absolutePath}", style = MaterialTheme.typography.bodyMedium)
                }
        }
    }

    // ---- 删除二次确认 ----
    deleteItemState?.let { item ->
        TechDialog(
            onDismissRequest = { deleteItemState = null },
            title = "删除文件",
            confirmText = "删除",
            onConfirm = {
                deleteItemState = null
                deleteItem(item)
            },
        ) {
                Text(
                    "将「${item.fileName}」移入回收站，可随时恢复。",
                    style = MaterialTheme.typography.bodyMedium,
                )
        }
    }

    // ---- v1.1.14：压缩包删除二次确认（整包删除，含其中全部源） ----
    pendingDeleteZip?.let { zipName ->
        TechDialog(
            onDismissRequest = { pendingDeleteZip = null },
            title = "删除压缩包",
            confirmText = "删除",
            onConfirm = {
                pendingDeleteZip = null
                deleteZip(zipName)
            },
        ) {
                Text(
                    "将「$zipName」及其中全部源删除。",
                    style = MaterialTheme.typography.bodyMedium,
                )
        }
    }

    // ---- v0.108.0：订阅删除二次确认 ----
    pendingDeleteSub?.let { sub ->
        TechDialog(
            onDismissRequest = { pendingDeleteSub = null },
            title = "删除订阅",
            confirmText = "删除",
            onConfirm = {
                pendingDeleteSub = null
                removeSubscription(sub)
            },
        ) {
                Text(
                    "将「${sub.name}」移入回收站，可随时恢复。",
                    style = MaterialTheme.typography.bodyMedium,
                )
        }
    }

    // ---- v1.3.25 合并 2：源高危风险确认（确认后重调一次，跳过扫描） ----
    pendingRiskyImport?.let { (uri, risky, target) ->
        SourceRiskDialog(
            fileName = risky.fileName,
            report = risky.report,
            onDismissRequest = {
                pendingRiskyImport = null
                pendingRiskyResume = null
            },
            onConfirm = {
                pendingRiskyImport = null
                pendingRiskyResume = null
                refreshScope.launch {
                    val r = withContext(Dispatchers.IO) {
                        importRuleFile(context, uri, target, skipRiskScan = true)
                    }
                    onImportResult(r, target, uri)
                }
            },
        )
    }

    // ---- v0.112.0：订阅级备注/分组编辑 ----
    pendingEditSub?.let { sub ->
        var editNote by remember(sub) { mutableStateOf(sub.note) }
        var editGroup by remember(sub) { mutableStateOf(sub.group) }
        TechDialog(
            onDismissRequest = { pendingEditSub = null },
            title = "编辑订阅 · ${sub.name}",
            confirmText = "保存",
            onConfirm = {
                sub.note = editNote.trim()
                sub.group = editGroup.trim()
                persistApiGroup()
                pendingEditSub = null
            },
        ) {
            Column {
                Text(
                    text = "备注",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(4.dp))
                TechTextField(
                    value = editNote,
                    onValueChange = { editNote = it },
                    modifier = Modifier.fillMaxWidth(),
                    placeholder = "如：4K 资源多，更新快",
                )
                Spacer(Modifier.height(12.dp))
                Text(
                    text = "分组",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(4.dp))
                TechTextField(
                    value = editGroup,
                    onValueChange = { editGroup = it },
                    modifier = Modifier.fillMaxWidth(),
                    placeholder = "如：影视 / 直播",
                )
            }
        }
    }

    // ---- v0.90.0：批量检测进度（Worker 后台跑；关弹窗=后台继续，"取消检测"真 cancel） ----
    if (showProbeDialog && probeRunning) {
        TechDialog(
            onDismissRequest = { showProbeDialog = false },
            title = "批量检测中",
            subtitle = "8 秒超时自动判失败；关掉后切走/退后台会继续跑，跑完发通知",
            dismissText = "后台运行",
            confirmText = "取消检测",
            onConfirm = {
                SourceProbeWorker.cancel(context)
                showProbeDialog = false
            },
        ) {
            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            Spacer(Modifier.height(12.dp))
            Text(
                text = "正在检测：$probeLabel",
                color = MaterialTheme.colorScheme.onSurface,
                style = MaterialTheme.typography.bodyMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = "已完成 $probeDone / $probeTotal",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }

    if (showAddDialog) {
        TechDialog(
            onDismissRequest = { showAddDialog = false },
            title = "添加订阅",
            confirmText = "确定",
            onConfirm = { addSubscription() },
        ) {
                Column {
                    TechTextField(
                        value = nameInput,
                        onValueChange = { nameInput = it },
                        modifier = Modifier.fillMaxWidth(),
                        placeholder = "名称（选填，如：东篱线路）",
                    )
                    Spacer(Modifier.height(12.dp))
                    Text(
                        text = "输入站源订阅地址（CMS 接口 JSON）",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(12.dp))
                    TechTextField(
                        value = urlInput,
                        onValueChange = { urlInput = it; urlError = false },
                        modifier = Modifier.fillMaxWidth(),
                        placeholder = "https://…/api.php/provide/vod/",
                    )
                    if (urlError) {
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = "请输入以 http:// 或 https:// 开头的有效地址",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                        )
                    }
                    // v0.112.0：订阅级备注/分组（选填）
                    Spacer(Modifier.height(12.dp))
                    Text(
                        text = "备注",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(4.dp))
                    TechTextField(
                        value = noteInput,
                        onValueChange = { noteInput = it },
                        modifier = Modifier.fillMaxWidth(),
                        placeholder = "如：4K 资源多，更新快（选填）",
                    )
                    Spacer(Modifier.height(12.dp))
                    Text(
                        text = "分组",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(4.dp))
                    TechTextField(
                        value = groupInput,
                        onValueChange = { groupInput = it },
                        modifier = Modifier.fillMaxWidth(),
                        placeholder = "如：影视 / 直播（选填）",
                    )
                }
        }
    }

    // 1.5.7 订阅配置回滚：showRollbackSubConfirm 非空即是守卫（TechDialog 本身不带守卫）。
    if (showRollbackSubConfirm) {
        TechDialog(
            onDismissRequest = { showRollbackSubConfirm = false },
            title = "恢复上一份订阅配置？",
            subtitle = "把订阅配置恢复到上一份保存的配置，现在的配置会被覆盖。",
            confirmText = "恢复",
            onConfirm = {
                showRollbackSubConfirm = false
                doRollbackSubConfig()
            },
        ) { }
    }

    if (showWebAddDialog) {
        TechDialog(
            onDismissRequest = { showWebAddDialog = false },
            title = "添加网页站源",
            confirmText = "确定",
            onConfirm = { addWebSite() },
        ) {
                Column {
                    Text(
                        text = "输入网站名称和地址，长按条目菜单可打开嗅探浏览器",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(12.dp))
                    Text(
                        text = "名称",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(4.dp))
                    TechTextField(
                        value = webNameInput,
                        onValueChange = { webNameInput = it },
                        modifier = Modifier.fillMaxWidth(),
                        placeholder = "如：示例影视站",
                    )
                    Spacer(Modifier.height(12.dp))
                    Text(
                        text = "网址",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(4.dp))
                    TechTextField(
                        value = webUrlInput,
                        onValueChange = { webUrlInput = it; webUrlError = false },
                        modifier = Modifier.fillMaxWidth(),
                        placeholder = "https://…",
                    )
                    if (webUrlError) {
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = "请输入以 http:// 或 https:// 开头的有效地址",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                        )
                    }
                }
        }
    }

    if (showWebParseAddDialog) {
        TechDialog(
            onDismissRequest = { showWebParseAddDialog = false },
            title = "添加通用网页源",
            confirmText = "添加并启用",
            onConfirm = { addWebParseSite() },
        ) {
                Column {
                    Text(
                        text = "填写一个影视站网址即可，它会自动解析分类、列表、详情和播放地址，不需要脚本；名称空则自动取域名",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(12.dp))
                    Text(
                        text = "网址",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Spacer(Modifier.height(4.dp))
                    TechTextField(
                        value = webParseUrlInput,
                        onValueChange = { webParseUrlInput = it; webParseUrlError = false },
                        modifier = Modifier.fillMaxWidth(),
                        placeholder = "如：www.4kcz.com",
                    )
                    if (webParseUrlError) {
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = "请输入有效地址，如 www.xxx.com，不用加 http://",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                        )
                    }
                    Spacer(Modifier.height(12.dp))
                    Text(
                        text = "名称（选填，自动取域名）",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Spacer(Modifier.height(4.dp))
                    TechTextField(
                        value = webParseNameInput,
                        onValueChange = { webParseNameInput = it },
                        modifier = Modifier.fillMaxWidth(),
                        placeholder = "如：示例影视站",
                    )
                }
        }
    }
}

/** 网格卡片：类型徽标 + 文件名 + 激活打勾 + 启停开关 + 探活徽标 */
@Composable
@OptIn(ExperimentalFoundationApi::class)
private fun FileCard(
    item: GridFileItem,
    badgeLabel: String,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onToggleEnabled: (GridFileItem, Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    AppCard(
        modifier = modifier
            .fillMaxWidth()
            .alpha(if (item.enabled) 1f else 0.45f)
            .combinedClickable(onClick = onClick, onLongClick = onLongClick),
    ) {
        // v0.141.0：尽量小的单行紧凑卡——徽标＋名＋探活点＋当前勾＋开关一行排完，
        // 详情行与两行名全部去掉，名用小字单行省略；单击激活/长按菜单/开关启停都不变
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Surface(
                shape = RoundedCornerShape(6.dp),
                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f),
            ) {
                Text(
                    text = badgeLabel,
                    color = MaterialTheme.colorScheme.primary,
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp),
                )
            }
            if (item.isPinned) {
                Spacer(Modifier.width(4.dp))
                Icon(
                    imageVector = Icons.Filled.PushPin,
                    contentDescription = "已置顶",
                    tint = MaterialTheme.colorScheme.tertiary,
                    modifier = Modifier.size(14.dp),
                )
            }
            Spacer(Modifier.width(6.dp))
            Text(
                text = item.displayName,
                style = MaterialTheme.typography.bodySmall,
                fontWeight = if (item.isActive) FontWeight.Bold else FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Spacer(Modifier.width(4.dp))
            ProbeDot(item.probe)
            // v1.5.11：源测活状态文案（结果＋上次检测时间），与徽标同一来源。
            if (item.probe != null) {
                Spacer(Modifier.width(4.dp))
                Text(
                    text = probeStatusText(item.probe, item.probeCheckedAt),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                )
            }
            if (item.isActive) {
                Icon(
                    imageVector = Icons.Filled.Check,
                    contentDescription = "当前使用",
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp),
                )
            }
            Spacer(Modifier.width(2.dp))
            // v0.24.0：源级启停（禁用后首页/搜索/检测跳过该源）
            AppSwitch(
                checked = item.enabled,
                onCheckedChange = { onToggleEnabled(item, it) },
            )
        }
    }
}

/**
 * v1.1.14：压缩包头行——zip 文件名 + 内含源数 + 删除按钮（删整包，确认弹窗在外层）。
 */
@Composable
private fun ZipHeaderRow(
    zipName: String,
    count: Int,
    onDelete: () -> Unit,
) {
    AppCard(
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = Icons.Filled.FolderOpen,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(18.dp),
            )
            Spacer(Modifier.width(6.dp))
            Text(
                text = zipName,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Text(
                text = "$count 个源",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.width(4.dp))
            IconButton(onClick = onDelete) {
                Icon(
                    imageVector = Icons.Filled.Delete,
                    contentDescription = "删除压缩包",
                    tint = MaterialTheme.colorScheme.error,
                )
            }
        }
    }
}

/**
 * v1.1.14：压缩包内单条源——缩进一行，徽标 PY + 名 + 当前勾 + 启停开关，
 * 排版照抄 FileCard 单行紧凑卡；点按走 activatePy（身份串），长按菜单不给
 * （身份串不是磁盘文件，预览/编辑/删除文件菜单对它无意义）。
 */
@Composable
private fun ZipRuleRow(
    rule: RuleInfo,
    isActive: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
    onToggleEnabled: (Boolean) -> Unit,
) {
    AppCard(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 16.dp)
            .alpha(if (enabled) 1f else 0.45f)
            .clickable(onClick = onClick),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Surface(
                shape = RoundedCornerShape(6.dp),
                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f),
            ) {
                Text(
                    text = "PY",
                    color = MaterialTheme.colorScheme.primary,
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp),
                )
            }
            Spacer(Modifier.width(6.dp))
            Text(
                text = rule.title.ifBlank { rule.name },
                style = MaterialTheme.typography.bodySmall,
                fontWeight = if (isActive) FontWeight.Bold else FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Spacer(Modifier.width(4.dp))
            if (isActive) {
                Icon(
                    imageVector = Icons.Filled.Check,
                    contentDescription = "当前使用",
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp),
                )
            }
            Spacer(Modifier.width(2.dp))
            AppSwitch(
                checked = enabled,
                onCheckedChange = onToggleEnabled,
            )
        }
    }
}

/** 长按菜单行 */
@Composable
private fun MenuRow(
    icon: ImageVector,
    label: String,
    destructive: Boolean = false,
    onClick: () -> Unit,
) {
    val tint = if (destructive) MaterialTheme.colorScheme.error
    else MaterialTheme.colorScheme.onSurfaceVariant
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(22.dp),
        )
        Spacer(Modifier.width(16.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = if (destructive) tint else MaterialTheme.colorScheme.onSurface,
        )
    }
}

/** 类型徽标：CMS / drpy / PY / PHP / spider / 不支持 */
/** v0.46.0：刷新时间人话（刚刚/x 分钟前/x 小时前/x 天前）。 */
private fun timeAgo(ts: Long): String {
    val m = (System.currentTimeMillis() - ts) / 60000
    return when {
        m < 1 -> "刚刚"
        m < 60 -> "$m 分钟前"
        m < 1440 -> "${m / 60} 小时前"
        else -> "${m / 1440} 天前"
    }
}

@Composable
private fun KindBadge(kind: String) {    val (label, color) = when (kind) {
        SubSiteStore.KIND_CMS -> "CMS" to MaterialTheme.colorScheme.primary
        SubSiteStore.KIND_DRPY -> "drpy" to MaterialTheme.colorScheme.tertiary
        SubSiteStore.KIND_PY -> "PY" to MaterialTheme.colorScheme.secondary
        SubSiteStore.KIND_TYPE4 -> "PHP" to MaterialTheme.colorScheme.tertiary
        SubSiteStore.KIND_SPIDER -> "spider" to MaterialTheme.colorScheme.secondary
        else -> "不支持" to MaterialTheme.colorScheme.error
    }
    Surface(
        shape = RoundedCornerShape(6.dp),
        color = color.copy(alpha = 0.14f),
    ) {
        Text(
            text = label,
            color = color,
            style = MaterialTheme.typography.bodySmall,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
        )
    }
}

/**
 * v0.104.0：订阅卡片共用信息区——名称 / 站点数 / 延迟·检测时间 / 刷新状态。
 * 颜色铁律：全部走主题色，禁止硬编码 Color.White。
 */
/** v1.5.13：订阅卡个数行——收起卡与展开卡共用同一口径。 */
private fun subSiteCountText(cache: SubCache?, isParsing: Boolean): String = when {
    cache == null && isParsing -> "正在解析…"
    cache == null -> "未解析"
    cache.warehouses.isNotEmpty() -> "子仓 ${cache.warehouses.size} 个"
    else -> "站点 ${cache.sites.size} 个"
}

@Composable
private fun SubscriptionInfoLines(
    entry: SourceEntry,
    probe: SourceProbe.Result?,
    probeTime: Long,
    cache: SubCache?,
    refreshStatus: SubRefreshStore.SubStatus?,
    // v1.1.0：收起卡解析中显示——缓存未落盘且正在解析时写“正在解析…”，
    // 不再只写“未解析”让人以为订阅丢了。
    isParsing: Boolean = false,
) {
    // v0.115.0 修：本函数是多子节点发射器，必须自带 Column——v0.108.0 起收起卡片
    // 把它套在 Box（裁剪）里，Box 会把 Row/Text 全部叠在同一位置，文字互相重叠
    Column {
        Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
            text = entry.name,
            style = MaterialTheme.typography.bodyLarge,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f),
        )
        ProbeDot(probe)
    }
    Spacer(Modifier.height(6.dp))
    val siteText = subSiteCountText(cache, isParsing)
    Text(
        text = siteText,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
    )
    // v0.112.0：订阅级备注/分组小字（都没有则不占行）
    val subNoteLine = buildString {
        val g = entry.group.trim()
        val n = entry.note.trim()
        if (g.isNotBlank()) append("【$g】")
        if (n.isNotBlank()) {
            if (isNotEmpty()) append(" ")
            append(n)
        }
    }
    if (subNoteLine.isNotEmpty()) {
        Spacer(Modifier.height(4.dp))
        Text(
            text = subNoteLine,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
    Spacer(Modifier.height(4.dp))
    Row(verticalAlignment = Alignment.CenterVertically) {
        val (latencyText, latencyColor) = when (probe) {
            is SourceProbe.Result.Ok -> "${probe.ms}ms" to MaterialTheme.colorScheme.ok
            is SourceProbe.Result.Slow -> "${probe.ms}ms" to MaterialTheme.colorScheme.tertiary
            is SourceProbe.Result.Fail -> "无法连接" to MaterialTheme.colorScheme.error
            else -> "待检测" to MaterialTheme.colorScheme.onSurfaceVariant
        }
        Text(
            text = latencyText,
            style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.Bold,
            color = latencyColor,
            maxLines = 1,
        )
        Text(
            text = " · ",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            text = "检测 ${SourceProbeStore.agoText(probeTime)}",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
    if (refreshStatus != null) {
        Spacer(Modifier.height(4.dp))
        // v1.5.6：导入明细行——失败给原因 + 旧站已保留；部分成功给失败站数（沿用旧站的数也写清）。
        val importLine = when {
            !refreshStatus.ok -> "本次刷新失败" +
                refreshStatus.error.takeIf { it.isNotBlank() }?.let { "：$it" }.orEmpty() +
                // fix1：错误文案本身已带“旧站已保留”时不再重复拼一次（按结尾判，
                // 文案中间偶然出现同词不算）。
                (if (refreshStatus.error.endsWith("旧站已保留")) "" else " · 旧站已保留")
            refreshStatus.status == SubRefreshStore.STATUS_PARTIAL -> buildString {
                append("上次导入：${timeAgo(refreshStatus.checkedAt)}")
                if (refreshStatus.total > 0) append(" · ${refreshStatus.total} 站")
                val failedTotal = refreshStatus.carriedOver + refreshStatus.failed
                if (failedTotal > 0) {
                    append(" · $failedTotal 站展开失败")
                    if (refreshStatus.carriedOver > 0) append("，已沿用旧站")
                    if (refreshStatus.failed > 0) append("（${refreshStatus.failed} 站无旧站）")
                }
                if (refreshStatus.invalidEntries > 0) append(" · ${refreshStatus.invalidEntries} 条目无效已跳过")
            }
            else -> "上次刷新：${timeAgo(refreshStatus.checkedAt)}"
        }
        Text(
            text = importLine,
            style = MaterialTheme.typography.bodySmall,
            color = if (!refreshStatus.ok) MaterialTheme.colorScheme.error
            else MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
    }
}

/** v0.108.0：炫彩渐变描边卡片容器——照 TechDialog 的 1.5dp 四色渐变描边口径（跟随主题）。 */
@Composable
private fun RainbowRingCard(
    onClick: (() -> Unit)? = null,
    content: @Composable () -> Unit,
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .background(
                Brush.linearGradient(LocalBrandGradient.current),
                RoundedCornerShape(V5.CornerMd),
            )
            .padding(1.5.dp)
            .clip(RoundedCornerShape(V5.CornerMd)),
    ) {
        AppCard(modifier = Modifier.fillMaxWidth(), onClick = onClick, content = content)
    }
}

/** v0.104.0：订阅 2 列卡片（收起态，对标 DsPlayer 资源页） */
/** v0.247.0（DS28）：订阅收起卡与展开卡共用的操作行——开关+编辑+删除+展开/收起，顺序尺寸文案全一致，只差末尾按钮方向。 */
@Composable
private fun SubscriptionActionRow(
    enabled: Boolean,
    onToggle: (Boolean) -> Unit,
    onEdit: () -> Unit,
    onRemove: () -> Unit,
    expandIcon: ImageVector,
    expandDescription: String,
    onExpandCollapse: () -> Unit,
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        AppSwitch(
            checked = enabled,
            onCheckedChange = onToggle,
        )
        Spacer(Modifier.weight(1f))
        // v0.112.0：编辑订阅备注/分组
        IconButton(onClick = onEdit, modifier = Modifier.size(36.dp)) {
            Icon(
                imageVector = Icons.Filled.Edit,
                contentDescription = "编辑备注分组",
            )
        }
        IconButton(onClick = onRemove, modifier = Modifier.size(36.dp)) {
            Icon(
                imageVector = Icons.Filled.Delete,
                contentDescription = "删除",
            )
        }
        IconButton(onClick = onExpandCollapse, modifier = Modifier.size(36.dp)) {
            Icon(
                imageVector = expandIcon,
                contentDescription = expandDescription,
            )
        }
    }
}

/** v1.5.13：订阅 2 列短卡（截图风）——64dp 高、左 44dp 图标 + 名/个数 + 右灰箭头；
 * 开关/编辑/删除不在卡面，点整卡展开，操作行只在展开卡里出现。 */
@Composable
private fun SubscriptionGridCard(
    entry: SourceEntry,
    cache: SubCache?,
    isParsing: Boolean,
    onExpand: () -> Unit,
) {
    AppCard(onClick = onExpand) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth().height(64.dp).padding(horizontal = 12.dp),
        ) {
            SourceLogo(
                logoUrl = siteLogoUrl(entry.name, entry.name, null),
                name = entry.name,
                size = 44.dp,
            )
            Spacer(Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = entry.name,
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = subSiteCountText(cache, isParsing),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Icon(
                imageVector = Icons.Filled.ChevronRight,
                contentDescription = "展开站点",
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(24.dp),
            )
        }
    }
}

/** v0.104.0：订阅展开卡片（占满整行；内容复用原展开逻辑，只换容器） */
@Composable
private fun SubscriptionExpandedCard(
    entry: SourceEntry,
    subUrl: String,
    probe: SourceProbe.Result?,
    probeTime: Long,
    cache: SubCache?,
    refreshStatus: SubRefreshStore.SubStatus?,
    currentSiteKey: String?,
    caches: SnapshotStateMap<String, SubCache>,
    parsingMap: SnapshotStateMap<String, Boolean>,
    expandedMap: SnapshotStateMap<String, Boolean>,
    onToggle: (Boolean) -> Unit,
    onRemove: () -> Unit,
    onCollapse: () -> Unit,
    onParse: (String) -> Unit,
    onSetCurrent: (subUrl: String, siteKey: String, siteName: String) -> Unit,
    onEdit: () -> Unit,
    onOpenBookSource: () -> Unit = {},
) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    // v0.108.0：展开卡片也套炫彩描边，与收起卡片统一
    RainbowRingCard {
        Column(modifier = Modifier.padding(12.dp)) {
            SubscriptionInfoLines(
                entry = entry,
                probe = probe,
                probeTime = probeTime,
                cache = cache,
                refreshStatus = refreshStatus,
                isParsing = parsingMap[subUrl] == true,
            )
            Spacer(Modifier.height(8.dp))
            SubscriptionActionRow(
                enabled = entry.enabled,
                onToggle = onToggle,
                onEdit = onEdit,
                onRemove = onRemove,
                expandIcon = Icons.Filled.ExpandLess,
                expandDescription = "收起",
                onExpandCollapse = onCollapse,
            )
            // v0.42.0：完整订阅链接展示 + 复制（原展开逻辑）
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 4.dp),
            ) {
                SelectionContainer(modifier = Modifier.weight(1f)) {
                    Text(
                        text = subUrl,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                IconButton(
                    onClick = {
                        clipboard.setText(AnnotatedString(subUrl))
                        AppToast.show(context, "订阅链接已复制", long = false)
                    },
                    modifier = Modifier.size(36.dp),
                ) {
                    Icon(
                        imageVector = Icons.Filled.ContentCopy,
                        contentDescription = "复制链接",
                    )
                }
            }
            SubscriptionCacheBody(
                cacheUrl = subUrl,
                caches = caches,
                parsing = parsingMap,
                expandedMap = expandedMap,
                currentSiteKey = currentSiteKey,
                onParse = onParse,
                onSetCurrent = onSetCurrent,
                parseButtonText = "解析站点",
                depth = 0,
                onOpenBookSource = onOpenBookSource,
            )
        }
    }
}

/**
 * v0.43.0：订阅内容体（解析中 / 未解析 / 多仓 / 站点列表 四态）。
 * 多仓的子仓展开后复用同一套逻辑；depth 限嵌套一层，子仓若仍是多仓只给提示。
 */
@Composable
private fun SubscriptionCacheBody(
    cacheUrl: String,
    caches: SnapshotStateMap<String, SubCache>,
    parsing: SnapshotStateMap<String, Boolean>,
    expandedMap: SnapshotStateMap<String, Boolean>,
    currentSiteKey: String?,
    onParse: (String) -> Unit,
    onSetCurrent: (subUrl: String, siteKey: String, siteName: String) -> Unit,
    parseButtonText: String,
    depth: Int,
    onOpenBookSource: () -> Unit = {},
) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val cache = caches[cacheUrl]
    val isParsing = parsing[cacheUrl] == true
    when {
        isParsing -> {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(vertical = 8.dp),
            ) {
                CircularProgressIndicator(
                    modifier = Modifier.size(20.dp),
                    strokeWidth = 2.dp,
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = "正在解析订阅…",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        cache == null -> {
            AppButton(
                text = parseButtonText,
                onClick = { onParse(cacheUrl) },
                variant = AppButtonVariant.Ghost,
            )
        }
        cache.warehouses.isNotEmpty() && depth == 0 -> {
            Text(
                text = "子仓（${cache.warehouses.size}）· 展开子仓查看站点",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(vertical = 4.dp),
            )
            cache.warehouses.forEach { wh ->
                val whExpanded = expandedMap[wh.url] == true
                Column(modifier = Modifier.padding(vertical = 2.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = wh.name,
                                style = MaterialTheme.typography.bodyMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = wh.url,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        IconButton(
                            onClick = {
                                clipboard.setText(AnnotatedString(wh.url))
                                AppToast.show(context, "子仓链接已复制", long = false)
                            },
                            modifier = Modifier.size(36.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.ContentCopy,
                                contentDescription = "复制子仓链接",
                            )
                        }
                        IconButton(
                            onClick = { expandedMap[wh.url] = !whExpanded },
                            modifier = Modifier.size(36.dp),
                        ) {
                            Icon(
                                imageVector = if (whExpanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                                contentDescription = if (whExpanded) "收起子仓" else "展开子仓",
                            )
                        }
                    }
                    AnimatedVisibility(visible = whExpanded) {
                        Column(modifier = Modifier.padding(start = 12.dp)) {
                            SubscriptionCacheBody(
                                cacheUrl = wh.url,
                                caches = caches,
                                parsing = parsing,
                                expandedMap = expandedMap,
                                currentSiteKey = currentSiteKey,
                                onParse = onParse,
                                onSetCurrent = onSetCurrent,
                                parseButtonText = "解析子仓",
                                depth = 1,
                                onOpenBookSource = onOpenBookSource,
                            )
                        }
                    }
                }
            }
        }
        else -> {
            if (cache.warehouses.isNotEmpty()) {
                Text(
                    text = "该子仓仍为多仓（${cache.warehouses.size} 个子仓），请将其链接单独添加为订阅",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = 4.dp),
                )
            } else {
                SubscriptionSiteRows(
                    cache = cache,
                    cacheUrl = cacheUrl,
                    caches = caches,
                    currentSiteKey = currentSiteKey,
                    onParse = onParse,
                    onSetCurrent = onSetCurrent,
                    onOpenBookSource = onOpenBookSource,
                )
            }
        }
    }
}

/** v0.43.0：站点列表（表头 + 行），订阅与子仓共用。 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SubscriptionSiteRows(
    cache: SubCache,
    cacheUrl: String,
    caches: SnapshotStateMap<String, SubCache>,
    currentSiteKey: String?,
    onParse: (String) -> Unit,
    onSetCurrent: (subUrl: String, siteKey: String, siteName: String) -> Unit,
    onOpenBookSource: () -> Unit = {},
) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    // v0.112.0：分组 chips 筛选（只有站点被标过分组才出现）
    val groups = remember(cache) {
        cache.sites.map { it.group.trim() }.filter { it.isNotBlank() }.distinct()
    }
    var groupFilter by remember(cacheUrl) { mutableStateOf("") }
    val visibleSites = if (groupFilter.isBlank()) cache.sites
    else cache.sites.filter { it.group.trim() == groupFilter }
    // v0.112.0：站点备注/分组编辑弹窗（挂起的待编辑站点）
    var editingSite by remember(cacheUrl) { mutableStateOf<SubSiteRecord?>(null) }
    if (groups.isNotEmpty()) {
        FlowRow(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            V5Chip(
                text = "全部",
                small = true,
                selected = groupFilter.isBlank(),
                onClick = { groupFilter = "" },
            )
            groups.forEach { g ->
                V5Chip(
                    text = g,
                    small = true,
                    selected = groupFilter == g,
                    onClick = { groupFilter = if (groupFilter == g) "" else g },
                )
            }
        }
    }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Text(
            text = "站点（${visibleSites.size}）· 点站点设为当前源并回主页",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f),
        )
        AppButton(
            text = "刷新",
            onClick = { onParse(cacheUrl) },
            variant = AppButtonVariant.Ghost,
        )
    }
    visibleSites.forEach { rec ->
        val key = SubSiteStore.siteKey(cacheUrl, rec)
        val isCurrent = key == currentSiteKey
        val supported = rec.kind != SubSiteStore.KIND_UNSUPPORTED
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable {
                    if (supported) {
                        onSetCurrent(cacheUrl, rec.key, rec.name)
                    } else {
                        AppToast.show(context, rec.reason.ifBlank { "该站点暂不支持" }, long = true)
                    }
                }
                .padding(vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = rec.name,
                    style = MaterialTheme.typography.bodyMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                // v0.112.0：备注/分组小字展示（都没有则不占行）
                val subLine = buildString {
                    val g = rec.group.trim()
                    val n = rec.note.trim()
                    if (g.isNotBlank()) append("【$g】")
                    if (n.isNotBlank()) {
                        if (isNotEmpty()) append(" ")
                        append(n)
                    }
                }
                if (subLine.isNotEmpty()) {
                    Text(
                        text = subLine,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                // v1.3.33：小说/漫画类子站分流——完整引擎不接，但不能只让用户
                // 干看着：显示站点原始类型（订阅声明的 typeLabel），给“复制
                // 地址”和“去书源页”直达导航；本站地址不能直接当 Legado 书源
                // 导入，到书源页按书源格式导入。
                if (!supported && rec.reason == SubSiteStore.REASON_NOVEL_COMIC) {
                    Text(
                        text = "原始类型：${rec.typeLabel.ifBlank { "小说/漫画" }}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Row {
                        TextButton(onClick = {
                            clipboard.setText(AnnotatedString(rec.origApi.ifBlank { rec.api }))
                            AppToast.show(context, "已复制地址", long = false)
                        }) { Text("复制地址") }
                        TextButton(onClick = { onOpenBookSource() }) { Text("去书源页") }
                    }
                }
            }
            Spacer(Modifier.width(8.dp))
            KindBadge(rec.kind)
            Spacer(Modifier.width(8.dp))
            // v0.112.0：编辑备注/分组
            IconButton(
                onClick = { editingSite = rec },
                modifier = Modifier.size(36.dp),
            ) {
                Icon(
                    imageVector = Icons.Filled.Edit,
                    contentDescription = "编辑备注分组",
                )
            }
            Spacer(Modifier.width(4.dp))
            // v0.24.0：站点级启停（禁用后聚合搜索跳过）
            AppSwitch(
                checked = rec.enabled,
                onCheckedChange = { enabled ->
                    SubSiteStore.setSiteEnabled(
                        context, cacheUrl, rec.key, enabled,
                    )
                    SubSiteStore.getCached(context, cacheUrl)?.let {
                        caches[cacheUrl] = it
                    }
                },
            )
            Spacer(Modifier.width(4.dp))
            if (isCurrent) {
                Icon(
                    imageVector = Icons.Filled.Check,
                    contentDescription = "点播页当前源",
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp),
                )
            } else {
                Spacer(Modifier.size(20.dp))
            }
        }
    }
    // v0.112.0：站点备注/分组编辑弹窗
    val target = editingSite
    if (target != null) {
        var noteInput by remember(target.key) { mutableStateOf(target.note) }
        var groupInput by remember(target.key) { mutableStateOf(target.group) }
        TechDialog(
            onDismissRequest = { editingSite = null },
            title = "编辑站点 · ${target.name}",
            confirmText = "保存",
            onConfirm = {
                SubSiteStore.setSiteNoteGroup(
                    context, cacheUrl, target.key, noteInput.trim(), groupInput.trim(),
                )
                SubSiteStore.getCached(context, cacheUrl)?.let { caches[cacheUrl] = it }
                editingSite = null
            },
        ) {
            Column {
                Text(
                    text = "备注",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(4.dp))
                TechTextField(
                    value = noteInput,
                    onValueChange = { noteInput = it },
                    modifier = Modifier.fillMaxWidth(),
                    placeholder = "如：4K 资源多，更新快",
                )
                Spacer(Modifier.height(12.dp))
                Text(
                    text = "分组",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(4.dp))
                TechTextField(
                    value = groupInput,
                    onValueChange = { groupInput = it },
                    modifier = Modifier.fillMaxWidth(),
                    placeholder = "如：影视 / 直播",
                )
            }
        }
    }
}
