package com.immersive.ensemble_sync.network;

import com.immersive.ensemble_sync.EnsembleSync;
import com.immersive.ensemble_sync.server.FollowHandler;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/**
 * 客户端 -> 服务端：请求把自己的手持乐器同步为目标玩家的曲目与进度。
 */
public record FollowRequestPayload(int targetEntityId, boolean syncTracks) implements CustomPacketPayload {
    public static final Type<FollowRequestPayload> TYPE = new Type<>(EnsembleSync.id("follow_request"));

    public static final StreamCodec<RegistryFriendlyByteBuf, FollowRequestPayload> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, FollowRequestPayload::targetEntityId,
            ByteBufCodecs.BOOL, FollowRequestPayload::syncTracks,
            FollowRequestPayload::new
    );

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void handle(FollowRequestPayload payload, IPayloadContext context) {
        context.enqueueWork(() -> {
            if (context.player() instanceof ServerPlayer player) {
                FollowHandler.follow(player, payload.targetEntityId(), payload.syncTracks());
            }
        });
    }
}
