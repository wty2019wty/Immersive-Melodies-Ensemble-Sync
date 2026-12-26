package com.immersive.ensemble_sync.network;

import net.minecraft.resources.ResourceLocation;

/**
 * 服务端发送给客户端的单个玩家演奏快照。
 *
 * @param entityId    玩家实体 ID，客户端用来查找实体并计算距离
 * @param name        玩家名称
 * @param instrument  乐器物品 ID
 * @param melody      曲目资源 ID
 * @param melodyName  服务端解析出的曲目显示名（用于翻译回退）
 * @param playing     是否正在演奏
 * @param paused      是否处于暂停状态
 * @param hasStartTime 是否存在有效的起始游戏刻
 * @param startTime   起始游戏刻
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
        long startTime
) {
}
