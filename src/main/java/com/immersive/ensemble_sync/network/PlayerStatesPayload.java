package com.immersive.ensemble_sync.network;

import com.immersive.ensemble_sync.EnsembleSync;
import com.immersive.ensemble_sync.client.ClientPayloadHandler;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.neoforged.neoforge.network.handling.IPayloadContext;

import java.util.ArrayList;
import java.util.List;

/**
 * 服务端 -> 客户端：附近所有持有已选曲目乐器的玩家状态。
 */
public record PlayerStatesPayload(List<PlayerMusicState> states) implements CustomPacketPayload {
    public static final Type<PlayerStatesPayload> TYPE = new Type<>(EnsembleSync.id("player_states"));

    public static final StreamCodec<RegistryFriendlyByteBuf, PlayerStatesPayload> STREAM_CODEC =
            StreamCodec.of(PlayerStatesPayload::encode, PlayerStatesPayload::decode);

    private static void encode(RegistryFriendlyByteBuf buf, PlayerStatesPayload payload) {
        buf.writeVarInt(payload.states.size());
        for (PlayerMusicState state : payload.states) {
            buf.writeVarInt(state.entityId());
            buf.writeUtf(state.name(), 256);
            buf.writeResourceLocation(state.instrument());
            buf.writeResourceLocation(state.melody());
            buf.writeUtf(state.melodyName(), 256);
            buf.writeBoolean(state.playing());
            buf.writeBoolean(state.paused());
            buf.writeBoolean(state.hasStartTime());
            buf.writeLong(state.startTime());
        }
    }

    private static PlayerStatesPayload decode(RegistryFriendlyByteBuf buf) {
        int size = buf.readVarInt();
        if (size < 0 || size > 1024) {
            throw new IllegalArgumentException("Invalid player state list size: " + size);
        }
        List<PlayerMusicState> states = new ArrayList<>(size);
        for (int i = 0; i < size; i++) {
            states.add(new PlayerMusicState(
                    buf.readVarInt(),
                    buf.readUtf(256),
                    buf.readResourceLocation(),
                    buf.readResourceLocation(),
                    buf.readUtf(256),
                    buf.readBoolean(),
                    buf.readBoolean(),
                    buf.readBoolean(),
                    buf.readLong()
            ));
        }
        return new PlayerStatesPayload(List.copyOf(states));
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void handle(PlayerStatesPayload payload, IPayloadContext context) {
        context.enqueueWork(() -> ClientPayloadHandler.handleStates(payload));
    }
}
