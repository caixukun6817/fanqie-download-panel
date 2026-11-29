package dev.dsh.fanqie.panel;

import android.app.Activity;
import android.content.Context;
import android.os.Looper;
import android.os.ParcelFileDescriptor;
import android.os.SystemClock;
import java.io.*;
import java.nio.charset.StandardCharsets;

/** Exports using the host UID and its own persisted grant; never starts or binds the module. */
public final class TxtExporter {
    public interface WriteBody {void write(Writer writer) throws Exception;}
    private TxtExporter() {}
    public static String save(Activity activity,String title,WriteBody body) throws Exception {
        if(Looper.myLooper()==Looper.getMainLooper())throw new ExportError("请在后台导出");
        if(!ExportSettings.LOCK.tryLock())throw new ExportError("导出目录正在应用，请稍后再试");
        ExportDestination destination=null;
        long deadline=SystemClock.elapsedRealtime()+ExportProtocol.TIMEOUT_MS;
        try{
            Context context=activity.getApplicationContext();
            ExportSettings.requireHostReady(context);
            check(deadline);
            ExportDiagnostics.event("local_create","owner=host");
            destination=ExportDestination.create(context,title);
            ParcelFileDescriptor descriptor=destination.open();
            OutputStream checked=new FilterOutputStream(new ParcelFileDescriptor.AutoCloseOutputStream(descriptor)){
                @Override public void write(int b) throws IOException {check(deadline);out.write(b);}
                @Override public void write(byte[] b,int off,int len) throws IOException {check(deadline);out.write(b,off,len);}
            };
            try(Writer writer=new BufferedWriter(new OutputStreamWriter(checked,StandardCharsets.UTF_8))){
                ExportDiagnostics.event("local_write","owner=host");body.write(writer);
            }
            check(deadline);
            ExportDiagnostics.event("local_publish","owner=host");
            destination.publish();
            ExportDiagnostics.event("local_success","owner=host");
            return destination.uri.toString();
        }catch(Exception e){
            boolean cleaned=destination==null||destination.discard();
            if(e instanceof InterruptedException)Thread.currentThread().interrupt();
            ExportDiagnostics.event("local_failure","type="+e.getClass().getSimpleName()+" cleanup="+cleaned);
            String message=e instanceof IOException?e.getMessage():"TXT保存失败（"+e.getClass().getSimpleName()+"）";
            if(message==null||message.isEmpty())message="TXT保存失败，请检查目录授权后重试";
            if(!cleaned)message+="；本次未完成文件未能清理，请检查导出目录";
            throw new ExportError(message);
        }finally{ExportSettings.LOCK.unlock();}
    }
    private static void check(long deadline) throws ExportError {
        if(Thread.currentThread().isInterrupted())throw new ExportError("本次导出已中断");
        if(SystemClock.elapsedRealtime()>deadline)throw new ExportError("本次导出超时，请重试");
    }
    static final class ExportError extends IOException {ExportError(String message){super(message);}}
}
