package dev.dsh.fanqie.panel

import android.app.Activity
import android.app.Dialog
import android.content.Context
import android.content.ContextWrapper
import android.content.res.AssetManager
import android.content.res.Resources
import android.graphics.Color
import android.graphics.Rect
import android.graphics.drawable.ColorDrawable
import android.os.Looper
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.Window
import android.view.WindowManager
import android.widget.FrameLayout
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.compose.ui.platform.createLifecycleAwareWindowRecomposer
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.lifecycle.setViewTreeViewModelStoreOwner
import androidx.savedstate.SavedStateRegistry
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner

/** Module-owned UI resources and owners. The host's ViewTree owners and recomposer stay untouched. */
object ComposeWindow {
    private fun requireMain() = check(Looper.myLooper() == Looper.getMainLooper())

    fun entry(activity: Activity, content: @Composable () -> Unit): Entry {
        requireMain()
        return Entry(activity, content)
    }

    fun dialog(activity: Activity, onDismiss: () -> Unit, content: @Composable () -> Unit): PanelDialog {
        requireMain()
        return PanelDialog(activity, onDismiss, content)
    }

    class Entry internal constructor(activity: Activity, content: @Composable () -> Unit) {
        private val owner = WindowOwner()
        val view = ComposeView(ModuleUiContext(activity))
        private var closed = false
        private val recomposer = view.createLifecycleAwareWindowRecomposer(lifecycle = owner.lifecycle)

        init {
            try {
                view.id = View.generateViewId()
                view.setViewTreeLifecycleOwner(owner)
                view.setViewTreeSavedStateRegistryOwner(owner)
                view.setViewTreeViewModelStoreOwner(owner)
                // Explicit parent prevents discovery/reuse of the host window's AndroidX objects.
                view.setParentCompositionContext(recomposer)
                view.setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnLifecycleDestroyed(owner))
                view.setContent(content)
            } catch (error: Throwable) {
                try { owner.moveTo(Lifecycle.State.DESTROYED) } finally {
                    recomposer.cancel()
                    view.disposeComposition()
                    owner.viewModelStore.clear()
                }
                throw error
            }
        }

        fun resume() {
            requireMain()
            if (!closed) owner.moveTo(Lifecycle.State.RESUMED)
        }

        fun pause() {
            requireMain()
            if (!closed) owner.moveTo(Lifecycle.State.CREATED)
        }

        fun close() {
            requireMain()
            if (closed) return
            closed = true
            try {
                owner.moveTo(Lifecycle.State.DESTROYED)
            } finally {
                try { view.disposeComposition() } finally {
                    recomposer.cancel()
                    (view.parent as? ViewGroup)?.removeView(view)
                    owner.viewModelStore.clear()
                }
            }
        }
    }

    class PanelDialog internal constructor(
        private val activity: Activity,
        private var onDismiss: (() -> Unit)?,
        content: @Composable () -> Unit,
    ) {
        private val entry = Entry(activity, content)
        private val windowDialog: Dialog
        private var closed = false
        val isShowing: Boolean get() = !closed && windowDialog.isShowing

        init {
            try {
                windowDialog = Dialog(entry.view.context, R.style.AppDialogTheme)
                windowDialog.setOwnerActivity(activity)
                windowDialog.requestWindowFeature(Window.FEATURE_NO_TITLE)
                val frame = BoundedFrame(entry.view.context, activity)
                frame.addView(entry.view, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
                windowDialog.setContentView(frame)
                windowDialog.setCancelable(true)
                windowDialog.setCanceledOnTouchOutside(true)
                windowDialog.setOnDismissListener { finish() }
                windowDialog.window?.apply {
                    setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
                    setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
                    addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
                    setDimAmount(0.42f)
                }
            } catch (error: Throwable) {
                entry.close()
                throw error
            }
        }

        fun show() {
            requireMain()
            if (closed || windowDialog.isShowing || activity.isFinishing || activity.isDestroyed) return
            try {
                entry.resume()
                windowDialog.show()
                val visible = Rect()
                activity.window.decorView.getWindowVisibleDisplayFrame(visible)
                val availableWidth = if (visible.width() > 0) visible.width() else activity.resources.displayMetrics.widthPixels
                val maxWidth = (560 * activity.resources.displayMetrics.density).toInt()
                windowDialog.window?.setLayout(minOf((availableWidth * 0.94f).toInt(), maxWidth), ViewGroup.LayoutParams.WRAP_CONTENT)
            } catch (error: Throwable) {
                dismiss()
                throw error
            }
        }

        fun dismiss() {
            requireMain()
            if (closed) return
            try { windowDialog.dismiss() } finally { finish() }
        }

        private fun finish() {
            if (closed) return
            closed = true
            val callback = onDismiss
            onDismiss = null
            try { entry.close() } finally { callback?.invoke() }
        }
    }

    private class WindowOwner : LifecycleOwner, SavedStateRegistryOwner, ViewModelStoreOwner {
        private val registry = LifecycleRegistry(this)
        private val saved = SavedStateRegistryController.create(this)
        override val lifecycle: Lifecycle get() = registry
        override val savedStateRegistry: SavedStateRegistry get() = saved.savedStateRegistry
        override val viewModelStore = ViewModelStore()

        init {
            saved.performAttach()
            saved.performRestore(null)
            registry.currentState = Lifecycle.State.CREATED
        }

        fun moveTo(state: Lifecycle.State) {
            if (registry.currentState != Lifecycle.State.DESTROYED) registry.currentState = state
        }
    }

    /** Resource/class lookup uses the module APK; services and attribution retain the host identity. */
    private class ModuleUiContext(activity: Activity) : ContextWrapper(activity) {
        // Do not freeze a full Activity configuration: the reader handles configuration changes in place.
        private val module = activity.createPackageContext(ExportProtocol.MODULE, 0)
        private val moduleTheme = module.resources.newTheme().apply { applyStyle(R.style.AppTheme, true) }
        private val inflater by lazy { LayoutInflater.from(baseContext).cloneInContext(this) }
        override fun getResources(): Resources = module.resources
        override fun getAssets(): AssetManager = module.assets
        override fun getClassLoader(): ClassLoader = ComposeWindow::class.java.classLoader!!
        override fun getTheme(): Resources.Theme = moduleTheme
        override fun setTheme(resid: Int) { moduleTheme.applyStyle(resid, true) }
        override fun getSystemService(name: String): Any? =
            if (name == Context.LAYOUT_INFLATER_SERVICE) inflater else super.getSystemService(name)
    }

    private class BoundedFrame(context: Context, private val activity: Activity) : FrameLayout(context) {
        private val visible = Rect()
        override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
            activity.window.decorView.getWindowVisibleDisplayFrame(visible)
            val available = if (visible.height() > 0) visible.height() else resources.displayMetrics.heightPixels
            var cap = maxOf(1, (available * 0.84f).toInt())
            if (MeasureSpec.getMode(heightMeasureSpec) != MeasureSpec.UNSPECIFIED) {
                cap = minOf(cap, MeasureSpec.getSize(heightMeasureSpec))
            }
            super.onMeasure(widthMeasureSpec, MeasureSpec.makeMeasureSpec(cap, MeasureSpec.AT_MOST))
        }
    }
}
