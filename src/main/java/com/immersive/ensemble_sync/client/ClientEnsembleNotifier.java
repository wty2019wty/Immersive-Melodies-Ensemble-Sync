package com.immersive.ensemble_sync.client;

import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceLocation;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 合奏聊天通知：
 * 比较每个游戏刻的合奏组变化，在聊天栏提示合奏开始、结束、玩家加入和退出。
 *
 * 防误触：其他玩家的物品组件存在同步延迟，逐刻 diff 可能读到中间状态，
 * 造成“加入 → 退出 → 加入”的刷屏。因此成员集合变化需连续保持
 * {@link #MEMBERSHIP_STABLE_TICKS} 刻才提交并通知。
 */
public final class ClientEnsembleNotifier {
    /** 合奏组成员变化需连续保持的刻数（0.5 秒），短于该时长的抖动不提交通知。 */
    private static final int MEMBERSHIP_STABLE_TICKS = 10;
    /** 待确认集合的最长等待刻数；成员持续小幅变化时到点强制提交一次最新集合，避免无限期不通知。 */
    private static final int PENDING_MAX_WAIT_TICKS = 60;
    /** 同一时刻批量加入/退出人数超过该阈值时合并为汇总消息，避免逐人刷屏。 */
    private static final int BATCH_MEMBER_THRESHOLD = 4;

    private static Object lastLevel;
    private static Map<ResourceLocation, Set<Integer>> previousGroups = new HashMap<>();
    private static Map<Integer, String> previousNames = new HashMap<>();
    private static Map<ResourceLocation, String> previousMelodyNames = new HashMap<>();

    /** 待确认的成员集合及其已保持的刻数，稳定后才与 previousGroups 比较并提交。 */
    private static Map<ResourceLocation, Set<Integer>> pendingGroups = new HashMap<>();
    private static int pendingStableTicks;
    private static int pendingWaitTicks;

    private ClientEnsembleNotifier() {
    }

    public static void tick(Minecraft mc, List<ClientStateCache.EntityState> states) {
        if (mc.level == null || mc.player == null) {
            reset();
            return;
        }
        if (mc.level != lastLevel) {
            lastLevel = mc.level;
            previousGroups = new HashMap<>();
            previousNames = new HashMap<>();
            previousMelodyNames = new HashMap<>();
            pendingGroups = new HashMap<>();
            pendingStableTicks = 0;
            pendingWaitTicks = 0;
        }

        LocalPlayer self = mc.player;
        Map<ResourceLocation, Set<Integer>> currentGroups = new HashMap<>();
        Map<Integer, String> currentNames = new HashMap<>();
        Map<ResourceLocation, String> currentMelodyNames = new HashMap<>();

        for (ClientStateCache.EntityState entry : states) {
            PlayerMusicState state = entry.state();
            currentNames.put(state.entityId(), state.name());
            currentMelodyNames.putIfAbsent(state.melody(), state.melodyName());
            if (state.playing() && state.inEnsemble()) {
                currentGroups.computeIfAbsent(state.melody(), key -> new HashSet<>()).add(state.entityId());
            }
        }

        // 成员稳定窗口：集合发生变化时重新计时，持续 MEMBERSHIP_STABLE_TICKS 刻一致后才提交通知；
        // 观察到变化的那一刻记 1，第十一刻采样才提交；持续变化到上限时强制提交最新集合。
        if (!currentGroups.equals(pendingGroups)) {
            pendingGroups = currentGroups;
            pendingStableTicks = 0;
            pendingWaitTicks++;
        } else {
            pendingStableTicks++;
            pendingWaitTicks++;
        }
        boolean stableEnough = pendingStableTicks >= MEMBERSHIP_STABLE_TICKS;
        boolean forced = pendingWaitTicks >= PENDING_MAX_WAIT_TICKS;
        if (!stableEnough && !forced) {
            return;
        }
        // 已提交集合与当前集合相同则只刷新名称快照，不重做排序与 diff
        if (currentGroups.equals(previousGroups) && !forced) {
            previousNames = currentNames;
            previousMelodyNames = currentMelodyNames;
            pendingStableTicks = 0;
            pendingWaitTicks = 0;
            return;
        }

        Set<ResourceLocation> melodies = new HashSet<>(previousGroups.keySet());
        melodies.addAll(currentGroups.keySet());
        List<ResourceLocation> sortedMelodies = new ArrayList<>(melodies);
        sortedMelodies.sort(Comparator.comparing(ResourceLocation::toString));

        for (ResourceLocation melody : sortedMelodies) {
            Set<Integer> previous = previousGroups.getOrDefault(melody, Set.of());
            Set<Integer> current = currentGroups.getOrDefault(melody, Set.of());
            if (previous.isEmpty() && current.isEmpty()) {
                continue;
            }

            String melodyName = currentMelodyNames.getOrDefault(melody,
                    previousMelodyNames.getOrDefault(melody, ClientStateCache.melodyDisplayName(melody)));
            Component melodyComponent = ClientStateCache.melodyComponent(melody, melodyName);

            if (previous.isEmpty()) {
                sendChat(mc, "chat.immersive_melodies_ensemble_sync.started", ChatFormatting.GREEN,
                        melodyComponent, formatNames(current, currentNames, previousNames, self));
                continue;
            }
            if (current.isEmpty()) {
                sendChat(mc, "chat.immersive_melodies_ensemble_sync.ended", ChatFormatting.GRAY, melodyComponent);
                continue;
            }
            if (previous.equals(current)) {
                continue;
            }

            List<Integer> joined = new ArrayList<>();
            for (int id : current) {
                if (!previous.contains(id)) {
                    joined.add(id);
                }
            }
            Collections.sort(joined);
            if (joined.size() > BATCH_MEMBER_THRESHOLD) {
                sendChat(mc, "chat.immersive_melodies_ensemble_sync.joined_many", ChatFormatting.GREEN,
                        formatNames(new HashSet<>(joined), currentNames, previousNames, self),
                        melodyComponent,
                        current.size());
            } else {
                for (int id : joined) {
                    sendChat(mc, "chat.immersive_melodies_ensemble_sync.joined", ChatFormatting.GREEN,
                            displayName(id, currentNames, previousNames, self),
                            melodyComponent,
                            current.size());
                }
            }

            List<Integer> left = new ArrayList<>();
            for (int id : previous) {
                if (!current.contains(id)) {
                    left.add(id);
                }
            }
            Collections.sort(left);
            if (left.size() > BATCH_MEMBER_THRESHOLD) {
                sendChat(mc, "chat.immersive_melodies_ensemble_sync.left_many", ChatFormatting.GRAY,
                        formatNames(new HashSet<>(left), currentNames, previousNames, self),
                        melodyComponent,
                        current.size());
            } else {
                for (int id : left) {
                    sendChat(mc, "chat.immersive_melodies_ensemble_sync.left", ChatFormatting.GRAY,
                            displayName(id, currentNames, previousNames, self),
                            melodyComponent,
                            current.size());
                }
            }
        }

        // 提交时保存防御性副本，后续原地修改不会污染已提交状态
        previousGroups = deepCopyGroups(currentGroups);
        previousNames = new HashMap<>(currentNames);
        previousMelodyNames = new HashMap<>(currentMelodyNames);
        pendingStableTicks = 0;
        pendingWaitTicks = 0;
    }

    private static Map<ResourceLocation, Set<Integer>> deepCopyGroups(Map<ResourceLocation, Set<Integer>> groups) {
        Map<ResourceLocation, Set<Integer>> copy = new HashMap<>();
        for (Map.Entry<ResourceLocation, Set<Integer>> entry : groups.entrySet()) {
            copy.put(entry.getKey(), new HashSet<>(entry.getValue()));
        }
        return copy;
    }

    private static void reset() {
        if (lastLevel != null) {
            lastLevel = null;
            previousGroups = new HashMap<>();
            previousNames = new HashMap<>();
            previousMelodyNames = new HashMap<>();
            pendingGroups = new HashMap<>();
            pendingStableTicks = 0;
            pendingWaitTicks = 0;
        }
    }

    private static Component displayName(int entityId, Map<Integer, String> names,
                                         Map<Integer, String> oldNames, LocalPlayer self) {
        if (entityId == self.getId()) {
            return Component.translatable("chat.immersive_melodies_ensemble_sync.you")
                    .withStyle(ChatFormatting.GOLD);
        }
        String name = names.getOrDefault(entityId, oldNames.getOrDefault(entityId, "?"));
        if (name == null || name.isBlank()) {
            name = "?";
        }
        return Component.literal(name).withStyle(ChatFormatting.WHITE);
    }

    private static Component formatNames(Set<Integer> ids, Map<Integer, String> names,
                                         Map<Integer, String> oldNames, LocalPlayer self) {
        List<Integer> sorted = new ArrayList<>(ids);
        Collections.sort(sorted);
        MutableComponent result = Component.empty();
        for (int i = 0; i < sorted.size(); i++) {
            if (i > 0) {
                result.append(Component.translatable("chat.immersive_melodies_ensemble_sync.separator")
                        .withStyle(ChatFormatting.GRAY));
            }
            result.append(displayName(sorted.get(i), names, oldNames, self));
        }
        return result;
    }

    private static void sendChat(Minecraft mc, String key, ChatFormatting color, Object... args) {
        // 关闭聊天提醒时静默跳过发送；tick 仍会提交最新成员集合作为基线，重新开启后不会补发关闭期间的变化。
        if (mc.player == null || !ClientConfig.ENSEMBLE_CHAT_NOTIFICATIONS.get()) {
            return;
        }
        MutableComponent message = Component.empty()
                .append(Component.translatable("chat.immersive_melodies_ensemble_sync.prefix")
                        .withStyle(ChatFormatting.AQUA))
                .append(Component.translatable(key, args).withStyle(color));
        mc.player.displayClientMessage(message, false);
    }
}
