package com.taczcombatanims.event;

import com.taczcombatanims.TaCZCombatAnims;
import com.taczcombatanims.client.CombatAnimationPlayer;
import com.taczcombatanims.client.YsmAnimationBridge;
import com.taczcombatanims.data.CombatAnimRegistry;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod.EventBusSubscriber;
import net.minecraftforge.fml.common.Mod.EventBusSubscriber.Bus;

/**
 * Keeps the animation layer tidy: releases it when the player stops holding a melee gun and expires
 * the YSM animation overrides.
 */
@EventBusSubscriber(modid = TaCZCombatAnims.MOD_ID, value = Dist.CLIENT, bus = Bus.FORGE)
public final class MeleeAnimStateHandler {
    private static final int FADE_OUT_TICKS = 2;
    private static boolean wasHoldingMelee = false;

    private MeleeAnimStateHandler() {
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        AbstractClientPlayer player = Minecraft.getInstance().player;
        if (player == null) {
            wasHoldingMelee = false;
            return;
        }
        YsmAnimationBridge.tick();
        boolean holdingMelee = CombatAnimRegistry.isMeleeWeaponItem(player.getMainHandItem());
        if (holdingMelee) {
            wasHoldingMelee = true;
            if (!CombatAnimationPlayer.isPlaying(player)) {
                try {
                    CombatAnimationPlayer.stop(player, FADE_OUT_TICKS);
                } catch (Throwable t) {
                    TaCZCombatAnims.LOGGER.debug("[TaCZ Combat Anims] failed to reset the animation layer", t);
                }
            }
        } else {
            try {
                CombatAnimationPlayer.stop(player, FADE_OUT_TICKS);
            } catch (Throwable t) {
                TaCZCombatAnims.LOGGER.debug("[TaCZ Combat Anims] failed to stop the animation layer", t);
            }
            if (wasHoldingMelee) {
                wasHoldingMelee = false;
                TaCZCombatAnims.LOGGER.debug("[TaCZ Combat Anims] main hand is no longer a melee gun, animation layer released");
            }
        }
    }

    @SubscribeEvent
    public static void onLoggingOut(ClientPlayerNetworkEvent.LoggingOut event) {
        wasHoldingMelee = false;
        YsmAnimationBridge.clearAll();
        try {
            AbstractClientPlayer player = Minecraft.getInstance().player;
            if (player != null) {
                CombatAnimationPlayer.stop(player, 0);
            }
        } catch (Throwable ignored) {
            // leaving the world, nothing useful to report
        }
    }
}
