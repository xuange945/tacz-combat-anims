package com.raiiiden.taczfirsttothird.client.pose;

import com.raiiiden.taczfirsttothird.pose.BoneState;
import com.tacz.guns.client.model.bedrock.BedrockPart;
import org.joml.Quaternionf;

public final class BonePart {
   private BonePart() {
   }

   public static BoneState read(BedrockPart part) {
      Quaternionf extra = part.additionalQuaternion;
      float[] v = new float[]{
         part.x,
         part.y,
         part.z,
         part.xRot,
         part.yRot,
         part.zRot,
         part.offsetX,
         part.offsetY,
         part.offsetZ,
         extra.x,
         extra.y,
         extra.z,
         extra.w,
         part.xScale,
         part.yScale,
         part.zScale
      };
      return new BoneState(v, part.visible);
   }

   public static void write(BoneState state, BedrockPart part) {
      part.x = state.get(0);
      part.y = state.get(1);
      part.z = state.get(2);
      part.xRot = state.get(3);
      part.yRot = state.get(4);
      part.zRot = state.get(5);
      part.offsetX = state.get(6);
      part.offsetY = state.get(7);
      part.offsetZ = state.get(8);
      part.additionalQuaternion.set(state.get(9), state.get(10), state.get(11), state.get(12));
      part.xScale = state.get(13);
      part.yScale = state.get(14);
      part.zScale = state.get(15);
      part.visible = state.visible();
   }
}
