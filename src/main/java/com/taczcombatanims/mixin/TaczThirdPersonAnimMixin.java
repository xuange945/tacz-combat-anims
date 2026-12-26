package com.taczcombatanims.mixin;

import com.tacz.guns.api.event.common.GunMeleeEvent;
import com.tacz.guns.api.event.common.GunReloadEvent;
import com.tacz.guns.api.event.common.GunShootEvent;
import com.tacz.guns.client.resource.GunDisplayInstance;
import com.tacz.guns.compat.playeranimator.animation.AnimationManager;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.resources.ResourceLocation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Disables TaCZ's Player Animator based third-person gun animations (hold / run / aim / fire /
 * reload / melee). Only the tacz_first_to_third replay should drive the character in 3rd person.
 */
@Mixin(value = AnimationManager.class, remap = false)
public abstract class TaczThirdPersonAnimMixin {
    @Inject(method = "updateAnimation", at = @At("HEAD"), cancellable = true, remap = false, require = 1)
    private static void ca$noUpdate(AbstractClientPlayer player, CallbackInfo ci) {
        ci.cancel();
    }

    @Inject(method = "playLowerAnimation", at = @At("HEAD"), cancellable = true, remap = false, require = 0)
    private static void ca$noLower(AbstractClientPlayer player, GunDisplayInstance display, float limbSwingAmount, CallbackInfo ci) {
        ci.cancel();
    }

    @Inject(method = "playLoopUpperAnimation", at = @At("HEAD"), cancellable = true, remap = false, require = 0)
    private static void ca$noUpper(AbstractClientPlayer player, GunDisplayInstance display, float limbSwingAmount, CallbackInfo ci) {
        ci.cancel();
    }

    @Inject(method = "playRotationAnimation", at = @At("HEAD"), cancellable = true, remap = false, require = 0)
    private static void ca$noRotation(AbstractClientPlayer player, GunDisplayInstance display, CallbackInfo ci) {
        ci.cancel();
    }

    @Inject(method = "playLoopAnimation", at = @At("HEAD"), cancellable = true, remap = false, require = 0)
    private static void ca$noLoop(AbstractClientPlayer player, GunDisplayInstance display, ResourceLocation dataId,
                                  String animationName, CallbackInfo ci) {
        ci.cancel();
    }

    @Inject(method = "playOnceAnimation", at = @At("HEAD"), cancellable = true, remap = false, require = 0)
    private static void ca$noOnce(AbstractClientPlayer player, GunDisplayInstance display, ResourceLocation dataId,
                                  String animationName, CallbackInfo ci) {
        ci.cancel();
    }

    @Inject(method = "onFire", at = @At("HEAD"), cancellable = true, remap = false, require = 1)
    private void ca$noFire(GunShootEvent event, CallbackInfo ci) {
        ci.cancel();
    }

    @Inject(method = "onReload", at = @At("HEAD"), cancellable = true, remap = false, require = 1)
    private void ca$noReload(GunReloadEvent event, CallbackInfo ci) {
        ci.cancel();
    }

    @Inject(method = "onMelee", at = @At("HEAD"), cancellable = true, remap = false, require = 1)
    private void ca$noMelee(GunMeleeEvent event, CallbackInfo ci) {
        ci.cancel();
    }
}
