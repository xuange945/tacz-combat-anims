package com.taczcombatanims.mixin;

import com.tacz.guns.api.client.animation.statemachine.AnimationStateContext;
import com.tacz.guns.client.animation.statemachine.GunAnimationStateContext;
import com.taczcombatanims.client.CombatAnimationPlayer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Intercepts every gun pack animation the held gun's state machine runs and mirrors it onto the
 * player (Player Animator and / or YSM). This is the {@code runAnimation("melee1")} entry point gun
 * pack authors actually use.
 */
@Mixin(value = AnimationStateContext.class, remap = false)
public class AnimationStateContextMixin {
    @Inject(method = "runAnimation(Ljava/lang/String;IZIF)V", at = @At("HEAD"), remap = false, require = 0)
    private void ca$onRunAnimation(String name, int track, boolean blending, int playType, float transitionTime,
                                   CallbackInfo ci) {
        if (name == null || name.isEmpty() || !((Object) this instanceof GunAnimationStateContext context)) {
            return;
        }
        try {
            ResourceLocation gunId = resolveGunId(context);
            if (gunId == null) {
                return;
            }
            LocalPlayer player = Minecraft.getInstance().player;
            if (player == null) {
                return;
            }
            CombatAnimationPlayer.playGunAnimation(player, gunId, name);
        } catch (Throwable ignored) {
            // never let animation bookkeeping break the gun's state machine
        }
    }

    @Nullable
    private static ResourceLocation resolveGunId(GunAnimationStateContext context) {
        try {
            GunAnimationStateContextAccessor accessor = (GunAnimationStateContextAccessor) context;
            return accessor.ca$getIGun() == null ? null : accessor.ca$getIGun().getGunId(accessor.ca$getCurrentGunItem());
        } catch (Throwable t) {
            return null;
        }
    }
}
