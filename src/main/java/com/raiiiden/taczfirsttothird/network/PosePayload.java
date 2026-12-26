package com.raiiiden.taczfirsttothird.network;

import com.raiiiden.taczfirsttothird.pose.GunPose;
import net.minecraft.network.FriendlyByteBuf;

public record PosePayload(int playerId, GunPose pose) {
   public void encode(FriendlyByteBuf buf) {
      buf.writeVarInt(this.playerId);
      this.pose.encode(buf);
   }

   public static PosePayload decode(FriendlyByteBuf buf) {
      int id = buf.readVarInt();
      return new PosePayload(id, GunPose.decode(buf));
   }
}
