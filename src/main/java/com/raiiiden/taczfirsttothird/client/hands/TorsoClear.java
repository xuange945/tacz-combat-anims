package com.raiiiden.taczfirsttothird.client.hands;

import com.raiiiden.taczfirsttothird.config.FirstToThirdConfig;
import net.minecraft.client.model.geom.ModelPart;
import org.joml.Quaternionf;
import org.joml.Vector3f;

public final class TorsoClear {
   private static final float HALF_WIDTH = 4.0F;
   private static final float HEIGHT = 12.0F;
   private static final float HALF_DEPTH = 2.0F;
   private static final float ARM = 2.0F;
   private static final float SIDE = 4.5F;
   private static final float PIVOT_FROM_TOP = 0.125F;
   private static final float PIVOT_TO_ELBOW = 0.25F;
   private static final float REACH = 0.625F;

   private TorsoClear() {
   }

   public static boolean apply(Vector3f[] joints, ModelPart body) {
      float gap = FirstToThirdConfig.armTorsoGap();
      if (!(gap < 0.0F) && joints != null && joints.length == 3) {
         Vector3f origin = body == null ? new Vector3f() : new Vector3f(body.x, body.y, body.z);
         Quaternionf turn = body == null ? new Quaternionf() : new Quaternionf().rotationZYX(body.zRot, body.yRot, body.xRot);
         Quaternionf back = new Quaternionf(turn).invert();
         Vector3f hand = local(joints[2], origin, back);
         Vector3f top = local(joints[0], origin, back);
         float front = -4.0F - gap * 16.0F;
         float side = top.x < 0.0F ? -1.0F : 1.0F;
         if (hand.x * side < 4.5F && !(hand.y < -2.0F) && !(hand.y > 14.0F) && hand.z > front) {
            Vector3f along = new Vector3f(hand).sub(top);
            float length = along.length();
            if (length > 1.0E-4F && Float.isFinite(length)) {
               along.div(length);
               Vector3f pivot = new Vector3f(top).fma(2.0F, along);
               float reach = 10.0F;
               float dz = front - pivot.z;
               Vector3f dir;
               if (Math.abs(dz) >= reach) {
                  dir = new Vector3f(0.0F, 0.0F, Math.signum(dz));
               } else {
                  Vector3f flat = new Vector3f(hand.x - pivot.x, hand.y - pivot.y, 0.0F);
                  if (flat.lengthSquared() < 1.0E-6F) {
                     flat.set(0.0F, 1.0F, 0.0F);
                  }

                  flat.normalize((float)Math.sqrt((double)(reach * reach - dz * dz)));
                  dir = new Vector3f(flat.x, flat.y, dz).div(reach);
               }

               Vector3f newTop = new Vector3f(pivot).fma(-2.0F, dir);
               Vector3f newElbow = new Vector3f(pivot).fma(4.0F, dir);
               Vector3f newHand = new Vector3f(pivot).fma(reach, dir);
               joints[0] = model(newTop, origin, turn);
               joints[1] = model(newElbow, origin, turn);
               joints[2] = model(newHand, origin, turn);
               return Float.isFinite(joints[2].x) && Float.isFinite(joints[2].y) && Float.isFinite(joints[2].z);
            } else {
               return false;
            }
         } else {
            return false;
         }
      } else {
         return false;
      }
   }

   private static Vector3f local(Vector3f point, Vector3f origin, Quaternionf back) {
      return back.transform(new Vector3f(point).mul(16.0F).sub(origin));
   }

   private static Vector3f model(Vector3f point, Vector3f origin, Quaternionf turn) {
      return turn.transform(new Vector3f(point)).add(origin).div(16.0F);
   }
}
