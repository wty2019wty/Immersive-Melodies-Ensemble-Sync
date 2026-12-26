package com.immersive.ensemble_sync.network;

import com.immersive.ensemble_sync.EnsembleSync;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

/**
 * 注册附属模组的自定义网络包。
 * 使用 optional 频道，服务端未安装时不会导致客户端断开连接。
 */
@EventBusSubscriber(modid = EnsembleSync.MODID)
public final class NetworkHandler {
    private NetworkHandler() {
    }

    @SubscribeEvent
    public static void registerPayloads(RegisterPayloadHandlersEvent event) {
        PayloadRegistrar registrar = event.registrar("1").optional();
        registrar.playToServer(FollowRequestPayload.TYPE, FollowRequestPayload.STREAM_CODEC, FollowRequestPayload::handle);
        registrar.playToClient(PlayerStatesPayload.TYPE, PlayerStatesPayload.STREAM_CODEC, PlayerStatesPayload::handle);
    }
}
