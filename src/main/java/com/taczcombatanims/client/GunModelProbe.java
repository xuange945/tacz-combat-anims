package com.taczcombatanims.client;

import com.tacz.guns.api.TimelessAPI;
import com.tacz.guns.client.model.BedrockGunModel;
import com.tacz.guns.client.resource.GunDisplayInstance;
import com.taczcombatanims.data.CombatAnimRegistry;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

/** 判断一把枪的模型里有没有 {@code lefthand_pos} / {@code righthand_pos} 手部定位组（按枪 id 缓存）。 */
public final class GunModelProbe {
    private static final Map<ResourceLocation, Boolean> CACHE = new ConcurrentHashMap<>();

    private GunModelProbe() {
    }

    public static boolean hasArmLocators(@Nullable ItemStack stack) {
        try {
            if (stack == null || stack.isEmpty()) {
                return false;
            }
            ResourceLocation gunId = CombatAnimRegistry.gunIdOf(stack);
            if (gunId == null) {
                return false;
            }
            Boolean cached = CACHE.get(gunId);
            if (cached != null) {
                return cached;
            }
            boolean result = false;
            GunDisplayInstance display = TimelessAPI.getGunDisplay(stack).orElse(null);
            if (display != null) {
                BedrockGunModel model = display.getGunModel();
                result = model != null
                        && model.getNode("righthand_pos") != null
                        && model.getNode("lefthand_pos") != null;
            }
            // 模型可能还没加载完：只有确认有才缓存 true；false 不缓存，下次再问
            if (result) {
                CACHE.put(gunId, Boolean.TRUE);
            }
            return result;
        } catch (Throwable t) {
            return false;
        }
    }
}
