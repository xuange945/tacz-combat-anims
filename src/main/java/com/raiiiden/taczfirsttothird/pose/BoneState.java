package com.raiiiden.taczfirsttothird.pose;

import java.util.Arrays;
import org.joml.Quaternionf;

public final class BoneState {
   public static final int SIZE = 16;
   private static final int QUAT = 9;
   private static final float[] BOUND = new float[16];
   private final float[] values;
   private final boolean visible;

   public BoneState(float[] values, boolean visible) {
      if (values.length != 16) {
         throw new IllegalArgumentException("A bone has 16 values, got " + values.length);
      } else {
         for (int i = 0; i < 16; i++) {
            if (!(Math.abs(values[i]) <= BOUND[i])) {
               throw new IllegalArgumentException("Bone value " + i + " out of range: " + values[i]);
            }
         }

         float norm = rotation(values).lengthSquared();
         if (!(norm < 0.9F) && !(norm > 1.1F)) {
            this.values = (float[])values.clone();
            this.visible = visible;
         } else {
            throw new IllegalArgumentException("Bone rotation is not a unit quaternion");
         }
      }
   }

   private static Quaternionf rotation(float[] v) {
      return new Quaternionf(v[9], v[10], v[11], v[12]);
   }

   public float get(int index) {
      return this.values[index];
   }

   public boolean visible() {
      return this.visible;
   }

   public BoneState towards(BoneState to, float amount) {
      float t = Math.min(1.0F, Math.max(0.0F, amount));
      float[] mixed = new float[16];

      for (int i = 0; i < 16; i++) {
         mixed[i] = this.values[i] + t * (to.values[i] - this.values[i]);
      }

      Quaternionf q = rotation(this.values).slerp(rotation(to.values), t).normalize();
      mixed[9] = q.x;
      mixed[10] = q.y;
      mixed[11] = q.z;
      mixed[12] = q.w;
      return new BoneState(mixed, t >= 1.0F ? to.visible : this.visible);
   }

   static {
      Arrays.fill(BOUND, 0, 6, 8192.0F);
      Arrays.fill(BOUND, 6, 9, 8.0F);
      Arrays.fill(BOUND, 9, 13, 1.01F);
      Arrays.fill(BOUND, 13, 16, 16.0F);
   }
}
