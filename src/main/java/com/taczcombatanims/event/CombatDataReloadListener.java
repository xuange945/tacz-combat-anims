package com.taczcombatanims.event;

import com.taczcombatanims.combat.BulletEffectRegistry;
import com.taczcombatanims.combat.DamageColorRegistry;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimplePreparableReloadListener;
import net.minecraft.util.profiling.ProfilerFiller;
import org.jetbrains.annotations.NotNull;

/** Reloads the gun pack's damage colour table and bullet effect table. */
public class CombatDataReloadListener extends SimplePreparableReloadListener<Void> {
    @Override
    @NotNull
    protected Void prepare(@NotNull ResourceManager manager, @NotNull ProfilerFiller profiler) {
        return null;
    }

    @Override
    protected void apply(@NotNull Void unused, @NotNull ResourceManager manager, @NotNull ProfilerFiller profiler) {
        DamageColorRegistry.reload(manager, profiler);
        BulletEffectRegistry.reload(manager, profiler);
    }

    @Override
    @NotNull
    public String getName() {
        return "TaCZ Combat Anims";
    }
}
