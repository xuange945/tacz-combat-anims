package com.raiiiden.taczfirsttothird.mixin.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.raiiiden.taczfirsttothird.client.render.GunReplay;
import com.tacz.guns.client.renderer.other.HumanoidOffhandRender;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.layers.ItemInHandLayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(
   value = {ItemInHandLayer.class},
   priority = 900
)
public abstract class ItemInHandLayerMixin {
   @Inject(
      method = {"m_6494_(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;ILnet/minecraft/world/entity/LivingEntity;FFFFFF)V"},
      at = {@At("HEAD")},
      cancellable = true,
      remap = false
   )
   private void taczfirsttothird$drawReplay(
      PoseStack pose,
      MultiBufferSource buffers,
      int light,
      LivingEntity entity,
      float limbSwing,
      float limbSwingAmount,
      float partialTick,
      float ageInTicks,
      float headYaw,
      float headPitch,
      CallbackInfo ci
   ) {
      if (entity instanceof Player player && GunReplay.submit(player, pose, buffers, light, partialTick)) {
         HumanoidOffhandRender.renderGun(player, pose, buffers, light);
         ci.cancel();
      }
   }
}
