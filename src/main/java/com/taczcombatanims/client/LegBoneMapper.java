package com.taczcombatanims.client;

import dev.kosmx.playerAnim.core.data.KeyframeAnimation;
import dev.kosmx.playerAnim.core.data.KeyframeAnimation.StateCollection;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Leg support.
 *
 * <p>Player Animator only drives the bones of the vanilla player model it knows about, and the author
 * animation files in the wild name the limb groups after the Bedrock/Blockbench convention
 * ({@code left_leg}, {@code right_leg}). A group with an unknown name is simply ignored, so the legs
 * would stay frozen in the walk cycle while the arms swing.
 *
 * <p>Instead of teaching the renderer about a second naming scheme, the alias is resolved once, when
 * the animation is loaded: a {@code left_leg} / {@code right_leg} "locator group" is published under
 * the canonical {@code leftLeg} / {@code rightLeg} name, so the library itself animates the legs.
 * When neither spelling is present nothing happens at all (that is the "如果没有相应定位组则不处理"
 * case).
 */
final class LegBoneMapper {
    private static final Logger LOGGER = LoggerFactory.getLogger("TaCZ Combat Anims");
    private static final String[][] ALIASES = {
            {"leftLeg", "left_leg", "leftleg", "LeftLeg", "left_Leg"},
            {"rightLeg", "right_leg", "rightleg", "RightLeg", "right_Leg"},
    };

    private LegBoneMapper() {
    }

    static boolean apply(KeyframeAnimation animation) {
        if (animation == null) {
            return false;
        }
        Map<String, StateCollection> parts;
        try {
            parts = animation.getBodyParts();
        } catch (Throwable t) {
            return false;
        }
        if (parts == null || parts.isEmpty()) {
            return false;
        }
        boolean changed = false;
        for (String[] alias : ALIASES) {
            String canonical = alias[0];
            if (parts.containsKey(canonical)) {
                // the author already used the bone the library understands - leave it alone
                continue;
            }
            for (int i = 1; i < alias.length; i++) {
                StateCollection collection = parts.get(alias[i]);
                if (collection == null) {
                    continue;
                }
                try {
                    parts.put(canonical, collection);
                    changed = true;
                    LOGGER.debug("[TaCZ Combat Anims] leg group '{}' mapped to '{}'", alias[i], canonical);
                } catch (UnsupportedOperationException e) {
                    LOGGER.warn("[TaCZ Combat Anims] cannot map leg group '{}' -> '{}': body part map is read only",
                            alias[i], canonical);
                }
                break;
            }
        }
        return changed;
    }
}
