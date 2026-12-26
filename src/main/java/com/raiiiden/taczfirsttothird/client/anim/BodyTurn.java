package com.raiiiden.taczfirsttothird.client.anim;

import com.raiiiden.taczfirsttothird.client.pose.HeldItem;
import com.raiiiden.taczfirsttothird.config.FirstToThirdConfig;
import java.util.ArrayDeque;
import net.minecraft.world.entity.player.Player;

public final class BodyTurn {
   private static final ArrayDeque<BodyTurn.Saved> SAVED = new ArrayDeque<>();

   private BodyTurn() {
   }

   public static void begin(Player player) {
      if (player != null && FirstToThirdConfig.turnBody() && !player.isPassenger() && !player.isSleeping() && HeldItem.id(player.getMainHandItem()) != null) {
         SAVED.push(new BodyTurn.Saved(player, player.yBodyRot, player.yBodyRotO));
         player.yBodyRot = player.yHeadRot;
         player.yBodyRotO = player.yHeadRotO;
      }
   }

   public static void end(Player player) {
      while (!SAVED.isEmpty() && SAVED.peek().player() == player) {
         BodyTurn.Saved saved = SAVED.pop();
         saved.player().yBodyRot = saved.rot();
         saved.player().yBodyRotO = saved.rotO();
      }
   }

   public static void reset() {
      while (!SAVED.isEmpty()) {
         BodyTurn.Saved saved = SAVED.pop();
         saved.player().yBodyRot = saved.rot();
         saved.player().yBodyRotO = saved.rotO();
      }
   }

   private static record Saved(Player player, float rot, float rotO) {
   }
}
