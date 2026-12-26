package com.raiiiden.taczfirsttothird.client.hands;

import com.raiiiden.taczfirsttothird.config.FirstToThirdConfig;
import org.joml.Vector3f;

public final class ArmTether {
   private static final float PIVOT_FROM_TOP = 0.125F;
   private static final float PIVOT_TO_ELBOW = 0.25F;
   private static final float REACH = 0.625F;
   private static final float EPS = 1.0E-5F;

   private ArmTether() {
   }

   public static boolean apply(Vector3f[] joints, Vector3f modelShoulder, float reachIn) {
      if (FirstToThirdConfig.armTether() && joints != null && joints.length == 3 && modelShoulder != null && finite(modelShoulder)) {
         Vector3f shoulder = new Vector3f(modelShoulder.x, modelShoulder.y, modelShoulder.z - FirstToThirdConfig.armAnchorForward());
         Vector3f top = joints[0];
         Vector3f elbow = joints[1];
         Vector3f grip = joints[2];
         if (finite(top) && finite(elbow) && finite(grip)) {
            Vector3f along = new Vector3f(elbow).sub(top);
            float upperLength = along.length();
            if (upperLength > 1.0E-5F && Float.isFinite(upperLength)) {
               Vector3f pivot = new Vector3f(top).fma(0.125F, along.div(upperLength));
               float side = shoulder.x < 0.0F ? -1.0F : 1.0F;
               float outward = (pivot.x - shoulder.x) * side;
               float in = FirstToThirdConfig.armLimitIn();
               float out = FirstToThirdConfig.armLimitOut();
               if (out >= 0.0F && outward > out) {
                  outward = out;
               }

               if (in >= 0.0F && outward < -in) {
                  outward = -in;
               }

               float px = shoulder.x + outward * side;
               float dy = pivot.y - shoulder.y;
               float down = FirstToThirdConfig.armLimitDown();
               float up = FirstToThirdConfig.armLimitUp();
               if (down >= 0.0F && dy > down) {
                  dy = down;
               }

               if (up >= 0.0F && dy < -up) {
                  dy = -up;
               }

               float py = shoulder.y + dy;
               float pz = slide(grip, px, py, pivot.z, shoulder.z);
               float inward = -(grip.x - px) * side;
               if (reachIn > 0.0F && in >= 0.0F && inward > 0.0F) {
                  float miss = new Vector3f(grip).sub(px, py, pz).length() - 0.625F;
                  float shift = Math.min(Math.min(miss, inward), outward + in + reachIn);
                  if (shift > 1.0E-5F && Float.isFinite(shift)) {
                     px -= shift * side;
                     pz = slide(grip, px, py, pivot.z, shoulder.z);
                  }
               }

               Vector3f pinned = new Vector3f(px, py, pz);
               Vector3f dir = new Vector3f(grip).sub(pinned);
               float distance = dir.length();
               if (distance > 1.0E-5F && Float.isFinite(distance)) {
                  dir.div(distance);
                  Vector3f newTop = new Vector3f(pinned).fma(-0.125F, dir);
                  Vector3f newElbow = new Vector3f(pinned).fma(0.25F, dir);
                  Vector3f hand = new Vector3f(pinned).fma(0.625F, dir);
                  if (finite(newTop) && finite(newElbow) && finite(hand)) {
                     joints[0] = newTop;
                     joints[1] = newElbow;
                     joints[2] = hand;
                     return true;
                  } else {
                     return false;
                  }
               } else {
                  return false;
               }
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

   private static float slide(Vector3f grip, float px, float py, float pivotZ, float anchorZ) {
      float gx = grip.x - px;
      float gy = grip.y - py;
      float rest = 0.390625F - gx * gx - gy * gy;
      float pz;
      if (rest > 0.0F) {
         float r = (float)Math.sqrt((double)rest);
         float behind = grip.z + r;
         float ahead = grip.z - r;
         pz = Math.abs(behind - pivotZ) <= Math.abs(ahead - pivotZ) ? behind : ahead;
      } else {
         pz = grip.z;
      }

      float dz = pz - anchorZ;
      float back = FirstToThirdConfig.armLimitBack();
      float forward = FirstToThirdConfig.armLimitForward();
      if (back >= 0.0F && dz > back) {
         dz = back;
      }

      if (forward >= 0.0F && dz < -forward) {
         dz = -forward;
      }

      return anchorZ + dz;
   }

   private static boolean finite(Vector3f v) {
      return Float.isFinite(v.x) && Float.isFinite(v.y) && Float.isFinite(v.z);
   }
}
