package com.taczcombatanims.client;

import com.mojang.logging.LogUtils;
import dev.kosmx.playerAnim.api.TransformType;
import dev.kosmx.playerAnim.api.layered.IAnimation;
import dev.kosmx.playerAnim.api.layered.KeyframeAnimationPlayer;
import dev.kosmx.playerAnim.api.layered.ModifierLayer;
import dev.kosmx.playerAnim.api.layered.modifier.AbstractFadeModifier;
import dev.kosmx.playerAnim.core.data.KeyframeAnimation;
import dev.kosmx.playerAnim.core.data.gson.AnimationSerializing;
import dev.kosmx.playerAnim.core.util.Ease;
import dev.kosmx.playerAnim.core.util.Vec3f;
import dev.kosmx.playerAnim.impl.IAnimatedPlayer;
import dev.kosmx.playerAnim.impl.animation.AnimationApplier;
import dev.kosmx.playerAnim.minecraftApi.PlayerAnimationAccess;
import dev.kosmx.playerAnim.minecraftApi.PlayerAnimationFactory;
import java.io.Reader;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.Map.Entry;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;
import org.jetbrains.annotations.Nullable;
import org.slf4j.Logger;

/**
 * Everything that talks to Player Animator lives here. Only ever touched when
 * {@link PlayerAnimatorSupport#AVAILABLE} is true (see {@link CombatAnimationPlayer}).
 */
final class PlayerAnimatorBackend {
    private static final Logger LOGGER = LogUtils.getLogger();
    static final ResourceLocation LAYER_ID = new ResourceLocation("tacz_combat_anims", "combat_anim");
    private static final int LAYER_PRIORITY = 97;
    private static final String[] DIRECTORIES = {"player_animator", "player_animation"};

    private static final Map<String, KeyframeAnimation> ASSETS = new HashMap<>();
    private static boolean layerRegistered = false;

    private PlayerAnimatorBackend() {
    }

    static void registerLayer() {
        if (layerRegistered) {
            return;
        }
        try {
            PlayerAnimationFactory.ANIMATION_DATA_FACTORY.registerFactory(
                    LAYER_ID, LAYER_PRIORITY, player -> new ModifierLayer<>());
            layerRegistered = true;
            LOGGER.info("[TaCZ Combat Anims] registered player animation layer {} (priority {})",
                    LAYER_ID, LAYER_PRIORITY);
        } catch (Throwable t) {
            LOGGER.error("[TaCZ Combat Anims] failed to register the player animation layer", t);
        }
    }

    static void reload(ResourceManager manager) {
        ASSETS.clear();
        int files = 0;
        int anims = 0;
        for (String dir : DIRECTORIES) {
            Map<ResourceLocation, Resource> found =
                    manager.listResources(dir, loc -> loc.getPath().endsWith(".json"));
            for (Entry<ResourceLocation, Resource> entry : found.entrySet()) {
                ResourceLocation fileId = entry.getKey();
                try (Reader reader = entry.getValue().openAsReader()) {
                    List<KeyframeAnimation> animations = AnimationSerializing.deserializeAnimation(reader);
                    int added = 0;
                    for (KeyframeAnimation animation : animations) {
                        LegBoneMapper.apply(animation);
                        String name = animationName(animation);
                        if (name != null && !name.isEmpty()) {
                            String key = name.toLowerCase(Locale.ENGLISH);
                            if (!ASSETS.containsKey(key)) {
                                ASSETS.put(key, animation);
                                added++;
                            }
                        }
                    }
                    if (added > 0) {
                        files++;
                        anims += added;
                    } else {
                        LOGGER.warn("[TaCZ Combat Anims] no usable animation in {}, ignored", fileId);
                    }
                } catch (Exception e) {
                    LOGGER.error("[TaCZ Combat Anims] failed to parse animation file {}", fileId, e);
                }
            }
        }
        LOGGER.info("[TaCZ Combat Anims] author animations loaded: {} files, {} clips. available: {}",
                files, anims, ASSETS.keySet());
    }

    @Nullable
    private static String animationName(KeyframeAnimation animation) {
        return animation.extraData.get("name") instanceof String name && !name.isEmpty() ? name : null;
    }

    static void clear() {
        ASSETS.clear();
    }

    static boolean hasAny() {
        return !ASSETS.isEmpty();
    }

    static Set<String> listAnimations() {
        return Collections.unmodifiableSet(ASSETS.keySet());
    }

    static boolean play(AbstractClientPlayer player, String animationName, int fadeInTicks) {
        if (player == null || animationName == null || animationName.isEmpty()) {
            return false;
        }
        KeyframeAnimation keyframe = ASSETS.get(animationName.toLowerCase(Locale.ENGLISH));
        if (keyframe == null) {
            LOGGER.warn("[TaCZ Combat Anims] animation clip '{}' not found (available: {})",
                    animationName, listAnimations());
            return false;
        }
        ModifierLayer<IAnimation> layer = getLayer(player);
        if (layer == null) {
            LOGGER.warn("[TaCZ Combat Anims] player {} has no combat animation layer", player.getName().getString());
            return false;
        }
        AbstractFadeModifier fade = AbstractFadeModifier.standardFadeIn(fadeInTicks, Ease.INOUTSINE);
        layer.replaceAnimationWithFade(fade, new KeyframeAnimationPlayer(keyframe));
        // 这一层开始播了：登记到 AnimationGate，合成时其它层让路（见 AnimationStackMixin）
        try {
            AnimationGate.mark(PlayerAnimationAccess.getPlayerAnimLayer(player), layer);
        } catch (Throwable t) {
            LOGGER.debug("[TaCZ Combat Anims] could not gate the animation stack", t);
        }
        LOGGER.debug("[TaCZ Combat Anims] playing '{}' (fade in {} ticks)", animationName, fadeInTicks);
        return true;
    }

    static void stop(AbstractClientPlayer player, int fadeOutTicks) {
        if (player == null) {
            return;
        }
        try {
            AnimationGate.unmark(PlayerAnimationAccess.getPlayerAnimLayer(player));
        } catch (Throwable ignored) {
            // 解不开登记也只会多压制几帧，不值得报错
        }
        ModifierLayer<IAnimation> layer = getLayer(player);
        if (layer != null && layer.isActive()) {
            AbstractFadeModifier fade = AbstractFadeModifier.standardFadeIn(Math.max(0, fadeOutTicks), Ease.INOUTSINE);
            layer.replaceAnimationWithFade(fade, null);
        }
    }

    static boolean isPlaying(AbstractClientPlayer player) {
        if (player == null) {
            return false;
        }
        try {
            ModifierLayer<IAnimation> layer = getLayer(player);
            if (layer == null) {
                return false;
            }
            IAnimation animation = layer.getAnimation();
            return animation != null && animation.isActive();
        } catch (Throwable t) {
            return false;
        }
    }

    @Nullable
    private static ModifierLayer<IAnimation> getLayer(AbstractClientPlayer player) {
        try {
            IAnimation animation = PlayerAnimationAccess.getPlayerAssociatedData(player).get(LAYER_ID);
            return animation instanceof ModifierLayer<?> ? (ModifierLayer<IAnimation>) animation : null;
        } catch (Throwable t) {
            LOGGER.debug("[TaCZ Combat Anims] failed to read the animation layer", t);
            return null;
        }
    }

    /**
     * Reads one bone transform out of the player's currently playing animation.
     *
     * @param candidates bone names to try in order (Player Animator normalises to camelCase, but gun
     *     packs in the wild use all three spellings)
     * @return {@code {x, y, z}} or {@code null} when no candidate carries a non zero transform
     */
    @Nullable
    static float[] boneTransform(AbstractClientPlayer player, String[] candidates, boolean rotation) {
        try {
            if (!(player instanceof IAnimatedPlayer animated)) {
                return null;
            }
            AnimationApplier applier = animated.playerAnimator_getAnimation();
            if (applier == null || !applier.isActive()) {
                return null;
            }
            applier.setTickDelta(Minecraft.getInstance().getFrameTime());
            TransformType type = rotation ? TransformType.ROTATION : TransformType.POSITION;
            for (String bone : candidates) {
                Vec3f value = applier.get3DTransform(bone, type, Vec3f.ZERO);
                if (value != null && isNonZero(value)) {
                    return new float[]{value.getX(), value.getY(), value.getZ()};
                }
            }
            return null;
        } catch (Throwable t) {
            LOGGER.debug("[TaCZ Combat Anims] failed to read a bone transform", t);
            return null;
        }
    }

    static void setTickDelta() {
        // no-op: kept for symmetry, the tick delta is applied per query
    }

    private static boolean isNonZero(Vec3f v) {
        return v.getX() != 0.0F || v.getY() != 0.0F || v.getZ() != 0.0F;
    }
}
