package com.immersive.ensemble_sync.client;

import com.immersive.ensemble_sync.network.PlayerStatesPayload;

/**
 * 客户端网络包处理入口，仅会在物理客户端被调用。
 */
public final class ClientPayloadHandler {
    private ClientPayloadHandler() {
    }

    public static void handleStates(PlayerStatesPayload payload) {
        ClientStateCache.update(payload.states());
    }
}
