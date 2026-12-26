package com.immersive.ensemble_sync.client;

import com.immersive.ensemble_sync.network.PlayerMusicState;
import net.minecraft.ChatFormatting;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.LayeredDraw;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;

import java.util.ArrayList;
import java.util.List;

/**
 * 在 HUD 左上角显示附近正在演奏或已选曲的玩家信息。
 */
public final class EnsembleHudLayer implements LayeredDraw.Layer {
    @Override
    public void render(GuiGraphics graphics, DeltaTracker deltaTracker) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null || mc.screen != null || mc.options.hideGui) {
            return;
        }
        if (!ClientConfig.HUD_ENABLED.get()) {
            return;
        }

        List<ClientStateCache.Entry> entries = ClientStateCache.snapshot();
        if (entries.isEmpty()) {
            return;
        }

        int maxRows = ClientConfig.HUD_MAX_ROWS.get();
        int shown = Math.min(entries.size(), maxRows);
        long gameTime = mc.level.getGameTime();
        Font font = mc.font;

        Component title = Component.translatable(ClientStateCache.isFallbackActive()
                ? "hud.immersive_melodies_ensemble_sync.title_fallback"
                : "hud.immersive_melodies_ensemble_sync.title");
        List<Component> lines = new ArrayList<>(shown);
        for (int i = 0; i < shown; i++) {
            ClientStateCache.Entry entry = entries.get(i);
            PlayerMusicState state = entry.state();

            MutableComponent line = Component.empty()
                    .append(Component.literal(state.name()).withStyle(ChatFormatting.WHITE))
                    .append(Component.literal(" · ").withStyle(ChatFormatting.DARK_GRAY))
                    .append(ClientStateCache.melodyName(state).copy().withStyle(ChatFormatting.AQUA))
                    .append(Component.literal(" [").withStyle(ChatFormatting.DARK_GRAY))
                    .append(ClientStateCache.statusText(state).copy().withStyle(ClientStateCache.statusColor(state)))
                    .append(Component.literal("]").withStyle(ChatFormatting.DARK_GRAY));

            if (state.playing() && state.hasStartTime()) {
                line.append(Component.literal(" " + ClientStateCache.formatElapsed(gameTime - state.startTime()))
                        .withStyle(ChatFormatting.GRAY));
            }
            lines.add(line);
        }

        Component more = entries.size() > shown
                ? Component.translatable("hud.immersive_melodies_ensemble_sync.more", entries.size() - shown)
                : null;

        int textWidth = font.width(title);
        for (Component line : lines) {
            textWidth = Math.max(textWidth, font.width(line));
        }
        if (more != null) {
            textWidth = Math.max(textWidth, font.width(more));
        }

        int x = ClientConfig.HUD_X.get();
        int y = ClientConfig.HUD_Y.get();
        int totalHeight = 11 + lines.size() * 11 + (more != null ? 11 : 0);

        graphics.fill(x - 4, y - 4, x + textWidth + 4, y + totalHeight + 2, 0x90000000);
        graphics.drawString(font, title, x, y, 0xFFFFAA00, true);

        int currentY = y + 11;
        for (Component line : lines) {
            graphics.drawString(font, line, x, currentY, 0xFFFFFF, true);
            currentY += 11;
        }
        if (more != null) {
            graphics.drawString(font, more, x, currentY, 0xA0A0A0, true);
        }
    }
}
