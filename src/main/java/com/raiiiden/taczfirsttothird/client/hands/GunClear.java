package com.raiiiden.taczfirsttothird.client.hands;

import com.mojang.blaze3d.vertex.PoseStack;
import com.raiiiden.taczfirsttothird.config.FirstToThirdConfig;
import com.tacz.guns.client.model.bedrock.BedrockCube;
import com.tacz.guns.client.model.bedrock.BedrockCubeBox;
import com.tacz.guns.client.model.bedrock.BedrockCubePerFace;
import com.tacz.guns.client.model.bedrock.BedrockModel;
import com.tacz.guns.client.model.bedrock.BedrockPart;
import it.unimi.dsi.fastutil.objects.ObjectListIterator;
import net.minecraft.client.model.geom.ModelPart;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

public final class GunClear {
   private static final float HALF_WIDTH = 4.0F;
   private static final float HEIGHT = 12.0F;
   private static final float HALF_DEPTH = 2.0F;

   private GunClear() {
   }

   public static Vector3f push(Matrix4f gun, BedrockModel model, ModelPart body) {
      float gap = FirstToThirdConfig.gunTorsoClear();
      if (!(gap < 0.0F) && gun != null && model != null && model.getShouldRender() != null) {
         Vector3f origin = body == null ? new Vector3f() : new Vector3f(body.x, body.y, body.z);
         Quaternionf turn = body == null ? new Quaternionf() : new Quaternionf().rotationZYX(body.zRot, body.yRot, body.xRot);
         Matrix4f toTorso = new Matrix4f().rotation(new Quaternionf(turn).invert()).translate(new Vector3f(origin).negate()).scale(16.0F).mul(gun);
         GunClear.Depth depth = new GunClear.Depth(-2.0F - gap * 16.0F);
         PoseStack pose = new PoseStack();
         pose.last().pose().set(toTorso);

         for (BedrockPart part : model.getShouldRender()) {
            walk(part, pose, depth);
         }

         return depth.max > 0.001F && Float.isFinite(depth.max) ? turn.transform(new Vector3f(0.0F, 0.0F, -depth.max / 16.0F)) : null;
      } else {
         return null;
      }
   }

   private static void walk(BedrockPart part, PoseStack pose, GunClear.Depth depth) {
      if (part != null && part.visible) {
         pose.pushPose();

         try {
            part.translateAndRotateAndScale(pose);
            Matrix4f at = pose.last().pose();
            ObjectListIterator var4 = part.cubes.iterator();

            while (var4.hasNext()) {
               BedrockCube cube = (BedrockCube)var4.next();
               if (cube instanceof BedrockCubeBox box) {
                  depth.cube(at, box.minX, box.minY, box.minZ, box.maxX, box.maxY, box.maxZ);
               } else if (cube instanceof BedrockCubePerFace face) {
                  depth.cube(at, face.minX, face.minY, face.minZ, face.maxX, face.maxY, face.maxZ);
               }
            }

            var4 = part.children.iterator();

            while (var4.hasNext()) {
               BedrockPart child = (BedrockPart)var4.next();
               walk(child, pose, depth);
            }
         } finally {
            pose.popPose();
         }
      }
   }

   private static final class Depth {
      private final float front;
      private final Vector3f[] corners = new Vector3f[8];
      private float max;

      Depth(float front) {
         this.front = front;

         for (int i = 0; i < 8; i++) {
            this.corners[i] = new Vector3f();
         }
      }

      void cube(Matrix4f at, float minX, float minY, float minZ, float maxX, float maxY, float maxZ) {
         for (int i = 0; i < 8; i++) {
            at.transformPosition(this.corners[i].set((i & 1) == 0 ? minX : maxX, (i & 2) == 0 ? minY : maxY, (i & 4) == 0 ? minZ : maxZ).div(16.0F));
         }

         for (int i = 0; i < 8; i++) {
            for (int bit = 1; bit < 8; bit <<= 1) {
               if ((i & bit) == 0) {
                  this.edge(this.corners[i], this.corners[i | bit]);
               }
            }
         }
      }

      private void edge(Vector3f a, Vector3f b) {
         float[] t = new float[]{0.0F, 1.0F};
         if (clip(a.x, b.x, -4.0F, 4.0F, t) && clip(a.y, b.y, 0.0F, 12.0F, t) && clip(a.z, b.z, this.front, 2.0F, t)) {
            float dz = b.z - a.z;
            float z = Math.max(a.z + dz * t[0], a.z + dz * t[1]);
            this.max = Math.max(this.max, z - this.front);
         }
      }

      private static boolean clip(float from, float to, float lo, float hi, float[] t) {
         float d = to - from;
         if (!(Math.abs(d) < 1.0E-6F)) {
            float t0 = (lo - from) / d;
            float t1 = (hi - from) / d;
            if (t0 > t1) {
               float swap = t0;
               t0 = t1;
               t1 = swap;
            }

            t[0] = Math.max(t[0], t0);
            t[1] = Math.min(t[1], t1);
            return t[0] <= t[1];
         } else {
            return from >= lo && from <= hi;
         }
      }
   }
}
