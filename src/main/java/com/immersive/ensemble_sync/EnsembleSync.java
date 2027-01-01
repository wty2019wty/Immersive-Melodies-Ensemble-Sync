package com.immersive.ensemble_sync;

import net.minecraft.resources.ResourceLocation;
import net.neoforged.fml.common.Mod;

/**
 * 合奏同步附属模组主类（纯客户端模组）。
 * 客户端配置和所有功能均在 {@code client} 包中注册，不包含任何服务端逻辑或自定义网络包。
 * MODID 必须与 gradle.properties 的 mod_id 保持一致，构建期由模板校验加载期一致性。
 */
@Mod(EnsembleSync.MODID)
public final class EnsembleSync {
    public static final String MODID = "immersive_melodies_ensemble_sync";

    /** 本模组命名空间下的资源 ID；保留公开 API，避免外部 addon 编译断裂。 */
    public static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(MODID, path);
    }
}
