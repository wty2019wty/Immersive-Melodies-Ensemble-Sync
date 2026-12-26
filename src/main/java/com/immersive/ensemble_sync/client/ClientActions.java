package com.immersive.ensemble_sync.client;

import com.immersive.ensemble_sync.network.FollowRequestPayload;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.List;

/**
 * 客户端发起的合奏操作。
 */
public final class ClientActions {
    private ClientActions() {
    }

    /**
     * 发送跟随请求。返回值表示请求是否已发出。
     */
    public static boolean follow(int entityId) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) {
            return false;
        }
        if (!ClientStateCache.isServerAvailable()) {
            message(mc, "message.immersive_melodies_ensemble_sync.follow.waiting", true);
            return false;
        }
        PacketDistributor.sendToServer(new FollowRequestPayload(entityId, ClientConfig.SYNC_TRACKS.get()));
        return true;
    }

    /**
     * 一键跟随最近的正在演奏者；没有正在演奏者时退而跟随最近的有效玩家。
     */
    public static boolean followNearest() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) {
            return false;
        }
        if (!ClientStateCache.isServerAvailable()) {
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

    public static void message(Minecraft mc, String translationKey, boolean error) {
        if (mc.player == null) {
            return;
        }
        Component message = Component.translatable(translationKey);
        if (error) {
            message = message.copy().withStyle(ChatFormatting.RED);
        }
        mc.player.displayClientMessage(message, true);
    }
}
