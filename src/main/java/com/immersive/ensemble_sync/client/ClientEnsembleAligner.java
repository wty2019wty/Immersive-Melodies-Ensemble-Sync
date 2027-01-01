package com.immersive.ensemble_sync.client;

import immersive_melodies.Config;
import immersive_melodies.client.MelodyProgressManager;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;

import java.util.List;

/**
 * 客户端本地合奏对齐：
 * 按曲目把附近正在演奏的玩家与生物分组，并让所有客户端听到的播放进度对齐到组内最早开始者。
 *
 * 原版 autoSynchronize 是“最晚开始者优先”的本地覆盖（后加入者会让其他人在本地从头重播），
 * 而且不比较曲目：晚开始者会用自己的曲目连同起始刻一起盖掉早开始者的本地播放。
 * {@code forceDisableAutoSync} 开启（默认）时，本模组在运行时
 * 关闭原版 autoSynchronize（不写回原版配置文件），改由本模组的“同曲目、最早开始者优先、
 * 组内统一时间线”逻辑接管；关闭时本模组不干预，对齐完全交给原版 autoSynchronize。
 *
 * 与原版 sync 一致，仅对相机可听距离（{@code maxAudibleDistance}）内的演奏实体写入本地播放进度，
 * 避免改写根本听不到的实体的 MelodyProgress，也避免为其创建不会释放的进度条目。
 */
public final class ClientEnsembleAligner {
    private ClientEnsembleAligner() {
    }

    /** 被本模组覆盖前的原版 autoSynchronize 取值，供用户关闭 forceDisableAutoSync 时恢复。 */
    private static boolean savedAutoSynchronize;
    private static boolean overridden;

    /**
     * 每个客户端游戏刻调用（在计算本刻实体状态快照之前）。
     * 按配置覆盖/恢复原版 autoSynchronize；即使不在世界中也要保持内存字段与配置一致。
     */
    static void applyAutoSyncOverride() {
        if (ClientConfig.FORCE_DISABLE_AUTO_SYNC.get()) {
            if (!overridden) {
                savedAutoSynchronize = Config.getInstance().autoSynchronize;
                overridden = true;
                // 本模组写入的 false 记为当前基准；期间外部改写该字段即视为新基准，不再用旧值覆盖恢复
            } else if (Config.getInstance().autoSynchronize != savedAutoSynchronize && !Config.getInstance().autoSynchronize) {
                // 外部代码在覆盖期间把值改回了非我们写入的值：保留该新基准，直到再次强制关闭时重新记录
                savedAutoSynchronize = Config.getInstance().autoSynchronize;
                overridden = false;
                return;
            }
            if (Config.getInstance().autoSynchronize) {
                Config.getInstance().autoSynchronize = false;
            }
        } else if (overridden) {
            // 仅当当前值仍是本模组写入的 false 时才恢复；外部已改的值保留
            if (!Config.getInstance().autoSynchronize) {
                Config.getInstance().autoSynchronize = savedAutoSynchronize;
            }
            overridden = false;
        }
    }

    /**
     * 使用本刻已计算好的实体状态快照执行本地对齐，并清理失效的 MelodyProgress 条目。
     */
    public static void tick(Minecraft mc, List<ClientStateCache.EntityState> states) {
        if (mc.level == null || mc.player == null) {
            return;
        }

        // 原版清理位于 MelodyProgressManager#sync 中，autoSynchronize 关闭时不会执行，这里主动补做清理
        ClientStateCache.purgeStaleProgress(mc.level);

        if (!ClientConfig.FORCE_DISABLE_AUTO_SYNC.get()) {
            // 原版 autoSynchronize 接管对齐，本模组不再覆盖本地进度
            return;
        }

        long gameTime = mc.level.getGameTime();
        Entity camera = mc.getCameraEntity();
        int maxAudibleDistance = Config.getInstance().maxAudibleDistance;
        for (ClientStateCache.EntityState entry : states) {
            if (!entry.state().playing()) {
                continue;
            }
            Entity entity = entry.entity();
            if (entity == null || entity.isRemoved() || entity.level() != mc.level) {
                continue;
            }
            // 与原版 soundManager.audible(entity) 保持一致，只改写相机可听距离内的实体进度
            if (camera == null || camera.distanceTo(entity) >= maxAudibleDistance) {
                continue;
            }
            // 同曲目合奏组的有效 startTime 已统一为组内最早开始者的起始刻
            // overwrite 内部会比对 overridden/overwrittenWorldTime 并在未变化时跳过清理，
            // 因此每刻调用是幂等的，不会每刻重启声音；仍须保持每刻写入以跟随基准变化。
            MelodyProgressManager.INSTANCE.getProgress(entity)
                    .overwrite(entry.state().melody(), entry.state().startTime(), gameTime);
        }
    }
}
