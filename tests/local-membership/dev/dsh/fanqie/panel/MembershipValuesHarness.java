package dev.dsh.fanqie.panel;

import com.dragon.read.rpc.model.VipCommonSubType;
import com.dragon.read.user.model.VipInfoModel;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Base64;
import java.util.Collections;
import java.util.List;
import java.util.Objects;

/** Pure JVM checks of the actual production class; never exercises Android or a Hook framework. */
public final class MembershipValuesHarness {
    private static final Instant END = LocalDate.of(2100, 1, 1)
            .atStartOfDay(ZoneId.of("Asia/Shanghai")).toInstant();
    private static final Instant LAST_SECOND = END.minusSeconds(1);
    private static final long NOW = Instant.parse("2026-12-06T00:00:00Z").toEpochMilli();
    private static final VipCommonSubType[] SELECTED = {
        VipCommonSubType.Default, VipCommonSubType.Publish, VipCommonSubType.AdFree
    };
    private static int passed, failed;
    @FunctionalInterface private interface Action { void run() throws Throwable; }
    private enum ForeignType { Unknown }
    private record Fields(String expiry, String vip, String left, boolean auto,
            boolean union, int source, boolean ad, VipCommonSubType subtype) {}

    private static MembershipValues values() throws ReflectiveOperationException {
        return new MembershipValues(MembershipValuesHarness.class.getClassLoader());
    }
    private static VipInfoModel original(VipCommonSubType type) {
        return new VipInfoModel("1900000000", "0", "31", true, true, 1967, true, type);
    }
    private static Fields fields(VipInfoModel value) {
        return new Fields(value.expireTime, value.isVip, value.leftTime, value.isAutoCharge,
                value.isUnionVip, value.unionSource, value.isAdVip, value.subType);
    }
    private static void check(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }
    private static void equal(Object expected, Object actual, String message) {
        check(Objects.equals(expected, actual), message + "; expected=" + expected + ", actual=" + actual);
    }
    private static void throwsType(Class<? extends Throwable> type, String message, Action action) throws Throwable {
        try { action.run(); }
        catch (Throwable error) {
            check(type.isInstance(error), "wrong exception: " + error);
            if (message != null) equal(message, error.getMessage(), "exception message");
            return;
        }
        throw new AssertionError("expected " + type.getName());
    }
    private static List<?> list(Object value) {
        check(value instanceof List<?>, "expected List, got " + value);
        return (List<?>) value;
    }
    private static void checkCopy(VipInfoModel source, VipInfoModel copy, VipCommonSubType type, long now) {
        check(copy != source, "selected model must be a detached object");
        equal(Long.toString(LAST_SECOND.getEpochSecond()), copy.expireTime, "expiry is Shanghai end-of-date seconds");
        equal("1", copy.isVip, "active flag is a String");
        long seconds = Duration.between(Instant.ofEpochMilli(now).truncatedTo(ChronoUnit.SECONDS), LAST_SECOND).getSeconds();
        equal(Long.toString(Math.max(0L, seconds)), copy.leftTime, "remaining duration in seconds");
        check(copy.subType == type, "exact enum instance retained");
        equal(source != null && source.isAutoCharge, copy.isAutoCharge, "renewal preserved");
        equal(source != null && source.isUnionVip, copy.isUnionVip, "union status preserved");
        equal(source == null ? 0 : source.unionSource, copy.unionSource, "union source preserved");
        equal(source != null && source.isAdVip, copy.isAdVip, "isAdVip preserved");
    }
    private static void test(String id, Action action) {
        String detail = "";
        boolean ok = true;
        try { action.run(); passed++; }
        catch (Throwable error) {
            ok = false; failed++;
            StringWriter text = new StringWriter();
            error.printStackTrace(new PrintWriter(text));
            detail = text.toString();
        }
        System.out.println("CASE\t" + id + "\t" + (ok ? "PASS" : "FAIL") + "\t"
                + Base64.getEncoder().encodeToString(detail.getBytes(StandardCharsets.UTF_8)));
    }

    public static void main(String[] args) {
        test("constructor_contract_and_selected_types", () -> {
            MembershipValues v = values();
            check(v.modelType == VipInfoModel.class && v.subtypeType == VipCommonSubType.class, "fixture contract loaded");
            equal(0, VipCommonSubType.Default.getValue(), "Default value");
            equal(1, VipCommonSubType.Publish.getValue(), "Publish value");
            equal(3, VipCommonSubType.AdFree.getValue(), "AdFree value");
            for (VipCommonSubType type : SELECTED) check(v.selected(type), "selected " + type);
            check(!v.selected(VipCommonSubType.ShortStory) && !v.selected(null)
                    && !v.selected(ForeignType.Unknown), "other types are not selected");
        });
        test("deadline_is_shanghai_2099_date_end", () -> {
            equal(LAST_SECOND.getEpochSecond(), MembershipValues.EXPIRE_SECONDS, "calendar expiry");
            equal(END.toEpochMilli(), MembershipValues.END_EXCLUSIVE_MILLIS, "exclusive next midnight");
            equal(Long.toString(LAST_SECOND.getEpochSecond()), MembershipValues.EXPIRE_TEXT, "expiry String");
        });
        for (VipCommonSubType type : SELECTED) {
            test("copy_" + type.name(), () -> {
                MembershipValues v = values();
                VipInfoModel source = original(type);
                Fields before = fields(source);
                checkCopy(source, (VipInfoModel) v.copy(source, type, NOW), type, NOW);
                equal(before, fields(source), "original fields unchanged");
            });
        }
        test("remaining_changes_with_requested_time", () -> {
            MembershipValues v = values();
            VipInfoModel first = (VipInfoModel) v.copy(null, v.defaultType, NOW);
            VipInfoModel next = (VipInfoModel) v.copy(null, v.defaultType, NOW + 1000L);
            equal(Long.parseLong(first.leftTime) - 1L, Long.parseLong(next.leftTime), "one second elapsed");
            equal(first.leftTime, ((VipInfoModel) v.copy(null, v.defaultType, NOW + 999L)).leftTime, "same whole second");
        });
        test("seconds_above_signed_int_range_remain_long", () -> {
            long left = Long.parseLong(MembershipValues.remaining(0L));
            equal(LAST_SECOND.getEpochSecond(), left, "epoch remaining");
            check(left > Integer.MAX_VALUE, "must exercise more than 32-bit seconds");
            VipInfoModel copy = (VipInfoModel) values().copy(null, VipCommonSubType.Default, NOW);
            check(Long.parseLong(copy.expireTime) > Integer.MAX_VALUE, "2099 timestamp exceeds signed int");
            check(Long.parseLong(copy.leftTime) > Integer.MAX_VALUE, "current-to-2099 duration exceeds signed int");
        });
        test("copy_with_clock_after_2038", () -> {
            long future = Instant.parse("2040-01-01T00:00:00Z").toEpochMilli();
            checkCopy(null, (VipInfoModel) values().copy(null, VipCommonSubType.AdFree, future), VipCommonSubType.AdFree, future);
        });
        test("detached_model_mutation_does_not_change_original", () -> {
            VipInfoModel source = original(VipCommonSubType.Default);
            VipInfoModel copy = (VipInfoModel) values().copy(source, source.subType, NOW);
            copy.subType = VipCommonSubType.ShortStory;
            check(source.subType == VipCommonSubType.Default, "mutable subtype was not shared via original model");
        });
        test("preserve_all_boolean_metadata_combinations", () -> {
            MembershipValues v = values();
            for (int bits = 0; bits < 8; bits++) {
                VipInfoModel source = new VipInfoModel("13", "0", "7", (bits & 1) != 0,
                        (bits & 2) != 0, 1967, (bits & 4) != 0, VipCommonSubType.Publish);
                Fields before = fields(source);
                checkCopy(source, (VipInfoModel) v.copy(source, v.publishType, NOW), VipCommonSubType.Publish, NOW);
                equal(before, fields(source), "all original metadata unchanged");
            }
        });
        test("null_template_has_safe_defaults_for_three_types", () -> {
            MembershipValues v = values();
            for (VipCommonSubType type : SELECTED)
                checkCopy(null, (VipInfoModel) v.copy(null, type, NOW), type, NOW);
        });
        test("shortstory_unknown_and_null_type_passthrough", () -> {
            MembershipValues v = values();
            VipInfoModel source = original(VipCommonSubType.ShortStory);
            check(v.copy(source, VipCommonSubType.ShortStory, NOW) == source, "ShortStory identity");
            check(v.copy(source, ForeignType.Unknown, NOW) == source, "unknown type identity");
            check(v.copy(source, null, NOW) == source, "null type identity");
            check(v.copy(null, null, NOW) == null, "null source and subtype");
        });
        test("null_and_empty_lists_fill_exactly_three_types", () -> {
            MembershipValues v = values();
            for (Object source : Arrays.asList(null, Collections.emptyList())) {
                List<?> result = list(v.copyAll(source, NOW));
                equal(3, result.size(), "missing types filled");
                for (int i = 0; i < SELECTED.length; i++)
                    checkCopy(null, (VipInfoModel) result.get(i), SELECTED[i], NOW);
            }
        });
        test("partial_unmodifiable_list_preserves_other_entries", () -> {
            MembershipValues v = values();
            VipInfoModel selected = original(VipCommonSubType.Default);
            VipInfoModel story = original(VipCommonSubType.ShortStory);
            VipInfoModel unknown = original(null);
            List<?> source = Collections.unmodifiableList(Arrays.asList(selected, story, unknown, null));
            Fields selectedBefore = fields(selected), storyBefore = fields(story), unknownBefore = fields(unknown);
            List<?> result = list(v.copyAll(source, NOW));
            check(result != source, "detached list");
            equal(6, result.size(), "only missing Publish and AdFree appended");
            check(result.get(0) != selected, "selected entry copied");
            check(result.get(1) == story && result.get(2) == unknown && result.get(3) == null, "unknown and null entries retained");
            checkCopy(null, (VipInfoModel) result.get(4), VipCommonSubType.Publish, NOW);
            checkCopy(null, (VipInfoModel) result.get(5), VipCommonSubType.AdFree, NOW);
            equal(4, source.size(), "original list size unchanged");
            equal(selectedBefore, fields(selected), "original selected fields");
            equal(storyBefore, fields(story), "original ShortStory fields");
            equal(unknownBefore, fields(unknown), "original unknown fields");
        });
        test("complete_list_preserves_order_without_extra_entries", () -> {
            List<VipInfoModel> source = List.of(original(VipCommonSubType.AdFree), original(VipCommonSubType.Default), original(VipCommonSubType.Publish));
            List<?> result = list(values().copyAll(source, NOW));
            equal(3, result.size(), "no duplicate synthesis");
            for (int i = 0; i < source.size(); i++)
                checkCopy(source.get(i), (VipInfoModel) result.get(i), source.get(i).subType, NOW);
        });
        test("result_list_edits_do_not_modify_source", () -> {
            List<VipInfoModel> source = new ArrayList<>(List.of(original(VipCommonSubType.Default)));
            @SuppressWarnings("unchecked") List<Object> result = (List<Object>) values().copyAll(source, NOW);
            result.clear();
            equal(1, source.size(), "source retains its entry after result clear");
            equal("0", source.get(0).isVip, "source remains original nonmember fixture");
        });
        test("source_size_64_allowed_65_rejected", () -> {
            MembershipValues v = values();
            List<VipInfoModel> maximum = Collections.nCopies(64, original(VipCommonSubType.ShortStory));
            equal(67, list(v.copyAll(maximum, NOW)).size(), "64 original entries plus missing three");
            throwsType(IllegalArgumentException.class, "membership list size",
                    () -> v.copyAll(Collections.nCopies(65, original(VipCommonSubType.ShortStory)), NOW));
        });
        test("wrong_list_type_reports_controlled_error", () ->
            throwsType(IllegalArgumentException.class, "membership list type", () -> values().copyAll("not a list", NOW)));
        test("wrong_list_item_reports_error_without_mutation", () -> {
            VipInfoModel source = original(VipCommonSubType.Default);
            Fields before = fields(source);
            List<?> input = Arrays.asList(source, "wrong item");
            throwsType(IllegalArgumentException.class, "membership list item", () -> values().copyAll(input, NOW));
            equal(before, fields(source), "no partial mutation of first entry");
            equal(2, input.size(), "input size retained on failure");
        });
        test("wrong_model_type_reports_controlled_error", () ->
            throwsType(IllegalArgumentException.class, "membership model type",
                    () -> values().copy("not a model", VipCommonSubType.Default, NOW)));
        test("last_active_second_has_zero_remaining_without_underflow", () -> {
            MembershipValues v = values();
            for (long time : new long[]{END.toEpochMilli() - 1000L, END.toEpochMilli() - 1L}) {
                check(MembershipValues.beforeDeadline(time), "last second remains inside date");
                VipInfoModel copy = (VipInfoModel) v.copy(null, v.defaultType, time);
                equal("0", copy.leftTime, "remaining saturates at zero");
            }
        });
        test("deadline_and_later_return_original_objects", () -> {
            MembershipValues v = values();
            VipInfoModel source = original(VipCommonSubType.Default);
            List<?> input = List.of(source);
            for (long time : new long[]{END.toEpochMilli(), END.toEpochMilli() + 1L}) {
                check(!MembershipValues.beforeDeadline(time), "deadline is exclusive");
                equal("0", MembershipValues.remaining(time), "expired remaining zero");
                check(v.copy(source, v.defaultType, time) == source, "expired model passes through");
                check(v.copyAll(input, time) == input, "expired list passes through");
                check(v.copy(null, v.defaultType, time) == null && v.copyAll(null, time) == null, "no expired synthesis");
            }
        });
        test("negative_clock_is_inactive", () -> {
            MembershipValues v = values();
            Object source = new Object();
            for (long time : new long[]{-1L, Long.MIN_VALUE}) {
                check(!MembershipValues.beforeDeadline(time), "negative clock rejected");
                check(v.copy(source, v.defaultType, time) == source, "inactive model passes through");
                check(v.copyAll(source, time) == source, "inactive list passes through");
            }
        });
        test("long_max_clock_is_inactive_and_remaining_zero", () -> {
            check(!MembershipValues.beforeDeadline(Long.MAX_VALUE), "max clock inactive");
            equal("0", MembershipValues.remaining(Long.MAX_VALUE), "no overflow at max long");
            check(values().copy(null, VipCommonSubType.Default, Long.MAX_VALUE) == null, "no synthesis at max clock");
        });
        test("missing_model_class_reports_reflective_failure", () -> {
            ClassLoader empty = new ClassLoader(null) {};
            throwsType(ClassNotFoundException.class, MembershipValues.MODEL, () -> new MembershipValues(empty));
        });
        System.out.println("TOTAL\t" + passed + "\t" + failed);
        if (failed != 0) System.exit(1);
    }
}
