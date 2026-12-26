package com.immersive.ensemble_sync.client;

import net.minecraft.resources.ResourceLocation;

/**
 * 单个附近玩家的演奏快照，由客户端读取其手持乐器组件构造。
 * 对于正在演奏的玩家，startTime 会被修正为同曲目合奏组的对齐起始刻。
 *
 * @param entityId     玩家实体 ID
 * @param name         玩家名称
 * @param instrument   乐器物品 ID
 * @param melody       曲目资源 ID
 * @param melodyName   曲目显示名（翻译回退用）
 * @param playing      是否正在演奏
 * @param paused       是否处于暂停状态
 * @param hasStartTime 是否存在起始游戏刻
 * @param startTime    有效起始游戏刻（演奏中时为合奏组对齐后的起始刻）
 * @param inEnsemble   是否正在与其他玩家合奏（同曲目演奏人数 >= 2）
 * @param ensembleSize 同曲目合奏人数（包含自己）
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
}
