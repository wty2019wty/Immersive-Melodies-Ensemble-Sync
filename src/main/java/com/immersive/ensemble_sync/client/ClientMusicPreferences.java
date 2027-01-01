package com.immersive.ensemble_sync.client;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.mojang.logging.LogUtils;
import immersive_melodies.client.sound.CancelableSoundInstance;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.Item;
import net.neoforged.fml.loading.FMLPaths;

import java.io.IOException;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.LinkedHashSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

/**
 * 所有公开静态方法必须在客户端主线程调用（UI 读写与音频过滤的 muted 读取都在主线程）。
 * save() 同步落盘但目标文件很小；若未来迁到后台线程，必须先把 DATA 换成并发集合并做快照，
 * 不能直接把 save() 丢到别的线程，否则会与 UI 读写竞态。
 */
public final class ClientMusicPreferences {
    public static final CancelableSoundInstance SILENT = () -> {};
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final Path FILE = FMLPaths.CONFIGDIR.get().resolve("immersive_melodies_ensemble_sync_music.json");
    private static final Data DATA = read();

    enum Kind { SONG, INSTRUMENT, MOB, PERFORMER }
    record Rule(Kind kind, String id) {}

    private ClientMusicPreferences() {}

    static boolean favorite(ResourceLocation song) {
        return DATA.favorites.contains(song.toString());
    }

    static void toggleFavorite(ResourceLocation song) {
        toggle(DATA.favorites, song.toString());
        save();
    }

    static boolean favoritesOnly() {
        return DATA.favoritesOnly;
    }

    static void toggleFavoritesOnly() {
        DATA.favoritesOnly = !DATA.favoritesOnly;
        save();
    }

    static boolean enabled() {
        return DATA.enabled;
    }

    static void toggleEnabled() {
        DATA.enabled = !DATA.enabled;
        save();
    }

    static boolean contains(Rule rule) {
        return DATA.group(rule.kind()).contains(rule.id());
    }

    static Map<Rule, String> rules() {
        Map<Rule, String> rules = new LinkedHashMap<>();
        for (Kind kind : Kind.values()) {
            for (String id : DATA.group(kind)) {
                Rule rule = new Rule(kind, id);
                rules.put(rule, kind == Kind.PERFORMER ? DATA.names.getOrDefault(id, id) : id);
            }
        }
        return rules;
    }

    static void toggleRule(Rule rule, String label) {
        toggle(DATA.group(rule.kind()), rule.id());
        if (rule.kind() == Kind.PERFORMER) {
            if (contains(rule)) DATA.names.put(rule.id(), label);
            else DATA.names.remove(rule.id());
        }
        save();
    }

    static void clearFilters() {
        for (Kind kind : Kind.values()) DATA.group(kind).clear();
        DATA.names.clear();
        save();
    }

    private static void toggle(Set<String> set, String id) {
        if (!set.add(id)) set.remove(id);
    }

    public static boolean muted(Entity source, Item instrument, ResourceLocation song) {
        if (source == null || !DATA.enabled) return false;
        return DATA.matches(song, instrument, source);
    }

    private static Data read() {
        if (!Files.isRegularFile(FILE)) return new Data();
        try {
            // 文件异常大时直接回退为空配置并触发备份改名，避免整载入内存
            if (Files.size(FILE) > 1_048_576L) {
                throw new IOException("Music preferences file is too large");
            }
            Data data = GSON.fromJson(Files.readString(FILE), Data.class);
            if (data == null) throw new IOException("Empty music preferences");
            // 逐字段兜底：Gson 对显式 null 会直接赋值，单字段损坏只丢该字段，不整文件回退
            if (data.favorites == null) data.favorites = new LinkedHashSet<>();
            data.favorites.remove(null);
            if (data.excludedMelodies == null) data.excludedMelodies = new LinkedHashSet<>();
            if (data.excludedInstruments == null) data.excludedInstruments = new LinkedHashSet<>();
            if (data.excludedEntityTypes == null) data.excludedEntityTypes = new LinkedHashSet<>();
            if (data.excludedPerformers == null) data.excludedPerformers = new LinkedHashSet<>();
            for (Kind kind : Kind.values()) data.group(kind).remove(null);
            if (data.names == null) data.names = new LinkedHashMap<>();
            return data;
        } catch (IOException | RuntimeException error) {
            // 解析失败时先把坏文件改名备份，避免后续 save() 覆盖后无法恢复
            backupCorruptFile();
            LogUtils.getLogger().warn("Could not load {}; original file backed up to .bak", FILE.getFileName(), error);
            return new Data();
        }
    }

    private static void backupCorruptFile() {
        Path backup = FILE.resolveSibling(FILE.getFileName() + ".bak");
        try {
            Files.move(FILE, backup, StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException backupError) {
            LogUtils.getLogger().warn("Could not back up {}", FILE.getFileName(), backupError);
        }
    }

    private static void save() {
        try {
            Files.createDirectories(FILE.getParent());
            Path temp = Files.createTempFile(FILE.getParent(), "ensemble-sync-", ".tmp");
            try {
                Files.writeString(temp, GSON.toJson(DATA));
                try {
                    Files.move(temp, FILE, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
                } catch (AtomicMoveNotSupportedException ignored) {
                    Files.move(temp, FILE, StandardCopyOption.REPLACE_EXISTING);
                }
            } finally {
                // 临时文件清理失败只影响残留 .tmp，不应让主保存路径误报为保存失败
                try {
                    Files.deleteIfExists(temp);
                } catch (IOException cleanupError) {
                    LogUtils.getLogger().warn("Could not clean up temp file {}", temp.getFileName(), cleanupError);
                }
            }
        } catch (IOException error) {
            LogUtils.getLogger().warn("Could not save {}", FILE.getFileName(), error);
        }
    }

    private static final class Data {
        Set<String> favorites = new LinkedHashSet<>();
        Set<String> excludedMelodies = new LinkedHashSet<>();
        Set<String> excludedInstruments = new LinkedHashSet<>();
        Set<String> excludedEntityTypes = new LinkedHashSet<>();
        Set<String> excludedPerformers = new LinkedHashSet<>();
        Map<String, String> names = new LinkedHashMap<>();
        boolean favoritesOnly;
        boolean enabled = true;

        Set<String> group(Kind kind) {
            return switch (kind) {
                case SONG -> excludedMelodies;
                case INSTRUMENT -> excludedInstruments;
                case MOB -> excludedEntityTypes;
                case PERFORMER -> excludedPerformers;
            };
        }

        boolean matches(ResourceLocation song, Item instrument, Entity source) {
            return (!excludedMelodies.isEmpty() && song != null && excludedMelodies.contains(song.toString()))
                    || (!excludedInstruments.isEmpty() && instrument != null
                            && matches(instrument))
                    || (!excludedEntityTypes.isEmpty() && matches(source))
                    || (!excludedPerformers.isEmpty() && excludedPerformers.contains(source.getStringUUID()));
        }

        private boolean matches(Item instrument) {
            ResourceLocation id = BuiltInRegistries.ITEM.getKey(instrument);
            return id != null && excludedInstruments.contains(id.toString());
        }

        private boolean matches(Entity source) {
            ResourceLocation id = BuiltInRegistries.ENTITY_TYPE.getKey(source.getType());
            return id != null && excludedEntityTypes.contains(id.toString());
        }
    }
}
