package com.immersive.ensemble_sync.client;

import com.immersive.ensemble_sync.EnsembleSync;
import net.minecraft.client.Minecraft;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;

/**
 * 客户端游戏总线事件：驱动纯客户端跟随的每刻更新。
 * 本模组不注册任何快捷键，所有交互都在原版乐器选曲界面的合奏侧栏中完成。
 */
@EventBusSubscriber(modid = EnsembleSync.MODID, value = Dist.CLIENT)
public final class ClientGameEvents {
    private ClientGameEvents() {
    }

    @SubscribeEvent
    public static void onClientTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        ClientFollower.tick(mc);
        ClientEnsembleAligner.tick(mc);
        ClientEnsembleNotifier.tick(mc);
    }
}
