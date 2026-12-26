package com.raiiiden.taczfirsttothird.compat;

import com.mojang.logging.LogUtils;
import java.lang.reflect.Method;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.world.entity.player.Player;
import org.joml.Vector3f;
import org.slf4j.Logger;

public final class PlayerAnimatorCompat {
   private static final Logger LOGGER = LogUtils.getLogger();
   private static volatile boolean resolved;
   private static Class<?> animatedPlayer;
   private static Method animation;
   private static Method active;
   private static Method transform;
   private static Object rotation;
   private static Object zero;
   private static Method x;
   private static Method y;
   private static Method z;
   private static volatile boolean bendResolved;
   private static Object bendHelper;
   private static Method bend;

   private PlayerAnimatorCompat() {
   }

   private static synchronized boolean resolve() {
      if (!resolved) {
         resolved = true;

         try {
            Class<?> player = Class.forName("dev.kosmx.playerAnim.impl.IAnimatedPlayer");
            Class<?> processor = Class.forName("dev.kosmx.playerAnim.core.impl.AnimationProcessor");
            Class<?> type = Class.forName("dev.kosmx.playerAnim.api.TransformType");
            Class<?> vec = Class.forName("dev.kosmx.playerAnim.core.util.Vec3f");
            animation = player.getMethod("playerAnimator_getAnimation");
            active = processor.getMethod("isActive");
            transform = processor.getMethod("get3DTransform", String.class, type, vec);
            rotation = type.getField("ROTATION").get(null);
            zero = vec.getField("ZERO").get(null);
            x = vec.getMethod("getX");
            y = vec.getMethod("getY");
            z = vec.getMethod("getZ");
            animatedPlayer = player;
         } catch (ClassNotFoundException var4) {
         } catch (RuntimeException | LinkageError | ReflectiveOperationException var5) {
            LOGGER.warn("playerAnimator found but its API didn't match; its animations won't be accounted for", var5);
         }
      }

      return animatedPlayer != null;
   }

   private static Object running(Player player) {
      if (player != null && resolve() && animatedPlayer.isInstance(player)) {
         try {
            Object applier = animation.invoke(player);
            return applier != null && Boolean.TRUE.equals(active.invoke(applier)) ? applier : null;
         } catch (RuntimeException | ReflectiveOperationException var2) {
            return null;
         }
      } else {
         return null;
      }
   }

   public static boolean animated(Player player) {
      return running(player) != null;
   }

   public static Vector3f bodyRotation(Player player) {
      Object applier = running(player);
      if (applier == null) {
         return null;
      } else {
         try {
            Object turn = transform.invoke(applier, "body", rotation, zero);
            Vector3f out = new Vector3f(number(x.invoke(turn)), number(y.invoke(turn)), number(z.invoke(turn)));
            return Float.isFinite(out.x) && Float.isFinite(out.y) && Float.isFinite(out.z) ? out : null;
         } catch (RuntimeException | ReflectiveOperationException var4) {
            return null;
         }
      }
   }

   public static void unbend(ModelPart... parts) {
      if (resolveBend()) {
         for (ModelPart part : parts) {
            if (part != null) {
               try {
                  bend.invoke(bendHelper, part, null);
               } catch (RuntimeException | ReflectiveOperationException var6) {
                  return;
               }
            }
         }
      }
   }

   private static synchronized boolean resolveBend() {
      if (!bendResolved) {
         bendResolved = true;
         if (resolve()) {
            try {
               Class<?> helper = Class.forName("dev.kosmx.playerAnim.impl.animation.IBendHelper");
               Class<?> pair = Class.forName("dev.kosmx.playerAnim.core.util.Pair");
               bend = helper.getMethod("bend", ModelPart.class, pair);
               bendHelper = helper.getField("INSTANCE").get(null);
            } catch (RuntimeException | LinkageError | ReflectiveOperationException var2) {
               bend = null;
               LOGGER.warn("playerAnimator's bend API didn't match; animated arms may keep an elbow bend", var2);
            }
         }
      }

      return bend != null && bendHelper != null;
   }

   private static float number(Object value) {
      return value instanceof Number n ? n.floatValue() : 0.0F;
   }
}
