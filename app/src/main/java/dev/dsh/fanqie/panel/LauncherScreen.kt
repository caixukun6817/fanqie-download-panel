package dev.dsh.fanqie.panel

import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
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
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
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
    var features: Map<String, Boolean> by mutableStateOf(emptyMap())
    var featureLoaded by mutableStateOf(false)
    var featureBusy by mutableStateOf(true)
    var notice by mutableStateOf("")
    var noticeTone by mutableStateOf("info")
}

/** Java bridge entry: keeps the existing launcher class and Android result handling. */
fun installLauncherUi(activity: MainActivity, state: LauncherUiState) {
    activity.setContent { LauncherScreen(activity, state) }
}

@Composable
private fun LauncherScreen(activity: MainActivity, state: LauncherUiState) {
    val hostSettingsEntry = activity.isHostSettingsEntry()
    var page by rememberSaveable {
        mutableStateOf(if (activity.shouldShowFeatures()) "features" else "home")
    }
    // Host settings always opens the options page, including after saved-state restoration.
    val currentPage = if (hostSettingsEntry) "features" else page
    val compactPage = currentPage == "home" || currentPage == "features" || currentPage == "theme"
    val navigateBack: () -> Unit = {
        if (hostSettingsEntry) activity.finish() else page = "home"
    }
    var menu by rememberSaveable { mutableStateOf(false) }
    var report by remember { mutableStateOf(ExportDiagnostics.snapshot()) }
    var verbose by remember { mutableStateOf(ExportDiagnostics.verbose()) }
    var diagnosticFeedback by remember { mutableStateOf("") }
    val homeScroll = rememberScrollState()
    val themeScroll = rememberScrollState()
    val featuresScroll = rememberScrollState()
    val showcaseScroll = rememberScrollState()
    val diagnosticsScroll = rememberScrollState()
    val pageScroll = when (currentPage) {
        "features" -> featuresScroll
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
    BackHandler(enabled = hostSettingsEntry || (currentPage != "home" && !menu), onBack = navigateBack)

    ThemeRoot(state.mode) {
        val background = AppPalette.background.toArgb()
        SideEffect { activity.updateSystemBars(background) }
        AppSurface(Modifier.fillMaxSize()) {
            Column(Modifier.fillMaxSize().safeDrawingPadding()) {
                Row(Modifier.fillMaxWidth().padding(
                    horizontal = if (compactPage) 12.dp else 20.dp,
                    vertical = if (compactPage) 6.dp else 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(if (compactPage) 8.dp else 12.dp)) {
                    if (currentPage == "home") {
                        Image(painterResource(R.drawable.ic_brand_mark), contentDescription = null,
                            modifier = Modifier.size(if (compactPage) 32.dp else 42.dp))
                    }
                    Column(Modifier.weight(1f)) {
                        AppText(if (hostSettingsEntry) "模块选项" else when (currentPage) {
                            "features" -> "功能设置"
                            "theme" -> "界面主题"
                            "showcase" -> "组件展示"
                            "diagnostics" -> "模块导出诊断"
                            else -> "番茄助手"
                        }, size = if (compactPage) 17.sp else 19.sp, bold = true)
                        AppText(when {
                            hostSettingsEntry -> "番茄助手 · v0.2.7"
                            currentPage == "home" -> "阅读页辅助工具 · v0.2.7"
                            else -> themeLabel(state.mode)
                        }, color = AppPalette.muted, size = if (compactPage) 11.sp else 12.sp)
                    }
                    if (currentPage != "home") {
                        AppButton("返回", navigateBack, primary = false, compact = compactPage)
                    } else {
                        AppButton("更多", { menu = true }, primary = false, compact = compactPage)
                    }
                }
                Column(Modifier.weight(1f).fillMaxWidth()
                    .verticalScroll(pageScroll).padding(horizontal = if (compactPage) 12.dp else 20.dp)
                    .padding(bottom = if (compactPage) 12.dp else 28.dp),
                    verticalArrangement = Arrangement.spacedBy(if (compactPage) 6.dp else 16.dp)) {
                    if (state.notice.isNotEmpty()) {
                        AppNotice(state.notice, state.noticeTone)
                        AppButton("收起提示", activity::dismissNotice, primary = false, compact = compactPage)
                    }
                    when (currentPage) {
                        "features" -> FeatureSettings(state, activity::setFeature, activity::reloadFeatures)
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
                        else -> HomeScreen(state, activity, openDiagnostics,
                            { page = "theme" }, { page = "showcase" }, { page = "features" })
                    }
                }
            }
        }
        if (menu && !hostSettingsEntry) {
            AppMenu("更多", { menu = false }) {
                AppButton("功能设置", { menu = false; page = "features" }, Modifier.fillMaxWidth(), primary = false)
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
    openFeatures: () -> Unit,
) {
    AppCard(Modifier.fillMaxWidth(), compact = true) {
        AppText("把章节，慢慢收好", size = 16.sp, bold = true)
        AppText("本机整理 · 正文与进度留在本机；长说明可点按展开。", color = AppPalette.muted, size = 11.sp)
    }
    SectionLabel("功能设置")
    AppCard(Modifier.fillMaxWidth(), compact = true) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                AppText("按需启用模块功能", size = 14.sp, bold = true)
                AppText("开关保存后同步到阅读页", color = AppPalette.muted, size = 11.sp)
            }
            AppButton("功能设置", openFeatures, compact = true)
        }
    }
    SectionLabel("模块与适配")
    AppCard(Modifier.fillMaxWidth(), compact = true) {
        AppText("番茄免费小说 · API 102", size = 14.sp, bold = true)
        AppText("适配版本 7.4.5.32 / 7.4.7.32", color = AppPalette.muted, size = 11.sp)
        AppText("作用域仅选择番茄免费小说", color = AppPalette.accent, size = 11.sp)
    }
    SectionLabel("TXT 保存")
    AppCard(Modifier.fillMaxWidth(), compact = true) {
        AppText("TXT 导出目录", size = 14.sp, bold = true)
        SelectionContainer { AppText(state.location, color = AppPalette.accent, size = 12.sp) }
        ExpandableDescription(
            "选好后点“应用并打开番茄”，会返回番茄首页完成一次同步。以后导出无需打开此 App；章节缓存保持不变。",
            "home_directory")
        val available = state.loaded && !state.settingsBusy
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            AppButton("选择文件夹", activity::chooseExportFolder, Modifier.weight(1f),
                enabled = available, primary = false, compact = true)
            AppButton("恢复默认", activity::resetExportFolder, Modifier.weight(1f),
                enabled = available, primary = false, compact = true)
        }
        if (state.settingsBusy || state.loading) AppProgress()
        if (!state.loaded && !state.loading) {
            AppButton("重新读取设置", activity::reloadSettings, Modifier.fillMaxWidth(),
                primary = false, compact = true)
        }
        SelectionContainer { AppNotice(state.sync, state.syncTone) }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            AppButton(if (state.settingsBusy) "等待目录处理…" else "应用并打开番茄",
                activity::applyExportFolder, Modifier.weight(1f), enabled = available, compact = true)
            AppButton("导出诊断", openDiagnostics, Modifier.weight(1f), primary = false, compact = true)
        }
    }
    SectionLabel("外观")
    AppCard(Modifier.fillMaxWidth(), compact = true) {
        AppText("界面主题 · ${themeLabel(state.mode)}", size = 14.sp, bold = true)
        AppText("自有页面、菜单和弹窗跟随所选主题，选择自动保存。", color = AppPalette.muted, size = 11.sp)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            AppButton("选择主题", openTheme, Modifier.weight(1f), primary = false, compact = true)
            AppButton("组件与状态", openShowcase, Modifier.weight(1f), primary = false, compact = true)
        }
    }
    SectionLabel("快速开始")
    AppCard(Modifier.fillMaxWidth(), compact = true) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                AppText("开始使用", size = 14.sp, bold = true)
                AppText("进入任意阅读页后展开面板", color = AppPalette.muted, size = 11.sp)
            }
            AppButton("打开番茄", activity::openTargetApp, compact = true)
        }
    }
    AppCard(Modifier.fillMaxWidth(), compact = true) {
        AppText("队列与进度", size = 14.sp, bold = true)
        AppText("实际任务与章节进度在番茄阅读页内查看；此页不读取宿主 App 私有数据。",
            color = AppPalette.muted, size = 11.sp)
    }
    SectionLabel("运行说明 · 点说明展开或收起")
    AppCard(Modifier.fillMaxWidth(), compact = true) {
        AppText("三步开始", size = 14.sp, bold = true)
        ExpandableDescription(
            "01 在 LSPosed Manager 启用模块，启用后由模块作用域控制注入。\n02 作用域只选番茄免费小说。\n03 手动重开阅读页并点“下载↓”，面板与实际队列都在番茄阅读页内。",
            "home_start")
    }
    AppCard(Modifier.fillMaxWidth(), compact = true) {
        AppText("工作方式", size = 14.sp, bold = true)
        ExpandableDescription(
            "阅读页可用：进入阅读页后展开操作面板。\n返回同书自动继续：离页时暂停，返回同书自动续传；手动暂停仍保持停止，重启番茄后需手动继续。\n本机私有保存：队列与正文保存在宿主 App 私有目录。",
            "home_behavior")
    }
    AppCard(Modifier.fillMaxWidth(), compact = true) {
        AppText("使用说明", color = AppPalette.accent, size = 14.sp, bold = true)
        ExpandableDescription(
            "TXT 导出使用番茄已确认的目录；首次升级请在上方应用一次，未自选时可应用默认目录。正常导出由番茄直接完成，不依赖此 App 运行、不切换页面，卡片保留结果。队列卡片可单独删除，已导出 TXT 保留。真机兼容尚未验证；受限章节保持失败。仅适用于番茄免费小说 7.4.5.32 / 7.4.7.32。",
            "home_usage")
    }
    AppText("0.2.7 · 独立设置与启动面板", color = AppPalette.muted, size = 11.sp,
        modifier = Modifier.padding(vertical = 4.dp))
}

@Composable
private fun SectionLabel(text: String) {
    AppText(text, color = AppPalette.muted, size = 11.sp, bold = true,
        modifier = Modifier.padding(start = 2.dp, top = 2.dp))
}

@Composable
private fun ExpandableDescription(text: String, stateKey: String) {
    var expanded by rememberSaveable(stateKey) { mutableStateOf(false) }
    AppText(text, color = AppPalette.muted, size = 11.sp,
        maxLines = if (expanded) Int.MAX_VALUE else 2,
        modifier = Modifier.fillMaxWidth().clickable(
            role = Role.Button,
            onClickLabel = if (expanded) "收起说明" else "展开说明",
        ) { expanded = !expanded }.padding(vertical = 2.dp))
}

@Composable
private fun FeatureSettings(
    state: LauncherUiState,
    onChange: (String, Boolean) -> Unit,
    onRetry: () -> Unit,
) {
    val features = remember { FeaturePreferences.all().toList() }
    AppText("选择需要的功能", size = 17.sp, bold = true)
    AppText("各功能独立保存，未设置默认关闭，已有选择升级保留；配置不代表实际生效。本地会员仅限客户端。配置暂不可读会有限重试；安装新版后请重启番茄，点说明可展开全文。",
        color = AppPalette.muted, size = 11.sp)
    if (state.featureBusy) {
        AppProgress()
        AppNotice(if (state.featureLoaded) "正在保存功能设置…" else "正在读取功能设置…")
    } else if (!state.featureLoaded) {
        AppNotice("功能设置读取失败，请重新读取后操作。", "error")
        AppButton("重新读取功能设置", onRetry, Modifier.fillMaxWidth(), primary = false, compact = true)
    }
    features.forEach { feature ->
        key(feature.key) {
            val enabled = state.features[feature.key] ?: feature.defaultEnabled
            val label = if (state.featureLoaded) {
                "${feature.title} · ${if (enabled) "配置已开启" else "已关闭"}"
            } else feature.title
            AppCard(Modifier.fillMaxWidth(), compact = true) {
                AppSwitch(enabled, { onChange(feature.key, it) }, label,
                    Modifier.fillMaxWidth(), enabled = state.featureLoaded && !state.featureBusy, compact = true)
                ExpandableDescription(feature.description, feature.key)
            }
        }
    }
    if (features.isEmpty()) {
        AppNotice("当前版本没有可管理的功能。")
    }
}

@Composable
private fun ThemeSettings(state: LauncherUiState, onSelect: (String) -> Unit) {
    AppText("选择喜欢的界面", size = 17.sp, bold = true)
    AppText("保存后应用到全部自有页面、菜单、弹窗和状态反馈。", color = AppPalette.muted, size = 11.sp)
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
    AppCard(Modifier.fillMaxWidth(), compact = true) {
        AppCheck(selected, { if (it) onSelect() },
            "$title · ${if (selected) "已选择" else "使用此主题"}", Modifier.fillMaxWidth(), enabled)
        AppText("$subtitle · $detail", color = AppPalette.muted, size = 11.sp)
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
