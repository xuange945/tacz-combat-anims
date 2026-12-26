package com.raiiiden.taczfirsttothird.client.render;

import java.util.ArrayDeque;
import net.minecraft.world.entity.player.Player;

public final class PlayerBodyRender {
   private static final ArrayDeque<Player> DRAWING = new ArrayDeque<>();

   private PlayerBodyRender() {
   }

   public static void begin(Player player) {
      DRAWING.push(player);
   }

   public static void end(Player player) {
      while (!DRAWING.isEmpty() && DRAWING.pop() != player) {
      }
   }

   public static boolean drawing(Player player) {
      return !DRAWING.isEmpty() && DRAWING.peek() == player;
   }

   public static void reset() {
      DRAWING.clear();
   }
}
