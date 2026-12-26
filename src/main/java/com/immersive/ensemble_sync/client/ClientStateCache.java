package com.immersive.ensemble_sync.client;

import immersive_melodies.item.InstrumentItem;
import immersive_melodies.resources.ClientMelodyManager;
import immersive_melodies.resources.MelodyDescriptor;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

/**
 * 纯客户端状态扫描与展示辅助：
 * 直接读取客户端已加载的玩家实体手持物品组件来构建附近玩家演奏状态。
 */
public final class ClientStateCache {
    private ClientStateCache() {
    }

    /**
     * 扫描附近玩家并返回按距离排序的列表。
     */
    public static List<Entry> snapshot() {
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        LocalPlayer self = mc.player;
        if (level == null || self == null) {
            return List.of();
        }

        double range = ClientConfig.SYNC_RANGE.get();
        double rangeSq = range * range;
        List<Entry> entries = new ArrayList<>();
        for (AbstractClientPlayer player : level.players()) {
            if (player == self || self.distanceToSqr(player) > rangeSq) {
                continue;
            }
            PlayerMusicState state = buildLocalState(player);
            if (state == null) {
                continue;
            }
            double distance = Math.sqrt(self.distanceToSqr(player));
            entries.add(new Entry(state, player, distance));
        }
        entries.sort(Comparator.comparingDouble(Entry::distance).thenComparingInt(e -> e.state().entityId()));
        return entries;
    }

    /**
     * 从玩家手持物品的组件构造演奏状态。
     */
    public static PlayerMusicState buildLocalState(Player player) {
        ItemStack stack = findMelodyInstrument(player);
        if (stack == null) {
            return null;
        }
        InstrumentItem instrument = (InstrumentItem) stack.getItem();
        ResourceLocation melody = stack.get(InstrumentItem.MELODY);
        if (melody == null) {
            return null;
        }
        Long startTime = stack.get(InstrumentItem.START_TIME);
        boolean paused = instrument.isPaused(stack);
        boolean playing = instrument.isPlaying(stack) && startTime != null;
        ResourceLocation instrumentId = BuiltInRegistries.ITEM.getKey(stack.getItem());
        return new PlayerMusicState(
                player.getId(),
                player.getName().getString(),
                instrumentId,
                melody,
                melodyDisplayName(melody),
                playing,
                paused,
                startTime != null,
                startTime == null ? 0L : startTime
        );
    }

    public static ItemStack findMelodyInstrument(Player player) {
        for (ItemStack stack : player.getHandSlots()) {
            if (stack.getItem() instanceof InstrumentItem && stack.has(InstrumentItem.MELODY)) {
                return stack;
            }
        }
        return null;
    }

    public static String melodyDisplayName(ResourceLocation melody) {
        MelodyDescriptor descriptor = ClientMelodyManager.getMelodiesList().get(melody);
        if (descriptor != null && descriptor.getName() != null && !descriptor.getName().isBlank()) {
            return descriptor.getName();
        }
        String key = melody.getPath().replace(".midi", "").replace(".mid", "");
        String[] split = key.split("/", 2);
        String base = split[split.length - 1].replace('_', ' ');
        StringBuilder out = new StringBuilder(base.length());
        boolean capitalize = true;
        for (int i = 0; i < base.length(); i++) {
            char c = base.charAt(i);
            if (Character.isWhitespace(c)) {
                capitalize = true;
                out.append(c);
            } else if (capitalize) {
                out.append(Character.toUpperCase(c));
                capitalize = false;
            } else {
                out.append(c);
            }
        }
        return out.toString();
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
        // 复用 Immersive Melodies 原版的曲目本地化键，未找到翻译时退回解析出的名称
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
