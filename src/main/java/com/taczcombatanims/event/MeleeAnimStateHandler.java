package com.taczcombatanims.event;

import com.taczcombatanims.TaCZCombatAnims;
import com.taczcombatanims.client.CombatAnimationPlayer;
import com.taczcombatanims.client.YsmAnimationBridge;
import com.taczcombatanims.data.CombatAnimRegistry;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.resources.ResourceLocation;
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
                // 空闲时播一条「待机」动画：combat 配置里 animations 的 idle / hold / static_idle。
                // 只要这条一直在播，我们的层就始终 active，TaCZ 自己的持枪待机层就会被跳过。
                if (!playIdle(player)) {
                    try {
                        CombatAnimationPlayer.stop(player, FADE_OUT_TICKS);
                    } catch (Throwable t) {
                        TaCZCombatAnims.LOGGER.debug("[TaCZ Combat Anims] failed to reset the animation layer", t);
                    }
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

    /**
     * 手持近战枪且没有动作在播时，播配置里的待机动画。
     *
     * <p>映射优先级：{@code idle} → {@code hold} → {@code static_idle}，都写在
     * {@code combat/<枪id>_combat.json} 的 {@code animations} 里。
     *
     * @return true = 已经开始播待机
     */
    private static boolean playIdle(AbstractClientPlayer player) {
        try {
            var stack = player.getMainHandItem();
            ResourceLocation gunId = CombatAnimRegistry.gunIdOf(stack);
            if (gunId == null) {
                return false;
            }
            var data = CombatAnimRegistry.get(gunId);
            if (data == null || !data.isEnabled()) {
                return false;
            }
            String file = data.getPlayerAnimationFile();
            if (file == null || file.isBlank()) {
                return false;
            }
            var map = data.getAnimations();
            if (map == null) {
                return false;
            }
            String anim = map.get("idle");
            if (anim == null) anim = map.get("hold");
            if (anim == null) anim = map.get("static_idle");
            if (anim == null || anim.isBlank()) {
                return false;
            }
            return CombatAnimationPlayer.playGunAnimation(player, new ResourceLocation(file), anim);
        } catch (Throwable t) {
            return false;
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
