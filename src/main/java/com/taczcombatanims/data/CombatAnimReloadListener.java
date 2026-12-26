package com.taczcombatanims.data;

import com.taczcombatanims.client.CombatAnimationPlayer;
import com.taczcombatanims.combat.DamageColorRegistry;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimplePreparableReloadListener;
import net.minecraft.util.profiling.ProfilerFiller;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.loading.FMLEnvironment;
import org.jetbrains.annotations.NotNull;

/**
 * Reloads the combat configs together with the animation assets.
 */
public class CombatAnimReloadListener extends SimplePreparableReloadListener<Void> {
    @Override
    @NotNull
    protected Void prepare(@NotNull ResourceManager manager, @NotNull ProfilerFiller profiler) {
        return null;
    }

    @Override
    protected void apply(@NotNull Void unused, @NotNull ResourceManager manager, @NotNull ProfilerFiller profiler) {
        CombatAnimRegistry.reload(manager, profiler);
        DamageColorRegistry.reload(manager, profiler);
        com.taczcombatanims.combat.BulletEffectRegistry.reload(manager, profiler);
        if (FMLEnvironment.dist == Dist.CLIENT) {
            profiler.push("TaCZCombatAnims/player_anim");
            CombatAnimationPlayer.reload(manager);
            profiler.pop();
        }
    }

    @Override
    @NotNull
    public String getName() {
        return "TaCZ Combat Anims";
    }
}
