package dev.dsh.fanqie.panel

import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.compose.runtime.mutableStateOf
import java.lang.ref.WeakReference
import java.util.ArrayList
import java.util.WeakHashMap

/** Reader-page coordinator. It observes presentation state only; queue and export work remain in QueueEngine. */
class PanelPresenter {
    private val main = Handler(Looper.getMainLooper())
    private val views = WeakHashMap<Activity, ReaderUi>()
    private var active = WeakReference<Activity>(null)

    fun onResume(activity: Activity, runtime: String) {
        if (Looper.myLooper() != Looper.getMainLooper()) {
            main.post { onResume(activity, runtime) }
            return
        }
        if (activity.isFinishing || activity.isDestroyed || activity.javaClass.name != ReaderBridge.READER) return
        if (!HostCompatibility.supports(activity)) {
            ExportDiagnostics.event("host_version", "result=unsupported")
            return
        }
        active = WeakReference(activity)
        var ui = views[activity]
        if (ui == null) {
            ui = ReaderUi(activity, runtime)
            views[activity] = ui
            try {
                if (!ui.mount()) {
                    views.remove(activity)
                    return
                }
            } catch (error: Throwable) {
                ExportDiagnostics.event("compose_entry", "result=unavailable type=${error.javaClass.simpleName}")
                views.remove(activity)
                ui.detach()
                return
            }
        }
        ui.resume()
    }

    fun onPause(activity: Activity) {
        if (Looper.myLooper() != Looper.getMainLooper()) {
            main.post { onPause(activity) }
            return
        }
        views[activity]?.hide()
        if (active.get() === activity) {
            QueueEngine.get(activity).leave()
            active.clear()
        }
    }

    fun onDestroy(activity: Activity) {
        if (Looper.myLooper() != Looper.getMainLooper()) {
            main.post { onDestroy(activity) }
            return
        }
        onPause(activity)
        views.remove(activity)?.detach()
    }

    private inner class ReaderUi(activity: Activity, private val runtime: String) {
        private val owner = WeakReference(activity)
        private val themeMode = mutableStateOf(ThemePreferences.MATERIAL)
        private val uiState = mutableStateOf(PanelUiState())
        private var entry: ComposeWindow.Entry? = null
        private var dialog: ComposeWindow.PanelDialog? = null
        private var themeObserver: AutoCloseable? = null
        private var featureObserver: AutoCloseable? = null
        private var panelEnabled = false
        private val panelPositionTop = mutableStateOf(false)
        private var currentTitle = "正在读取书籍…"
        private var currentChapter = ""
        private var catalogText = "目录尚未就绪"
        private var operationText = ""
        private var pendingImport: Pair<ReaderBridge.Snapshot, List<ReaderBridge.ChapterRef>>? = null
        private val actions by lazy { createActions() }

        private val reconnect = object : Runnable {
            var attempts = 0
            override fun run() {
                val a = owner.get()
                if (a == null || !panelEnabled || active.get() !== a || a.isFinishing || a.isDestroyed) return
                try {
                    val session = ReaderBridge.session(a)
                    QueueEngine.get(a).attach(session.client, session.bookId)
                } catch (_: Exception) {
                    attempts++
                    if (attempts < 10) main.postDelayed(this, 500)
                }
            }
        }

        private val tick = object : Runnable {
            override fun run() {
                val a = owner.get()
                val panel = dialog
                if (a == null || a.isFinishing || a.isDestroyed || panel == null || !panel.isShowing) return
                refreshQueue()
                main.postDelayed(this, 1000)
            }
        }

        fun mount(): Boolean {
            val a = owner.get() ?: return false
            val content = a.findViewById<View>(android.R.id.content) as? FrameLayout ?: return false
            val newEntry = ComposeWindow.entry(a) {
                ThemeRoot(themeMode.value) {
                    PanelEntry(
                        onClick = { openPanel() },
                        onLongClick = { toggleEntryPosition() },
                        atTop = panelPositionTop.value
                    )
                }
            }
            try {
                newEntry.view.contentDescription = "番茄助手，点击导入小说并查看下载进度；长按切换入口位置"
                newEntry.view.visibility = View.GONE
                content.addView(newEntry.view, entryParams(a))
                entry = newEntry
                return true
            } catch (error: Throwable) {
                newEntry.close()
                throw error
            }
        }

        fun resume() {
            val a = owner.get() ?: return
            closeThemeObserver()
            themeObserver = try {
                ThemePreferences.observeHost(a, ThemePreferences.Callback { mode ->
                    if (owner.get() === a && active.get() === a && !a.isFinishing && !a.isDestroyed) {
                        themeMode.value = if (mode == ThemePreferences.MIUIX) ThemePreferences.MIUIX else ThemePreferences.MATERIAL
                    }
                })
            } catch (_: Throwable) {
                null
            }
            closeFeatureObserver()
            featureObserver = try {
                FeaturePreferences.observeHost(a, object : FeaturePreferences.Callback {
                    override fun onFeatures(values: Map<String, Boolean>) {
                        applyWhenActive(values[FeaturePreferences.DOWNLOAD_PANEL] == true)
                    }
                    override fun onUnavailable() {
                        applyWhenActive(false)
                    }
                    private fun applyWhenActive(enabled: Boolean) {
                        if (owner.get() === a && active.get() === a && !a.isFinishing && !a.isDestroyed) {
                            applyPanelEnabled(enabled)
                        }
                    }
                })
            } catch (_: Throwable) {
                ExportDiagnostics.event("feature_observer", "result=unavailable")
                null
            }
        }

        private fun applyPanelEnabled(enabled: Boolean) {
            val a = owner.get() ?: return
            val wasEnabled = panelEnabled
            panelEnabled = enabled
            main.removeCallbacks(reconnect)
            if (enabled) {
                entry?.view?.visibility = View.VISIBLE
                entry?.resume()
                reconnect.attempts = 0
                reconnect.run()
            } else {
                entry?.pause()
                entry?.view?.visibility = View.GONE
                closePanel()
                if (wasEnabled) QueueEngine.get(a).leave()
            }
        }

        fun hide() {
            main.removeCallbacks(reconnect)
            closeThemeObserver()
            closeFeatureObserver()
            panelEnabled = false
            entry?.pause()
            entry?.view?.visibility = View.GONE
            closePanel()
        }

        fun detach() {
            hide()
            entry?.let { old ->
                try { old.close() } catch (_: Throwable) { }
                (old.view.parent as? ViewGroup)?.removeView(old.view)
            }
            entry = null
            owner.clear()
        }

        private fun closeThemeObserver() {
            val old = themeObserver
            themeObserver = null
            try { old?.close() } catch (_: Exception) { }
        }

        private fun closeFeatureObserver() {
            val old = featureObserver
            featureObserver = null
            try { old?.close() } catch (_: Exception) { }
        }

        private fun entryParams(a: Activity): FrameLayout.LayoutParams {
            val width = dp(a, 72)
            val height = dp(a, 48)
            return if (panelPositionTop.value) {
                FrameLayout.LayoutParams(width, height, Gravity.END or Gravity.TOP).apply {
                    topMargin = dp(a, 120)
                    marginEnd = dp(a, 14)
                }
            } else {
                FrameLayout.LayoutParams(width, height, Gravity.END or Gravity.BOTTOM).apply {
                    bottomMargin = dp(a, 100)
                    marginEnd = dp(a, 14)
                }
            }
        }

        private fun toggleEntryPosition() {
            val a = owner.get() ?: return
            val current = entry?.view ?: return
            panelPositionTop.value = !panelPositionTop.value
            current.layoutParams = entryParams(a)
            current.contentDescription = if (panelPositionTop.value) "番茄助手入口，当前位于顶部；长按切换位置" else "番茄助手入口，当前位于底部；长按切换位置"
        }

        private fun openPanel() {
            val a = owner.get() ?: return
            if (!panelEnabled || active.get() !== a || a.isDestroyed || a.isFinishing) return
            if (dialog?.isShowing == true) return
            if (dialog != null) closePanel()
            pendingImport = null
            setOverlay(null)
            var created: ComposeWindow.PanelDialog? = null
            try {
                created = ComposeWindow.dialog(a, onDismiss = { onPanelDismissed() }) {
                    ThemeRoot(themeMode.value) {
                        PanelScreen(uiState.value, actions)
                    }
                }
                dialog = created
                created.show()
                if (!created.isShowing) {
                    created.dismiss()
                    if (dialog === created) dialog = null
                    onPanelDismissed()
                    return
                }
                refreshCurrent()
                refreshQueue()
                main.removeCallbacks(tick)
                main.postDelayed(tick, 1000)
            } catch (error: Throwable) {
                try { created?.dismiss() } catch (_: Throwable) { }
                if (dialog === created) dialog = null
                onPanelDismissed()
                showResult("面板暂时无法打开：${error.javaClass.simpleName}")
            }
        }

        private fun closePanel() {
            main.removeCallbacks(tick)
            val old = dialog
            dialog = null
            try { old?.dismiss() } catch (_: Throwable) { }
            onPanelDismissed()
        }

        private fun onPanelDismissed() {
            main.removeCallbacks(tick)
            dialog = null
            pendingImport = null
            setOverlay(null)
        }

        private fun createActions() = PanelActions(
            onClose = { closePanel() },
            onTools = { showTools() },
            onRefresh = { refreshCurrent() },
            onDirectory = { openDirectorySettings() },
            onHelp = { showHelp() },
            onDiagnostics = { showDiagnostics() },
            onImportCurrent = { importRange(0) },
            onChooseRange = { chooseRange() },
            onImportAll = { importRange(1) },
            onTaskDetails = { showTaskDetails(it) },
            onTaskActions = { showTaskActions(it) },
            onOverlayDismiss = { dismissOverlay() },
            onOverlayAction = { handleOverlayAction(it) },
            onRangeStart = { value -> updateOverlay { it.copy(rangeStart = value, rangeError = "") } },
            onRangeEnd = { value -> updateOverlay { it.copy(rangeEnd = value, rangeError = "") } },
            onSubmitRange = { submitRange() },
            onClearCache = { value -> updateOverlay { it.copy(clearCache = value) } },
            onCopyDiagnostics = { copyDiagnostics() },
            onToggleVerbose = { toggleVerbose() }
        )

        private fun showTools() {
            setOverlay(PanelOverlay(
                type = "tools",
                title = "面板工具",
                menuItems = listOf(
                    PanelMenuItem("刷新当前书籍 / 目录", "tool:refresh"),
                    PanelMenuItem("TXT 导出目录", "tool:directory"),
                    PanelMenuItem("功能设置", "tool:features"),
                    PanelMenuItem("使用说明与运行信息", "tool:help"),
                    PanelMenuItem("后台导出诊断", "tool:diagnostics")
                )
            ))
        }

        private fun showHelp() {
            val moduleVersion = try {
                owner.get()?.packageManager?.getPackageInfo(ExportProtocol.MODULE, 0)?.versionName ?: "未知"
            } catch (_: Exception) { "未知" }
            val text = buildString {
                append(runtime).append("\n\n模块").append(moduleVersion).append(" · API102专用")
                append("\n静态适配：番茄免费小说 ").append(HostCompatibility.SUPPORTED)
                append("\n\n导入数量只代表当前已加载目录，不保证整本书完整。沿宿主正常访问权限获取正文，任意章节失败即停止自动请求，不修改付费或授权判断。")
                append("\n\n离页暂停，返回同书自动续传；手动暂停、取消或错误保持停止。重启番茄后需手动继续。")
                append("\n\nTXT在后台导出，结果保留在任务卡片。目录在独立App设置并应用一次；导出由番茄直接完成，无需打开或保活独立App。任务与正文保存在番茄私有目录，清除番茄数据或卸载会丢失；请及时导出。")
                append("\n\n不读取LSPosed配置库。本构建未做真机验证。")
            }
            setOverlay(PanelOverlay("help", "使用说明与运行信息", text))
        }

        private fun showDiagnostics() {
            setOverlay(PanelOverlay(
                type = "diagnostics",
                title = "模块导出诊断",
                message = ExportDiagnostics.snapshot(),
                verbose = ExportDiagnostics.verbose()
            ))
        }

        private fun copyDiagnostics() {
            val a = owner.get() ?: return
            val report = (uiState.value.overlay?.message).orEmpty().ifEmpty { ExportDiagnostics.snapshot() }
            try {
                val clipboard = a.getSystemService(Activity.CLIPBOARD_SERVICE) as? ClipboardManager
                if (clipboard == null) {
                    updateOverlay { it.copy(feedback = "无法访问剪贴板，诊断未复制") }
                } else {
                    clipboard.setPrimaryClip(ClipData.newPlainText("导出诊断", report))
                    updateOverlay { it.copy(feedback = "诊断已复制") }
                }
            } catch (_: RuntimeException) {
                updateOverlay { it.copy(feedback = "无法访问剪贴板，诊断未复制") }
            }
        }

        private fun toggleVerbose() {
            val current = uiState.value.overlay ?: return
            val enabled = !current.verbose
            ExportDiagnostics.setVerbose(enabled)
            updateOverlay {
                it.copy(
                    verbose = enabled,
                    message = ExportDiagnostics.snapshot(),
                    feedback = if (enabled) "详细系统日志已开启，仅在当前进程记录" else "详细系统日志已关闭"
                )
            }
        }

        private fun openDirectorySettings() = openModuleSettings(false)

        private fun openModuleSettings(features: Boolean) {
            val a = owner.get() ?: return
            setOverlay(null)
            try {
                a.startActivity(Intent().setClassName(ExportProtocol.MODULE, ExportProtocol.MODULE + ".MainActivity")
                    .putExtra("show_features", features))
            } catch (_: Exception) {
                showResult("无法打开模块设置，请从模块独立入口进入")
            }
        }

        private fun refreshCurrent() {
            val a = owner.get() ?: return
            try {
                val snapshot = ReaderBridge.snapshot(a)
                QueueEngine.get(a).attach(snapshot.client, snapshot.bookId)
                currentTitle = snapshot.title
                currentChapter = snapshot.chapterTitle
                catalogText = "已加载目录 ${snapshot.chapters.size} 章 · 仅含当前已加载部分"
            } catch (error: Exception) {
                currentTitle = "书籍或目录尚未就绪"
                currentChapter = "请稍后通过右上角工具刷新"
                catalogText = "读取状态：${error.javaClass.simpleName}"
            }
            publish()
        }

        private fun importRange(mode: Int) {
            val a = owner.get() ?: return
            try {
                val snapshot = ReaderBridge.snapshot(a)
                val selected = ArrayList<ReaderBridge.ChapterRef>()
                snapshot.chapters.forEach { chapter ->
                    if (mode == 1 || chapter.id == snapshot.chapterId) selected.add(chapter)
                }
                if (selected.isEmpty()) {
                    showResult("当前章节尚不在目录中，请刷新")
                    return
                }
                if (mode == 1) {
                    pendingImport = snapshot to selected
                    setOverlay(PanelOverlay(
                        type = "catalog",
                        title = "导入已加载目录？",
                        message = "《${snapshot.title}》共${selected.size}章。将串行获取可正常访问的内容；不保证目录完整或所有章节可下载。"
                    ))
                } else {
                    enqueue(snapshot, selected)
                }
            } catch (_: Exception) {
                showResult("无法读取当前书籍，请等待加载后刷新")
            }
        }

        private fun chooseRange() {
            try {
                val snapshot = owner.get()?.let { ReaderBridge.snapshot(it) } ?: return
                if (snapshot.chapters.isEmpty()) {
                    showResult("目录尚未加载，请先刷新")
                    return
                }
                pendingImport = snapshot to snapshot.chapters
                setOverlay(PanelOverlay(
                    type = "range",
                    title = "选择目录范围",
                    message = snapshot.chapters.size.toString(),
                    rangeStart = "1",
                    rangeEnd = snapshot.chapters.size.toString()
                ))
            } catch (_: Exception) {
                showResult("目录尚未加载，请先刷新")
            }
        }

        private fun submitRange() {
            val overlay = uiState.value.overlay ?: return
            val snapshot = pendingImport?.first
            val chapters = pendingImport?.second
            if (snapshot == null || chapters == null) {
                setOverlay(null)
                showResult("目录状态已变化，请重新选择范围")
                return
            }
            try {
                val low = overlay.rangeStart.toInt()
                val high = overlay.rangeEnd.toInt()
                if (low < 1 || high < low || high > chapters.size) throw IllegalArgumentException()
                setOverlay(null)
                pendingImport = null
                enqueue(snapshot, ArrayList(chapters.subList(low - 1, high)))
            } catch (_: Exception) {
                updateOverlay { it.copy(rangeError = "请填写有效的起止章序号（1–${chapters.size}）") }
            }
        }

        private fun enqueue(snapshot: ReaderBridge.Snapshot, selected: List<ReaderBridge.ChapterRef>) {
            val a = owner.get() ?: return
            if (!panelEnabled || active.get() !== a) return
            val queue = QueueEngine.get(a)
            queue.attach(snapshot.client, snapshot.bookId)
            queue.importBook(snapshot, selected, QueueEngine.Callback { text -> result(text) })
        }

        private fun result(text: String) {
            main.post { showResult(text) }
        }

        private fun showResult(text: String) {
            if (owner.get()?.isDestroyed == true) return
            operationText = text
            refreshQueue()
        }

        private fun beginExport(queue: QueueEngine, task: QueueEngine.ViewState) {
            val a = owner.get() ?: return
            if (!panelEnabled || active.get() !== a) return
            val started = queue.export(task.key, a, QueueEngine.Callback { text ->
                main.post {
                    if (owner.get()?.isDestroyed == true) return@post
                    val latest = findJob(queue, task.key)
                    if (latest != null && latest.exportNote.isNotEmpty() && text == latest.exportNote) {
                        operationText = ""
                        refreshQueue()
                    } else {
                        showResult(text)
                    }
                }
            })
            if (started) {
                operationText = ""
                refreshQueue()
            }
        }

        private fun command(queue: QueueEngine, key: String, action: String) {
            if (!panelEnabled || active.get() !== owner.get()) return
            queue.command(key, action)
            refreshQueue()
        }

        private fun showTaskActions(key: String) {
            val a = owner.get() ?: return
            val queue = QueueEngine.get(a)
            val task = findJob(queue, key)
            if (task == null) {
                showResult("任务已不存在")
                return
            }
            if (task.exporting || task.state == "deleting") {
                showResult("任务正在处理，请稍候")
                return
            }
            val items = ArrayList<PanelMenuItem>()
            items.add(PanelMenuItem("任务详情", "details"))
            if (task.failed > 0) items.add(PanelMenuItem("失败明细（${task.failed}章）", "failures"))
            if (!running(task) && task.success > 0 && primaryAction(task) != "export") items.add(PanelMenuItem("导出已成功章节 TXT", "export"))
            if (!running(task) && task.failed > 0 && task.success + task.failed < task.total) items.add(PanelMenuItem("继续未下载章节", "resume"))
            if (task.state != "cancelled" && task.state != "done") items.add(PanelMenuItem("取消任务，保留进度", "cancel"))
            items.add(PanelMenuItem("删除任务…", "delete"))
            setOverlay(PanelOverlay("task-actions", "任务操作", key = key, menuItems = items))
        }

        private fun showTaskDetails(key: String) {
            val a = owner.get() ?: return
            val queue = QueueEngine.get(a)
            val task = findJob(queue, key)
            if (task == null) {
                showResult("任务已不存在")
                return
            }
            setOverlay(PanelOverlay(
                type = "details",
                title = task.title,
                message = "${stateName(task.state)}\n导入范围：${task.total}章\n成功：${task.success}章 · 失败：${task.failed}章\n\n${task.note}" +
                    "\n\n${task.timing}" +
                    (if (task.exportNote.isEmpty()) "" else "\n\n${task.exportNote}") +
                    "\n\n上述进度仅代表导入范围，不保证整本书完整。"
            ))
        }

        private fun handleOverlayAction(action: String) {
            val a = owner.get() ?: return
            val queue = QueueEngine.get(a)
            when {
                action.startsWith("tool:") -> {
                    setOverlay(null)
                    when (action.removePrefix("tool:")) {
                        "refresh" -> refreshCurrent()
                        "directory" -> openDirectorySettings()
                        "features" -> openModuleSettings(true)
                        "help" -> showHelp()
                        "diagnostics" -> showDiagnostics()
                    }
                }
                action == "confirm-catalog" -> {
                    val pending = pendingImport
                    setOverlay(null)
                    pendingImport = null
                    if (pending == null) showResult("目录状态已变化，请重新导入") else enqueue(pending.first, pending.second)
                }
                action.startsWith("confirm-delete:") -> {
                    val key = action.substringAfter(':')
                    val overlay = uiState.value.overlay
                    val latest = findJob(queue, key)
                    setOverlay(null)
                    if (latest == null) showResult("任务已不存在")
                    else if (latest.exporting || latest.state == "deleting") showResult("任务正在处理，请稍候")
                    else queue.delete(key, overlay?.clearCache == true, QueueEngine.Callback { text -> result(text) })
                    refreshQueue()
                }
                action.startsWith("primary:") -> runPrimary(queue, action.substringAfter(':'))
                else -> runTaskAction(queue, action)
            }
        }

        private fun runPrimary(queue: QueueEngine, key: String) {
            val latest = findJob(queue, key)
            if (latest == null) {
                showResult("任务已不存在")
                return
            }
            if (latest.exporting || latest.state == "deleting") return
            val expected = uiState.value.tasks.firstOrNull { it.key == key }?.primaryAction
            val actual = primaryAction(latest)
            if (expected != null && expected != actual) {
                showResult("任务状态已更新，请重新选择操作")
                return
            }
            if (actual == "export") beginExport(queue, latest) else command(queue, key, actual)
        }

        private fun runTaskAction(queue: QueueEngine, action: String) {
            val overlay = uiState.value.overlay
            val key = overlay?.key.orEmpty()
            val latest = findJob(queue, key)
            val selected = action
            setOverlay(null)
            if (latest == null) {
                showResult("任务已不存在")
                return
            }
            if (selected != "details" && (latest.exporting || latest.state == "deleting")) {
                showResult("任务正在处理，请稍候")
                return
            }
            when (selected) {
                "details" -> showTaskDetails(key)
                "failures" -> setOverlay(PanelOverlay("failures", "失败章节", queue.failures(key)))
                "export" -> beginExport(queue, latest)
                "delete" -> showDeleteConfirmation(latest)
                else -> command(queue, key, selected)
            }
        }

        private fun showDeleteConfirmation(task: QueueEngine.ViewState) {
            setOverlay(PanelOverlay(
                type = "delete",
                title = "删除任务？",
                key = task.key,
                message = "《${task.title}》\n\n删除后移除队列卡片；已导出的TXT保留。\n不勾选则保留章节缓存；勾选后尚未导出的正文缓存也会清除。",
                clearCache = false
            ))
        }

        private fun refreshQueue() {
            val a = owner.get() ?: return
            val queue = QueueEngine.get(a)
            val tasks = queue.views().map { state ->
                PanelTask(
                    key = state.key,
                    title = state.title,
                    state = state.state,
                    note = state.note,
                    success = state.success,
                    failed = state.failed,
                    total = state.total,
                    exporting = state.exporting,
                    exportState = state.exportState,
                    exportNote = state.exportNote,
                    primaryAction = primaryAction(state)
                )
            }
            uiState.value = uiState.value.copy(
                currentTitle = currentTitle,
                currentChapter = currentChapter,
                catalogText = catalogText,
                queueCount = tasks.size,
                globalMessage = queue.globalNote(),
                operationMessage = operationText,
                tasks = tasks
            )
        }

        private fun publish() {
            uiState.value = uiState.value.copy(
                currentTitle = currentTitle,
                currentChapter = currentChapter,
                catalogText = catalogText
            )
        }

        private fun dismissOverlay() {
            pendingImport = null
            setOverlay(null)
        }

        private fun setOverlay(overlay: PanelOverlay?) {
            uiState.value = uiState.value.copy(overlay = overlay)
        }

        private fun updateOverlay(update: (PanelOverlay) -> PanelOverlay) {
            val current = uiState.value.overlay ?: return
            setOverlay(update(current))
        }
    }

    private fun findJob(queue: QueueEngine, key: String): QueueEngine.ViewState? =
        queue.views().firstOrNull { it.key == key }

    private fun running(job: QueueEngine.ViewState): Boolean =
        job.state == "running" || job.state == "queued" || job.state == "waiting"

    private fun primaryAction(job: QueueEngine.ViewState): String = when {
        running(job) -> "pause"
        job.failed > 0 -> "retry"
        job.success < job.total -> "resume"
        job.success > 0 -> "export"
        else -> "resume"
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

    private fun dp(activity: Activity, value: Int): Int =
        (value * activity.resources.displayMetrics.density + 0.5f).toInt()
}
