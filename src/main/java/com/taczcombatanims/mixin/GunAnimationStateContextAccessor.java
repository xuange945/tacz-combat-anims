package com.taczcombatanims.mixin;

import com.tacz.guns.api.item.IGun;
import com.tacz.guns.client.animation.statemachine.GunAnimationStateContext;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(value = GunAnimationStateContext.class, remap = false)
public interface GunAnimationStateContextAccessor {
    @Accessor(value = "currentGunItem", remap = false)
    ItemStack ca$getCurrentGunItem();

    @Accessor(value = "iGun", remap = false)
    IGun ca$getIGun();
}
