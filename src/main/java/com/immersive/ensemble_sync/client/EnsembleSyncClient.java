package com.immersive.ensemble_sync.client;

import com.immersive.ensemble_sync.EnsembleSync;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.neoforge.client.gui.ConfigurationScreen;
import net.neoforged.neoforge.client.gui.IConfigScreenFactory;

/**
 * 仅在客户端加载的模组入口，负责注册客户端配置。
 */
@Mod(value = EnsembleSync.MODID, dist = Dist.CLIENT)
public final class EnsembleSyncClient {
    public EnsembleSyncClient(ModContainer container) {
        container.registerConfig(ModConfig.Type.CLIENT, ClientConfig.SPEC);
        container.registerExtensionPoint(IConfigScreenFactory.class, ConfigurationScreen::new);
    }
}
