package com.immersive.ensemble_sync.client;

import com.immersive.ensemble_sync.Config;
import com.immersive.ensemble_sync.network.PlayerMusicState;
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
 * 客户端缓存：
 * - 服务端安装本模组时，使用服务端广播的权威状态；
 * - 约 2 秒内没有收到服务端数据时，自动降级为纯客户端模式，直接读取附近玩家手持物品组件。
 */
public final class ClientStateCache {
    private static final int FALLBACK_WAIT_TICKS = 40;

    private static volatile List<PlayerMusicState> states = List.of();
    private static volatile boolean serverAvailable = false;
    private static ClientLevel currentLevel;
    private static int ticksWithoutServer = 0;

    private ClientStateCache() {
    }

    public static void update(List<PlayerMusicState> newStates) {
        // 收到新世界的广播时同步记录当前世界，避免随后被误判为旧世界数据而清空
        currentLevel = Minecraft.getInstance().level;
        states = List.copyOf(newStates);
        serverAvailable = true;
        ticksWithoutServer = 0;
        ClientFallbackFollower.clear();
    }

    /**
     * 每个客户端游戏刻调用一次，用于累计等待服务端数据的时间。
     */
    public static void tick() {
        ensureLevel();
        if (!serverAvailable && currentLevel != null && ticksWithoutServer < Integer.MAX_VALUE) {
            ticksWithoutServer++;
        }
    }

    public static void ensureLevel() {
        ClientLevel level = Minecraft.getInstance().level;
        if (level != currentLevel) {
            currentLevel = level;
            states = List.of();
            serverAvailable = false;
            ticksWithoutServer = 0;
            ClientFallbackFollower.clear();
        }
    }

    public static boolean isServerAvailable() {
        return serverAvailable;
    }

    /**
     * 服务端未安装附属模组且等待超时后，进入纯客户端回退模式。
     */
    public static boolean isFallbackActive() {
        return !serverAvailable && currentLevel != null && ticksWithoutServer >= FALLBACK_WAIT_TICKS;
    }

    public static List<Entry> snapshot() {
        ensureLevel();
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        LocalPlayer self = mc.player;
        if (level == null || self == null) {
            return List.of();
        }

        List<PlayerMusicState> source;
        if (serverAvailable) {
            source = states;
        } else if (isFallbackActive()) {
            source = scanLocalPlayers(level, self);
        } else {
            return List.of();
        }

        List<Entry> entries = new ArrayList<>();
        for (PlayerMusicState state : source) {
            Entity entity = level.getEntity(state.entityId());
            double distance = entity == null ? Double.POSITIVE_INFINITY : Math.sqrt(self.distanceToSqr(entity));
            entries.add(new Entry(state, entity, distance));
        }
        entries.sort(Comparator.comparingDouble(Entry::distance).thenComparingInt(e -> e.state().entityId()));
        return entries;
    }

    /**
     * 纯客户端回退：直接遍历客户端已加载的玩家实体，读取其手持乐器物品组件。
     * 原版会把 ItemStack 组件同步给附近客户端。
     */
    private static List<PlayerMusicState> scanLocalPlayers(ClientLevel level, LocalPlayer self) {
        double range = Config.SYNC_RANGE.get();
        double rangeSq = range * range;
        List<PlayerMusicState> result = new ArrayList<>();
        for (AbstractClientPlayer player : level.players()) {
            if (player == self || self.distanceToSqr(player) > rangeSq) {
                continue;
            }
            PlayerMusicState state = buildLocalState(player);
            if (state != null) {
                result.add(state);
            }
        }
        return result;
    }

    /**
     * 从玩家手持物品的组件构造演奏状态，服务端和纯客户端回退共用数据结构。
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
