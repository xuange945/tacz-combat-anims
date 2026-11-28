package com.taczcombatanims.client;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.Nullable;

/**
 * In-game override for the "hotbar show" pose of a gun, so the pose can be dialled in with a command
 * and then copy-pasted into the gun pack's {@code display/guns/<weapon>_display.json}.
 */
public final class DisplayShowOverride {
    private static final Map<ResourceLocation, Pose> POSES = new LinkedHashMap<>();
    @Nullable
    private static ResourceLocation active;

    private DisplayShowOverride() {
    }

    @Nullable
    public static Pose get(@Nullable ResourceLocation gunId) {
        return gunId == null ? null : POSES.get(gunId);
    }

    public static void set(ResourceLocation gunId, Pose pose) {
        POSES.put(gunId, pose);
        active = gunId;
    }

    public static void clear(@Nullable ResourceLocation gunId) {
        if (gunId == null) {
            clearAll();
            return;
        }
        POSES.remove(gunId);
        if (gunId.equals(active)) {
            active = null;
        }
    }

    public static void clearAll() {
        POSES.clear();
        active = null;
    }

    public static int size() {
        return POSES.size();
    }

    @Nullable
    public static ResourceLocation getActive() {
        return active;
    }

    public static void setActive(@Nullable ResourceLocation gunId) {
        active = gunId;
    }

    public static Map<ResourceLocation, Pose> view() {
        return Collections.unmodifiableMap(POSES);
    }

    public static String toConfigSnippet(ResourceLocation gunId, int slot) {
        Pose p = POSES.get(gunId);
        if (p == null) {
            return "（该枪没有设置覆盖值）";
        }
        return String.format(
                "  \"hotbar_show\": {\n    \"%d\": {\n      \"pos\": [%d, %d, %d],\n"
                        + "      \"rotate\": [%d, %d, %d],\n      \"scale\": [%s, %s, %s]\n    }\n  }",
                slot,
                Math.round(p.x()), Math.round(p.y()), Math.round(p.z()),
                Math.round(p.pitch()), Math.round(p.yaw()), Math.round(p.roll()),
                trim(p.scaleX()), trim(p.scaleY()), trim(p.scaleZ()));
    }

    private static String trim(float v) {
        if (v == Math.round(v)) {
            return String.valueOf((long) v);
        }
        String s = String.valueOf(Math.round(v * 100.0F) / 100.0);
        return s.endsWith(".0") ? s.substring(0, s.length() - 2) : s;
    }

    public record Pose(float x, float y, float z, float pitch, float yaw, float roll,
                       float scaleX, float scaleY, float scaleZ) {
        public String describe() {
            return String.format("pos=[%s, %s, %s] rotate=[%s, %s, %s] scale=[%s, %s, %s]",
                    fmt(x), fmt(y), fmt(z), fmt(pitch), fmt(yaw), fmt(roll),
                    fmt(scaleX), fmt(scaleY), fmt(scaleZ));
        }

        private static String fmt(float v) {
            return v == Math.round(v) ? String.valueOf((long) v) : String.valueOf(Math.round(v * 100.0F) / 100.0);
        }
    }
}
