package com.taczcombatanims.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import com.tacz.guns.api.TimelessAPI;
import com.tacz.guns.client.model.BedrockGunModel;
import com.tacz.guns.client.resource.GunDisplayInstance;
import com.taczcombatanims.client.ThirdPersonArms;
import com.taczcombatanims.client.ThirdPersonGunRig;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.layers.ItemInHandLayer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 第三人称手持本模组接管的长枪/近战枪时，不按原版把枪挂在手上，而是由
 * {@link ThirdPersonGunRig} 摆到玩家身前（枪自己继续播 TaCZ 的状态机动画）。
 */
@Mixin(value = ItemInHandLayer.class, remap = false)
public abstract class ItemInHandLayerMixin {
    @Inject(method = "m_117184_", at = @At("HEAD"), cancellable = true, remap = false, require = 0)
    private void ca$renderRigGun(LivingEntity entity, ItemStack stack, ItemDisplayContext context, HumanoidArm arm,
                                 PoseStack poseStack, MultiBufferSource buffer, int light, CallbackInfo ci) {
        if (context != ItemDisplayContext.THIRD_PERSON_RIGHT_HAND
                && context != ItemDisplayContext.THIRD_PERSON_LEFT_HAND) {
            return;
        }
        if (!(entity instanceof AbstractClientPlayer player) || !ThirdPersonArms.canReplay(stack)) {
            return;
        }
        try {
            GunDisplayInstance display = TimelessAPI.getGunDisplay(stack).orElse(null);
            if (display == null) {
                return;
            }
            BedrockGunModel gun = display.getGunModel();
            if (gun == null) {
                return;
            }
            float partialTick = ThirdPersonArms.currentPartialTick();
            poseStack.pushPose();
            ThirdPersonGunRig.applyGunTransform(poseStack, player, partialTick);
            gun.render(poseStack, stack, context, RenderType.entitySolid(display.getModelTexture()),
                    light, OverlayTexture.NO_OVERLAY);
            poseStack.popPose();
            ci.cancel();
        } catch (Throwable ignored) {
            // 失败时退回原版手持渲染
        }
    }
}
