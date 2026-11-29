package dev.dsh.fanqie.panel

import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Observable presentation only; all directory writes remain in MainActivity's serial executor. */
@Stable
class LauncherUiState {
    var mode by mutableStateOf("material")
    var loaded by mutableStateOf(false)
    var loading by mutableStateOf(true)
    var location by mutableStateOf("正在读取导出目录…")
    var sync by mutableStateOf("正在读取目录状态…")
    var syncTone by mutableStateOf("info")
    var settingsBusy by mutableStateOf(false)
    var themeBusy by mutableStateOf(false)
    var notice by mutableStateOf("")
    var noticeTone by mutableStateOf("info")
}

/** Java bridge entry: keeps the existing launcher class and Android result handling. */
fun installLauncherUi(activity: MainActivity, state: LauncherUiState) {
    activity.setContent { LauncherScreen(activity, state) }
}

@Composable
private fun LauncherScreen(activity: MainActivity, state: LauncherUiState) {
    var page by rememberSaveable { mutableStateOf("home") }
    var menu by rememberSaveable { mutableStateOf(false) }
    var report by remember { mutableStateOf(ExportDiagnostics.snapshot()) }
    var verbose by remember { mutableStateOf(ExportDiagnostics.verbose()) }
    var diagnosticFeedback by remember { mutableStateOf("") }
    val homeScroll = rememberScrollState()
    val themeScroll = rememberScrollState()
    val showcaseScroll = rememberScrollState()
    val diagnosticsScroll = rememberScrollState()
    val pageScroll = when (page) {
        "theme" -> themeScroll
        "showcase" -> showcaseScroll
        "diagnostics" -> diagnosticsScroll
        else -> homeScroll
    }
    val openDiagnostics: () -> Unit = {
        report = ExportDiagnostics.snapshot()
        verbose = ExportDiagnostics.verbose()
        diagnosticFeedback = ""
        page = "diagnostics"
        menu = false
    }
    BackHandler(enabled = page != "home" && !menu) { page = "home" }

    ThemeRoot(state.mode) {
        val background = AppPalette.background.toArgb()
        SideEffect { activity.updateSystemBars(background) }
        AppSurface(Modifier.fillMaxSize()) {
            Column(Modifier.fillMaxSize().safeDrawingPadding()) {
                Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    if (page == "home") {
                        Image(painterResource(R.drawable.ic_brand_mark), contentDescription = null,
                            modifier = Modifier.size(42.dp))
                    }
                    Column(Modifier.weight(1f)) {
                        AppText(when (page) {
                            "theme" -> "界面主题"
                            "showcase" -> "组件展示"
                            "diagnostics" -> "模块导出诊断"
                            else -> "番茄下载面板"
                        }, size = 19.sp, bold = true)
                        AppText(if (page == "home") "阅读页辅助工具 · v0.1.9" else themeLabel(state.mode),
                            color = AppPalette.muted, size = 12.sp)
                    }
                    if (page != "home") {
                        AppButton("返回", { page = "home" }, primary = false)
                    } else {
                        AppButton("更多", { menu = true }, primary = false)
                    }
                }
                Column(Modifier.weight(1f).fillMaxWidth()
                    .verticalScroll(pageScroll).padding(horizontal = 20.dp)
                    .padding(bottom = 28.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    if (state.notice.isNotEmpty()) {
                        AppNotice(state.notice, state.noticeTone)
                        AppButton("收起提示", activity::dismissNotice, primary = false)
                    }
                    when (page) {
                        "theme" -> ThemeSettings(state, activity::selectTheme)
                        "showcase" -> ComponentShowcase()
                        "diagnostics" -> DiagnosticsScreen(
                            report = report, verbose = verbose, feedback = diagnosticFeedback,
                            onVerbose = {
                                ExportDiagnostics.setVerbose(it)
                                verbose = ExportDiagnostics.verbose()
                                report = ExportDiagnostics.snapshot()
                                diagnosticFeedback = if (verbose) "详细日志已开启，本进程结束后关闭" else "详细日志已关闭"
                            },
                            onRefresh = {
                                report = ExportDiagnostics.snapshot()
                                diagnosticFeedback = "已刷新当前进程诊断"
                            },
                            onCopy = {
                                diagnosticFeedback = if (activity.copyDiagnostics(report)) "诊断已复制" else "未能复制诊断，请重试"
                            },
                        )
                        else -> HomeScreen(state, activity, openDiagnostics, { page = "theme" }, { page = "showcase" })
                    }
                }
            }
        }
        if (menu) {
            AppMenu("更多", { menu = false }) {
                AppButton("界面主题", { menu = false; page = "theme" }, Modifier.fillMaxWidth(), primary = false)
                AppButton("组件展示", { menu = false; page = "showcase" }, Modifier.fillMaxWidth(), primary = false)
                AppButton("模块导出诊断", openDiagnostics, Modifier.fillMaxWidth(), primary = false)
                AppButton("关闭", { menu = false }, Modifier.fillMaxWidth())
            }
        }
    }
}

private fun themeLabel(mode: String) = if (mode == "miuix") "Miuix" else "Material"

@Composable
private fun HomeScreen(
    state: LauncherUiState,
    activity: MainActivity,
    openDiagnostics: () -> Unit,
    openTheme: () -> Unit,
    openShowcase: () -> Unit,
) {
    AppCard(Modifier.fillMaxWidth()) {
        AppText("阅读辅助 · 本机整理", color = AppPalette.accent, size = 12.sp, bold = true)
        AppText("把章节，慢慢收好", size = 26.sp, bold = true)
        AppText("在番茄阅读页管理任务；正文与进度留在本机。", color = AppPalette.muted)
    }
    SectionLabel("模块与适配")
    AppCard(Modifier.fillMaxWidth()) {
        AppText("番茄免费小说", size = 18.sp, bold = true)
        AppText("适配版本 7.4.5.32 · 模块 API 102", color = AppPalette.muted, size = 13.sp)
        AppNotice("作用域仅选择番茄免费小说")
    }
    SectionLabel("TXT 保存")
    AppCard(Modifier.fillMaxWidth()) {
        AppText("TXT 导出目录", size = 18.sp, bold = true)
        SelectionContainer { AppText(state.location, color = AppPalette.accent) }
        AppText("选好后点“应用目录并打开番茄”，会返回番茄首页完成一次同步。以后导出无需打开此 App；章节缓存保持不变。",
            color = AppPalette.muted, size = 13.sp)
        val available = state.loaded && !state.settingsBusy
        AppButton("选择导出文件夹", activity::chooseExportFolder, Modifier.fillMaxWidth(), enabled = available, primary = false)
        AppButton("恢复默认下载目录", activity::resetExportFolder, Modifier.fillMaxWidth(), enabled = available, primary = false)
        if (state.settingsBusy || state.loading) AppProgress()
        if (!state.loaded && !state.loading) {
            AppButton("重新读取设置", activity::reloadSettings, Modifier.fillMaxWidth(), primary = false)
        }
        SelectionContainer { AppNotice(state.sync, state.syncTone) }
        AppButton(if (state.settingsBusy) "等待目录处理…" else "应用目录并打开番茄",
            activity::applyExportFolder, Modifier.fillMaxWidth(), enabled = available)
        AppButton("查看模块进程导出诊断", openDiagnostics, Modifier.fillMaxWidth(), primary = false)
    }
    SectionLabel("外观")
    AppCard(Modifier.fillMaxWidth()) {
        AppText("界面主题", size = 18.sp, bold = true)
        AppText("当前：${themeLabel(state.mode)}", color = AppPalette.muted)
        AppText("全部自有页面、菜单和弹窗跟随所选主题，选择自动保存。", color = AppPalette.muted, size = 13.sp)
        AppButton("选择主题", openTheme, Modifier.fillMaxWidth(), primary = false)
        AppButton("查看组件与状态", openShowcase, Modifier.fillMaxWidth(), primary = false)
    }
    SectionLabel("快速开始")
    AppCard(Modifier.fillMaxWidth()) {
        AppText("开始使用", size = 18.sp, bold = true)
        AppText("打开番茄免费小说，进入任意阅读页后展开面板。", color = AppPalette.muted)
        AppButton("打开番茄免费小说", activity::openTargetApp, Modifier.fillMaxWidth())
    }
    AppCard(Modifier.fillMaxWidth()) {
        AppText("队列与进度", size = 17.sp, bold = true)
        AppText("实际下载队列和章节进度只在番茄阅读页内显示。", color = AppPalette.muted)
        AppText("此页不读取宿主 App 私有数据。", color = AppPalette.muted, size = 12.sp)
    }
    SectionLabel("运行说明")
    AppCard(Modifier.fillMaxWidth()) {
        AppText("三步开始", size = 18.sp, bold = true)
        GuideItem("01", "在 LSPosed Manager 启用模块", "启用后由模块作用域控制注入。")
        GuideItem("02", "作用域只选番茄免费小说", "作用域保持为目标应用。")
        GuideItem("03", "手动重开阅读页并点“下载↓”", "面板与实际队列都在番茄阅读页内。")
    }
    AppCard(Modifier.fillMaxWidth()) {
        AppText("工作方式", size = 18.sp, bold = true)
        GuideItem("·", "阅读页可用", "进入阅读页后展开操作面板。")
        GuideItem("·", "返回同书自动继续", "离页时暂停，返回同书自动续传；手动暂停仍保持停止，重启番茄后需手动继续。")
        GuideItem("·", "本机私有保存", "队列与正文保存在宿主 App 私有目录。")
    }
    AppCard(Modifier.fillMaxWidth()) {
        AppText("使用说明", color = AppPalette.accent, bold = true)
        AppText("TXT 导出使用番茄已确认的目录；首次升级请在上方应用一次，未自选时可应用默认目录。正常导出由番茄直接完成，不依赖此 App 运行、不切换页面，卡片保留结果。队列卡片可单独删除，已导出 TXT 保留。真机兼容尚未验证；受限章节保持失败。仅适用于番茄免费小说 7.4.5.32。",
            color = AppPalette.muted, size = 13.sp)
    }
    AppText("0.1.9 · 独立设置与启动面板", color = AppPalette.muted, size = 12.sp,
        modifier = Modifier.padding(vertical = 8.dp))
}

@Composable
private fun SectionLabel(text: String) {
    AppText(text, color = AppPalette.muted, size = 13.sp, bold = true,
        modifier = Modifier.padding(start = 3.dp, top = 4.dp))
}

@Composable
private fun GuideItem(marker: String, title: String, detail: String) {
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.Top) {
        AppText(marker, color = AppPalette.accent, bold = true)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            AppText(title, bold = true)
            AppText(detail, color = AppPalette.muted, size = 13.sp)
        }
    }
}

@Composable
private fun ThemeSettings(state: LauncherUiState, onSelect: (String) -> Unit) {
    AppText("选择喜欢的界面", size = 25.sp, bold = true)
    AppText("主题选择属于显示偏好，保存后应用到全部自有页面、菜单、弹窗和状态反馈。", color = AppPalette.muted)
    if (state.themeBusy) {
        AppProgress()
        AppNotice("正在保存主题…")
    }
    ThemeChoice("Material", "Material 3 · 默认主题", "清晰的层级、圆角卡片与熟悉的交互。",
        state.mode == "material", state.loaded && !state.themeBusy) { onSelect("material") }
    ThemeChoice("Miuix", "Miuix", "柔和的卡片、连续圆角与轻盈的交互反馈。",
        state.mode == "miuix", state.loaded && !state.themeBusy) { onSelect("miuix") }
}

@Composable
private fun ThemeChoice(title: String, subtitle: String, detail: String, selected: Boolean, enabled: Boolean, onSelect: () -> Unit) {
    AppCard(Modifier.fillMaxWidth()) {
        AppText(title, size = 21.sp, bold = true)
        AppText(subtitle, color = AppPalette.accent, size = 13.sp)
        AppText(detail, color = AppPalette.muted)
        AppCheck(selected, { if (it) onSelect() }, if (selected) "已选择" else "使用此主题", Modifier.fillMaxWidth(), enabled)
    }
}

@Composable
private fun DiagnosticsScreen(
    report: String,
    verbose: Boolean,
    feedback: String,
    onVerbose: (Boolean) -> Unit,
    onRefresh: () -> Unit,
    onCopy: () -> Unit,
) {
    AppCard(Modifier.fillMaxWidth()) {
        AppText("当前模块进程", size = 19.sp, bold = true)
        AppText("这里只展示本进程临时事件；番茄阅读页进程的事件请在阅读面板查看。", color = AppPalette.muted, size = 13.sp)
        AppSwitch(verbose, onVerbose, "详细系统日志", Modifier.fillMaxWidth())
        AppText("默认关闭；事件最多保留 24 条，进程结束后清空。复制后请检查内容再分享。",
            color = AppPalette.muted, size = 12.sp)
        AppButton("刷新诊断", onRefresh, Modifier.fillMaxWidth(), primary = false)
        AppButton("复制诊断", onCopy, Modifier.fillMaxWidth())
        if (feedback.isNotEmpty()) AppNotice(feedback)
    }
    AppCard(Modifier.fillMaxWidth()) {
        SelectionContainer { AppText(report, size = 12.sp, color = AppPalette.muted) }
    }
}

/** Deliberate examples only: no queue, export or directory call is made by this page. */
@Composable
private fun ComponentShowcase() {
    var text by rememberSaveable { mutableStateOf("") }
    var checked by rememberSaveable { mutableStateOf(false) }
    var switched by rememberSaveable { mutableStateOf(true) }
    var overlay by rememberSaveable { mutableStateOf("") }
    var feedback by rememberSaveable { mutableStateOf("") }
    AppText("组件与状态", size = 25.sp, bold = true)
    AppText("以下均为展示用示例，便于查看当前主题的控件、长文本和各类状态。", color = AppPalette.muted)
    AppCard(Modifier.fillMaxWidth()) {
        AppText("常规交互", size = 18.sp, bold = true)
        AppText("较长标题会自然换行，较小屏幕和较大字号也可以滚动查看全部操作。", color = AppPalette.muted)
        AppButton("主要操作", { feedback = "示例操作已响应" }, Modifier.fillMaxWidth())
        AppButton("次要操作", { overlay = "menu" }, Modifier.fillMaxWidth(), primary = false)
        AppTextField(text, { text = it }, "输入示例", Modifier.fillMaxWidth())
        AppCheck(checked, { checked = it }, "复选框示例", Modifier.fillMaxWidth())
        AppSwitch(switched, { switched = it }, "开关示例", Modifier.fillMaxWidth())
        if (feedback.isNotEmpty()) AppNotice(feedback, "good")
    }
    AppCard(Modifier.fillMaxWidth()) {
        AppText("禁用", size = 18.sp, bold = true)
        AppButton("暂不可操作", {}, Modifier.fillMaxWidth(), enabled = false)
        AppTextField("已禁用的输入", {}, "禁用输入", Modifier.fillMaxWidth(), enabled = false)
        AppCheck(true, {}, "已禁用的复选框", Modifier.fillMaxWidth(), enabled = false)
        AppSwitch(false, {}, "已禁用的开关", Modifier.fillMaxWidth(), enabled = false)
    }
    AppCard(Modifier.fillMaxWidth()) {
        AppText("加载与进度", size = 18.sp, bold = true)
        AppText("不确定进度 · 示例", color = AppPalette.muted)
        AppProgress()
        AppText("确定进度 42% · 示例", color = AppPalette.muted)
        AppProgress(0.42f)
        AppButton("正在处理中…", {}, Modifier.fillMaxWidth(), enabled = false)
    }
    AppCard(Modifier.fillMaxWidth()) {
        AppText("反馈、错误与空状态", size = 18.sp, bold = true)
        AppNotice("操作完成 · 展示示例", "good")
        AppNotice("等待确认 · 展示示例", "warning")
        AppNotice("操作失败，请检查后重试 · 展示示例", "error")
        AppTextField("0", {}, "章节起点", Modifier.fillMaxWidth(),
            error = "请输入大于 0 的章节序号 · 示例", keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
        AppText("这里还没有内容", size = 17.sp, bold = true)
        AppText("导入内容后，会在此显示对应项目。", color = AppPalette.muted)
        AppButton("查看确认弹窗", { overlay = "dialog" }, Modifier.fillMaxWidth(), primary = false)
    }
    AppText("Material 3 1.4.0 / Miuix 0.9.4", size = 12.sp, color = AppPalette.muted)
    Spacer(Modifier.height(4.dp))
    if (overlay == "dialog") {
        AppDialog("确认示例", { overlay = "" }) {
            AppText("这是当前主题的弹窗。较长的说明会在内容区域滚动，按钮仍可访问。", color = AppPalette.muted)
            AppCheck(checked, { checked = it }, "可选项示例", Modifier.fillMaxWidth())
            AppButton("确认", { feedback = "示例已确认"; overlay = "" }, Modifier.fillMaxWidth())
            AppButton("取消", { overlay = "" }, Modifier.fillMaxWidth(), primary = false)
        }
    } else if (overlay == "menu") {
        AppMenu("菜单示例", { overlay = "" }) {
            AppButton("显示反馈", { feedback = "菜单示例已响应"; overlay = "" }, Modifier.fillMaxWidth(), primary = false)
            AppButton("打开确认弹窗", { overlay = "dialog" }, Modifier.fillMaxWidth(), primary = false)
            AppButton("关闭", { overlay = "" }, Modifier.fillMaxWidth())
        }
    }
}
