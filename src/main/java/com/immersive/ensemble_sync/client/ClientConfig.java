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

    public static final ModConfigSpec.BooleanValue HUD_ENABLED = BUILDER
            .comment("是否在游戏界面显示附近演奏者的曲目信息。")
            .define("hudEnabled", true);

    public static final ModConfigSpec.IntValue HUD_MAX_ROWS = BUILDER
            .comment("HUD 最多显示的玩家数量。")
            .defineInRange("hudMaxRows", 5, 1, 20);

    public static final ModConfigSpec.IntValue HUD_X = BUILDER
            .comment("HUD 左上角 X 坐标。")
            .defineInRange("hudX", 6, 0, 2000);

    public static final ModConfigSpec.IntValue HUD_Y = BUILDER
            .comment("HUD 左上角 Y 坐标。")
            .defineInRange("hudY", 6, 0, 2000);

    public static final ModConfigSpec.BooleanValue SYNC_TRACKS = BUILDER
            .comment("跟随其他玩家时是否同时同步对方启用的音轨。")
            .define("syncTracks", true);

    public static final ModConfigSpec SPEC = BUILDER.build();

    private ClientConfig() {
    }
}
