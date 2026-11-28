package com.taczcombatanims.data;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.mojang.logging.LogUtils;
import com.tacz.guns.api.item.IGun;
import java.io.Reader;
import java.util.Collections;
import java.util.HashMap;
import java.util.Map;
import java.util.Map.Entry;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.util.profiling.ProfilerFiller;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;
import org.slf4j.Logger;

/**
 * {@code assets/<namespace>/combat/<gun id>_combat.json} registry, keyed by gun id.
 */
public final class CombatAnimRegistry {
    private static final Logger LOGGER = LogUtils.getLogger();
    private static final Gson GSON = new GsonBuilder().setLenient().create();
    private static final String DIRECTORY = "combat";
    private static final String SUFFIX = "_combat.json";
    private static final Map<ResourceLocation, CombatAnimData> REGISTRY = new HashMap<>();

    private CombatAnimRegistry() {
    }

    @Nullable
    public static CombatAnimData get(ResourceLocation gunId) {
        return gunId == null ? null : REGISTRY.get(gunId);
    }

    public static boolean isEnabled(ResourceLocation gunId) {
        CombatAnimData data = get(gunId);
        return data != null && data.isEnabled();
    }

    /** A gun that hands its whole third person presentation over to the author animation. */
    public static boolean isMeleeWeapon(ResourceLocation gunId) {
        CombatAnimData data = get(gunId);
        return data != null && data.isEnabled() && data.isWeaponKnife();
    }

    public static boolean isMeleeWeaponItem(@Nullable ItemStack stack) {
        ResourceLocation gunId = gunIdOf(stack);
        return gunId != null && isMeleeWeapon(gunId);
    }

    /**
     * True when this stack is a gun pack weapon that ships any enabled combat animation config - no
     * matter whether it is marked {@code weapon_knife}. Used by the exception_api_extension bridge:
     * the mod must stay quiet about YSM's melee mapping for every weapon we animate ourselves.
     */
    public static boolean hasCombatConfig(@Nullable ItemStack stack) {
        ResourceLocation gunId = gunIdOf(stack);
        CombatAnimData data = gunId == null ? null : get(gunId);
        return data != null && data.isEnabled();
    }

    @Nullable
    public static ResourceLocation gunIdOf(@Nullable ItemStack stack) {
        if (stack == null || stack.isEmpty()) {
            return null;
        }
        try {
            IGun iGun = IGun.getIGunOrNull(stack);
            return iGun == null ? null : iGun.getGunId(stack);
        } catch (Throwable t) {
            return null;
        }
    }

    public static int size() {
        return REGISTRY.size();
    }

    /** True when at least one gun config is registered. */
    public static boolean isLoaded() {
        return !REGISTRY.isEmpty();
    }

    public static Map<ResourceLocation, CombatAnimData> view() {
        return Collections.unmodifiableMap(REGISTRY);
    }

    /**
     * Rescans {@code assets/<namespace>/combat/*_combat.json}.
     *
     * <p>Parsed entries go into a temporary map first and only replace the live one when the scan
     * actually saw the gun pack. The integrated server's resource manager does not contain
     * {@code tacz/} packs, so a server side reload used to wipe the registry; that made
     * {@link #isMeleeWeapon} report false on the logical server for the rest of the session.
     */
    public static void reload(ResourceManager manager, @Nullable ProfilerFiller profiler) {
        if (profiler != null) {
            profiler.push("TaCZCombatAnims/combat");
        }
        try {
            Map<ResourceLocation, Resource> found =
                    manager.listResources(DIRECTORY, loc -> loc.getPath().endsWith(SUFFIX));
            if (found.isEmpty()) {
                LOGGER.warn("[TaCZ Combat Anims] this resource manager sees no gun pack; keeping {} combat config(s) from the last good load",
                        REGISTRY.size());
                return;
            }
            LOGGER.info("[TaCZ Combat Anims] scanning {} directory, {} entries", DIRECTORY, found.size());
            Map<ResourceLocation, CombatAnimData> fresh = new HashMap<>();

            int ok = 0;
            int failed = 0;
            for (Entry<ResourceLocation, Resource> entry : found.entrySet()) {
                ResourceLocation fileId = entry.getKey();
                String path = fileId.getPath();
                if (!path.startsWith(DIRECTORY + "/") || !path.endsWith(SUFFIX)) {
                    continue;
                }
                String gunPath = path.substring(DIRECTORY.length() + 1, path.length() - SUFFIX.length());
                ResourceLocation gunId = new ResourceLocation(fileId.getNamespace(), gunPath);
                try (Reader reader = entry.getValue().openAsReader()) {
                    JsonElement json = GSON.fromJson(reader, JsonElement.class);
                    if (json == null || !json.isJsonObject()) {
                        LOGGER.warn("[TaCZ Combat Anims] config is not a JSON object, skipped: {}", fileId);
                        failed++;
                        continue;
                    }
                    CombatAnimData data = GSON.fromJson(json, CombatAnimData.class);
                    if (data == null) {
                        LOGGER.warn("[TaCZ Combat Anims] empty config, skipped: {}", fileId);
                        failed++;
                        continue;
                    }
                    fresh.put(gunId, data);
                    ok++;
                    if (data.isEnabled()) {
                        LOGGER.info(
                                "[TaCZ Combat Anims] loaded {} -> gun {} | melee={} | anim file={} | {} mappings",
                                fileId, gunId, data.isWeaponKnife(), data.getPlayerAnimationFile(),
                                data.getAnimations() == null ? 0 : data.getAnimations().size());
                    } else {
                        LOGGER.info("[TaCZ Combat Anims] loaded {} -> gun {} | disabled (enabled=false)", fileId, gunId);
                    }
                } catch (Exception e) {
                    LOGGER.error("[TaCZ Combat Anims] failed to parse {}", fileId, e);
                    failed++;
                }
            }

            REGISTRY.clear();
            REGISTRY.putAll(fresh);
            LOGGER.info("[TaCZ Combat Anims] combat animation configs loaded: {} ok, {} failed", ok, failed);
        } finally {
            if (profiler != null) {
                profiler.pop();
            }
        }
    }

    public static void clear() {
        REGISTRY.clear();
    }
}
