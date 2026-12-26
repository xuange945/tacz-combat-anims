package com.taczcombatanims.event;

import com.taczcombatanims.TaCZCombatAnims;
import com.taczcombatanims.client.CombatAnimationPlayer;
import com.taczcombatanims.data.CombatAnimRegistry;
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
 * configs are scanned again a couple of seconds after joining a world.
 */
@EventBusSubscriber(modid = TaCZCombatAnims.MOD_ID, value = Dist.CLIENT, bus = Bus.FORGE)
public final class DeferredReloadHandler {
    private static final int DELAY_TICKS = 40;
    /** 每隔这么久检查一次表是不是空的，空了就就地补扫（客户端资源管理器每次都看得见枪包）。 */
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
                if (!CombatAnimRegistry.isLoaded() || !com.taczcombatanims.combat.DamageColorRegistry.isLoaded()
                        || !com.taczcombatanims.combat.BulletEffectRegistry.isLoaded()) {
                    TaCZCombatAnims.LOGGER.warn(
                            "[TaCZ Combat Anims] registries are empty (combat={} color={}), rescanning from the client resource manager",
                            CombatAnimRegistry.size(), com.taczcombatanims.combat.DamageColorRegistry.size());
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
            int before = CombatAnimRegistry.size();
            CombatAnimRegistry.reload(manager, null);
            com.taczcombatanims.combat.DamageColorRegistry.reload(manager, null);
            com.taczcombatanims.combat.BulletEffectRegistry.reload(manager, null);
            CombatAnimationPlayer.reload(manager);
            int after = CombatAnimRegistry.size();
            if (after != before) {
                TaCZCombatAnims.LOGGER.info(
                        "[TaCZ Combat Anims] post-join rescan changed the config count {} -> {}", before, after);
            }
        } catch (Throwable t) {
            TaCZCombatAnims.LOGGER.error("[TaCZ Combat Anims] post-join rescan failed", t);
        }
    }
}
