package com.raiiiden.taczfirsttothird.client.hands;

import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.util.Mth;
import org.joml.Matrix3f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

public final class ArmFit {
   private static final float PIVOT_FROM_TOP = 0.125F;
   private static final float MAX_TWIST = (float) (Math.PI / 2);

   private ArmFit() {
   }

   public static void lay(ModelPart arm, ModelPart sleeve, Vector3f top, Vector3f hand, Vector3f side, Vector3f rest, float twist, float roll) {
      if (arm != null) {
         Vector3f dir = new Vector3f(hand).sub(top);
         float length = dir.length();
         if (length > 1.0E-6F && Float.isFinite(length)) {
            dir.div(length);
            Vector3f pivot = new Vector3f(top).fma(0.125F, dir).mul(16.0F);
            Quaternionf turn = rotation(dir);
            float angle = 0.0F;
            if (side != null && rest != null && twist > 0.0F) {
               float turned = (float)Math.IEEEremainder((double)(twist(turn, dir, side) - twist(turn, dir, rest)), Math.PI * 2);
               angle = Mth.clamp(turned, (float) (-Math.PI / 2), (float) (Math.PI / 2)) * Math.min(twist, 1.0F);
            }

            if (roll != 0.0F && side != null) {
               Vector3f upright = new Quaternionf().rotationZ(-roll).transform(new Vector3f(side));
               float rolled = (float)Math.IEEEremainder((double)(twist(turn, dir, side) - twist(turn, dir, upright)), Math.PI * 2);
               angle = Mth.clamp(angle + rolled, (float) (-Math.PI / 2), (float) (Math.PI / 2));
            }

            if (angle != 0.0F && Float.isFinite(angle)) {
               turn = new Quaternionf().rotationAxis(angle, dir.x, dir.y, dir.z).mul(turn);
            }

            Matrix3f r = new Matrix3f().set(turn);
            float yRot = (float)Math.asin((double)Mth.clamp(-r.m02, -1.0F, 1.0F));
            float xRot;
            float zRot;
            if (Math.abs(r.m02) < 0.999999F) {
               xRot = (float)Math.atan2((double)r.m12, (double)r.m22);
               zRot = (float)Math.atan2((double)r.m01, (double)r.m00);
            } else {
               xRot = 0.0F;
               zRot = (float)Math.atan2((double)(-r.m10), (double)r.m11);
            }

            if (Float.isFinite(pivot.x)
               && Float.isFinite(pivot.y)
               && Float.isFinite(pivot.z)
               && Float.isFinite(xRot)
               && Float.isFinite(yRot)
               && Float.isFinite(zRot)) {
               arm.x = pivot.x;
               arm.y = pivot.y;
               arm.z = pivot.z;
               arm.xRot = xRot;
               arm.yRot = yRot;
               arm.zRot = zRot;
               if (sleeve != null) {
                  float xScale = sleeve.xScale;
                  float yScale = sleeve.yScale;
                  float zScale = sleeve.zScale;
                  sleeve.copyFrom(arm);
                  sleeve.xScale = xScale;
                  sleeve.yScale = yScale;
                  sleeve.zScale = zScale;
               }
            }
         }
      }
   }

   private static float twist(Quaternionf turn, Vector3f dir, Vector3f side) {
      Vector3f want = new Vector3f(side).fma(-side.dot(dir), dir);
      if (!(want.lengthSquared() > 1.0E-6F)) {
         return 0.0F;
      } else {
         want.normalize();
         Vector3f now = turn.transform(new Vector3f(1.0F, 0.0F, 0.0F));
         return (float)Math.atan2((double)new Vector3f(now).cross(want).dot(dir), (double)now.dot(want));
      }
   }

   private static Quaternionf rotation(Vector3f dir) {
      return new Quaternionf().rotationTo(new Vector3f(0.0F, 0.0F, -1.0F), dir).rotateX((float) (-Math.PI / 2));
   }
}
