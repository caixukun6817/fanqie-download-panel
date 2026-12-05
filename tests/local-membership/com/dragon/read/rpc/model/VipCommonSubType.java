package com.dragon.read.rpc.model;

/** Controlled JVM declaration fixture, matching the four statically confirmed host values. */
public enum VipCommonSubType {
    Default(0), Publish(1), ShortStory(2), AdFree(3);

    private final int value;
    VipCommonSubType(int value) { this.value = value; }
    public final int getValue() { return value; }
}
