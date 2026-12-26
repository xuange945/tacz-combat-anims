package com.raiiiden.taczfirsttothird.client.anim;

import com.mojang.blaze3d.vertex.PoseStack;
import com.raiiiden.taczfirsttothird.compat.EmfCompat;
import com.raiiiden.taczfirsttothird.compat.LeanCompat;
import com.raiiiden.taczfirsttothird.config.FirstToThirdConfig;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.world.entity.player.Player;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

public final class BodyFollow {
   private BodyFollow() {
   }

   public static Matrix4f matrix(PlayerModel<?> model, Vector3f drop, boolean fromTorso, Player player) {
      if (model != null && !EmfCompat.isAnimatedByEmf(model)) {
         Matrix4f frame = new Matrix4f().translation(drop);
         float roll = torsoRoll(model);
         if (roll != 0.0F) {
            Vector3f pivot = rollPivot(model, fromTorso);
            frame.translate(pivot).rotateZ(roll).translate(pivot.negate());
         }

         return frame;
      } else if (model == null) {
         return new Matrix4f();
      } else {
         LeanCompat.Lean lean = lean(player);
         BodyFollow.TorsoMotion m = BodyFollow.TorsoMotion.of(model.body).without(lean);
         Matrix4f frame = leanFrame(m, lean);
         float strength = FirstToThirdConfig.bodyStrength();
         if (strength <= 0.0F) {
            return frame;
         } else {
            ModelPart body = model.body;
            Vector3f move = m.move(strength / 16.0F);
            Vector3f turn = m.turn(strength);
            Vector3f scale = new Vector3f(body.xScale, body.yScale, body.zScale).sub(1.0F, 1.0F, 1.0F).mul(strength).add(1.0F, 1.0F, 1.0F);
            return finite(move) && finite(turn) && finite(scale) ? frame.translate(move).rotateZYX(turn.z, turn.y, turn.x).scale(scale) : frame;
         }
      }
   }

   public static void applyGunBody(PoseStack pose, PlayerModel<?> model, Vector3f drop, boolean fromTorso, Player player) {
      if (model != null && !EmfCompat.isAnimatedByEmf(model)) {
         if (drop.lengthSquared() > 1.0E-10F) {
            pose.translate(drop.x, drop.y, drop.z);
         }

         float roll = torsoRoll(model);
         if (roll != 0.0F) {
            Vector3f pivot = rollPivot(model, fromTorso);
            pose.translate(pivot.x, pivot.y, pivot.z);
            pose.mulPose(new Quaternionf().rotationZ(roll));
            pose.translate(-pivot.x, -pivot.y, -pivot.z);
         }
      } else if (model != null) {
         LeanCompat.Lean lean = lean(player);
         BodyFollow.TorsoMotion m = BodyFollow.TorsoMotion.of(model.body).without(lean);
         if (lean != null) {
            float strength = Math.min(FirstToThirdConfig.gunTorsoRoll(), 1.0F);
            Vector3f pivot = m.position();
            pose.translate(lean.x() * strength / 16.0F, lean.y() * strength / 16.0F, 0.0F);
            pose.translate(pivot.x, pivot.y, pivot.z);
            pose.mulPose(new Quaternionf().rotationZ(lean.roll() * strength));
            pose.translate(-pivot.x, -pivot.y, -pivot.z);
         }

         float bob = FirstToThirdConfig.gunBob();
         float sway = FirstToThirdConfig.gunSway();
         if (!(bob <= 0.0F) || !(sway <= 0.0F)) {
            if (bob > 0.0F) {
               Vector3f move = m.move(bob / 16.0F);
               if (finite(move)) {
                  pose.translate(move.x, move.y, move.z);
               }
            }

            if (sway > 0.0F) {
               Vector3f turn = m.turn(sway);
               if (finite(turn)) {
                  Vector3f pivot = new Vector3f(m.rest().x, m.rest().y, m.rest().z).div(16.0F);
                  pose.translate(pivot.x, pivot.y, pivot.z);
                  pose.mulPose(new Quaternionf().rotationZYX(turn.z, turn.y, turn.x));
                  pose.translate(-pivot.x, -pivot.y, -pivot.z);
               }
            }
         }
      }
   }

   public static float gunRoll(PlayerModel<?> model, Player player) {
      if (model == null) {
         return 0.0F;
      } else if (!EmfCompat.isAnimatedByEmf(model)) {
         return torsoRoll(model);
      } else {
         LeanCompat.Lean lean = lean(player);
         return lean == null ? 0.0F : lean.roll() * Math.min(FirstToThirdConfig.gunTorsoRoll(), 1.0F);
      }
   }

   public static Vector3f crouchDrop(PlayerModel<?> model) {
      if (model == null) {
         return new Vector3f();
      } else {
         Vector3f drop = pivotShift(model.leftArm).add(pivotShift(model.rightArm)).div(32.0F);
         float lengthSq = drop.lengthSquared();
         return Float.isFinite(lengthSq) && lengthSq < 1.0F ? drop : new Vector3f();
      }
   }

   public static Vector3f torsoDrop(PlayerModel<?> model) {
      if (model == null) {
         return new Vector3f();
      } else {
         Vector3f drop = pivotShift(model.body).div(16.0F);
         float lengthSq = drop.lengthSquared();
         return Float.isFinite(lengthSq) && lengthSq < 1.0F ? drop : new Vector3f();
      }
   }

   private static float torsoRoll(PlayerModel<?> model) {
      float strength = FirstToThirdConfig.gunTorsoRoll();
      if (!(strength > 0.0F)) {
         return 0.0F;
      } else {
         float roll = (float)Math.IEEEremainder((double)(model.body.zRot - model.body.getInitialPose().zRot), Math.PI * 2);
         return Float.isFinite(roll) && Math.abs(roll) > 1.0E-4F ? roll * Math.min(strength, 1.0F) : 0.0F;
      }
   }

   private static Vector3f rollPivot(PlayerModel<?> model, boolean fromTorso) {
      if (fromTorso) {
         PartPose body = model.body.getInitialPose();
         return new Vector3f(body.x, body.y, body.z).div(16.0F);
      } else {
         PartPose left = model.leftArm.getInitialPose();
         PartPose right = model.rightArm.getInitialPose();
         return new Vector3f(left.x + right.x, left.y + right.y, left.z + right.z).div(32.0F);
      }
   }

   private static LeanCompat.Lean lean(Player player) {
      return FirstToThirdConfig.gunTorsoRoll() > 0.0F ? LeanCompat.emfLean(player) : null;
   }

   private static Matrix4f leanFrame(BodyFollow.TorsoMotion unleaned, LeanCompat.Lean lean) {
      if (lean == null) {
         return new Matrix4f();
      } else {
         float strength = Math.min(FirstToThirdConfig.gunTorsoRoll(), 1.0F);
         Vector3f pivot = unleaned.position();
         return new Matrix4f()
            .translation(lean.x() * strength / 16.0F, lean.y() * strength / 16.0F, 0.0F)
            .translate(pivot)
            .rotateZ(lean.roll() * strength)
            .translate(-pivot.x, -pivot.y, -pivot.z);
      }
   }

   private static Vector3f pivotShift(ModelPart arm) {
      PartPose rest = arm.getInitialPose();
      return new Vector3f(arm.x - rest.x, arm.y - rest.y, arm.z - rest.z);
   }

   private static boolean finite(Vector3f v) {
      return Float.isFinite(v.x) && Float.isFinite(v.y) && Float.isFinite(v.z);
   }

   private static record TorsoMotion(PartPose now, PartPose rest) {
      static BodyFollow.TorsoMotion of(ModelPart body) {
         return new BodyFollow.TorsoMotion(body.storePose(), body.getInitialPose());
      }

      BodyFollow.TorsoMotion without(LeanCompat.Lean lean) {
         return lean == null
            ? this
            : new BodyFollow.TorsoMotion(
               PartPose.offsetAndRotation(this.now.x - lean.x(), this.now.y - lean.y(), this.now.z, this.now.xRot, this.now.yRot, this.now.zRot - lean.roll()),
               this.rest
            );
      }

      Vector3f position() {
         return new Vector3f(this.now.x, this.now.y, this.now.z).div(16.0F);
      }

      Vector3f move(float scale) {
         return new Vector3f(this.now.x - this.rest.x, this.now.y - this.rest.y, this.now.z - this.rest.z).mul(scale);
      }

      Vector3f turn(float scale) {
         return new Vector3f(this.now.xRot - this.rest.xRot, this.now.yRot - this.rest.yRot, this.now.zRot - this.rest.zRot).mul(scale);
      }
   }
}
