package com.immersive.ensemble_sync.client;

import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;

import java.util.List;

/**
 * 在原版 Immersive Melodies 乐器选曲界面左侧绘制合奏侧栏。
 * 纯客户端实现，不依赖 Mixin：通过 NeoForge 的 ScreenEvent 渲染与拦截鼠标点击。
 */
public final class MelodyScreenOverlay {
    private static final int ROW_HEIGHT = 22;
    private static final int PANEL_HEIGHT = 215;
    private static final int MIN_WIDTH = 100;
    private static final int MAX_WIDTH = 200;
    private static final int HEADER_HEIGHT = 18;
    private static final int FOLLOW_BUTTON_HEIGHT = 18;

    private MelodyScreenOverlay() {
    }

    /** 当前滚动偏移（以行计），静态持有以便滚轮事件与渲染共享。 */
    private static int scrollOffset = 0;
    /** 高精度滚轮/触控板的累计滚动余量，避免小于半格的滚动被取整丢弃。 */
    private static double scrollRemainder = 0.0D;

    /** 界面关闭时重置滚动位置，下次打开回到顶部。 */
    public static void resetScroll() {
        scrollOffset = 0;
        scrollRemainder = 0.0D;
    }

    private record Layout(
            int x,
            int y,
            int width,
            int height,
            int rowsY,
            List<ClientStateCache.Entry> entries,
            int total,
            int shown,
            int scrollOffset,
            int maxScroll,
            int rowsPerPage,
            int followButtonY
    ) {
        boolean contains(double mouseX, double mouseY) {
            return mouseX >= x && mouseX < x + width && mouseY >= y && mouseY < y + height;
        }

        int rowAt(double mouseX, double mouseY) {
            if (!contains(mouseX, mouseY) || mouseY < rowsY) {
                return -1;
            }
            int index = (int) ((mouseY - rowsY) / ROW_HEIGHT);
            return index >= 0 && index < shown ? index : -1;
        }

        boolean followButtonAt(double mouseX, double mouseY) {
            return contains(mouseX, mouseY)
                    && mouseX >= x + 4 && mouseX < x + width - 4
                    && mouseY >= followButtonY && mouseY < followButtonY + FOLLOW_BUTTON_HEIGHT;
        }
    }

    private static Layout layout(Screen screen) {
        // 与原版 ImmersiveMelodiesScreen 的面板位置对齐
        int paperX = (screen.width - 192) / 2;
        int paperY = (screen.height - 230) / 2;
        int availableLeft = paperX - 8;
        int width = Math.min(MAX_WIDTH, availableLeft);
        if (width < MIN_WIDTH) {
            // 屏幕太窄时隐藏侧栏，避免遮挡原版选曲界面
            return null;
        }
        int x = Math.max(4, paperX - width - 4);
        // 屏幕高度不足以容纳完整面板时隐藏，避免跟随按钮落到屏幕外无法点击
        if (screen.height - 8 < PANEL_HEIGHT) {
            return null;
        }
        int y = Math.max(4, Math.min(paperY, screen.height - PANEL_HEIGHT - 4));

        List<ClientStateCache.Entry> all = ClientStateCache.snapshot();
        int total = all.size();
        int rowsY = y + HEADER_HEIGHT + 2;
        int followButtonY = y + PANEL_HEIGHT - 22;
        // 行区域 = 标题栏与跟随按钮之间；可见行数由可用高度决定，超出部分滚动查看
        int rowsAreaHeight = followButtonY - rowsY - 2;
        int rowsPerPage = Math.max(1, rowsAreaHeight / ROW_HEIGHT);
        int maxScroll = Math.max(0, total - rowsPerPage);
        if (scrollOffset > maxScroll) {
            scrollOffset = maxScroll;
        }
        if (scrollOffset < 0) {
            scrollOffset = 0;
        }
        int shown = Math.min(rowsPerPage, total - scrollOffset);
        List<ClientStateCache.Entry> entries = shown == 0
                ? List.of()
                : List.copyOf(all.subList(scrollOffset, scrollOffset + shown));
        return new Layout(x, y, width, PANEL_HEIGHT, rowsY, entries, total, shown,
                scrollOffset, maxScroll, rowsPerPage, followButtonY);
    }

    /**
     * 处理滚轮滚动。返回值表示事件是否已被侧栏消费。
     */
    public static boolean mouseScrolled(Screen screen, double scrollDelta) {
        Layout layout = layout(screen);
        if (layout == null || layout.total() <= layout.rowsPerPage()) {
            scrollRemainder = 0.0D;
            return false;
        }
        // 一个滚轮刻度约移动一行；小数滚动量先累计，累计满一整行再移动
        scrollRemainder += scrollDelta;
        int step = (int) scrollRemainder;
        if (step == 0) {
            return false;
        }
        int rawNext = layout.scrollOffset() - step;
        int next = Math.max(0, Math.min(layout.maxScroll(), rawNext));
        if (next == rawNext) {
            scrollRemainder -= step;
        } else {
            scrollRemainder = 0.0D;
        }
        if (next == layout.scrollOffset()) {
            scrollRemainder = 0.0D;
            return false;
        }
        scrollOffset = next;
        return true;
    }

    public static void render(Screen screen, GuiGraphics graphics, int mouseX, int mouseY) {
        Layout layout = layout(screen);
        if (layout == null) {
            return;
        }

        Minecraft mc = Minecraft.getInstance();
        Font font = mc.font;
        int x = layout.x();
        int y = layout.y();
        int width = layout.width();

        // 背景与边框
        graphics.fill(x, y, x + width, y + layout.height(), 0xD0101010);
        graphics.fill(x, y, x + width, y + 1, 0xFF505050);
        graphics.fill(x, y + layout.height() - 1, x + width, y + layout.height(), 0xFF303030);

        // 标题
        graphics.drawCenteredString(font,
                Component.translatable("screen.immersive_melodies_ensemble_sync.title"),
                x + width / 2, y + 5, 0xFFFFFF);

        if (layout.entries().isEmpty()) {
            String text = font.plainSubstrByWidth(
                    Component.translatable("screen.immersive_melodies_ensemble_sync.empty").getString(),
                    width - 10);
            graphics.drawCenteredString(font, text, x + width / 2, y + 80, 0xA0A0A0);
        } else {
            for (int i = 0; i < layout.entries().size(); i++) {
                ClientStateCache.Entry entry = layout.entries().get(i);
                PlayerMusicState state = entry.state();
                int rowY = layout.rowsY() + i * ROW_HEIGHT;
                boolean hovered = layout.rowAt(mouseX, mouseY) == i;

                if (hovered) {
                    graphics.fill(x + 3, rowY, x + width - 3, rowY + ROW_HEIGHT - 1, 0x40FFFFFF);
                }

                ChatFormatting statusColor = ClientStateCache.statusColor(state);
                Integer statusRgb = statusColor.getColor();
                int bulletColor = statusRgb != null ? statusRgb : 0xFFFFFF;
                graphics.drawString(font, "●", x + 4, rowY + 2, bulletColor, false);

                String name = font.plainSubstrByWidth(state.name(), width - 22);
                graphics.drawString(font, name, x + 14, rowY + 2, 0xFFFFFF, false);

                String melody = font.plainSubstrByWidth(ClientStateCache.melodyName(state).getString(), width - 18);
                graphics.drawString(font, melody, x + 14, rowY + 12, 0x55FFFF, false);
            }

            // 列表超出一屏时绘制滚动条（行区域右侧），并显示总人数
            if (layout.total() > layout.rowsPerPage()) {
                int areaY = layout.rowsY();
                int areaHeight = layout.rowsPerPage() * ROW_HEIGHT;
                int barX = x + width - 3;
                graphics.fill(barX, areaY, barX + 2, areaY + areaHeight, 0x40FFFFFF);
                float thumbRatio = (float) layout.rowsPerPage() / layout.total();
                int thumbHeight = Math.max(6, (int) (areaHeight * thumbRatio));
                int thumbTravel = areaHeight - thumbHeight;
                int thumbY = areaY + (int) (thumbTravel * (float) layout.scrollOffset() / layout.maxScroll());
                graphics.fill(barX, thumbY, barX + 2, thumbY + thumbHeight, 0xFFA0A0A0);

                String count = Component.translatable(
                        "screen.immersive_melodies_ensemble_sync.count", layout.total()).getString();
                graphics.drawString(font, count, x + 5, areaY + areaHeight + 1, 0x909090, false);
            }
        }

        // “跟随最近演奏者”按钮
        boolean buttonHovered = layout.followButtonAt(mouseX, mouseY);
        graphics.fill(x + 4, layout.followButtonY(), x + width - 4, layout.followButtonY() + FOLLOW_BUTTON_HEIGHT,
                buttonHovered ? 0xFF4A6A4A : 0xFF333333);
        String buttonText = font.plainSubstrByWidth(
                Component.translatable("screen.immersive_melodies_ensemble_sync.follow_nearest").getString(),
                width - 12);
        graphics.drawCenteredString(font, buttonText, x + width / 2, layout.followButtonY() + 5, 0xFFFFFF);

        // 悬停玩家时显示完整信息
        int hoveredRow = layout.rowAt(mouseX, mouseY);
        if (hoveredRow >= 0) {
            ClientStateCache.Entry entry = layout.entries().get(hoveredRow);
            PlayerMusicState state = entry.state();
            long gameTime = mc.level != null ? mc.level.getGameTime() : 0L;
            MutableComponent tooltip = Component.empty()
                    .append(Component.literal(state.name()).withStyle(ChatFormatting.WHITE))
                    .append(Component.literal(" · ").withStyle(ChatFormatting.DARK_GRAY))
                    .append(ClientStateCache.instrumentName(state).copy().withStyle(ChatFormatting.YELLOW))
                    .append(Component.literal(" → ").withStyle(ChatFormatting.DARK_GRAY))
                    .append(ClientStateCache.melodyName(state).copy().withStyle(ChatFormatting.AQUA))
                    .append(Component.literal(" [").withStyle(ChatFormatting.DARK_GRAY))
                    .append(ClientStateCache.statusText(state).copy().withStyle(ClientStateCache.statusColor(state)))
                    .append(Component.literal("] ").withStyle(ChatFormatting.DARK_GRAY))
                    .append(Component.literal(ClientStateCache.distanceText(entry)).withStyle(ChatFormatting.GRAY));
            if (state.playing() && state.hasStartTime()) {
                tooltip.append(Component.literal(" " + ClientStateCache.formatElapsed(gameTime - state.startTime()))
                        .withStyle(ChatFormatting.GRAY));
            }
            tooltip.append(Component.literal(" | ").withStyle(ChatFormatting.DARK_GRAY))
                    .append(Component.translatable("screen.immersive_melodies_ensemble_sync.click_to_follow")
                            .withStyle(ChatFormatting.GREEN));
            graphics.renderTooltip(font, tooltip, mouseX, mouseY);
        }
    }

    /**
     * 处理鼠标左键点击。返回值表示事件是否已被侧栏消费。
     */
    public static boolean mouseClicked(Screen screen, double mouseX, double mouseY, int button) {
        if (button != 0) {
            return false;
        }
        Layout layout = layout(screen);
        if (layout == null || !layout.contains(mouseX, mouseY)) {
            return false;
        }

        if (layout.followButtonAt(mouseX, mouseY)) {
            if (ClientActions.followNearest()) {
                screen.onClose();
            }
            return true;
        }

        int row = layout.rowAt(mouseX, mouseY);
        if (row >= 0) {
            int entityId = layout.entries().get(row).state().entityId();
            if (ClientActions.follow(entityId)) {
                screen.onClose();
            }
            return true;
        }

        // 点击侧栏空白区域也拦截，避免穿透到原版界面
        return true;
    }
}
