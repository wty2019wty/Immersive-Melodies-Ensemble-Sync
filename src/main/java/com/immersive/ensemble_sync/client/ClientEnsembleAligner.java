package com.immersive.ensemble_sync.client;

import immersive_melodies.Config;
import immersive_melodies.client.MelodyProgressManager;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;

/**
 * 客户端本地合奏对齐：
 * 按曲目把附近正在演奏的玩家分组，并让所有客户端听到的播放进度对齐到组内最早开始者。
 *
 * 原版 autoSynchronize 是“最晚开始者优先”的本地覆盖（后加入者会让其他人在本地从头重播），
 * 而且不比较曲目：晚开始者会用自己的曲目连同起始刻一起盖掉早开始者的本地播放。
 * {@code forceDisableAutoSync} 开启（默认）时，本模组在运行时
 * 关闭原版 autoSynchronize（不写回原版配置文件），改由本模组的“同曲目、最早开始者优先、
 * 组内统一时间线”逻辑接管；关闭时本模组不干预，对齐完全交给原版 autoSynchronize。
 */
public final class ClientEnsembleAligner {
    private ClientEnsembleAligner() {
    }

    /** 被本模组覆盖前的原版 autoSynchronize 取值，供用户关闭 forceDisableAutoSync 时恢复。 */
    private static boolean savedAutoSynchronize;
    private static boolean overridden;

    public static void tick(Minecraft mc) {
        applyAutoSyncOverride();

        if (!ClientConfig.FORCE_DISABLE_AUTO_SYNC.get()) {
            // 原版 autoSynchronize 接管对齐，本模组不再覆盖本地进度
            return;
        }

        if (mc.level == null || mc.player == null) {
            return;
        }

        long gameTime = mc.level.getGameTime();
        for (ClientStateCache.EntityState entry : ClientStateCache.effectiveStatesIncludingSelf()) {
            if (!entry.state().playing()) {
                continue;
            }
            Entity entity = entry.entity();
            if (entity == null) {
                continue;
            }
            // 同曲目合奏组的有效 startTime 已统一为组内最早开始者的起始刻
            MelodyProgressManager.INSTANCE.getProgress(entity)
                    .overwrite(entry.state().melody(), entry.state().startTime(), gameTime);
        }
    }

    /**
     * 按配置覆盖/恢复原版 autoSynchronize：
     * 开启时只改运行内存中的字段（首次覆盖前记下原值）；关闭时恢复原值，不写回原版配置文件。
     */
    private static void applyAutoSyncOverride() {
        if (ClientConfig.FORCE_DISABLE_AUTO_SYNC.get()) {
            if (!overridden) {
                savedAutoSynchronize = Config.getInstance().autoSynchronize;
                overridden = true;
            }
            if (Config.getInstance().autoSynchronize) {
                Config.getInstance().autoSynchronize = false;
            }
        } else if (overridden) {
            Config.getInstance().autoSynchronize = savedAutoSynchronize;
            overridden = false;
        }
    }
}