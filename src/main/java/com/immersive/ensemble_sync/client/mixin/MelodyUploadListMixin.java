package com.immersive.ensemble_sync.client.mixin;

import net.minecraft.client.gui.components.AbstractSelectionList;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

/**
 * The upload list places its scrollbar just outside the list widget.  The
 * vanilla hit test only considers the widget rectangle, so a click on the
 * visible scrollbar sets the internal scrolling flag and is then rejected by
 * {@code isMouseOver}.  Include the six-pixel scrollbar in that hit test.
 */
@Mixin(targets = "immersive_melodies.client.gui.MelodyUploadScreen$LocalFileList", remap = false)
public abstract class MelodyUploadListMixin {
    @Shadow protected abstract int getScrollbarPosition();

    public boolean isMouseOver(double mouseX, double mouseY) {
        AbstractSelectionList<?> list = (AbstractSelectionList<?>) (Object) this;
        return mouseY >= list.getY()
                && mouseY <= list.getBottom()
                && mouseX >= list.getX()
                && mouseX <= getScrollbarPosition() + 6;
    }
}
