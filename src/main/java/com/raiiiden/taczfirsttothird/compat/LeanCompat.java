package com.raiiiden.taczfirsttothird.compat;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.fml.ModList;

public final class LeanCompat {
   public static final boolean LOADED = ModList.get() != null && ModList.get().isLoaded("leaningornot");
   private static final String DATA = "com.raiiiden.leaningornot.client.ClientLeaningData";
   private static final String POSE = "com.raiiiden.leaningornot.hitbox.LeanPose";
   private static final String EMF_COMPAT = "com.raiiiden.leaningornot.compat.EmfLeanCompat";
   private static volatile Method angle;
   private static volatile Method roll;
   private static volatile Method shift;
   private static volatile Method drop;
   private static volatile boolean emfHooked;
   private static volatile boolean failed;

   private LeanCompat() {
   }

   public static LeanCompat.Lean emfLean(Player player) {
      if (LOADED && !failed && player instanceof AbstractClientPlayer client && bind() && emfHooked) {
         Minecraft mc = Minecraft.getInstance();
         if (player == mc.player && mc.options.getCameraType() == CameraType.FIRST_PERSON) {
            return null;
         }

         try {
            float lean = (Float)angle.invoke(null, client);
            if (Float.isFinite(lean) && !(Math.abs(lean) < 0.001F)) {
               LeanCompat.Lean result = new LeanCompat.Lean(
                  -(Float)shift.invoke(null, lean), (Float)drop.invoke(null, client, lean), (Float)roll.invoke(null, lean)
               );
               return Float.isFinite(result.x()) && Float.isFinite(result.y()) && Float.isFinite(result.roll()) ? result : null;
            }

            return null;
         } catch (RuntimeException | LinkageError | ReflectiveOperationException var5) {
            failed = true;
            return null;
         }
      }

      return null;
   }

   private static boolean bind() {
      if (drop != null) {
         return true;
      } else {
         try {
            Class<?> data = Class.forName("com.raiiiden.leaningornot.client.ClientLeaningData");
            Class<?> pose = Class.forName("com.raiiiden.leaningornot.hitbox.LeanPose");
            Method angleMethod = data.getMethod("getRenderLeanAngle", AbstractClientPlayer.class);
            Method dropMethod = data.getMethod("getUpperBodyDropPixels", AbstractClientPlayer.class, float.class);
            roll = pose.getMethod("upperBodyRoll", float.class);
            shift = pose.getMethod("upperBodyShiftRight", float.class);
            angle = angleMethod;
            emfHooked = emfHooked();
            drop = dropMethod;
            return true;
         } catch (LinkageError | RuntimeException | ReflectiveOperationException var4) {
            failed = true;
            return false;
         }
      }
   }

   private static boolean emfHooked() {
      Class<?> compat;
      try {
         compat = Class.forName("com.raiiiden.leaningornot.compat.EmfLeanCompat");
      } catch (LinkageError | ReflectiveOperationException var3) {
         return false;
      }

      try {
         Field hooked = compat.getDeclaredField("hooked");
         hooked.setAccessible(true);
         return hooked.getBoolean(null);
      } catch (LinkageError | RuntimeException | ReflectiveOperationException var2) {
         return true;
      }
   }

   public static record Lean(float x, float y, float roll) {
   }
}
