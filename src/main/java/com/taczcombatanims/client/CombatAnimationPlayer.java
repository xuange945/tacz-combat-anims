package com.taczcombatanims.client;

import com.taczcombatanims.data.CombatAnimData;
import com.taczcombatanims.data.CombatAnimRegistry;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.world.entity.HumanoidArm;
import org.jetbrains.annotations.Nullable;

/**
 * Single entry point for "show this gun pack animation on this player".
 *
 * <p>Two back ends, either of them optional:
 * <ul>
 *   <li>Player Animator — plays the author animation named in {@code animations} on the vanilla
 *       player model. Gone (silently) when the library is not installed.</li>
 *   <li>Yes Steve Model — plays a YSM animation called {@code <weapon>_<animation>} on the player's
 *       YSM model. Gone (silently) when YSM is not installed, and also when the model does not ship
 *       that animation.</li>
 * </ul>
 */
public final class CombatAnimationPlayer {
    private static final int FADE_IN = 8;
    private static final String[] BONE_RIGHT_ITEM = {"rightItem", "right_item", "rightitem"};
    private static final String[] BONE_LEFT_ITEM = {"leftItem", "left_item", "leftitem"};

    private CombatAnimationPlayer() {
    }

    public static void reload(ResourceManager manager) {
        if (PlayerAnimatorSupport.AVAILABLE) {
            try {
                PlayerAnimatorBackend.reload(manager);
            } catch (Throwable t) {
                com.taczcombatanims.TaCZCombatAnims.LOGGER.error(
                        "[TaCZ Combat Anims] failed to load Player Animator assets", t);
            }
        }
        YsmAnimationBridge.onReload();
    }

    public static void registerLayer() {
        if (PlayerAnimatorSupport.AVAILABLE) {
            PlayerAnimatorBackend.registerLayer();
        }
    }

    public static boolean hasPlayerAnimator() {
        return PlayerAnimatorSupport.AVAILABLE;
    }

    public static Set<String> listPlayerAnimations() {
        return PlayerAnimatorSupport.AVAILABLE ? PlayerAnimatorBackend.listAnimations() : Set.of();
    }

    public static boolean hasAnyPlayerAnimation() {
        return PlayerAnimatorSupport.AVAILABLE && PlayerAnimatorBackend.hasAny();
    }

    /**
     * Plays whatever the gun's config maps {@code gunpackAnimation} to, on every available back end.
     *
     * @return true when at least one back end accepted the animation
     */
    public static boolean playGunAnimation(AbstractClientPlayer player, ResourceLocation gunId, String gunpackAnimation) {
        if (player == null || gunId == null || gunpackAnimation == null || gunpackAnimation.isEmpty()) {
            return false;
        }
        CombatAnimData data = CombatAnimRegistry.get(gunId);
        if (data == null || !data.isEnabled()) {
            return false;
        }
        boolean played = false;

        String playerAnim = data.resolvePlayerAnimation(gunpackAnimation);
        String animFile = data.getPlayerAnimationFile();
        if (playerAnim != null && animFile != null && !animFile.isEmpty() && PlayerAnimatorSupport.AVAILABLE) {
            played |= PlayerAnimatorBackend.play(player, playerAnim, FADE_IN);
        }

        String ysmAnim = resolveYsmAnimation(data, gunId, gunpackAnimation);
        if (ysmAnim != null && YsmSupport.AVAILABLE) {
            played |= YsmAnimationBridge.request(player, ysmAnim, data.getYsmAnimationTicks());
        }
        return played;
    }

    /**
     * The YSM animation name for a gun pack animation: an explicit {@code ysm_animations} entry wins,
     * otherwise it is {@code <prefix>_<animation>} where the prefix defaults to the gun id path
     * ({@code limbus:murasame} -> {@code murasame}), so {@code melee1} becomes {@code murasame_melee1}.
     */
    @Nullable
    public static String resolveYsmAnimation(CombatAnimData data, ResourceLocation gunId, String gunpackAnimation) {
        String explicit = data.resolveYsmAnimation(gunpackAnimation);
        if (explicit != null) {
            return explicit;
        }
        String prefix = data.getYsmAnimationPrefix();
        if (prefix == null || prefix.isEmpty()) {
            prefix = gunId.getPath();
        }
        if (prefix.isEmpty() || gunpackAnimation.isEmpty()) {
            return null;
        }
        return prefix + "_" + gunpackAnimation;
    }

    /**
     * Releases the Player Animator layer only. YSM overrides run on their own short timer, so they are
     * never cleared here - otherwise a normal (non melee) gun that also maps YSM animations would lose
     * its override on the very next client tick.
     */
    public static void stop(AbstractClientPlayer player, int fadeOutTicks) {
        if (player == null) {
            return;
        }
        if (PlayerAnimatorSupport.AVAILABLE) {
            PlayerAnimatorBackend.stop(player, fadeOutTicks);
        }
    }

    /** Drops any pending YSM animation for this player. */
    public static void stopYsm(AbstractClientPlayer player) {
        if (player != null && YsmSupport.AVAILABLE) {
            YsmAnimationBridge.clear(player);
        }
    }

    public static boolean isPlaying(AbstractClientPlayer player) {
        if (player == null) {
            return false;
        }
        return PlayerAnimatorSupport.AVAILABLE && PlayerAnimatorBackend.isPlaying(player);
    }

    /**
     * 我们是否有任何一个后端正在给这个实体播附属动画（Player Animator 层 或 YSM）。
     *
     * <p>互斥判定统一走这里：YSM 状态压制、其它模组的 Player Animator 层、TaCZ 自带的
     * 第三人称持枪动画都只在它返回 true 时让路。
     */
    public static boolean isClipActive(@Nullable net.minecraft.world.entity.Entity entity) {
        if (!(entity instanceof AbstractClientPlayer player)) {
            return false;
        }
        if (PlayerAnimatorSupport.AVAILABLE && PlayerAnimatorBackend.isPlaying(player)) {
            return true;
        }
        return YsmSupport.AVAILABLE && YsmAnimationBridge.isClipActive(player);
    }

    /**
     * Reads the author animation's weapon carry bone ({@code rightItem} / {@code leftItem}) so the gun
     * model can follow the hand.
     *
     * @return {@code {rotX, rotY, rotZ, posX, posY, posZ}} or {@code null}
     */
    @Nullable
    public static float[] weaponBoneTransform(AbstractClientPlayer player, HumanoidArm arm) {
        if (!PlayerAnimatorSupport.AVAILABLE) {
            return null;
        }
        String[] candidates = arm == HumanoidArm.LEFT ? BONE_LEFT_ITEM : BONE_RIGHT_ITEM;
        float[] rotation = PlayerAnimatorBackend.boneTransform(player, candidates, true);
        float[] position = PlayerAnimatorBackend.boneTransform(player, candidates, false);
        if (rotation == null && position == null) {
            return null;
        }
        float[] out = new float[6];
        if (rotation != null) {
            System.arraycopy(rotation, 0, out, 0, 3);
        }
        if (position != null) {
            System.arraycopy(position, 0, out, 3, 3);
        }
        return out;
    }

    /** Bone names actually present in the loaded author animations, for {@code /status} diagnostics. */
    public static List<String> describeBackends() {
        List<String> out = new ArrayList<>();
        out.add("PlayerAnimator: " + (PlayerAnimatorSupport.AVAILABLE ? "yes" : "no (soft dependency missing)"));
        out.add("Yes Steve Model: " + (YsmSupport.AVAILABLE ? "yes" : "no"));
        return out;
    }

    /** @return {@code {rotX, rotY, rotZ}} of the author animation's leg locator group, or null */

    static String normalise(String name) {
        return name.toLowerCase(Locale.ENGLISH);
    }
}
