package com.taczcombatanims.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.logging.LogUtils;
import com.mojang.math.Axis;
import com.taczcombatanims.data.CombatAnimRegistry;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;
import org.slf4j.Logger;

/**
 * Moves the TaCZ gun model along with the author animation's {@code rightItem} / {@code leftItem}
 * bone, so a swinging sword does not stay glued to a fixed pose.
 *
 * <p>Deliberately stateless about the animation library: when Player Animator is missing (or the
 * animation carries no such bone) nothing is applied and TaCZ renders the gun exactly as usual.
 */
public final class WeaponTransformApplier {
    private static final Logger LOGGER = LogUtils.getLogger();
    private static final float PIXEL = 0.0625F;

    private WeaponTransformApplier() {
    }

    public static boolean apply(PoseStack poseStack, @Nullable AbstractClientPlayer player, @Nullable ItemStack stack, HumanoidArm arm) {
        if (poseStack == null || player == null) {
            return false;
        }
        if (!CombatAnimRegistry.isMeleeWeaponItem(player.getMainHandItem())) {
            return false;
        }
        if (stack != null && !CombatAnimRegistry.isMeleeWeaponItem(stack)) {
            return false;
        }
        float[] transform = CombatAnimationPlayer.weaponBoneTransform(player, arm);
        if (transform == null) {
            return false;
        }
        try {
            poseStack.translate(transform[3] * PIXEL, transform[4] * PIXEL, transform[5] * PIXEL);
            if (transform[2] != 0.0F) {
                poseStack.mulPose(Axis.ZP.rotationDegrees(transform[2]));
            }
            if (transform[1] != 0.0F) {
                poseStack.mulPose(Axis.YP.rotationDegrees(transform[1]));
            }
            if (transform[0] != 0.0F) {
                poseStack.mulPose(Axis.XP.rotationDegrees(transform[0]));
            }
            return true;
        } catch (Throwable t) {
            LOGGER.debug("[TaCZ Combat Anims] failed to apply the weapon bone transform", t);
            return false;
        }
    }
}
