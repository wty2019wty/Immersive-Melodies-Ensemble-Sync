package com.immersive.ensemble_sync.client.mixin;

import immersive_melodies.client.gui.widget.MelodyListWidget;
import net.minecraft.resources.ResourceLocation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(value = MelodyListWidget.MelodyEntry.class, remap = false)
public interface EntryAccess {
    @Accessor("identifier") ResourceLocation ensembleSync$id();
    @Accessor("onPress") Runnable ensembleSync$action();
}
