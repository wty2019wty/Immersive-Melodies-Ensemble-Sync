package com.immersive.ensemble_sync.client;

import com.immersive.ensemble_sync.EnsembleSync;
import immersive_melodies.client.gui.ImmersiveMelodiesScreen;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ScreenEvent;

@EventBusSubscriber(modid = EnsembleSync.MODID, value = Dist.CLIENT)
public final class ClientScreenEvents {
    private ClientScreenEvents() {}

    @SubscribeEvent
    public static void openBook(ScreenEvent.Opening event) {
        if (event.getNewScreen() != null && event.getNewScreen().getClass() == ImmersiveMelodiesScreen.class) {
            event.setNewScreen(new MelodyBookScreen());
        }
    }
}
