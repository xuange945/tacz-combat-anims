package com.taczcombatanims.client;

import net.minecraftforge.fml.ModList;

/**
 * Answers "is the optional Player Animator library on the classpath?" without touching a single one
 * of its classes, so the rest of the mod can stay loadable when it is missing.
 *
 * <p>Keeping this separate matters: the JVM links a class lazily, but if this check lived next to
 * the real glue code the glue class could be initialised by accident and blow up with a
 * {@link NoClassDefFoundError} on a pack without Player Animator.
 */
public final class PlayerAnimatorSupport {
    public static final String MOD_ID = "playeranimator";
    public static final boolean AVAILABLE = ModList.get() != null && ModList.get().isLoaded(MOD_ID);

    private PlayerAnimatorSupport() {
    }
}
