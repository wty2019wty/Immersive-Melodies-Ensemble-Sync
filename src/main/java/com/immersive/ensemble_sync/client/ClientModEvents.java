package com.immersive.ensemble_sync.client;

import com.immersive.ensemble_sync.EnsembleSync;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;

/**
 * 客户端模组事件：注册按键绑定和 HUD 图层。
 * NeoForge 会根据监听事件类型（IModBusEvent）自动将其注册到模组总线。
 */
@EventBusSubscriber(modid = EnsembleSync.MODID, value = Dist.CLIENT)
public final class ClientModEvents {
    private ClientModEvents() {
    }

    @SubscribeEvent
    public static void registerKeys(RegisterKeyMappingsEvent event) {
        event.register(ClientKeys.OPEN_PANEL);
        event.register(ClientKeys.FOLLOW_NEAREST);
    }

    @SubscribeEvent
    public static void registerGuiLayers(RegisterGuiLayersEvent event) {
        event.registerAbove(VanillaGuiLayers.HOTBAR, EnsembleSync.id("ensemble_hud"), new EnsembleHudLayer());
    }
}
