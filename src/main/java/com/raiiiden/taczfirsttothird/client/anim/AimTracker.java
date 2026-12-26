package com.raiiiden.taczfirsttothird.client.anim;

import com.raiiiden.taczfirsttothird.config.FirstToThirdConfig;
import com.tacz.guns.api.client.gameplay.IClientPlayerGunOperator;
import com.tacz.guns.api.entity.IGunOperator;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.player.Player;

public final class AimTracker {
   private static final Map<UUID, AimTracker.Sample> SAMPLES = new HashMap<>();
   private static long debugAt;

   private AimTracker() {
   }

   public static void clear() {
      SAMPLES.clear();
   }

   public static float progress(Player player) {
      if (player != null && FirstToThirdConfig.aimEnabled()) {
         float want = raw(player);
         want = Float.isFinite(want) ? Math.max(0.0F, Math.min(1.0F, want)) : 0.0F;
         long now = System.nanoTime();
         AimTracker.Sample last = SAMPLES.get(player.getUUID());
         float value = want;
         if (last != null) {
            float seconds = Math.min(0.2F, (float)(now - last.time()) / 1.0E9F);
            value = last.value() + (want - last.value()) * Math.min(1.0F, seconds * FirstToThirdConfig.aimSmoothing());
            if (!Float.isFinite(value)) {
               value = want;
            }
         }

         SAMPLES.put(player.getUUID(), new AimTracker.Sample(value, now));
         if (SAMPLES.size() > 256) {
            SAMPLES.clear();
         }

         if (FirstToThirdConfig.aimDebug() && now - debugAt > 1000000000L) {
            debugAt = now;
            System.out.println("[TaCZ ThirdPerson][aim] target=" + want + " smoothed=" + value);
         }

         return value;
      } else {
         return 0.0F;
      }
   }

   private static float raw(Player player) {
      Minecraft client = Minecraft.getInstance();
      if (player instanceof LocalPlayer local && player == client.player) {
         try {
            return IClientPlayerGunOperator.fromLocalPlayer(local).getClientAimingProgress(client.getFrameTime());
         } catch (Throwable var5) {
         }
      }

      try {
         return IGunOperator.fromLivingEntity(player).getSynAimingProgress();
      } catch (Throwable var4) {
         return 0.0F;
      }
   }

   private static record Sample(float value, long time) {
   }
}
