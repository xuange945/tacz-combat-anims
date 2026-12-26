package com.raiiiden.taczfirsttothird.mixin.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.raiiiden.taczfirsttothird.client.render.GunReplay;
import com.raiiiden.taczfirsttothird.client.render.PlayerBodyRender;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.At.Shift;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(
   value = {LivingEntityRenderer.class},
   priority = 1100
)
public abstract class LivingEntityRendererMixin {
   private static final String RENDER = "m_7392_(Lnet/minecraft/world/entity/LivingEntity;FFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V";

   @Inject(
      method = {"m_7392_(Lnet/minecraft/world/entity/LivingEntity;FFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V"},
      at = {@At(
         value = "INVOKE",
         target = "Lnet/minecraft/client/model/EntityModel;m_6973_(Lnet/minecraft/world/entity/Entity;FFFFF)V",
         shift = Shift.AFTER
      )},
      require = 0,
      remap = false
   )
   private void taczfirsttothird$afterSetup(
      LivingEntity entity, float yaw, float partialTick, PoseStack pose, MultiBufferSource buffers, int light, CallbackInfo ci
   ) {
      this.taczfirsttothird$layArms(entity, pose, partialTick);
   }

   @Inject(
      method = {"m_7392_(Lnet/minecraft/world/entity/LivingEntity;FFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V"},
      at = {@At(
         value = "INVOKE",
         target = "Lnet/minecraft/client/model/EntityModel;m_7695_(Lcom/mojang/blaze3d/vertex/PoseStack;Lcom/mojang/blaze3d/vertex/VertexConsumer;IIFFFF)V"
      )},
      require = 0,
      remap = false
   )
   private void taczfirsttothird$beforeBody(
      LivingEntity entity, float yaw, float partialTick, PoseStack pose, MultiBufferSource buffers, int light, CallbackInfo ci
   ) {
      this.taczfirsttothird$layArms(entity, pose, partialTick);
   }

   private void taczfirsttothird$layArms(LivingEntity entity, PoseStack pose, float partialTick) {
      if (entity instanceof Player player && PlayerBodyRender.drawing(player) && ((LivingEntityRenderer)(Object)this).getModel() instanceof PlayerModel<?> model) {
         GunReplay.layArms(player, model, pose, partialTick);
      }
   }
}
