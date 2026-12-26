package com.raiiiden.taczfirsttothird.mixin.client;

import com.raiiiden.taczfirsttothird.client.pose.HeldItem;
import com.tacz.guns.api.client.animation.statemachine.LuaAnimationStateMachine;
import com.tacz.guns.client.animation.statemachine.ItemAnimationStateContext;
import com.tacz.guns.client.model.BedrockAnimatedModel;
import com.tacz.guns.client.renderer.item.AnimateGeoItemRenderer;
import com.tacz.guns.client.renderer.item.GunItemRendererWrapper;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(
   value = {AnimateGeoItemRenderer.class},
   remap = false
)
public abstract class AnimateGeoItemRendererMixin<M extends BedrockAnimatedModel, CTX extends ItemAnimationStateContext> {
   @Shadow
   public abstract M getModel(ItemStack var1);

   @Shadow
   public abstract LuaAnimationStateMachine<CTX> getStateMachine(ItemStack var1);

   @Shadow
   public abstract void updateContext(CTX var1, ItemStack var2, Player var3, float var4);

   @Inject(
      method = {"visualUpdate"},
      at = {@At("HEAD")},
      cancellable = true
   )
   private void taczfirsttothird$animateOffscreen(ItemStack stack, CallbackInfo ci) {
      Minecraft client = Minecraft.getInstance();
      if (client.player != null && !client.options.getCameraType().isFirstPerson()) {
         if ((Object)this instanceof GunItemRendererWrapper || HeldItem.renderer(stack) == (Object)this) {
            M model = this.getModel(stack);
            LuaAnimationStateMachine<CTX> machine = this.getStateMachine(stack);
            boolean running = machine != null && machine.isInitialized();
            if (model != null && running) {
               float partialTick = client.getFrameTime();
               machine.processContextIfExist(context -> this.updateContext((CTX)context, stack, client.player, partialTick));
               machine.update();
               machine.visualUpdate();
               model.cleanAnimationTransform();
               ci.cancel();
            }
         }
      }
   }
}
