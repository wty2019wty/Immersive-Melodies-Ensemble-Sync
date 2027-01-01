package com.immersive.ensemble_sync.client;

import com.immersive.ensemble_sync.EnsembleSync;
import immersive_melodies.client.gui.ImmersiveMelodiesScreen;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ScreenEvent;
import net.minecraft.client.gui.screens.Screen;

@EventBusSubscriber(modid = EnsembleSync.MODID, value = Dist.CLIENT)
public final class ClientScreenEvents {
    private ClientScreenEvents() {}

    @SubscribeEvent
    public static void openBook(ScreenEvent.Opening event) {
        Screen screen = event.getNewScreen();
        // 仅接管原版屏幕本身；其他模组已以子类替换的界面直接放行，避免丢弃其状态与逻辑。
        if (screen != null && screen.getClass() == ImmersiveMelodiesScreen.class) {
            event.setNewScreen(new MelodyBookScreen());
        }
    }
}
