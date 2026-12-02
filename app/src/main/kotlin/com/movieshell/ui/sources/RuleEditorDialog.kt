package com.movieshell.ui.sources

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import com.movieshell.data.store.RuleFileStore
import com.movieshell.ui.components.AppToast
import com.movieshell.ui.components.TechDialog
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/**
 * v1.5.11：站内规则编辑器（js / py / php 规则文件，App 内直接改）。
 *
 * - 文本框自带滚动：TechDialog 传 scrollable = false，内容自己滚
 *   （外层再包滚动会量出无限高而崩，见 AGENTS.md 弹窗滚动铁律）。
 * - 保存前走 RuleFileStore.validateRule（非空＋kind 特征）；保存时旧版
 *   先拷 .bak，改坏点「恢复上一版」即回退；保存后调 onSaved 刷新列表。
 * - 其他 kind（网页源等）不走这里，菜单里仍回退到系统文本编辑器。
 */
@Composable
fun RuleEditorDialog(
    fileName: String,
    kind: String,
    file: File,
    onDismiss: () -> Unit,
    onSaved: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var text by remember { mutableStateOf<String?>(null) }
    var loadFailed by remember { mutableStateOf(false) }
    var hasBackup by remember { mutableStateOf(false) }
    var saving by remember { mutableStateOf(false) }

    LaunchedEffect(file) {
        text = withContext(Dispatchers.IO) { RuleFileStore.readRuleText(file) }
        loadFailed = text == null
        hasBackup = withContext(Dispatchers.IO) { RuleFileStore.hasRuleBackup(file) }
    }

    fun doSave() {
        val current = text ?: return
        if (saving) return
        val error = RuleFileStore.validateRule(kind, current)
        if (error != null) {
            AppToast.show(context, error, long = true)
            return
        }
        saving = true
        scope.launch {
            try {
                val ok = withContext(Dispatchers.IO) { RuleFileStore.writeRuleText(file, current) }
                if (ok) {
                    AppToast.show(context, "已保存", long = false)
                    onSaved()
                    onDismiss()
                } else {
                    AppToast.show(context, "保存失败", long = true)
                }
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                AppToast.show(context, "保存失败：${e.message}", long = true)
            } finally {
                saving = false
            }
        }
    }

    TechDialog(
        onDismissRequest = onDismiss,
        title = "编辑规则：$fileName",
        confirmText = if (saving) "保存中…" else "保存",
        confirmEnabled = text != null && !loadFailed && !saving,
        onConfirm = { doSave() },
        scrollable = false,
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (loadFailed) {
                Text(
                    text = "读取失败（文件不存在或超过 2MB），无法编辑。",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.error,
                )
            } else {
                OutlinedTextField(
                    value = text.orEmpty(),
                    onValueChange = { text = it },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(420.dp),
                    textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                    placeholder = { Text("正在读取规则…") },
                    singleLine = false,
                    maxLines = Int.MAX_VALUE,
                )
                if (hasBackup) {
                    Row(modifier = Modifier.fillMaxWidth()) {
                        TextButton(
                            onClick = {
                                scope.launch {
                                    try {
                                        val bak = withContext(Dispatchers.IO) {
                                            RuleFileStore.readRuleText(RuleFileStore.ruleBackupFile(file))
                                        }
                                        if (bak != null) {
                                            text = bak
                                            AppToast.show(context, "已恢复到上一版", long = false)
                                        } else {
                                            AppToast.show(context, "上一版读取失败", long = true)
                                        }
                                    } catch (e: Exception) {
                                        if (e is CancellationException) throw e
                                        AppToast.show(context, "恢复失败：${e.message}", long = true)
                                    }
                                }
                            },
                        ) {
                            Text("恢复上一版")
                        }
                    }
                }
                Text(
                    text = "保存前先校验规则特征（非空、含 kind 关键声明），旧版自动备份为 .bak。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 4.dp),
                )
            }
        }
    }
}
