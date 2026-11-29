package dev.dsh.fanqie.panel;

import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.UriPermission;
import android.net.Uri;
import android.provider.DocumentsContract;
import java.io.IOException;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.locks.ReentrantLock;
import java.util.function.BooleanSupplier;

/** Each process owns its preferences and grants. Directory synchronization never reads another UID's files. */
final class ExportSettings {
    static final ReentrantLock LOCK=new ReentrantLock();
    private static final String PREFS="export_destination_v1",TREE="tree",LABEL="label",READY="host_direct_ready",
            APPLIED="applied_tree_v2",APPLIED_REV="applied_revision_v2",RETIRED="retired_trees_v2",
            REV="draft_revision_v2",EPOCH="draft_epoch_v2",SOURCE_REV="source_revision_v2",SOURCE_EPOCH="source_epoch_v2",
            OWNED="owned_grants_v2";
    private ExportSettings() {}
    private static SharedPreferences prefs(Context c){return c.getSharedPreferences(PREFS,Context.MODE_PRIVATE);}
    static Uri tree(Context c){String value=prefs(c).getString(TREE,"");return value.isEmpty()?null:Uri.parse(value);}
    static String description(Context c){return prefs(c).getString(LABEL,"系统 Download / 番茄下载面板（默认）");}
    private static String key(Uri uri){return uri==null?"DEFAULT":uri.toString();}
    static long revision(Context c){return prefs(c).getLong(REV,0);}
    static String epoch(Context c) throws IOException {
        String value=prefs(c).getString(EPOCH,"");
        if(value.isEmpty()){
            value=UUID.randomUUID().toString();
            if(!prefs(c).edit().putString(EPOCH,value).commit())throw new IOException("目录同步标识未保存，请重试");
        }
        return value;
    }
    static boolean isDraft(Context c,Uri uri,String epoch,long revision){
        return key(tree(c)).equals(key(uri))&&revision(c)==revision&&epoch.equals(prefs(c).getString(EPOCH,""));
    }
    static boolean hostReady(Context c){return prefs(c).getBoolean(READY,false);}
    static void requireHostReady(Context c) throws IOException {
        if(!hostReady(c))throw new IOException("首次使用新版，请在独立App点一次“应用目录并打开番茄”；确认后导出不再需要打开App");
    }
    static String syncDescription(Context c){
        return key(tree(c)).equals(prefs(c).getString(APPLIED,""))&&revision(c)==prefs(c).getLong(APPLIED_REV,-1)
                ?"上次已收到番茄确认；后续导出无需打开此App。"
                :"此处为待应用设置，请点击下方按钮；超时仅表示未收到确认。";
    }
    static boolean hasWriteGrant(Context c,Uri uri){return (grantModes(c,uri)&Intent.FLAG_GRANT_WRITE_URI_PERMISSION)!=0;}
    static int grantModes(Context c,Uri uri){
        for(UriPermission grant:c.getContentResolver().getPersistedUriPermissions())if(uri.equals(grant.getUri()))
            return (grant.isReadPermission()?Intent.FLAG_GRANT_READ_URI_PERMISSION:0)
                    |(grant.isWritePermission()?Intent.FLAG_GRANT_WRITE_URI_PERMISSION:0);
        return 0;
    }
    static void selectDraft(Context c,Uri uri,int flags) throws Exception {
        LOCK.lock();try{save(c,uri,flags,false,null,0,()->true);}finally{LOCK.unlock();}
    }
    static void resetDraft(Context c) throws Exception {
        LOCK.lock();try{save(c,null,0,false,null,0,()->true);}finally{LOCK.unlock();}
    }
    // Caller holds LOCK, excluding the entire create/write/publish/discard interval of every export.
    static void applyHost(Context c,Uri uri,int flags,String epoch,long revision,BooleanSupplier valid) throws Exception {
        save(c,uri,flags,true,epoch,revision,valid);
    }
    private static void check(BooleanSupplier valid) throws IOException {
        if(!valid.getAsBoolean())throw new IOException("本次同步已超时，未确认应用，请重新应用");
    }
    private static void save(Context c,Uri uri,int offeredFlags,boolean host,String sourceEpoch,long sourceRevision,BooleanSupplier valid) throws Exception {
        SharedPreferences p=prefs(c);
        Uri previous=tree(c);String oldLabel=description(c);boolean oldReady=hostReady(c);
        long oldRevision=revision(c),oldSourceRevision=p.getLong(SOURCE_REV,-1);
        String oldSourceEpoch=p.getString(SOURCE_EPOCH,"");
        int addedModes=0;
        Set<String> oldRetired=new HashSet<>(p.getStringSet(RETIRED,new HashSet<>())),retired=new HashSet<>(oldRetired);
        if(host&&sourceEpoch.equals(oldSourceEpoch)&&(sourceRevision<oldSourceRevision
                ||sourceRevision==oldSourceRevision&&!key(previous).equals(key(uri))))
            throw new IOException("已忽略旧目录请求，请应用最新设置");
        check(valid);
        String label="系统 Download / 番茄下载面板（默认）";
        if(uri!=null){
            if(!"content".equals(uri.getScheme())||!DocumentsContract.isTreeUri(uri))throw new IOException("请选择一个文件夹");
            int flags=offeredFlags&(Intent.FLAG_GRANT_READ_URI_PERMISSION|Intent.FLAG_GRANT_WRITE_URI_PERMISSION);
            if((flags&Intent.FLAG_GRANT_WRITE_URI_PERMISSION)==0)throw new IOException("所选目录未授予写入权限，请重新选择");
            int before=grantModes(c,uri);
            check(valid);
            c.getContentResolver().takePersistableUriPermission(uri,flags);
            int after=grantModes(c,uri);addedModes=after&~before;
            if(host&&addedModes!=0)trackModes(c,uri,addedModes);
            if((after&Intent.FLAG_GRANT_WRITE_URI_PERMISSION)==0)throw new IOException("目录持久授权未保存，请重新选择后应用");
            String id=DocumentsContract.getTreeDocumentId(uri);
            label=id.startsWith("primary:")?"内部存储 / "+id.substring(8):id.replace(':','/');
            if(label.trim().isEmpty())label="已选择的文件夹";
        }
        if(!host&&previous!=null&&!previous.equals(uri))retired.add(previous.toString());
        if(uri!=null)retired.remove(uri.toString());
        check(valid);
        SharedPreferences.Editor edit=p.edit();
        if(uri==null)edit.remove(TREE).remove(LABEL);else edit.putString(TREE,uri.toString()).putString(LABEL,label);
        if(host){
            edit.putBoolean(READY,true).putString(SOURCE_EPOCH,sourceEpoch).putLong(SOURCE_REV,sourceRevision);
        }else{
            if(oldRevision==Long.MAX_VALUE)throw new IOException("目录版本已超出范围，请保留当前设置");
            edit.putStringSet(RETIRED,retired).putLong(REV,oldRevision+1);
        }
        check(valid);
        if(!edit.commit()){
            SharedPreferences.Editor rollback=p.edit();
            if(previous==null)rollback.remove(TREE).remove(LABEL);else rollback.putString(TREE,previous.toString()).putString(LABEL,oldLabel);
            rollback.putBoolean(READY,oldReady).putStringSet(RETIRED,oldRetired).putLong(REV,oldRevision)
                    .putString(SOURCE_EPOCH,oldSourceEpoch).putLong(SOURCE_REV,oldSourceRevision).commit();
            throw new IOException("目录设置保存未确认，请重试；没有撤销旧目录授权");
        }
        if(host)cleanupOwned(c,uri); // Only feature-added permission bits; never all host grants.
    }
    static boolean acknowledgeDraft(Context c,Uri applied,String epoch,long revision,BooleanSupplier valid) throws IOException {
        if(!valid.getAsBoolean()||!isDraft(c,applied,epoch,revision))return false;
        SharedPreferences p=prefs(c);
        if(!p.edit().putString(APPLIED,key(applied)).putLong(APPLIED_REV,revision).commit())
            throw new IOException("番茄已确认，但本App回执未保存；可重新应用");
        Set<String> remaining=new HashSet<>(p.getStringSet(RETIRED,new HashSet<>()));
        for(String value:new HashSet<>(remaining)){
            if(!valid.getAsBoolean())break;
            if(value.equals(key(applied)))continue;
            if(releaseModes(c,Uri.parse(value),3))remaining.remove(value);
        }
        p.edit().putStringSet(RETIRED,remaining).commit();
        return true;
    }
    private static void trackModes(Context c,Uri uri,int added) throws IOException {
        SharedPreferences p=prefs(c);
        Set<String> original=new HashSet<>(p.getStringSet(OWNED,new HashSet<>())),next=new HashSet<>(original);
        int modes=added;
        for(String entry:original)if(entry.length()>2&&entry.substring(2).equals(uri.toString())){
            modes|=entry.charAt(0)-'0';next.remove(entry);
        }
        next.add(modes+"|"+uri);
        if(!p.edit().putStringSet(OWNED,next).commit()){
            releaseModes(c,uri,added);p.edit().putStringSet(OWNED,original).commit();
            throw new IOException("目录权限记录未保存，请重试；原目录保持");
        }
    }
    private static void cleanupOwned(Context c,Uri active){
        SharedPreferences p=prefs(c);
        Set<String> remaining=new HashSet<>(p.getStringSet(OWNED,new HashSet<>()));
        for(String entry:new HashSet<>(remaining)){
            if(entry.length()<3||entry.charAt(1)!='|')continue;
            int modes=entry.charAt(0)-'0';String value=entry.substring(2);
            if(modes<1||modes>3||value.equals(key(active)))continue;
            // Remove the claim before release: a failed journal write must not revoke a later unrelated grant.
            Set<String> next=new HashSet<>(remaining);next.remove(entry);
            if(!p.edit().putStringSet(OWNED,next).commit()){
                p.edit().putStringSet(OWNED,remaining).commit();continue;
            }
            if(releaseModes(c,Uri.parse(value),modes))remaining=next;
            else p.edit().putStringSet(OWNED,remaining).commit(); // Retain failed releases for the next successful apply.
        }
    }
    private static boolean releaseModes(Context c,Uri uri,int ownedModes){
        try{
            int flags=ownedModes&grantModes(c,uri);
            if(flags!=0)c.getContentResolver().releasePersistableUriPermission(uri,flags);
            return true;
        }catch(Exception ignored){return false;}
    }
}
