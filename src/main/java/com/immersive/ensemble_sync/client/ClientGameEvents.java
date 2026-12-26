package com.immersive.ensemble_sync.client;

import com.immersive.ensemble_sync.EnsembleSync;
import net.minecraft.client.Minecraft;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;

/**
 * 客户端游戏总线事件：处理按键输入。
 */
@EventBusSubscriber(modid = EnsembleSync.MODID, value = Dist.CLIENT)
public final class ClientGameEvents {
    private ClientGameEvents() {
    }

    @SubscribeEvent
    public static void onClientTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        ClientStateCache.tick();
        ClientFallbackFollower.tick(mc);

        while (ClientKeys.OPEN_PANEL.consumeClick()) {
            if (mc.player != null && mc.screen == null) {
                mc.setScreen(new EnsembleScreen());
            }
        }

        while (ClientKeys.FOLLOW_NEAREST.consumeClick()) {
            if (mc.player != null && mc.screen == null) {
                ClientActions.followNearest();
            }
        }
    }
}
