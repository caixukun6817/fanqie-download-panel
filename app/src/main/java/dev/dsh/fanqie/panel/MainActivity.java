package dev.dsh.fanqie.panel;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.widget.Button;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

/** Standalone launcher UI for the host-process downloader module. */
public final class MainActivity extends Activity {
    private static final int BG = UiKit.BACKGROUND;
    private static final int SURFACE = UiKit.SURFACE_CONTAINER;
    private static final int SURFACE_ALT = UiKit.SURFACE_HIGH;
    private static final int ORANGE = UiKit.ACCENT;
    private static final int TEXT = UiKit.TEXT;
    private static final int MUTED = UiKit.MUTED;
    private static final int SOFT = UiKit.SOFT;
    private static final int LINE = UiKit.OUTLINE;
    private static final int PICK_EXPORT_TREE = 0x6f50;
    private TextView exportLocation, syncState, resetDirectory;
    private Button chooseDirectory, applyDirectory;
    private boolean settingsBusy;
    private final java.util.concurrent.ExecutorService settingsIo = java.util.concurrent.Executors.newSingleThreadExecutor();

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        ExportDiagnostics.event("launcher_create","result=created");
        Window window = getWindow();
        window.setStatusBarColor(BG);
        window.setNavigationBarColor(BG);
        if (Build.VERSION.SDK_INT >= 29) {
            window.setNavigationBarContrastEnforced(false);
            window.setStatusBarContrastEnforced(false);
        }
        setContentView(buildScreen());
    }

    private View buildScreen() {
        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setBackgroundColor(BG);
        scroll.setClipToPadding(false);
        scroll.setVerticalScrollBarEnabled(false);
        if (Build.VERSION.SDK_INT >= 21) {
            scroll.setOnApplyWindowInsetsListener((view, insets) -> {
                view.setPadding(view.getPaddingLeft(), insets.getSystemWindowInsetTop(),
                        view.getPaddingRight(), insets.getSystemWindowInsetBottom());
                return insets;
            });
            scroll.requestApplyInsets();
        }

        LinearLayout page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setPadding(dp(22), dp(18), dp(22), dp(30));
        scroll.addView(page, new ScrollView.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        page.addView(buildHeader(), matchWrap());
        addSpace(page, 18);
        page.addView(buildHero(), matchWrap());
        addSpace(page, 17);

        addSection(page, "模块与适配");
        page.addView(buildScopeCard(), matchWrap());
        addSpace(page, 18);

        addSection(page, "TXT 保存");
        page.addView(buildExportCard(), matchWrap());
        addSpace(page, 18);

        addSection(page, "快速开始");
        page.addView(buildLaunchCard(), matchWrap());
        addSpace(page, 12);
        page.addView(buildProgressCard(), matchWrap());
        addSpace(page, 18);

        addSection(page, "运行说明");
        page.addView(buildActivationCard(), matchWrap());
        addSpace(page, 12);
        page.addView(buildBehaviorCard(), matchWrap());
        addSpace(page, 12);
        page.addView(buildNoticeCard(), matchWrap());
        addSpace(page, 18);
        TextView footer = label("0.1.8  ·  独立设置与启动面板", SOFT, 12, false);
        footer.setGravity(Gravity.CENTER);
        page.addView(footer, matchWrap());
        return scroll;
    }

    private View buildHero() {
        LinearLayout hero = card(Color.rgb(44, 35, 34), 22);
        hero.setBackground(round(UiKit.ACCENT_SOFT, 22, 0));
        hero.addView(label("阅读辅助 · 本机整理", ORANGE, 12, true), matchWrap());
        addSpace(hero, 9);
        TextView title = label("把章节，慢慢收好", TEXT, 25, true);
        title.setMaxLines(2);
        title.setEllipsize(android.text.TextUtils.TruncateAt.END);
        hero.addView(title, matchWrap());
        addSpace(hero, 7);
        hero.addView(label("在番茄阅读页管理任务；正文与进度留在本机。", MUTED, 13, false), matchWrap());
        return hero;
    }

    private void addSection(LinearLayout page, String title) {
        page.addView(UiKit.sectionTitle(this, title), matchWrap());
        addSpace(page, 7);
    }

    private View buildHeader() {
        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.CENTER_VERTICAL);

        ImageView mark = new ImageView(this);
        mark.setImageResource(R.drawable.ic_brand_mark);
        LinearLayout.LayoutParams markLp = new LinearLayout.LayoutParams(dp(42), dp(42));
        markLp.rightMargin = dp(11);
        row.addView(mark, markLp);

        LinearLayout titles = new LinearLayout(this);
        titles.setOrientation(LinearLayout.VERTICAL);
        titles.addView(label("番茄下载面板", TEXT, 14, true), matchWrap());
        titles.addView(label("阅读页辅助工具", MUTED, 11, false), matchWrap());
        row.addView(titles, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));

        TextView version = label("v0.1.8", ORANGE, 11, true);
        version.setPadding(dp(11), dp(7), dp(11), dp(7));
        version.setBackground(round(UiKit.ACCENT_SOFT, 100, 0));
        row.addView(version, wrapWrap());
        return row;
    }

    private View buildScopeCard() {
        LinearLayout card = card(SURFACE, 18);
        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.CENTER_VERTICAL);

        View dot = new View(this);
        dot.setBackground(round(ORANGE, 20, ORANGE));
        LinearLayout.LayoutParams dotLp = new LinearLayout.LayoutParams(dp(8), dp(8));
        dotLp.rightMargin = dp(9);
        row.addView(dot, dotLp);
        row.addView(label("作用域", MUTED, 12, false), wrapWrap());
        card.addView(row, matchWrap());
        addSpace(card, 10);

        LinearLayout appLine = new LinearLayout(this);
        appLine.setGravity(Gravity.CENTER_VERTICAL);
        TextView appName = label("番茄免费小说", TEXT, 17, true);
        appLine.addView(appName, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        TextView badge = label("仅目标应用", ORANGE, 11, true);
        badge.setPadding(dp(9), dp(5), dp(9), dp(5));
        badge.setBackground(round(Color.rgb(59, 38, 34), 100, Color.rgb(89, 53, 43)));
        appLine.addView(badge, wrapWrap());
        card.addView(appLine, matchWrap());
        addSpace(card, 7);
        card.addView(label("适配版本 7.4.5.32  ·  模块 API 102", MUTED, 12, false), matchWrap());
        return card;
    }

    private View buildExportCard() {
        LinearLayout card = card(SURFACE, 18);
        card.addView(label("TXT 导出目录", TEXT, 16, true), matchWrap());
        addSpace(card, 9);
        exportLocation = label(ExportSettings.description(this), ORANGE, 13, false);
        exportLocation.setTextIsSelectable(true);
        card.addView(exportLocation, matchWrap());
        addSpace(card, 8);
        card.addView(label("选好后点“应用目录并打开番茄”，会返回番茄首页完成一次同步。以后导出无需打开此App；章节缓存保持不变。", MUTED, 12, false), matchWrap());
        addSpace(card, 10);
        Button choose = new Button(this); chooseDirectory = choose;
        choose.setText("选择导出文件夹");
        UiKit.styleButton(choose,false);
        choose.setOnClickListener(v -> chooseExportFolder());
        card.addView(choose, new LinearLayout.LayoutParams(-1, dp(48)));
        TextView reset = label("恢复默认下载目录", MUTED, 12, false); resetDirectory = reset;
        reset.setPadding(dp(12),dp(8),dp(12),dp(8));reset.setMinHeight(dp(44));
        reset.setBackground(round(SURFACE_ALT,12,0));
        reset.setContentDescription("恢复系统默认下载目录设置");
        reset.setOnClickListener(v -> {
            setSettingsBusy(true);
            settingsIo.execute(() -> {
                try { ExportSettings.resetDraft(getApplicationContext()); settingsResult("默认目录已选，请应用到番茄"); }
                catch (Exception e) { settingsResult("目录设置未保存，请重试"); }
            });
        });
        card.addView(reset, matchWrap());
        syncState = label(ExportSettings.syncDescription(this), MUTED, 12, false);
        syncState.setTextIsSelectable(true);
        syncState.setPadding(dp(12),dp(10),dp(12),dp(10));
        syncState.setMinHeight(dp(44));
        card.addView(syncState, matchWrap());
        updateSyncAppearance();
        addSpace(card, 10);
        applyDirectory = new Button(this);
        applyDirectory.setText("应用目录并打开番茄");
        UiKit.styleButton(applyDirectory,true);
        applyDirectory.setOnClickListener(v -> {
            setSettingsBusy(true); syncState.setText("正在应用，请等待番茄确认；超时后可重新应用…");
            updateSyncAppearance();
            java.lang.ref.WeakReference<MainActivity> owner = new java.lang.ref.WeakReference<>(this);
            DirectorySync.apply(this, message -> {
                MainActivity current = owner.get();
                if (current != null) current.settingsResult(message);
            });
        });
        card.addView(applyDirectory, new LinearLayout.LayoutParams(-1, dp(48)));
        TextView diagnostics = label("查看模块进程导出诊断", MUTED, 12, false);
        diagnostics.setPadding(dp(12),dp(8),dp(12),dp(8)); diagnostics.setMinHeight(dp(44));
        diagnostics.setBackground(round(SURFACE_ALT,12,0));
        diagnostics.setContentDescription("查看或复制本机模块导出诊断");
        diagnostics.setOnClickListener(v -> showDiagnostics());
        card.addView(diagnostics, matchWrap());
        return card;
    }

    private void chooseExportFolder() {
        Intent picker = new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE);
        picker.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                | Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION | Intent.FLAG_GRANT_PREFIX_URI_PERMISSION);
        android.net.Uri previous = ExportSettings.tree(this);
        if (previous != null) picker.putExtra(android.provider.DocumentsContract.EXTRA_INITIAL_URI,
                android.provider.DocumentsContract.buildDocumentUriUsingTree(previous,
                        android.provider.DocumentsContract.getTreeDocumentId(previous)));
        try { startActivityForResult(picker, PICK_EXPORT_TREE); }
        catch (ActivityNotFoundException | SecurityException e) { toast("系统文件夹选择器不可用"); }
    }

    @Override protected void onActivityResult(int request, int result, Intent data) {
        super.onActivityResult(request, result, data);
        if (request != PICK_EXPORT_TREE || result != RESULT_OK || data == null) return;
        android.net.Uri uri = data.getData(); int flags = data.getFlags();
        setSettingsBusy(true);
        settingsIo.execute(() -> {
            try { ExportSettings.selectDraft(getApplicationContext(), uri, flags); settingsResult("目录已选，请应用到番茄"); }
            catch (Exception e) { settingsResult(e instanceof java.io.IOException ? e.getMessage() : "目录授权未保存，请重新选择"); }
        });
    }

    private void setSettingsBusy(boolean value) {
        settingsBusy = value;
        if (chooseDirectory != null) { chooseDirectory.setEnabled(!value); chooseDirectory.setAlpha(value?.62f:1f); }
        if (resetDirectory != null) { resetDirectory.setEnabled(!value); resetDirectory.setAlpha(value?.62f:1f); }
        if (applyDirectory != null) { applyDirectory.setEnabled(!value); applyDirectory.setAlpha(value?.62f:1f); }
        if(value&&syncState!=null){syncState.setText("正在保存目录设置…");updateSyncAppearance();}
    }
    private void settingsResult(String message) {
        runOnUiThread(() -> {
            if (isFinishing() || isDestroyed()) return;
            setSettingsBusy(false);
            if (exportLocation != null) exportLocation.setText(ExportSettings.description(this));
            if (syncState != null) syncState.setText(message + "\n" + ExportSettings.syncDescription(this));
            updateSyncAppearance();
            toast(message);
        });
    }
    private void updateSyncAppearance() {
        if(syncState==null)return;
        String value=syncState.getText()==null?"":syncState.getText().toString();
        syncState.setTextColor(UiKit.statusColor(value));
        UiKit.styleStatus(syncState,value);
    }
    private void showDiagnostics() {
        android.app.AlertDialog dialog=ExportDiagnostics.dialog(this);
        dialog.setOnShowListener(d->UiKit.styleDialog(dialog));
        dialog.show();
        UiKit.styleDialog(dialog);
    }
    @Override protected void onResume() {
        super.onResume();
        if (exportLocation != null) exportLocation.setText(ExportSettings.description(this));
        if (syncState != null && !settingsBusy) {
            syncState.setText(ExportSettings.syncDescription(this));
            updateSyncAppearance();
        }
    }
    @Override protected void onDestroy() { settingsIo.shutdown(); super.onDestroy(); }

    private View buildLaunchCard() {
        LinearLayout card = card(SURFACE, 18);
        card.addView(label("开始使用", TEXT, 16, true), matchWrap());
        addSpace(card, 6);
        card.addView(label("打开番茄免费小说，进入任意阅读页后展开面板。", MUTED, 13, false), matchWrap());
        addSpace(card, 15);

        Button open = new Button(this);
        UiKit.styleButton(open,true);
        open.setText("打开番茄免费小说   ›");
        open.setOnClickListener(v -> openTargetApp());
        card.addView(open, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(50)));
        return card;
    }

    private View buildProgressCard() {
        LinearLayout card = card(SURFACE, 18);
        card.addView(label("队列与进度", TEXT, 16, true), matchWrap());
        addSpace(card, 10);
        card.addView(label("实际下载队列和章节进度只在番茄阅读页内显示。", MUTED, 13, false), matchWrap());
        addSpace(card, 8);
        card.addView(label("此页不读取宿主 App 私有数据。", SOFT, 12, false), matchWrap());
        return card;
    }

    private View buildActivationCard() {
        LinearLayout card = card(SURFACE, 18);
        card.addView(label("三步开始", TEXT, 16, true), matchWrap());
        addSpace(card, 13);
        addBullet(card, "在 LSPosed Manager 启用模块", "启用后由模块作用域控制注入。", ORANGE);
        addBullet(card, "作用域只选番茄免费小说", "不要扩展到其他应用或系统进程。", Color.rgb(115, 190, 156));
        addBullet(card, "手动重开阅读页并点“下载↓”", "面板与实际队列都在番茄阅读页内。", Color.rgb(134, 166, 220));
        return card;
    }

    private View buildBehaviorCard() {
        LinearLayout card = card(SURFACE, 18);
        card.addView(label("工作方式", TEXT, 16, true), matchWrap());
        addSpace(card, 13);
        addBullet(card, "阅读页可用", "进入阅读页后展开操作面板。", ORANGE);
        addBullet(card, "返回同书自动继续", "离页时暂停，返回同书自动续传；手动暂停仍保持停止，重启番茄后需手动继续。", Color.rgb(115, 190, 156));
        addBullet(card, "本机私有保存", "队列与正文保存在宿主 App 私有目录。", Color.rgb(134, 166, 220));
        return card;
    }

    private void addBullet(LinearLayout parent, String title, String detail, int accent) {
        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.TOP);
        View dot = new View(this);
        dot.setBackground(round(accent, 20, accent));
        LinearLayout.LayoutParams dotLp = new LinearLayout.LayoutParams(dp(7), dp(7));
        dotLp.topMargin = dp(5);
        dotLp.rightMargin = dp(10);
        row.addView(dot, dotLp);

        LinearLayout text = new LinearLayout(this);
        text.setOrientation(LinearLayout.VERTICAL);
        text.addView(label(title, TEXT, 13, true), matchWrap());
        addSpace(text, 3);
        text.addView(label(detail, MUTED, 12, false), matchWrap());
        row.addView(text, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        LinearLayout.LayoutParams rowLp = matchWrap();
        rowLp.bottomMargin = dp(12);
        parent.addView(row, rowLp);
    }

    private View buildNoticeCard() {
        LinearLayout card = card(Color.rgb(39, 31, 29), 16);
        card.setBackground(round(Color.rgb(39, 31, 29), 16, Color.rgb(84, 54, 45)));
        card.addView(label("使用说明", ORANGE, 13, true), matchWrap());
        addSpace(card, 7);
        card.addView(label("TXT导出使用番茄已确认的目录；首次升级请在上方应用一次，未自选时可应用默认目录。正常导出由番茄直接完成，不依赖此App运行、不切换页面，卡片保留结果。队列卡片可单独删除，已导出TXT保留。真机兼容尚未验证；受限章节保持失败。仅适用于番茄免费小说7.4.5.32。", Color.rgb(209, 197, 190), 12, false), matchWrap());
        return card;
    }

    private void openTargetApp() {
        try {
            Intent launch = getPackageManager().getLaunchIntentForPackage("com.dragon.read");
            if (launch == null) {
                toast("未找到番茄免费小说，请先安装目标应用。 ");
                return;
            }
            launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(launch);
        } catch (ActivityNotFoundException | SecurityException e) {
            toast("无法打开番茄免费小说，请确认应用已安装。 ");
        }
    }

    private void toast(String text) {
        Toast.makeText(this, text, Toast.LENGTH_LONG).show();
    }

    private LinearLayout card(int color, int radiusDp) {
        LinearLayout box = UiKit.card(this);
        box.setBackground(UiKit.shape(this,color,radiusDp,color==SURFACE?0:UiKit.OUTLINE));
        return box;
    }

    private GradientDrawable round(int color, int radiusDp, int stroke) {
        return UiKit.shape(this,color,radiusDp,stroke);
    }

    private TextView label(String text, int color, int sizeSp, boolean bold) {
        return UiKit.text(this,text,sizeSp,color,bold);
    }

    private void addSpace(LinearLayout parent, int heightDp) {
        View spacer = new View(this);
        parent.addView(spacer, new LinearLayout.LayoutParams(1, dp(heightDp)));
    }

    private LinearLayout.LayoutParams matchWrap() {
        return new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
    }

    private LinearLayout.LayoutParams wrapWrap() {
        return new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
    }

    private int dp(int value) {
        return UiKit.dp(this,value);
    }
}
