package com.raiiiden.taczfirsttothird.client.hands;

import com.raiiiden.taczfirsttothird.config.FirstToThirdConfig;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.player.Player;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

public final class HandRig {
   private static final Vector3f HOLD = new Vector3f(0.0F, 0.625F, 0.0F);
   private static final float SUPPORT_REACH_IN = 0.1F;
   private final Vector3f leftPivot = new Vector3f(5.0F, 2.0F, 0.0F);
   private final Vector3f rightPivot = new Vector3f(-5.0F, 2.0F, 0.0F);
   private final Vector3f leftShoulder = new Vector3f(0.3125F, 0.125F, 0.0F);
   private final Vector3f rightShoulder = new Vector3f(-0.3125F, 0.125F, 0.0F);
   private final Matrix4f root = new Matrix4f();
   private final Matrix4f body = new Matrix4f();
   private final Vector3f follow = new Vector3f();
   private final Vector3f lift = new Vector3f();
   private final Vector3f missSum = new Vector3f();
   private float missWeight;
   private final Vector3f gunHandMiss = new Vector3f();
   private float gunHandWeight;
   private static final Vector3f LOW_HAND = new Vector3f(-0.19F, 0.64F, -0.34F);
   private float sprint;
   private float aim;
   private float roll;
   private float pouchHold;

   public void root(Matrix4f pose) {
      this.root.set(pose);
   }

   public void body(Matrix4f frame) {
      this.body.set(frame);
   }

   public void aim(float progress) {
      this.aim = Float.isFinite(progress) ? Math.max(0.0F, Math.min(1.0F, progress)) : 0.0F;
   }

   public void roll(float radians) {
      this.roll = Float.isFinite(radians) ? radians : 0.0F;
   }

   public void shoulders(PlayerModel<?> model) {
      if (model != null) {
         PartPose left = model.leftArm.getInitialPose();
         PartPose right = model.rightArm.getInitialPose();
         this.leftPivot.set(left.x, left.y, left.z);
         this.rightPivot.set(right.x, right.y, right.z);
         this.shoulder(this.leftShoulder, left);
         this.shoulder(this.rightShoulder, right);
      }
   }

   private void shoulder(Vector3f out, PartPose pivot) {
      this.body.transformPosition(out.set(pivot.x, pivot.y, pivot.z).div(16.0F));
      out.y = out.y + FirstToThirdConfig.aimShoulderLift() * this.aim;
   }

   public void offsetGun(Matrix4f gun) {
      float strength = FirstToThirdConfig.gunFollow();
      boolean missed = this.missWeight > 0.0F && strength > 0.0F;
      if (missed) {
         this.follow.fma(0.4F * strength / this.missWeight, this.missSum);
      }

      this.follow.mul(missed ? 0.96F : 0.85F);
      float length = this.follow.length();
      float max = FirstToThirdConfig.gunFollowMax();
      if (!Float.isFinite(length)) {
         this.follow.zero();
      } else if (length > max) {
         this.follow.mul(max / length);
      }

      this.missSum.zero();
      this.missWeight = 0.0F;
      this.gunHandMiss.zero();
      this.gunHandWeight = 0.0F;
      this.lift.set(0.0F, -FirstToThirdConfig.gunRaise(), -FirstToThirdConfig.gunForward());
      Vector3f offset = new Vector3f(this.follow).add(this.lift);
      if (offset.lengthSquared() > 1.0E-10F) {
         gun.set(this.shift(offset).mul(gun));
      }
   }

   public Matrix4f shift(Vector3f delta) {
      return new Matrix4f(this.root).translate(delta).mul(new Matrix4f(this.root).invert());
   }

   public Vector3f pouch() {
      return this.body.transformPosition(new Vector3f(FirstToThirdConfig.pouchX(), FirstToThirdConfig.pouchY(), FirstToThirdConfig.pouchZ()));
   }

   public void pouchHold(float weight) {
      this.pouchHold = weight;
   }

   public Vector3f grip(Matrix4f gripPose, HumanoidArm side) {
      return this.armFrame(gripPose, side).transformPosition(new Vector3f(HOLD));
   }

   private Matrix4f armFrame(Matrix4f gripPose, HumanoidArm side) {
      Vector3f pivot = side == HumanoidArm.RIGHT ? this.rightPivot : this.leftPivot;
      Matrix4f local = new Matrix4f(this.root).invert().mul(gripPose).rotateZ((float) Math.PI).translate(pivot.x / 16.0F, pivot.y / 16.0F, pivot.z / 16.0F);
      return new Matrix4f().translation(new Vector3f(this.lift).negate()).mul(local);
   }

   public void arm(Matrix4f gripPose, Matrix4f bindPose, Player owner, HumanoidArm side, PlayerModel<?> model) {
      boolean right = side == HumanoidArm.RIGHT;
      Matrix4f frame = this.armFrame(gripPose, side);
      Vector3f shoulder = right ? this.rightShoulder : this.leftShoulder;
      Vector3f[] joints = ArmSwing.solve(frame, frame.transformPosition(new Vector3f(HOLD)), shoulder, right);
      if (this.aim > 0.0F) {
         Vector3f raise = new Vector3f(FirstToThirdConfig.aimInward() * (right ? 1.0F : -1.0F), FirstToThirdConfig.aimLift(), FirstToThirdConfig.aimForward())
            .mul(this.aim);
         joints[0].add(raise);
         joints[1].add(raise);
      }

      Vector3f wanted = new Vector3f(joints[2]);
      float reachIn = side != owner.getMainArm() && FirstToThirdConfig.gunTorsoClear() >= 0.0F ? 0.1F : 0.0F;
      if (ArmTether.apply(joints, shoulder, reachIn)) {
         TorsoClear.apply(joints, model == null ? null : model.body);
         this.noteMiss(new Vector3f(joints[2]).sub(wanted), wanted, shoulder, right, side == owner.getMainArm());
      }

      if (model != null) {
         ModelPart arm = right ? model.rightArm : model.leftArm;
         ModelPart sleeve = right ? model.rightSleeve : model.leftSleeve;
         Vector3f rest = bindPose == null ? null : this.armFrame(bindPose, side).transformDirection(new Vector3f(1.0F, 0.0F, 0.0F));
         ArmFit.lay(
            arm, sleeve, joints[0], joints[2], frame.transformDirection(new Vector3f(1.0F, 0.0F, 0.0F)), rest, FirstToThirdConfig.armGripTwist(), this.roll
         );
      }
   }

   private void noteMiss(Vector3f miss, Vector3f wanted, Vector3f shoulder, boolean right, boolean gunHand) {
      boolean atPouch = !right && this.pouchHold > 0.0F;
      if (gunHand && !atPouch) {
         this.gunHandMiss.set(miss);
      }

      if (!atPouch && miss.dot(new Vector3f(wanted).sub(shoulder)) <= 0.0F) {
         float weight = gunHand ? 1.0F : 0.6F;
         this.missSum.fma(weight, miss);
         this.missWeight += weight;
         if (gunHand) {
            this.gunHandWeight = weight;
         }
      }
   }

   public float sprint(Player player, float aim) {
      boolean running = player.isSprinting() && !player.isCrouching() && !player.isSwimming() && !player.isPassenger() && aim < 0.5F;
      this.sprint = this.sprint + ((running ? 1.0F : 0.0F) - this.sprint) * 0.15F;
      if (this.sprint < 0.001F) {
         this.sprint = 0.0F;
      }

      return this.sprint * Mth.clamp(FirstToThirdConfig.gunSprintCarry(), 0.0F, 1.0F);
   }

   public void carry(Matrix4f gun, float amount, HandRig.Carry style, Matrix4f gripPose, Matrix4f restPose, HumanoidArm side) {
      if (amount > 0.0F && style != null && style.hand != null && gripPose != null) {
         float mirror = side == HumanoidArm.LEFT ? -1.0F : 1.0F;
         Vector3f hand = this.armFrame(gripPose, side).transformPosition(new Vector3f(HOLD));
         Matrix4f move = new Matrix4f();
         Vector3f carried = new Vector3f(style.hand);
         if (style.barrel != null) {
            float blend = Mth.clamp(FirstToThirdConfig.gunSprintStyle(), 0.0F, 1.0F);
            carried.set(LOW_HAND).lerp(style.hand, blend);
            Quaternionf turn = this.carryTurn(gun, gripPose, restPose, new Vector3f(style.barrel).mul(mirror, 1.0F, 1.0F));
            if (turn != null) {
               move.translate(hand).rotate(new Quaternionf().slerp(turn, amount * blend)).translate(new Vector3f(hand).negate());
            }
         }

         Vector3f target = this.body.transformPosition(carried.mul(mirror, 1.0F, 1.0F));
         Vector3f delta = target.sub(hand).mul(amount);
         if (Float.isFinite(delta.x) && Float.isFinite(delta.y) && Float.isFinite(delta.z)) {
            move.translateLocal(delta);
            gun.set(new Matrix4f(this.root).mul(move).mul(new Matrix4f(this.root).invert()).mul(gun));
         }
      }
   }

   private Quaternionf carryTurn(Matrix4f gun, Matrix4f gripPose, Matrix4f restPose, Vector3f barrel) {
      Matrix4f frame = new Matrix4f(this.root).invert();
      if (restPose != null) {
         frame.mul(gripPose).mul(new Matrix4f(restPose).invert());
      }

      frame.mul(gun);
      Vector3f muzzle = frame.transformDirection(new Vector3f(0.0F, 0.0F, -1.0F)).normalize();
      Vector3f top = frame.transformDirection(new Vector3f(0.0F, -1.0F, 0.0F)).normalize();
      Vector3f wantMuzzle = this.body.transformDirection(new Vector3f(barrel)).normalize();
      Vector3f wantTop = this.body.transformDirection(new Vector3f(0.0F, -1.0F, 0.0F)).normalize();
      if (finite(muzzle) && finite(top) && finite(wantMuzzle) && finite(wantTop)) {
         Quaternionf now = new Quaternionf().lookAlong(muzzle, top);
         Quaternionf turn = new Quaternionf().lookAlong(wantMuzzle, wantTop).conjugate().mul(now);
         return Float.isFinite(turn.x) && Float.isFinite(turn.y) && Float.isFinite(turn.z) && Float.isFinite(turn.w) ? turn.normalize() : null;
      } else {
         return null;
      }
   }

   private static boolean finite(Vector3f v) {
      return Float.isFinite(v.x) && Float.isFinite(v.y) && Float.isFinite(v.z) && v.lengthSquared() > 0.5F;
   }

   public void clampToHand(Matrix4f gun) {
      float max = FirstToThirdConfig.gunHandGap();
      float length = this.gunHandMiss.length();
      if (!(max < 0.0F) && Float.isFinite(length) && !(length <= max)) {
         Vector3f excess = new Vector3f(this.gunHandMiss).mul(1.0F - max / length);
         gun.set(this.shift(excess).mul(gun));
         this.missSum.fma(-this.gunHandWeight, excess);
      }
   }

   public static enum Carry {
      RIFLE(new Vector3f(0.1F, 0.22F, -0.46F), new Vector3f(0.84F, -0.12F, -0.54F)),
      PISTOL(new Vector3f(-0.04F, 0.54F, -0.38F), new Vector3f(0.43F, 0.66F, -0.61F)),
      ITEM(HandRig.LOW_HAND, null),
      NONE(null, null);

      private final Vector3f hand;
      private final Vector3f barrel;

      private Carry(Vector3f hand, Vector3f barrel) {
         this.hand = hand;
         this.barrel = barrel == null ? null : barrel.normalize();
      }
   }
}
