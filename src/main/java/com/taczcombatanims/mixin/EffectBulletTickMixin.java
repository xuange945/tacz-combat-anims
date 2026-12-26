package com.taczcombatanims.mixin;

import com.tacz.guns.entity.EntityKineticBullet;
import com.taczcombatanims.combat.BulletEffectRegistry;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Effect bullets are frozen in place: skip TaCZ's tick (which would overwrite yRot/xRot from the
 * zero velocity and move/expire the bullet from gun data) and only count down their configured life.
 */
@Mixin(value = EntityKineticBullet.class, remap = false)
public abstract class EffectBulletTickMixin {
    @Inject(method = "m_8119_", at = @At("HEAD"), cancellable = true, require = 1, remap = false)
    private void ca$freezeEffectBullet(CallbackInfo ci) {
        EntityKineticBullet bullet = (EntityKineticBullet)(Object)this;
        BulletEffectRegistry.Effect effect = BulletEffectRegistry.of(bullet.getAmmoId());
        if (effect == null) {
            return;
        }
        ci.cancel();
        Entity entity = bullet;
        entity.tickCount++;
        if (entity.tickCount >= effect.lifeTicks()) {
            entity.discard();
        }
    }
}
