package com.taczcombatanims;

import com.mojang.logging.LogUtils;
import net.minecraftforge.fml.common.Mod;
import org.slf4j.Logger;

/**
 * Data-driven third person combat animations for TaCZ gun packs.
 *
 * <p>A gun pack ships {@code assets/<namespace>/combat/<gun id>_combat.json}; this mod plays the
 * player animation mapped there whenever the gun's own state machine runs an animation, and hands
 * the whole third person presentation of a "melee" gun over to that animation.
 */
@Mod(TaCZCombatAnims.MOD_ID)
public class TaCZCombatAnims {
    public static final String MOD_ID = "tacz_combat_anims";
    public static final Logger LOGGER = LogUtils.getLogger();

    public TaCZCombatAnims() {
        LOGGER.info("[TaCZ Combat Anims] initializing");
        net.minecraftforge.fml.ModLoadingContext.get().registerConfig(
                net.minecraftforge.fml.config.ModConfig.Type.CLIENT,
                com.taczcombatanims.config.CombatAnimsConfig.SPEC,
                "tacz_combat_anims-client.toml");
        com.taczcombatanims.compat.ShengxuanCompat.init();
    }
}