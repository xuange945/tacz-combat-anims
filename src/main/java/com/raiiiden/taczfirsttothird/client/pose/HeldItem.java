package com.raiiiden.taczfirsttothird.client.pose;

import com.raiiiden.taczfirsttothird.compat.LrTacticalCompat;
import com.tacz.guns.api.TimelessAPI;
import com.tacz.guns.api.client.animation.statemachine.LuaAnimationStateMachine;
import com.tacz.guns.api.item.IGun;
import com.tacz.guns.client.model.BedrockAnimatedModel;
import com.tacz.guns.client.renderer.item.AnimateGeoItemRenderer;
import com.tacz.guns.client.resource.GunDisplayInstance;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.client.extensions.common.IClientItemExtensions;

public final class HeldItem {
   private HeldItem() {
   }

   public static String id(ItemStack stack) {
      if (stack != null && !stack.isEmpty()) {
         IGun gun = IGun.getIGunOrNull(stack);
         return gun != null ? gun.getGunId(stack).toString() : LrTacticalCompat.id(stack);
      } else {
         return null;
      }
   }

   public static boolean isGun(ItemStack stack) {
      return stack != null && IGun.getIGunOrNull(stack) != null;
   }

   public static AnimateGeoItemRenderer<?, ?> renderer(ItemStack stack) {
      if (stack != null && !stack.isEmpty() && !isGun(stack) && LrTacticalCompat.id(stack) != null) {
         return IClientItemExtensions.of(stack).getCustomRenderer() instanceof AnimateGeoItemRenderer<?, ?> renderer ? renderer : null;
      } else {
         return null;
      }
   }

   public static BedrockAnimatedModel model(ItemStack stack) {
      if (isGun(stack)) {
         return TimelessAPI.getGunDisplay(stack).<BedrockAnimatedModel>map(GunDisplayInstance::getGunModel).orElse(null);
      } else {
         AnimateGeoItemRenderer<?, ?> renderer = renderer(stack);
         return renderer == null ? null : renderer.getModel(stack);
      }
   }

   public static LuaAnimationStateMachine<?> machine(ItemStack stack) {
      if (isGun(stack)) {
         return TimelessAPI.getGunDisplay(stack).<LuaAnimationStateMachine<?>>map(GunDisplayInstance::getAnimationStateMachine).orElse(null);
      } else {
         AnimateGeoItemRenderer<?, ?> renderer = renderer(stack);
         return renderer == null ? null : renderer.getStateMachine(stack);
      }
   }
}
