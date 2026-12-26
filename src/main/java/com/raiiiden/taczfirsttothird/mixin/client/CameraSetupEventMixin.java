package com.raiiiden.taczfirsttothird.mixin.client;

import com.tacz.guns.api.event.common.GunFireEvent;
import com.tacz.guns.client.event.CameraSetupEvent;
import net.minecraft.client.Minecraft;
import net.minecraftforge.client.event.ViewportEvent.ComputeCameraAngles;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(
   value = {CameraSetupEvent.class},
   remap = false
)
public abstract class CameraSetupEventMixin {
   private static boolean taczfirsttothird$thirdPerson() {
      Minecraft client = Minecraft.getInstance();
      return client != null && client.player != null && !client.options.getCameraType().isFirstPerson();
   }

   @Inject(
      method = {"applyLevelCameraAnimation(Lnet/minecraftforge/client/event/ViewportEvent$ComputeCameraAngles;)V"},
      at = {@At("HEAD")},
      cancellable = true,
      remap = false
   )
   private static void taczfirsttothird$skipAnimation(ComputeCameraAngles event, CallbackInfo ci) {
      if (taczfirsttothird$thirdPerson()) {
         ci.cancel();
      }
   }

   @Inject(
      method = {"applyCameraRecoil(Lnet/minecraftforge/client/event/ViewportEvent$ComputeCameraAngles;)V"},
      at = {@At("HEAD")},
      cancellable = true,
      remap = false
   )
   private static void taczfirsttothird$skipRecoil(ComputeCameraAngles event, CallbackInfo ci) {
      if (taczfirsttothird$thirdPerson()) {
         ci.cancel();
      }
   }

   @Inject(
      method = {"initialCameraRecoil(Lcom/tacz/guns/api/event/common/GunFireEvent;)V"},
      at = {@At("HEAD")},
      cancellable = true,
      remap = false
   )
   private static void taczfirsttothird$skipRecoilStart(GunFireEvent event, CallbackInfo ci) {
      if (taczfirsttothird$thirdPerson()) {
         ci.cancel();
      }
   }
}
