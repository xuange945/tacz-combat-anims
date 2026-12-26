package com.raiiiden.taczfirsttothird.mixin.client;

import com.tacz.guns.client.model.bedrock.BedrockModel;
import com.tacz.guns.client.model.bedrock.ModelRendererWrapper;
import java.util.HashMap;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(
   value = {BedrockModel.class},
   remap = false
)
public interface BedrockModelAccessor {
   @Accessor("modelMap")
   HashMap<String, ModelRendererWrapper> taczfirsttothird$getModelMap();
}
