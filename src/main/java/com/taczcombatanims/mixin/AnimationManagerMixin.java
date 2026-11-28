package com.taczcombatanims.mixin;

import com.mojang.logging.LogUtils;
import com.tacz.guns.api.event.common.GunMeleeEvent;
import com.tacz.guns.api.event.common.GunReloadEvent;
import com.tacz.guns.api.event.common.GunShootEvent;
import com.tacz.guns.compat.playeranimator.animation.AnimationManager;
import com.taczcombatanims.client.CombatAnimationPlayer;
import com.taczcombatanims.config.CombatAnimsConfig;
import com.taczcombatanims.data.CombatAnimRegistry;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import org.slf4j.Logger;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Suppresses TaCZ's own third person animations for guns we present ourselves, otherwise both
 * animation layers would play at the same time and the pose turns into mush.
 */
@Mixin(value = AnimationManager.class, remap = false)
public class AnimationManagerMixin {
    private static final Logger LOGGER = LogUtils.getLogger();
    private static boolean loggedOnce = false;

    @Inject(method = "onFire", at = @At("HEAD"), cancellable = true, remap = false, require = 0)
    private void ca$skipFire(GunShootEvent event, CallbackInfo ci) {
        if (CombatAnimRegistry.isMeleeWeaponItem(event.getGunItemStack())
                || clipSuppressed(event.getShooter())) {
            ci.cancel();
            logOnce("开火");
        }
    }

    @Inject(method = "onReload", at = @At("HEAD"), cancellable = true, remap = false, require = 0)
    private void ca$skipReload(GunReloadEvent event, CallbackInfo ci) {
        if (event.getLogicalSide().isServer()) {
            return;
        }
        if (CombatAnimRegistry.isMeleeWeaponItem(event.getGunItemStack())) {
            ci.cancel();
            playMapped(event.getEntity(), event.getGunItemStack(), "reload");
            return;
        }
        if (clipSuppressed(event.getEntity())) {
            // 我们正在播招式：TaCZ 的换弹动作让路，但不回头补播包内动画（会把连段打断）
            ci.cancel();
        }
    }

    @Inject(method = "onMelee", at = @At("HEAD"), cancellable = true, remap = false, require = 0)
    private void ca$skipMelee(GunMeleeEvent event, CallbackInfo ci) {
        if (CombatAnimRegistry.isMeleeWeaponItem(event.getGunItemStack())
                || clipSuppressed(event.getShooter())) {
            ci.cancel();
            logOnce("近战");
        }
    }

    /**
     * 1.6.2：只有 {@code suppress.enabled} 与 {@code suppress.tacz_third_person} 都打开时，才在
     * 「我们播招式」期间额外压 TaCZ 自己的第三人称动作。默认关 = 1.5.1 行为（只有近战枪让路）。
     */
    private static boolean clipSuppressed(net.minecraft.world.entity.Entity entity) {
        try {
            CombatAnimsConfig.Common cfg = CombatAnimsConfig.COMMON;
            return cfg.suppression.get() && cfg.taczThirdPerson.get()
                    && CombatAnimationPlayer.isClipActive(entity);
        } catch (Throwable t) {
            return false;
        }
    }

    private static void playMapped(LivingEntity entity, ItemStack stack, String gunpackAnimation) {
        if (!(entity instanceof AbstractClientPlayer player)) {
            return;
        }
        ResourceLocation gunId = CombatAnimRegistry.gunIdOf(stack);
        if (gunId == null) {
            return;
        }
        try {
            CombatAnimationPlayer.playGunAnimation(player, gunId, gunpackAnimation);
        } catch (Throwable t) {
            LOGGER.debug("[TaCZ Combat Anims] failed to play the reload animation", t);
        }
    }

    private static void logOnce(String what) {
        if (!loggedOnce) {
            loggedOnce = true;
            LOGGER.info("[TaCZ Combat Anims] TaCZ third person {} animation suppressed for melee guns", what);
        }
    }
}
