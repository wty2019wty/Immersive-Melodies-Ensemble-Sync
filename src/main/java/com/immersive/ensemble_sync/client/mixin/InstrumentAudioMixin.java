package com.immersive.ensemble_sync.client.mixin;

import com.immersive.ensemble_sync.client.ClientMusicPreferences;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.immersive.ensemble_sync.client.ClientStateCache;
import immersive_melodies.client.sound.CancelableSoundInstance;
import immersive_melodies.item.InstrumentItem;
import immersive_melodies.resources.Note;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * 音频过滤与界面“已静音”标记使用同一取数口径：
 * 都经 ClientStateCache.effectiveMelodyOf（已有进度优先、回退物品组件），避免切换数刻内标记与发声相反。
 * 自由演奏没有曲目 ID，song=null 时只匹配乐器、类型与演奏者规则（含对自己的演奏者规则，
 * 此时本机无声但仍按原版广播，语义与界面过滤一致）。
 */
@Mixin(value = InstrumentItem.class, remap = false)
abstract class InstrumentAudioMixin {
    @WrapOperation(method = "inventoryClientTick", at = @At(value = "INVOKE",
            target = "Limmersive_melodies/item/InstrumentItem;playNote(Lnet/minecraft/world/entity/Entity;Limmersive_melodies/resources/Note;JZ)Limmersive_melodies/client/sound/CancelableSoundInstance;"))
    private CancelableSoundInstance ensembleSync$filterPlayback(InstrumentItem instrument, Entity source,
            Note note, long time, boolean primary, Operation<CancelableSoundInstance> original) {
        if (ClientMusicPreferences.muted(source, instrument, ClientStateCache.effectiveMelodyOf(source))) {
            return ClientMusicPreferences.SILENT;
        }
        return original.call(instrument, source, note, time, primary);
    }

    @Inject(method = "playNote(Lnet/minecraft/world/entity/Entity;Limmersive_melodies/resources/Note;J)Limmersive_melodies/client/sound/CancelableSoundInstance;",
            at = @At("HEAD"), cancellable = true)
    private void ensembleSync$filterKeyboard(Entity source, Note note, long time,
            CallbackInfoReturnable<CancelableSoundInstance> result) {
        if (ClientMusicPreferences.muted(source, (InstrumentItem) (Object) this, null)) {
            result.setReturnValue(ClientMusicPreferences.SILENT);
        }
    }
}
