package dev.dsh.fanqie.panel;

import android.app.Activity;
import android.content.Context;
import android.content.pm.PackageInfo;
import java.util.Map;
import java.util.WeakHashMap;

/** Exact profiles backed by local APK analysis. Unknown versions never guess obfuscated members. */
public final class HostCompatibility {
    public static final String SUPPORTED = "7.4.5.32 / 7.4.7.32";
    private static final Profile OLD = new Profile("7.4.5.32", 74532L, "tw7.u", "h", "Z0");
    private static final Profile CURRENT = new Profile("7.4.7.32", 74732L, "n08.u", "i", "a1");
    private static final Map<ClassLoader, Profile> READERS = new WeakHashMap<>();

    static final class Profile {
        final String version, cacheClass, parseMethod, paragraphGetter;
        final long versionCode;
        Profile(String version, long versionCode, String cacheClass, String parseMethod, String paragraphGetter) {
            this.version = version;
            this.versionCode = versionCode;
            this.cacheClass = cacheClass;
            this.parseMethod = parseMethod;
            this.paragraphGetter = paragraphGetter;
        }
    }
    private HostCompatibility() {}

    static Profile forVersion(long code, String name) {
        for (Profile profile : new Profile[]{OLD, CURRENT})
            if (profile.versionCode == code && profile.version.equals(name)) return profile;
        return null;
    }

    static Profile resolve(Context context) throws Exception {
        if (context == null || !ReaderBridge.TARGET.equals(context.getPackageName())) return null;
        PackageInfo info = context.getPackageManager().getPackageInfo(ReaderBridge.TARGET, 0);
        return forVersion(info.getLongVersionCode(), info.versionName);
    }

    public static boolean supports(Context context) {
        try { return resolve(context) != null; }
        catch (Exception error) { return false; }
    }

    /** Register only the active, version-checked reader's actual loader. Never an arbitrary loader. */
    static Profile bind(Activity activity, Object client) throws Exception {
        Profile profile = resolve(activity);
        if (profile == null) throw new ReaderBridge.ReadException("当前番茄版本尚未适配");
        if (client == null || client.getClass().getClassLoader() == null)
            throw new ReaderBridge.ReadException("阅读器尚未就绪");
        synchronized (READERS) { READERS.put(client.getClass().getClassLoader(), profile); }
        return profile;
    }

    static Profile forClient(Object client) {
        if (client == null) throw new ReaderBridge.ReadException("阅读器尚未就绪");
        Profile profile;
        synchronized (READERS) { profile = READERS.get(client.getClass().getClassLoader()); }
        if (profile == null) throw new ReaderBridge.ReadException("请重新进入已适配的阅读页");
        return profile;
    }
}
