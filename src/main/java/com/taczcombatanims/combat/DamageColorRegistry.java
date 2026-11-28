package com.taczcombatanims.combat;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.io.Reader;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Map.Entry;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.util.profiling.ProfilerFiller;
import org.jetbrains.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * {@code assets/<namespace>/combat/damage_colors.json}：枪 id -> 四色伤害。
 *
 * <pre>
 * { "limbus:valencina": "red", "limbus:dual": "white_black" }
 * </pre>
 *
 * 键里不带命名空间时，用文件所属命名空间补全。没登记的枪按红伤处理（不做任何附加）。
 */
public final class DamageColorRegistry {
    private static final Logger LOGGER = LoggerFactory.getLogger("TaCZ Combat Anims/DamageColor");
    private static final Gson GSON = new GsonBuilder().setLenient().create();
    private static final String DIRECTORY = "combat";
    private static final String SUFFIX = "damage_colors.json";
    private static final Map<ResourceLocation, DamageColor> REGISTRY = new HashMap<>();
    /** 武器专属效果（与颜色解耦）：枪 id -> 效果名集合，例如 erase_buff。 */
    private static final Map<ResourceLocation, java.util.Set<String>> EFFECTS = new HashMap<>();
    /** 苍白伤的比例（百分比数值，8 = 目标最大生命的 8%）。 */
    private static final Map<ResourceLocation, Float> PALE_PERCENT = new HashMap<>();

    private DamageColorRegistry() {
    }

    /** 没登记返回 null（调用方按「无颜色 = 纯红伤」处理）。 */
    @Nullable
    public static DamageColor of(@Nullable ResourceLocation gunId) {
        return gunId == null ? null : REGISTRY.get(gunId);
    }

    /** 该武器声明的专属效果名；未声明返回空集。 */
    public static java.util.Set<String> effectsOf(@Nullable ResourceLocation gunId) {
        if (gunId == null) {
            return java.util.Set.of();
        }
        return EFFECTS.getOrDefault(gunId, java.util.Set.of());
    }

    /** 该武器的苍白比例（单位 %）；未声明时用 defaultPercent。 */
    public static float palePercentOf(@Nullable ResourceLocation gunId, float defaultPercent) {
        if (gunId == null) {
            return defaultPercent;
        }
        return PALE_PERCENT.getOrDefault(gunId, defaultPercent);
    }

    public static int size() {
        return REGISTRY.size();
    }

    /** 表里有没有东西（服务端重载可能看不到枪包，调用方据此判断是否可用）。 */
    public static boolean isLoaded() {
        return !REGISTRY.isEmpty();
    }

    /**
     * 重新扫描枪包里的 combat/damage_colors.json。
     *
     * <p>先建到临时 map，扫完再整体替换：这样半路抛异常、或者这个 ResourceManager 根本看不见枪包
     * （单人游戏的服务端资源重载就是这样）都不会把已经加载好的表清空。早期版本直接 clear()，
     * 结果一次服务端重载就把四色伤害清成 0 条且再也不会自己恢复。
     */
    public static void reload(@Nullable ResourceManager manager, @Nullable ProfilerFiller profiler) {
        if (manager == null) {
            return;
        }
        if (profiler != null) {
            profiler.push("TaCZCombatAnims/damage_colors");
        }
        Map<ResourceLocation, DamageColor> newRegistry = new HashMap<>();
        Map<ResourceLocation, java.util.Set<String>> newEffects = new HashMap<>();
        Map<ResourceLocation, Float> newPalePercent = new HashMap<>();
        try {
            Map<ResourceLocation, Resource> found =
                    manager.listResources(DIRECTORY, loc -> loc.getPath().endsWith(SUFFIX));
            if (found.isEmpty()) {
                LOGGER.warn("[DamageColor] this resource manager sees no gun pack; keeping {} entrie(s) from the last good load",
                        REGISTRY.size());
                return;
            }
            for (Entry<ResourceLocation, Resource> entry : found.entrySet()) {
                ResourceLocation fileId = entry.getKey();
                try (Reader reader = entry.getValue().openAsReader()) {
                    JsonElement json = GSON.fromJson(reader, JsonElement.class);
                    if (json == null || !json.isJsonObject()) {
                        LOGGER.warn("[DamageColor] not a JSON object, skipped: {}", fileId);
                        continue;
                    }
                    JsonObject obj = json.getAsJsonObject();
                    for (Entry<String, JsonElement> e : obj.entrySet()) {
                        String rawKey = e.getKey();
                        JsonElement value = e.getValue();
                        String colorId = null;
                        java.util.List<String> effectNames = null;
                        Float palePercent = null;
                        if (value.isJsonPrimitive()) {
                            colorId = value.getAsString();
                        } else if (value.isJsonObject()) {
                            JsonObject o = value.getAsJsonObject();
                            if (o.has("color") && o.get("color").isJsonPrimitive()) {
                                colorId = o.get("color").getAsString();
                            }
                            if (o.has("pale_percent") && o.get("pale_percent").isJsonPrimitive()) {
                                palePercent = o.get("pale_percent").getAsFloat();
                            }
                            if (o.has("effects") && o.get("effects").isJsonArray()) {
                                effectNames = new java.util.ArrayList<>();
                                for (JsonElement el : o.getAsJsonArray("effects")) {
                                    if (el.isJsonPrimitive()) {
                                        effectNames.add(el.getAsString().toLowerCase(Locale.ROOT));
                                    }
                                }
                            }
                        } else {
                            continue;
                        }
                        DamageColor color = DamageColor.byId(colorId);
                        if (color == null) {
                            LOGGER.warn("[DamageColor] unknown color '{}' for {}, skipped", colorId, rawKey);
                            continue;
                        }
                        ResourceLocation gunId = rawKey.contains(":")
                                ? ResourceLocation.tryParse(rawKey)
                                : new ResourceLocation(fileId.getNamespace(),
                                        rawKey.toLowerCase(Locale.ROOT));
                        if (gunId == null) {
                            LOGGER.warn("[DamageColor] bad gun id '{}' in {}, skipped", rawKey, fileId);
                            continue;
                        }
                        newRegistry.put(gunId, color);
                        if (palePercent != null) {
                            newPalePercent.put(gunId, palePercent);
                            LOGGER.info("[DamageColor] {} pale_percent={}%", gunId, palePercent);
                        }
                        if (effectNames != null && !effectNames.isEmpty()) {
                            newEffects.put(gunId, java.util.Set.copyOf(effectNames));
                            LOGGER.info("[DamageColor] {} effects={}", gunId, effectNames);
                        }
                    }
                } catch (Exception ex) {
                    LOGGER.warn("[DamageColor] failed to read {}", fileId, ex);
                }
            }
            if (newRegistry.isEmpty()) {
                LOGGER.warn("[DamageColor] gun pack files found ({}) but no usable entry; keeping {} entrie(s) from the last good load",
                        found.size(), REGISTRY.size());
                return;
            }
            REGISTRY.clear();
            REGISTRY.putAll(newRegistry);
            EFFECTS.clear();
            EFFECTS.putAll(newEffects);
            PALE_PERCENT.clear();
            PALE_PERCENT.putAll(newPalePercent);
            LOGGER.info("[DamageColor] loaded {} damage color entries from {} file(s)",
                    REGISTRY.size(), found.size());
        } finally {
            if (profiler != null) {
                profiler.pop();
            }
        }
    }

    public static Map<ResourceLocation, DamageColor> view() {
        return Map.copyOf(REGISTRY);
    }
}
