package com.raiiiden.taczfirsttothird.client.anim;

import com.raiiiden.taczfirsttothird.client.pose.HeldItem;
import com.tacz.guns.api.client.animation.statemachine.AnimationStateMachine;
import net.minecraft.client.Minecraft;
import net.minecraft.world.item.ItemStack;

public final class DrawGate {
   private static final long WINDOW_NS = 3000000000L;
   private static Object earlyMachine;
   private static long earlyAt;

   private DrawGate() {
   }

   public static void startedEarly(ItemStack stack) {
      Object machine = machine(stack);
      if (machine != null && thirdPerson()) {
         earlyMachine = machine;
         earlyAt = System.nanoTime();
      }
   }

   public static boolean skipHandlerDraw(ItemStack stack) {
      boolean var10000;
      label20: {
         Object machine = machine(stack);
         if (machine != null
            && machine == earlyMachine
            && System.nanoTime() - earlyAt < 3000000000L
            && thirdPerson()
            && machine instanceof AnimationStateMachine<?> state
            && state.isInitialized()) {
            var10000 = true;
            break label20;
         }

         var10000 = false;
      }

      boolean skip = var10000;
      earlyMachine = null;
      return skip;
   }

   private static boolean thirdPerson() {
      Minecraft client = Minecraft.getInstance();
      return client.player != null && !client.options.getCameraType().isFirstPerson();
   }

   private static Object machine(ItemStack stack) {
      return HeldItem.machine(stack);
   }
}
