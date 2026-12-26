package com.raiiiden.taczfirsttothird.client.anim;

import com.mojang.blaze3d.vertex.PoseStack;
import com.tacz.guns.client.model.BedrockAnimatedModel;
import com.tacz.guns.client.model.BedrockGunModel;
import com.tacz.guns.client.model.bedrock.BedrockPart;
import com.tacz.guns.client.renderer.item.AnimateGeoItemRenderer;
import com.tacz.guns.util.math.MathUtil;
import java.util.List;
import org.joml.Matrix4f;

public final class SightAnchor {
   private static final float VIEW_DROP = 1.5F;

   private SightAnchor() {
   }

   public static void apply(PoseStack pose, BedrockAnimatedModel model, float aim) {
      pose.translate(0.0F, 1.5F, 0.0F);
      pose.last().pose().mul(anchor(model, aim));
      pose.translate(0.0F, -1.5F, 0.0F);
   }

   private static Matrix4f anchor(BedrockAnimatedModel model, float aim) {
      Matrix4f hip = AnimateGeoItemRenderer.getPositioningNodeInverse(model.getIdleSightPath());
      float t = Float.isFinite(aim) ? Math.min(1.0F, aim) : 0.0F;
      List<BedrockPart> sight = t > 0.001F ? aimedSight(model) : null;
      if (sight == null) {
         return hip;
      } else {
         Matrix4f out = new Matrix4f(hip);
         MathUtil.applyMatrixLerp(hip, AnimateGeoItemRenderer.getPositioningNodeInverse(sight), out, t);
         return out;
      }
   }

   private static List<BedrockPart> aimedSight(BedrockAnimatedModel model) {
      if (!(model instanceof BedrockGunModel gun)) {
         return null;
      } else {
         List<BedrockPart> path = gun.getIronSightPath();
         if (path == null || path.isEmpty()) {
            path = gun.getScopePosPath();
         }

         return path != null && !path.isEmpty() ? path : null;
      }
   }
}
