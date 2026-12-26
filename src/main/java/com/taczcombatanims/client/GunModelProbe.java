package com.taczcombatanims.client;

import com.tacz.guns.api.TimelessAPI;
import com.tacz.guns.client.model.BedrockGunModel;
import com.tacz.guns.client.resource.GunDisplayInstance;
import net.minecraft.world.item.ItemStack;

/**
 * 判断一把枪的枪模型里有没有 {@code lefthand_pos} / {@code righthand_pos} 手部定位组。
 * 没有定位组的模型（或者模型还没加载好）不能走「隐藏玩家模型手臂 + 定位组画手臂」这条路，
 * 否则会出现手臂消失又没有替代品的情况。
 */
public final class GunModelProbe {
    private GunModelProbe() {
    }

    public static boolean hasArmLocators(ItemStack stack) {
        try {
            if (stack == null || stack.isEmpty()) {
                return false;
            }
            GunDisplayInstance display = TimelessAPI.getGunDisplay(stack).orElse(null);
            if (display == null) {
                return false;
            }
            BedrockGunModel model = display.getGunModel();
            if (model == null) {
                return false;
            }
            return model.getNode("righthand_pos") != null && model.getNode("lefthand_pos") != null;
        } catch (Throwable t) {
            return false;
        }
    }
}
