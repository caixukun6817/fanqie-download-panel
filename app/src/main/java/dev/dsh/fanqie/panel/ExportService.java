package dev.dsh.fanqie.panel;

import android.app.Service;
import android.content.Intent;
import android.os.Bundle;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.Message;
import android.os.Messenger;
import android.os.ParcelFileDescriptor;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.RejectedExecutionException;

/** Module-owned bound broker. It never creates a window or starts another component. */
public final class ExportService extends Service {
    private final Handler main=new Handler(Looper.getMainLooper());
    private final ExecutorService io=Executors.newSingleThreadExecutor();
    private final Messenger endpoint=new Messenger(new Handler(Looper.getMainLooper()){
        @Override public void handleMessage(Message message){receive(message);}
    });
    private Session active;
    private int hostUid=-1;
    private boolean destroyed;

    @Override public void onCreate(){
        super.onCreate();
        ExportDiagnostics.event("service_create","result=created");
        try{hostUid=getPackageManager().getApplicationInfo(ReaderBridge.TARGET,0).uid;}
        catch(Exception e){ExportDiagnostics.event("service_host_lookup","result="+e.getClass().getSimpleName());}
        ExportDiagnostics.event("service_host","uid="+hostUid);
    }
    @Override public IBinder onBind(Intent intent){
        boolean valid=intent!=null&&ExportProtocol.ACTION.equals(intent.getAction());
        ExportDiagnostics.event("service_bind","actionValid="+valid);
        return valid?endpoint.getBinder():null;
    }
    @Override public int onStartCommand(Intent intent,int flags,int startId){
        ExportDiagnostics.event("service_start_command","result=not_started_service");
        stopSelf(startId);return START_NOT_STICKY;
    }
    private void receive(Message message){
        // Messenger supplies sendingUid from the Binder caller, not from request extras.
        if(destroyed||hostUid<0||message.sendingUid!=hostUid||message.replyTo==null)return;
        Messenger client=message.replyTo;
        String id=null;
        try{
            Bundle data=message.getData();id=data.getString(ExportProtocol.ID);
            if(id==null||id.length()!=36)return;
            if(message.arg1!=ExportProtocol.VERSION){replyError(client,id,"后台导出协议不匹配，请重开番茄后重试");return;}
            if(message.what==ExportProtocol.START){
                String name=data.getString(ExportProtocol.NAME);
                if(name==null||name.isEmpty()||name.length()>512){replyError(client,id,"导出文件名无效");return;}
                if(active!=null&&!active.finished){
                    if(active.matches(message.sendingUid,id,client))return;
                    replyError(client,id,"已有TXT正在后台导出，请等待完成");return;
                }
                ExportDiagnostics.event("service_start_request","callerUid="+message.sendingUid);
                Session session=new Session(message.sendingUid,id,name,client);active=session;
                try{
                    client.getBinder().linkToDeath(session.death,0);
                    session.linked=true;
                    main.postDelayed(session.expiry,ExportProtocol.TIMEOUT_MS);
                    execute(()->prepare(session));
                }catch(Exception e){abort(session,"导出调用方已断开，未继续创建文件");}
                return;
            }
            Session session=active;
            if(session==null||session.finished||!session.matches(message.sendingUid,id,client))return;
            if(message.what==ExportProtocol.ABORT){abort(session,"本次导出已中断，下载任务保留");}
            else if(message.what==ExportProtocol.COMMIT&&!session.committing&&!session.cancelled){
                session.committing=true;execute(()->commit(session));
            }
        }catch(Exception e){if(id!=null)replyError(client,id,"后台导出请求无效，请重新导出");}
    }
    private void prepare(Session session){
        try{
            if(session.cancelled){failure(session,"本次导出已中断");return;}
            session.destination=ExportDestination.create(this,session.name);
            try(ParcelFileDescriptor descriptor=session.destination.open()){
                if(session.cancelled)throw new java.io.IOException("export cancelled");
                Bundle data=new Bundle();data.putParcelable(ExportProtocol.FD,descriptor);
                ExportProtocol.send(session.client,ExportProtocol.READY,session.id,data,null);
                ExportDiagnostics.event("service_file_ready","result=descriptor_sent");
                // Binder duplicates the descriptor for the host; the module closes its copy here.
            }
        }catch(Exception e){
            failure(session,"导出文件无法创建或写入，请检查模块内设置的目录及授权（"+e.getClass().getSimpleName()+"）");
        }
    }
    private void commit(Session session){
        if(session.finished)return;
        if(session.cancelled){failure(session,"本次导出已中断");return;}
        try{
            if(session.destination==null)throw new java.io.IOException("export not ready");
            session.destination.publish();
            ExportDiagnostics.event("service_commit","result=published");
            Bundle data=new Bundle();data.putString(ExportProtocol.URI,session.destination.uri.toString());
            finish(session,ExportProtocol.SUCCESS,data);
        }catch(Exception e){failure(session,"导出未确认完成，请检查导出目录（"+e.getClass().getSimpleName()+"）");}
    }
    private void abort(Session session,String reason){
        if(session.finished)return;
        session.cancelled=true;
        execute(()->failure(session,reason));
    }
    // Creation, publication and removal use the same worker, so cleanup cannot race file creation.
    private void failure(Session session,String message){
        if(session.finished)return;
        session.cancelled=true;
        if(session.destination!=null&&!session.destination.discard())message+="；新建的未完成文件未能清理，请检查导出目录";
        Bundle data=new Bundle();data.putString(ExportProtocol.ERROR_TEXT,message);
        finish(session,ExportProtocol.ERROR,data);
    }
    private void finish(Session session,int code,Bundle data){
        if(session.finished)return;
        ExportDiagnostics.event("service_finish","resultCode="+code);
        session.finished=true;main.removeCallbacks(session.expiry);
        if(session.linked){
            session.linked=false;
            try{session.client.getBinder().unlinkToDeath(session.death,0);}catch(Exception ignored){}
        }
        main.post(()->{if(active==session)active=null;});
        try{ExportProtocol.send(session.client,code,session.id,data,null);}
        catch(Exception ignored){/* A published file stays saved if the caller dies before the acknowledgement. */}
    }
    private void replyError(Messenger client,String id,String message){
        Bundle data=new Bundle();data.putString(ExportProtocol.ERROR_TEXT,message);
        try{ExportProtocol.send(client,ExportProtocol.ERROR,id,data,null);}catch(Exception ignored){}
    }
    private void execute(Runnable task){
        try{io.execute(task);}catch(RejectedExecutionException ignored){/* Destruction has already queued cleanup. */}
    }
    @Override public boolean onUnbind(Intent intent){
        ExportDiagnostics.event("service_unbind","active="+(active!=null&&!active.finished));
        if(active!=null&&!active.finished)abort(active,"后台导出连接已关闭，未完成文件已尝试清理");
        return false;
    }
    @Override public void onDestroy(){
        ExportDiagnostics.event("service_destroy","active="+(active!=null&&!active.finished));
        destroyed=true;
        if(active!=null&&!active.finished)abort(active,"模块后台导出已结束，未完成文件已尝试清理");
        io.shutdown();super.onDestroy();
    }
    private final class Session {
        final int uid;
        final String id,name;
        final Messenger client;
        final IBinder.DeathRecipient death;
        final Runnable expiry;
        volatile boolean cancelled,finished;
        boolean committing,linked;
        ExportDestination destination;
        Session(int uid,String id,String name,Messenger client){
            this.uid=uid;this.id=id;this.name=name;this.client=client;
            death=()->{cancelled=true;main.post(()->abort(this,"导出调用方已退出，未完成文件已尝试清理"));};
            expiry=()->abort(this,"本次导出超时，请检查导出目录后重试");
        }
        boolean matches(int caller,String request,Messenger reply){
            return uid==caller&&id.equals(request)&&client.getBinder().equals(reply.getBinder());
        }
    }
}
