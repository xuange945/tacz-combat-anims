package com.raiiiden.taczfirsttothird.pose;

public final class PoseHistory {
   private static final long EASE_NANOS = 35000000L;
   private static final long STALE_NANOS = 600000000L;
   private GunPose from;
   private GunPose to;
   private long arrived;

   public void add(GunPose pose, long now) {
      boolean sameGun = this.to != null && this.to.gun().equals(pose.gun());
      this.from = sameGun ? this.at(now) : pose;
      this.to = pose;
      this.arrived = now;
   }

   public boolean fresh(long now) {
      long age = now - this.arrived;
      return this.to != null && age >= 0L && age < 600000000L;
   }

   public GunPose at(long now) {
      if (this.to == null) {
         return null;
      } else {
         float t = (float)(now - this.arrived) / 3.5E7F;
         return this.from.towards(this.to, t);
      }
   }
}
