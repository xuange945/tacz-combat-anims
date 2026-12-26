package com.taczcombatanims.mixin;

import com.tacz.guns.client.animation.third.InnerThirdPersonManager;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Disables TaCZ's built-in third-person body/arm/head pose so it does not stack on top of the
 * tacz_first_to_third gun replay and arm IK.
 */
@Mixin(value = InnerThirdPersonManager.class, remap = false)
public abstract class TaczThirdPersonPoseMixin {
    @Inject(method = "setRotationAnglesHead", at = @At("HEAD"), cancellable = true, remap = false, require = 1)
    private static void ca$disableTaczThirdPersonPose(LivingEntity entityIn, ModelPart rightArm, ModelPart leftArm,
                                                      ModelPart body, ModelPart head, float limbSwingAmount,
                                                      CallbackInfo ci) {
        ci.cancel();
    }
}
