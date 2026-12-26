package com.raiiiden.taczfirsttothird.compat;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.tacz.guns.api.entity.IGunOperator;
import com.tacz.guns.client.model.BedrockGunModel;
import com.tacz.guns.client.model.FunctionalBedrockPart;
import com.tacz.guns.client.model.IFunctionalRenderer;
import com.tacz.guns.client.model.bedrock.BedrockCube;
import com.tacz.guns.client.model.bedrock.BedrockCubeBox;
import com.tacz.guns.client.model.bedrock.BedrockPart;
import com.tacz.guns.client.resource.pojo.display.gun.ShellEjection;
import it.unimi.dsi.fastutil.objects.ObjectListIterator;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.function.Predicate;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.fml.ModList;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

public final class EjectCompat {
   public static final boolean LOADED = ModList.get() != null && (ModList.get().isLoaded("taczeject") || ModList.get().isLoaded("taczammodrop"));
   private static final String[] MAGAZINES = new String[]{"magazine", "mag", "magazine_1", "mag_and_bullet", "clip", "mag_standard"};
   private static final long FRESH_NS = 250000000L;
   private static final long VELOCITY_WINDOW_NS = 80000000L;
   private static final long HISTORY_NS = 300000000L;
   private static final double THROW_SCALE = 0.5;
   private static final double MAX_THROW = 0.2;
   private static final Map<UUID, EjectCompat> ACTIVE = new HashMap<>();
   private final List<BedrockPart> magPath;
   private final Vector3f magCenter;
   private final List<BedrockPart> shellPath;
   private final Vector3f shellThrow;
   private final List<EjectCompat.Hideable> hideables = new ArrayList<>();
   private final ArrayDeque<EjectCompat.Sample> samples = new ArrayDeque<>();
   private EjectCompat.Sample last;

   private EjectCompat(List<BedrockPart> magPath, Vector3f magCenter, List<BedrockPart> shellPath, Vector3f shellThrow) {
      this.magPath = magPath;
      this.magCenter = magCenter;
      this.shellPath = shellPath;
      this.shellThrow = shellThrow;
   }

   public static EjectCompat install(BedrockGunModel model, ShellEjection ejection) {
      if (!LOADED) {
         return null;
      } else {
         BedrockPart mag = null;

         for (String name : MAGAZINES) {
            mag = model.getNode(name);
            if (mag != null) {
               break;
            }
         }

         BedrockPart shell = model.getNode("shell");
         if (shell == null) {
            shell = model.getNode("shell_0");
         }

         if (mag == null && shell == null) {
            return null;
         } else {
            Vector3f shellThrow = null;
            if (ejection != null) {
               Vector3f v = ejection.getInitialVelocity();
               shellThrow = new Vector3f(-v.x(), -v.y(), v.z());
               if (shellThrow.lengthSquared() < 1.0E-8F) {
                  shellThrow = null;
               }
            }

            EjectCompat compat = new EjectCompat(path(mag), mag == null ? new Vector3f() : center(mag), path(shell), shellThrow);
            if (mag != null) {
               compat.hideable(mag);
               BedrockPart extra = "magazine".equals(mag.name) ? model.getNode("additional_magazine") : null;
               if (extra != null) {
                  compat.hideable(extra);
               }
            }

            return compat;
         }
      }
   }

   public void capture(Player player, Matrix4f renderPose) {
      boolean reloading = IGunOperator.fromLivingEntity(player).getSynReloadState().getStateType().isReloading();
      long now = System.nanoTime();

      for (EjectCompat.Hideable h : this.hideables) {
         h.update(reloading, now);
      }

      if (RenderSystem.getProjectionMatrix().m33() == 0.0F) {
         Matrix4f toView = new Matrix4f(RenderSystem.getModelViewMatrix()).mul(renderPose);
         Camera camera = Minecraft.getInstance().gameRenderer.getMainCamera();
         Quaternionf viewToWorld = new Quaternionf()
            .rotationY((180.0F - camera.getYRot()) * (float) (Math.PI / 180.0))
            .rotateX(-camera.getXRot() * (float) (Math.PI / 180.0));
         Vec3 cam = camera.getPosition();
         Vec3 magazine = null;
         if (!this.magPath.isEmpty()) {
            magazine = world(new Matrix4f(toView).mul(chain(this.magPath)), this.magCenter, viewToWorld, cam);
         }

         Vec3 shell = null;
         Vector3f shellDirection = null;
         if (!this.shellPath.isEmpty()) {
            Matrix4f shellPose = new Matrix4f(toView).mul(chain(this.shellPath));
            shell = world(shellPose, new Vector3f(), viewToWorld, cam);
            if (this.shellThrow != null) {
               Vector3f direction = shellPose.transformDirection(new Vector3f(this.shellThrow));
               if (direction.lengthSquared() > 1.0E-10F && Float.isFinite(direction.lengthSquared())) {
                  shellDirection = viewToWorld.transform(direction.normalize());
               }
            }
         }

         if (this.last != null && now - this.last.ns < 2000000L) {
            this.samples.pollLast();
         }

         this.last = new EjectCompat.Sample(now, magazine, shell, shellDirection);
         this.samples.addLast(this.last);

         while (this.samples.size() > 2 && now - this.samples.peekFirst().ns > 300000000L) {
            this.samples.pollFirst();
         }

         ACTIVE.put(player.getUUID(), this);
      }
   }

   public static Vec3 magazine(Entity entity) {
      EjectCompat compat = fresh(entity);
      if (compat != null && compat.last.magazine != null) {
         long now = System.nanoTime();

         for (EjectCompat.Hideable h : compat.hideables) {
            h.release(now);
         }

         return compat.last.magazine;
      } else {
         return null;
      }
   }

   public static Vec3 magazineVelocity(Entity entity, RandomSource random) {
      EjectCompat compat = fresh(entity);
      if (compat != null && compat.last.magazine != null) {
         Vec3 own = motion(entity);
         EjectCompat.Sample before = compat.before(s -> s.magazine != null);
         if (before == null) {
            return own.add(0.0, -0.04, 0.0);
         } else {
            double ticks = (double)(compat.last.ns - before.ns) / 1.0E9 * 20.0;
            Vec3 moved = compat.last.magazine.subtract(before.magazine).scale(1.0 / ticks);
            Vec3 thrown = moved.subtract(own).scale(0.5);
            double length = thrown.length();
            if (length > 0.2) {
               thrown = thrown.scale(0.2 / length);
            }

            return own.add(thrown).add((random.nextDouble() - 0.5) * 0.01, -0.02, (random.nextDouble() - 0.5) * 0.01);
         }
      } else {
         return null;
      }
   }

   public static Vec3 casing(Entity entity) {
      EjectCompat compat = fresh(entity);
      return compat == null ? null : compat.last.shell;
   }

   public static Vec3 casingVelocity(Entity entity, RandomSource random) {
      EjectCompat compat = fresh(entity);
      if (compat != null && compat.last.shell != null && compat.last.shellDirection != null) {
         Vector3f direction = new Vector3f(compat.last.shellDirection)
            .add((random.nextFloat() - 0.5F) * 0.25F, (random.nextFloat() - 0.5F) * 0.25F, (random.nextFloat() - 0.5F) * 0.25F)
            .normalize();
         float speed = 0.06F + random.nextFloat() * 0.025F;
         return motion(entity).add((double)(direction.x * speed), (double)(direction.y * speed + 0.015F), (double)(direction.z * speed));
      } else {
         return null;
      }
   }

   public static void clear() {
      ACTIVE.clear();
   }

   public static void prune(Minecraft client) {
      if (client.level == null) {
         ACTIVE.clear();
      } else {
         ACTIVE.keySet().removeIf(id -> client.level.getPlayerByUUID(id) == null);
      }
   }

   private static EjectCompat fresh(Entity entity) {
      if (entity != null && entity.level().isClientSide()) {
         EjectCompat compat = ACTIVE.get(entity.getUUID());
         return compat != null && compat.last != null && System.nanoTime() - compat.last.ns < 250000000L ? compat : null;
      } else {
         return null;
      }
   }

   private static Vec3 motion(Entity entity) {
      Vec3 moved = new Vec3(entity.getX() - entity.xo, entity.getY() - entity.yo, entity.getZ() - entity.zo);
      return moved.lengthSqr() > 4.0 ? Vec3.ZERO : new Vec3(moved.x, Math.min(0.0, moved.y), moved.z);
   }

   private EjectCompat.Sample before(Predicate<EjectCompat.Sample> usable) {
      EjectCompat.Sample found = null;

      for (EjectCompat.Sample s : this.samples) {
         if (s == this.last || this.last.ns - s.ns < 4000000L) {
            break;
         }

         if (usable.test(s)) {
            found = s;
            if (this.last.ns - s.ns <= 80000000L) {
               break;
            }
         }
      }

      return found;
   }

   private static Vec3 world(Matrix4f toView, Vector3f local, Quaternionf viewToWorld, Vec3 cam) {
      Vector3f view = toView.transformPosition(new Vector3f(local));
      if (Float.isFinite(view.x) && Float.isFinite(view.y) && Float.isFinite(view.z) && !(view.lengthSquared() > 4096.0F)) {
         Vector3f offset = viewToWorld.transform(view);
         return new Vec3(cam.x + (double)offset.x, cam.y + (double)offset.y, cam.z + (double)offset.z);
      } else {
         return null;
      }
   }

   private void hideable(BedrockPart part) {
      if (part instanceof FunctionalBedrockPart functional) {
         EjectCompat.Hideable h = new EjectCompat.Hideable(path(part));
         this.hideables.add(h);
         h.wrap(functional);
      }
   }

   private static List<BedrockPart> path(BedrockPart part) {
      List<BedrockPart> path = new ArrayList<>();

      for (BedrockPart p = part; p != null; p = p.getParent()) {
         path.add(0, p);
      }

      return List.copyOf(path);
   }

   private static Vector3f center(BedrockPart part) {
      Vector3f sum = new Vector3f();
      float[] weight = new float[1];
      addCubes(part, new Vector3f(), sum, weight, 0);
      return weight[0] > 0.0F ? sum.div(weight[0]) : sum;
   }

   private static void addCubes(BedrockPart part, Vector3f offset, Vector3f sum, float[] weight, int depth) {
      ObjectListIterator var5 = part.cubes.iterator();

      while (var5.hasNext()) {
         BedrockCube cube = (BedrockCube)var5.next();
         if (cube instanceof BedrockCubeBox box) {
            float volume = Math.max(0.001F, (box.maxX - box.minX) * (box.maxY - box.minY) * (box.maxZ - box.minZ));
            sum.add(
               (offset.x + (box.minX + box.maxX) / 32.0F) * volume,
               (offset.y + (box.minY + box.maxY) / 32.0F) * volume,
               (offset.z + (box.minZ + box.maxZ) / 32.0F) * volume
            );
            weight[0] += volume;
         }
      }

      if (depth < 4) {
         var5 = part.children.iterator();

         while (var5.hasNext()) {
            BedrockPart child = (BedrockPart)var5.next();
            addCubes(child, new Vector3f(offset).add(child.x / 16.0F, child.y / 16.0F, child.z / 16.0F), sum, weight, depth + 1);
         }
      }
   }

   private static Matrix4f chain(List<BedrockPart> path) {
      PoseStack stack = new PoseStack();

      for (BedrockPart part : path) {
         part.translateAndRotateAndScale(stack);
      }

      return new Matrix4f(stack.last().pose());
   }

   private static final class Hideable {
      private static final float RETURN = 0.2F;
      private final List<BedrockPart> path;
      private final Vector3f home = new Vector3f();
      private boolean homeSet;
      private float distance;
      private float previous;
      private float peak;
      private long hiddenSince;
      private boolean hidden;

      Hideable(List<BedrockPart> path) {
         this.path = path;
      }

      void update(boolean reloading, long now) {
         Vector3f position = EjectCompat.chain(this.path).getTranslation(new Vector3f());
         if (!reloading) {
            this.home.set(position);
            this.homeSet = true;
            this.hidden = false;
         }

         this.previous = this.distance;
         this.distance = this.homeSet ? position.distance(this.home) : 0.0F;
         if (this.hidden) {
            this.peak = Math.max(this.peak, this.distance);
            if (this.distance < this.peak - 0.2F || now - this.hiddenSince > 8000000000L) {
               this.hidden = false;
            }
         }
      }

      void release(long now) {
         if (this.homeSet && this.distance > 0.05F && this.distance < 0.9F && this.distance >= this.previous - 0.001F) {
            this.hidden = true;
            this.hiddenSince = now;
            this.peak = this.distance;
         }
      }

      void wrap(FunctionalBedrockPart part) {
         Function<BedrockPart, IFunctionalRenderer> previous = part.functionalRenderer;
         part.functionalRenderer = self -> {
            final IFunctionalRenderer inner = previous == null ? null : previous.apply(self);
            return new IFunctionalRenderer() {
               public void render(PoseStack pose, VertexConsumer consumer, ItemDisplayContext context, int light, int overlay) {
                  this.render(pose, consumer, context, light, overlay, null);
               }

               public void render(PoseStack pose, VertexConsumer consumer, ItemDisplayContext context, int light, int overlay, MultiBufferSource buffers) {
                  if (!Hideable.this.hidden) {
                     if (inner != null) {
                        if (buffers != null) {
                           inner.render(pose, consumer, context, light, overlay, buffers);
                        } else {
                           inner.render(pose, consumer, context, light, overlay);
                        }
                     } else if (self.visible) {
                        self.compile(pose.last(), consumer, light, overlay, 1.0F, 1.0F, 1.0F, 1.0F);
                        ObjectListIterator var7 = self.children.iterator();

                        while (var7.hasNext()) {
                           BedrockPart child = (BedrockPart)var7.next();
                           child.render(pose, context, consumer, light, overlay, 1.0F, 1.0F, 1.0F, 1.0F, buffers);
                        }
                     }
                  }
               }
            };
         };
      }
   }

   private static record Sample(long ns, Vec3 magazine, Vec3 shell, Vector3f shellDirection) {
   }
}
