package com.raiiiden.taczfirsttothird.mixin.client;

import com.raiiiden.taczfirsttothird.compat.EjectCompat;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Pseudo
@Mixin(
   targets = {"com.raiiiden.taczeject.SpawnMath", "com.raiiiden.taczammodrop.SpawnMath"},
   remap = false
)
public abstract class SpawnMathMixin {
   @Inject(
      method = {"magazinePosition(Lnet/minecraft/world/entity/Entity;F)Lnet/minecraft/world/phys/Vec3;"},
      at = {@At("HEAD")},
      cancellable = true,
      require = 0
   )
   private static void taczfirsttothird$magazine(Entity entity, float partialTick, CallbackInfoReturnable<Vec3> cir) {
      Vec3 at = EjectCompat.magazine(entity);
      if (at != null) {
         cir.setReturnValue(at);
      }
   }

   @Inject(
      method = {"magazineVelocity(Lnet/minecraft/world/entity/Entity;Lnet/minecraft/util/RandomSource;)Lnet/minecraft/world/phys/Vec3;"},
      at = {@At("HEAD")},
      cancellable = true,
      require = 0
   )
   private static void taczfirsttothird$magazineVelocity(Entity entity, RandomSource random, CallbackInfoReturnable<Vec3> cir) {
      Vec3 velocity = EjectCompat.magazineVelocity(entity, random);
      if (velocity != null) {
         cir.setReturnValue(velocity);
      }
   }

   @Inject(
      method = {"casingPosition(Lnet/minecraft/world/entity/Entity;F)Lnet/minecraft/world/phys/Vec3;"},
      at = {@At("HEAD")},
      cancellable = true,
      require = 0
   )
   private static void taczfirsttothird$casing(Entity entity, float partialTick, CallbackInfoReturnable<Vec3> cir) {
      Vec3 at = EjectCompat.casing(entity);
      if (at != null) {
         cir.setReturnValue(at);
      }
   }

   @Inject(
      method = {"casingVelocity(Lnet/minecraft/world/entity/Entity;Lnet/minecraft/util/RandomSource;)Lnet/minecraft/world/phys/Vec3;"},
      at = {@At("HEAD")},
      cancellable = true,
      require = 0
   )
   private static void taczfirsttothird$casingVelocity(Entity entity, RandomSource random, CallbackInfoReturnable<Vec3> cir) {
      Vec3 velocity = EjectCompat.casingVelocity(entity, random);
      if (velocity != null) {
         cir.setReturnValue(velocity);
      }
   }
}
