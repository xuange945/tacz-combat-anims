package com.raiiiden.taczfirsttothird.mixin.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.raiiiden.taczfirsttothird.client.anim.BodyTurn;
import com.raiiiden.taczfirsttothird.client.render.GunReplay;
import com.raiiiden.taczfirsttothird.client.render.PlayerBodyRender;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin({PlayerRenderer.class})
public abstract class PlayerRendererMixin {
   private static final String RENDER = "m_7392_(Lnet/minecraft/client/player/AbstractClientPlayer;FFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V";

   @Inject(
      method = {"m_7392_(Lnet/minecraft/client/player/AbstractClientPlayer;FFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V"},
      at = {@At("HEAD")},
      remap = false
   )
   private void taczfirsttothird$begin(
      AbstractClientPlayer player, float yaw, float partialTick, PoseStack pose, MultiBufferSource buffers, int light, CallbackInfo ci
   ) {
      GunReplay.endRender(player);
      PlayerBodyRender.begin(player);
      BodyTurn.begin(player);
   }

   @Inject(
      method = {"m_7392_(Lnet/minecraft/client/player/AbstractClientPlayer;FFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V"},
      at = {@At("RETURN")},
      remap = false
   )
   private void taczfirsttothird$end(
      AbstractClientPlayer player, float yaw, float partialTick, PoseStack pose, MultiBufferSource buffers, int light, CallbackInfo ci
   ) {
      GunReplay.endRender(player);
      PlayerBodyRender.end(player);
      BodyTurn.end(player);
   }
}
