package com.raiiiden.taczfirsttothird.client.render;

import com.tacz.guns.client.model.bedrock.BedrockModel;
import net.minecraft.world.entity.HumanoidArm;

public final class GripBones {
   private static final String[] SPELLINGS = new String[]{
      "%shand_pos",
      "%s_hand_pos",
      "%sHand_pos",
      "%s_hand_locator",
      "%s_hand_anchor",
      "%SHandPos",
      "%SHandLocator",
      "%sHand",
      "%SHand",
      "%s_hand",
      "hand_%c",
      "hand.%C",
      "Hand_%C",
      "%c_hand",
      "%sGrip"
   };

   private GripBones() {
   }

   public static String find(BedrockModel model, HumanoidArm side) {
      String standard = spell(SPELLINGS[0], side);
      if (model.getNode(standard) != null) {
         return standard;
      } else {
         for (int i = 1; i < SPELLINGS.length; i++) {
            String name = spell(SPELLINGS[i], side);
            if (model.getNode(name) != null) {
               return name;
            }
         }

         return standard;
      }
   }

   private static String spell(String template, HumanoidArm side) {
      String lower = side == HumanoidArm.LEFT ? "left" : "right";
      String upper = side == HumanoidArm.LEFT ? "Left" : "Right";
      return template.replace("%s", lower).replace("%S", upper).replace("%c", lower.substring(0, 1)).replace("%C", upper.substring(0, 1));
   }
}
