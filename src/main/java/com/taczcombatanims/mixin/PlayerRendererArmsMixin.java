package com.taczcombatanims.mixin;

import com.taczcombatanims.client.ThirdPersonArms;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** 记录当前正在渲染的玩家，供第三人称手臂定位组渲染判定（不依赖枪渲染时的全局栈）。 */
@Mixin(value = PlayerRenderer.class, remap = false)
public abstract class PlayerRendererArmsMixin {
    @Inject(method = "m_7392_(Lnet/minecraft/client/player/AbstractClientPlayer;FFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V",
            at = @At("HEAD"), remap = false, require = 0)
    private void ca$beginPlayer(AbstractClientPlayer player, float yaw, float partialTick, PoseStack poseStack,
                                MultiBufferSource buffer, int light, CallbackInfo ci) {
        ThirdPersonArms.beginPlayer(player);
        ThirdPersonArms.setPartialTick(partialTick);
    }

    @Inject(method = "m_7392_(Lnet/minecraft/client/player/AbstractClientPlayer;FFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V",
            at = @At("RETURN"), remap = false, require = 0)
    private void ca$endPlayer(AbstractClientPlayer player, float yaw, float partialTick, PoseStack poseStack,
                              MultiBufferSource buffer, int light, CallbackInfo ci) {
        ThirdPersonArms.beginPlayer(null);
    }
}
