package com.raiiiden.taczfirsttothird.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.logging.LogUtils;
import com.mojang.math.Axis;
import com.raiiiden.taczfirsttothird.client.anim.AimTracker;
import com.raiiiden.taczfirsttothird.client.anim.BodyFollow;
import com.raiiiden.taczfirsttothird.client.anim.BodyTurn;
import com.raiiiden.taczfirsttothird.client.anim.ProneCorrection;
import com.raiiiden.taczfirsttothird.client.anim.SightAnchor;
import com.raiiiden.taczfirsttothird.client.hands.GunClear;
import com.raiiiden.taczfirsttothird.client.hands.HandRig;
import com.raiiiden.taczfirsttothird.client.hands.PouchReload;
import com.raiiiden.taczfirsttothird.client.pose.BonePart;
import com.raiiiden.taczfirsttothird.client.pose.HeldItem;
import com.raiiiden.taczfirsttothird.client.pose.PoseTracker;
import com.raiiiden.taczfirsttothird.compat.EjectCompat;
import com.raiiiden.taczfirsttothird.compat.EmfCompat;
import com.raiiiden.taczfirsttothird.compat.LrTacticalCompat;
import com.raiiiden.taczfirsttothird.compat.PlayerAnimatorCompat;
import com.raiiiden.taczfirsttothird.config.FirstToThirdConfig;
import com.raiiiden.taczfirsttothird.mixin.client.BedrockModelAccessor;
import com.raiiiden.taczfirsttothird.mixin.client.GunDisplayInstanceAccessor;
import com.raiiiden.taczfirsttothird.pose.BoneState;
import com.raiiiden.taczfirsttothird.pose.GunPose;
import com.tacz.guns.api.TimelessAPI;
import com.tacz.guns.client.model.BedrockAnimatedModel;
import com.tacz.guns.client.model.BedrockGunModel;
import com.tacz.guns.client.model.FunctionalBedrockPart;
import com.tacz.guns.client.model.IFunctionalRenderer;
import com.tacz.guns.client.model.bedrock.BedrockPart;
import com.tacz.guns.client.model.bedrock.ModelRendererWrapper;
import com.tacz.guns.client.model.functional.ShellRender;
import com.tacz.guns.client.particle.ThirdPersonMuzzleParticleManager;
import com.tacz.guns.client.renderer.item.AnimateGeoItemRenderer;
import com.tacz.guns.client.renderer.item.GunItemRendererWrapper;
import com.tacz.guns.client.resource.GunDisplayInstance;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.slf4j.Logger;

public final class GunReplay {
   private static final Vector3f MELEE_SLACK = new Vector3f(0.0F, 0.25F, 0.0F);
   private static final Logger LOGGER = LogUtils.getLogger();
   private static final int MAX_REPORTS = 16;
   private static final Map<UUID, GunReplay.Replay> REPLAYS = new HashMap<>();
   private static final Map<UUID, GunReplay.Solve> SOLVED = new HashMap<>();
   private static final Set<String> REPORTED = new HashSet<>();
   private static GunReplay.Awaiting awaiting;

   private GunReplay() {
   }

   public static void clear() {
      REPLAYS.clear();
      SOLVED.clear();
      awaiting = null;
      AimTracker.clear();
      EjectCompat.clear();
   }

   public static void prune(Minecraft client) {
      if (client.level == null) {
         REPLAYS.clear();
      } else {
         REPLAYS.keySet().removeIf(id -> client.level.getPlayerByUUID(id) == null);
      }

      SOLVED.clear();
      awaiting = null;
      EjectCompat.prune(client);
      PlayerBodyRender.reset();
      BodyTurn.reset();
   }

   public static void layArms(Player player, PlayerModel<?> model, PoseStack pose, float partialTick) {
      if (player != null && model != null && !SOLVED.containsKey(player.getUUID())) {
         if (EmfCompat.armHook() && EmfCompat.isAnimatedByEmf(model)) {
            if (awaiting == null || awaiting.player() != player) {
               awaiting = new GunReplay.Awaiting(player, model, new Matrix4f(pose.last().pose()), partialTick);
            }
         } else {
            lay(player, model, pose.last().pose(), partialTick);
         }
      }
   }

   private static void lay(Player player, PlayerModel<?> model, Matrix4f root, float partialTick) {
      try {
         GunReplay.Solve solve = solve(player, model, root, partialTick);
         if (solve != null) {
            SOLVED.put(player.getUUID(), solve);
         }
      } catch (Throwable var5) {
         report(var5);
      }
   }

   public static boolean awaitingEmf() {
      return awaiting != null;
   }

   public static void afterEmfAnimation(Object body) {
      GunReplay.Awaiting waiting = awaiting;
      if (waiting != null && body != null && waiting.model().body == body) {
         awaiting = null;
         if (!SOLVED.containsKey(waiting.player().getUUID())) {
            lay(waiting.player(), waiting.model(), waiting.root(), waiting.partialTick());
         }
      }
   }

   public static void endRender(Player player) {
      if (player != null) {
         SOLVED.remove(player.getUUID());
         if (awaiting != null && awaiting.player() == player) {
            awaiting = null;
         }
      }
   }

   private static GunReplay.Replay replay(Player player) {
      ItemStack stack = player.getMainHandItem();
      if (!HeldItem.isGun(stack)) {
         return borrowed(player, stack);
      } else {
         GunDisplayInstance source = (GunDisplayInstance)TimelessAPI.getGunDisplay(stack).orElse(null);
         if (source == null) {
            return null;
         } else {
            GunReplay.Replay cached = REPLAYS.get(player.getUUID());
            if (cached != null && cached.source() == source) {
               return cached;
            } else {
               GunDisplayInstance display;
               try {
                  GunDisplayInstanceAccessor accessor = (GunDisplayInstanceAccessor)source;
                  display = GunDisplayInstance.create(accessor.taczfirsttothird$getDisplayId(), accessor.taczfirsttothird$getDisplay());
               } catch (RuntimeException var10) {
                  return null;
               }

               BedrockGunModel model = display.getGunModel();
               if (model == null) {
                  return null;
               } else {
                  String left = GripBones.find(model, HumanoidArm.LEFT);
                  String right = GripBones.find(model, HumanoidArm.RIGHT);
                  if (model.getNode(left) != null && model.getNode(right) != null) {
                     model.setFunctionalRenderer(left, part -> GunReplay::skip);
                     model.setFunctionalRenderer(right, part -> GunReplay::skip);
                     HandRig rig = new HandRig();
                     GunReplay.Replay made = new GunReplay.Replay(
                        source,
                        model,
                        display.getModelTexture(),
                        false,
                        left,
                        right,
                        rig,
                        PouchReload.install(model, left, right, rig),
                        EjectCompat.install(model, display.getShellEjection()),
                        carry(source)
                     );
                     REPLAYS.put(player.getUUID(), made);
                     return made;
                  } else {
                     return null;
                  }
               }
            }
         }
      }
   }

   private static HandRig.Carry carry(GunDisplayInstance display) {
      ResourceLocation animation = display.getPlayerAnimator3rd();
      String path = animation == null ? "" : animation.getPath();
      if (path.contains("minigun")) {
         return HandRig.Carry.NONE;
      } else {
         return path.contains("pistol") ? HandRig.Carry.PISTOL : HandRig.Carry.RIFLE;
      }
   }

   private static GunReplay.Replay borrowed(Player player, ItemStack stack) {
      AnimateGeoItemRenderer<?, ?> renderer = HeldItem.renderer(stack);
      BedrockAnimatedModel model = renderer == null ? null : renderer.getModel(stack);
      ResourceLocation texture = renderer == null ? null : renderer.getTextureLocation(stack);
      if (model != null && texture != null) {
         GunReplay.Replay cached = REPLAYS.get(player.getUUID());
         if (cached != null && cached.source() == model && cached.texture().equals(texture)) {
            return cached;
         } else {
            String left = GripBones.find(model, HumanoidArm.LEFT);
            String right = GripBones.find(model, HumanoidArm.RIGHT);
            if (node(model, left) instanceof FunctionalBedrockPart && node(model, right) instanceof FunctionalBedrockPart) {
               GunReplay.Replay made = new GunReplay.Replay(model, model, texture, true, left, right, new HandRig(), null, null, HandRig.Carry.ITEM);
               REPLAYS.put(player.getUUID(), made);
               return made;
            } else {
               return null;
            }
         }
      } else {
         return null;
      }
   }

   private static void skip(PoseStack pose, VertexConsumer consumer, ItemDisplayContext context, int light, int overlay) {
   }

   private static BedrockPart node(BedrockAnimatedModel model, String name) {
      ModelRendererWrapper wrapper = ((BedrockModelAccessor)model).taczfirsttothird$getModelMap().get(name);
      return wrapper == null ? null : wrapper.getModelRenderer();
   }

   private static GunReplay.Solve solve(Player player, PlayerModel<?> body, Matrix4f root, float partialTick) {
      GunPose frame = PoseTracker.frame(player);
      if (frame == null) {
         return null;
      } else {
         GunReplay.Replay replay = replay(player);
         if (replay == null) {
            return null;
         } else {
            BedrockAnimatedModel model = replay.model();
            HandRig rig = replay.rig();
            boolean fromTorso = PlayerAnimatorCompat.animated(player);
            Vector3f drop = fromTorso ? BodyFollow.torsoDrop(body) : BodyFollow.crouchDrop(body);
            float aim = replay.shared() ? 0.0F : AimTracker.progress(player);
            rig.body(BodyFollow.matrix(body, drop, fromTorso, player));
            rig.aim(aim);
            rig.roll(BodyFollow.gunRoll(body, player));
            rig.shoulders(body);
            rig.root(root);
            Map<String, BoneState> rest = replay.shared() ? snapshot(model) : null;

            GunReplay.Solve var21;
            try {
               pose(replay, frame);
               PoseStack pose = new PoseStack();
               pose.last().pose().set(root);
               BodyFollow.applyGunBody(pose, body, drop, fromTorso, player);
               place(pose, frame.gun());
               float sprint = rig.sprint(player, aim);
               toHead(pose, player, partialTick, 1.0F - sprint);
               SightAnchor.apply(pose, model, FirstToThirdConfig.aimAnchor() ? aim : 0.0F);
               Matrix4f gun = pose.last().pose();
               Matrix4f prone = ProneCorrection.correction(player, partialTick, root);
               if (prone != null) {
                  gun.mulLocal(prone);
               }

               if (LrTacticalCompat.melee(frame.gun())) {
                  gun.set(rig.shift(MELEE_SLACK).mul(gun));
               }

               Matrix4f carryGrip = grip(replay, gun, player.getMainArm());
               rig.carry(gun, sprint, replay.carry(), carryGrip, restGrip(replay, gun, carryGrip), player.getMainArm());
               rig.offsetGun(gun);
               Vector3f clear = GunClear.push(new Matrix4f(root).invert().mul(gun), model, body == null ? null : body.body);
               if (clear != null) {
                  gun.set(rig.shift(clear).mul(gun));
               }

               if (replay.pouch() != null) {
                  replay.pouch().update(gun, player);
               }

               HumanoidArm main = player.getMainArm();
               Matrix4f mainGrip = grip(replay, gun, main);
               if (mainGrip != null) {
                  rig.arm(mainGrip, restGrip(replay, gun, mainGrip), player, main, body);
               }

               rig.clampToHand(gun);
               Matrix4f offGrip = grip(replay, gun, main.getOpposite());
               if (offGrip != null) {
                  rig.arm(offGrip, restGrip(replay, gun, offGrip), player, main.getOpposite(), body);
               }

               if (body != null && PlayerAnimatorCompat.animated(player)) {
                  PlayerAnimatorCompat.unbend(body.leftArm, body.leftSleeve, body.rightArm, body.rightSleeve);
               }

               var21 = new GunReplay.Solve(replay, frame, new Matrix4f(root).invert().mul(gun));
            } finally {
               if (rest != null) {
                  restore(model, rest);
               }
            }

            return var21;
         }
      }
   }

   private static Matrix4f grip(GunReplay.Replay replay, Matrix4f gun, HumanoidArm side) {
      BedrockPart grip = node(replay.model(), side == HumanoidArm.LEFT ? replay.left() : replay.right());
      if (grip == null) {
         return null;
      } else {
         List<BedrockPart> path = new ArrayList<>();

         for (BedrockPart part = grip; part != null; part = part.getParent()) {
            path.add(0, part);
         }

         PoseStack pose = new PoseStack();
         pose.last().pose().set(gun);

         for (BedrockPart part : path) {
            part.translateAndRotateAndScale(pose);
         }

         Matrix4f out = new Matrix4f(pose.last().pose());
         if (side == HumanoidArm.LEFT && replay.pouch() != null) {
            replay.pouch().shiftHand(out);
         }

         return out;
      }
   }

   private static Matrix4f restGrip(GunReplay.Replay replay, Matrix4f gun, Matrix4f gripPose) {
      if (gripPose == null) {
         return null;
      } else {
         List<BedrockPart> left = path(node(replay.model(), replay.left()));
         List<BedrockPart> right = path(node(replay.model(), replay.right()));
         List<BedrockPart> chain;
         if (!left.isEmpty() && !right.isEmpty()) {
            int shared = 0;

            while (shared < Math.min(left.size(), right.size()) && left.get(shared) == right.get(shared)) {
               shared++;
            }

            chain = left.subList(0, shared);
         } else {
            chain = left.isEmpty() ? right : left;
            chain = chain.subList(0, Math.max(chain.size() - 1, 0));
         }

         Quaternionf rest = new Quaternionf();
         Quaternionf animated = new Quaternionf();

         for (BedrockPart part : chain) {
            rest.rotateZ(part.zRot).rotateY(part.yRot).rotateX(part.xRot);
            animated.rotateZ(part.zRot).rotateY(part.yRot).rotateX(part.xRot).mul(part.additionalQuaternion);
         }

         Quaternionf undo = rest.mul(animated.invert());
         return new Matrix4f(gun).rotate(undo).mul(new Matrix4f(gun).invert()).mul(gripPose);
      }
   }

   private static List<BedrockPart> path(BedrockPart bone) {
      List<BedrockPart> path = new ArrayList<>();

      for (BedrockPart part = bone; part != null; part = part.getParent()) {
         path.add(0, part);
      }

      return path;
   }

   public static boolean submit(Player player, PoseStack pose, MultiBufferSource buffers, int light, float partialTick) {
      try {
         Matrix4f root = new Matrix4f(pose.last().pose());
         GunReplay.Solve solve = SOLVED.get(player.getUUID());
         if (solve == null && awaiting != null && awaiting.player() == player) {
            GunReplay.Awaiting waiting = awaiting;
            awaiting = null;
            lay(player, waiting.model(), waiting.root(), waiting.partialTick());
            solve = SOLVED.get(player.getUUID());
         }

         if (solve == null) {
            solve = solve(player, null, root, partialTick);
            if (solve == null) {
               return false;
            }
         }

         GunReplay.Replay replay = solve.replay();
         Matrix4f gun = new Matrix4f(root).mul(solve.gun());
         replay.rig().root(root);
         if (replay.drops() != null) {
            replay.drops().capture(player, gun);
         }

         PoseStack at = new PoseStack();
         at.last().pose().set(gun);
         at.last().normal().set(normal(gun));
         Map<String, BoneState> rest = replay.shared() ? snapshot(replay.model()) : null;
         ThirdPersonMuzzleParticleManager.currentEntity = player;
         ShellRender.isSelf = player == Minecraft.getInstance().player && !EjectCompat.LOADED;

         try {
            pose(replay, solve.frame());
            RenderType type = RenderType.entityTranslucent(replay.texture());
            if (replay.shared()) {
               drawBorrowed(replay, at, buffers, light, type);
            } else {
               BedrockGunModel model = (BedrockGunModel)replay.model();
               model.render(at, player.getMainHandItem(), ItemDisplayContext.THIRD_PERSON_RIGHT_HAND, type, light, OverlayTexture.NO_OVERLAY, buffers);
               GunItemRendererWrapper.captureThirdPersonMuzzle(at, model);
            }
         } finally {
            ThirdPersonMuzzleParticleManager.currentEntity = null;
            ShellRender.isSelf = false;
            if (rest != null) {
               restore(replay.model(), rest);
            }
         }

         return true;
      } catch (Throwable var17) {
         report(var17);
         return false;
      }
   }

   public static void popShell(GunDisplayInstance source, int index) {
      Player player = Minecraft.getInstance().player;
      if (!EjectCompat.LOADED && player != null && source != null && source.getShellEjection() != null) {
         GunReplay.Replay replay = REPLAYS.get(player.getUUID());
         if (replay != null && replay.source() == source && replay.model() instanceof BedrockGunModel model) {
            ShellRender shell = model.getShellRender(index);
            if (shell != null) {
               shell.addShell(source.getShellEjection().getRandomVelocity());
            }
         }
      }
   }

   private static void report(Throwable t) {
      if (REPORTED.size() < 16 && REPORTED.add(t.toString())) {
         LOGGER.warn("Third-person gun replay failed, falling back to TaCZ's render", t);
      }
   }

   private static Matrix3f normal(Matrix4f pose) {
      Matrix3f linear = new Matrix3f();
      pose.get3x3(linear);
      float scale = (float)Math.cbrt((double)linear.determinant());
      return Float.isFinite(scale) && !(Math.abs(scale) < 1.0E-8F) ? linear.invert().transpose().scale(scale) : new Matrix3f();
   }

   private static void pose(GunReplay.Replay replay, GunPose frame) {
      BedrockAnimatedModel model = replay.model();
      if (!replay.shared()) {
         model.cleanAnimationTransform();
      }

      frame.bones().forEach((name, state) -> {
         BedrockPart part = model.getNode(name);
         if (part != null) {
            BonePart.write(state, part);
         }
      });
   }

   private static void place(PoseStack pose, String gun) {
      String id = gun == null ? "" : gun;
      pose.translate(FirstToThirdConfig.gunOffsetX(id), FirstToThirdConfig.gunOffsetY(id), FirstToThirdConfig.gunOffsetZ(id));
      float scale = FirstToThirdConfig.gunScale(id);
      pose.scale(scale, scale, scale);
   }

   private static void toHead(PoseStack pose, Player player, float partialTick, float pitchFollow) {
      float bodyYaw = Mth.rotLerp(partialTick, player.yBodyRotO, player.yBodyRot);
      float headYaw = Mth.rotLerp(partialTick, player.yHeadRotO, player.yHeadRot);
      float pitch = Mth.rotLerp(partialTick, player.xRotO, player.getXRot()) * pitchFollow;
      float maxDown = FirstToThirdConfig.gunPitchDown();
      if (maxDown >= 0.0F) {
         pitch = Math.min(pitch, maxDown);
      }

      Vector3f turn = PlayerAnimatorCompat.bodyRotation(player);
      if (turn != null) {
         pose.mulPose(Axis.XP.rotation(turn.x));
         pose.mulPose(Axis.YP.rotation(turn.y));
         pose.mulPose(Axis.ZP.rotation(-turn.z));
      }

      pose.mulPose(Axis.YP.rotationDegrees(headYaw - bodyYaw));
      pose.mulPose(Axis.XP.rotationDegrees(pitch));
      pose.scale(-1.0F, -1.0F, 1.0F);
      pose.translate(0.0F, 1.5F, 0.0F);
      pose.mulPose(Axis.ZP.rotationDegrees(180.0F));
   }

   private static Map<String, BoneState> snapshot(BedrockAnimatedModel model) {
      Map<String, BoneState> bones = new HashMap<>();
      ((BedrockModelAccessor)model).taczfirsttothird$getModelMap().forEach((name, wrapper) -> {
         try {
            bones.put(name, BonePart.read(wrapper.getModelRenderer()));
         } catch (IllegalArgumentException var4) {
         }
      });
      return bones;
   }

   private static void restore(BedrockAnimatedModel model, Map<String, BoneState> bones) {
      Map<String, ModelRendererWrapper> parts = ((BedrockModelAccessor)model).taczfirsttothird$getModelMap();
      bones.forEach((name, state) -> {
         ModelRendererWrapper wrapper = parts.get(name);
         if (wrapper != null) {
            BonePart.write(state, wrapper.getModelRenderer());
         }
      });
   }

   // $VF: Could not verify finally blocks. A semaphore variable has been added to preserve control flow.
   // Please report this to the Vineflower issue tracker, at https://github.com/Vineflower/vineflower/issues with a copy of the class file (if you have the rights to distribute it!)
   private static void drawBorrowed(GunReplay.Replay replay, PoseStack pose, MultiBufferSource buffers, int light, RenderType type) {
      BedrockAnimatedModel model = replay.model();
      List<FunctionalBedrockPart> grips = new ArrayList<>(2);
      List<Function<BedrockPart, IFunctionalRenderer>> owned = new ArrayList<>(2);
      boolean var17 = false /* VF: Semaphore variable */;

      try {
         var17 = true;

         for (String name : new String[]{replay.left(), replay.right()}) {
            if (node(model, name) instanceof FunctionalBedrockPart part) {
               grips.add(part);
               owned.add(part.functionalRenderer);
               part.functionalRenderer = self -> GunReplay::skip;
            }
         }

         model.render(pose, ItemDisplayContext.THIRD_PERSON_RIGHT_HAND, type, light, OverlayTexture.NO_OVERLAY, buffers);
         var17 = false;
      } finally {
         if (var17) {
            for (int i = 0; i < grips.size(); i++) {
               grips.get(i).functionalRenderer = owned.get(i);
            }
         }
      }

      for (int i = 0; i < grips.size(); i++) {
         grips.get(i).functionalRenderer = owned.get(i);
      }
   }

   private static record Awaiting(Player player, PlayerModel<?> model, Matrix4f root, float partialTick) {
   }

   private static record Replay(
      Object source,
      BedrockAnimatedModel model,
      ResourceLocation texture,
      boolean shared,
      String left,
      String right,
      HandRig rig,
      PouchReload pouch,
      EjectCompat drops,
      HandRig.Carry carry
   ) {
   }

   private static record Solve(GunReplay.Replay replay, GunPose frame, Matrix4f gun) {
   }
}
