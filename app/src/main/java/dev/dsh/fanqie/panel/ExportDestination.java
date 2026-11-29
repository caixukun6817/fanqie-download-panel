package dev.dsh.fanqie.panel;

import android.content.ContentResolver;
import android.content.ContentValues;
import android.content.Context;
import android.net.Uri;
import android.os.Environment;
import android.os.ParcelFileDescriptor;
import android.provider.DocumentsContract;
import android.provider.MediaStore;
import java.io.IOException;

/** Created and finalized by the caller UID, using only that UID's persisted grant. */
final class ExportDestination {
    final Uri uri;
    private final ContentResolver resolver;
    private final boolean tree;
    private boolean published;
    private ExportDestination(ContentResolver r,Uri uri,boolean tree){resolver=r;this.uri=uri;this.tree=tree;}
    static ExportDestination create(Context c,String requestedName) throws Exception {
        String clean=requestedName.replaceAll("[\\\\/:*?\"<>|\\p{Cntrl}]","_");
        if(clean.isEmpty())clean="小说.txt";
        if(clean.length()>160)clean=clean.substring(0,150)+".txt";
        if(!clean.endsWith(".txt"))clean+=".txt";
        ContentResolver r=c.getContentResolver();Uri folder=ExportSettings.tree(c),created;
        if(folder!=null){
            if(!ExportSettings.hasWriteGrant(c,folder))throw new IOException("所选目录授权已失效，请在独立App重新选择目录并应用到番茄");
            Uri parent=DocumentsContract.buildDocumentUriUsingTree(folder,DocumentsContract.getTreeDocumentId(folder));
            created=DocumentsContract.createDocument(r,parent,"text/plain",clean);
        }else{
            ContentValues values=new ContentValues();
            values.put(MediaStore.MediaColumns.DISPLAY_NAME,clean);
            values.put(MediaStore.MediaColumns.MIME_TYPE,"text/plain");
            values.put(MediaStore.MediaColumns.RELATIVE_PATH,Environment.DIRECTORY_DOWNLOADS+"/番茄下载面板");
            values.put(MediaStore.MediaColumns.IS_PENDING,1);
            created=r.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI,values);
        }
        if(created==null)throw new IOException(folder==null?"系统未创建下载文件":"所选目录未创建文件，请重新选择可写目录");
        return new ExportDestination(r,created,folder!=null);
    }
    ParcelFileDescriptor open() throws Exception {
        ParcelFileDescriptor fd=resolver.openFileDescriptor(uri,"w");
        if(fd==null)throw new IOException("未打开导出文件，请检查导出目录");
        return fd;
    }
    void publish() throws Exception {
        if(!tree){
            ContentValues done=new ContentValues();done.put(MediaStore.MediaColumns.IS_PENDING,0);
            if(resolver.update(uri,done,null,null)!=1)throw new IOException("导出文件未发布");
        }
        published=true;
    }
    boolean discard(){
        if(published)return true;
        // Only this invocation's newly created URI; never look up or overwrite existing files.
        try{return tree?DocumentsContract.deleteDocument(resolver,uri):resolver.delete(uri,null,null)==1;}
        catch(Exception e){return false;}
    }
}
