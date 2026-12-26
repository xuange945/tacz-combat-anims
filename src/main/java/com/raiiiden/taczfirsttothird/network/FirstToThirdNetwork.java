package com.raiiiden.taczfirsttothird.network;

import com.raiiiden.taczfirsttothird.client.pose.PoseTracker;
import java.util.function.Supplier;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.fml.LogicalSide;
import net.minecraftforge.network.NetworkEvent;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.network.simple.SimpleChannel;

/** Forge 1.20.1 port of the reference mod's pose sync channel. */
public final class FirstToThirdNetwork {
   private static final String VERSION = "1";
   private static final double RANGE = 64.0;
   private static final ResourceLocation NAME = new ResourceLocation("tacz_combat_anims", "first_to_third_pose");
   private static final SimpleChannel CHANNEL = NetworkRegistry.newSimpleChannel(
      NAME, () -> VERSION, VERSION::equals, VERSION::equals);

   private FirstToThirdNetwork() {
   }

   public static void register() {
      CHANNEL.registerMessage(0, PosePayload.class,
         (payload, buf) -> payload.encode(buf),
         PosePayload::decode,
         FirstToThirdNetwork::handle);
   }

   public static boolean upload(ClientPacketListener listener, PosePayload payload) {
      if (listener != null && listener.getConnection() != null && CHANNEL.isRemotePresent(listener.getConnection())) {
         CHANNEL.sendToServer(payload);
         return true;
      }
      return false;
   }

   private static void handle(PosePayload payload, Supplier<NetworkEvent.Context> contextSupplier) {
      NetworkEvent.Context context = contextSupplier.get();
      context.setPacketHandled(true);
      if (context.getDirection().getReceptionSide() == LogicalSide.SERVER) {
         context.enqueueWork(() -> {
            ServerPlayer sender = context.getSender();
            if (sender != null) {
               relay(sender, new PosePayload(sender.getId(), payload.pose()));
            }
         });
      } else {
         context.enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT,
            () -> () -> PoseTracker.receive(payload.playerId(), payload.pose())));
      }
   }

   private static void relay(ServerPlayer sender, PosePayload payload) {
      double rangeSq = RANGE * RANGE;
      for (ServerPlayer viewer : sender.serverLevel().players()) {
         if (viewer != sender && viewer.distanceToSqr(sender) < rangeSq) {
            CHANNEL.send(PacketDistributor.PLAYER.with(() -> viewer), payload);
         }
      }
   }
}
