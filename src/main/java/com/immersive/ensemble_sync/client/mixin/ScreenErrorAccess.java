package com.immersive.ensemble_sync.client.mixin;

import immersive_melodies.client.gui.ImmersiveMelodiesScreen;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/**
 * 仅供错误提示使用的可选访问器：已放在可选 mixin 配置中。
 * 上游改名 {@code error}/{@code lastError} 时整个可选 mixin 失效，
 * 调用方必须先做可用性检查后再读取，核心状态 {@code selected} 不受影响。
 */
@Mixin(value = ImmersiveMelodiesScreen.class, remap = false)
public interface ScreenErrorAccess {
    @Accessor("error") Component ensembleSync$error();
    @Accessor("lastError") long ensembleSync$lastError();
}
