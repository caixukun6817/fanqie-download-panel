package dev.dsh.fanqie.panel;

import android.app.Activity;
import android.os.Looper;

import java.lang.reflect.Field;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.TimeUnit;

/** Reflection adapter for the locally examined APKs; exact profiles live in HostCompatibility. */
public final class ReaderBridge {
    public static final String TARGET = "com.dragon.read";
    public static final String READER = "com.dragon.read.reader.ui.ReaderActivity";

    private static final String CLIENT = "com.dragon.reader.lib.ReaderClient";
    private static final String SERVICE = "com.dragon.read.reader.services.t";
    private static final String ORIGINAL_INFO = "com.dragon.read.reader.download.ChapterInfo";
    private static final String SINGLE = "io.reactivex.Single";
    private static final int MAX_CHAPTERS = 20_000;
    private static final int MAX_PARAGRAPHS = 50_000;
    private static final int MAX_TEXT_CHARS = 8 * 1024 * 1024;

    private ReaderBridge() {}

    /** Only fixed, module-owned messages are safe for the queue to show or retain. */
    public static final class ReadException extends IllegalStateException {
        public ReadException(String message) {
            super(message);
        }

        private ReadException(String message, Throwable cause) {
            super(message, cause);
        }
    }

    public static final class ChapterRef {
        public final String id;
        public final String title;

        public ChapterRef(String id, String title) {
            this.id = id;
            this.title = title;
        }
    }

    /** Metadata for an existing, ready reader; this does not promise every chapter is available. */
    public static final class Snapshot {
        public final String bookId;
        public final String title;
        public final String author;
        public final String chapterId;
        public final String chapterTitle;
        public final List<ChapterRef> chapters;
        public final Object client;

        public Snapshot(String bookId, String title, String author, String chapterId,
                String chapterTitle, List<ChapterRef> chapters, Object client) {
            this.bookId = bookId;
            this.title = title;
            this.author = author;
            this.chapterId = chapterId;
            this.chapterTitle = chapterTitle;
            this.chapters = Collections.unmodifiableList(new ArrayList<>(chapters));
            this.client = client;
        }
    }

    /** A lightweight live connection for lifecycle reattachment, without rereading the whole catalog. */
    public static final class Session {
        public final String bookId;
        public final Object client;
        private Session(String id,Object reader){bookId=id;client=reader;}
    }
    public static Session session(Activity activity) throws Exception {
        if(Looper.myLooper()!=Looper.getMainLooper())throw new ReadException("请在主线程连接阅读会话");
        if(activity==null||!TARGET.equals(activity.getPackageName())
                ||!READER.equals(activity.getClass().getName())||activity.isFinishing()||activity.isDestroyed())
            throw new ReadException("当前不是可用的小说阅读页");
        String id=requiredText(call(activity,"getBookId"),"书籍编号尚未就绪");
        Object reader=call(activity,"getReaderClient");
        HostCompatibility.bind(activity,reader);
        requireMatches(reader,id);
        if(activity.isFinishing()||activity.isDestroyed()||call(activity,"getReaderClient")!=reader
                ||!id.equals(call(activity,"getBookId")))throw new ReadException("阅读会话正在切换");
        return new Session(id,reader);
    }

    /** Reads only the active reader instance. It never starts a reader or a chapter request. */
    public static Snapshot snapshot(Activity activity) throws Exception {
        if (Looper.myLooper() != Looper.getMainLooper()) {
            throw new ReadException("请在主线程读取当前阅读页");
        }
        if (activity == null || !TARGET.equals(activity.getPackageName())
                || !READER.equals(activity.getClass().getName())
                || activity.isFinishing() || activity.isDestroyed()) {
            throw new ReadException("当前不是可用的小说阅读页");
        }

        String bookId = requiredText(call(activity, "getBookId"), "书籍编号尚未就绪");
        Object client = call(activity, "getReaderClient");
        HostCompatibility.Profile profile = HostCompatibility.bind(activity, client);
        requireMatches(client, bookId);
        Object provider = call(client, "getBookProviderProxy");
        Object book = requiredObject(field(provider, "b"), "书籍信息尚未加载");
        if (!bookId.equals(call(book, "getBookId"))) {
            throw new ReadException("书籍状态正在切换，请重试");
        }
        String title = requiredText(call(book, "getBookName"), "书名尚未加载");
        String author = optionalText(call(book, "getAuthorName"));
        Object controller = requiredObject(call(client, "getFrameController"), "阅读器尚未就绪");
        Object page = requiredObject(call(controller, "getCurrentPageData"), "正文尚未加载");
        String chapterId = requiredText(call(page, "getChapterId"), "当前章节尚未加载");
        if (!Boolean.TRUE.equals(call(page, "isReady"))
                || Boolean.TRUE.equals(call(activity, "isBookCover"))) {
            throw new ReadException("当前页没有就绪的正文");
        }
        ClassLoader loader = client.getClass().getClassLoader();
        Class<?> interceptPage = hostClass(
                "com.dragon.reader.lib.parserlevel.model.page.InterceptPageData", loader);
        if (interceptPage.isInstance(page)
                || (!hasBodyText(page, loader, profile)
                && !hasCachedBodyText(client, chapterId, page, loader, profile))) {
            throw new ReadException("当前页没有可读取的正文");
        }

        Object catalog = requiredObject(call(client, "getCatalogProvider"), "目录尚未加载");
        Object catalogSnapshot = requiredObject(field(catalog, "c"), "目录尚未加载");
        Object entriesValue = field(catalogSnapshot, "d");
        if (!(entriesValue instanceof List<?>)) {
            throw new ReadException("宿主目录格式不兼容");
        }
        List<?> entries = (List<?>) entriesValue;
        if (entries.isEmpty()) {
            throw new ReadException("目录尚未加载");
        }
        if (entries.size() > MAX_CHAPTERS) {
            throw new ReadException("目录超过 20000 章，已停止读取");
        }
        List<ChapterRef> chapters = new ArrayList<>(entries.size());
        Set<String> seen = new HashSet<>();
        Class<?> itemClass = hostClass("com.dragon.reader.lib.datalevel.model.ChapterItem", loader);
        Method itemId = itemClass.getMethod("getChapterId");
        Method itemName = itemClass.getMethod("getChapterName");
        String chapterTitle = "";
        int inspected = 0;
        for (Object entry : entries) {
            if (++inspected > MAX_CHAPTERS) {
                throw new ReadException("目录超过 20000 章，已停止读取");
            }
            requiredObject(entry, "宿主目录包含无效条目");
            if (!itemClass.isInstance(entry)) {
                throw new ReadException("宿主目录条目类型不兼容");
            }
            String id = requiredText(invoke(itemId, entry), "宿主目录包含无效章节编号");
            String name = optionalText(invoke(itemName, entry));
            if (seen.add(id)) {
                chapters.add(new ChapterRef(id, name));
                if (chapterId.equals(id)) {
                    chapterTitle = name;
                }
            }
        }
        if (!seen.contains(chapterId)) {
            throw new ReadException("当前章节不在已加载目录中");
        }
        if (isBlank(chapterTitle)) {
            chapterTitle = optionalText(call(page, "getName"));
        }
        // Reject mixed snapshots if a background load published a different reader/page meanwhile.
        requireMatches(client, bookId);
        if (activity.isFinishing() || activity.isDestroyed()
                || call(activity, "getReaderClient") != client
                || !bookId.equals(call(activity, "getBookId"))
                || !bookId.equals(call(book, "getBookId"))
                || call(controller, "getCurrentPageData") != page) {
            throw new ReadException("阅读状态已变化，请重新打开面板");
        }
        return new Snapshot(bookId, title, author, chapterId, chapterTitle, chapters, client);
    }

    /** Checks the original reader's lifecycle and book identity without creating any provider. */
    public static boolean matches(Object client, String bookId) throws Exception {
        if (client == null || bookId == null || isBlank(bookId)) {
            return false;
        }
        Class<?> clientClass = hostClass(CLIENT, client.getClass().getClassLoader());
        if (!clientClass.isInstance(client)
                || Boolean.TRUE.equals(call(client, "isDestroy"))
                || Boolean.TRUE.equals(call(client, "isDestroying"))) {
            return false;
        }
        Object provider = call(client, "getBookProviderProxy");
        return provider != null && bookId.equals(field(provider, "bookId"));
    }

    /**
     * Uses the host's normal chapter service on a worker thread. Original service failures propagate;
     * no key handling, response replacement, access flag changes, or alternate requests are used.
     */
    public static String loadText(Object client, String bookId, String chapterId) throws Exception {
        if (Looper.myLooper() == Looper.getMainLooper()) {
            throw new ReadException("章节加载不能在主线程执行");
        }
        requiredText(chapterId, "章节编号为空");
        HostCompatibility.Profile profile = HostCompatibility.forClient(client);
        requireMatches(client, bookId);
        if (Thread.currentThread().isInterrupted()) {
            throw new ReadException("章节加载已取消");
        }
        ClassLoader loader = client.getClass().getClassLoader();
        Class<?> clientClass = hostClass(CLIENT, loader);
        Class<?> serviceClass = hostClass(SERVICE, loader);
        Class<?> infoClass = hostClass(ORIGINAL_INFO, loader);
        Class<?> singleClass = hostClass(SINGLE, loader);
        Object service = requiredObject(serviceClass.getField("a").get(null), "宿主章节服务未就绪");
        Object single = invoke(serviceClass.getMethod("f", clientClass, String.class, String.class),
                service, client, bookId, chapterId);
        if (!singleClass.isInstance(single)) {
            throw new ReadException("宿主章节服务返回了不兼容的数据");
        }
        Object timed = invoke(singleClass.getMethod("timeout", long.class, TimeUnit.class),
                single, 25L, TimeUnit.SECONDS);
        Object info = invoke(singleClass.getMethod("blockingGet"), timed);
        requireMatches(client, bookId);
        if (!infoClass.isInstance(info)) {
            throw new ReadException("宿主没有正常返回章节内容");
        }
        if (!bookId.equals(field(info, "bookId")) || !chapterId.equals(field(info, "chapterId"))) {
            throw new ReadException("宿主返回的书籍或章节编号不一致");
        }
        String original = requiredText(field(info, "content"), "宿主返回的章节内容为空");
        if (original.length() > MAX_TEXT_CHARS) {
            throw new ReadException("章节内容过大，已停止处理");
        }
        // keyVersion is not a plaintext-success flag: the host's successful wrapper can retain it.
        // Consume only the normal service's successful result and the version-matched original parser.
        Object chapter = invoke(serviceClass.getMethod(profile.parseMethod, infoClass), service, info);
        requiredObject(chapter, "宿主未能解析出可读章节");
        if (!chapterId.equals(call(chapter, "getChapterId"))) {
            throw new ReadException("解析后的章节编号不一致");
        }
        Object paragraphsValue = call(chapter, "getParagraphList");
        if (!(paragraphsValue instanceof List<?>)) {
            throw new ReadException("宿主没有返回可读段落");
        }
        List<?> paragraphs = (List<?>) paragraphsValue;
        if (paragraphs.isEmpty() || paragraphs.size() > MAX_PARAGRAPHS) {
            throw new ReadException("章节段落为空或超过处理上限");
        }
        ParagraphTypes types = new ParagraphTypes(loader);
        StringBuilder text = new StringBuilder();
        int inspected = 0;
        for (Object paragraph : paragraphs) {
            if (Thread.currentThread().isInterrupted()) {
                throw new ReadException("章节加载已取消");
            }
            if (++inspected > MAX_PARAGRAPHS) {
                throw new ReadException("章节段落超过处理上限");
            }
            requiredObject(paragraph, "宿主返回了无效段落");
            Object type = field(paragraph, "c");
            if (type == types.title) {
                continue;
            }
            if (type != types.body) {
                throw new ReadException("宿主返回了不支持的段落类型");
            }
            Object value = field(paragraph, "b");
            if (!(value instanceof CharSequence)) {
                throw new ReadException("宿主返回了不可读的段落");
            }
            String body = value.toString();
            if (isBlank(body)) {
                continue;
            }
            checkReadable(body);
            int separator = text.length() == 0 ? 0 : 1;
            if (body.length() > MAX_TEXT_CHARS - text.length() - separator) {
                throw new ReadException("章节正文过大，已停止处理");
            }
            if (separator != 0) {
                text.append('\n');
            }
            text.append(body);
        }
        if (text.length() == 0) {
            throw new ReadException("宿主没有返回正文段落");
        }
        requireMatches(client, bookId);
        if (Thread.currentThread().isInterrupted()) {
            throw new ReadException("章节加载已取消");
        }
        return text.toString();
    }

    /** Reads only an already existing cache; a cache hit alone is not a readiness proof. */
    private static boolean hasCachedBodyText(Object client, String chapterId, Object page,
            ClassLoader loader, HostCompatibility.Profile profile) throws Exception {
        Class<?> cacheClass = hostClass(profile.cacheClass, loader);
        Object companion = requiredObject(cacheClass.getField("c").get(null), "宿主缓存格式不兼容");
        Object cache;
        // The host cache factory synchronizes on this same companion, not on a module-owned lock.
        synchronized (companion) {
            Object cacheMap = cacheClass.getField("d").get(null);
            if (!(cacheMap instanceof Map<?, ?>)) {
                return false;
            }
            cache = ((Map<?, ?>) cacheMap).get(client);
        }
        if (cache == null) {
            return false;
        }
        Object chapter = invoke(cacheClass.getMethod("b", String.class), cache, chapterId);
        if (chapter == null || !chapterId.equals(call(chapter, "getChapterId"))) {
            return false;
        }
        Object pagesValue = call(chapter, "getPageList");
        if (!(pagesValue instanceof List<?>) || ((List<?>) pagesValue).size() > 4096) {
            return false;
        }
        boolean samePage = false;
        int checkedPages = 0;
        for (Object cachedPage : (List<?>) pagesValue) {
            if (++checkedPages > 4096) {
                return false;
            }
            if (cachedPage == page) {
                samePage = true;
                break;
            }
        }
        if (!samePage) {
            return false;
        }
        Object paragraphsValue = call(chapter, "getParagraphList");
        if (!(paragraphsValue instanceof List<?>)
                || ((List<?>) paragraphsValue).size() > MAX_PARAGRAPHS) {
            return false;
        }
        ParagraphTypes types = new ParagraphTypes(loader);
        int checkedParagraphs = 0;
        for (Object paragraph : (List<?>) paragraphsValue) {
            if (++checkedParagraphs > MAX_PARAGRAPHS) {
                return false;
            }
            if (paragraph == null) {
                continue;
            }
            Object type = field(paragraph, "c");
            if (type != types.body) {
                continue;
            }
            Object value = field(paragraph, "b");
            if (value instanceof CharSequence && !isBlank(value.toString())) {
                checkReadable(value.toString());
                return true;
            }
        }
        return false;
    }

    private static boolean hasBodyText(Object page, ClassLoader loader,
            HostCompatibility.Profile profile) throws Exception {
        Object lines = call(page, "c");
        if (!(lines instanceof Iterable<?>)) {
            return false;
        }
        Class<?> textLine = hostClass("com.dragon.reader.lib.parserlevel.model.line.e", loader);
        ParagraphTypes types = new ParagraphTypes(loader);
        int inspected = 0;
        for (Object line : (Iterable<?>) lines) {
            if (++inspected > 4096) {
                return false;
            }
            if (textLine.isInstance(line)) {
                Object paragraph = call(line, profile.paragraphGetter);
                Object type = paragraph == null ? null : call(paragraph, "getType");
                if (type != types.body) {
                    continue;
                }
                Object formattedText = call(line, "U0");
                if (formattedText != null) {
                    Object value = field(formattedText, "a");
                    if (value instanceof CharSequence && !isBlank(value.toString())) {
                        checkReadable(value.toString());
                        return true;
                    }
                }
            }
        }
        return false;
    }

    /** Both examined versions publish these exact singleton fields; the newer type is not an enum. */
    private static final class ParagraphTypes {
        final Object title;
        final Object body;
        ParagraphTypes(ClassLoader loader) throws Exception {
            Class<?> type = hostClass(
                    "com.dragon.reader.lib.parserlevel.model.line.IDragonParagraph$Type", loader);
            title = type.getField("TITLE").get(null);
            body = type.getField("PARAGRAPH").get(null);
            if (!type.isInstance(title) || !type.isInstance(body) || title == body)
                throw new ReadException("宿主段落类型不兼容");
        }
    }

    private static void requireMatches(Object client, String bookId) throws Exception {
        if (!matches(client, bookId)) {
            throw new ReadException("阅读器已关闭或书籍状态已变化");
        }
    }

    private static void checkReadable(String value) throws Exception {
        for (int i = 0; i < value.length(); i++) {
            char ch = value.charAt(i);
            if ((Character.isISOControl(ch) && ch != '\n' && ch != '\r' && ch != '\t')
                    || ch == '\ufffd') {
                throw new ReadException("宿主返回的正文包含不可读字符");
            }
            if (Character.isHighSurrogate(ch)) {
                if (i + 1 >= value.length() || !Character.isLowSurrogate(value.charAt(i + 1))) {
                    throw new ReadException("宿主返回的正文编码不完整");
                }
                i++;
            } else if (Character.isLowSurrogate(ch)) {
                throw new ReadException("宿主返回的正文编码不完整");
            }
        }
    }

    private static Object requiredObject(Object value, String message) {
        if (value == null) {
            throw new ReadException(message);
        }
        return value;
    }

    private static String requiredText(Object value, String message) {
        if (!(value instanceof String) || isBlank((String) value)) {
            throw new ReadException(message);
        }
        return (String) value;
    }

    private static boolean isBlank(String value) {
        return value.trim().isEmpty();
    }

    private static String optionalText(Object value) {
        return value instanceof String ? (String) value : "";
    }

    private static Class<?> hostClass(String name, ClassLoader loader) throws ClassNotFoundException {
        return Class.forName(name, false, loader);
    }

    private static Object field(Object target, String name) throws Exception {
        Field field = target.getClass().getField(name);
        field.setAccessible(true);
        return field.get(target);
    }

    private static Object call(Object target, String name) throws Exception {
        Method method = target.getClass().getMethod(name);
        method.setAccessible(true);
        return invoke(method, target);
    }

    private static Object invoke(Method method, Object receiver, Object... args) throws Exception {
        try {
            return method.invoke(receiver, args);
        } catch (InvocationTargetException error) {
            Throwable cause = error.getCause();
            if (cause instanceof Exception) {
                throw (Exception) cause;
            }
            if (cause instanceof Error) {
                throw (Error) cause;
            }
            throw new ReadException("宿主调用失败", cause == null ? error : cause);
        }
    }
}
