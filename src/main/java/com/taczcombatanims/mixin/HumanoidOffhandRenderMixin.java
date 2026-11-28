package com.taczcombatanims.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import com.tacz.guns.api.item.IGun;
import com.tacz.guns.client.renderer.other.HumanoidOffhandRender;
import com.tacz.guns.client.resource.pojo.display.gun.LayerGunShow;
import com.tacz.guns.util.math.MathUtil;
import com.taczcombatanims.client.DisplayShowOverride;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import org.joml.Quaternionf;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Lets {@code /tacz_combat_anims display} override the hotbar gun pose live, so the numbers can be
 * dialled in inside the game and then pasted into the gun pack's {@code display} config.
 */
@Mixin(value = HumanoidOffhandRender.class, remap = false)
public class HumanoidOffhandRenderMixin {
    @Inject(method = "renderGunItem", at = @At("HEAD"), cancellable = true, remap = false, require = 0)
    private static void ca$overrideShow(LivingEntity entity, PoseStack matrixStack, MultiBufferSource buffer,
                                        int packedLight, ItemStack itemStack, LayerGunShow show, CallbackInfo ci) {
        ResourceLocation gunId = gunIdOf(itemStack);
        DisplayShowOverride.Pose pose = DisplayShowOverride.get(gunId);
        if (pose == null) {
            return;
        }
        ci.cancel();
        matrixStack.pushPose();
        matrixStack.translate(-pose.x() / 16.0F, 1.5 - pose.y() / 16.0F, pose.z() / 16.0F);
        matrixStack.scale(-pose.scaleX(), -pose.scaleY(), pose.scaleZ());
        Quaternionf quaternion = new Quaternionf();
        MathUtil.toQuaternion((float) Math.toRadians(pose.pitch()), (float) Math.toRadians(pose.yaw()),
                (float) Math.toRadians(pose.roll()), quaternion);
        matrixStack.mulPose(quaternion);
        Minecraft.getInstance().getItemRenderer().renderStatic(itemStack, ItemDisplayContext.FIXED, packedLight,
                OverlayTexture.NO_OVERLAY, matrixStack, buffer, entity.level(), entity.getId());
        matrixStack.popPose();
    }

    private static ResourceLocation gunIdOf(ItemStack stack) {
        try {
            IGun iGun = IGun.getIGunOrNull(stack);
            return iGun == null ? null : iGun.getGunId(stack);
        } catch (Throwable t) {
            return null;
        }
    }
}
