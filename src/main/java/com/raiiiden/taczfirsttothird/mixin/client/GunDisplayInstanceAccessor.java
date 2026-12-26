package com.raiiiden.taczfirsttothird.mixin.client;

import com.tacz.guns.client.resource.GunDisplayInstance;
import com.tacz.guns.client.resource.pojo.display.gun.GunDisplay;
import net.minecraft.resources.ResourceLocation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(
   value = {GunDisplayInstance.class},
   remap = false
)
public interface GunDisplayInstanceAccessor {
   @Accessor("displayId")
   ResourceLocation taczfirsttothird$getDisplayId();

   @Accessor("display")
   GunDisplay taczfirsttothird$getDisplay();
}
