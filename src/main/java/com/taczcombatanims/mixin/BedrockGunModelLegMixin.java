package com.taczcombatanims.mixin;

import com.tacz.guns.client.model.BedrockGunModel;
import com.tacz.guns.client.resource.pojo.model.BedrockModelPOJO;
import com.tacz.guns.client.resource.pojo.model.BedrockVersion;
import com.taczcombatanims.TaCZCombatAnims;
import com.taczcombatanims.client.LegRender;
import net.minecraft.world.entity.HumanoidArm;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 给 TaCZ 的枪模型补两个定位组节点：leftleg_pos / rightleg_pos。
 * 登记方式与 TaCZ 自己的手部定位组一致；模型里没有这两个骨头时什么也不做。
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
    }
}
