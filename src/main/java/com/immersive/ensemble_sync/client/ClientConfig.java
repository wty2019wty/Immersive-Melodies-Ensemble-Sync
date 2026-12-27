package com.immersive.ensemble_sync.client;

import net.neoforged.neoforge.common.ModConfigSpec;

/**
 * 仅客户端使用的配置。
 */
public final class ClientConfig {
    private static final ModConfigSpec.Builder BUILDER = new ModConfigSpec.Builder();

    public static final ModConfigSpec.IntValue SYNC_RANGE = BUILDER
            .comment("可以查看和跟随的玩家/生物最大距离（方块）。")
            .defineInRange("syncRange", 48, 8, 256);

    public static final ModConfigSpec.BooleanValue SYNC_TRACKS = BUILDER
            .comment("跟随其他玩家时是否同时同步对方启用的音轨。")
            .define("syncTracks", true);

    public static final ModConfigSpec.BooleanValue FORCE_DISABLE_AUTO_SYNC = BUILDER
            .comment("是否强制关闭原版 autoSynchronize（最晚开始者优先），改用本模组的同曲目最早开始者优先对齐。"
                    + "关闭后本模组不再干预，沿用原版 autoSynchronize 配置及其行为。")
            .define("forceDisableAutoSync", true);

    public static final ModConfigSpec SPEC = BUILDER.build();

    private ClientConfig() {
    }
}
