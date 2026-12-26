package com.raiiiden.taczfirsttothird.client.hands;

import com.raiiiden.taczfirsttothird.config.FirstToThirdConfig;
import net.minecraft.util.Mth;
import org.joml.Matrix4f;
import org.joml.Vector3f;

public final class ArmSwing {
   static final float SEGMENT = 0.375F;
   private static final float ARM = 0.75F;
   private static final float MISS_START = 0.06F;
   private static final float MISS_FULL = 0.46F;
   private static final float MAX_REACH = 2.25F;
   private static final float HARD_LIMIT_DEG = 55.0F;

   private ArmSwing() {
   }

   public static Vector3f[] solve(Matrix4f hand, Vector3f grip, Vector3f shoulder, boolean right) {
      Vector3f axis = hand.transformDirection(new Vector3f(0.0F, 1.0F, 0.0F));
      float axisLength = axis.length();
      if (finite(axis) && Float.isFinite(axisLength) && axisLength > 1.0E-6F) {
         axis.div(axisLength);
      } else {
         axis.set(0.0F, 1.0F, 0.0F);
      }

      float strength = FirstToThirdConfig.armSwing(right);
      float limit = FirstToThirdConfig.armSwingAngle(right);
      if (finite(grip) && finite(shoulder) && Float.isFinite(strength) && Float.isFinite(limit) && strength > 0.0F && limit > 0.0F) {
         swing(axis, grip, shoulder, strength, limit);
      }

      return new Vector3f[]{new Vector3f(axis).mul(-0.75F).add(grip), new Vector3f(axis).mul(-0.375F).add(grip), new Vector3f(grip)};
   }

   private static void swing(Vector3f axis, Vector3f grip, Vector3f shoulder, float strength, float limitDeg) {
      Vector3f top = new Vector3f(axis).mul(-0.75F).add(grip);
      float miss = shoulder.distance(top);
      Vector3f reach = new Vector3f(grip).sub(shoulder);
      float reachLength = reach.length();
      if (Float.isFinite(miss) && Float.isFinite(reachLength) && !(reachLength <= 1.0E-6F) && !(reachLength >= 2.25F)) {
         float s = Mth.clamp((miss - 0.06F) / Math.max(0.01F, 0.4F), 0.0F, 1.0F);
         float weight = Mth.clamp(strength, 0.0F, 1.0F) * s * s * (3.0F - 2.0F * s);
         reach.div(reachLength);
         float cos = Mth.clamp(axis.dot(reach), -1.0F, 1.0F);
         float angle = Math.min((float)Math.acos((double)cos) * weight, (float)Math.toRadians((double)Mth.clamp(limitDeg, 0.0F, 55.0F)));
         if (!(angle <= 1.0E-5F)) {
            Vector3f across = new Vector3f(axis).mul(-cos).add(reach);
            float acrossLength = across.length();
            if (acrossLength > 1.0E-6F && Float.isFinite(acrossLength)) {
               axis.mul((float)Math.cos((double)angle)).add(across.mul((float)Math.sin((double)angle) / acrossLength));
            }
         }
      }
   }

   private static boolean finite(Vector3f v) {
      return Float.isFinite(v.x) && Float.isFinite(v.y) && Float.isFinite(v.z);
   }
}
