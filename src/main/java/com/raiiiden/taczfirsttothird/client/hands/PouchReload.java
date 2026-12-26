package com.raiiiden.taczfirsttothird.client.hands;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.raiiiden.taczfirsttothird.config.FirstToThirdConfig;
import com.tacz.guns.api.entity.IGunOperator;
import com.tacz.guns.api.entity.ReloadState.StateType;
import com.tacz.guns.client.model.BedrockGunModel;
import com.tacz.guns.client.model.FunctionalBedrockPart;
import com.tacz.guns.client.model.IFunctionalRenderer;
import com.tacz.guns.client.model.bedrock.BedrockPart;
import it.unimi.dsi.fastutil.objects.ObjectListIterator;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.Function;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemDisplayContext;
import org.joml.Matrix4f;
import org.joml.Vector3f;

public final class PouchReload {
   private static final float START = 0.52F;
   private static final float FULL = 0.8F;
   private static final float SPARE_OUT = 0.3F;
   private static final float SPARE_HELD = 0.35F;
   private final HandRig rig;
   private final List<BedrockPart> toHand;
   private final List<BedrockPart> groupToHand;
   private final BedrockPart spare;
   private final Vector3f home = new Vector3f();
   private final Vector3f spareHome = new Vector3f();
   private boolean homeSet;
   private boolean spareHomeSet;
   private float tactical;
   private long last;
   private final Vector3f handShift = new Vector3f();
   private final Vector3f spareShift = new Vector3f();
   private boolean spareStowed;

   private PouchReload(HandRig rig, List<BedrockPart> toHand, List<BedrockPart> groupToHand, BedrockPart spare) {
      this.rig = rig;
      this.toHand = toHand;
      this.groupToHand = groupToHand;
      this.spare = spare;
   }

   public static PouchReload install(BedrockGunModel model, String leftName, String rightName, HandRig rig) {
      BedrockPart hand = model.getNode(leftName);
      BedrockPart other = model.getNode(rightName);
      if (hand != null && other != null) {
         BedrockPart group = null;

         for (BedrockPart part = hand.getParent(); part != null && !contains(part, other); part = part.getParent()) {
            if (holdsMag(part)) {
               group = part;
               break;
            }
         }

         if (!(group instanceof FunctionalBedrockPart)) {
            return null;
         } else {
            List<BedrockPart> toHand = new ArrayList<>();

            for (BedrockPart partx = hand; partx != null; partx = partx.getParent()) {
               toHand.add(0, partx);
            }

            List<BedrockPart> groupToHand = new ArrayList<>(toHand.subList(toHand.indexOf(group), toHand.size()));
            BedrockPart spare = model.getNode("additional_magazine");
            if (spare != null && (!(spare instanceof FunctionalBedrockPart) || contains(spare, hand))) {
               spare = null;
            }

            PouchReload pouch = new PouchReload(rig, List.copyOf(toHand), List.copyOf(groupToHand), spare);
            pouch.wrap((FunctionalBedrockPart)group, pouch.handShift);
            if (spare != null) {
               pouch.wrap((FunctionalBedrockPart)spare, pouch.spareShift);
            }

            return pouch;
         }
      } else {
         return null;
      }
   }

   public void update(Matrix4f renderPose, Player owner) {
      this.handShift.zero();
      this.spareShift.zero();
      this.spareStowed = false;
      this.rig.pouchHold(0.0F);
      long now = System.nanoTime();
      float dt = this.last == 0L ? 0.0F : Math.min(0.1F, (float)(now - this.last) / 1.0E9F);
      this.last = now;
      StateType type = IGunOperator.fromLivingEntity(owner).getSynReloadState().getStateType();
      Vector3f local = position(this.groupToHand);
      Vector3f spareLocal = this.spare == null ? new Vector3f() : position(List.of(this.spare));
      if (!type.isReloading()) {
         this.home.set(local);
         this.homeSet = true;
      }

      if (this.spare != null && (!this.spare.visible || !this.spareHomeSet)) {
         this.spareHome.set(spareLocal);
         this.spareHomeSet = !this.spare.visible;
      }

      float goal = FirstToThirdConfig.reloadPouch() && type.isReloadingTactical() ? 1.0F : 0.0F;
      this.tactical = this.tactical + Math.max(-dt * 4.0F, Math.min(dt * 4.0F, goal - this.tactical));
      float distance = this.homeSet ? local.distance(this.home) : 0.0F;
      float spareDistance = this.spareHomeSet ? spareLocal.distance(this.spareHome) : 0.0F;
      float weight = this.tactical * smoothstep(0.52F, 0.8F, distance);
      float handToSpare = this.spare == null ? 0.0F : spareLocal.distance(position(this.toHand));
      this.spareStowed = this.spare != null && this.spare.visible && spareDistance > 0.3F && handToSpare > 0.35F;
      if (!(weight <= 0.0F)) {
         Matrix4f handPose = new Matrix4f(renderPose).mul(chain(this.toHand));
         Vector3f delta = this.rig.pouch().sub(this.rig.grip(handPose, HumanoidArm.LEFT));
         if (Float.isFinite(delta.lengthSquared())) {
            this.handShift.set(delta).mul(weight);
            this.spareShift.set(delta).mul(weight * smoothstep(0.05F, 0.2F, spareDistance));
            this.rig.pouchHold(weight);
         }
      }
   }

   public void shiftHand(Matrix4f gripPose) {
      if (this.handShift.lengthSquared() > 1.0E-10F) {
         gripPose.set(this.rig.shift(this.handShift).mul(gripPose));
      }
   }

   private void wrap(FunctionalBedrockPart part, Vector3f shift) {
      Function<BedrockPart, IFunctionalRenderer> previous = part.functionalRenderer;
      part.functionalRenderer = self -> {
         final IFunctionalRenderer inner = previous == null ? null : previous.apply(self);
         return new IFunctionalRenderer() {
            public void render(PoseStack pose, VertexConsumer consumer, ItemDisplayContext context, int light, int overlay) {
               this.render(pose, consumer, context, light, overlay, null);
            }

            public void render(PoseStack pose, VertexConsumer consumer, ItemDisplayContext context, int light, int overlay, MultiBufferSource buffers) {
               if (shift != PouchReload.this.spareShift || !PouchReload.this.spareStowed) {
                  pose.pushPose();
                  if (shift.lengthSquared() > 1.0E-10F) {
                     Matrix4f moved = PouchReload.this.rig.shift(shift).mul(pose.last().pose());
                     pose.last().pose().set(moved);
                  }

                  if (inner != null) {
                     if (buffers != null) {
                        inner.render(pose, consumer, context, light, overlay, buffers);
                     } else {
                        inner.render(pose, consumer, context, light, overlay);
                     }
                  } else if (self.visible) {
                     self.compile(pose.last(), consumer, light, overlay, 1.0F, 1.0F, 1.0F, 1.0F);
                     ObjectListIterator var9 = self.children.iterator();

                     while (var9.hasNext()) {
                        BedrockPart child = (BedrockPart)var9.next();
                        child.render(pose, context, consumer, light, overlay, 1.0F, 1.0F, 1.0F, 1.0F, buffers);
                     }
                  }

                  pose.popPose();
               }
            }
         };
      };
   }

   private static Matrix4f chain(List<BedrockPart> path) {
      PoseStack stack = new PoseStack();

      for (BedrockPart part : path) {
         part.translateAndRotateAndScale(stack);
      }

      return new Matrix4f(stack.last().pose());
   }

   private static Vector3f position(List<BedrockPart> path) {
      return chain(path).getTranslation(new Vector3f());
   }

   private static boolean contains(BedrockPart root, BedrockPart target) {
      if (root == target) {
         return true;
      } else {
         ObjectListIterator var2 = root.children.iterator();

         while (var2.hasNext()) {
            BedrockPart child = (BedrockPart)var2.next();
            if (contains(child, target)) {
               return true;
            }
         }

         return false;
      }
   }

   private static boolean holdsMag(BedrockPart root) {
      if (root.name != null && root.name.toLowerCase(Locale.ROOT).contains("mag")) {
         return true;
      } else {
         ObjectListIterator var1 = root.children.iterator();

         while (var1.hasNext()) {
            BedrockPart child = (BedrockPart)var1.next();
            if (holdsMag(child)) {
               return true;
            }
         }

         return false;
      }
   }

   private static float smoothstep(float from, float to, float value) {
      float t = Math.max(0.0F, Math.min(1.0F, (value - from) / (to - from)));
      return t * t * (3.0F - 2.0F * t);
   }
}
