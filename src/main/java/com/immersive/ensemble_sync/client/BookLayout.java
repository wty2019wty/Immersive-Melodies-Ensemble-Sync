package com.immersive.ensemble_sync.client;

record BookLayout(int left, int top, int pageWidth, int height) {
    static BookLayout fit(int width, int height) {
        int page = Math.min((width - 16) / 2, Math.min((height - 18) * 192 / 215,
                Math.max(192, Math.min(width * 2 / 5, height * 4 / 5 * 192 / 215))));
        int paperHeight = page * 215 / 192;
        return new BookLayout(width / 2 - page, (height - paperHeight) / 2, page, paperHeight);
    }

    int spine() { return left + pageWidth; }
    int inset() { return pageWidth * 8 / 100; }
    int contentWidth() { return pageWidth - 2 * inset(); }
    int start(boolean right) { return (right ? spine() : left) + inset(); }
    int header() { return top + Math.max(9, height / 15); }
    int search() { return header() + 15; }
    int rows() { return search() + 16; }
    int footer() { return top + height * 184 / 215; }
    int listHeight() { return footer() - rows() - 4; }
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
