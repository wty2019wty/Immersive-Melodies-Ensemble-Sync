package com.immersive.ensemble_sync.client.mixin;

import net.minecraft.client.gui.components.AbstractSelectionList;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

/**
 * 上传列表将滚动条绘制在组件右缘之外（getScrollbarPosition = getX+width+2，
 * 宽 6px），而原版 isMouseOver 仅认组件矩形 [getX, getRight]，导致
 * AbstractSelectionList.mouseClicked 先更新 scrolling 后被 isMouseOver
 * 判定为越界而整次返回 false，滚动条无法拖动。
 * 本 mixin 把命中域精确扩展为「条形区 [getX, getScrollbarPosition+6)，
 * 且 getMaxScroll()>0 时」；无滚动条时退回原版矩形，不扩大死区。
 */
@Mixin(targets = "immersive_melodies.client.gui.MelodyUploadScreen$LocalFileList", remap = false)
public abstract class MelodyUploadListMixin {
    @Shadow protected abstract int getScrollbarPosition();

    // 锚点为上游 0.8.6 AbstractSelectionList#isMouseOver 的签名与几何：
    // getScrollbarPosition = getX+width+2（宽 6px），命中域扩展到 [getX, getScrollbarPosition+6)。
    // 已拆到可选配置，上游签名变化时只丢此修复、不阻断启动。
    public boolean isMouseOver(double mouseX, double mouseY) {
        AbstractSelectionList<?> list = (AbstractSelectionList<?>) (Object) this;
        if (mouseY < list.getY() || mouseY > list.getBottom()) return false;
        if (list.getMaxScroll() <= 0) {
            return mouseX >= list.getX() && mouseX <= list.getRight();
        }
        return mouseX >= list.getX() && mouseX < getScrollbarPosition() + 6;
    }
}
