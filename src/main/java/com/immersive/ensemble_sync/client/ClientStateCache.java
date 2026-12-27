package com.immersive.ensemble_sync.client;

import immersive_melodies.Config;
import immersive_melodies.client.MelodyProgress;
import immersive_melodies.client.MelodyProgressManager;
import immersive_melodies.item.InstrumentItem;
import immersive_melodies.resources.ClientMelodyManager;
import immersive_melodies.resources.Melody;
import immersive_melodies.resources.MelodyDescriptor;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * 纯客户端状态扫描与展示辅助：
 * 直接读取客户端已加载的玩家与生物实体手持物品组件，并按曲目对演奏中的实体进行合奏分组。
 * 开启 {@code forceDisableAutoSync} 时，把同曲目合奏组的有效起始刻统一为组内最早开始者的
 * 起始刻（与实际本地对齐逻辑一致）；关闭时本模组不干预对齐，改为读取原版同步后的实际
 * 本地播放状态，使界面显示与原版 autoSynchronize 的行为一致。
 *
 * 逐实体扫描当前客户端已加载的实体；每刻的合奏对齐与通知共享同一次 {@link #effectiveStatesIncludingSelf()} 结果。
 */
public final class ClientStateCache {
    /** 原版 MelodyProgress#getStartTime 为包级可见，通过反射读取同步后的有效起始刻。 */
    private static final Method PROGRESS_GET_START_TIME = findProgressGetStartTime();
    /** 原版 MelodyProgressManager#progress，用于在 autoSynchronize 被关闭时补做已移除实体的清理。 */
    private static final Field PROGRESS_MAP = findProgressMap();
    /** 原版 ClientMelodyManager#melodies，仅用于无副作用地读取已加载曲目的音轨数量。 */
    private static final Field CLIENT_MELODIES = findClientMelodies();

    private ClientStateCache() {
    }

    private static Method findProgressGetStartTime() {
        try {
            Method method = MelodyProgress.class.getDeclaredMethod("getStartTime");
            method.setAccessible(true);
            return method;
        } catch (ReflectiveOperationException | RuntimeException ignored) {
            return null;
        }
    }

    private static Field findProgressMap() {
        try {
            Field field = MelodyProgressManager.class.getDeclaredField("progress");
            field.setAccessible(true);
            return field;
        } catch (ReflectiveOperationException | RuntimeException ignored) {
            return null;
        }
    }

    private static Field findClientMelodies() {
        try {
            Field field = ClientMelodyManager.class.getDeclaredField("melodies");
            field.setAccessible(true);
            return field;
        } catch (ReflectiveOperationException | RuntimeException ignored) {
            return null;
        }
    }

    /**
     * 返回客户端已加载曲目的音轨数量，曲目尚未加载或反射失败时返回 -1。
     * 直接读取已加载映射，不调用 {@code ClientMelodyManager.getMelody}，避免额外发送 MelodyRequest 网络包。
     */
    public static int loadedMelodyTrackCount(ResourceLocation melody) {
        if (CLIENT_MELODIES == null) {
            return -1;
        }
        try {
            Object raw = CLIENT_MELODIES.get(null);
            if (raw instanceof Map<?, ?> map) {
                Object loaded = map.get(melody);
                if (loaded instanceof Melody loadedMelody && loadedMelody.getTracks() != null) {
                    return loadedMelody.getTracks().size();
                }
            }
        } catch (ReflectiveOperationException | RuntimeException ignored) {
            // 忽略反射异常，调用方自行回退
        }
        return -1;
    }

    /**
     * 清理 MelodyProgressManager 中已移除或不属于当前客户端世界的进度条目。
     * 原版清理逻辑写在 {@code MelodyProgressManager#sync} 中，而该方法在 autoSynchronize 关闭时会直接返回，
     * 导致本模组（以及手动关闭原版同步的玩家）创建的进度条目永远不会被回收。
     */
    public static void purgeStaleProgress(ClientLevel level) {
        if (PROGRESS_MAP == null || level == null) {
            return;
        }
        try {
            Object raw = PROGRESS_MAP.get(MelodyProgressManager.INSTANCE);
            if (raw instanceof Map<?, ?> map) {
                map.keySet().removeIf(key ->
                        !(key instanceof Entity entity) || entity.isRemoved() || entity.level() != level);
            }
        } catch (ReflectiveOperationException | RuntimeException ignored) {
            // 反射失败时保持静默，不影响正常功能
        }
    }

    /**
     * 扫描附近玩家与生物（不含自己）并返回按距离排序的列表。
     */
    public static List<Entry> snapshot() {
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        LocalPlayer self = mc.player;
        if (level == null || self == null) {
            return List.of();
        }

        List<Entry> entries = new ArrayList<>();
        for (EntityState entityState : effectiveStatesIncludingSelf(level, self)) {
            PlayerMusicState state = entityState.state();
            if (state.entityId() == self.getId()) {
                continue;
            }
            Entity entity = entityState.entity();
            double distance = entity == null ? Double.POSITIVE_INFINITY : Math.sqrt(self.distanceToSqr(entity));
            entries.add(new Entry(state, entity, distance));
        }
        entries.sort(Comparator.comparingDouble(Entry::distance).thenComparingInt(e -> e.state().entityId()));
        return entries;
    }

    /**
     * 返回范围内所有玩家与生物（包含自己）的有效演奏状态，用于 UI 展示和本地合奏对齐。
     * 同曲目且正在演奏的实体视为一个合奏组，取组内最早 START_TIME（并列取最小实体 ID）作为对齐起始刻。
     */
    public static List<EntityState> effectiveStatesIncludingSelf() {
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        LocalPlayer self = mc.player;
        if (level == null || self == null) {
            return List.of();
        }
        return effectiveStatesIncludingSelf(level, self);
    }

    private static List<EntityState> effectiveStatesIncludingSelf(ClientLevel level, LocalPlayer self) {
        double range = ClientConfig.SYNC_RANGE.get();
        double rangeSq = range * range;
        boolean alignToEarliest = ClientConfig.FORCE_DISABLE_AUTO_SYNC.get();
        Minecraft mc = Minecraft.getInstance();

        List<EntityState> states = new ArrayList<>();
        // 与原版 sync 一致：玩家与手持乐器的生物都参与合奏（entitiesForRendering 覆盖客户端追踪的全部实体）
        for (Entity entity : level.entitiesForRendering()) {
            if (!(entity instanceof LivingEntity living)) {
                continue;
            }
            if (self.distanceToSqr(living) > rangeSq) {
                continue;
            }
            // 关闭强制关闭原版 autoSynchronize 时，按原版同步后的本地进度展示，避免界面与实际听到的播放不符
            PlayerMusicState state = effectiveStateOf(mc, living, alignToEarliest);
            if (state == null) {
                continue;
            }
            states.add(new EntityState(state, living));
        }

        Map<ResourceLocation, List<EntityState>> playingGroups = new HashMap<>();
        for (EntityState entry : states) {
            if (entry.state().playing()) {
                playingGroups.computeIfAbsent(entry.state().melody(), key -> new ArrayList<>()).add(entry);
            }
        }

        // 对齐基准（最早开始者）只从相机可听距离内的实体中选取，避免被根本听不到的远距离实体带偏本地时间线；
        // 合奏组的成员数量仍统计 syncRange 内全部可见实体，供侧栏与通知使用。
        Entity camera = mc.getCameraEntity();
        int maxAudibleDistance = Config.getInstance().maxAudibleDistance;
        Map<ResourceLocation, GroupAlignment> alignments = new HashMap<>();
        for (Map.Entry<ResourceLocation, List<EntityState>> entry : playingGroups.entrySet()) {
            List<EntityState> audibleMembers = new ArrayList<>();
            for (EntityState member : entry.getValue()) {
                if (camera != null && member.entity() != null
                        && camera.distanceTo(member.entity()) < maxAudibleDistance) {
                    audibleMembers.add(member);
                }
            }
            alignments.put(entry.getKey(), new GroupAlignment(
                    audibleMembers.isEmpty() ? Long.MAX_VALUE : earliestStartTime(audibleMembers),
                    entry.getValue().size()));
        }

        List<EntityState> result = new ArrayList<>(states.size());
        for (EntityState entry : states) {
            PlayerMusicState state = entry.state();
            if (state.playing()) {
                GroupAlignment alignment = alignments.get(state.melody());
                if (alignment != null) {
                    boolean useLeader = alignToEarliest && alignment.leaderStart() != Long.MAX_VALUE;
                    state = new PlayerMusicState(
                            state.entityId(),
                            state.name(),
                            state.instrument(),
                            state.melody(),
                            state.melodyName(),
                            state.playing(),
                            state.paused(),
                            state.hasStartTime(),
                            useLeader ? alignment.leaderStart() : state.startTime(),
                            alignment.count() >= 2,
                            alignment.count()
                    );
                }
            }
            result.add(new EntityState(state, entry.entity()));
        }
        return result;
    }

    /**
     * 返回单个实体按当前配置计算后的有效演奏状态（含原版 autoSynchronize 覆盖结果）。
     * 供跟随逻辑实时检查目标曲目与播放/暂停状态，避免直接读取物品组件与原版覆盖结果不一致。
     */
    public static PlayerMusicState effectiveStateOf(LivingEntity entity) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) {
            return null;
        }
        return effectiveStateOf(mc, entity, ClientConfig.FORCE_DISABLE_AUTO_SYNC.get());
    }

    private static PlayerMusicState effectiveStateOf(Minecraft mc, LivingEntity entity, boolean alignToEarliest) {
        PlayerMusicState state = buildLocalState(entity);
        if (state == null) {
            return null;
        }
        if (!alignToEarliest && state.playing()) {
            state = applyActualProgress(mc, entity, state);
        }
        return state;
    }

    /**
     * 读取原版 MelodyProgressManager 中该实体当前实际生效的曲目与起始刻。
     * 原版 autoSynchronize 会用附近更晚开始者的曲目和起始刻覆盖本地进度，这里镜像同样的结果。
     */
    private static PlayerMusicState applyActualProgress(Minecraft mc, Entity entity, PlayerMusicState state) {
        Entity camera = mc.getCameraEntity();
        if (camera == null || camera.distanceTo(entity) >= Config.getInstance().maxAudibleDistance) {
            return state;
        }
        MelodyProgress progress = MelodyProgressManager.INSTANCE.getProgress(entity);
        ResourceLocation effectiveMelody = progress.getCurrentlyPlaying();
        if (effectiveMelody == null || effectiveMelody.getPath().isEmpty()) {
            return state;
        }
        Long effectiveStart = readProgressStartTime(progress);
        if (effectiveStart == null) {
            return state;
        }
        if (effectiveMelody.equals(state.melody()) && effectiveStart == state.startTime()) {
            return state;
        }
        return new PlayerMusicState(
                state.entityId(),
                state.name(),
                state.instrument(),
                effectiveMelody,
                melodyDisplayName(effectiveMelody),
                state.playing(),
                state.paused(),
                state.hasStartTime(),
                effectiveStart,
                state.inEnsemble(),
                state.ensembleSize()
        );
    }

    private static Long readProgressStartTime(MelodyProgress progress) {
        if (PROGRESS_GET_START_TIME == null) {
            return null;
        }
        try {
            Object value = PROGRESS_GET_START_TIME.invoke(progress);
            return value instanceof Long startTime ? startTime : null;
        } catch (ReflectiveOperationException | RuntimeException ignored) {
            return null;
        }
    }

    /**
     * 从（玩家或生物）手持物品的组件构造原始演奏状态。
     */
    public static PlayerMusicState buildLocalState(LivingEntity entity) {
        ItemStack stack = findMelodyInstrument(entity);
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
                entity.getId(),
                entity.getName().getString(),
                instrumentId,
                melody,
                melodyDisplayName(melody),
                playing,
                paused,
                startTime != null,
                startTime == null ? 0L : startTime,
                false,
                0
        );
    }

    /**
     * 返回实体主手/副手中正在演奏的已选曲乐器，没有正在演奏的则退回第一件已选曲乐器。
     * 优先选择正在演奏的乐器，与原版 {@code InstrumentItem#inventoryClientTick} 的取用顺序保持一致。
     */
    public static ItemStack findMelodyInstrument(LivingEntity entity) {
        ItemStack fallback = null;
        for (ItemStack stack : entity.getHandSlots()) {
            if (stack.getItem() instanceof InstrumentItem instrument && stack.has(InstrumentItem.MELODY)) {
                if (instrument.isPlaying(stack) && stack.get(InstrumentItem.START_TIME) != null) {
                    return stack;
                }
                if (fallback == null) {
                    fallback = stack;
                }
            }
        }
        return fallback;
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
        return melodyComponent(state.melody(), state.melodyName());
    }

    public static Component melodyComponent(ResourceLocation melody, String fallback) {
        String key = melody.getPath().replace(".midi", "").replace(".mid", "");
        String[] split = key.split("/", 2);
        String nameKey = split[split.length - 1];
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
            if (state.inEnsemble()) {
                return Component.translatable("status.immersive_melodies_ensemble_sync.ensemble", state.ensembleSize());
            }
            return Component.translatable("status.immersive_melodies_ensemble_sync.playing");
        }
        // 原版 isPaused 对“仅选曲未播放”也返回 true，需用是否存在 START_TIME 区分“已暂停”和“仅选择”
        if (state.paused() && state.hasStartTime()) {
            return Component.translatable("status.immersive_melodies_ensemble_sync.paused");
        }
        return Component.translatable("status.immersive_melodies_ensemble_sync.selected");
    }

    public static ChatFormatting statusColor(PlayerMusicState state) {
        if (state.playing()) {
            return state.inEnsemble() ? ChatFormatting.AQUA : ChatFormatting.GREEN;
        }
        if (state.paused() && state.hasStartTime()) {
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

    /**
     * 返回同曲目合奏组中最早的 START_TIME；起始刻相同时取实体 ID 最小者（不影响返回的起始刻值）。
     */
    static long earliestStartTime(List<EntityState> members) {
        long leaderStart = Long.MAX_VALUE;
        int leaderId = Integer.MAX_VALUE;
        for (EntityState member : members) {
            PlayerMusicState state = member.state();
            if (state.startTime() < leaderStart
                    || (state.startTime() == leaderStart && state.entityId() < leaderId)) {
                leaderStart = state.startTime();
                leaderId = state.entityId();
            }
        }
        return leaderStart;
    }

    private record GroupAlignment(long leaderStart, int count) {
    }

    public record EntityState(PlayerMusicState state, Entity entity) {
    }

    public record Entry(PlayerMusicState state, Entity entity, double distance) {
    }
}
