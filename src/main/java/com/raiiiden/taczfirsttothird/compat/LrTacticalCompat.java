package com.raiiiden.taczfirsttothird.compat;

import java.lang.reflect.Method;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.fml.ModList;

public final class LrTacticalCompat {
   public static final boolean LOADED = ModList.get() != null && ModList.get().isLoaded("lrtactical");
   private static final String CUSTOM_ITEM = "me.xjqsh.lrtactical.api.item.ICustomItem";
   private static final String MELEE_WEAPON = "me.xjqsh.lrtactical.api.item.IMeleeWeapon";
   private static volatile Class<?> customItem;
   private static volatile Class<?> meleeWeapon;
   private static volatile Method getId;
   private static volatile boolean failed;

   private LrTacticalCompat() {
   }

   public static String id(ItemStack stack) {
      if (LOADED && !failed && stack != null && !stack.isEmpty() && bind() && customItem.isInstance(stack.getItem())) {
         try {
            if (getId.invoke(stack.getItem(), stack) instanceof ResourceLocation id) {
               return BuiltInRegistries.ITEM.getKey(stack.getItem()) + "|" + id;
            }
         } catch (RuntimeException | ReflectiveOperationException var3) {
         }

         return null;
      } else {
         return null;
      }
   }

   public static boolean melee(String id) {
      if (id == null) {
         return false;
      } else if (id.startsWith("lrtactical:melee|")) {
         return true;
      } else {
         int bar = id.indexOf(124);
         if (bar >= 0 && LOADED && !failed && bind() && meleeWeapon != null) {
            ResourceLocation key = ResourceLocation.tryParse(id.substring(0, bar));
            return key != null && BuiltInRegistries.ITEM.containsKey(key) && meleeWeapon.isInstance(BuiltInRegistries.ITEM.get(key));
         } else {
            return false;
         }
      }
   }

   private static boolean bind() {
      if (getId != null) {
         return true;
      } else {
         try {
            Class<?> type = Class.forName("me.xjqsh.lrtactical.api.item.ICustomItem");
            Method method = type.getMethod("getId", ItemStack.class);
            customItem = type;

            try {
               meleeWeapon = Class.forName("me.xjqsh.lrtactical.api.item.IMeleeWeapon");
            } catch (LinkageError | ReflectiveOperationException var3) {
               meleeWeapon = null;
            }

            getId = method;
            return true;
         } catch (LinkageError | ReflectiveOperationException var4) {
            failed = true;
            return false;
         }
      }
   }
}
