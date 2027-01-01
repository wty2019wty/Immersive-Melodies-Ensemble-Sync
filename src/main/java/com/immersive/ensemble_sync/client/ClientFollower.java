package com.immersive.ensemble_sync.client;

import immersive_melodies.item.InstrumentItem;
import immersive_melodies.network.c2s.ItemActionMessage;
import immersive_melodies.network.c2s.TrackToggleMessage;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * 纯客户端跟随（目标可以是玩家或生物）：
 * 1. 通过原版 C2S 包（ItemActionMessage / TrackToggleMessage）把自己的服务端状态切换到目标曲目；
 * 2. 根据目标的播放/暂停状态切换自己的播放/暂停；
 * 3. 播放位置不在本类中直接改写：{@code forceDisableAutoSync} 开启时由
 *    {@link ClientEnsembleAligner} 按“同曲目、最早开始者优先”统一对齐，关闭时由原版
 *    autoSynchronize 负责。
 *
 * 防误触：目标与自己的物品组件都存在网络同步延迟，逐刻反应容易读到中间状态。
 * 因此依赖组件的“软停止条件”与“目标播放状态镜像”都带有
 * {@link #STOP_GRACE_TICKS} / {@link #TARGET_STATE_GRACE_TICKS} 刻的宽限，
 * 条件持续成立才生效；位置与身份类硬条件（目标实体消失、超出距离、切换维度、手中没有乐器）仍立即生效。
 */
/**
 * 所有公开静态方法必须在客户端主线程调用，并与 {@code ClientGameEvents} 的每刻驱动保持顺序：
 * 跟随的本地状态先完整建立，网络包再发送，避免“已发包但本地状态未建立”的不一致。
 */
public final class ClientFollower {
    private static final int SERVER_UPDATE_TIMEOUT_TICKS = 100;
    private static final int STATE_CHANGE_GRACE_TICKS = 40;
    /** 软停止条件的宽限刻数：组件同步延迟导致的短暂异常不触发停止。 */
    private static final int STOP_GRACE_TICKS = 10;
    /** 目标播放状态的镜像宽限刻数：观察值持续该刻数后才镜像，避免多余的暂停/恢复包。 */
    private static final int TARGET_STATE_GRACE_TICKS = 10;
    private static final int MAX_SYNCED_TRACK_INDEX = 16;
    /** 音轨同步一次最多发出的包数；对端轨道索引异常时只同步到可信上限内，避免阻塞主线程。 */
    private static final int MAX_TRACK_SYNC_PACKETS = 256;

    /** 跟随开始时所在的客户端世界；切换维度/世界后同一实体 ID 可能对应其它实体，需要立即停止跟随。 */
    private static ClientLevel lastLevel;
    private static Integer targetEntityId;
    private static ResourceLocation followedMelody;
    private static boolean wePaused;
    /** 已发送到服务端的音轨同步仍待对端组件稳定时复核一次，避免启动瞬间的延迟读值。 */
    private static boolean trackSyncPending;
    /** 跟随时锁定的自己那件乐器所处的手，后续判断统一只看这一件，双手规则一致。 */
    private static InteractionHand trackedHand;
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
        if (melody == null || target.name() == null) {
            return false;
        }
        // 先按实体 ID 重新定位目标并核对曲目，避免信任缓存的状态发出失效的跟随包
        Entity liveTarget = mc.level.getEntity(target.entityId());
        if (!(liveTarget instanceof LivingEntity livingTarget)) {
            ClientActions.message(mc, "message.immersive_melodies_ensemble_sync.follow.no_target", true);
            return false;
        }
        PlayerMusicState liveState = ClientStateCache.effectiveStateOf(livingTarget);
        if (liveState == null || !melody.equals(liveState.melody())) {
            ClientActions.message(mc, "message.immersive_melodies_ensemble_sync.follow.no_target", true);
            return false;
        }
        if (targetEntityId != null && targetEntityId == target.entityId() && melody.equals(followedMelody)) {
            return true;
        }
        boolean targetStopped = !target.playing();
        // 先锁定要跟随的那件乐器（已选目标曲目优先），此后开始/暂停判断都只看这件，双手规则统一
        trackedHand = findInstrumentHand(mc.player, melody);

        // 本地状态先完整建立，再发网络包；避免发送中途异常留下“正在播放却没有跟随状态”的不一致
        lastLevel = mc.level;
        targetEntityId = target.entityId();
        followedMelody = melody;
        wePaused = targetStopped;
        trackSyncPending = syncTracks;
        activated = false;
        ticksWaitingForActivation = 0;
        // 已发送 PLAY/PAUSE 包，必须等待服务端同步回物品组件后再判断本地暂停状态，避免刚启动就被误判为手动操作
        stateChangeGraceTicks = STATE_CHANGE_GRACE_TICKS;
        stopGraceTicks = 0;
        mirroredTargetPlaying = !targetStopped;
        pendingTargetPlaying = !targetStopped;
        pendingTargetPlayingTicks = 0;

        try {
            // 与原版服务端 ItemActionMessage 处理顺序一致：PLAY 切换曲目后先保存音轨，
            // 再 PAUSE 镜像暂停状态；开始播放时不会快照这一次的轨道集合外的值。
            PacketDistributor.sendToServer(ItemActionMessage.fromStateAndMelody(ItemActionMessage.State.PLAY, melody));
            if (syncTracks) {
                syncTracksToServer(mc, melody, target.entityId());
            }
            if (targetStopped) {
                PacketDistributor.sendToServer(ItemActionMessage.fromState(ItemActionMessage.State.PAUSE));
            }
        } catch (RuntimeException error) {
            clear();
            ClientActions.message(mc, "message.immersive_melodies_ensemble_sync.follow.no_target", true);
            return false;
        }

        ClientActions.message(mc, "message.immersive_melodies_ensemble_sync.follow.success", false,
                target.name(),
                ClientStateCache.melodyComponent(melody, ClientStateCache.melodyDisplayName(melody)));
        return true;
    }

    public static void clear() {
        targetEntityId = null;
        followedMelody = null;
        wePaused = false;
        trackSyncPending = false;
        trackedHand = null;
        activated = false;
        ticksWaitingForActivation = 0;
        stateChangeGraceTicks = 0;
        stopGraceTicks = 0;
        mirroredTargetPlaying = false;
        pendingTargetPlaying = false;
        pendingTargetPlayingTicks = 0;
        lastLevel = null;
    }

    /**
     * 每个客户端游戏刻调用。
     */
    public static void tick(Minecraft mc) {
        // 无活跃跟随时仍要释放旧世界引用，不能直接返回把强引用永久留在静态字段里
        if (targetEntityId == null || followedMelody == null) {
            if (lastLevel != null && (mc.level == null || lastLevel != mc.level)) {
                lastLevel = null;
            }
            return;
        }
        if (mc.player == null || mc.level == null) {
            lastLevel = null;
            clear();
            return;
        }
        if (lastLevel != mc.level) {
            // 切换维度或世界后实体 ID 可能被复用，直接停止跟随而不是猜测新实体
            lastLevel = mc.level;
            clear();
            return;
        }

        Entity entity = mc.level.getEntity(targetEntityId);
        if (!(entity instanceof LivingEntity target)) {
            stopLost(mc);
            return;
        }
        double range = ClientConfig.SYNC_RANGE.get();
        if (mc.player.distanceTo(target) > range) {
            stopLost(mc);
            return;
        }

        // 检查自己手中是否有目标曲目的乐器，以及是否被用户手动暂停/切歌；只看启动时锁定的那件
        boolean anyInstrument = false;
        boolean anyMatch = false;
        ItemStack handStack = trackedHand != null ? mc.player.getItemInHand(trackedHand) : ItemStack.EMPTY;
        for (ItemStack stack : mc.player.getHandSlots()) {
            if (!(stack.getItem() instanceof InstrumentItem)) {
                continue;
            }
            anyInstrument = true;
            if (stack == handStack || followedMelody.equals(stack.get(InstrumentItem.MELODY))) {
                if (stack.has(InstrumentItem.MELODY) && followedMelody.equals(stack.get(InstrumentItem.MELODY))) {
                    anyMatch = true;
                }
            }
        }
        if (!anyMatch && trackedHand != null) {
            // 锁定乐器被换走/换曲时，允许在另一只手中重新找到同一曲目的乐器再锁定
            InteractionHand found = findInstrumentHand(mc.player, followedMelody);
            if (found != null) {
                trackedHand = found;
                anyMatch = true;
                handStack = mc.player.getItemInHand(found);
            }
        }
        if (!anyInstrument) {
            stopWithMessage(mc, "message.immersive_melodies_ensemble_sync.follow.lost_no_instrument");
            return;
        }
        if (!activated) {
            if (anyMatch) {
                activated = true;
                ticksWaitingForActivation = 0;
                // 服务端刚完成曲目切换，重新给予完整宽限期再判断本地暂停状态
                stateChangeGraceTicks = STATE_CHANGE_GRACE_TICKS;
            } else {
                ticksWaitingForActivation++;
                if (ticksWaitingForActivation > SERVER_UPDATE_TIMEOUT_TICKS) {
                    stopWithMessage(mc, "message.immersive_melodies_ensemble_sync.follow.timeout");
                }
                return;
            }
        }

        // 软停止条件：目标曲目或自己手中的曲目依赖组件同步，需持续成立超过宽限期才生效，避免误触
        // forceDisableAutoSync 关闭时目标的有效曲目可能被原版 autoSynchronize 覆盖，这里读取与界面一致的有效状态
        PlayerMusicState targetState = ClientStateCache.effectiveStateOf(target);
        boolean targetSwitched = targetState == null || !followedMelody.equals(targetState.melody());
        // 只以启动时锁定的那件乐器判断自己是否切歌；双手同时持乐器时不因另一件而误停
        ItemStack ownStack = trackedHand != null ? mc.player.getItemInHand(trackedHand)
                : ClientStateCache.findMelodyInstrument(mc.player);
        boolean ownSwitched = ownStack == null || ownStack.isEmpty() || !anyMatch
                || !followedMelody.equals(ownStack.get(InstrumentItem.MELODY));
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
        boolean observedPlaying = targetState.playing();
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

        InstrumentItem ownInstrument = (InstrumentItem) ownStack.getItem();
        boolean ownPaused = !(ownInstrument.isPlaying(ownStack) && ownStack.get(InstrumentItem.START_TIME) != null);

        // 音轨同步已激活且目标组件稳定后，若观察值与启动时不同再补同步一次，避免启动瞬间延迟读值
        if (trackSyncPending && activated) {
            syncTracksToServer(mc, followedMelody, targetEntityId);
            trackSyncPending = false;
        }

        if (mirroredTargetPlaying) {
            if (!ownPaused) {
                // 已经在播放（宽限期内用户手动恢复或服务端镜像）时不要重复发 CONTINUE，避免从头重启
                wePaused = false;
            } else if (wePaused) {
                PacketDistributor.sendToServer(ItemActionMessage.fromState(ItemActionMessage.State.CONTINUE));
                wePaused = false;
                stateChangeGraceTicks = STATE_CHANGE_GRACE_TICKS;
            } else if (stateChangeGraceTicks <= 0) {
                stopWithMessage(mc, "message.immersive_melodies_ensemble_sync.follow.sync_mismatch");
            }
            // 本地播放进度由 ClientEnsembleAligner 按“同曲目、最早开始者优先”统一对齐
        } else {
            if (ownPaused) {
                wePaused = true;
            } else if (!wePaused) {
                PacketDistributor.sendToServer(ItemActionMessage.fromState(ItemActionMessage.State.PAUSE));
                wePaused = true;
                stateChangeGraceTicks = STATE_CHANGE_GRACE_TICKS;
            } else if (stateChangeGraceTicks <= 0) {
                stopWithMessage(mc, "message.immersive_melodies_ensemble_sync.follow.sync_mismatch");
            }
        }
    }

    /** 在双手中定位持有目标曲目的乐器：命中目标曲目优先，其次退回第一件已选曲乐器，找不到返回 null。 */
    private static InteractionHand findInstrumentHand(LocalPlayer player, ResourceLocation melody) {
        InteractionHand fallback = null;
        for (InteractionHand hand : InteractionHand.values()) {
            ItemStack stack = player.getItemInHand(hand);
            if (stack.getItem() instanceof InstrumentItem && stack.has(InstrumentItem.MELODY)) {
                if (melody.equals(stack.get(InstrumentItem.MELODY))) {
                    return hand;
                }
                if (fallback == null) {
                    fallback = hand;
                }
            }
        }
        return fallback;
    }

    private static boolean hasAnyInstrument(LocalPlayer player) {
        for (ItemStack stack : player.getHandSlots()) {
            if (stack.getItem() instanceof InstrumentItem) {
                return true;
            }
        }
        return false;
    }

    /**
     * 把目标启用的音轨同步到服务端自己的音轨设置。
     * 注意：原版 TrackToggleMessage 修改的是服务端持久化的个人音轨偏好，停止跟随后不会自动恢复。
     */
    private static void syncTracksToServer(Minecraft mc, ResourceLocation melody, int entityId) {
        if (mc.level == null) {
            return;
        }
        Entity entity = mc.level.getEntity(entityId);
        if (!(entity instanceof LivingEntity target)) {
            // 目标已不可见时不做任何修改，避免误改自己的音轨偏好
            return;
        }
        ItemStack targetStack = ClientStateCache.findMelodyInstrument(target);
        if (targetStack == null) {
            return;
        }

        List<Integer> targetTracks = targetStack.getOrDefault(InstrumentItem.TRACKS, List.of());
        // 原版中空 TRACKS 列表表示“启用全部轨道”：对全部已知轨道发送禁用即可把服务端启用集合清空，
        // 空集合在原版语义下即为全部启用
        boolean allTracks = targetTracks.isEmpty();
        Set<Integer> wanted = new HashSet<>();
        if (!allTracks) {
            for (int track : targetTracks) {
                if (track >= 0) {
                    wanted.add(track);
                }
            }
            if (wanted.isEmpty()) {
                // 目标列表中全是非法索引时不发送开关，避免把自己的已有配置清空
                return;
            }
        }

        int loadedTrackCount = ClientStateCache.loadedMelodyTrackCount(melody);
        // 覆盖原版可能使用的全部轨道索引，避免 >15 的旧启用轨道残留；但发包总数有硬上限，
        // 对端出现异常大索引时直接放弃同步本次，而不是近乎无上限地发送
        int scanLimit = Math.max(MAX_SYNCED_TRACK_INDEX, loadedTrackCount > 0 ? loadedTrackCount : 0);
        for (int track : wanted) {
            scanLimit = Math.max(scanLimit, track + 1);
            if (scanLimit > MAX_TRACK_SYNC_PACKETS) {
                return;
            }
        }
        if (scanLimit > MAX_TRACK_SYNC_PACKETS) {
            return;
        }
        for (int i = 0; i < scanLimit; i++) {
            PacketDistributor.sendToServer(new TrackToggleMessage(melody, i, wanted.contains(i)));
        }
    }

    private static void stopLost(Minecraft mc) {
        stopWithMessage(mc, "message.immersive_melodies_ensemble_sync.follow.lost");
    }

    private static void stopWithMessage(Minecraft mc, String translationKey) {
        clear();
        ClientActions.message(mc, translationKey, false);
    }
}
