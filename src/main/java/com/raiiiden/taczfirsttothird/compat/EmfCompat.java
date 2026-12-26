package com.raiiiden.taczfirsttothird.compat;

import com.raiiiden.taczfirsttothird.client.anim.AimTracker;
import com.raiiiden.taczfirsttothird.config.FirstToThirdConfig;
import java.lang.reflect.Method;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.BooleanSupplier;
import java.util.function.Function;
import java.util.function.Supplier;
import net.minecraft.world.entity.player.Player;

public final class EmfCompat {
   private static final String API = "traben.entity_model_features.EMFAnimationApi";
   private static final String ENTITY = "traben.entity_model_features.utils.EMFEntity";
   private static final String SOURCE = "tacz_first_to_third";
   private static final long FRESH_NANOS = 900000000L;
   private static final long RETRY_NANOS = 2000000000L;
   private static final Map<UUID, Long> OWNED = new ConcurrentHashMap<>();
   private static final Map<UUID, Long> SEEN = new ConcurrentHashMap<>();
   private static volatile Method currentEntity;
   private static volatile Method entityUuid;
   private static volatile Method animatedByEmf;
   private static volatile boolean poseVariable;
   private static volatile boolean aimVariables;
   private static volatile boolean vanillaCondition;
   private static volatile boolean armHook;
   private static long nextTry;

   private EmfCompat() {
   }

   public static void recordFrame(UUID player, Object pose) {
      if (player != null) {
         long now = System.nanoTime();
         SEEN.put(player, now);
         if (pose != null) {
            OWNED.put(player, now);
         } else {
            OWNED.remove(player);
         }

         if (SEEN.size() > 512) {
            SEEN.values().removeIf(at -> now - at > 900000000L);
            OWNED.values().removeIf(at -> now - at > 900000000L);
         }
      }
   }

   public static void clear() {
      OWNED.clear();
      SEEN.clear();
   }

   public static boolean isAnimatedByEmf(Object model) {
      Method check = animatedByEmf;
      if (check != null && model != null) {
         try {
            return Boolean.TRUE.equals(check.invoke(null, model));
         } catch (Throwable var3) {
            return false;
         }
      } else {
         return false;
      }
   }

   public static boolean armHook() {
      return armHook;
   }

   public static synchronized void initialize() {
      boolean done = poseVariable && (vanillaCondition || FirstToThirdConfig.keepAnimation() && armHook);
      long now = System.nanoTime();
      if (!done && now >= nextTry) {
         nextTry = now + 2000000000L;

         try {
            Class<?> api = Class.forName("traben.entity_model_features.EMFAnimationApi");
            currentEntity = api.getMethod("getCurrentEntity");
            entityUuid = Class.forName("traben.entity_model_features.utils.EMFEntity").getMethod("etf$getUuid");

            try {
               animatedByEmf = api.getMethod("isModelAnimatedByEMF", Class.forName("net.minecraft.client.model.EntityModel"));
            } catch (ReflectiveOperationException | LinkageError var5) {
               animatedByEmf = null;
            }

            if (!vanillaCondition && (!FirstToThirdConfig.keepAnimation() || animatedByEmf == null)) {
               vanillaCondition = attempt(() -> {
                  api.getMethod("registerVanillaModelCondition", Function.class).invoke(null, (Function<Object, Boolean>) EmfCompat::owned);
                  System.out.println("[TaCZ ThirdPerson] EMF vanilla-model substitution registered (fa.keep_animation=false or body API unavailable)");
               });
            }

            if (!armHook && FirstToThirdConfig.keepAnimation() && animatedByEmf != null) {
               armHook = attempt(() -> {
                  Object added = Class.forName("com.raiiiden.taczfirsttothird.compat.EmfArmHook").getMethod("register").invoke(null);
                  if (!Boolean.TRUE.equals(added)) {
                     throw new ReflectiveOperationException("EMF refused the animation hook");
                  } else {
                     System.out.println("[TaCZ ThirdPerson] EMF animation hook registered: arms are laid after EMF animates");
                  }
               });
            }

            if (!poseVariable) {
               poseVariable = attempt(() -> {
                  Method flag = api.getMethod("registerSingletonAnimationVariable", String.class, String.class, String.class, BooleanSupplier.class);
                  flag.invoke(null, "tacz_first_to_third", "tacz_pose_active", "True while TaCZ owns this player's third-person arms", (BooleanSupplier) EmfCompat::currentOwned);
                  System.out.println("[TaCZ ThirdPerson] EMF animation variable registered (keep_animation=" + FirstToThirdConfig.keepAnimation() + ")");
               });
            }

            if (!aimVariables) {
               aimVariables = attempt(() -> {
                  Method flag = api.getMethod("registerSingletonAnimationVariable", String.class, String.class, String.class, BooleanSupplier.class);
                  Method number = api.getMethod("registerSingletonAnimationVariable", String.class, String.class, String.class, Supplier.class);

                  for (String name : new String[]{"tacz_aiming", "var.tacz_aiming"}) {
                     flag.invoke(null, "tacz_first_to_third", name, "True while the current TaCZ player is aiming", (BooleanSupplier) EmfCompat::aiming);
                  }

                  for (String name : new String[]{"tacz_aim_progress", "var.tacz_aim_progress"}) {
                     number.invoke(null, "tacz_first_to_third", name, "TaCZ aiming progress 0..1", (Supplier<Float>) EmfCompat::aimProgress);
                  }

                  System.out.println("[TaCZ ThirdPerson] EMF aim variables registered (tacz_aiming / tacz_aim_progress)");
               });
            }
         } catch (ReflectiveOperationException | LinkageError var6) {
            currentEntity = null;
            entityUuid = null;
            animatedByEmf = null;
         }
      }
   }

   private static boolean attempt(EmfCompat.Step step) {
      try {
         step.run();
         return true;
      } catch (ReflectiveOperationException | LinkageError var2) {
         return false;
      }
   }

   private static boolean owned(Object entity) {
      Method uuid = entityUuid;
      if (entity != null && uuid != null) {
         try {
            Long at = uuid.invoke(entity) instanceof UUID id ? OWNED.get(id) : null;
            return at != null && System.nanoTime() - at < 900000000L;
         } catch (IllegalArgumentException | ReflectiveOperationException | LinkageError var5) {
            return false;
         }
      } else {
         return false;
      }
   }

   private static Object current() throws ReflectiveOperationException {
      Method method = currentEntity;
      return method == null ? null : method.invoke(null);
   }

   private static boolean currentOwned() {
      try {
         return owned(current());
      } catch (IllegalArgumentException | ReflectiveOperationException | LinkageError var1) {
         return false;
      }
   }

   private static float aimProgress() {
      try {
         return current() instanceof Player player ? AimTracker.progress(player) : 0.0F;
      } catch (Throwable var2) {
         return 0.0F;
      }
   }

   private static boolean aiming() {
      return aimProgress() >= FirstToThirdConfig.aimWinkThreshold();
   }

   private interface Step {
      void run() throws ReflectiveOperationException;
   }
}
