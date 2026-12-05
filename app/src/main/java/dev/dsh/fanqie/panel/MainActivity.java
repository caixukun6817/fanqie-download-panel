package dev.dsh.fanqie.panel;

import android.content.ActivityNotFoundException;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.DocumentsContract;
import androidx.activity.ComponentActivity;
import java.io.IOException;
import java.lang.ref.WeakReference;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.RejectedExecutionException;

/** Standalone settings bridge. Compose renders state; explicit clicks retain the original I/O. */
public final class MainActivity extends ComponentActivity {
    private static final int PICK_EXPORT_TREE = 0x6f50;
    private final ExecutorService settingsIo = Executors.newSingleThreadExecutor();
    private LauncherUiState ui;
    private Uri draftTree;
    private boolean settingsBusy, themeBusy, featureBusy;
    private int refreshGeneration, featureGeneration;

    @Override protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        ExportDiagnostics.event("launcher_create", "result=created");
        ui = new LauncherUiState();
        updateSystemBars(0xff181416);
        LauncherScreenKt.installLauncherUi(this, ui);
    }

    @Override protected void onResume() {
        super.onResume();
        refreshSettings();
        refreshFeatures();
    }

    public boolean isHostSettingsEntry() {
        Intent intent = getIntent();
        return intent != null && intent.getBooleanExtra("from_host_settings", false);
    }

    public boolean shouldShowFeatures() {
        Intent intent = getIntent();
        return isHostSettingsEntry()
                || (intent != null && intent.getBooleanExtra("show_features", false));
    }

    /** Called by a UI side-effect only to match system bars to the selected dark palette. */
    public void updateSystemBars(int color) {
        getWindow().setStatusBarColor(color);
        getWindow().setNavigationBarColor(color);
        if (Build.VERSION.SDK_INT >= 29) {
            getWindow().setNavigationBarContrastEnforced(false);
            getWindow().setStatusBarContrastEnforced(false);
        }
    }

    private boolean alive() { return !isFinishing() && !isDestroyed(); }

    private void enqueueSettings(Runnable work) {
        if (settingsIo.isShutdown()) return;
        try { settingsIo.execute(work); }
        catch (RejectedExecutionException ignored) { /* Activity closed between the checks. */ }
    }

    private void refreshSettings() {
        if (ui == null || settingsBusy || !alive()) return;
        final int generation = ++refreshGeneration;
        ui.setLoading(true);
        final Context context = getApplicationContext();
        enqueueSettings(() -> {
            try {
                final String location = ExportSettings.description(context);
                final String sync = ExportSettings.syncDescription(context);
                final Uri tree = ExportSettings.tree(context);
                final String mode = ThemePreferences.get(context);
                runOnUiThread(() -> {
                    if (!alive() || generation != refreshGeneration || settingsBusy) return;
                    draftTree = tree;
                    ui.setLocation(location);
                    ui.setSync(sync);
                    ui.setSyncTone(sync.startsWith("上次已收到") ? "good" : "info");
                    if (!themeBusy) ui.setMode(mode);
                    ui.setLoaded(true);
                    ui.setLoading(false);
                });
            } catch (RuntimeException error) {
                runOnUiThread(() -> {
                    if (!alive() || generation != refreshGeneration) return;
                    ui.setLoading(false);
                    ui.setNotice("设置读取失败，请重试读取设置");
                    ui.setNoticeTone("error");
                });
            }
        });
    }

    public void reloadSettings() {
        if (settingsBusy || themeBusy || ui.getLoading()) return;
        ui.setNotice("");
        refreshSettings();
    }

    private void refreshFeatures() {
        if (ui == null || featureBusy || !alive()) return;
        final int generation = ++featureGeneration;
        featureBusy = true;
        ui.setFeatureLoaded(false);
        ui.setFeatureBusy(true);
        final Context context = getApplicationContext();
        enqueueSettings(() -> {
            try {
                final Map<String, Boolean> values = Collections.unmodifiableMap(
                        new LinkedHashMap<>(FeaturePreferences.snapshot(context)));
                runOnUiThread(() -> {
                    if (!alive() || generation != featureGeneration) return;
                    featureBusy = false;
                    ui.setFeatures(values);
                    ui.setFeatureLoaded(true);
                    ui.setFeatureBusy(false);
                });
            } catch (RuntimeException error) {
                runOnUiThread(() -> {
                    if (!alive() || generation != featureGeneration) return;
                    featureBusy = false;
                    ui.setFeatureBusy(false);
                    showNotice("功能设置读取失败，请重新读取后操作", "error");
                });
            }
        });
    }

    public void reloadFeatures() {
        if (featureBusy || !alive()) return;
        ui.setNotice("");
        refreshFeatures();
    }

    public void setFeature(String key, boolean enabled) {
        if (featureBusy || !ui.getFeatureLoaded() || !alive()) return;
        FeaturePreferences.Feature selected = null;
        for (FeaturePreferences.Feature feature : FeaturePreferences.all()) {
            if (feature.key.equals(key)) { selected = feature; break; }
        }
        if (selected == null) return;
        Boolean previous = ui.getFeatures().get(key);
        if ((previous != null ? previous : selected.defaultEnabled) == enabled) return;
        final String title = selected.title;
        final int generation = ++featureGeneration;
        featureBusy = true;
        ui.setFeatureBusy(true);
        enqueueSettings(() -> {
            boolean success;
            try { success = FeaturePreferences.set(getApplicationContext(), key, enabled); }
            catch (RuntimeException error) { success = false; }
            final boolean saved = success;
            runOnUiThread(() -> {
                if (!alive() || generation != featureGeneration) return;
                featureBusy = false;
                ui.setFeatureBusy(false);
                if (saved) {
                    Map<String, Boolean> values = new LinkedHashMap<>(ui.getFeatures());
                    values.put(key, enabled);
                    ui.setFeatures(Collections.unmodifiableMap(values));
                    showNotice(title + (enabled ? "已开启，设置已保存" : "已关闭，设置已保存"), "good");
                } else {
                    showNotice(title + "未保存，请重试；开关保持原状态", "error");
                }
            });
        });
    }

    public void chooseExportFolder() {
        if (settingsBusy || !ui.getLoaded()) return;
        Intent picker = new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE);
        picker.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                | Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION | Intent.FLAG_GRANT_PREFIX_URI_PERMISSION);
        try {
            Uri previous = draftTree;
            if (previous != null) picker.putExtra(DocumentsContract.EXTRA_INITIAL_URI,
                    DocumentsContract.buildDocumentUriUsingTree(previous,
                            DocumentsContract.getTreeDocumentId(previous)));
            startActivityForResult(picker, PICK_EXPORT_TREE);
        } catch (ActivityNotFoundException | SecurityException | IllegalArgumentException error) {
            showNotice("系统文件夹选择器不可用", "error");
        }
    }

    @Override protected void onActivityResult(int request, int result, Intent data) {
        super.onActivityResult(request, result, data);
        if (request != PICK_EXPORT_TREE) return;
        if (result != RESULT_OK || data == null) {
            // A cancelled system picker never replaces the saved draft or active authorization.
            showNotice("已取消选择，原目录保持", "info");
            return;
        }
        if (settingsBusy) return;
        final Uri uri = data.getData();
        final int flags = data.getFlags();
        setSettingsBusy(true, "正在保存目录设置…");
        enqueueSettings(() -> {
            try {
                ExportSettings.selectDraft(getApplicationContext(), uri, flags);
                settingsResult("目录已选，请应用到番茄", "info");
            } catch (Exception error) {
                settingsResult(error instanceof IOException && error.getMessage() != null
                        ? error.getMessage() : "目录授权未保存，请重新选择", "error");
            }
        });
    }

    public void resetExportFolder() {
        if (settingsBusy || !ui.getLoaded()) return;
        setSettingsBusy(true, "正在恢复默认目录…");
        enqueueSettings(() -> {
            try {
                ExportSettings.resetDraft(getApplicationContext());
                settingsResult("默认目录已选，请应用到番茄", "info");
            } catch (Exception error) {
                settingsResult("目录设置未保存，请重试", "error");
            }
        });
    }

    public void applyExportFolder() {
        if (settingsBusy || !ui.getLoaded()) return;
        setSettingsBusy(true, "正在应用，请等待番茄确认；超时后可重新应用…");
        WeakReference<MainActivity> owner = new WeakReference<>(this);
        DirectorySync.apply(this, message -> {
            MainActivity current = owner.get();
            if (current != null && current.alive()) current.settingsResult(message,
                    message.startsWith("番茄已确认") ? "good" : "warning");
        });
    }

    private void setSettingsBusy(boolean busy, String message) {
        settingsBusy = busy;
        ++refreshGeneration;
        ui.setLoading(false);
        ui.setSettingsBusy(busy);
        if (busy) {
            ui.setSync(message);
            ui.setSyncTone("info");
        }
    }

    private void settingsResult(String message, String tone) {
        final Context context = getApplicationContext();
        enqueueSettings(() -> {
            String location;
            String sync;
            Uri tree;
            try {
                location = ExportSettings.description(context);
                sync = ExportSettings.syncDescription(context);
                tree = ExportSettings.tree(context);
            } catch (RuntimeException error) {
                runOnUiThread(() -> {
                    if (!alive()) return;
                    setSettingsBusy(false, "");
                    ui.setSync(message + "\n目录状态读取失败，请返回此页重试");
                    ui.setSyncTone("warning");
                });
                return;
            }
            final String savedLocation = location, savedSync = sync;
            final Uri savedTree = tree;
            runOnUiThread(() -> {
                if (!alive()) return;
                setSettingsBusy(false, "");
                draftTree = savedTree;
                ui.setLocation(savedLocation);
                ui.setSync(message + "\n" + savedSync);
                ui.setSyncTone(tone);
                ui.setLoaded(true);
            });
        });
    }

    public void selectTheme(String mode) {
        if (themeBusy || !("material".equals(mode) || "miuix".equals(mode)) || mode.equals(ui.getMode())) return;
        ++refreshGeneration;
        ui.setLoading(false);
        themeBusy = true;
        ui.setThemeBusy(true);
        enqueueSettings(() -> {
            boolean success;
            try { success = ThemePreferences.set(getApplicationContext(), mode); }
            catch (RuntimeException error) { success = false; }
            final boolean saved = success;
            runOnUiThread(() -> {
                if (!alive()) return;
                themeBusy = false;
                ui.setThemeBusy(false);
                if (saved) {
                    ui.setMode(mode);
                    showNotice(("miuix".equals(mode) ? "Miuix" : "Material") + " 主题已保存", "good");
                } else {
                    showNotice("主题未保存，请重试；当前界面保持原主题", "error");
                }
            });
        });
    }

    public void openTargetApp() {
        try {
            Intent launch = getPackageManager().getLaunchIntentForPackage(ReaderBridge.TARGET);
            if (launch == null) {
                showNotice("未找到番茄免费小说，请先安装目标应用", "error");
                return;
            }
            launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(launch);
        } catch (ActivityNotFoundException | SecurityException error) {
            showNotice("无法打开番茄免费小说，请确认应用已安装", "error");
        }
    }

    public boolean copyDiagnostics(String report) {
        try {
            ClipboardManager clipboard = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
            if (clipboard == null) return false;
            clipboard.setPrimaryClip(ClipData.newPlainText("导出诊断", report));
            return true;
        } catch (RuntimeException error) {
            return false;
        }
    }

    public void dismissNotice() { ui.setNotice(""); }

    private void showNotice(String text, String tone) {
        if (!alive()) return;
        ui.setNotice(text);
        ui.setNoticeTone(tone);
    }

    @Override protected void onDestroy() {
        ++refreshGeneration;
        ++featureGeneration;
        settingsIo.shutdown();
        super.onDestroy();
    }
}
