package com.taczcombatanims.combat;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.io.Reader;
import java.util.HashMap;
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
 * {@code <assets|data>/<namespace>/combat/bullet_effects.json}：弹药 id -> 子弹特效。
 *
 * <pre>
 * {
 *   "limbus:slash_blue": {
 *     "texture": "limbus:textures/effect/blade_trail_blue.png",
 *     "frames": 1, "columns": 1, "fps": 10,
 *     "width": 2.4, "height": 2.4,
 *     "life_ticks": 14,
 *     "mode": "fixed",          // fixed = 留在原地；follow = 跟着射手（旧 quad 特效用）
 *     "angle": "velocity",      // velocity / yaw / pitch / camera（旧 quad 特效用）
 *     "offset": [0.0, 0.0, 0.0], // 特效子弹出生位置：相对眼睛的 [右, 上, 前]
 *     "pitch": 0.0,              // 特效子弹固定仰俯角：抬头为正，低头为负
 *     "fade": 3
 *   }
 * }
 * </pre>
 *
 * <p>子弹的 ammo id 就是这张表的键；TaCZ 的子弹渲染器会被注入，命中表里的 ammo 就改画这条贴图。
 * 表里没有的子弹完全走 TaCZ 原版渲染。
 */
public final class BulletEffectRegistry {
    private static final Logger LOGGER = LoggerFactory.getLogger("TaCZ Combat Anims/BulletEffect");
    private static final Gson GSON = new GsonBuilder().setLenient().create();
    private static final String DIRECTORY = "combat";
    private static final String SUFFIX = "bullet_effects.json";
    private static final Map<ResourceLocation, Effect> REGISTRY = new HashMap<>();

    private BulletEffectRegistry() {
    }

    public enum Mode { FIXED, FOLLOW }

    public enum Angle { VELOCITY, YAW, PITCH, CAMERA }

    public record Effect(ResourceLocation texture, int frames, int columns, float fps,
                         float width, float height, int lifeTicks,
                         Mode mode, Angle angle, float[] offset, float pitch, int fadeTicks,
                         float[] tint, boolean useAmmoModel) {
    }

    @Nullable
    public static Effect of(@Nullable ResourceLocation ammoId) {
        return ammoId == null ? null : REGISTRY.get(ammoId);
    }

    public static int size() {
        return REGISTRY.size();
    }

    public static boolean isLoaded() {
        return !REGISTRY.isEmpty();
    }

    /** 重新扫描；扫到 0 条时保留上次成功的结果（与四色表同样的理由）。 */
    public static void reload(@Nullable ResourceManager manager, @Nullable ProfilerFiller profiler) {
        if (manager == null) {
            return;
        }
        if (profiler != null) {
            profiler.push("TaCZCombatAnims/bullet_effects");
        }
        Map<ResourceLocation, Effect> fresh = new HashMap<>();
        try {
            Map<ResourceLocation, Resource> found =
                    manager.listResources(DIRECTORY, loc -> loc.getPath().endsWith(SUFFIX));
            if (found.isEmpty()) {
                LOGGER.warn("[BulletEffect] this resource manager sees no bullet_effects.json; keeping {} entries",
                        REGISTRY.size());
                return;
            }
            for (Entry<ResourceLocation, Resource> entry : found.entrySet()) {
                ResourceLocation fileId = entry.getKey();
                try (Reader reader = entry.getValue().openAsReader()) {
                    JsonElement json = GSON.fromJson(reader, JsonElement.class);
                    if (json == null || !json.isJsonObject()) {
                        LOGGER.warn("[BulletEffect] not a JSON object, skipped: {}", fileId);
                        continue;
                    }
                    for (Entry<String, JsonElement> e : json.getAsJsonObject().entrySet()) {
                        if (!e.getValue().isJsonObject()) {
                            LOGGER.warn("[BulletEffect] value for {} is not an object, skipped", e.getKey());
                            continue;
                        }
                        try {
                            Effect effect = parse(e.getKey(), e.getValue().getAsJsonObject(), fileId);
                            if (effect != null) {
                                fresh.put(ammoIdOf(e.getKey(), fileId), effect);
                            }
                        } catch (Exception ex) {
                            LOGGER.warn("[BulletEffect] bad effect '{}' in {}: {}", e.getKey(), fileId, ex.toString());
                        }
                    }
                } catch (Exception ex) {
                    LOGGER.warn("[BulletEffect] failed to read {}", fileId, ex);
                }
            }
            if (!fresh.isEmpty()) {
                REGISTRY.clear();
                REGISTRY.putAll(fresh);
                LOGGER.info("[BulletEffect] loaded {} bullet effect(s)", REGISTRY.size());
            }
        } finally {
            if (profiler != null) {
                profiler.pop();
            }
        }
    }

    private static ResourceLocation ammoIdOf(String rawKey, ResourceLocation fileId) {
        return rawKey.contains(":")
                ? ResourceLocation.tryParse(rawKey)
                : new ResourceLocation(fileId.getNamespace(), rawKey.toLowerCase(java.util.Locale.ROOT));
    }

    @Nullable
    private static Effect parse(String key, JsonObject o, ResourceLocation fileId) {
        String texture = o.has("texture") && o.get("texture").isJsonPrimitive()
                ? o.get("texture").getAsString() : null;
        if (texture == null || texture.isBlank()) {
            LOGGER.warn("[BulletEffect] '{}' has no texture, skipped", key);
            return null;
        }
        ResourceLocation tex = texture.contains(":")
                ? ResourceLocation.tryParse(texture)
                : new ResourceLocation(fileId.getNamespace(), "textures/" + texture);
        if (tex == null) {
            LOGGER.warn("[BulletEffect] '{}' has a bad texture id '{}'", key, texture);
            return null;
        }
        int frames = Math.max(1, getInt(o, "frames", 1));
        int columns = Math.max(1, getInt(o, "columns", 1));
        float fps = Math.max(0f, getFloat(o, "fps", 10f));
        float width = Math.max(0.05f, getFloat(o, "width", getFloat(o, "scale", 1.0f)));
        float height = Math.max(0.05f, getFloat(o, "height", width));
        int lifeTicks = Math.max(1, getInt(o, "life_ticks", 14));
        Mode mode = Mode.FOLLOW;
        if (o.has("mode") && o.get("mode").isJsonPrimitive()) {
            String m = o.get("mode").getAsString().toLowerCase(java.util.Locale.ROOT);
            mode = "fixed".equals(m) ? Mode.FIXED : Mode.FOLLOW;
        }
        Angle angle = Angle.VELOCITY;
        if (o.has("angle") && o.get("angle").isJsonPrimitive()) {
            String a = o.get("angle").getAsString().toLowerCase(java.util.Locale.ROOT);
            angle = switch (a) {
                case "yaw" -> Angle.YAW;
                case "pitch" -> Angle.PITCH;
                case "camera", "billboard" -> Angle.CAMERA;
                default -> Angle.VELOCITY;
            };
        }
        float[] offset = new float[3];
        if (o.has("offset") && o.get("offset").isJsonArray()) {
            var arr = o.getAsJsonArray("offset");
            for (int i = 0; i < 3 && i < arr.size(); i++) {
                if (arr.get(i).isJsonPrimitive()) {
                    offset[i] = arr.get(i).getAsFloat();
                }
            }
        }
        float pitch = getFloat(o, "pitch", getFloat(o, "roll", 0f));
        int fade = Math.max(0, getInt(o, "fade", 3));
        float[] tint = new float[]{1.0f, 1.0f, 1.0f};
        if (o.has("tint") && o.get("tint").isJsonArray()) {
            var ta = o.getAsJsonArray("tint");
            for (int i = 0; i < 3 && i < ta.size(); i++) {
                if (ta.get(i).isJsonPrimitive()) {
                    tint[i] = Math.max(0f, Math.min(1f, ta.get(i).getAsFloat()));
                }
            }
        }
        boolean useAmmoModel = o.has("use_ammo_model") && o.get("use_ammo_model").isJsonPrimitive()
                && o.get("use_ammo_model").getAsBoolean();
        return new Effect(tex, frames, columns, fps, width, height, lifeTicks, mode, angle, offset, pitch, fade, tint,
                useAmmoModel);
    }

    private static int getInt(JsonObject o, String key, int def) {
        return o.has(key) && o.get(key).isJsonPrimitive() ? o.get(key).getAsInt() : def;
    }

    private static float getFloat(JsonObject o, String key, float def) {
        return o.has(key) && o.get(key).isJsonPrimitive() ? o.get(key).getAsFloat() : def;
    }
}
