package com.immersive.ensemble_sync.client.mixin;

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
    @Shadow public abstract int getX();
    @Shadow public abstract int getY();
    @Shadow public abstract int getBottom();

    public boolean isMouseOver(double mouseX, double mouseY) {
        return mouseY >= getY()
                && mouseY <= getBottom()
                && mouseX >= getX()
                && mouseX <= getScrollbarPosition() + 6;
    }
}
