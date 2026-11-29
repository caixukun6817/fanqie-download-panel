package dev.dsh.fanqie.panel;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.pm.PackageInfo;
import android.graphics.Color;
import android.graphics.Rect;
import android.graphics.Typeface;
import android.graphics.drawable.ClipDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.LayerDrawable;
import android.graphics.drawable.StateListDrawable;
import android.os.Handler;
import android.os.Looper;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.widget.*;
import java.lang.ref.WeakReference;
import java.util.*;

/** Activity-local presentation only. Queue, storage and export services remain independent. */
public final class PanelController {
    private static final int BG=0xff111820, BOOK=0xff17212c, CARD=0xff1d2834, LINE=0xff303d4b;
    private static final int INK=0xfff3f5f7, MUTED=0xffa9b8c8, SOFT=0xff90a1b4, ACCENT=0xffff795a;
    private static final int GOOD=0xff89d9b6, WARN=0xffffce88, BAD=0xffffa19a;
    private final Handler main=new Handler(Looper.getMainLooper());
    private final Map<Activity,Ui> views=new WeakHashMap<>();
    private WeakReference<Activity> active=new WeakReference<>(null);

    public void onResume(Activity a,String runtime) {
        if(Looper.myLooper()!=Looper.getMainLooper()){main.post(()->onResume(a,runtime));return;}
        if(a.isFinishing()||a.isDestroyed()||!ReaderBridge.READER.equals(a.getClass().getName()))return;
        try {
            PackageInfo p=a.getPackageManager().getPackageInfo(ReaderBridge.TARGET,0);
            if(p.getLongVersionCode()!=74532L || !"7.4.5.32".equals(p.versionName))return;
        }catch(Exception e){return;}
        active=new WeakReference<>(a);
        Ui ui=views.get(a);
        if(ui==null){ui=new Ui(a,runtime);views.put(a,ui);ui.mount();}
        if(ui.bubble==null){views.remove(a);return;}
        ui.bubble.setVisibility(View.VISIBLE);
        ui.resumeReader();
    }
    public void onPause(Activity a) {
        if(Looper.myLooper()!=Looper.getMainLooper()){main.post(()->onPause(a));return;}
        Ui ui=views.get(a);if(ui!=null)ui.hide();
        if(active.get()==a){QueueEngine.get(a).leave();active.clear();}
    }
    public void onDestroy(Activity a) {
        if(Looper.myLooper()!=Looper.getMainLooper()){main.post(()->onDestroy(a));return;}
        onPause(a);Ui ui=views.remove(a);if(ui!=null)ui.detach();
    }
    private final class Ui {
        private final WeakReference<Activity> activity;
        private final String runtime;
        private TextView bubble,currentTitle,currentChapter,catalog,summary,notice;
        private LinearLayout cards;
        private ScrollView scroll;
        private AlertDialog dialog,auxiliary;
        private String lastRender="",operationText="";
        private int reconnectAttempts;
        private long renderRevision;
        private final Runnable reconnect=new Runnable(){@Override public void run(){
            Activity a=activity.get();
            if(a==null||active.get()!=a||a.isFinishing()||a.isDestroyed())return;
            try{
                ReaderBridge.Session session=ReaderBridge.session(a);
                QueueEngine.get(a).attach(session.client,session.bookId);
            }catch(Exception e){if(++reconnectAttempts<10)main.postDelayed(this,500);}
        }};
        private final Runnable tick=new Runnable(){@Override public void run(){
            Activity a=activity.get();if(a==null||a.isFinishing()||a.isDestroyed()||dialog==null||!dialog.isShowing())return;
            try{render();}catch(Exception ignored){}main.postDelayed(this,1000);
        }};
        Ui(Activity a,String info){activity=new WeakReference<>(a);runtime=info;}
        void mount(){
            Activity a=activity.get();if(a==null)return;
            View content=a.findViewById(android.R.id.content);if(!(content instanceof FrameLayout))return;
            // Keep the existing reader entry and its long-press position switch.
            bubble=label(a,"下载 ↓",14,Color.WHITE);bubble.setGravity(Gravity.CENTER);bubble.setTypeface(Typeface.DEFAULT,Typeface.BOLD);
            bubble.setBackground(shape(a,ACCENT,22,0));bubble.setElevation(dp(a,8));bubble.setContentDescription("番茄下载面板，点击导入小说并查看下载进度");
            FrameLayout.LayoutParams lp=new FrameLayout.LayoutParams(dp(a,72),dp(a,44),Gravity.END|Gravity.BOTTOM);
            lp.setMargins(0,0,dp(a,14),dp(a,100));((FrameLayout)content).addView(bubble,lp);
            bubble.setOnClickListener(v->open());
            bubble.setOnLongClickListener(v->{lp.gravity=(lp.gravity&Gravity.BOTTOM)==Gravity.BOTTOM?Gravity.END|Gravity.TOP:Gravity.END|Gravity.BOTTOM;lp.topMargin=dp(a,120);bubble.setLayoutParams(lp);toast(a,"已切换入口位置");return true;});
        }
        void resumeReader(){main.removeCallbacks(reconnect);reconnectAttempts=0;reconnect.run();}
        void hide(){
            main.removeCallbacks(reconnect);main.removeCallbacks(tick);renderRevision++;
            if(bubble!=null)bubble.setVisibility(View.GONE);
            closeAuxiliary();
            AlertDialog old=dialog;dialog=null;
            if(old!=null){old.setOnDismissListener(null);old.dismiss();}
            clearPanelViews();
        }
        void clearPanelViews(){currentTitle=null;currentChapter=null;catalog=null;summary=null;notice=null;cards=null;scroll=null;lastRender="";}
        void closeAuxiliary(){AlertDialog old=auxiliary;auxiliary=null;if(old!=null)old.dismiss();}
        void detach(){hide();if(bubble!=null&&bubble.getParent() instanceof ViewGroup)((ViewGroup)bubble.getParent()).removeView(bubble);bubble=null;activity.clear();}
        void open(){
            Activity a=activity.get();if(a==null||active.get()!=a||a.isDestroyed()||a.isFinishing())return;
            if(dialog!=null&&dialog.isShowing())return;
            LinearLayout root=column(a);root.setBackground(shape(a,BG,24,LINE));
            LinearLayout heading=row(a);heading.setPadding(dp(a,18),dp(a,10),dp(a,8),dp(a,10));
            LinearLayout titles=column(a);
            TextView title=label(a,"番茄下载面板",18,INK);title.setTypeface(Typeface.DEFAULT,Typeface.BOLD);title.setMaxLines(2);title.setEllipsize(TextUtils.TruncateAt.END);titles.addView(title);
            TextView subtitle=label(a,"阅读页工具 · 本机保存",11,SOFT);subtitle.setPadding(0,dp(a,4),0,0);titles.addView(subtitle);
            heading.addView(titles,new LinearLayout.LayoutParams(0,-2,1));
            TextView tools=iconAction(a,"⋯","面板工具：刷新、导出目录、使用说明",this::showTools);
            heading.addView(tools,new LinearLayout.LayoutParams(dp(a,44),-2));
            TextView close=iconAction(a,"×","收起下载面板",()->{if(dialog!=null)dialog.dismiss();});
            heading.addView(close,new LinearLayout.LayoutParams(dp(a,44),-2));root.addView(heading);
            View divider=new View(a);divider.setBackgroundColor(LINE);root.addView(divider,new LinearLayout.LayoutParams(-1,dp(a,1)));

            // A single wrap-content viewport: no fixed empty queue area, and all content can scroll.
            scroll=new ContentScroll(a,heading);scroll.setFillViewport(false);scroll.setClipToPadding(false);
            LinearLayout body=column(a);body.setPadding(dp(a,16),dp(a,14),dp(a,16),dp(a,16));scroll.addView(body);
            root.addView(scroll,new LinearLayout.LayoutParams(-1,-2));
            LinearLayout book=column(a);book.setPadding(dp(a,14),dp(a,12),dp(a,14),dp(a,12));book.setBackground(shape(a,BOOK,16,0));body.addView(book);
            book.addView(label(a,"当前阅读",11,SOFT));
            currentTitle=label(a,"正在读取书籍…",15,INK);currentTitle.setTypeface(Typeface.DEFAULT,Typeface.BOLD);currentTitle.setMaxLines(2);currentTitle.setEllipsize(TextUtils.TruncateAt.END);addBelow(a,book,currentTitle,5);
            currentChapter=label(a,"",12,MUTED);currentChapter.setMaxLines(2);currentChapter.setEllipsize(TextUtils.TruncateAt.END);addBelow(a,book,currentChapter,5);
            catalog=label(a,"目录尚未就绪",11,SOFT);addBelow(a,book,catalog,7);
            LinearLayout imports=row(a);imports.setBaselineAligned(false);
            addWeighted(a,imports,button(a,"当前章",false,()->importRange(0)),true);
            addWeighted(a,imports,button(a,"选范围",false,this::chooseRange),true);
            addWeighted(a,imports,button(a,"已加载目录",false,()->importRange(1)),false);addBelow(a,body,imports,10);

            LinearLayout queueHeading=row(a);
            TextView queueTitle=label(a,"下载队列",14,INK);queueTitle.setTypeface(Typeface.DEFAULT,Typeface.BOLD);queueHeading.addView(queueTitle,new LinearLayout.LayoutParams(0,-2,1));
            summary=label(a,"0 本",11,SOFT);queueHeading.addView(summary);addBelow(a,body,queueHeading,18);
            notice=label(a,"",12,WARN);notice.setPadding(dp(a,10),dp(a,9),dp(a,10),dp(a,9));notice.setBackground(shape(a,0xff30291f,10,0));notice.setVisibility(View.GONE);addBelow(a,body,notice,8);
            cards=column(a);addBelow(a,body,cards,10);
            TextView hint=label(a,"进度仅代表导入范围，不保证整本目录完整。",11,SOFT);addBelow(a,body,hint,2);
            AlertDialog opened=builder(a).setView(root).create();dialog=opened;
            opened.setOnDismissListener(d->{
                if(dialog==opened){main.removeCallbacks(tick);renderRevision++;dialog=null;closeAuxiliary();clearPanelViews();}
            });opened.show();
            Window w=opened.getWindow();if(w!=null){w.setBackgroundDrawableResource(android.R.color.transparent);w.setLayout((int)(a.getResources().getDisplayMetrics().widthPixels*.94),-2);}
            refreshCurrent();render();main.postDelayed(tick,1000);
        }
        void showTools(){
            Activity a=activity.get();if(a==null)return;
            showDialog(builder(a).setTitle("面板工具").setItems(new String[]{"刷新当前书籍 / 目录","TXT 导出目录","使用说明与运行信息","后台导出诊断"},(d,which)->{
                if(which==0)refreshCurrent();
                else if(which==1){try{a.startActivity(new android.content.Intent().setClassName(ExportProtocol.MODULE,ExportProtocol.MODULE+".MainActivity"));}catch(Exception e){showResult("无法打开模块设置，请从模块独立入口修改目录");}}
                else if(which==3)showDialog(ExportDiagnostics.dialog(a));
                else showText("使用说明与运行信息",runtime+"\n\n模块0.1.7 · API102专用\n静态适配：番茄免费小说7.4.5.32\n\n导入数量只代表当前已加载目录，不保证整本书完整。沿宿主正常访问权限获取正文，任意章节失败即停止自动请求，不修改付费或授权判断。\n\n离页暂停，返回同书自动续传；手动暂停、取消或错误保持停止。重启番茄后需手动继续。\n\nTXT在后台导出，结果保留在任务卡片。目录在独立App设置并应用一次；导出由番茄直接完成，无需打开或保活独立App。任务与正文保存在番茄私有目录，清除番茄数据或卸载会丢失；请及时导出。\n\n不读取LSPosed配置库。本构建未做真机验证。");
            }).setNegativeButton("关闭",null).create());
        }
        void showDialog(AlertDialog next){
            Activity a=activity.get();if(a==null||a.isFinishing()||a.isDestroyed()||active.get()!=a)return;
            closeAuxiliary();auxiliary=next;
            next.setOnDismissListener(d->{if(auxiliary==next)auxiliary=null;});next.show();
            for(int id:new int[]{-1,-2,-3}){Button b=next.getButton(id);if(b!=null)b.setTextColor(ACCENT);}
        }
        void showText(String title,String message){Activity a=activity.get();if(a!=null)showDialog(builder(a).setTitle(title).setMessage(message).setPositiveButton("关闭",null).create());}
        void refreshCurrent(){
            Activity a=activity.get();if(a==null||currentTitle==null)return;
            try{
                ReaderBridge.Snapshot s=ReaderBridge.snapshot(a);QueueEngine.get(a).attach(s.client,s.bookId);
                currentTitle.setText(s.title);currentTitle.setContentDescription(s.title);
                currentChapter.setText(s.chapterTitle);currentChapter.setContentDescription(s.chapterTitle);
                catalog.setText("已加载目录 "+s.chapters.size()+" 章 · 仅含当前已加载部分");
            }catch(Exception e){currentTitle.setText("书籍或目录尚未就绪");currentChapter.setText("请稍后通过右上角工具刷新");catalog.setText("读取状态："+e.getClass().getSimpleName());}
        }
        void importRange(int mode){
            Activity a=activity.get();if(a==null)return;
            try{
                ReaderBridge.Snapshot s=ReaderBridge.snapshot(a);
                List<ReaderBridge.ChapterRef> selected=new ArrayList<>();
                for(ReaderBridge.ChapterRef p:s.chapters)if(mode==1||p.id.equals(s.chapterId))selected.add(p);
                if(selected.isEmpty()){toast(a,"当前章节尚不在目录中，请刷新");return;}
                if(mode==1){showDialog(builder(a).setTitle("导入已加载目录？").setMessage("《"+s.title+"》共"+selected.size()+"章。将串行获取可正常访问的内容；不保证目录完整或所有章节可下载。").setPositiveButton("导入并开始",(d,w)->enqueue(s,selected)).setNegativeButton("取消",null).create());}
                else enqueue(s,selected);
            }catch(Exception e){toast(a,"无法读取当前书籍，请等待加载后刷新");}
        }
        void chooseRange(){
            Activity a=activity.get();if(a==null)return;
            try{
                ReaderBridge.Snapshot s=ReaderBridge.snapshot(a);LinearLayout form=column(a);form.setPadding(dp(a,20),0,dp(a,20),0);
                EditText start=new EditText(a),end=new EditText(a);start.setInputType(2);end.setInputType(2);start.setTextColor(INK);end.setTextColor(INK);start.setHintTextColor(MUTED);end.setHintTextColor(MUTED);
                start.setHint("起始章序号，从1开始");end.setHint("结束章序号，最多"+s.chapters.size());start.setText("1");end.setText(String.valueOf(s.chapters.size()));form.addView(start);form.addView(end);
                AlertDialog chooser=builder(a).setTitle("选择目录范围").setView(form).setPositiveButton("导入并开始",null).setNegativeButton("取消",null).create();chooser.setOnShowListener(d->chooser.getButton(-1).setOnClickListener(v->{
                    try{int lo=Integer.parseInt(start.getText().toString()),hi=Integer.parseInt(end.getText().toString());if(lo<1||hi<lo||hi>s.chapters.size())throw new IllegalArgumentException();enqueue(s,new ArrayList<>(s.chapters.subList(lo-1,hi)));chooser.dismiss();}catch(Exception e){toast(a,"请填写有效的起止章序号");}
                }));showDialog(chooser);
            }catch(Exception e){toast(a,"目录尚未加载，请先刷新");}
        }
        void enqueue(ReaderBridge.Snapshot s,List<ReaderBridge.ChapterRef> selected){Activity a=activity.get();if(a==null)return;QueueEngine q=QueueEngine.get(a);q.attach(s.client,s.bookId);q.importBook(s,selected,this::result);}
        void result(String text){main.post(()->showResult(text));}
        void showResult(String text){
            Activity a=activity.get();if(a==null||a.isDestroyed())return;
            operationText=text;lastRender="";
            if(active.get()==a)toast(a,text);
            if(dialog!=null)render();
        }
        void beginExport(QueueEngine q,QueueEngine.ViewState job){
            Activity a=activity.get();if(a==null||active.get()!=a)return;
            if(q.export(job.key,a,text->main.post(()->{
                Activity owner=activity.get();if(owner==null||owner.isDestroyed())return;
                // Completed exports already have a persistent-in-session card result. Do not echo it globally.
                QueueEngine.ViewState latest=findJob(q,job.key);
                if(latest!=null&&!latest.exportNote.isEmpty()&&text.equals(latest.exportNote)){
                    operationText="";lastRender="";if(dialog!=null)render();
                }else showResult(text); // Preflight refusals have no new card result and must remain visible.
            }))){operationText="";lastRender="";render();}
        }
        void command(QueueEngine q,String key,String action){q.command(key,action);lastRender="";render();}
        void showTaskActions(String key){
            Activity a=activity.get();if(a==null)return;QueueEngine q=QueueEngine.get(a);QueueEngine.ViewState j=findJob(q,key);
            if(j==null){showResult("任务已不存在");return;}
            if(j.exporting||"deleting".equals(j.state)){showResult("任务正在处理，请稍候");return;}
            List<String> labels=new ArrayList<>(),actions=new ArrayList<>();
            labels.add("任务详情");actions.add("details");
            if(j.failed>0){labels.add("失败明细（"+j.failed+"章）");actions.add("failures");}
            if(!running(j)&&j.success>0&&!"export".equals(primaryAction(j))){labels.add("导出已成功章节 TXT");actions.add("export");}
            if(!running(j)&&j.failed>0&&j.success+j.failed<j.total){labels.add("继续未下载章节");actions.add("resume");}
            if(!"cancelled".equals(j.state)&&!"done".equals(j.state)){labels.add("取消任务，保留进度");actions.add("cancel");}
            labels.add("删除任务…");actions.add("delete");
            showDialog(builder(a).setTitle("任务操作").setItems(labels.toArray(new String[0]),(d,index)->{
                if(index<0||index>=actions.size())return;
                QueueEngine.ViewState latest=findJob(q,key);if(latest==null){showResult("任务已不存在");return;}
                String action=actions.get(index);
                if(!"details".equals(action)&&(latest.exporting||"deleting".equals(latest.state))){showResult("任务正在处理，请稍候");return;}
                switch(action){
                    case "details":showTaskDetails(latest);break;
                    case "failures":showText("失败章节",q.failures(key));break;
                    case "export":beginExport(q,latest);break;
                    case "delete":confirmDelete(a,q,latest);break;
                    default:command(q,key,action);break;
                }
            }).setNegativeButton("关闭",null).create());
        }
        void showTaskDetails(QueueEngine.ViewState j){
            showText(j.title,stateName(j.state)+"\n导入范围："+j.total+"章\n成功："+j.success+"章 · 失败："+j.failed+"章\n\n"+j.note+(j.exportNote.isEmpty()?"":"\n\n"+j.exportNote)+"\n\n上述进度仅代表导入范围，不保证整本书完整。");
        }
        void confirmDelete(Activity a,QueueEngine q,QueueEngine.ViewState j){
            LinearLayout form=column(a);form.setPadding(dp(a,20),dp(a,6),dp(a,20),dp(a,8));
            CheckBox clear=new CheckBox(a);clear.setText("同时清理该任务章节缓存");clear.setTextColor(MUTED);clear.setChecked(false);form.addView(clear);
            showDialog(builder(a).setTitle("删除任务？")
                .setMessage("《"+j.title+"》\n\n删除后移除队列卡片；已导出的TXT保留。\n不勾选则保留章节缓存；勾选后尚未导出的正文缓存也会清除。")
                .setView(form).setNegativeButton("保留任务",null)
                .setPositiveButton("删除任务",(d,w)->{q.delete(j.key,clear.isChecked(),this::result);lastRender="";render();}).create());
        }
        void render(){
            Activity a=activity.get();if(a==null||cards==null||dialog==null||scroll==null)return;QueueEngine q=QueueEngine.get(a);List<QueueEngine.ViewState> list=q.views();
            String global=q.globalNote();StringBuilder fingerprint=new StringBuilder(global).append('\0').append(operationText);
            for(QueueEngine.ViewState j:list)fingerprint.append('\0').append(j.key).append('\0').append(j.title).append('\0').append(j.state).append('\0').append(j.success).append('/').append(j.failed).append('/').append(j.total).append('\0').append(j.note).append('\0').append(j.exportState).append('\0').append(j.exportNote).append(j.exporting);
            String signature=fingerprint.toString();if(signature.equals(lastRender))return;lastRender=signature;
            int y=scroll.getScrollY();long revision=++renderRevision;
            summary.setText(list.size()+" 本");
            String message=global.isEmpty()?operationText:global;notice.setText(message);notice.setVisibility(message.isEmpty()?View.GONE:View.VISIBLE);
            cards.removeAllViews();
            if(list.isEmpty()){
                LinearLayout empty=column(a);empty.setPadding(dp(a,16),dp(a,20),dp(a,16),dp(a,20));empty.setBackground(shape(a,BOOK,16,0));
                TextView title=label(a,"还没有下载任务",15,INK);title.setTypeface(Typeface.DEFAULT,Typeface.BOLD);empty.addView(title);
                TextView detail=label(a,"从上方导入章节，进度会显示在这里。",12,MUTED);addBelow(a,empty,detail,6);cards.addView(empty);
            }
            for(QueueEngine.ViewState j:list){
                int tone=stateColor(j.state);
                LinearLayout card=column(a);card.setPadding(dp(a,14),dp(a,14),dp(a,14),dp(a,12));card.setBackground(shape(a,CARD,16,LINE));
                LinearLayout.LayoutParams cp=new LinearLayout.LayoutParams(-1,-2);cp.bottomMargin=dp(a,10);cards.addView(card,cp);
                TextView name=label(a,j.title,16,INK);name.setTypeface(Typeface.DEFAULT,Typeface.BOLD);name.setMaxLines(2);name.setEllipsize(TextUtils.TruncateAt.END);name.setContentDescription(j.title);name.setOnClickListener(v->showTaskDetails(j));card.addView(name);
                LinearLayout statusLine=row(a);
                TextView badge=label(a,stateName(j.state),11,tone);badge.setPadding(dp(a,8),dp(a,4),dp(a,8),dp(a,4));badge.setBackground(shape(a,tint(tone),7,0));statusLine.addView(badge);
                TextView count=label(a,j.success+" / "+j.total+" 章",12,MUTED);count.setGravity(Gravity.END);count.setPadding(dp(a,8),0,0,0);statusLine.addView(count,new LinearLayout.LayoutParams(0,-2,1));addBelow(a,card,statusLine,8);
                ProgressBar bar=progress(a,j.success,j.total,tone);addBelow(a,card,bar,10,5);
                String detail="done".equals(j.state)?"本次导入范围已保存，可导出 TXT":j.note;
                if(j.failed>0)detail="失败 "+j.failed+" 章 · "+detail;
                TextView note=label(a,detail,11,j.failed>0||"error".equals(j.state)?BAD:SOFT);note.setMaxLines(3);note.setEllipsize(TextUtils.TruncateAt.END);note.setOnClickListener(v->showTaskDetails(j));addBelow(a,card,note,8);
                if(!j.exportNote.isEmpty()){
                    int exportTone="error".equals(j.exportState)?BAD:"done".equals(j.exportState)?GOOD:ACCENT;
                    TextView status=label(a,j.exportNote,12,exportTone);status.setPadding(dp(a,10),dp(a,9),dp(a,10),dp(a,9));status.setBackground(shape(a,tint(exportTone),10,0));addBelow(a,card,status,10);
                }
                LinearLayout controls=row(a);controls.setBaselineAligned(false);
                String action=primaryAction(j);
                String caption=j.exporting?"正在导出…":"deleting".equals(j.state)?"正在删除…":"pause".equals(action)?"暂停下载":"retry".equals(action)?"重试失败":"export".equals(action)?"导出 TXT":"继续下载";
                TextView primary=button(a,caption,true,()->{
                    QueueEngine.ViewState latest=findJob(q,j.key);if(latest==null){showResult("任务已不存在");return;}
                    if(latest.exporting||"deleting".equals(latest.state))return;
                    if(!action.equals(primaryAction(latest))){showResult("任务状态已更新，请重新选择操作");return;}
                    if("export".equals(action))beginExport(q,latest);else command(q,j.key,action);
                });controls.addView(primary,new LinearLayout.LayoutParams(0,-2,1));
                TextView more=button(a,"更多",false,()->showTaskActions(j.key));LinearLayout.LayoutParams mp=new LinearLayout.LayoutParams(-2,-2);mp.leftMargin=dp(a,8);controls.addView(more,mp);
                if(j.exporting||"deleting".equals(j.state)){primary.setEnabled(false);primary.setAlpha(.5f);more.setEnabled(false);more.setAlpha(.45f);}
                addBelow(a,card,controls,12);
            }
            ScrollView targetScroll=scroll;AlertDialog targetDialog=dialog;
            targetScroll.post(()->{if(scroll==targetScroll&&dialog==targetDialog&&renderRevision==revision)targetScroll.scrollTo(0,y);});
        }
    }
    private static QueueEngine.ViewState findJob(QueueEngine q,String key){for(QueueEngine.ViewState j:q.views())if(j.key.equals(key))return j;return null;}
    private static boolean running(QueueEngine.ViewState j){return "running".equals(j.state)||"queued".equals(j.state)||"waiting".equals(j.state);}
    private static String primaryAction(QueueEngine.ViewState j){
        if(running(j))return "pause";
        if(j.failed>0)return "retry";
        if(j.success<j.total)return "resume";
        return j.success>0?"export":"resume";
    }
    private static String stateName(String s){switch(s){case"deleting":return"正在删除";case"queued":return"已排队";case"running":return"下载中";case"waiting":return"等待阅读页";case"done":return"已完成";case"partial":return"部分完成";case"cancelled":return"已取消";case"error":return"任务异常";default:return"已暂停";}}
    private static int stateColor(String s){switch(s){case"done":return GOOD;case"error":case"partial":return BAD;case"running":case"queued":return ACCENT;case"waiting":case"deleting":return WARN;default:return MUTED;}}
    private static int dp(Activity a,int v){return(int)(a.getResources().getDisplayMetrics().density*v+.5f);}
    private static int tint(int color){return 0x18000000|(color&0x00ffffff);}
    private static GradientDrawable shape(Activity a,int color,int radius,int stroke){GradientDrawable d=new GradientDrawable();d.setColor(color);d.setCornerRadius(dp(a,radius));if(stroke!=0)d.setStroke(dp(a,1),stroke);return d;}
    private static LinearLayout column(Activity a){LinearLayout v=new LinearLayout(a);v.setOrientation(LinearLayout.VERTICAL);return v;}
    private static LinearLayout row(Activity a){LinearLayout v=new LinearLayout(a);v.setOrientation(LinearLayout.HORIZONTAL);v.setGravity(Gravity.CENTER_VERTICAL);return v;}
    private static TextView label(Activity a,String s,int size,int color){TextView t=new TextView(a);t.setText(s);t.setTextColor(color);t.setTextSize(size);t.setIncludeFontPadding(false);t.setFontFeatureSettings("tnum");return t;}
    private static TextView button(Activity a,String s,boolean primary,Runnable run){
        TextView t=label(a,s,13,primary?0xff2b1710:INK);t.setGravity(Gravity.CENTER);t.setTypeface(Typeface.DEFAULT,Typeface.BOLD);t.setPadding(dp(a,12),dp(a,10),dp(a,12),dp(a,10));t.setMinHeight(dp(a,44));
        StateListDrawable bg=new StateListDrawable();
        bg.addState(new int[]{android.R.attr.state_pressed},shape(a,primary?0xfff06446:0xff303f50,11,primary?0:LINE));
        bg.addState(new int[]{android.R.attr.state_focused},shape(a,primary?0xfff06446:0xff303f50,11,primary?0:LINE));
        bg.addState(new int[0],shape(a,primary?ACCENT:0xff243140,11,primary?0:LINE));t.setBackground(bg);
        t.setClickable(true);t.setFocusable(true);t.setOnClickListener(v->{try{run.run();}catch(Exception e){toast(a,"操作未完成："+e.getClass().getSimpleName());}});return t;
    }
    private static TextView iconAction(Activity a,String symbol,String description,Runnable run){
        TextView t=button(a,symbol,false,run);t.setTextSize(22);t.setTextColor(MUTED);t.setPadding(0,dp(a,4),0,dp(a,4));t.setContentDescription(description);
        StateListDrawable bg=new StateListDrawable();bg.addState(new int[]{android.R.attr.state_pressed},shape(a,CARD,10,0));bg.addState(new int[]{android.R.attr.state_focused},shape(a,CARD,10,0));bg.addState(new int[0],shape(a,Color.TRANSPARENT,10,0));t.setBackground(bg);return t;
    }
    private static ProgressBar progress(Activity a,int success,int total,int tone){
        ClipDrawable fill=new ClipDrawable(shape(a,tone,3,0),Gravity.LEFT,ClipDrawable.HORIZONTAL);
        LayerDrawable layers=new LayerDrawable(new Drawable[]{shape(a,LINE,3,0),fill});layers.setId(0,android.R.id.background);layers.setId(1,android.R.id.progress);
        ProgressBar bar=new ProgressBar(a,null,android.R.attr.progressBarStyleHorizontal);bar.setProgressDrawable(layers);bar.setPadding(0,0,0,0);bar.setMax(Math.max(1,total));bar.setProgress(success);bar.setContentDescription("导入范围成功 "+success+" 章，共 "+total+" 章");return bar;
    }
    private static void addWeighted(Activity a,LinearLayout row,View child,boolean gap){LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(0,-2,1);if(gap)p.rightMargin=dp(a,6);row.addView(child,p);}
    private static void addBelow(Activity a,LinearLayout parent,View child,int gap){addBelow(a,parent,child,gap,-2);}
    private static void addBelow(Activity a,LinearLayout parent,View child,int gap,int height){LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,height<0?height:dp(a,height));p.topMargin=dp(a,gap);parent.addView(child,p);}
    private static AlertDialog.Builder builder(Activity a){return new AlertDialog.Builder(a,android.R.style.Theme_Material_Dialog_Alert);}
    private static void toast(Activity a,String text){Toast.makeText(a,text,Toast.LENGTH_LONG).show();}
    /** Caps only the scrollable body; a wrap-content panel keeps close/tools visible on small screens. */
    private static final class ContentScroll extends ScrollView {
        private final View heading;
        private final Rect frame=new Rect();
        ContentScroll(Activity a,View heading){super(a);this.heading=heading;}
        @Override protected void onMeasure(int widthMeasureSpec,int heightMeasureSpec){
            getWindowVisibleDisplayFrame(frame);
            int available=frame.height()>0?frame.height():getResources().getDisplayMetrics().heightPixels;
            int cap=Math.max(1,(int)(available*.84f)-heading.getMeasuredHeight()-(int)Math.ceil(getResources().getDisplayMetrics().density));
            if(MeasureSpec.getMode(heightMeasureSpec)!=MeasureSpec.UNSPECIFIED)cap=Math.min(cap,MeasureSpec.getSize(heightMeasureSpec));
            super.onMeasure(widthMeasureSpec,MeasureSpec.makeMeasureSpec(cap,MeasureSpec.AT_MOST));
        }
    }
}
