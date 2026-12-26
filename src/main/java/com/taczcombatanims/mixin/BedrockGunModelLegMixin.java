package com.taczcombatanims.mixin;

import com.tacz.guns.client.model.BedrockGunModel;
import com.tacz.guns.client.resource.pojo.model.BedrockModelPOJO;
import com.tacz.guns.client.resource.pojo.model.BedrockVersion;
import com.taczcombatanims.TaCZCombatAnims;
import com.taczcombatanims.client.ArmRender;
import com.taczcombatanims.client.LegRender;
import com.tacz.guns.client.model.FunctionalBedrockPart;
import com.tacz.guns.client.model.IFunctionalRenderer;
import com.tacz.guns.client.model.bedrock.BedrockPart;
import net.minecraft.world.entity.HumanoidArm;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Teaches TaCZ's gun model two extra locator nodes that it does not know about:
 * {@code leftleg_pos} and {@code rightleg_pos}.
 *
 * <p>TaCZ binds {@code lefthand_pos} / {@code righthand_pos} to its own hand renderers inside
 * {@code BedrockGunModel.<init>}; after that constructor returns the model hierarchy is loaded and
 * every bone is a {@code FunctionalBedrockPart} held in {@code modelMap}, so registering the leg
 * nodes here plugs into the very same machinery. A model that does not carry those bones is left
 * completely untouched (TaCZ then keeps the part out of the render tree, so nothing is drawn).
 */
@Mixin(value = BedrockGunModel.class, remap = false)
public class BedrockGunModelLegMixin {
    private static final String LEFT_LEG_NODE = "leftleg_pos";
    private static final String RIGHT_LEG_NODE = "rightleg_pos";

    @Inject(method = "<init>", at = @At("TAIL"), remap = false, require = 0)
    private void ca$registerLegNodes(BedrockModelPOJO pojo, BedrockVersion version, CallbackInfo ci) {
        BedrockGunModel self = (BedrockGunModel) (Object) this;
        try {
            self.setFunctionalRenderer(LEFT_LEG_NODE, part -> new LegRender(self, HumanoidArm.LEFT));
            self.setFunctionalRenderer(RIGHT_LEG_NODE, part -> new LegRender(self, HumanoidArm.RIGHT));
        } catch (Throwable t) {
            TaCZCombatAnims.LOGGER.warn("[TaCZ Combat Anims] cannot register the leg locator nodes", t);
        }
        try {
            ca$wrapArmNode(self, "lefthand_pos", HumanoidArm.LEFT);
            ca$wrapArmNode(self, "righthand_pos", HumanoidArm.RIGHT);
        } catch (Throwable t) {
            TaCZCombatAnims.LOGGER.warn("[TaCZ Combat Anims] cannot hook the arm locator nodes", t);
        }
    }

    /** 包住 TaCZ 原来的手部渲染器：第一人称原样放行，第三人称改画玩家手臂。 */
    private static void ca$wrapArmNode(BedrockGunModel model, String name, HumanoidArm arm) {
        BedrockPart node = model.getNode(name);
        if (!(node instanceof FunctionalBedrockPart functional)) {
            return;
        }
        var original = functional.functionalRenderer;
        if (original == null) {
            return;
        }
        model.setFunctionalRenderer(name, part -> {
            IFunctionalRenderer inner = null;
            try {
                inner = original.apply(part);
            } catch (Throwable ignored) {
            }
            return new ArmRender(model, arm, inner);
        });
    }
}
