package com.taczcombatanims.mixin;

import com.mojang.logging.LogUtils;
import com.tacz.guns.client.animation.third.InnerThirdPersonManager;
import com.taczcombatanims.client.CombatAnimationPlayer;
import com.taczcombatanims.config.CombatAnimsConfig;
import com.taczcombatanims.data.CombatAnimRegistry;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.world.entity.LivingEntity;
import org.slf4j.Logger;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * TaCZ also poses the arms / body / head itself while a gun is held; for melee guns the author
 * animation owns every bone instead (that is what makes legs move as well).
 */
@Mixin(value = InnerThirdPersonManager.class, remap = false)
public class InnerThirdPersonManagerMixin {
    private static final Logger LOGGER = LogUtils.getLogger();
    private static boolean loggedOnce = false;

    @Inject(method = "setRotationAnglesHead", at = @At("HEAD"), cancellable = true, remap = false, require = 0)
    private static void ca$skipForMeleeWeapon(LivingEntity entityIn, ModelPart rightArm, ModelPart leftArm,
                                              ModelPart body, ModelPart head, float limbSwingAmount, CallbackInfo ci) {
        try {
            boolean melee = CombatAnimRegistry.isMeleeWeaponItem(entityIn.getMainHandItem());
            // 1.6.2：只有开了 suppress.enabled + suppress.tacz_third_person 才在「我们播招式」时
            // 额外让路；近战枪永远让路（这是 1.5.1 就有的行为，与开关无关）。
            boolean ours = taczThirdPersonSuppressed() && CombatAnimationPlayer.isClipActive(entityIn);
            if (!ours && !melee) {
                return;
            }
            ci.cancel();
            if (!loggedOnce) {
                loggedOnce = true;
                LOGGER.info("[TaCZ Combat Anims] TaCZ third person pose skipped "
                        + "(melee guns{}), bones belong to the author animation",
                        ours ? " and while our clips play" : "");
            }
        } catch (Throwable t) {
            LOGGER.debug("[TaCZ Combat Anims] failed to check for a melee gun", t);
        }
    }

    private static boolean taczThirdPersonSuppressed() {
        try {
            CombatAnimsConfig.Common cfg = CombatAnimsConfig.COMMON;
            return cfg.suppression.get() && cfg.taczThirdPerson.get();
        } catch (Throwable t) {
            return false;
        }
    }
}
