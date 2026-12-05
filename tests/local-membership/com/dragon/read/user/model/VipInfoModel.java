package com.dragon.read.user.model;

import com.dragon.read.rpc.model.VipCommonSubType;

/** Controlled JVM declaration fixture; contains no membership conversion logic. */
public class VipInfoModel implements java.io.Serializable {
    public final String expireTime;
    public final String isVip;
    public final String leftTime;
    public final boolean isAutoCharge;
    public final boolean isUnionVip;
    public final int unionSource;
    public final boolean isAdVip;
    public VipCommonSubType subType;

    public VipInfoModel(String expireTime, String isVip, String leftTime,
            boolean isAutoCharge, boolean isUnionVip, int unionSource,
            boolean isAdVip, VipCommonSubType subType) {
        this.expireTime = expireTime;
        this.isVip = isVip;
        this.leftTime = leftTime;
        this.isAutoCharge = isAutoCharge;
        this.isUnionVip = isUnionVip;
        this.unionSource = unionSource;
        this.isAdVip = isAdVip;
        this.subType = subType;
    }
}
