package com.immersive.ensemble_sync.client;

import net.neoforged.neoforge.common.ModConfigSpec;

/**
 * 仅客户端使用的配置。
 */
public final class ClientConfig {
    private static final ModConfigSpec.Builder BUILDER = new ModConfigSpec.Builder();

    public static final ModConfigSpec.IntValue SYNC_RANGE = BUILDER
            .comment("可以查看和跟随的玩家最大距离（方块）。")
            .defineInRange("syncRange", 48, 8, 256);

    public static final ModConfigSpec.BooleanValue SYNC_TRACKS = BUILDER
            .comment("跟随其他玩家时是否同时同步对方启用的音轨。")
            .define("syncTracks", true);

    public static final ModConfigSpec SPEC = BUILDER.build();

    private ClientConfig() {
    }
}
