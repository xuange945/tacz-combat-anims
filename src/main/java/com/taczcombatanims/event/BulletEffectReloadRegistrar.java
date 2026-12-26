package com.taczcombatanims.event;

import com.taczcombatanims.TaCZCombatAnims;
import com.taczcombatanims.combat.BulletEffectRegistry;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimplePreparableReloadListener;
import net.minecraft.util.profiling.ProfilerFiller;
import net.minecraftforge.event.AddReloadListenerEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod.EventBusSubscriber;
import net.minecraftforge.fml.common.Mod.EventBusSubscriber.Bus;
import org.jetbrains.annotations.NotNull;

/**
 * 服务端（含单人集成服）也重载 {@code combat/bullet_effects.json}：
 * fixed 模式的子弹要在服务端被冻结（速度归零、关碰撞），所以服务端必须能看到这张表。
 * 路径放在 {@code data/<namespace>/combat/bullet_effects.json} 时两端都读得到；
 * 放 {@code assets/...} 时客户端读得到、服务端只能等下一次客户端重载（单人服共享进程时通常没问题）。
 */
@EventBusSubscriber(modid = TaCZCombatAnims.MOD_ID, bus = Bus.FORGE)
public final class BulletEffectReloadRegistrar {
    private BulletEffectReloadRegistrar() {
    }

    @SubscribeEvent
    public static void onAddReloadListener(AddReloadListenerEvent event) {
        event.addListener(new SimplePreparableReloadListener<Void>() {
            @Override
            protected @NotNull Void prepare(@NotNull ResourceManager manager, @NotNull ProfilerFiller profiler) {
                return null;
            }

            @Override
            protected void apply(@NotNull Void unused, @NotNull ResourceManager manager, @NotNull ProfilerFiller profiler) {
                BulletEffectRegistry.reload(manager, profiler);
            }

            @Override
            public @NotNull String getName() {
                return "TaCZ Combat Anims Bullet Effects";
            }
        });
    }
}
