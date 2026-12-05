package dev.dsh.fanqie.panel;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.Message;
import android.os.Messenger;
import android.os.SystemClock;
import android.widget.Toast;
import java.lang.ref.WeakReference;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** One user-initiated settings handoff. Normal exports never reference this channel. */
final class DirectorySync {
    interface Callback {void done(String message);}
    private static final String EXTRA=ExportProtocol.MODULE+".DIRECTORY_HANDOFF_V1",
            ID="session",ENDPOINT="endpoint",TREE="tree",MODES="modes",DEFAULT="default",
            REVISION="revision",EPOCH="epoch",DEADLINE="deadline";
    private static final int VERSION=1,REQUEST=1,CONFIG=2,ACK=3,ERROR=4;
    private static final long TIMEOUT=45000;
    private static final Handler MAIN=new Handler(Looper.getMainLooper());
    private static final ExecutorService IO=Executors.newSingleThreadExecutor();
    private static final Map<String,HostSession> hosts=new HashMap<>(); // Main looper only, at most two.
    private static volatile Pending pending; // Main looper only.
    private DirectorySync() {}

    static void apply(Activity activity,Callback callback){
        if(pending!=null){callback.done("已有目录正在应用，请等待回执");return;}
        Pending next=new Pending(activity,callback);pending=next;
        MAIN.postDelayed(next.expiry,TIMEOUT);
        IO.execute(next::prepare);
    }
    private static void send(Messenger target,int code,String id,Bundle data,Messenger reply) throws Exception {
        Message message=Message.obtain(null,code);message.arg1=VERSION;message.replyTo=reply;
        Bundle payload=data==null?new Bundle():data;payload.putString(ID,id);message.setData(payload);target.send(message);
    }
    private static boolean matches(Message message,int uid,String id){
        try{return message.sendingUid==uid&&message.arg1==VERSION&&id.equals(message.getData().getString(ID));}
        catch(RuntimeException e){return false;}
    }
    private static final class Pending {
        final Context context;
        final WeakReference<Activity> activity;
        final Callback callback;
        final String id=UUID.randomUUID().toString();
        final long deadline=SystemClock.elapsedRealtime()+TIMEOUT;
        final Messenger endpoint=new Messenger(new Handler(Looper.getMainLooper()){
            @Override public void handleMessage(Message message){receive(message);}
        });
        final Runnable expiry=()->finish("未收到番茄确认，目录可能已应用；请手动重开番茄后重新应用确认。旧授权已保留");
        volatile boolean finished;
        boolean requested,ackQueued;
        long revision;String epoch;
        int hostUid,modes;
        Uri folder;
        Intent launch;
        Messenger host;
        Pending(Activity a,Callback cb){context=a.getApplicationContext();activity=new WeakReference<>(a);callback=cb;}
        void prepare(){
            try{
                hostUid=context.getPackageManager().getApplicationInfo(ReaderBridge.TARGET,0).uid;
                launch=context.getPackageManager().getLaunchIntentForPackage(ReaderBridge.TARGET);
                if(launch==null)throw new java.io.IOException("未找到番茄入口");
                if(launch.getComponent()==null||!ReaderBridge.TARGET.equals(launch.getComponent().getPackageName()))
                    throw new java.io.IOException("番茄入口不匹配");
                ExportSettings.LOCK.lock();
                try{
                    if(finished||pending!=this||SystemClock.elapsedRealtime()>deadline)return;
                    folder=ExportSettings.tree(context);
                    revision=ExportSettings.revision(context);epoch=ExportSettings.epoch(context);
                    if(folder!=null){
                        modes=ExportSettings.grantModes(context,folder);
                        if((modes&Intent.FLAG_GRANT_WRITE_URI_PERMISSION)==0)throw new java.io.IOException("所选目录授权已失效，请重新选择文件夹");
                    }
                }finally{ExportSettings.LOCK.unlock();}
                Bundle invitation=new Bundle();invitation.putString(ID,id);invitation.putBinder(ENDPOINT,endpoint.getBinder());
                launch.putExtra(EXTRA,invitation);launch.addCategory(EXTRA);
                // Only this explicit settings action opens the host; clear-top guarantees lifecycle delivery.
                launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_CLEAR_TOP|Intent.FLAG_ACTIVITY_SINGLE_TOP);
                MAIN.post(()->{
                    if(finished||SystemClock.elapsedRealtime()>deadline)return;
                    Activity a=activity.get();
                    if(a==null||a.isFinishing()||a.isDestroyed()){finish("设置页已关闭，未启动新的目录同步");return;}
                    try{a.startActivity(launch);ExportDiagnostics.event("directory_launch","user_action=true");}
                    catch(RuntimeException e){finish("无法打开番茄，请确认已安装并重开后再应用");}
                });
            }catch(Exception e){MAIN.post(()->finish(e instanceof java.io.IOException?e.getMessage():"目录同步未开始，请重新选择目录后重试"));}
        }
        void receive(Message message){
            if(finished||SystemClock.elapsedRealtime()>deadline||!matches(message,hostUid,id)||message.replyTo==null)return;
            if(message.what==REQUEST){
                if(requested){return;}
                requested=true;host=message.replyTo;
                ExportDiagnostics.event("directory_request","sender=host_verified");
                IO.execute(()->{
                    try{
                        if(finished||SystemClock.elapsedRealtime()>deadline)return;
                        ExportSettings.LOCK.lock();
                        try {
                            if(finished||pending!=this||SystemClock.elapsedRealtime()>deadline)return;
                            if(!ExportSettings.isDraft(context,folder,epoch,revision))throw new java.io.IOException("settings changed");
                            if(folder!=null)context.grantUriPermission(ReaderBridge.TARGET,folder,modes
                                    |Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION|Intent.FLAG_GRANT_PREFIX_URI_PERMISSION);
                        } finally {ExportSettings.LOCK.unlock();}
                        if(finished||SystemClock.elapsedRealtime()>deadline)return;
                        Bundle data=new Bundle();data.putBoolean(DEFAULT,folder==null);data.putInt(MODES,modes);
                        data.putLong(REVISION,revision);data.putString(EPOCH,epoch);data.putLong(DEADLINE,deadline);
                        if(folder!=null)data.putString(TREE,folder.toString());
                        send(host,CONFIG,id,data,endpoint);
                        ExportDiagnostics.event("directory_config","result=sent");
                    }catch(Exception e){
                        try{send(host,ERROR,id,null,endpoint);}catch(Exception ignored){}
                        MAIN.post(()->finish("未完成目录授权交接（"+e.getClass().getSimpleName()+"），原目录保持；请重新选择可授权的文件夹"));
                    }
                });
            }else if(host!=null&&host.getBinder().equals(message.replyTo.getBinder())){
                if(message.what==ACK&&!ackQueued){
                    ackQueued=true;
                    IO.execute(()->{
                        String result;
                        ExportSettings.LOCK.lock();
                        try{
                            if(finished||pending!=this||SystemClock.elapsedRealtime()>deadline)return;
                            result=ExportSettings.acknowledgeDraft(context,folder,epoch,revision,
                                    ()->!finished&&pending==this&&SystemClock.elapsedRealtime()<=deadline)
                                    ?"番茄已确认目录；以后导出无需打开或保活独立App"
                                    :"番茄已确认本次目录，但此处设置后来有变更，请再次应用最新设置";
                        }catch(Exception e){result="番茄已确认，本App回执未保存；可重新应用确认";}
                        finally{ExportSettings.LOCK.unlock();}
                        final String outcome=result;MAIN.post(()->finish(outcome));
                    });
                }else if(message.what==ERROR)finish("番茄未确认应用：可能正在导出或目录授权不支持。旧设置保留，请稍后再应用");
            }
        }
        void finish(String result){
            if(finished)return;finished=true;MAIN.removeCallbacks(expiry);
            if(pending==this)pending=null;
            ExportDiagnostics.event("directory_receipt","confirmed="+result.startsWith("番茄已确认"));
            callback.done(result);
        }
    }

    // Called only by scoped host lifecycle hooks. An invitation carries no directory or authority itself.
    static void receive(Activity activity,Intent intent){
        if(intent==null||!intent.hasCategory(EXTRA)||!ReaderBridge.TARGET.equals(activity.getPackageName()))return;
        try{
            intent.removeCategory(EXTRA);
            Bundle invitation=intent.getBundleExtra(EXTRA);
            if(invitation==null)return;
            intent.removeExtra(EXTRA);
            String id=invitation.getString(ID);IBinder binder=invitation.getBinder(ENDPOINT);
            if(id==null||id.length()!=36||binder==null||hosts.containsKey(id)||hosts.size()>=2)return;
            Context context=activity.getApplicationContext();
            int moduleUid=context.getPackageManager().getApplicationInfo(ExportProtocol.MODULE,0).uid;
            HostSession session=new HostSession(context,moduleUid,id,new Messenger(binder));
            hosts.put(id,session);MAIN.postDelayed(session.expiry,TIMEOUT);
            send(session.module,REQUEST,id,null,session.endpoint);
            ExportDiagnostics.event("directory_invitation","result=requested");
        }catch(Exception e){ExportDiagnostics.event("directory_invitation","result="+e.getClass().getSimpleName());}
    }
    private static final class HostSession {
        final Context context;
        final int moduleUid;
        final String id;
        final Messenger module;
        final long deadline=SystemClock.elapsedRealtime()+TIMEOUT;
        final Messenger endpoint=new Messenger(new Handler(Looper.getMainLooper()){
            @Override public void handleMessage(Message message){receive(message);}
        });
        final Runnable expiry=()->close();
        volatile boolean finished;
        boolean received;
        long sourceDeadline=Long.MAX_VALUE;
        boolean valid(){long now=SystemClock.elapsedRealtime();return !finished&&now<=deadline&&now<=sourceDeadline;}
        HostSession(Context c,int uid,String key,Messenger sender){context=c;moduleUid=uid;id=key;module=sender;}
        void receive(Message message){
            if(finished||received||SystemClock.elapsedRealtime()>deadline||!matches(message,moduleUid,id)
                    ||message.replyTo==null||!module.getBinder().equals(message.replyTo.getBinder()))return;
            if(message.what==ERROR){close();return;}
            if(message.what!=CONFIG)return;
            received=true;
            try{
                Bundle data=message.getData();
                if(!data.containsKey(DEFAULT))throw new IllegalArgumentException("missing mode");
                boolean defaults=data.getBoolean(DEFAULT);String value=data.getString(TREE);
                if(defaults&&value!=null||!defaults&&(value==null||value.length()>8192))throw new IllegalArgumentException("invalid mode");
                Uri folder=defaults?null:Uri.parse(value);
                int modes=data.getInt(MODES)&(Intent.FLAG_GRANT_READ_URI_PERMISSION|Intent.FLAG_GRANT_WRITE_URI_PERMISSION);
                String sourceEpoch=data.getString(EPOCH);long sourceRevision=data.getLong(REVISION,-1);
                sourceDeadline=data.getLong(DEADLINE,0);
                if(sourceEpoch==null||sourceEpoch.length()!=36||sourceRevision<0||!valid())throw new IllegalArgumentException("invalid generation");
                IO.execute(()->apply(folder,modes,sourceEpoch,sourceRevision));
            }catch(RuntimeException e){complete(false);}
        }
        void apply(Uri folder,int modes,String sourceEpoch,long sourceRevision){
            boolean success=false;
            if(valid()&&ExportSettings.LOCK.tryLock()){
                try{
                    if(!valid())return;
                    ExportSettings.applyHost(context,folder,modes,sourceEpoch,sourceRevision,this::valid);success=true;
                    ExportDiagnostics.event("directory_applied","owner=host");
                }catch(Exception e){ExportDiagnostics.event("directory_apply_failed","type="+e.getClass().getSimpleName());}
                finally{ExportSettings.LOCK.unlock();}
            }
            final boolean applied=success;MAIN.post(()->complete(applied));
        }
        void complete(boolean success){
            if(finished)return;
            try{send(module,success?ACK:ERROR,id,null,endpoint);}catch(Exception ignored){}
            if(success)Toast.makeText(context,"导出目录已应用；以后在阅读页直接导出即可",Toast.LENGTH_LONG).show();
            close();
        }
        void close(){if(finished)return;finished=true;MAIN.removeCallbacks(expiry);if(hosts.get(id)==this)hosts.remove(id);}
    }
}
