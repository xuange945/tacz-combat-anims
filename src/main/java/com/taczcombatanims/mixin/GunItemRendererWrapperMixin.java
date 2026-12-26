package com.taczcombatanims.mixin;

import com.tacz.guns.client.renderer.item.GunItemRendererWrapper;
import com.taczcombatanims.client.WeaponTransformApplier;
import com.taczcombatanims.client.ThirdPersonArms;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 第三人称手持枪渲染时登记当前枪，供 {@code ArmRender} 判断是否画玩家手臂。
 *
 * <p>1.8.0 之前这里注的是旧版 TaCZ 的 {@code applyScaleTransform}——1023 版已改为
 * {@code GunItemTransforms.apply}，注入点不存在（require = 0 静默失效），所以手臂功能完全没触发。
 * 现在注到 {@code GunItemRendererWrapper#m_108829_(renderByItem)} 的 HEAD / RETURN。
 */
@Mixin(value = GunItemRendererWrapper.class, remap = false)
public class GunItemRendererWrapperMixin {
    @Inject(method = "m_108829_", at = @At("HEAD"), remap = false, require = 0)
    private static void ca$beginThirdPerson(ItemStack stack, ItemDisplayContext context, PoseStack poseStack,
                                            MultiBufferSource buffer, int light, int overlay, CallbackInfo ci) {
        if (context == ItemDisplayContext.THIRD_PERSON_RIGHT_HAND
                || context == ItemDisplayContext.THIRD_PERSON_LEFT_HAND) {
            ThirdPersonArms.begin(stack);
        }
    }

    @Inject(method = "m_108829_", at = @At("RETURN"), remap = false, require = 0)
    private static void ca$endThirdPerson(ItemStack stack, ItemDisplayContext context, PoseStack poseStack,
                                          MultiBufferSource buffer, int light, int overlay, CallbackInfo ci) {
        ThirdPersonArms.clear();
    }
}
