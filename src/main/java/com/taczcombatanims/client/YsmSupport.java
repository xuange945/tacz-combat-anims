package com.taczcombatanims.client;

import net.minecraftforge.fml.ModList;

/** Answers "is Yes Steve Model on the classpath?" without linking any of its classes. */
public final class YsmSupport {
    public static final String MOD_ID = "yes_steve_model";
    public static final boolean AVAILABLE = ModList.get() != null && ModList.get().isLoaded(MOD_ID);

    private YsmSupport() {
    }
}
