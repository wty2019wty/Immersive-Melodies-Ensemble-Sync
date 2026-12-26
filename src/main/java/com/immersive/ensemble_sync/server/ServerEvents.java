package com.immersive.ensemble_sync.server;

import com.immersive.ensemble_sync.Config;
import com.immersive.ensemble_sync.EnsembleSync;
import com.immersive.ensemble_sync.network.PlayerMusicState;
import com.immersive.ensemble_sync.network.PlayerStatesPayload;
import immersive_melodies.item.InstrumentItem;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * 服务端周期扫描每位玩家附近持有乐器的玩家，并在状态变化时把曲目信息广播给观察者。
 */
@EventBusSubscriber(modid = EnsembleSync.MODID)
public final class ServerEvents {
    private static final Map<UUID, List<PlayerMusicState>> LAST_SENT = new HashMap<>();

    private ServerEvents() {
    }

    @SubscribeEvent
    public static void onServerTick(ServerTickEvent.Post event) {
        MinecraftServer server = event.getServer();
        int interval = Math.max(1, Config.BROADCAST_INTERVAL_TICKS.get());
        if (server.getTickCount() % interval != 0) {
            return;
        }

        List<ServerPlayer> players = server.getPlayerList().getPlayers();
        Set<UUID> online = new HashSet<>();
        double range = Config.SYNC_RANGE.get();
        double rangeSq = range * range;

        for (ServerPlayer viewer : players) {
            online.add(viewer.getUUID());

            // 未安装本附属模组（或使用原版客户端）的玩家不会注册该可选频道，直接跳过
            if (!viewer.connection.hasChannel(PlayerStatesPayload.TYPE)) {
                LAST_SENT.remove(viewer.getUUID());
                continue;
            }

            List<PlayerMusicState> states = new ArrayList<>();
            for (ServerPlayer other : players) {
                if (other == viewer) {
                    continue;
                }
                if (other.serverLevel() != viewer.serverLevel()) {
                    continue;
                }
                if (viewer.distanceToSqr(other) > rangeSq) {
                    continue;
                }
                PlayerMusicState state = buildState(other);
                if (state != null) {
                    states.add(state);
                }
            }

            // 按实体 ID 排序保证内容稳定，没有变化时不重复发包
            states.sort(Comparator.comparingInt(PlayerMusicState::entityId));
            List<PlayerMusicState> immutable = List.copyOf(states);
            if (immutable.equals(LAST_SENT.get(viewer.getUUID()))) {
                continue;
            }

            LAST_SENT.put(viewer.getUUID(), immutable);
            PacketDistributor.sendToPlayer(viewer, new PlayerStatesPayload(immutable));
        }

        LAST_SENT.keySet().removeIf(uuid -> !online.contains(uuid));
    }

    private static PlayerMusicState buildState(ServerPlayer player) {
        ItemStack stack = FollowHandler.findInstrumentWithMelody(player);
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
                FollowHandler.getMelodyName(melody),
                playing,
                paused,
                startTime != null,
                startTime == null ? 0L : startTime
        );
    }
}
