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
        // 用 instanceof 兼容先以子类替换原屏的其他模组；MelodyBookScreen 本身也是子类，仅排除自身以防重复替换。
        if (screen instanceof ImmersiveMelodiesScreen && screen.getClass() != MelodyBookScreen.class) {
            event.setNewScreen(new MelodyBookScreen());
        }
    }
}
