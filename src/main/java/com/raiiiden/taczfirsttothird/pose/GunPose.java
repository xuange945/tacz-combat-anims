package com.raiiiden.taczfirsttothird.pose;

import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.HashMap;
import java.util.Map;
import java.util.TreeMap;
import java.util.Map.Entry;
import net.minecraft.network.FriendlyByteBuf;

public record GunPose(String gun, Map<String, BoneState> bones) {
   public static final int MAX_GUN_ID = 128;
   public static final int MAX_BONE_NAME = 64;
   public static final int MAX_BONES = 256;
   private static final int BYTE_BUDGET = 30000;

   public GunPose(String gun, Map<String, BoneState> bones) {
      if (gun == null || gun.length() > 128) {
         throw new IllegalArgumentException("Bad gun id");
      } else if (!bones.isEmpty() && bones.size() <= 256) {
         int bytes = 16 + utf8(gun);

         for (Entry<String, BoneState> bone : bones.entrySet()) {
            String name = bone.getKey();
            if (name == null || name.isEmpty() || name.length() > 64 || bone.getValue() == null) {
               throw new IllegalArgumentException("Bad bone " + name);
            }

            bytes += 3 + utf8(name) + 64 + 1;
         }

         if (bytes > 30000) {
            throw new IllegalArgumentException("Pose too large to send: " + bytes + " bytes");
         } else {
            bones = Collections.unmodifiableMap(new TreeMap<>(bones));
            this.gun = gun;
            this.bones = bones;
         }
      } else {
         throw new IllegalArgumentException("A pose has 1 to 256 bones, got " + bones.size());
      }
   }

   private static int utf8(String text) {
      return text.getBytes(StandardCharsets.UTF_8).length;
   }

   public GunPose towards(GunPose to, float amount) {
      Map<String, BoneState> mixed = new HashMap<>();

      for (Entry<String, BoneState> bone : to.bones.entrySet()) {
         BoneState from = this.bones.getOrDefault(bone.getKey(), bone.getValue());
         mixed.put(bone.getKey(), from.towards(bone.getValue(), amount));
      }

      return new GunPose(to.gun, mixed);
   }

   public void encode(FriendlyByteBuf buf) {
      buf.writeUtf(this.gun, 128);
      buf.writeVarInt(this.bones.size());

      for (Entry<String, BoneState> bone : this.bones.entrySet()) {
         buf.writeUtf(bone.getKey(), 64);
         BoneState state = bone.getValue();

         for (int i = 0; i < 16; i++) {
            buf.writeFloat(state.get(i));
         }

         buf.writeBoolean(state.visible());
      }
   }

   public static GunPose decode(FriendlyByteBuf buf) {
      String gun = buf.readUtf(128);
      int count = buf.readVarInt();
      if (count >= 1 && count <= 256) {
         Map<String, BoneState> bones = new HashMap<>(count * 2);

         while (bones.size() < count) {
            String name = buf.readUtf(64);
            float[] values = new float[16];

            for (int i = 0; i < values.length; i++) {
               values[i] = buf.readFloat();
            }

            if (bones.putIfAbsent(name, new BoneState(values, buf.readBoolean())) != null) {
               throw new IllegalArgumentException("Bone " + name + " sent twice");
            }
         }

         return new GunPose(gun, bones);
      } else {
         throw new IllegalArgumentException("Bad bone count " + count);
      }
   }
}
