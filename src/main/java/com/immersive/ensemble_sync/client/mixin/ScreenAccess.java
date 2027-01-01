package com.immersive.ensemble_sync.client.mixin;

import immersive_melodies.client.gui.ImmersiveMelodiesScreen;
import net.minecraft.resources.ResourceLocation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/**
 * 核心状态访问器（必需配置）：{@code selected} 决定当前选中曲目，
 * 缺失时应由必需 mixin 在启动期明确失败，而不是渲染期才崩溃。
 * 错误提示字段已拆到 {@link ScreenErrorAccess}（可选配置）。
 */
@Mixin(value = ImmersiveMelodiesScreen.class, remap = false)
public interface ScreenAccess {
    @Accessor("selected") ResourceLocation ensembleSync$selected();
}
