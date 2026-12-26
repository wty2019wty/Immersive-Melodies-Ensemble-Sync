package com.immersive.ensemble_sync;

import net.neoforged.neoforge.common.ModConfigSpec;

/**
 * 双端通用配置。
 */
public final class Config {
    private static final ModConfigSpec.Builder BUILDER = new ModConfigSpec.Builder();

    public static final ModConfigSpec.IntValue SYNC_RANGE = BUILDER
            .comment("可以查看和跟随的玩家最大距离（方块）。")
            .defineInRange("syncRange", 48, 8, 256);

    public static final ModConfigSpec.IntValue BROADCAST_INTERVAL_TICKS = BUILDER
            .comment("服务端广播其他玩家演奏状态的间隔（游戏刻，20 刻 = 1 秒）。")
            .defineInRange("broadcastIntervalTicks", 10, 1, 200);

    public static final ModConfigSpec SPEC = BUILDER.build();

    private Config() {
    }
}
