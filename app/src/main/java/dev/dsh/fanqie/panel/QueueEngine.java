package dev.dsh.fanqie.panel;

import android.content.Context;
import android.util.AtomicFile;
import org.json.JSONArray;
import org.json.JSONObject;
import java.io.*;
import java.lang.ref.WeakReference;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.*;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;

/** Module-owned queue. All disk/network work is serialized off the UI thread. */
public final class QueueEngine {
    private static final int MAX_TOTAL_PARTS = 20000;
    private static final int CHECKPOINT_EVENTS = 25;
    private static final long CHECKPOINT_NS = 5_000_000_000L;
    private static final long MIN_REQUEST_INTERVAL_NS = 50_000_000L;
    private static QueueEngine instance;
    public static synchronized QueueEngine get(Context c) {
        if (instance == null) instance = new QueueEngine(c.getApplicationContext());
        return instance;
    }
    static final class Part {
        String id, title, state = "pending", error = "";
        int order;
        JSONObject json() throws Exception {
            return new JSONObject().put("id", id).put("title", title).put("state", state)
                .put("error", error).put("order", order);
        }
    }
    static final class Job {
        String key, bookId, title, author, state = "paused", note = "", exportUri = "";
        boolean wanted, deleting, resumeOnReturn, exporting;
        String exportState="", exportNote=""; // Session-only UI state; never replay work after a process restart.
        long revision;
        // Process-local successful chapter timings, never persisted or used for queue decisions.
        long requestNanos, saveNanos, waitNanos;
        int timedParts;
        int success, failed, cursor;
        final List<Part> parts = new ArrayList<>();
    }
    public static final class ViewState {
        public final String key, bookId, title, state, note, exportUri, exportState, exportNote, timing;
        public final boolean exporting;
        public final int success, failed, total, processed;
        ViewState(Job j) {
            key=j.key; bookId=j.bookId; title=j.title; state=j.state; note=j.note; exportUri=j.exportUri;
            exporting=j.exporting;exportState=j.exportState;exportNote=j.exportNote;
            success=j.success; failed=j.failed; total=j.parts.size(); processed=success+failed;
            timing=j.timedParts==0?"本进程尚无成功章节的耗时记录。"
                    :"本进程成功保存 "+j.timedParts+" 章，平均每章：\n获取及解析 "+(j.requestNanos/j.timedParts/1_000_000L)
                    +" 毫秒 · 正文及进度保存 "+(j.saveNanos/j.timedParts/1_000_000L)
                    +" 毫秒 · 限速等待 "+(j.waitNanos/j.timedParts/1_000_000L)
                    +" 毫秒\n仅统计本进程成功章节，不含排队、失败请求和队列快照开销；不是纯网络测速。";
        }
    }
    public interface Callback { void done(String text); }
    private final Context context;
    private final File root;
    private final ProgressJournal journal;
    // These checkpoint/rate values belong exclusively to the single IO executor.
    private long progressSequence;
    private int journalEvents;
    private long checkpointNanos = System.nanoTime(), nextRequestNanos;
    private final Object lock = new Object();
    private final LinkedHashMap<String, Job> jobs = new LinkedHashMap<>();
    private final ExecutorService io = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r,"FanqiePanel-IO"); t.setDaemon(true); return t;
    });
    private final AtomicBoolean pumping = new AtomicBoolean();
    private volatile WeakReference<Object> client = new WeakReference<>(null);
    private volatile String activeBook = "";
    private volatile boolean readerVisible;
    private volatile String globalNote = "正在读取本地任务…";
    private boolean exportActive; // Guarded by lock, including the period before the worker starts.
    private volatile boolean storageReady;

    private QueueEngine(Context c) {
        context=c;
        root=new File(c.getFilesDir(), "dsh_fanqie_panel_v1");
        journal=new ProgressJournal(new File(root,"progress.jsonl"));
        io.execute(() -> {
            try { load(); storageReady=true; globalNote=""; }
            catch(Exception e) { globalNote="队列读取失败；未覆盖原数据："+e.getClass().getSimpleName(); }
        });
    }
    public String globalNote() { return globalNote; }
    public List<ViewState> views() {
        synchronized(lock) {
            List<ViewState> out=new ArrayList<>();
            for(Job j:jobs.values()) out.add(new ViewState(j));
            return out;
        }
    }
    public void attach(Object c,String bookId) {
        synchronized(lock){
            client=new WeakReference<>(c);activeBook=bookId;readerVisible=true;
            for(Job j:jobs.values()){
                if(j.wanted&&!j.bookId.equals(bookId))pauseForReturn(j);
                if(storageReady&&j.resumeOnReturn&&!j.deleting&&j.bookId.equals(bookId)){
                    j.resumeOnReturn=false;j.wanted=true;j.revision++;j.state="queued";
                    j.note="已返回本书，自动继续未完成章节";
                }
            }
        }
        kick();
    }
    private void pauseForReturn(Job j){
        j.wanted=false;j.resumeOnReturn=storageReady&&!j.deleting;j.revision++;j.state="paused";
        j.note=j.resumeOnReturn?"已离开阅读页，返回本书后自动继续":"本地保存未就绪，已停止请求";
    }
    public void leave() {
        synchronized(lock) {
            readerVisible=false;client.clear();activeBook="";
            for(Job j:jobs.values())if(j.wanted)pauseForReturn(j);
        }
        persistLater();
    }
    public void importBook(ReaderBridge.Snapshot s, List<ReaderBridge.ChapterRef> selected, Callback cb) {
        // Do not retain Snapshot.client in any queued Runnable.
        final String id=s.bookId,title=s.title,author=s.author;
        try{
            synchronized(lock){Job currentJob=jobs.get(key(id));if(currentJob!=null&&currentJob.deleting){cb.done("正在删除这本书，请稍后重新导入");return;}}
        }catch(Exception e){cb.done("书籍标识无效，无法导入");return;}
        final List<ReaderBridge.ChapterRef> chosen=new ArrayList<>(selected);
        final Map<String,Integer> order=new HashMap<>();
        for(int i=0;i<s.chapters.size();i++) order.put(s.chapters.get(i).id,i);
        io.execute(() -> {
            try {
                if(!storageReady) throw new LocalError("本地队列未能安全读取，已停止写入；请先保留原数据");
                if(chosen.isEmpty()) throw new LocalError("没有可导入章节");
                synchronized(lock) {
                    String key=key(id);
                    Job j=jobs.get(key);
                    if(j!=null&&j.deleting)throw new LocalError("正在删除这本书的任务，请删除完成后重新导入");
                    if(j==null && jobs.size()>=30) throw new LocalError("队列最多保留30本书；已保留原有任务");
                    int count=0;for(Job old:jobs.values())count+=old.parts.size();
                    Set<String> existing=new HashSet<>();if(j!=null)for(Part p:j.parts)existing.add(p.id);
                    Set<String> incoming=new HashSet<>(existing);
                    int added=0;for(ReaderBridge.ChapterRef ref:chosen)if(incoming.add(ref.id))added++;
                    if(count+added>MAX_TOTAL_PARTS)throw new LocalError("全部任务合计最多20000章；已保留原有任务，请缩小导入范围");
                    if(j==null) {j=new Job();j.key=key;j.bookId=id;j.title=title;j.author=author;jobs.put(key,j);}
                    for(ReaderBridge.ChapterRef ref:chosen) if(existing.add(ref.id)) {
                        Part p=new Part();p.id=ref.id;p.title=ref.title;p.order=order.getOrDefault(ref.id,Integer.MAX_VALUE);j.parts.add(p);
                    }
                    for(Part p:j.parts) if(order.containsKey(p.id)) p.order=order.get(p.id);
                    j.parts.sort(Comparator.comparingInt(p->p.order));
                    recount(j);
                    j.title=title;j.author=author;j.wanted=true;j.resumeOnReturn=false;j.revision++;j.state="queued";j.note="只处理已导入目录中的章节";
                }
                persist();cb.done("已导入，正在排队");kick();
            } catch(Exception e) {if(e instanceof SaveError)halt(e);cb.done("导入失败："+safeError(e));}
        });
    }
    public void command(String key,String command) {
        synchronized(lock) {
            Job j=jobs.get(key);if(j==null||j.deleting)return;
            j.resumeOnReturn=false;if(!storageReady)return;
            j.revision++;
            if("pause".equals(command)) {j.wanted=false;j.state="paused";j.note="已暂停；正在获取的章节会等待原请求结束";}
            else if("cancel".equals(command)) {j.wanted=false;j.state="cancelled";j.note="已取消，保留已成功章节，可导出或继续";}
            else {
                if("retry".equals(command)) {
                    for(Part p:j.parts) if("failed".equals(p.state)){p.state="pending";p.error="";}
                    recount(j);
                }
                j.wanted=true;j.state="queued";j.note="等待当前阅读会话";
            }
        }
        persistLater();kick();
    }
    public void delete(String key,boolean clearCache,Callback cb) {
        final Job target;
        synchronized(lock){
            target=jobs.get(key);
            if(target==null){cb.done("任务已不存在");return;}
            if(target.deleting){cb.done("正在删除，请稍候");return;}
            target.resumeOnReturn=false;
            if(!storageReady){cb.done("本地队列未就绪，任务和缓存保留；请重启番茄后重试");return;}
            target.wanted=false;target.deleting=true;target.revision++;
            target.state="deleting";target.note="已停止后续请求，等待当前工作结束并保存删除结果…";
        }
        // A network call already in flight cannot be forcibly cancelled. This turn runs after it exits.
        io.execute(()->{
            try{
                if(!storageReady)throw new LocalError("本地保存已停止，无法确认删除");
                persistSnapshot(target.key);
            }catch(Exception e){
                synchronized(lock){
                    target.deleting=false;target.state="paused";
                    target.note="未能确认删除，任务和缓存保留；请重启番茄后检查";
                }
                if(e instanceof SaveError)halt(e);
                cb.done("未能确认删除，缓存已保留："+safeError(e));return;
            }
            // Only a synchronized, read-back-verified snapshot permits the visible removal.
            synchronized(lock){if(jobs.get(key)==target)jobs.remove(key);}
            String message="任务已删除";
            try{journal.reset();journalEvents=0;checkpointNanos=System.nanoTime();}
            catch(Exception e){halt(new SaveError(e));message+="；删除结果已保存，日志整理失败，队列已停止，请重启番茄";}
            if(clearCache){
                try{clearTaskCache(target);message+="；章节缓存已清理";}
                catch(Exception e){message+="；章节缓存未完全清理，残留已保留（"+e.getClass().getSimpleName()+"）";}
            }else message+="；章节缓存已保留";
            cb.done(message+"，已导出的TXT保留");
        });
    }
    private void clearTaskCache(Job task) throws Exception {
        // Never traverse folders or follow links; a task owns only SHA-256 chapter files here.
        if(task.key==null||!task.key.matches("[0-9a-f]{64}")||!task.key.equals(key(task.bookId)))
            throw new IOException("task ownership");
        File expectedRoot=new File(context.getFilesDir().getCanonicalFile(),"dsh_fanqie_panel_v1");
        if(!root.getCanonicalFile().equals(expectedRoot)
                ||java.nio.file.Files.isSymbolicLink(root.toPath()))throw new IOException("cache root");
        File dir=new File(expectedRoot,task.key);
        if(!dir.getCanonicalFile().equals(dir)||!root.getCanonicalFile().equals(dir.getParentFile())
                ||java.nio.file.Files.isSymbolicLink(dir.toPath()))throw new IOException("task path");
        if(!dir.exists())return;
        if(!dir.isDirectory())throw new IOException("task directory");
        File[] entries=dir.listFiles();if(entries==null)throw new IOException("task listing");
        // Validate the entire flat directory before deleting even one entry.
        for(File f:entries){
            if(!f.getName().matches("[0-9a-f]{64}\\.txt(?:\\.bak|\\.new)?")
                    ||!f.getCanonicalFile().equals(f.getAbsoluteFile())
                    ||!dir.equals(f.getCanonicalFile().getParentFile())
                    ||java.nio.file.Files.isSymbolicLink(f.toPath())||!f.isFile())throw new IOException("cache entry");
        }
        for(File f:entries){
            if(!f.getCanonicalFile().equals(f.getAbsoluteFile())||java.nio.file.Files.isSymbolicLink(f.toPath())
                    ||!f.isFile())throw new IOException("cache entry changed");
            if(!f.delete())throw new IOException("cache delete");
        }
        if(!dir.getCanonicalFile().equals(dir)||java.nio.file.Files.isSymbolicLink(dir.toPath())
                ||!dir.delete())throw new IOException("task directory delete");
    }
    private void persistLater() { io.execute(() -> {try{persist();}catch(Exception e){halt(e);}}); }
    private void halt(Throwable error) {
        if(error instanceof SaveError)storageReady=false;
        globalNote="队列已停止："+safeError(error);
        synchronized(lock){for(Job j:jobs.values()){
            boolean active=j.wanted||j.resumeOnReturn;j.resumeOnReturn=false;
            if(active&&!j.deleting){j.wanted=false;j.revision++;j.state="error";j.note=globalNote;}
        }}
    }
    private void kick() {
        if(!pumping.compareAndSet(false,true))return;
        io.execute(() -> {
            try { drain(); }
            catch(Throwable e) {if(e instanceof InterruptedException)Thread.currentThread().interrupt();halt(e);}
            finally {
                pumping.set(false);
                boolean again=false;
                // Also schedule the last completion transition when no pending chapter remains.
                synchronized(lock){if(storageReady&&readerVisible)for(Job j:jobs.values())if(j.wanted&&j.bookId.equals(activeBook)){again=true;break;}}
                if(again)kick();
            }
        });
    }
    private void drain() throws Exception {
        if(!storageReady)return;
        Job selected=null;Part next=null;long revision=0;
        synchronized(lock) {
            for(Job j:jobs.values()) if(j.wanted) {
                if(!readerVisible || !j.bookId.equals(activeBook)) {j.state="waiting";j.note="请打开这本书的阅读页后继续";continue;}
                while(j.cursor<j.parts.size()&&!"pending".equals(j.parts.get(j.cursor).state))j.cursor++;
                if(j.cursor<j.parts.size()) {
                    selected=j;next=j.parts.get(j.cursor);j.state="running";
                    j.note="正在获取："+next.title;revision=j.revision;break;
                }
                j.wanted=false;j.resumeOnReturn=false;
                j.state=j.failed>0?"partial":"done";j.note=j.failed>0?"部分章节失败，可查看明细并手动重试":"导入范围全部成功，可导出TXT";
            }
        }
        if(selected==null){persist();return;}
        long waitStarted=System.nanoTime();
        waitForRequestSlot();
        long waitedNanos=System.nanoTime()-waitStarted;
        synchronized(lock){if(selected.revision!=revision||!selected.wanted||!readerVisible||!selected.bookId.equals(activeBook))return;}
        Object current=client.get();
        if(current==null || !ReaderBridge.matches(current,selected.bookId)) {
            synchronized(lock){
                if(selected.deleting||selected.revision!=revision)return;
                selected.wanted=false;selected.resumeOnReturn=false;selected.state="paused";selected.note="阅读会话已失效，请重新打开此书";
            }
            persist();return;
        }
        try {
            long requestStarted=System.nanoTime();
            String text=ReaderBridge.loadText(current,selected.bookId,next.id);
            long requestedNanos=System.nanoTime()-requestStarted;
            synchronized(lock) {
                if(selected.revision!=revision||!selected.wanted||!readerVisible||client.get()!=current||!selected.bookId.equals(activeBook))return;
            }
            // Success becomes visible only after both the exact body and its small journal record are durable.
            long saveStarted=System.nanoTime();
            saveChapter(selected,next,text);
            synchronized(lock){if(selected.deleting||selected.revision!=revision)return;}
            recordProgress(selected,next,"ok","");
            long savedNanos=System.nanoTime()-saveStarted;
            synchronized(lock) {
                if(selected.deleting)return;
                if(!"ok".equals(next.state)) {
                    if("failed".equals(next.state))selected.failed--;
                    next.state="ok";next.error="";selected.success++;
                    selected.requestNanos+=requestedNanos;selected.saveNanos+=savedNanos;
                    selected.waitNanos+=waitedNanos;selected.timedParts++;
                }
            }
        } catch(SaveError e) {
            throw e; // Storage errors stop all requests; never masquerade as a host chapter denial.
        } catch(Exception e) {
            String error=safeError(e);boolean active;
            synchronized(lock){
                active=selected.revision==revision&&selected.wanted;
                if(active){
                    // Stop before journal I/O: a simultaneous leave/return cannot re-enable this failed request.
                    if(!"failed".equals(next.state))selected.failed++;
                    next.state="failed";next.error=error;selected.wanted=false;selected.resumeOnReturn=false;selected.state="partial";
                    selected.note="章节获取失败，已停止自动请求："+next.title+" · "+error;
                }
            }
            if(active){recordProgress(selected,next,"failed",error);persist();}
            return;
        } finally {current=null;}
        if(journalEvents>=CHECKPOINT_EVENTS||System.nanoTime()-checkpointNanos>=CHECKPOINT_NS)persist();
        // One chapter per executor turn: queued pause/import/export work is no longer starved by a whole book.
    }
    private void waitForRequestSlot() throws InterruptedException {
        if(Thread.currentThread().isInterrupted())throw new InterruptedException();
        long wait=nextRequestNanos-System.nanoTime();
        while(wait>0){Thread.sleep(wait/1_000_000L,(int)(wait%1_000_000L));wait=nextRequestNanos-System.nanoTime();}
        // Rate-limit starts, not an extra sleep after every response. Slow requests incur no added delay.
        nextRequestNanos=System.nanoTime()+MIN_REQUEST_INTERVAL_NS;
    }
    private void saveChapter(Job job,Part part,String text) throws SaveError {
        AtomicFile atomic=null;FileOutputStream stream=null;
        try {
            File dir=new File(root,job.key);if(!dir.isDirectory()&&!dir.mkdirs())throw new IOException("task directory");
            atomic=new AtomicFile(new File(dir,key(part.id)+".txt"));
            byte[] bytes=text.getBytes(StandardCharsets.UTF_8);
            stream=atomic.startWrite();stream.write(bytes);stream.getFD().sync();atomic.finishWrite(stream);stream=null;
            if(!Arrays.equals(bytes,atomic.readFully()))throw new IOException("chapter commit mismatch");
        } catch(Exception e){if(atomic!=null&&stream!=null)atomic.failWrite(stream);storageReady=false;throw new SaveError(e);}
    }
    private void recordProgress(Job job,Part part,String state,String error) throws SaveError {
        try {
            long sequence=progressSequence+1;
            journal.append(new ProgressJournal.Entry(sequence,job.key,part.id,state,error));
            progressSequence=sequence;journalEvents++;
        } catch(Exception e){storageReady=false;throw new SaveError(e);}
    }
    public boolean export(String key,android.app.Activity activity,Callback cb) {
        final Job target;
        synchronized(lock){
            target=jobs.get(key);
            if(target==null){cb.done("任务不存在");return false;}
            if(target.deleting){cb.done("正在删除此任务，请稍候");return false;}
            if(exportActive){cb.done("已有TXT正在导出，请等待完成");return false;}
            if(target.wanted){cb.done("请先暂停，再导出当前成功章节");return false;}
            if(target.success==0){cb.done("没有成功章节，不能导出");return false;}
            exportActive=true;target.exporting=true;target.exportState="preparing";
            target.exportNote="正在准备TXT，请等待导出结果…";
        }
        final WeakReference<android.app.Activity> owner=new WeakReference<>(activity);
        io.execute(() -> {
            String outcome="导出已中断，请重试";boolean saved=false;
            try {
                List<Part> parts=new ArrayList<>();
                synchronized(lock){
                    if(jobs.get(key)!=target||target.deleting)throw new LocalError("任务正在删除，未开始导出");
                    for(Part p:target.parts){Part copy=new Part();copy.id=p.id;copy.title=p.title;copy.state=p.state;copy.error=p.error;copy.order=p.order;parts.add(copy);}
                }
                int ok=0;for(Part p:parts)if("ok".equals(p.state))ok++;
                if(ok==0)throw new LocalError("没有成功章节，不能导出");
                String filename=target.title+(ok<parts.size()?"_部分章节":"")+"_"+System.currentTimeMillis()+".txt";
                final int count=ok;
                android.app.Activity reader=owner.get();
                if(reader==null)throw new LocalError("阅读页已关闭，请返回后重新导出");
                String uri=TxtExporter.save(reader,filename,writer -> {
                    synchronized(lock){target.exportState="writing";target.exportNote="正在写入TXT，请等待完成确认…";}
                    writer.write(target.title+"\n"+target.author+"\n\n");
                    writer.write("导入范围："+parts.size()+"章；成功保存："+count+"章。未成功章节不属于完整正文。\n\n");
                    for(Part p:parts) {
                        writer.write(p.title+"\n\n");
                        if(!"ok".equals(p.state)){writer.write("【此章未成功保存】\n\n");continue;}
                        File f=new File(new File(root,target.key),key(p.id)+".txt");
                        try(Reader in=new InputStreamReader(new FileInputStream(f),StandardCharsets.UTF_8)) {
                            char[] buf=new char[8192];int n;while((n=in.read(buf))!=-1)writer.write(buf,0,n);
                        }
                        writer.write("\n\n");
                    }
                });
                saved=true;
                synchronized(lock){target.exportUri=uri;}
                try{
                    if(!storageReady)throw new LocalError("队列记录已停止写入");
                    persist();outcome="导出完成：TXT已保存到所设目录（未自选时使用默认目录）";
                }catch(Exception e){if(e instanceof SaveError)halt(e);outcome="TXT已保存，但队列记录未能保存，请保留文件并重启番茄";}
            } catch(Exception e) {if(e instanceof SaveError)halt(e);outcome="导出失败："+safeError(e);}
            finally{
                synchronized(lock){
                    target.exporting=false;exportActive=false;
                    target.exportState=saved?"done":"error";target.exportNote=outcome;
                }
            }
            cb.done(outcome);
        });
        return true;
    }
    public String failures(String key) {
        synchronized(lock){Job j=jobs.get(key);if(j==null)return"任务不存在";StringBuilder b=new StringBuilder();
            for(Part p:j.parts)if("failed".equals(p.state))b.append(p.title).append("：").append(p.error).append('\n');
            return b.length()==0?"暂无失败章节":b.toString();}
    }
    private void load() throws Exception {
        File f=new File(root,"queue.json");AtomicFile atomic=new AtomicFile(f);
        if(!f.exists() && !new File(f.getPath()+".bak").exists()){
            if(new File(root,"progress.jsonl").length()>0)throw new LocalError("缺少队列快照，已保留进度日志并停止恢复");
            return;
        }
        JSONObject doc=new JSONObject(new String(atomic.readFully(),StandardCharsets.UTF_8));
        if(doc.getInt("schema")!=1)throw new LocalError("不支持的队列版本");
        final long snapshotSequence=doc.optLong("progressSequence",0);
        if(snapshotSequence<0)throw new LocalError("进度序号损坏");
        JSONArray list=doc.getJSONArray("jobs");if(list.length()>30)throw new LocalError("队列损坏");
        LinkedHashMap<String,Job> loaded=new LinkedHashMap<>();
        Map<String,Map<String,Part>> index=new HashMap<>();
        int totalParts=0;
        for(int i=0;i<list.length();i++){
            JSONObject v=list.getJSONObject(i);Job j=new Job();j.bookId=v.getString("bookId");j.key=key(j.bookId);
            if(loaded.containsKey(j.key))throw new LocalError("队列中有重复书籍");
            j.title=v.getString("title");j.author=v.optString("author");j.exportUri=v.optString("exportUri");j.state="paused";j.note="已恢复本地队列，请在对应阅读页继续";
            JSONArray ps=v.getJSONArray("parts");totalParts+=ps.length();
            if(totalParts>MAX_TOTAL_PARTS)throw new LocalError("本地任务超过总章节上限，已停止载入并保留原数据");
            Map<String,Part> byId=new HashMap<>();
            for(int k=0;k<ps.length();k++){
                JSONObject p=ps.getJSONObject(k);Part part=new Part();part.id=p.getString("id");part.title=p.getString("title");part.order=p.optInt("order",k);part.state=p.optString("state","pending");part.error=p.optString("error");
                if(!"ok".equals(part.state)&&!"failed".equals(part.state)&&!"pending".equals(part.state))throw new LocalError("章节进度损坏");
                if("ok".equals(part.state)&&!chapterAvailable(j,part))part.state="pending";
                if(byId.put(part.id,part)!=null)throw new LocalError("队列中有重复章节");
                j.parts.add(part);
            }
            loaded.put(j.key,j);index.put(j.key,byId);
        }
        progressSequence=journal.replay(snapshotSequence,entry->{
            Job j=loaded.get(entry.bookKey);Map<String,Part> byId=index.get(entry.bookKey);
            Part p=byId==null?null:byId.get(entry.chapterId);
            if(j==null||p==null)throw new LocalError("进度日志与队列目录不一致，已保留原数据");
            p.state="ok".equals(entry.state)&&!chapterAvailable(j,p)?"pending":entry.state;
            p.error="failed".equals(p.state)?entry.error:"";
        });
        journalEvents=(int)Math.min(CHECKPOINT_EVENTS,progressSequence-snapshotSequence);
        checkpointNanos=System.nanoTime();
        for(Job j:loaded.values()) {
            recount(j);
            if(!j.parts.isEmpty()&&j.success==j.parts.size()){j.state="done";j.note="已恢复已完成任务，可导出TXT";}
        }
        synchronized(lock){jobs.putAll(loaded);}
    }
    private boolean chapterAvailable(Job job,Part part) throws Exception {
        File f=new File(new File(root,job.key),key(part.id)+".txt");
        // Android versions using AtomicFile's .bak scheme need the normal recovery before counting a body.
        if(new File(f.getPath()+".bak").isFile())try(FileInputStream in=new AtomicFile(f).openRead()) {if(in.getChannel().size()==0)return false;}
        return f.isFile()&&f.length()>0;
    }
    private void persist() throws Exception {
        if(!storageReady)return; // A corrupt queue must never be silently replaced.
        persistSnapshot(null);
        try{journal.reset();journalEvents=0;checkpointNanos=System.nanoTime();}
        catch(Exception e){storageReady=false;throw new SaveError(e);}
    }
    private void persistSnapshot(String excludedKey) throws Exception {
        if(!storageReady)throw new LocalError("本地队列已停止写入");
        List<Job> snapshot=new ArrayList<>();
        synchronized(lock){for(Job j:jobs.values()){
            if(j.key.equals(excludedKey))continue;
            Job copy=new Job();copy.bookId=j.bookId;copy.title=j.title;copy.author=j.author;copy.exportUri=j.exportUri;
            for(Part p:j.parts){Part part=new Part();part.id=p.id;part.title=p.title;part.state=p.state;part.error=p.error;part.order=p.order;copy.parts.add(part);}
            snapshot.add(copy);
        }}
        JSONObject doc=new JSONObject().put("schema",1).put("progressSequence",progressSequence);JSONArray list=new JSONArray();
        // Build JSON off-lock so main-thread queue controls do not wait on serialization.
        for(Job j:snapshot){
            JSONArray parts=new JSONArray();for(Part p:j.parts)parts.put(p.json());
            list.put(new JSONObject().put("bookId",j.bookId).put("title",j.title).put("author",j.author).put("exportUri",j.exportUri).put("parts",parts));
        }
        doc.put("jobs",list);
        AtomicFile atomic=new AtomicFile(new File(root,"queue.json"));FileOutputStream out=null;
        try {
            if(!root.isDirectory()&&!root.mkdirs())throw new IOException("queue directory");
            byte[] bytes=doc.toString().getBytes(StandardCharsets.UTF_8);
            out=atomic.startWrite();out.write(bytes);out.getFD().sync();atomic.finishWrite(out);out=null;
            if(!Arrays.equals(bytes,atomic.readFully()))throw new IOException("queue commit mismatch");
            // Old journal records at or below this snapshot's sequence are skipped on replay.
        } catch(Exception e){if(out!=null)atomic.failWrite(out);storageReady=false;throw new SaveError(e);}
    }
    private static void recount(Job j) {
        j.success=0;j.failed=0;j.cursor=0;
        for(Part p:j.parts){if("ok".equals(p.state))j.success++;else if("failed".equals(p.state))j.failed++;}
    }
    private static String key(String id) throws Exception {
        byte[] bytes=MessageDigest.getInstance("SHA-256").digest(id.getBytes(StandardCharsets.UTF_8));
        char[] hex=new char[bytes.length*2];String digits="0123456789abcdef";
        for(int i=0;i<bytes.length;i++){int b=bytes[i]&255;hex[2*i]=digits.charAt(b>>>4);hex[2*i+1]=digits.charAt(b&15);}
        return new String(hex); // Same lowercase SHA-256 paths without 32 String.format allocations per call.
    }
    static final class SaveError extends IOException { SaveError(Throwable cause){super("本地正文或进度保存失败；已停止请求，请保留原数据并重启宿主",cause);} }
    static final class LocalError extends IOException { LocalError(String message){super(message);} }
    private static String safeError(Throwable e) {
        // Host exceptions can contain tokens/URLs. Persist a type, never raw response text.
        if(e instanceof LocalError || e instanceof SaveError || e instanceof ReaderBridge.ReadException || e instanceof TxtExporter.ExportError)return e.getMessage()==null?"处理失败":e.getMessage();
        return e.getClass().getSimpleName();
    }
}
