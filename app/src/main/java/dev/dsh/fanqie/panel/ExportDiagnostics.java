package dev.dsh.fanqie.panel;

import android.app.Application;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.content.pm.ServiceInfo;
import android.os.Process;
import android.os.SystemClock;
import android.util.Log;
import java.util.ArrayDeque;

/** Bounded process-local metadata only. No title, body, URI, task ID or exception message. */
final class ExportDiagnostics {
    private static final int LIMIT=24, LINE_LIMIT=560;
    private static final ArrayDeque<String> events=new ArrayDeque<>();
    private static volatile boolean verbose;
    private ExportDiagnostics() {}

    static void event(String stage,String metadata){
        try{
            String line="t="+SystemClock.elapsedRealtime()+" pid="+Process.myPid()+" uid="+Process.myUid()
                    +" stage="+token(stage,48)+" "+token(metadata,LINE_LIMIT-100);
            synchronized(events){if(events.size()==LIMIT)events.removeFirst();events.addLast(line);}
            if(verbose)Log.i("FanqieExport",line);
        }catch(RuntimeException ignored){/* Diagnostics must never change export outcome. */}
    }
    static boolean verbose(){return verbose;}
    static void setVerbose(boolean value){verbose=value;event("verbose","enabled="+value);}
    static String snapshot(){
        String process="unknown";
        try{process=token(Application.getProcessName(),120);}catch(RuntimeException ignored){}
        StringBuilder result=new StringBuilder("模块0.1.8 · 当前进程临时诊断\nprocess=").append(process)
                .append("\n详细系统日志=").append(verbose?"开":"关")
                .append("；最多24条，进程结束后清空。\n仅含版本、组件状态和连接阶段，不含书名、正文或文件路径。\n");
        synchronized(events){
            if(events.isEmpty())result.append("尚无本进程导出事件。\n");
            for(String line:events)result.append('\n').append(line);
        }
        return result.toString();
    }
    static android.app.AlertDialog dialog(android.app.Activity activity){
        final String report=snapshot();
        android.widget.ScrollView scroll=new android.widget.ScrollView(activity);
        scroll.setFillViewport(false);scroll.setClipToPadding(false);
        scroll.setPadding(0,0,0,0);
        android.widget.TextView text=UiKit.text(activity,report,12,UiKit.MUTED,false);
        int padding=UiKit.dp(activity,16);
        text.setPadding(padding,padding,padding,padding);
        text.setTextIsSelectable(true);text.setLineSpacing(UiKit.dp(activity,3),1f);
        text.setBackground(UiKit.shape(activity,UiKit.SURFACE_HIGH,16,0));
        scroll.addView(text,new android.widget.ScrollView.LayoutParams(-1,-2));
        return UiKit.dialogBuilder(activity).setTitle("模块导出诊断").setView(scroll)
                .setPositiveButton("关闭",null)
                .setNegativeButton("复制诊断",(dialog,which)->{
                    try{
                        android.content.ClipboardManager clipboard=(android.content.ClipboardManager)activity.getSystemService(Context.CLIPBOARD_SERVICE);
                        if(clipboard!=null)clipboard.setPrimaryClip(android.content.ClipData.newPlainText("导出诊断",report));
                    }catch(RuntimeException ignored){}
                })
                .setNeutralButton(verbose?"关闭详细日志":"开启详细日志",(dialog,which)->setVerbose(!verbose))
                .create();
    }
    private static String token(String value,int max){
        if(value==null)return "unknown";
        String clean=value.replace('\n',' ').replace('\r',' ').replace('\t',' ');
        return clean.length()>max?clean.substring(0,max):clean;
    }

    /** Read-only observations are evidence, never a replacement for an actual bind attempt. */
    static final class ModuleState {
        String version="unknown",application="unknown",stopped="unknown",service="unknown",
                exported="unknown",resolves="unknown",permission="unknown",component="unknown";
        static ModuleState inspect(Context context){
            ModuleState state=new ModuleState();
            try{
                PackageManager pm=context.getPackageManager();
                ApplicationInfo app=pm.getApplicationInfo(ExportProtocol.MODULE,PackageManager.MATCH_DISABLED_COMPONENTS);
                state.application=String.valueOf(app.enabled);
                state.stopped=String.valueOf((app.flags&ApplicationInfo.FLAG_STOPPED)!=0);
                try{
                    PackageInfo installed=pm.getPackageInfo(ExportProtocol.MODULE,0);
                    // Only the numeric installed code is retained; no arbitrary version text.
                    state.version=String.valueOf(installed.getLongVersionCode());
                }catch(Exception e){state.version="unknown:"+e.getClass().getSimpleName();}
                ComponentName target=new ComponentName(ExportProtocol.MODULE,ExportProtocol.SERVICE);
                try{
                    ServiceInfo info=pm.getServiceInfo(target,PackageManager.MATCH_DISABLED_COMPONENTS);
                    state.service=String.valueOf(info.enabled);
                    state.exported=String.valueOf(info.exported);
                    state.permission=info.permission==null?"none":String.valueOf(pm.checkPermission(info.permission,context.getPackageName())==PackageManager.PERMISSION_GRANTED);
                    state.component=String.valueOf(pm.getComponentEnabledSetting(target));
                }catch(PackageManager.NameNotFoundException e){state.service="missing";}
                catch(Exception e){state.service="unknown:"+e.getClass().getSimpleName();}
                try{
                    Intent request=new Intent(ExportProtocol.ACTION).setComponent(target);
                    ResolveInfo resolved=pm.resolveService(request,0);
                    state.resolves=String.valueOf(resolved!=null&&resolved.serviceInfo!=null
                            &&ExportProtocol.MODULE.equals(resolved.serviceInfo.packageName)
                            &&ExportProtocol.SERVICE.equals(resolved.serviceInfo.name));
                }catch(Exception e){state.resolves="unknown:"+e.getClass().getSimpleName();}
            }catch(Exception e){state.application="unknown:"+e.getClass().getSimpleName();}
            return state;
        }
        String summary(){return "code="+version+" appEnabled="+application+" stopped="+stopped
                +" serviceEnabled="+service+" exported="+exported+" resolves="+resolves
                +" permission="+permission+" componentSetting="+component;}
        String rejectedMessage(){
            if("true".equals(stopped))return "系统未接受导出连接，模块当前被标记为停止；请手动打开番茄下载面板后重试";
            if("false".equals(application)||"false".equals(service)||"2".equals(component)||"3".equals(component))
                return "系统未接受导出连接，查询到模块或服务被禁用；请检查模块应用状态";
            if("missing".equals(service))return "系统未接受导出连接，未查询到模块导出服务；请确认已覆盖安装新版并重开番茄";
            if("false".equals(exported)||"false".equals(permission))return "系统未接受导出连接，服务访问条件不满足；请查看导出诊断";
            return "系统未接受后台导出连接；请到面板工具的导出诊断查看状态，临时可手动打开番茄下载面板后重试";
        }
    }
}
