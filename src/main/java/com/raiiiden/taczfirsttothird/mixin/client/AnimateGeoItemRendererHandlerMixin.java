package com.raiiiden.taczfirsttothird.mixin.client;

import com.raiiiden.taczfirsttothird.client.anim.DrawGate;
import com.tacz.guns.client.renderer.item.AnimateGeoItemRenderer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(
   targets = {"com.tacz.guns.client.renderer.item.AnimateGeoItemRenderer$1"},
   remap = false
)
public abstract class AnimateGeoItemRendererHandlerMixin {
   @Redirect(
      method = {"triggerDraw()V"},
      at = @At(
         value = "INVOKE",
         target = "Lcom/tacz/guns/client/renderer/item/AnimateGeoItemRenderer;tryInit(Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/entity/player/Player;F)V"
      ),
      require = 0
   )
   private void taczfirsttothird$drawOnce(AnimateGeoItemRenderer renderer, ItemStack stack, Player player, float partialTick) {
      if (!DrawGate.skipHandlerDraw(stack)) {
         renderer.tryInit(stack, player, partialTick);
      }
   }
}
