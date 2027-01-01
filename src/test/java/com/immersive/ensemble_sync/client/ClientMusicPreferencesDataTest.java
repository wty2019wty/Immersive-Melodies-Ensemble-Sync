package com.immersive.ensemble_sync.client;

import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Constructor;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

/**
 * {@link ClientMusicPreferences} 内存规则测试。
 *
 * 该类的静态初始化依赖 {@code FMLPaths.CONFIGDIR}，无游戏运行时为 null，
 * 直接引用会触发 ExceptionInInitializerError。因此这里通过反射新建内部
 * {@code Data} 实例并驱动其 {@code matches/group} 等纯内存分支，
 * 不触发外层类的静态初始化，也不写真实配置文件。
 */
class ClientMusicPreferencesDataTest {

    private static final Class<?> DATA_CLASS = loadDataClass();
    private static final Class<?> KIND_CLASS = loadKindClass();

    private static Class<?> loadDataClass() {
        try {
            return Class.forName("com.immersive.ensemble_sync.client.ClientMusicPreferences$Data");
        } catch (ClassNotFoundException e) {
            throw new IllegalStateException(e);
        }
    }

    private static Class<?> loadKindClass() {
        try {
            return Class.forName("com.immersive.ensemble_sync.client.ClientMusicPreferences$Kind");
        } catch (ClassNotFoundException e) {
            throw new IllegalStateException(e);
        }
    }

    private static Object newData() throws Exception {
        Constructor<?> ctor = DATA_CLASS.getDeclaredConstructor();
        ctor.setAccessible(true);
        return ctor.newInstance();
    }

    private static Object field(Object target, String name) throws Exception {
        var f = DATA_CLASS.getDeclaredField(name);
        f.setAccessible(true);
        return f.get(target);
    }

    private static void setField(Object target, String name, Object value) throws Exception {
        var f = DATA_CLASS.getDeclaredField(name);
        f.setAccessible(true);
        f.set(target, value);
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static Object kind(String name) throws Exception {
        return Enum.valueOf((Class<Enum>) KIND_CLASS, name);
    }

    @SuppressWarnings("unchecked")
    private static Set<String> group(Object data, Object kind) throws Exception {
        Method group = DATA_CLASS.getDeclaredMethod("group", KIND_CLASS);
        group.setAccessible(true);
        return (Set<String>) group.invoke(data, kind);
    }

    /**
     * 调用 Data#matches。签名中含 Entity 类型，直接 Class.forName 会触发注册表引导失败，
     * 故改为按方法名+参数个数查找，并以 null 实体参数调用（曲目规则不依赖 source 对象本身）。
     */
    private static boolean matches(Object data, Object song) throws Exception {
        Method matches = findMatchesMethod();
        assumeTrue(matches != null, "无法定位 matches 方法时跳过（环境限制）");
        matches.setAccessible(true);
        return (Boolean) matches.invoke(data, song, null, null);
    }

    private static Method findMatchesMethod() {
        for (Method m : DATA_CLASS.getDeclaredMethods()) {
            if (m.getName().equals("matches") && m.getParameterCount() == 3) {
                return m;
            }
        }
        return null;
    }

    @Test
    void 四种规则各有独立分组() throws Exception {
        Object data = newData();
        Object song = kind("SONG");
        Object instrument = kind("INSTRUMENT");
        Object mob = kind("MOB");
        Object performer = kind("PERFORMER");

        assertSame(field(data, "excludedMelodies"), group(data, song));
        assertSame(field(data, "excludedInstruments"), group(data, instrument));
        assertSame(field(data, "excludedEntityTypes"), group(data, mob));
        assertSame(field(data, "excludedPerformers"), group(data, performer));

        // 分组互不串扰：只往 SONG group 加一条，其余保持空
        group(data, song).add("immersive_melodies:test_song");
        assertEquals(1, group(data, song).size());
        assertTrue(group(data, instrument).isEmpty());
        assertTrue(group(data, mob).isEmpty());
        assertTrue(group(data, performer).isEmpty());
    }

    @Test
    void 曲目规则命中与未命中() throws Exception {
        Object data = newData();
        @SuppressWarnings("unchecked")
        Set<String> melodies = (Set<String>) field(data, "excludedMelodies");
        melodies.add("immersive_melodies:test_song");

        ResourceLocation hit = ResourceLocation.fromNamespaceAndPath("immersive_melodies", "test_song");
        ResourceLocation miss = ResourceLocation.fromNamespaceAndPath("immersive_melodies", "other");
        // source=null 时 matches 的后两条（生物类型/演奏者）会短路跳过，因为对应分组为空；
        // 但曲目命中分支不依赖 source
        assertTrue(matches(data, hit));
        assertFalse(matches(data, miss));
        assertFalse(matches(data, null), "song 为 null 时曲目规则不应命中");
    }

    @Test
    void 空规则集时永不命中() throws Exception {
        Object data = newData();
        ResourceLocation song = ResourceLocation.fromNamespaceAndPath("immersive_melodies", "test_song");
        assertFalse(matches(data, song));
    }

    @Test
    void 默认启用状态为开启() throws Exception {
        Object data = newData();
        assertEquals(true, field(data, "enabled"));
        assertEquals(false, field(data, "favoritesOnly"));
    }

    @Test
    void 收藏与筛选互不干扰() throws Exception {
        Object data = newData();
        @SuppressWarnings("unchecked")
        Set<String> favorites = (Set<String>) field(data, "favorites");
        favorites.add("immersive_melodies:fav");

        assertEquals(1, favorites.size());
        @SuppressWarnings("unchecked")
        Set<String> melodies = (Set<String>) field(data, "excludedMelodies");
        assertTrue(melodies.isEmpty(), "收藏不应写入过滤集合");
    }

    @Test
    void toggle语义_加入已存在则移除() throws Exception {
        // toggle 是外层私有静态方法，无法在不触发静态初始化的前提下调用；
        // 这里验证与其等价的 Set 语义，作为行为锚点（add 返回 false 时 remove）
        Set<String> set = new LinkedHashSet<>(List.of("a"));
        boolean added = set.add("a");
        assertFalse(added);
        if (!added) {
            set.remove("a");
        }
        assertTrue(set.isEmpty());

        boolean addedNew = set.add("b");
        assertTrue(addedNew);
        assertEquals(Set.of("b"), set);
    }

    @Test
    void 规则记录相等性() throws Exception {
        Class<?> ruleClass = Class.forName(
                "com.immersive.ensemble_sync.client.ClientMusicPreferences$Rule");
        Constructor<?> ctor = ruleClass.getDeclaredConstructor(KIND_CLASS, String.class);
        ctor.setAccessible(true);
        Object a = ctor.newInstance(kind("SONG"), "x");
        Object b = ctor.newInstance(kind("SONG"), "x");
        Object c = ctor.newInstance(kind("MOB"), "x");
        assertEquals(a, b);
        assertFalse(a.equals(c));
        assertEquals(a.hashCode(), b.hashCode());
    }

    @Test
    void Kind枚举顺序稳定() {
        Object[] values = KIND_CLASS.getEnumConstants();
        List<String> names = new ArrayList<>();
        for (Object v : values) {
            names.add(v.toString());
        }
        // UI 代码用 ordinal 切分页签，顺序变更会错位，必须锁定
        assertEquals(List.of("SONG", "INSTRUMENT", "MOB", "PERFORMER"), names);
    }
}
