package com.immersive.ensemble_sync.client;

import com.immersive.ensemble_sync.EnsembleSync;
import immersive_melodies.client.gui.ImmersiveMelodiesScreen;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ScreenEvent;

/**
 * 把合奏侧栏集成到原版 Immersive Melodies 乐器选曲界面。
 */
@EventBusSubscriber(modid = EnsembleSync.MODID, value = Dist.CLIENT)
public final class ClientScreenEvents {
    private ClientScreenEvents() {
    }

    @SubscribeEvent
    public static void onScreenRender(ScreenEvent.Render.Post event) {
        if (event.getScreen() instanceof ImmersiveMelodiesScreen screen) {
            MelodyScreenOverlay.render(screen, event.getGuiGraphics(), event.getMouseX(), event.getMouseY());
        }
    }

    @SubscribeEvent
    public static void onMousePressed(ScreenEvent.MouseButtonPressed.Pre event) {
        if (event.getScreen() instanceof ImmersiveMelodiesScreen screen
                && MelodyScreenOverlay.mouseClicked(screen, event.getMouseX(), event.getMouseY(), event.getButton())) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void onMouseScrolled(ScreenEvent.MouseScrolled.Pre event) {
        if (event.getScreen() instanceof ImmersiveMelodiesScreen screen
                && MelodyScreenOverlay.mouseScrolled(screen, event.getScrollDeltaY())) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void onScreenClosing(ScreenEvent.Closing event) {
        if (event.getScreen() instanceof ImmersiveMelodiesScreen) {
            MelodyScreenOverlay.resetScroll();
        }
    }
}
