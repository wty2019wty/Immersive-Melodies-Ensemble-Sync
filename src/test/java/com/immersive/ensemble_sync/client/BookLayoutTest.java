package com.immersive.ensemble_sync.client;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** {@link BookLayout} 布局计算测试：只测几何公式与边界，不启动游戏。 */
class BookLayoutTest {

    @Test
    void 标准窗口下页面尺寸与居中() {
        // 854x480 为常见桌面窗口；期望值由公式复算后锁定（page=341, paperHeight=381），防止无意改动导致 UI 错位
        BookLayout layout = BookLayout.fit(854, 480);
        assertEquals(341, layout.pageWidth());
        assertEquals(381, layout.height());
        assertEquals(86, layout.left());
        assertEquals(49, layout.top());
        assertEquals(427, layout.spine());
    }

    @ParameterizedTest(name = "窗口 {0}x{1} 时页面宽应为 {2}")
    @CsvSource({
            "854, 480, 341",
            "1920, 1080, 768",
            "427, 240, 192",
            "100, 100, 50",
            "320, 240, 160",
    })
    void 不同窗口尺寸的页面宽度(int width, int height, int expectedPage) {
        BookLayout layout = BookLayout.fit(width, height);
        assertEquals(expectedPage, layout.pageWidth(), "width=" + width + ", height=" + height);
    }

    @Test
    void 超大窗口按窗口比例放大不设硬顶() {
        // fit 不对页面宽设硬顶：超大窗口按 height*192/215 与 width/2 的较小者放大
        BookLayout layout = BookLayout.fit(3840, 2160);
        assertEquals(1536, layout.pageWidth());
    }

    @Test
    void 极小窗口保持正尺寸() {
        BookLayout layout = BookLayout.fit(1, 1);
        assertTrue(layout.pageWidth() > 0, "页面宽应为正");
        assertTrue(layout.height() > 0, "页面高应为正");
        assertTrue(layout.contentWidth() >= 1, "内容宽至少为 1");
        assertTrue(layout.capacity(11) >= 1, "列表容量至少为 1");
        assertEquals(0, layout.left());
        assertEquals(0, layout.top());
    }

    @Test
    void 零尺寸窗口不抛异常且保持下限() {
        BookLayout layout = BookLayout.fit(0, 0);
        assertTrue(layout.pageWidth() > 0);
        assertTrue(layout.contentWidth() >= 1);
        assertTrue(layout.capacity(14) >= 1);
    }

    @Test
    void 内容宽度与边距关系() {
        BookLayout layout = BookLayout.fit(854, 480);
        // contentWidth = pageWidth - 2*inset - gutter
        assertEquals(layout.pageWidth() - 2 * layout.inset() - layout.gutter(), layout.contentWidth());
        assertTrue(layout.inset() >= 0);
        assertTrue(layout.gutter() >= 8, "沟槽至少 8px");
    }

    @Test
    void 右页起始位置在书脊右侧() {
        BookLayout layout = BookLayout.fit(854, 480);
        assertEquals(layout.left() + layout.inset(), layout.start(false));
        assertEquals(layout.spine() + layout.inset(), layout.start(true));
        assertTrue(layout.start(true) > layout.start(false));
    }

    @Test
    void 滑条轨道位于内容区右侧留白() {
        BookLayout layout = BookLayout.fit(854, 480);
        // scrollbarX = start + contentWidth + 2，必须在当前页内且不越过页面右缘
        int leftX = layout.scrollbarX(false);
        assertEquals(layout.start(false) + layout.contentWidth() + 2, leftX);
        assertTrue(leftX < layout.spine(), "左页滑条应位于书脊左侧");
        int rightX = layout.scrollbarX(true);
        assertTrue(rightX > layout.spine(), "右页滑条应位于书脊右侧");
        assertTrue(rightX < layout.left() + layout.pageWidth() * 2, "右页滑条不应溢出双页总宽");
    }

    @Test
    void 行区头尾顺序() {
        BookLayout layout = BookLayout.fit(854, 480);
        assertTrue(layout.header() < layout.search(), "标题应在搜索框上方");
        assertTrue(layout.search() < layout.rows(), "搜索框应在行区上方");
        assertTrue(layout.rows() < layout.footer(), "行区应在页脚上方");
        assertTrue(layout.listHeight() >= 0);
    }

    @ParameterizedTest(name = "行高 {0}px 的容量应为 {1}")
    @CsvSource({
            "11, 24",
            "14, 19",
            "23, 11",
    })
    void 容量计算(int rowHeight, int expectedCapacity) {
        BookLayout layout = BookLayout.fit(854, 480);
        assertEquals(expectedCapacity, layout.capacity(rowHeight));
    }

    @Test
    void 行点击命中() {
        BookLayout layout = BookLayout.fit(854, 480);
        int rows = layout.rows();
        assertEquals(0, layout.rowAt(rows, 11));
        assertEquals(0, layout.rowAt(rows + 10.9, 11));
        assertEquals(1, layout.rowAt(rows + 11, 11));
        assertEquals(2, layout.rowAt(rows + 22, 11));
    }

    @Test
    void 行区外点击返回负一() {
        BookLayout layout = BookLayout.fit(854, 480);
        int rows = layout.rows();
        assertEquals(-1, layout.rowAt(rows - 1, 11));
        assertEquals(-1, layout.rowAt(rows - 0.1, 11));
        int lastRowY = rows + (layout.capacity(11) - 1) * 11;
        assertTrue(layout.rowAt(lastRowY, 11) >= 0);
        assertEquals(-1, layout.rowAt(rows + layout.capacity(11) * 11.0, 11));
        assertEquals(-1, layout.rowAt(rows + 10000, 11));
    }

    @Test
    void 工具栏偏移映射单调递增且落在内容区内() {
        BookLayout layout = BookLayout.fit(854, 480);
        int[] offsets = {-75, -48, -28, -8, 19, 59};
        int previous = Integer.MIN_VALUE;
        for (int offset : offsets) {
            int x = layout.toolX(offset);
            assertTrue(x > previous, "工具按钮 X 应随偏移递增: offset=" + offset);
            assertTrue(x >= layout.start(false), "工具按钮不应超出左页内容区左缘");
            previous = x;
        }
        // toolX(59) 的按钮右缘（约 19px 宽）应仍在左页内
        assertTrue(layout.toolX(59) < layout.spine(), "最右工具按钮应在书脊左侧");
    }

    @Test
    void 页脚位置跟随页面比例() {
        BookLayout layout = BookLayout.fit(854, 480);
        assertEquals(layout.top() + layout.height() * 184 / 215, layout.footer());
        assertTrue(layout.footer() < layout.top() + layout.height());
    }
}
