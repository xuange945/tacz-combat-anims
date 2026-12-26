package com.taczcombatanims.event;

import com.taczcombatanims.TaCZCombatAnims;
import com.taczcombatanims.combat.BulletEffectRegistry;
import com.taczcombatanims.combat.DamageColorRegistry;
import net.minecraft.client.Minecraft;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod.EventBusSubscriber;
import net.minecraftforge.fml.common.Mod.EventBusSubscriber.Bus;

/**
 * The gun pack assets are not always visible during the very first client resource reload, so the
 * tables are scanned again a couple of seconds after joining a world.
 */
@EventBusSubscriber(modid = TaCZCombatAnims.MOD_ID, value = Dist.CLIENT, bus = Bus.FORGE)
public final class DeferredReloadHandler {
    private static final int DELAY_TICKS = 40;
    private static final int SELF_HEAL_INTERVAL = 200;
    private static int pendingTicks = -1;
    private static int idleTicks = 0;

    private DeferredReloadHandler() {
    }

    @SubscribeEvent
    public static void onLoggingIn(ClientPlayerNetworkEvent.LoggingIn event) {
        pendingTicks = DELAY_TICKS;
    }

    @SubscribeEvent
    public static void onLoggingOut(ClientPlayerNetworkEvent.LoggingOut event) {
        pendingTicks = -1;
        idleTicks = 0;
    }

    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        if (pendingTicks < 0) {
            if (++idleTicks >= SELF_HEAL_INTERVAL) {
                idleTicks = 0;
                if (!DamageColorRegistry.isLoaded() || !BulletEffectRegistry.isLoaded()) {
                    TaCZCombatAnims.LOGGER.warn(
                            "[TaCZ Combat Anims] registries are empty (color={} effect={}), rescanning from the client resource manager",
                            DamageColorRegistry.size(), BulletEffectRegistry.size());
                    pendingTicks = 20;
                }
            }
            return;
        }
        if (--pendingTicks > 0) {
            return;
        }
        pendingTicks = -1;
        try {
            ResourceManager manager = Minecraft.getInstance().getResourceManager();
            DamageColorRegistry.reload(manager, null);
            BulletEffectRegistry.reload(manager, null);
        } catch (Throwable t) {
            TaCZCombatAnims.LOGGER.error("[TaCZ Combat Anims] post-join rescan failed", t);
        }
    }
}
