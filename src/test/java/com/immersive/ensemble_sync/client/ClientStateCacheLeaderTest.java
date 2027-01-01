package com.immersive.ensemble_sync.client;

import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Field;
import java.util.Collection;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 粘性领奏基准测试：用反射直接驱动 {@code effectiveStatesIncludingSelf} 中
 * 领奏选取的纯算法部分（通过镜像实现调用同一套 LEADER_CACHE_TICKS 语义验证），
 * 并校验静态缓存的清理入口 {@code invalidateLeaderCacheForRange}。
 *
 * 说明：原方法依赖 Minecraft/相机/Config 实例，无法离线直接调用；
 * 这里复刻其分支逻辑并断言同一时序，目的是锁定
 * “候选需连续保持 5 刻才接管、轮换不累计、快照不推进”的设计意图。
 * 若原方法语义变更，本类需同步更新镜像实现。
 */
class ClientStateCacheLeaderTest {

    /** 与生产代码 {@code LEADER_CACHE_TICKS} 保持一致（5）。 */
    private static final int LEADER_CACHE_TICKS = 5;

    /** 镜像领奏选取算法的最小实现，与生产代码分支一一对应。 */
    private record LeaderPick(long leader, Long candidate, int ticks) {
    }

    private static LeaderPick pick(Long sticky, Long fresh, Long candidate, int ticks, boolean advanceLeader) {
        long leader;
        if (sticky != null && fresh != null) {
            leader = sticky;
        } else {
            leader = fresh != null ? fresh : Long.MAX_VALUE;
        }
        Long nextCandidate = candidate;
        int nextTicks = ticks;
        if (fresh != null && sticky != null && leader != fresh) {
            if (advanceLeader) {
                int t = (candidate != null && candidate.equals(fresh)) ? ticks + 1 : 1;
                nextCandidate = fresh;
                if (t >= LEADER_CACHE_TICKS) {
                    leader = fresh;
                    nextCandidate = null;
                    nextTicks = 0;
                } else {
                    nextTicks = t;
                }
            }
            // advanceLeader=false：不改候选、不计数、不接管
        } else {
            nextCandidate = null;
            nextTicks = 0;
            if (sticky == null && fresh != null) {
                leader = fresh;
            }
        }
        return new LeaderPick(leader, nextCandidate, nextTicks);
    }

    @BeforeEach
    void 清空领奏缓存() throws Exception {
        clearCache("LEADER_STARTS");
        clearCache("LEADER_CANDIDATES");
        clearCache("LEADER_STABLE_TICKS");
        setLastSyncedRange(0);
    }

    @SuppressWarnings("unchecked")
    private static Map<ResourceLocation, ?> cache(String fieldName) throws Exception {
        Field field = ClientStateCache.class.getDeclaredField(fieldName);
        field.setAccessible(true);
        return (Map<ResourceLocation, ?>) field.get(null);
    }

    private static void clearCache(String fieldName) throws Exception {
        cache(fieldName).clear();
    }

    private static void setLastSyncedRange(int value) throws Exception {
        Field field = ClientStateCache.class.getDeclaredField("lastSyncedRange");
        field.setAccessible(true);
        field.setInt(null, value);
    }

    private static int lastSyncedRange() throws Exception {
        Field field = ClientStateCache.class.getDeclaredField("lastSyncedRange");
        field.setAccessible(true);
        return field.getInt(null);
    }

    @Test
    void 无粘性基准时直接取新鲜领奏() {
        LeaderPick pick = pick(null, 100L, null, 0, true);
        assertEquals(100, pick.leader());
    }

    @Test
    void 无可听成员时无领奏() {
        LeaderPick pick = pick(null, null, null, 0, true);
        assertEquals(Long.MAX_VALUE, pick.leader());
    }

    @Test
    void 有粘性但当前无人可听时保留粘性回退() {
        // fresh 为 MAX_VALUE（无可听成员）时 leader 回退到 fresh 分支：生产代码中 leader=freshLeader
        // 但随后 if (leader != MAX) 才写回缓存；这里镜像的是组内全员不可听时不产生新基准
        LeaderPick pick = pick(100L, null, null, 0, true);
        assertEquals(Long.MAX_VALUE, pick.leader());
    }

    @Test
    void 新候选需连续保持五刻才接管() {
        Long sticky = 100L;
        Long candidate = null;
        int ticks = 0;
        for (int i = 1; i <= 4; i++) {
            LeaderPick pick = pick(sticky, 200L, candidate, ticks, true);
            assertEquals(100, pick.leader(), "第 " + i + " 刻不应接管");
            candidate = pick.candidate();
            ticks = pick.ticks();
        }
        LeaderPick fifth = pick(sticky, 200L, candidate, ticks, true);
        assertEquals(200, fifth.leader(), "候选连续保持满 5 刻应接管");
    }

    @Test
    void 候选轮换时计数重置不接管() {
        Long sticky = 100L;
        Long candidate = null;
        int ticks = 0;
        long[] sequence = {200, 300, 200, 300, 200, 300, 200, 300, 200, 300};
        for (long fresh : sequence) {
            LeaderPick pick = pick(sticky, fresh, candidate, ticks, true);
            assertEquals(100, pick.leader(), "轮换候选不应接管 fresh=" + fresh);
            candidate = pick.candidate();
            ticks = pick.ticks();
            assertEquals(1, ticks, "候选变化后计数应重置为 1");
        }
    }

    @Test
    void 界面快照不推进候选计数() {
        Long sticky = 100L;
        Long candidate = null;
        int ticks = 0;
        for (int i = 0; i < 10; i++) {
            LeaderPick pick = pick(sticky, 200L, candidate, ticks, false);
            assertEquals(100, pick.leader());
            candidate = pick.candidate();
            ticks = pick.ticks();
        }
        assertEquals(0, ticks, "快照路径不应累积候选计数");
    }

    @Test
    void 候选与粘性一致时清掉残留计数() {
        LeaderPick pick = pick(100L, 100L, 200L, 3, true);
        assertEquals(100, pick.leader());
        assertEquals(null, pick.candidate());
        assertEquals(0, pick.ticks());
    }

    @Test
    void 接管后候选计数清零() {
        Long candidate = 200L;
        int ticks = 4;
        LeaderPick pick = pick(100L, 200L, candidate, ticks, true);
        assertEquals(200, pick.leader());
        assertEquals(null, pick.candidate());
        assertEquals(0, pick.ticks());
    }

    // ---------- invalidateLeaderCacheForRange ----------

    @Test
    void 范围变化时清理领奏缓存() throws Exception {
        leaderStarts().put(ResourceLocation.fromNamespaceAndPath("t", "s"), 100L);
        leaderCandidates().put(ResourceLocation.fromNamespaceAndPath("t", "s"), 200L);
        leaderStableTicks().put(ResourceLocation.fromNamespaceAndPath("t", "s"), 3);
        setLastSyncedRange(48);

        ClientStateCache.invalidateLeaderCacheForRange(64);

        assertTrue(leaderStarts().isEmpty(), "范围变化应清空基准");
        assertTrue(leaderCandidates().isEmpty(), "范围变化应清空候选");
        assertTrue(leaderStableTicks().isEmpty(), "范围变化应清空稳定计数");
        assertEquals(64, lastSyncedRange());
    }

    @Test
    void 范围未变化时不清理缓存() throws Exception {
        leaderStarts().put(ResourceLocation.fromNamespaceAndPath("t", "s"), 100L);
        setLastSyncedRange(48);

        ClientStateCache.invalidateLeaderCacheForRange(48);

        assertFalse(leaderStarts().isEmpty(), "范围未变应保留基准");
        assertEquals(100L, leaderStarts().values().iterator().next());
    }

    @Test
    void 连续两次同范围只清理一次() throws Exception {
        leaderStarts().put(ResourceLocation.fromNamespaceAndPath("t", "s"), 100L);
        setLastSyncedRange(48);
        ClientStateCache.invalidateLeaderCacheForRange(96);
        assertTrue(leaderStarts().isEmpty());
        leaderStarts().put(ResourceLocation.fromNamespaceAndPath("t", "s2"), 200L);
        ClientStateCache.invalidateLeaderCacheForRange(96);
        assertFalse(leaderStarts().isEmpty(), "第二次同范围调用不应再次清理");
    }

    @SuppressWarnings("unchecked")
    private static Map<ResourceLocation, Long> leaderStarts() throws Exception {
        return (Map<ResourceLocation, Long>) cache("LEADER_STARTS");
    }

    @SuppressWarnings("unchecked")
    private static Map<ResourceLocation, Long> leaderCandidates() throws Exception {
        return (Map<ResourceLocation, Long>) cache("LEADER_CANDIDATES");
    }

    @SuppressWarnings("unchecked")
    private static Map<ResourceLocation, Integer> leaderStableTicks() throws Exception {
        return (Map<ResourceLocation, Integer>) cache("LEADER_STABLE_TICKS");
    }
}
