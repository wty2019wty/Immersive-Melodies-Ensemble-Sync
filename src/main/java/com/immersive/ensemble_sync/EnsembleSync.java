package com.immersive.ensemble_sync;

import net.minecraft.resources.ResourceLocation;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;

/**
 * 合奏同步附属模组主类。
 */
@Mod(EnsembleSync.MODID)
public final class EnsembleSync {
    public static final String MODID = "immersive_melodies_ensemble_sync";

    public EnsembleSync(ModContainer container) {
        // 服务端与客户端共用的配置（同步距离、状态广播间隔）
        container.registerConfig(ModConfig.Type.COMMON, Config.SPEC);
    }

    public static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(MODID, path);
    }
}
