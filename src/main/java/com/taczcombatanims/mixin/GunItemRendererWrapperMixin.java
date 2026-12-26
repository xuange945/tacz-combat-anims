package com.taczcombatanims.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import com.tacz.guns.client.renderer.item.GunItemRendererWrapper;
import com.tacz.guns.client.resource.GunDisplayInstance;
import com.taczcombatanims.client.ThirdPersonArms;
import com.taczcombatanims.client.WeaponTransformApplier;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 第三人称渲染枪时，按作者动画的 {@code rightItem} / {@code leftItem} 骨骼变换移动枪的位置。
 *
 * <p>旧版本注的是 {@code GunItemRendererWrapper.applyScaleTransform}，1023 版 TaCZ 已改成
 * {@code GunItemTransforms.apply}，注入点不存在（require = 0，静默失效），枪跟随手的功能因此
 * 一直是坏的。现在改注 {@code GunItemTransforms.apply} 调用之后。
 */
@Mixin(value = GunItemRendererWrapper.class, remap = false)
public class GunItemRendererWrapperMixin {
    @Inject(
            method = "lambda$renderByItem$6",
            at = @At(
                    value = "INVOKE",
                    target = "Lcom/tacz/guns/client/renderer/item/GunItemTransforms;apply(Lnet/minecraft/world/item/ItemDisplayContext;Lcom/tacz/guns/client/resource/pojo/TransformScale;Lcom/tacz/guns/client/model/BedrockGunModel;Lcom/mojang/blaze3d/vertex/PoseStack;)V",
                    shift = At.Shift.AFTER),
            remap = false,
            require = 0)
    private static void ca$applyWeaponBoneTransform(ItemDisplayContext context, PoseStack poseStack,
                                                    MultiBufferSource buffer, int light, int overlay,
                                                    ItemStack stack, GunDisplayInstance display, CallbackInfo ci) {
        if (context != ItemDisplayContext.THIRD_PERSON_RIGHT_HAND
                && context != ItemDisplayContext.THIRD_PERSON_LEFT_HAND) {
            return;
        }
        AbstractClientPlayer player = ThirdPersonArms.currentPlayer();
        if (player == null) {
            return;
        }
        HumanoidArm arm = context == ItemDisplayContext.THIRD_PERSON_LEFT_HAND
                ? HumanoidArm.LEFT : HumanoidArm.RIGHT;
        WeaponTransformApplier.apply(poseStack, player, stack, arm);
    }
}
