package com.raiiiden.taczfirsttothird.mixin.client;

import com.raiiiden.taczfirsttothird.client.render.GunReplay;
import com.tacz.guns.client.animation.statemachine.GunAnimationStateContext;
import com.tacz.guns.client.resource.GunDisplayInstance;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(
   value = {GunAnimationStateContext.class},
   remap = false
)
public abstract class GunAnimationStateContextMixin {
   @Shadow
   private GunDisplayInstance display;

   @Inject(
      method = {"popShellFrom"},
      at = {@At("TAIL")}
   )
   private void taczfirsttothird$copyShell(int index, CallbackInfo ci) {
      GunReplay.popShell(this.display, index);
   }
}
