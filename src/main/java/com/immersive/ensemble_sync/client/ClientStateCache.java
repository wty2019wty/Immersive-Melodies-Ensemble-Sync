package com.immersive.ensemble_sync.client;

import com.immersive.ensemble_sync.network.PlayerMusicState;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.Item;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

/**
 * 客户端缓存：保存服务端广播的附近玩家演奏状态，并提供展示用的格式化方法。
 */
public final class ClientStateCache {
    private static volatile List<PlayerMusicState> states = List.of();
    private static volatile boolean serverAvailable = false;
    private static ClientLevel currentLevel;

    private ClientStateCache() {
    }

    public static void update(List<PlayerMusicState> newStates) {
        // 收到新世界的广播时同步记录当前世界，避免随后被误判为旧世界数据而清空
        currentLevel = Minecraft.getInstance().level;
        states = List.copyOf(newStates);
        serverAvailable = true;
    }

    public static void ensureLevel() {
        ClientLevel level = Minecraft.getInstance().level;
        if (level != currentLevel) {
            currentLevel = level;
            states = List.of();
            serverAvailable = false;
        }
    }

    public static boolean isServerAvailable() {
        return serverAvailable;
    }

    public static List<Entry> snapshot() {
        ensureLevel();
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        LocalPlayer self = mc.player;
        if (level == null || self == null) {
            return List.of();
        }

        List<Entry> entries = new ArrayList<>();
        for (PlayerMusicState state : states) {
            Entity entity = level.getEntity(state.entityId());
            double distance = entity == null ? Double.POSITIVE_INFINITY : Math.sqrt(self.distanceToSqr(entity));
            entries.add(new Entry(state, entity, distance));
        }
        entries.sort(Comparator.comparingDouble(Entry::distance).thenComparingInt(e -> e.state().entityId()));
        return entries;
    }

    public static Component melodyName(PlayerMusicState state) {
        ResourceLocation melody = state.melody();
        String key = melody.getPath().replace(".midi", "").replace(".mid", "");
        String[] split = key.split("/", 2);
        String nameKey = split[split.length - 1];
        String fallback = state.melodyName();
        if (fallback == null || fallback.isBlank()) {
            fallback = nameKey;
        }
        // 复用 Immersive Melodies 原版的曲目本地化键，未找到翻译时退回服务端解析出的名称
        return Component.translatableWithFallback("immersive_melodies.melodies." + nameKey, fallback);
    }

    public static Component instrumentName(PlayerMusicState state) {
        ResourceLocation id = state.instrument();
        if (BuiltInRegistries.ITEM.containsKey(id)) {
            Item item = BuiltInRegistries.ITEM.get(id);
            if (item != null) {
                return item.getDescription();
            }
        }
        return Component.literal(id.getPath());
    }

    public static Component statusText(PlayerMusicState state) {
        if (state.playing()) {
            return Component.translatable("status.immersive_melodies_ensemble_sync.playing");
        }
        if (state.paused()) {
            return Component.translatable("status.immersive_melodies_ensemble_sync.paused");
        }
        return Component.translatable("status.immersive_melodies_ensemble_sync.selected");
    }

    public static ChatFormatting statusColor(PlayerMusicState state) {
        if (state.playing()) {
            return ChatFormatting.GREEN;
        }
        if (state.paused()) {
            return ChatFormatting.YELLOW;
        }
        return ChatFormatting.GRAY;
    }

    public static String formatElapsed(long ticks) {
        long seconds = Math.max(0L, ticks) * 50L / 1000L;
        return String.format(Locale.ROOT, "%d:%02d", seconds / 60, seconds % 60);
    }

    public static String distanceText(Entry entry) {
        if (!Double.isFinite(entry.distance())) {
            return "?";
        }
        return Math.round(entry.distance()) + "m";
    }

    public record Entry(PlayerMusicState state, Entity entity, double distance) {
    }
}
