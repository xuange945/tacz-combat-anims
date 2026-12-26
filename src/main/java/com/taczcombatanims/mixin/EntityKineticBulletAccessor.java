package com.taczcombatanims.mixin;

import com.tacz.guns.entity.EntityKineticBullet;
import net.minecraft.resources.ResourceLocation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/**
 * The bullet's ammo id is what TaCZ's renderer picks the bullet model / tracer from, and it is
 * written into the spawn packet, so it has to be rewritten before the projectile is sent to clients.
 */
@Mixin(value = EntityKineticBullet.class, remap = false)
public interface EntityKineticBulletAccessor {
    @Accessor(value = "ammoId", remap = false)
    void ca$setAmmoId(ResourceLocation ammoId);

    @Accessor(value = "ammoId", remap = false)
    ResourceLocation ca$getAmmoId();

    @Accessor(value = "life", remap = false)
    void ca$setLife(int life);

    @Accessor(value = "damageModifier", remap = false)
    void ca$setDamageModifier(float damageModifier);
}
