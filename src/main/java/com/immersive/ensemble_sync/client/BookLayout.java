package com.immersive.ensemble_sync.client;

record BookLayout(int left, int top, int pageWidth, int height) {
    static BookLayout fit(int width, int height) {
        // 极小窗口（高 GUI 缩放）下保持定尺寸居中：page 不低于纸纹理最小可用宽，
        // 避免 contentWidth/listHeight 退化为非正值后行绘制越出页面。
        int page = Math.min((width - 16) / 2, Math.min((height - 18) * 192 / 215,
                Math.max(192, Math.min(width * 2 / 5, height * 4 / 5 * 192 / 215))));
        page = Math.max(page, Math.min(192, Math.max(1, width / 2)));
        int paperHeight = page * 215 / 192;
        int left = Math.max(0, width / 2 - page);
        int top = Math.max(0, (height - paperHeight) / 2);
        return new BookLayout(left, top, page, paperHeight);
    }

    int spine() { return left + pageWidth; }
    int inset() { return pageWidth * 8 / 100; }
    /** 内容区右侧宽度（含滑条及左右留白）：滑条放在此区，不覆盖行文字。 */
    int gutter() { return Math.max(8, pageWidth * 6 / 100); }
    int contentWidth() { return Math.max(1, pageWidth - 2 * inset() - gutter()); }
    int start(boolean right) { return (right ? spine() : left) + inset(); }
    /** 滑条轨道左缘：内容区右侧留白区内，距内容右缘 2px。 */
    int scrollbarX(boolean right) { return start(right) + contentWidth() + 2; }
    int header() { return top + Math.max(9, height / 15); }
    int search() { return header() + 15; }
    int rows() { return search() + 16; }
    int footer() { return top + height * 184 / 215; }
    int listHeight() { return Math.max(0, footer() - rows() - 4); }
    int capacity(int rowHeight) { return Math.max(1, listHeight() / rowHeight); }

    int toolX(int offset) {
        int base = start(false);
        return base + (offset + 75) * (contentWidth() - 16) / 134;
    }

    int rowAt(double mouseY, int step) {
        if (mouseY < rows() || mouseY >= rows() + capacity(step) * step) return -1;
        return (int) ((mouseY - rows()) / step);
    }
}
