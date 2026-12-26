package com.immersive.ensemble_sync.client;

import com.immersive.ensemble_sync.network.FollowRequestPayload;
import com.immersive.ensemble_sync.network.PlayerMusicState;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.List;

/**
 * 客户端发起的合奏操作。
 * 服务端可用时使用自定义同步包精确同步；否则在等待超时后降级为纯客户端近似跟随。
 */
public final class ClientActions {
    private ClientActions() {
    }

    /**
     * 跟随指定玩家。返回值表示请求是否已发出/本地跟随是否已启动。
     */
    public static boolean follow(int entityId) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) {
            return false;
        }

        if (ClientStateCache.isServerAvailable()) {
            PacketDistributor.sendToServer(new FollowRequestPayload(entityId, ClientConfig.SYNC_TRACKS.get()));
            return true;
        }

        if (!ClientStateCache.isFallbackActive()) {
            message(mc, "message.immersive_melodies_ensemble_sync.follow.waiting", true);
            return false;
        }

        PlayerMusicState target = null;
        for (ClientStateCache.Entry entry : ClientStateCache.snapshot()) {
            if (entry.state().entityId() == entityId) {
                target = entry.state();
                break;
            }
        }
        if (target == null) {
            message(mc, "message.immersive_melodies_ensemble_sync.follow.no_target", true);
            return false;
        }
        return ClientFallbackFollower.start(target, ClientConfig.SYNC_TRACKS.get());
    }

    /**
     * 一键跟随最近的正在演奏者；没有正在演奏者时退而跟随最近的有效玩家。
     */
    public static boolean followNearest() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) {
            return false;
        }

        if (!ClientStateCache.isServerAvailable() && !ClientStateCache.isFallbackActive()) {
            message(mc, "message.immersive_melodies_ensemble_sync.follow.waiting", true);
            return false;
        }

        List<ClientStateCache.Entry> entries = ClientStateCache.snapshot();
        if (entries.isEmpty()) {
            message(mc, "message.immersive_melodies_ensemble_sync.follow.no_target", true);
            return false;
        }

        ClientStateCache.Entry chosen = entries.get(0);
        for (ClientStateCache.Entry entry : entries) {
            if (entry.state().playing()) {
                chosen = entry;
                break;
            }
        }
        return follow(chosen.state().entityId());
    }

    public static void message(Minecraft mc, String translationKey, boolean error, Object... args) {
        if (mc.player == null) {
            return;
        }
        Component message = Component.translatable(translationKey, args);
        if (error) {
            message = message.copy().withStyle(ChatFormatting.RED);
        }
        mc.player.displayClientMessage(message, true);
    }
}
