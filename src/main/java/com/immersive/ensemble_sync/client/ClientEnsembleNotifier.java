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

    private static Object lastLevel;
    private static Map<ResourceLocation, Set<Integer>> previousGroups = new HashMap<>();
    private static Map<Integer, String> previousNames = new HashMap<>();
    private static Map<ResourceLocation, String> previousMelodyNames = new HashMap<>();

    /** 待确认的成员集合及其已保持的刻数，稳定后才与 previousGroups 比较并提交。 */
    private static Map<ResourceLocation, Set<Integer>> pendingGroups = new HashMap<>();
    private static int pendingStableTicks;

    private ClientEnsembleNotifier() {
    }

    public static void tick(Minecraft mc) {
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
        }

        LocalPlayer self = mc.player;
        List<ClientStateCache.EntityState> states = ClientStateCache.effectiveStatesIncludingSelf();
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

        // 成员稳定窗口：集合发生变化时重新计时，持续 MEMBERSHIP_STABLE_TICKS 刻一致后才提交通知
        if (!currentGroups.equals(pendingGroups)) {
            pendingGroups = currentGroups;
            pendingStableTicks = 0;
            return;
        }
        if (pendingStableTicks < MEMBERSHIP_STABLE_TICKS) {
            pendingStableTicks++;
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
            for (int id : joined) {
                sendChat(mc, "chat.immersive_melodies_ensemble_sync.joined", ChatFormatting.GREEN,
                        displayName(id, currentNames, previousNames, self),
                        melodyComponent,
                        current.size());
            }

            List<Integer> left = new ArrayList<>();
            for (int id : previous) {
                if (!current.contains(id)) {
                    left.add(id);
                }
            }
            Collections.sort(left);
            for (int id : left) {
                sendChat(mc, "chat.immersive_melodies_ensemble_sync.left", ChatFormatting.GRAY,
                        displayName(id, currentNames, previousNames, self),
                        melodyComponent,
                        current.size());
            }
        }

        previousGroups = currentGroups;
        previousNames = currentNames;
        previousMelodyNames = currentMelodyNames;
    }

    private static void reset() {
        if (lastLevel != null) {
            lastLevel = null;
            previousGroups = new HashMap<>();
            previousNames = new HashMap<>();
            previousMelodyNames = new HashMap<>();
            pendingGroups = new HashMap<>();
            pendingStableTicks = 0;
        }
    }

    private static Component displayName(int entityId, Map<Integer, String> names,
                                         Map<Integer, String> oldNames, LocalPlayer self) {
        if (entityId == self.getId()) {
            return Component.translatable("chat.immersive_melodies_ensemble_sync.you")
                    .withStyle(ChatFormatting.GOLD);
        }
        String name = names.getOrDefault(entityId, oldNames.getOrDefault(entityId, "?"));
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
        if (mc.player == null) {
            return;
        }
        MutableComponent message = Component.empty()
                .append(Component.translatable("chat.immersive_melodies_ensemble_sync.prefix")
                        .withStyle(ChatFormatting.AQUA))
                .append(Component.translatable(key, args).withStyle(color));
        mc.player.displayClientMessage(message, false);
    }
}
