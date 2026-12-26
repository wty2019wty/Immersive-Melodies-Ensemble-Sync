package com.immersive.ensemble_sync;

import net.minecraft.resources.ResourceLocation;
import net.neoforged.fml.common.Mod;

/**
 * 合奏同步附属模组主类（纯客户端模组）。
 * 客户端配置和所有功能均在 {@code client} 包中注册，不包含任何服务端逻辑或自定义网络包。
 */
@Mod(EnsembleSync.MODID)
public final class EnsembleSync {
    public static final String MODID = "immersive_melodies_ensemble_sync";

    public static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(MODID, path);
    }
}
