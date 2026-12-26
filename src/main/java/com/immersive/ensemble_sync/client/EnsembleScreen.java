package com.immersive.ensemble_sync.client;

import com.immersive.ensemble_sync.network.PlayerMusicState;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

/**
 * 合奏面板：列出附近玩家手持乐器的曲目与状态，可逐一点击“跟随”。
 */
public class EnsembleScreen extends Screen {
    private static final int MAX_ROWS = 8;
    private static final int ROW_HEIGHT = 24;

    private final Component screenTitle = Component.translatable("screen.immersive_melodies_ensemble_sync.title");

    private List<ClientStateCache.Entry> entries = List.of();
    private List<Integer> signature = List.of();
    private int totalCount;
    private int panelX;
    private int panelY;
    private int panelWidth;
    private int panelHeight;
    private int headerHeight = 32;

    public EnsembleScreen() {
        super(Component.translatable("screen.immersive_melodies_ensemble_sync.title"));
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    protected void init() {
        refreshEntries();
        rebuild();
    }

    @Override
    public void tick() {
        super.tick();
        refreshEntries();
        List<Integer> newSignature = signatureOf(entries);
        if (!newSignature.equals(signature)) {
            rebuild();
        }
    }

    private void refreshEntries() {
        List<ClientStateCache.Entry> all = ClientStateCache.snapshot();
        totalCount = all.size();

        List<ClientStateCache.Entry> shown = new ArrayList<>(all);
        if (shown.size() > MAX_ROWS) {
            shown = new ArrayList<>(shown.subList(0, MAX_ROWS));
        }
        // 面板按玩家名排序，避免因距离变化导致按钮频繁重排
        shown.sort(Comparator
                .comparing((ClientStateCache.Entry e) -> e.state().name().toLowerCase(Locale.ROOT))
                .thenComparingInt(e -> e.state().entityId()));
        entries = List.copyOf(shown);
    }

    private static List<Integer> signatureOf(List<ClientStateCache.Entry> entries) {
        List<Integer> result = new ArrayList<>(entries.size() + 2);
        result.add(ClientStateCache.isServerAvailable() ? 1 : 0);
        result.add(ClientStateCache.isFallbackActive() ? 1 : 0);
        for (ClientStateCache.Entry entry : entries) {
            result.add(entry.state().entityId());
        }
        return result;
    }

    private void rebuild() {
        clearWidgets();
        signature = signatureOf(entries);

        boolean fallback = ClientStateCache.isFallbackActive();
        headerHeight = fallback ? 46 : 32;

        int rowCount = Math.max(1, entries.size());
        int truncatedHeight = totalCount > entries.size() ? 11 : 0;
        panelWidth = Math.min(460, Math.max(280, this.width - 40));
        panelHeight = headerHeight + rowCount * ROW_HEIGHT + truncatedHeight + 34;
        panelX = (this.width - panelWidth) / 2;
        panelY = (this.height - panelHeight) / 2;

        for (int i = 0; i < entries.size(); i++) {
            ClientStateCache.Entry entry = entries.get(i);
            int entityId = entry.state().entityId();
            int rowY = panelY + headerHeight + i * ROW_HEIGHT;
            addRenderableWidget(Button.builder(
                            Component.translatable("screen.immersive_melodies_ensemble_sync.follow"),
                            button -> follow(entityId))
                    .bounds(panelX + panelWidth - 72, rowY + 1, 64, 18)
                    .build());
        }

        int buttonY = panelY + panelHeight - 26;
        addRenderableWidget(Button.builder(
                        Component.translatable("screen.immersive_melodies_ensemble_sync.follow_nearest"),
                        button -> followNearest())
                .bounds(panelX + 10, buttonY, 150, 18)
                .build());
        addRenderableWidget(Button.builder(
                        Component.translatable("screen.immersive_melodies_ensemble_sync.close"),
                        button -> onClose())
                .bounds(panelX + panelWidth - 72, buttonY, 64, 18)
                .build());
    }

    private void follow(int entityId) {
        if (ClientActions.follow(entityId)) {
            onClose();
        }
    }

    private void followNearest() {
        if (ClientActions.followNearest()) {
            onClose();
        }
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        super.renderBackground(graphics, mouseX, mouseY, partialTick);

        graphics.fill(panelX, panelY, panelX + panelWidth, panelY + panelHeight, 0xD0101010);
        graphics.fill(panelX, panelY, panelX + panelWidth, panelY + 1, 0xFF505050);
        graphics.drawCenteredString(font, screenTitle, width / 2, panelY + 10, 0xFFFFFF);
        if (ClientStateCache.isFallbackActive()) {
            graphics.drawCenteredString(font,
                    Component.translatable("screen.immersive_melodies_ensemble_sync.fallback_notice"),
                    width / 2, panelY + 23, 0xC0C0C0);
        }

        if (entries.isEmpty()) {
            Component message = Component.translatable(ClientStateCache.isServerAvailable() || ClientStateCache.isFallbackActive()
                    ? "screen.immersive_melodies_ensemble_sync.empty"
                    : "screen.immersive_melodies_ensemble_sync.unavailable");
            graphics.drawCenteredString(font, message, width / 2, panelY + headerHeight + ROW_HEIGHT / 2 - 4, 0xA0A0A0);
        } else {
            long gameTime = minecraft != null && minecraft.level != null ? minecraft.level.getGameTime() : 0L;
            for (int i = 0; i < entries.size(); i++) {
                ClientStateCache.Entry entry = entries.get(i);
                PlayerMusicState state = entry.state();
                int rowY = panelY + headerHeight + i * ROW_HEIGHT;
                int textX = panelX + 12;

                MutableComponent line = Component.empty()
                        .append(Component.literal(state.name()).withStyle(ChatFormatting.WHITE))
                        .append(Component.literal(" · ").withStyle(ChatFormatting.DARK_GRAY))
                        .append(ClientStateCache.instrumentName(state).copy().withStyle(ChatFormatting.YELLOW))
                        .append(Component.literal(" → ").withStyle(ChatFormatting.DARK_GRAY))
                        .append(ClientStateCache.melodyName(state).copy().withStyle(ChatFormatting.AQUA));
                graphics.drawString(font, line, textX, rowY + 3, 0xFFFFFF, false);

                MutableComponent status = Component.empty()
                        .append(ClientStateCache.statusText(state).copy().withStyle(ClientStateCache.statusColor(state)))
                        .append(Component.literal("  " + ClientStateCache.distanceText(entry)).withStyle(ChatFormatting.GRAY));
                if (state.playing() && state.hasStartTime()) {
                    status.append(Component.literal("  " + ClientStateCache.formatElapsed(gameTime - state.startTime()))
                            .withStyle(ChatFormatting.GRAY));
                }
                graphics.drawString(font, status, textX, rowY + 13, 0xFFFFFF, false);
            }

            if (totalCount > entries.size()) {
                Component truncated = Component.translatable(
                        "screen.immersive_melodies_ensemble_sync.truncated",
                        totalCount - entries.size());
                graphics.drawString(font, truncated, panelX + 12, panelY + headerHeight + entries.size() * ROW_HEIGHT + 1, 0x909090, false);
            }
        }

        super.render(graphics, mouseX, mouseY, partialTick);
    }
}
