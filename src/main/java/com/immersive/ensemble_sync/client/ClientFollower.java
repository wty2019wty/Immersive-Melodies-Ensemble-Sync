package com.immersive.ensemble_sync.client;

import immersive_melodies.item.InstrumentItem;
import immersive_melodies.network.c2s.ItemActionMessage;
import immersive_melodies.network.c2s.TrackToggleMessage;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * 纯客户端跟随（目标可以是玩家或生物）：
 * 1. 通过原版 C2S 包（ItemActionMessage / TrackToggleMessage）把自己的服务端状态切换到目标曲目；
 * 2. 每 tick 在本地用原版 MelodyProgress.overwrite 把播放位置对齐到目标的 START_TIME；
 * 3. 根据目标的播放/暂停状态切换自己的播放/暂停。
 *
 * 防误触：目标与自己的物品组件都存在网络同步延迟，逐刻反应容易读到中间状态。
 * 因此依赖组件的“软停止条件”与“目标播放状态镜像”都带有
 * {@link #STOP_GRACE_TICKS} / {@link #TARGET_STATE_GRACE_TICKS} 刻的宽限，
 * 条件持续成立才生效；位置与身份类硬条件（目标实体消失、超出距离、手中没有乐器）仍立即生效。
 */
public final class ClientFollower {
    private static final int SERVER_UPDATE_TIMEOUT_TICKS = 100;
    private static final int STATE_CHANGE_GRACE_TICKS = 40;
    /** 软停止条件的宽限刻数：组件同步延迟导致的短暂异常不触发停止。 */
    private static final int STOP_GRACE_TICKS = 10;
    /** 目标播放状态的镜像宽限刻数：观察值持续该刻数后才镜像，避免多余的暂停/恢复包。 */
    private static final int TARGET_STATE_GRACE_TICKS = 10;
    private static final int MAX_SYNCED_TRACK_INDEX = 16;

    private static Integer targetEntityId;
    private static ResourceLocation followedMelody;
    private static boolean wePaused;
    private static boolean activated;
    private static int ticksWaitingForActivation;
    private static int stateChangeGraceTicks;

    /** 软停止条件已连续成立的刻数；清零表示条件恢复。 */
    private static int stopGraceTicks;
    /** 已通过去抖窗口确认的目标播放状态，镜像决策以它为准。 */
    private static boolean mirroredTargetPlaying;
    private static boolean pendingTargetPlaying;
    private static int pendingTargetPlayingTicks;

    private ClientFollower() {
    }

    public static boolean start(PlayerMusicState target, boolean syncTracks) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null) {
            return false;
        }
        if (!hasAnyInstrument(mc.player)) {
            ClientActions.message(mc, "message.immersive_melodies_ensemble_sync.follow.no_instrument", true);
            return false;
        }

        ResourceLocation melody = target.melody();
        // 原版包：把服务端物品切换为同一曲目并从当前刻开始
        PacketDistributor.sendToServer(ItemActionMessage.fromStateAndMelody(ItemActionMessage.State.PLAY, melody));

        if (syncTracks) {
            syncTracksToServer(mc, melody, target.entityId());
        }

        // 目标未处于演奏状态（暂停/仅选择）时，自己也保持暂停以镜像曲目选择
        boolean targetStopped = !target.playing();
        if (targetStopped) {
            PacketDistributor.sendToServer(ItemActionMessage.fromState(ItemActionMessage.State.PAUSE));
        }

        targetEntityId = target.entityId();
        followedMelody = melody;
        wePaused = targetStopped;
        activated = false;
        ticksWaitingForActivation = 0;
        stateChangeGraceTicks = 0;
        stopGraceTicks = 0;
        mirroredTargetPlaying = !targetStopped;
        pendingTargetPlaying = !targetStopped;
        pendingTargetPlayingTicks = 0;

        ClientActions.message(mc, "message.immersive_melodies_ensemble_sync.follow.success", false,
                target.name(),
                ClientStateCache.melodyComponent(melody, ClientStateCache.melodyDisplayName(melody)));
        return true;
    }

    public static void clear() {
        targetEntityId = null;
        followedMelody = null;
        wePaused = false;
        activated = false;
        ticksWaitingForActivation = 0;
        stateChangeGraceTicks = 0;
        stopGraceTicks = 0;
        pendingTargetPlayingTicks = 0;
    }

    /**
     * 每个客户端游戏刻调用。
     */
    public static void tick(Minecraft mc) {
        if (targetEntityId == null || followedMelody == null) {
            return;
        }
        if (mc.player == null || mc.level == null) {
            clear();
            return;
        }

        Entity entity = mc.level.getEntity(targetEntityId);
        if (!(entity instanceof LivingEntity target)) {
            stopLost(mc);
            return;
        }
        double range = ClientConfig.SYNC_RANGE.get();
        if (mc.player.distanceTo(target) > range * 2.0) {
            stopLost(mc);
            return;
        }

        // 检查自己手中的乐器是否已经切换到目标曲目，以及是否被用户手动暂停/切歌
        boolean anyInstrument = false;
        boolean anyMatch = false;
        boolean anyOther = false;
        boolean ownPaused = false;
        for (ItemStack stack : mc.player.getHandSlots()) {
            if (!(stack.getItem() instanceof InstrumentItem instrument)) {
                continue;
            }
            anyInstrument = true;
            if (stack.has(InstrumentItem.MELODY) && followedMelody.equals(stack.get(InstrumentItem.MELODY))) {
                anyMatch = true;
                if (instrument.isPaused(stack)) {
                    ownPaused = true;
                }
            } else {
                anyOther = true;
            }
        }
        if (!anyInstrument) {
            stopLost(mc);
            return;
        }
        if (!activated) {
            if (anyMatch) {
                activated = true;
                stateChangeGraceTicks = 0;
            } else {
                ticksWaitingForActivation++;
                if (ticksWaitingForActivation > SERVER_UPDATE_TIMEOUT_TICKS) {
                    stopLost(mc);
                }
                return;
            }
        }

        // 软停止条件：目标曲目或自己手中的曲目依赖组件同步，需持续成立超过宽限期才生效，避免误触
        ItemStack targetStack = ClientStateCache.findMelodyInstrument(target);
        ResourceLocation targetMelody = targetStack == null ? null : targetStack.get(InstrumentItem.MELODY);
        boolean targetSwitched = targetStack == null || targetMelody == null || !followedMelody.equals(targetMelody);
        boolean ownSwitched = anyOther || !anyMatch;
        if (targetSwitched || ownSwitched) {
            stopGraceTicks++;
            if (stopGraceTicks <= STOP_GRACE_TICKS) {
                return;
            }
            if (targetSwitched) {
                stopLost(mc);
            } else {
                // 用户自己切换了曲目或取消选择，停止跟随
                clear();
            }
            return;
        }
        stopGraceTicks = 0;

        if (stateChangeGraceTicks > 0) {
            stateChangeGraceTicks--;
        }

        // 目标播放状态去抖：观察值持续 TARGET_STATE_GRACE_TICKS 刻后才确认并镜像
        InstrumentItem targetInstrument = (InstrumentItem) targetStack.getItem();
        Long targetStart = targetStack.get(InstrumentItem.START_TIME);
        boolean observedPlaying = targetInstrument.isPlaying(targetStack) && targetStart != null;
        if (observedPlaying != mirroredTargetPlaying) {
            if (pendingTargetPlaying != observedPlaying) {
                pendingTargetPlaying = observedPlaying;
                pendingTargetPlayingTicks = 0;
            }
            pendingTargetPlayingTicks++;
            if (pendingTargetPlayingTicks >= TARGET_STATE_GRACE_TICKS) {
                mirroredTargetPlaying = observedPlaying;
                pendingTargetPlayingTicks = 0;
            }
        } else {
            pendingTargetPlayingTicks = 0;
            pendingTargetPlaying = observedPlaying;
        }

        if (mirroredTargetPlaying) {
            if (wePaused) {
                // 目标恢复演奏：自己也恢复
                PacketDistributor.sendToServer(ItemActionMessage.fromState(ItemActionMessage.State.CONTINUE));
                wePaused = false;
                stateChangeGraceTicks = STATE_CHANGE_GRACE_TICKS;
            } else if (ownPaused && stateChangeGraceTicks <= 0) {
                // 目标仍在演奏但自己处于暂停：视为用户手动暂停，停止跟随
                clear();
            }
            // 本地播放进度由 ClientEnsembleAligner 按“同曲目、最早开始者优先”统一对齐
        } else {
            if (!wePaused) {
                // 目标暂停/停止：自己也暂停
                PacketDistributor.sendToServer(ItemActionMessage.fromState(ItemActionMessage.State.PAUSE));
                wePaused = true;
                stateChangeGraceTicks = STATE_CHANGE_GRACE_TICKS;
            } else if (!ownPaused && stateChangeGraceTicks <= 0) {
                // 目标仍暂停但自己处于演奏：视为用户手动恢复，停止跟随
                clear();
            }
        }
    }

    private static boolean hasAnyInstrument(LocalPlayer player) {
        for (ItemStack stack : player.getHandSlots()) {
            if (stack.getItem() instanceof InstrumentItem) {
                return true;
            }
        }
        return false;
    }

    private static void syncTracksToServer(Minecraft mc, ResourceLocation melody, int entityId) {
        List<Integer> targetTracks = List.of();
        if (mc.level != null) {
            Entity entity = mc.level.getEntity(entityId);
            if (entity instanceof LivingEntity target) {
                ItemStack targetStack = ClientStateCache.findMelodyInstrument(target);
                if (targetStack != null) {
                    targetTracks = targetStack.getOrDefault(InstrumentItem.TRACKS, List.of());
                }
            }
        }

        Set<Integer> wanted = new HashSet<>();
        for (int track : targetTracks) {
            if (track >= 0) {
                wanted.add(track);
            }
        }
        for (int i = 0; i < MAX_SYNCED_TRACK_INDEX; i++) {
            PacketDistributor.sendToServer(new TrackToggleMessage(melody, i, wanted.contains(i)));
        }
        for (int track : wanted) {
            if (track >= MAX_SYNCED_TRACK_INDEX) {
                PacketDistributor.sendToServer(new TrackToggleMessage(melody, track, true));
            }
        }
    }

    private static void stopLost(Minecraft mc) {
        clear();
        ClientActions.message(mc, "message.immersive_melodies_ensemble_sync.follow.lost", false);
    }
}