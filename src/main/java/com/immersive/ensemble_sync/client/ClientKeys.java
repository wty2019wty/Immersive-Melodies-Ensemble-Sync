package com.immersive.ensemble_sync.client;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import org.lwjgl.glfw.GLFW;

/**
 * 客户端按键绑定。
 * 合奏面板已集成进原版乐器选曲界面，因此只保留一键跟随快捷键。
 */
public final class ClientKeys {
    public static final String CATEGORY = "key.categories.immersive_melodies_ensemble_sync";

    public static final KeyMapping FOLLOW_NEAREST = new KeyMapping(
            "key.immersive_melodies_ensemble_sync.follow_nearest",
            InputConstants.Type.KEYSYM,
            GLFW.GLFW_KEY_G,
            CATEGORY
    );

    private ClientKeys() {
    }
}
