package dev.dsh.fanqie.panel;

import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;

/** Copies the locally consumed model. Never mutates the account model or its stored list. */
final class MembershipValues {
    // 2099-12-31 23:59:59 Asia/Shanghai. Host fields contain seconds, never milliseconds.
    static final long EXPIRE_SECONDS = 4102415999L;
    static final long END_EXCLUSIVE_MILLIS = 4102416000000L;
    static final String EXPIRE_TEXT = "4102415999";
    static final String MODEL = "com.dragon.read.user.model.VipInfoModel";
    static final String SUBTYPE = "com.dragon.read.rpc.model.VipCommonSubType";
    final Class<?> modelType, subtypeType;
    final Object defaultType, publishType, adFreeType;
    private final Constructor<?> constructor;
    private final Field autoCharge, unionVip, unionSource, adVip, subtype;

    MembershipValues(ClassLoader loader) throws ReflectiveOperationException {
        modelType = Class.forName(MODEL, false, loader);
        subtypeType = Class.forName(SUBTYPE, false, loader);
        if (!subtypeType.isEnum()) throw new NoSuchFieldException("membership subtype enum");
        defaultType = enumValue("Default", 0);
        publishType = enumValue("Publish", 1);
        adFreeType = enumValue("AdFree", 3);
        field("expireTime", String.class);
        field("isVip", String.class);
        field("leftTime", String.class);
        autoCharge = field("isAutoCharge", boolean.class);
        unionVip = field("isUnionVip", boolean.class);
        unionSource = field("unionSource", int.class);
        adVip = field("isAdVip", boolean.class);
        subtype = field("subType", subtypeType);
        constructor = modelType.getConstructor(String.class, String.class, String.class,
                boolean.class, boolean.class, int.class, boolean.class, subtypeType);
    }

    private Object enumValue(String name, int expected) throws ReflectiveOperationException {
        Object value = subtypeType.getField(name).get(null);
        java.lang.reflect.Method getValue = subtypeType.getMethod("getValue");
        if (getValue.getReturnType() != int.class || !Integer.valueOf(expected).equals(getValue.invoke(value)))
            throw new NoSuchFieldException("membership subtype value");
        return value;
    }

    private Field field(String name, Class<?> type) throws ReflectiveOperationException {
        Field value = modelType.getField(name);
        if (value.getType() != type) throw new NoSuchFieldException("membership model " + name);
        return value;
    }

    static boolean beforeDeadline(long nowMillis) {
        return nowMillis >= 0L && nowMillis < END_EXCLUSIVE_MILLIS;
    }

    static String remaining(long nowMillis) {
        return Long.toString(Math.max(0L, EXPIRE_SECONDS - nowMillis / 1000L));
    }

    boolean selected(Object type) {
        return type == defaultType || type == publishType || type == adFreeType;
    }

    Object copy(Object original, Object type, long nowMillis) throws ReflectiveOperationException {
        if (!selected(type) || !beforeDeadline(nowMillis)) return original;
        if (original != null && original.getClass() != modelType)
            throw new IllegalArgumentException("membership model type");
        return constructor.newInstance(EXPIRE_TEXT, "1", remaining(nowMillis),
                original != null && autoCharge.getBoolean(original),
                original != null && unionVip.getBoolean(original),
                original == null ? 0 : unionSource.getInt(original),
                original != null && adVip.getBoolean(original), type);
    }

    Object copyAll(Object original, long nowMillis) throws ReflectiveOperationException {
        if (!beforeDeadline(nowMillis)) return original;
        if (original != null && !(original instanceof List<?>))
            throw new IllegalArgumentException("membership list type");
        List<?> source = original == null ? java.util.Collections.emptyList() : (List<?>) original;
        if (source.size() > 64) throw new IllegalArgumentException("membership list size");
        List<Object> result = new ArrayList<>(source.size() + 3);
        boolean hasDefault = false, hasPublish = false, hasAdFree = false;
        for (Object item : source) {
            if (item == null) { result.add(null); continue; }
            if (item.getClass() != modelType) throw new IllegalArgumentException("membership list item");
            Object type = subtype.get(item);
            if (type == defaultType) hasDefault = true;
            if (type == publishType) hasPublish = true;
            if (type == adFreeType) hasAdFree = true;
            result.add(selected(type) ? copy(item, type, nowMillis) : item);
        }
        if (!hasDefault) result.add(copy(null, defaultType, nowMillis));
        if (!hasPublish) result.add(copy(null, publishType, nowMillis));
        if (!hasAdFree) result.add(copy(null, adFreeType, nowMillis));
        return result;
    }
}
