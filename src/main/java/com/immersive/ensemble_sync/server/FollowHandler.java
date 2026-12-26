package com.immersive.ensemble_sync.server;

import com.immersive.ensemble_sync.Config;
import immersive_melodies.item.InstrumentItem;
import immersive_melodies.resources.MelodyDescriptor;
import immersive_melodies.resources.MelodyLoader;
import immersive_melodies.resources.ServerMelodyManager;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * 在服务端执行“跟随某位玩家”的逻辑：
 * 把请求者手持乐器的曲目、起始时间、播放/暂停状态以及可选音轨设置同步为目标玩家的状态。
 */
public final class FollowHandler {
    private FollowHandler() {
    }

    public static void follow(ServerPlayer player, int targetEntityId, boolean syncTracks) {
        Entity entity = player.serverLevel().getEntity(targetEntityId);
        if (entity == player) {
            fail(player, "message.immersive_melodies_ensemble_sync.follow.self");
            return;
        }
        if (!(entity instanceof ServerPlayer target)) {
            fail(player, "message.immersive_melodies_ensemble_sync.follow.failed");
            return;
        }
        if (target.serverLevel() != player.serverLevel()) {
            fail(player, "message.immersive_melodies_ensemble_sync.follow.too_far");
            return;
        }

        double range = Config.SYNC_RANGE.get();
        if (player.distanceTo(target) > range) {
            fail(player, "message.immersive_melodies_ensemble_sync.follow.too_far");
            return;
        }

        ItemStack targetStack = findInstrumentWithMelody(target);
        if (targetStack == null) {
            fail(player, "message.immersive_melodies_ensemble_sync.follow.no_melody");
            return;
        }

        InstrumentItem targetInstrument = (InstrumentItem) targetStack.getItem();
        ResourceLocation melody = targetStack.get(InstrumentItem.MELODY);
        if (melody == null) {
            fail(player, "message.immersive_melodies_ensemble_sync.follow.no_melody");
            return;
        }

        Long targetStart = targetStack.get(InstrumentItem.START_TIME);
        Long targetPausedTime = targetStack.get(InstrumentItem.PAUSED_TIME);
        boolean targetPaused = targetInstrument.isPaused(targetStack);
        List<Integer> targetTracks = new ArrayList<>(targetStack.getOrDefault(InstrumentItem.TRACKS, List.of()));

        boolean foundInstrument = false;
        for (ItemStack stack : player.getHandSlots()) {
            if (!(stack.getItem() instanceof InstrumentItem instrument)) {
                continue;
            }
            foundInstrument = true;

            if (syncTracks) {
                applyTrackSettings(player, instrument, melody, targetTracks);
            }

            if (targetStart != null) {
                // 使用原版公开的 play(...) 重载，传入相同的世界刻起始时间即可对齐播放进度
                instrument.play(stack, melody, targetStart, player);
                if (targetPaused) {
                    // 目标处于暂停状态时，复制暂停标记与暂停时刻，保持双方状态完全一致
                    stack.set(InstrumentItem.PLAYING, false);
                    if (targetPausedTime != null) {
                        stack.set(InstrumentItem.PAUSED_TIME, targetPausedTime);
                    } else {
                        stack.remove(InstrumentItem.PAUSED_TIME);
                    }
                } else {
                    stack.set(InstrumentItem.PLAYING, true);
                    stack.remove(InstrumentItem.PAUSED_TIME);
                }
            } else {
                // 目标只选择了曲目但还没有开始计时
                stack.set(InstrumentItem.MELODY, melody);
                stack.set(InstrumentItem.PLAYING, !targetPaused);
                stack.remove(InstrumentItem.START_TIME);
                stack.remove(InstrumentItem.PAUSED_TIME);
                instrument.refreshTracks(stack, player);
            }
        }

        if (!foundInstrument) {
            fail(player, "message.immersive_melodies_ensemble_sync.follow.no_instrument");
            return;
        }

        player.displayClientMessage(Component.translatable(
                        "message.immersive_melodies_ensemble_sync.follow.success",
                        target.getDisplayName(),
                        getMelodyName(melody))
                .withStyle(ChatFormatting.GREEN), true);
    }

    /**
     * 查找玩家手中第一个已经选择了曲目的乐器；优先主手（getHandSlots 先返回主手）。
     */
    public static ItemStack findInstrumentWithMelody(Player player) {
        for (ItemStack stack : player.getHandSlots()) {
            if (stack.getItem() instanceof InstrumentItem && stack.has(InstrumentItem.MELODY)) {
                return stack;
            }
        }
        return null;
    }

    /**
     * 把目标玩家启用的音轨列表写入当前玩家对应乐器的服务端音轨设置。
     * 空列表表示启用全部音轨。
     */
    private static void applyTrackSettings(Player player, Item item, ResourceLocation melody, List<Integer> targetTracks) {
        ServerMelodyManager.MelodyTrackSettings settings = ServerMelodyManager.getSettings();
        String identifier = ServerMelodyManager.getIdentifier(player, item);

        Set<Integer> current = new HashSet<>(settings.getEnabledTracks(melody, identifier));
        for (int track : current) {
            settings.disableTrack(melody, identifier, track);
        }

        // 显式写入当前乐器的空集合，避免首次设置时回退到其他乐器的音轨配置
        settings.disableTrack(melody, identifier, -1);

        for (int track : targetTracks) {
            if (track >= 0) {
                settings.enableTrack(melody, identifier, track);
            }
        }
    }

    /**
     * 安全地解析曲目显示名，不触发磁盘读取或增删曲目索引。
     */
    public static String getMelodyName(ResourceLocation melody) {
        MelodyLoader.LazyMelody lazy = ServerMelodyManager.getDatapackMelodies().get(melody);
        if (lazy != null) {
            return lazy.name;
        }
        MelodyDescriptor descriptor = ServerMelodyManager.getIndex().getMelodies().get(melody);
        if (descriptor != null) {
            return descriptor.getName();
        }
        return melody.getPath();
    }

    private static void fail(ServerPlayer player, String translationKey) {
        player.displayClientMessage(Component.translatable(translationKey).withStyle(ChatFormatting.RED), true);
    }
}
