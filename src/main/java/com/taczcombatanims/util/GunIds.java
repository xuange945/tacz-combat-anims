package com.taczcombatanims.util;

import com.tacz.guns.api.item.IGun;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

/** Small helper: the TaCZ gun id of an item stack, or null when it is not a gun. */
public final class GunIds {
    private GunIds() {
    }

    @Nullable
    public static ResourceLocation gunIdOf(@Nullable ItemStack stack) {
        if (stack == null || stack.isEmpty()) {
            return null;
        }
        try {
            IGun iGun = IGun.getIGunOrNull(stack);
            return iGun == null ? null : iGun.getGunId(stack);
        } catch (Throwable t) {
            return null;
        }
    }
}
