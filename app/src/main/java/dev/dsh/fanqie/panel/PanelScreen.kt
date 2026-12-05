package dev.dsh.fanqie.panel

import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

internal data class PanelUiState(
    val currentTitle: String = "正在读取书籍…",
    val currentChapter: String = "",
    val catalogText: String = "目录尚未就绪",
    val queueCount: Int = 0,
    val globalMessage: String = "",
    val operationMessage: String = "",
    val tasks: List<PanelTask> = emptyList(),
    val overlay: PanelOverlay? = null
)

internal data class PanelTask(
    val key: String,
    val title: String,
    val state: String,
    val note: String,
    val success: Int,
    val failed: Int,
    val total: Int,
    val exporting: Boolean,
    val exportState: String,
    val exportNote: String,
    val primaryAction: String
)

internal data class PanelMenuItem(val label: String, val action: String)

internal data class PanelOverlay(
    val type: String,
    val title: String = "",
    val message: String = "",
    val key: String = "",
    val menuItems: List<PanelMenuItem> = emptyList(),
    val rangeStart: String = "1",
    val rangeEnd: String = "1",
    val rangeError: String = "",
    val clearCache: Boolean = false,
    val verbose: Boolean = false,
    val feedback: String = ""
)

internal data class PanelActions(
    val onClose: () -> Unit,
    val onTools: () -> Unit,
    val onRefresh: () -> Unit,
    val onDirectory: () -> Unit,
    val onHelp: () -> Unit,
    val onDiagnostics: () -> Unit,
    val onImportCurrent: () -> Unit,
    val onChooseRange: () -> Unit,
    val onImportAll: () -> Unit,
    val onTaskDetails: (String) -> Unit,
    val onTaskActions: (String) -> Unit,
    val onOverlayDismiss: () -> Unit,
    val onOverlayAction: (String) -> Unit,
    val onRangeStart: (String) -> Unit,
    val onRangeEnd: (String) -> Unit,
    val onSubmitRange: () -> Unit,
    val onClearCache: (Boolean) -> Unit,
    val onCopyDiagnostics: () -> Unit,
    val onToggleVerbose: () -> Unit
)

@Composable
internal fun PanelScreen(state: PanelUiState, actions: PanelActions) {
    AppSurface(Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp))) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(start = 12.dp, top = 2.dp, end = 6.dp, bottom = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    AppText("番茄助手", size = 16.sp, bold = true, maxLines = 2)
                    Spacer(Modifier.height(2.dp))
                    AppText("阅读页工具 · 本机保存", size = 11.sp, color = AppPalette.muted)
                }
                AppButton("⋯", actions.onTools, primary = false, compact = true)
                AppButton("×", actions.onClose, primary = false, compact = true)
            }
            Spacer(Modifier.height(1.dp))
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = false)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 8.dp, vertical = 4.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                AppCard(modifier = Modifier.fillMaxWidth(), compact = true) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        AppText("当前阅读", size = 10.sp, color = AppPalette.muted)
                        AppText(state.currentTitle, size = 13.sp, bold = true, maxLines = 2, modifier = Modifier.weight(1f))
                    }
                    val readingInfo = listOf(
                        state.currentChapter,
                        state.catalogText.removeSuffix(" · 仅含当前已加载部分"),
                    ).filter { it.isNotEmpty() }.joinToString(" · ")
                    AppText(readingInfo, size = 11.sp, color = AppPalette.muted)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        AppButton("当前章", actions.onImportCurrent, modifier = Modifier.weight(1f), primary = false, compact = true)
                        AppButton("选范围", actions.onChooseRange, modifier = Modifier.weight(1f), primary = false, compact = true)
                        AppButton("已加载目录", actions.onImportAll, modifier = Modifier.weight(1.2f), primary = false, compact = true)
                    }
                }

                Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    AppText("下载队列", size = 12.sp, bold = true, modifier = Modifier.weight(1f))
                    AppText("${state.queueCount} 本", size = 11.sp, color = AppPalette.muted)
                }
                val banner = state.globalMessage.ifEmpty { state.operationMessage }
                if (banner.isNotEmpty()) {
                    AppNotice(text = banner, tone = messageTone(banner), modifier = Modifier.fillMaxWidth())
                }
                if (state.tasks.isEmpty()) {
                    AppCard(modifier = Modifier.fillMaxWidth(), compact = true) {
                        AppText("还没有下载任务", size = 14.sp, bold = true)
                        AppText("从上方导入章节，进度会显示在这里。", size = 12.sp, color = AppPalette.muted)
                    }
                } else {
                    state.tasks.forEach { task -> TaskCard(task, actions) }
                }
                AppText("目录仅含已加载部分；进度仅代表导入范围，不保证整本完整。", size = 11.sp, color = AppPalette.muted)
            }
        }
    }
    state.overlay?.let { overlay -> OverlayContent(overlay, actions) }
}

@Composable
private fun TaskCard(task: PanelTask, actions: PanelActions) {
    val tone = stateColor(task.state)
    AppCard(modifier = Modifier.fillMaxWidth(), compact = true) {
        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            AppText(task.title, size = 13.sp, bold = true, maxLines = 2,
                modifier = Modifier.weight(1f).clickable { actions.onTaskDetails(task.key) })
            AppText(stateName(task.state), size = 10.sp, color = tone)
        }
        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                val counts = "${task.success}/${task.total} 章" +
                    if (task.failed > 0) " · 失败 ${task.failed}" else ""
                AppText(counts, size = 11.sp,
                    color = if (task.failed > 0) AppPalette.error else AppPalette.muted,
                    modifier = Modifier.clickable { actions.onTaskDetails(task.key) })
                val fraction = if (task.total > 0) (task.success.toFloat() / task.total).coerceIn(0f, 1f) else 0f
                AppProgress(progress = fraction, modifier = Modifier.fillMaxWidth())
                if (task.state != "done" && task.note.isNotEmpty()) {
                    AppText(task.note, size = 11.sp,
                        color = if (task.state == "error") AppPalette.error else AppPalette.muted,
                        maxLines = 2, modifier = Modifier.clickable { actions.onTaskDetails(task.key) })
                }
            }
            val busy = task.exporting || task.state == "deleting"
            val caption = when {
                task.exporting -> "正在导出…"
                task.state == "deleting" -> "正在删除…"
                task.primaryAction == "pause" -> "暂停下载"
                task.primaryAction == "retry" -> "重试失败"
                task.primaryAction == "export" -> "导出 TXT"
                else -> "继续下载"
            }
            AppButton(
                caption,
                onClick = { actions.onOverlayAction("primary:${task.key}") },
                modifier = Modifier.widthIn(max = 108.dp),
                enabled = !busy,
                compact = true
            )
            AppButton(
                "更多",
                onClick = { actions.onTaskActions(task.key) },
                primary = false,
                enabled = !busy,
                compact = true
            )
        }
        if (task.exportNote.isNotEmpty()) {
            val exportTone = when (task.exportState) {
                "error" -> AppPalette.error
                "done" -> AppPalette.good
                else -> AppPalette.accent
            }
            AppText(task.exportNote, size = 11.sp, color = exportTone)
        }
    }
}

@Composable
private fun OverlayContent(overlay: PanelOverlay, actions: PanelActions) {
    when (overlay.type) {
        "tools", "task-actions" -> AppMenu(title = overlay.title, onDismiss = actions.onOverlayDismiss) {
            overlay.menuItems.forEach { item ->
                AppButton(item.label, onClick = { actions.onOverlayAction(item.action) }, primary = false, modifier = Modifier.fillMaxWidth())
            }
            AppButton("关闭", onClick = actions.onOverlayDismiss, primary = false, modifier = Modifier.fillMaxWidth())
        }
        "range" -> AppDialog(title = overlay.title, onDismiss = actions.onOverlayDismiss) {
            AppTextField(overlay.rangeStart, actions.onRangeStart, label = "起始章序号 · 从 1 开始", modifier = Modifier.fillMaxWidth(), error = overlay.rangeError.takeIf { it.isNotEmpty() }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
            AppTextField(overlay.rangeEnd, actions.onRangeEnd, label = "结束章序号 · 最多 ${overlay.message} 章", modifier = Modifier.fillMaxWidth(), error = overlay.rangeError.takeIf { it.isNotEmpty() }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                AppButton("取消", actions.onOverlayDismiss, primary = false, modifier = Modifier.weight(1f))
                AppButton("导入并开始", actions.onSubmitRange, modifier = Modifier.weight(1f))
            }
        }
        "catalog", "details", "failures", "help" -> AppDialog(title = overlay.title, onDismiss = actions.onOverlayDismiss) {
            SelectionContainer { AppText(overlay.message, modifier = Modifier.fillMaxWidth(), color = AppPalette.muted) }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (overlay.type == "catalog") {
                    AppButton("取消", actions.onOverlayDismiss, primary = false, modifier = Modifier.weight(1f))
                    AppButton("导入并开始", { actions.onOverlayAction("confirm-catalog") }, modifier = Modifier.weight(1f))
                } else {
                    AppButton("关闭", actions.onOverlayDismiss, primary = false, modifier = Modifier.fillMaxWidth())
                }
            }
        }
        "delete" -> AppDialog(title = overlay.title, onDismiss = actions.onOverlayDismiss) {
            AppText(overlay.message, color = AppPalette.muted)
            AppCheck(overlay.clearCache, actions.onClearCache, "同时清理该任务章节缓存")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                AppButton("保留任务", actions.onOverlayDismiss, primary = false, modifier = Modifier.weight(1f))
                AppButton("删除任务", { actions.onOverlayAction("confirm-delete:${overlay.key}") }, modifier = Modifier.weight(1f))
            }
        }
        "diagnostics" -> AppDialog(title = overlay.title, onDismiss = actions.onOverlayDismiss) {
            SelectionContainer { AppText(overlay.message, modifier = Modifier.fillMaxWidth(), size = 12.sp, color = AppPalette.muted) }
            AppCheck(overlay.verbose, { actions.onToggleVerbose() }, if (overlay.verbose) "关闭详细系统日志" else "开启详细系统日志")
            if (overlay.feedback.isNotEmpty()) AppNotice(overlay.feedback, tone = if (overlay.feedback.contains("失败") || overlay.feedback.contains("无法")) "error" else "good")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                AppButton("复制诊断", actions.onCopyDiagnostics, primary = false, modifier = Modifier.weight(1f))
                AppButton("关闭", actions.onOverlayDismiss, modifier = Modifier.weight(1f))
            }
        }
    }
}

@Composable
internal fun PanelEntry(onClick: () -> Unit, onLongClick: () -> Unit, atTop: Boolean) {
    AppEntry(
        text = if (atTop) "下载 ↑" else "下载 ↓",
        onClick = onClick,
        onLongClick = onLongClick,
        modifier = Modifier.fillMaxWidth()
    )
}

private fun stateName(state: String): String = when (state) {
    "deleting" -> "正在删除"
    "queued" -> "已排队"
    "running" -> "下载中"
    "waiting" -> "等待阅读页"
    "done" -> "已完成"
    "partial" -> "部分完成"
    "cancelled" -> "已取消"
    "error" -> "任务异常"
    else -> "已暂停"
}

@Composable
private fun stateColor(state: String): Color = when (state) {
    "done" -> AppPalette.good
    "partial", "error" -> AppPalette.error
    "running", "queued" -> AppPalette.accent
    "waiting", "deleting" -> AppPalette.warning
    else -> AppPalette.muted
}

private fun messageTone(message: String): String = when {
    message.contains("失败") || message.contains("无法") || message.contains("错误") -> "error"
    message.contains("正在") || message.contains("等待") -> "warning"
    else -> "info"
}
