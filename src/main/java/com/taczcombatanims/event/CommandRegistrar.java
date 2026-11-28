package com.taczcombatanims.event;

import com.taczcombatanims.TaCZCombatAnims;
import com.taczcombatanims.command.CombatAnimsCommand;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod.EventBusSubscriber;
import net.minecraftforge.fml.common.Mod.EventBusSubscriber.Bus;

@EventBusSubscriber(modid = TaCZCombatAnims.MOD_ID, bus = Bus.FORGE)
public final class CommandRegistrar {
    private CommandRegistrar() {
    }

    @SubscribeEvent
    public static void onRegisterCommands(RegisterCommandsEvent event) {
        CombatAnimsCommand.register(event.getDispatcher());
        TaCZCombatAnims.LOGGER.debug("[TaCZ Combat Anims] command registered");
    }
}
