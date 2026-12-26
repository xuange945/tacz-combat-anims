package com.raiiiden.taczfirsttothird.client.pose;

import com.raiiiden.taczfirsttothird.client.render.GunReplay;
import com.raiiiden.taczfirsttothird.compat.EmfCompat;
import com.raiiiden.taczfirsttothird.mixin.client.BedrockModelAccessor;
import com.raiiiden.taczfirsttothird.network.FirstToThirdNetwork;
import com.raiiiden.taczfirsttothird.network.PosePayload;
import com.raiiiden.taczfirsttothird.pose.BoneState;
import com.raiiiden.taczfirsttothird.pose.GunPose;
import com.raiiiden.taczfirsttothird.pose.PoseHistory;
import com.tacz.guns.client.model.BedrockAnimatedModel;
import com.tacz.guns.client.model.bedrock.ModelRendererWrapper;
import java.util.HashMap;
import java.util.Map;
import java.util.Map.Entry;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod.EventBusSubscriber;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent.LoggingOut;
import net.minecraftforge.event.TickEvent;

@EventBusSubscriber(
   modid = "tacz_combat_anims",
   value = {Dist.CLIENT},
   bus = EventBusSubscriber.Bus.FORGE
)
public final class PoseTracker {
   private static final long LOCAL_STALE_NANOS = 600000000L;
   private static final long UPLOAD_EVERY_NANOS = 100000000L;
   private static final Map<Integer, PoseHistory> REMOTE = new HashMap<>();
   private static GunPose local;
   private static long localAt;
   private static long uploadedAt;
   private static boolean capturing;

   private PoseTracker() {
   }

   public static void clear() {
      EmfCompat.clear();
      local = null;
      localAt = 0L;
      uploadedAt = 0L;
      REMOTE.clear();
      GunReplay.clear();
   }

   @SubscribeEvent
   public static void onClientTick(TickEvent.ClientTickEvent event) {
      if (event.phase != TickEvent.Phase.END) {
         return;
      }
      Minecraft client = Minecraft.getInstance();
      if (client.level == null) {
         clear();
      } else {
         showFirstPersonArms(client);
         long now = System.nanoTime();
         REMOTE.entrySet().removeIf(e -> client.level.getEntity(e.getKey()) == null || !e.getValue().fresh(now));
         GunReplay.prune(client);
      }
   }

   @SubscribeEvent
   public static void onLoggingOut(LoggingOut event) {
      clear();
   }

   private static void showFirstPersonArms(Minecraft client) {
      if (client.player != null && client.options.getCameraType().isFirstPerson()) {
         if (client.getEntityRenderDispatcher().getRenderer(client.player) instanceof PlayerRenderer renderer) {
            PlayerModel<?> model = (PlayerModel<?>)renderer.getModel();
            model.leftArm.visible = true;
            model.rightArm.visible = true;
            model.leftSleeve.visible = true;
            model.rightSleeve.visible = true;
         }
      }
   }

   public static GunPose frame(Player player) {
      EmfCompat.initialize();
      long now = System.nanoTime();
      boolean self = player == Minecraft.getInstance().player;
      GunPose pose;
      if (self) {
         pose = now - localAt < 600000000L ? local : null;
      } else {
         PoseHistory history = REMOTE.get(player.getId());
         pose = history != null && history.fresh(now) ? history.at(now) : null;
      }

      String held = HeldItem.id(player.getMainHandItem());
      GunPose result = pose != null && pose.gun().equals(held) ? pose : null;
      EmfCompat.recordFrame(player.getUUID(), result);
      return result;
   }

   public static void receive(int playerId, GunPose pose) {
      Minecraft client = Minecraft.getInstance();
      if (client.level != null && client.player != null && playerId != client.player.getId()) {
         if (client.level.getEntity(playerId) instanceof Player) {
            REMOTE.computeIfAbsent(playerId, id -> new PoseHistory()).add(pose, System.nanoTime());
         }
      }
   }

   public static void capture(BedrockAnimatedModel model) {
      if (!capturing && model != null) {
         Minecraft client = Minecraft.getInstance();
         LocalPlayer player = client.player;
         if (player != null) {
            if (client.isWindowActive()) {
               ItemStack stack = player.getMainHandItem();
               String held = HeldItem.id(stack);
               if (held == null) {
                  local = null;
               } else if (HeldItem.model(stack) == model) {
                  capturing = true;

                  try {
                     Map<String, ModelRendererWrapper> parts = ((BedrockModelAccessor)model).taczfirsttothird$getModelMap();
                     if (!parts.isEmpty() && parts.size() <= 256) {
                        Map<String, BoneState> bones = new HashMap<>();

                        for (Entry<String, ModelRendererWrapper> entry : parts.entrySet()) {
                           try {
                              bones.put(entry.getKey(), BonePart.read(entry.getValue().getModelRenderer()));
                           } catch (IllegalArgumentException var14) {
                           }
                        }

                        local = new GunPose(held, bones);
                        localAt = System.nanoTime();
                        if (localAt - uploadedAt >= 100000000L && FirstToThirdNetwork.upload(player.connection, new PosePayload(player.getId(), local))) {
                           uploadedAt = localAt;
                        }

                        return;
                     }

                     local = null;
                  } catch (Throwable var15) {
                     local = null;
                     return;
                  } finally {
                     capturing = false;
                  }
               }
            }
         }
      }
   }
}
