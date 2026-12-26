package com.raiiiden.taczfirsttothird.client.anim;

import com.raiiiden.taczfirsttothird.config.FirstToThirdConfig;
import net.minecraft.world.entity.player.Player;
import org.joml.AxisAngle4f;
import org.joml.Matrix4f;
import org.joml.Vector3f;

public final class ProneCorrection {
   private static long debugAt;

   private ProneCorrection() {
   }

   public static Matrix4f correction(Player player, float partialTick, Matrix4f body) {
      if (player != null && body != null && FirstToThirdConfig.proneFix() && !player.isFallFlying()) {
         float strength = FirstToThirdConfig.proneStrength();
         float swim = player.getSwimAmount(partialTick);
         if (strength != 0.0F && Float.isFinite(swim) && !(swim <= 0.02F)) {
            float lean = Math.min(1.0F, swim);
            float target = player.isInWater() ? -90.0F - player.getXRot() : -90.0F;
            float angle = (float)Math.toRadians((double)(-lean * target)) * strength;
            if (Float.isFinite(angle) && !(Math.abs(angle) < 0.015F)) {
               Vector3f axis = body.transformDirection(new Vector3f(-1.0F, 0.0F, 0.0F));
               float axisSq = axis.lengthSquared();
               if (Float.isFinite(axisSq) && !(axisSq < 1.0E-10F)) {
                  axis.normalize();
                  Vector3f eye = body.getTranslation(new Vector3f());
                  Matrix4f out = new Matrix4f().translate(eye).rotate(new AxisAngle4f(angle, axis)).translate(new Vector3f(eye).negate());
                  float lift = FirstToThirdConfig.proneLift();
                  if (lift != 0.0F) {
                     Vector3f up = out.transformDirection(body.transformDirection(new Vector3f(0.0F, -1.0F, 0.0F))).normalize(lift);
                     if (Float.isFinite(up.x) && Float.isFinite(up.y) && Float.isFinite(up.z)) {
                        out = new Matrix4f().translation(up).mul(out);
                     }
                  }

                  if (FirstToThirdConfig.proneDebug()) {
                     long now = System.nanoTime();
                     if (now - debugAt > 1000000000L) {
                        debugAt = now;
                        System.out
                           .println(
                              "[TaCZ ThirdPerson][prone] lean="
                                 + lean
                                 + " pitch="
                                 + player.getXRot()
                                 + " target="
                                 + target
                                 + " angleDeg="
                                 + Math.toDegrees((double)angle)
                                 + " eye="
                                 + eye
                                 + " axis="
                                 + axis
                                 + " lift="
                                 + lift
                           );
                     }
                  }

                  return out;
               } else {
                  return null;
               }
            } else {
               return null;
            }
         } else {
            return null;
         }
      } else {
         return null;
      }
   }
}
