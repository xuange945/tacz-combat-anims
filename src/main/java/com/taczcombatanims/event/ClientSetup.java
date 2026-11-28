package com.taczcombatanims.event;

import com.taczcombatanims.TaCZCombatAnims;
import com.taczcombatanims.client.CombatAnimationPlayer;
import com.taczcombatanims.client.PlayerAnimatorSupport;
import com.taczcombatanims.client.YsmSupport;
import com.taczcombatanims.config.CombatAnimsConfig;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod.EventBusSubscriber;
import net.minecraftforge.fml.common.Mod.EventBusSubscriber.Bus;
import net.minecraftforge.fml.event.lifecycle.FMLClientSetupEvent;

/**
 * Registers the optional client back ends. Neither Player Animator nor Yes Steve Model is required:
 * when one of them is missing only that back end goes away, everything else keeps working.
 */
@EventBusSubscriber(modid = TaCZCombatAnims.MOD_ID, value = Dist.CLIENT, bus = Bus.MOD)
public final class ClientSetup {
    private ClientSetup() {
    }

    @SubscribeEvent
    public static void onClientSetup(FMLClientSetupEvent event) {
        if (!PlayerAnimatorSupport.AVAILABLE) {
            TaCZCombatAnims.LOGGER.info(
                    "[TaCZ Combat Anims] Player Animator not installed - author animations on the vanilla player model are disabled, everything else works");
        }
        if (!YsmSupport.AVAILABLE) {
            TaCZCombatAnims.LOGGER.info(
                    "[TaCZ Combat Anims] Yes Steve Model not installed - YSM animation bridging is disabled");
        }
        event.enqueueWork(CombatAnimationPlayer::registerLayer);
        logSuppressionSwitches();
    }

    /**
     * 1.6.2：把「我们是否会停掉别人的第三人称动画」这件事在启动时打一行日志，配置文件里写了什么
     * 一眼就能对上，省得下次又靠猜（1.6.0 默认打开压制 → 一堆人反馈第三人称动画失效）。
     */
    private static void logSuppressionSwitches() {
        try {
            CombatAnimsConfig.Common cfg = CombatAnimsConfig.COMMON;
            boolean master = cfg.suppression.get();
            TaCZCombatAnims.LOGGER.info(
                    "[TaCZ Combat Anims] animation suppression: enabled={} player_animator_stack={} tacz_third_person={} ysm_suppress_all={} (all default false; melee guns always own the pose)",
                    master, master && cfg.playerAnimatorStack.get(),
                    master && cfg.taczThirdPerson.get(), cfg.suppressAll.get());
        } catch (Throwable t) {
            TaCZCombatAnims.LOGGER.warn("[TaCZ Combat Anims] could not read the suppression switches ({})", t.toString());
        }
    }
}
