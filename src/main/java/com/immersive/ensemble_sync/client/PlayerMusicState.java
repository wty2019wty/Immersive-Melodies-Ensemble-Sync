package com.immersive.ensemble_sync.client;

import net.minecraft.resources.ResourceLocation;

/**
 * 单个附近演奏实体（玩家或生物）的演奏快照，由客户端读取其手持乐器组件构造。
 * 对于正在演奏的实体，startTime 会被修正为同曲目合奏组的对齐起始刻。
 *
 * @param entityId     实体 ID
 * @param name         实体名称（玩家名或生物名），非空
 * @param instrument   乐器物品 ID，非空
 * @param melody       曲目资源 ID，非空
 * @param melodyName   曲目显示名（翻译回退用），可空（空时回退曲目 ID 末段）
 * @param playing      是否正在演奏
 * @param paused       是否未处于播放状态（原版 isPaused 语义，包含“仅选曲未播放”）
 * @param hasStartTime 是否存在 START_TIME（用于区分“曾播放后暂停”与“仅选曲”）
 * @param startTime    有效起始游戏刻（演奏中时为合奏组对齐后的起始刻）
 * @param inEnsemble   是否正在与其他实体合奏（派生于 ensembleSize >= 2，不独立存储）
 * @param ensembleSize 同曲目合奏实体数（包含自己）
 */
public record PlayerMusicState(
        int entityId,
        String name,
        ResourceLocation instrument,
        ResourceLocation melody,
        String melodyName,
        boolean playing,
        boolean paused,
        boolean hasStartTime,
        long startTime,
        boolean inEnsemble,
        int ensembleSize
) {
    public PlayerMusicState {
        if (name == null || name.isBlank()) {
            throw new IllegalArgumentException("PlayerMusicState.name must not be blank");
        }
        if (instrument == null || melody == null) {
            throw new IllegalArgumentException("PlayerMusicState instrument/melody must not be null");
        }
        // inEnsemble 派生自 ensembleSize，不接受调用方单独传不一致的值
        inEnsemble = ensembleSize >= 2;
    }
}
