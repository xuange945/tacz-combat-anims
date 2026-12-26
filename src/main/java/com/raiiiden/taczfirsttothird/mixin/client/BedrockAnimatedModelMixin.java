package com.raiiiden.taczfirsttothird.mixin.client;

import com.raiiiden.taczfirsttothird.client.pose.PoseTracker;
import com.tacz.guns.client.model.BedrockAnimatedModel;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(
   value = {BedrockAnimatedModel.class},
   remap = false
)
public abstract class BedrockAnimatedModelMixin {
   @Inject(
      method = {"cleanAnimationTransform"},
      at = {@At("HEAD")}
   )
   private void taczfirsttothird$readPose(CallbackInfo ci) {
      PoseTracker.capture((BedrockAnimatedModel)(Object)this);
   }
}
