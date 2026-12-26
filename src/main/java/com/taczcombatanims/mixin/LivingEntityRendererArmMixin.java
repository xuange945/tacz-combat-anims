package com.taczcombatanims.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import org.joml.Matrix4f;
import com.taczcombatanims.client.ThirdPersonArms;
import com.taczcombatanims.client.ThirdPersonGunRig;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 玩家模型 setupAnim 之后、画身体之前，把真实手臂摆向枪的握把（参考 tacz_first_to_third 的注入点）。
 */
@Mixin(value = LivingEntityRenderer.class, remap = false)
public abstract class LivingEntityRendererArmMixin {
    @Inject(
            method = "m_7392_(Lnet/minecraft/world/entity/LivingEntity;FFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V",
            at = @At(value = "INVOKE",
                    target = "Lnet/minecraft/client/model/EntityModel;m_6973_(Lnet/minecraft/world/entity/Entity;FFFFF)V",
                    shift = At.Shift.AFTER),
            remap = false, require = 0)
    private void ca$solveArmsAfterSetupAnim(LivingEntity entity, float yaw, float partialTick,
                                            PoseStack poseStack, MultiBufferSource buffer, int light, CallbackInfo ci) {
        if (!(entity instanceof AbstractClientPlayer player)) {
            return;
        }
        try {
            Object self = this;
            if (self instanceof LivingEntityRenderer<?, ?> renderer) {
                Object model = renderer.getModel();
                if (model instanceof PlayerModel<?> playerModel && ThirdPersonArms.canReplay(player.getMainHandItem())) {
                    ThirdPersonGunRig.solveArms(playerModel, player, partialTick,
                            new Matrix4f(poseStack.last().pose()));
                }
            }
        } catch (Throwable ignored) {
            // 保留原版手臂姿势
        }
    }
}
