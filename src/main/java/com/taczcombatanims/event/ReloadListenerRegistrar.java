package com.taczcombatanims.event;

import com.taczcombatanims.TaCZCombatAnims;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.AddReloadListenerEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod.EventBusSubscriber;
import net.minecraftforge.fml.common.Mod.EventBusSubscriber.Bus;

@EventBusSubscriber(modid = TaCZCombatAnims.MOD_ID, value = Dist.CLIENT, bus = Bus.FORGE)
public final class ReloadListenerRegistrar {
    private ReloadListenerRegistrar() {
    }

    @SubscribeEvent
    public static void onAddReloadListener(AddReloadListenerEvent event) {
        event.addListener(new CombatDataReloadListener());
        TaCZCombatAnims.LOGGER.debug("[TaCZ Combat Anims] reload listener registered");
    }
}
