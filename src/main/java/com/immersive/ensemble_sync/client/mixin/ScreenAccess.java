package com.immersive.ensemble_sync.client.mixin;

import immersive_melodies.client.gui.ImmersiveMelodiesScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/**
 * selected 为核心状态（必需）；error/lastError 仅用于错误提示，
 * 已在 mixins.json 中拆到可选配置，上游改名时只丢提示不崩溃。
 */
@Mixin(value = ImmersiveMelodiesScreen.class, remap = false)
public interface ScreenAccess {
    @Accessor("selected") ResourceLocation ensembleSync$selected();
    @Accessor("error") Component ensembleSync$error();
    @Accessor("lastError") long ensembleSync$lastError();
}
