package com.taczcombatanims.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import com.tacz.guns.client.renderer.item.GunItemRendererWrapper;
import com.tacz.guns.client.resource.GunDisplayInstance;
import com.taczcombatanims.client.WeaponTransformApplier;
import net.minecraft.client.Minecraft;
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
 * After TaCZ has positioned the gun for the third person hand, bend the pose stack along the author
 * animation's {@code rightItem} / {@code leftItem} bone so the weapon follows the hand.
 */
@Mixin(value = GunItemRendererWrapper.class, remap = false)
public class GunItemRendererWrapperMixin {
    @Inject(
            method = "lambda$renderByItem$6",
            at = @At(
                    value = "INVOKE",
                    target = "Lcom/tacz/guns/client/renderer/item/GunItemRendererWrapper;applyScaleTransform(Lnet/minecraft/world/item/ItemDisplayContext;Lcom/tacz/guns/client/resource/pojo/TransformScale;Lcom/mojang/blaze3d/vertex/PoseStack;)V",
                    shift = At.Shift.AFTER),
            remap = false,
            require = 0)
    private static void ca$applyWeaponBoneTransform(ItemDisplayContext transformType, PoseStack poseStack,
                                                    MultiBufferSource buffer, int packedLight, int packedOverlay,
                                                    ItemStack stack, GunDisplayInstance display, CallbackInfo ci) {
        if (transformType != ItemDisplayContext.THIRD_PERSON_RIGHT_HAND
                && transformType != ItemDisplayContext.THIRD_PERSON_LEFT_HAND) {
            return;
        }
        AbstractClientPlayer player = Minecraft.getInstance().player;
        if (player == null) {
            return;
        }
        HumanoidArm arm = transformType == ItemDisplayContext.THIRD_PERSON_LEFT_HAND
                ? HumanoidArm.LEFT : HumanoidArm.RIGHT;
        WeaponTransformApplier.apply(poseStack, player, stack, arm);
        com.taczcombatanims.client.ThirdPersonArms.begin(stack);
    }
}
