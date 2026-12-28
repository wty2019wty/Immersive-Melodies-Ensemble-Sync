package com.immersive.ensemble_sync.client.mixin;

import immersive_melodies.client.gui.ImmersiveMelodiesScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(value = ImmersiveMelodiesScreen.class, remap = false)
public interface ScreenAccess {
    @Accessor("selected") ResourceLocation ensembleSync$selected();
    @Accessor("error") Component ensembleSync$error();
    @Accessor("lastError") long ensembleSync$lastError();
}
