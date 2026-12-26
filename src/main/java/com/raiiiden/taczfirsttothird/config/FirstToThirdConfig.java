package com.raiiiden.taczfirsttothird.config;

import java.io.IOException;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Properties;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.ModLoadingContext;
import net.minecraftforge.fml.config.ModConfig.Type;
import net.minecraftforge.fml.event.config.ModConfigEvent.Loading;
import net.minecraftforge.fml.loading.FMLPaths;
import net.minecraftforge.common.ForgeConfigSpec;
import net.minecraftforge.common.ForgeConfigSpec.BooleanValue;
import net.minecraftforge.common.ForgeConfigSpec.Builder;
import net.minecraftforge.common.ForgeConfigSpec.DoubleValue;

public final class FirstToThirdConfig {
   public static final String FILE_NAME = "tacz-first-to-third-client.toml";
   private static final String LANG = "tacz_first_to_third.configuration.";
   private static final Properties FILE = read(Path.of(System.getProperty("user.dir", "."), "config", "tacz-first-to-third.properties"));
   private static final Builder BUILDER = new Builder();
   private static final List<FirstToThirdConfig.Setting> SETTINGS = new ArrayList<>();
   private static final FirstToThirdConfig.Toggle TETHER = new FirstToThirdConfig.Toggle(
      "arm.tether", true, "Keep the shoulders on the body and pull the gun to where the hands can reach. Off = the old free-floating arms."
   );
   private static final FirstToThirdConfig.Range LIMIT_IN = new FirstToThirdConfig.Range(
      "arm.limit_in", 0.0, -1.0, 2.0, "How far (blocks) the shoulder may move into the body. Negative = no limit."
   );
   private static final FirstToThirdConfig.Range LIMIT_OUT = new FirstToThirdConfig.Range(
      "arm.limit_out", 0.03, -1.0, 2.0, "How far (blocks) the shoulder may move out from the body. Negative = no limit."
   );
   private static final FirstToThirdConfig.Range LIMIT_UP = new FirstToThirdConfig.Range(
      "arm.limit_up", 0.1, -1.0, 2.0, "How far (blocks) the shoulder may rise. Negative = no limit."
   );
   private static final FirstToThirdConfig.Range LIMIT_DOWN = new FirstToThirdConfig.Range(
      "arm.limit_down", 0.0, -1.0, 2.0, "How far (blocks) the shoulder may drop. Negative = no limit."
   );
   private static final FirstToThirdConfig.Range LIMIT_BACK = new FirstToThirdConfig.Range(
      "arm.limit_back", 0.1, -1.0, 2.0, "How far (blocks) the shoulder may slide back. Negative = no limit."
   );
   private static final FirstToThirdConfig.Range LIMIT_FORWARD = new FirstToThirdConfig.Range(
      "arm.limit_forward", 0.1, -1.0, 2.0, "How far (blocks) the shoulder may slide forward. Negative = no limit."
   );
   private static final FirstToThirdConfig.Range TORSO_GAP = new FirstToThirdConfig.Range(
      "arm.torso_gap", 0.03, -1.0, 0.5, "How far (blocks) in front of the chest a hand is kept, so it never goes into or behind the torso. Negative = off."
   );
   private static final FirstToThirdConfig.Range GRIP_TWIST = new FirstToThirdConfig.Range(
      "arm.grip_twist",
      1.0,
      0.0,
      1.0,
      "How much (0-1) the arms twist about their length when the gun cants as a whole (crouch tilts, inspects that roll the gun), as the first-person arms do. A grip the gun holds at an angle doesn't twist them. 0 = always held flat."
   );
   private static final FirstToThirdConfig.Range ANCHOR_FORWARD = new FirstToThirdConfig.Range(
      "arm.anchor_forward", 0.0625, -0.3, 0.3, "How far (blocks) ahead of the model's shoulder the arm anchor sits. The limits are measured from it."
   );
   private static final FirstToThirdConfig.Range PITCH_DOWN = new FirstToThirdConfig.Range(
      "gun.pitch_down", 25.0, -1.0, 90.0, "How far (degrees) the gun and arms follow the head when looking down. Negative = all the way."
   );
   private static final FirstToThirdConfig.Range RAISE = new FirstToThirdConfig.Range(
      "gun.raise", 0.0625, -0.3, 0.3, "How far (blocks) the gun sits above the hands' grip point."
   );
   private static final FirstToThirdConfig.Range FORWARD = new FirstToThirdConfig.Range(
      "gun.forward", 0.0625, -0.3, 0.3, "How far (blocks) the gun is held out from the chest, ahead of where the animation puts it."
   );
   private static final FirstToThirdConfig.Range FOLLOW = new FirstToThirdConfig.Range(
      "gun.follow", 1.0, 0.0, 1.0, "How strongly (0-1) the gun is pulled to where the tethered hands can reach."
   );
   private static final FirstToThirdConfig.Range FOLLOW_MAX = new FirstToThirdConfig.Range(
      "gun.follow_max", 0.15, 0.0, 1.0, "The furthest (blocks) the gun may be pulled toward the hands."
   );
   private static final FirstToThirdConfig.Range HAND_GAP = new FirstToThirdConfig.Range(
      "gun.hand_gap",
      0.125,
      -1.0,
      1.0,
      "The furthest (blocks) the gun may sit from the hand holding it. Beyond that it is pulled back at once. Negative = no limit."
   );
   private static final FirstToThirdConfig.Range SPRINT_CARRY = new FirstToThirdConfig.Range(
      "gun.sprint_carry",
      1.0,
      0.0,
      1.0,
      "While sprinting, how far (0-1) the gun is brought to the carry TaCZ's own third-person run uses: rifles across the chest, muzzle angled to the side; pistols low in front. 0 = held out as in first person."
   );
   private static final FirstToThirdConfig.Range SPRINT_STYLE = new FirstToThirdConfig.Range(
      "gun.sprint_style",
      0.5,
      0.0,
      1.0,
      "Which sprint carry (0-1): 0 = the gun hand low in front of the chest, the gun turned as its run animation has it; 1 = TaCZ's own third-person run carry (rifles across the chest, muzzle angled to the side; pistols low in front). In between blends the two."
   );
   private static final FirstToThirdConfig.Range TORSO_CLEAR = new FirstToThirdConfig.Range(
      "gun.torso_clear",
      0.0,
      -1.0,
      0.5,
      "How far (blocks) in front of the chest the gun model is kept: if any part of it goes into the torso, the gun (and the hands on it) is moved out, and the support arm may reach a little further across the body. Negative = off."
   );
   private static final FirstToThirdConfig.Toggle TURN_BODY = new FirstToThirdConfig.Toggle(
      "gun.turn_body", true, "Turn the whole body to face where you look while holding a gun, as TaCZ's own third person does, so the gun can't swing into it."
   );
   private static final FirstToThirdConfig.Range TORSO_ROLL = new FirstToThirdConfig.Range(
      "gun.torso_roll",
      1.0,
      0.0,
      1.0,
      "How much (0-1) the gun and shoulders follow the torso when another mod rolls it to the side (leaning mods such as Leaning or Not)."
   );
   private static final FirstToThirdConfig.Range GUN_X = new FirstToThirdConfig.Range(
      "r6.offset_x", 0.0, -0.8, 0.8, "Move every gun sideways in third person (blocks)."
   );
   private static final FirstToThirdConfig.Range GUN_Y = new FirstToThirdConfig.Range(
      "r6.offset_y", 0.0, -0.8, 0.8, "Move every gun up or down in third person (blocks)."
   );
   private static final FirstToThirdConfig.Range GUN_Z = new FirstToThirdConfig.Range(
      "r6.offset_z", 0.0, -0.8, 0.8, "Move every gun forward or back in third person (blocks)."
   );
   private static final FirstToThirdConfig.Range GUN_SCALE = new FirstToThirdConfig.Range("r6.scale_v018", 0.605, 0.3, 1.25, "Third-person gun scale.");
   private static final FirstToThirdConfig.Range RIGHT_SWING = new FirstToThirdConfig.Range(
      "r6.v018.right_strength", 0.61, 0.0, 1.0, "How much (0-1) the right arm swings from the gun's grip toward its shoulder."
   );
   private static final FirstToThirdConfig.Range RIGHT_SWING_ANGLE = new FirstToThirdConfig.Range(
      "r6.v018.right_angle", 25.5, 0.0, 50.0, "The most (degrees) the right arm swings toward its shoulder."
   );
   private static final FirstToThirdConfig.Range LEFT_SWING = new FirstToThirdConfig.Range(
      "r6.v018.left_strength", 0.29, 0.0, 1.0, "How much (0-1) the left arm swings from the gun's grip toward its shoulder."
   );
   private static final FirstToThirdConfig.Range LEFT_SWING_ANGLE = new FirstToThirdConfig.Range(
      "r6.v018.left_angle", 14.5, 0.0, 45.0, "The most (degrees) the left arm swings toward its shoulder."
   );
   private static final FirstToThirdConfig.Toggle POUCH = new FirstToThirdConfig.Toggle(
      "reload.pouch", true, "On tactical reloads, send the support hand and its mag to a belt pouch when the animation takes it out of view."
   );
   private static final FirstToThirdConfig.Range POUCH_X = new FirstToThirdConfig.Range(
      "reload.pouch_x", 0.22, -0.6, 0.6, "Where the pouch is, blocks from the top centre of the torso, toward the player's left."
   );
   private static final FirstToThirdConfig.Range POUCH_Y = new FirstToThirdConfig.Range(
      "reload.pouch_y", 0.68, 0.0, 1.0, "Where the pouch is, blocks down from the top of the torso."
   );
   private static final FirstToThirdConfig.Range POUCH_Z = new FirstToThirdConfig.Range(
      "reload.pouch_z", -0.2, -0.6, 0.6, "Where the pouch is, blocks toward the player's back."
   );
   private static final FirstToThirdConfig.Toggle AIM = new FirstToThirdConfig.Toggle("aim.enabled", true, "Play the aim-down-sights pose in third person.");
   private static final FirstToThirdConfig.Toggle AIM_ANCHOR = new FirstToThirdConfig.Toggle(
      "aim.anchor", true, "Hold the gun by its sight, the way TaCZ does in first person: sliding from the hip sight to the iron sight or scope as you aim."
   );
   private static final FirstToThirdConfig.Range AIM_LIFT = new FirstToThirdConfig.Range(
      "aim.lift", 0.0, -0.4, 0.4, "How far (blocks) the hands rise while aiming."
   );
   private static final FirstToThirdConfig.Range AIM_FORWARD = new FirstToThirdConfig.Range(
      "aim.forward", 0.0, -0.4, 0.4, "How far (blocks) the hands move forward while aiming."
   );
   private static final FirstToThirdConfig.Range AIM_INWARD = new FirstToThirdConfig.Range(
      "aim.inward", 0.0, -0.3, 0.3, "How far (blocks) the hands move toward the body's centre while aiming."
   );
   private static final FirstToThirdConfig.Range AIM_SHOULDER_LIFT = new FirstToThirdConfig.Range(
      "aim.shoulder_lift", 0.0, -0.4, 0.4, "How far (blocks) the shoulders rise while aiming."
   );
   private static final FirstToThirdConfig.Range AIM_SMOOTHING = new FirstToThirdConfig.Range(
      "aim.smoothing", 14.0, 1.0, 60.0, "How quickly the pose moves in and out of aiming. Higher = snappier."
   );
   private static final FirstToThirdConfig.Range AIM_WINK = new FirstToThirdConfig.Range(
      "aim.wink_threshold",
      0.5,
      0.0,
      1.0,
      "How far into aiming (0-1) the tacz_aiming variable for Fresh Animations models turns on (used for winks and the like)."
   );
   private static final FirstToThirdConfig.Toggle AIM_DEBUG = new FirstToThirdConfig.Toggle("aim.debug", false, "Log the aim progress once a second.");
   private static final FirstToThirdConfig.Toggle KEEP_ANIMATION = new FirstToThirdConfig.Toggle(
      "fa.keep_animation",
      true,
      "Follow a Fresh Animations body instead of swapping in the vanilla model while the gun is drawn. Takes effect after a restart."
   );
   private static final FirstToThirdConfig.Range BODY_STRENGTH = new FirstToThirdConfig.Range(
      "fa.body_strength", 1.0, 0.0, 1.0, "How much (0-1) the gun and arms follow a Fresh Animations body."
   );
   private static final FirstToThirdConfig.Range GUN_BOB = new FirstToThirdConfig.Range(
      "fa.gun_bob", 0.5, 0.0, 1.0, "How much (0-1) the gun bobs with the Fresh Animations body."
   );
   private static final FirstToThirdConfig.Range GUN_SWAY = new FirstToThirdConfig.Range(
      "fa.gun_sway", 0.0, 0.0, 1.0, "How much (0-1) the gun sways with the Fresh Animations body."
   );
   private static final FirstToThirdConfig.Toggle PRONE_FIX = new FirstToThirdConfig.Toggle(
      "fa.prone_fix", true, "Turn the gun and arms with the body when lying prone."
   );
   private static final FirstToThirdConfig.Range PRONE_STRENGTH = new FirstToThirdConfig.Range(
      "fa.prone_strength", 1.0, -1.0, 1.0, "How much (-1 to 1) of the prone body's tilt the gun follows."
   );
   private static final FirstToThirdConfig.Range PRONE_LIFT = new FirstToThirdConfig.Range(
      "fa.prone_lift", 0.0, -1.0, 1.0, "How far (blocks) the gun is raised while prone."
   );
   private static final FirstToThirdConfig.Toggle PRONE_DEBUG = new FirstToThirdConfig.Toggle("fa.prone_debug", false, "Log the prone correction.");
   public static final ForgeConfigSpec SPEC = BUILDER.build();

   private FirstToThirdConfig() {
   }

   public static void register(IEventBus modBus) {
      boolean fresh = !Files.exists(FMLPaths.CONFIGDIR.get().resolve(FILE_NAME));
      modBus.addListener((Loading event) -> {
         if (fresh && event.getConfig().getSpec() == SPEC) {
            importProperties();
         }
      });
      ModLoadingContext.get().registerConfig(Type.CLIENT, SPEC, FILE_NAME);
   }

   private static void importProperties() {
      boolean changed = false;

      for (FirstToThirdConfig.Setting setting : SETTINGS) {
         changed |= setting.load();
      }

      if (changed) {
         SPEC.save();
      }
   }

   private static Properties read(Path file) {
      Properties values = new Properties();
      if (Files.isRegularFile(file)) {
         try (Reader in = Files.newBufferedReader(file, StandardCharsets.ISO_8859_1)) {
            values.load(in);
         } catch (IllegalArgumentException | IOException var7) {
         }
      }

      return values;
   }

   private static double parse(String raw, double fallback, double min, double max) {
      if (raw == null) {
         return fallback;
      } else {
         try {
            double value = Double.parseDouble(raw.trim());
            return Double.isFinite(value) ? Math.min(max, Math.max(min, value)) : fallback;
         } catch (NumberFormatException var9) {
            return fallback;
         }
      }
   }

   private static List<String> path(String key) {
      return Arrays.asList(key.split("\\."));
   }

   public static float gunScale(String gun) {
      return GUN_SCALE.get(gun);
   }

   public static float gunOffsetX(String gun) {
      return GUN_X.get(gun);
   }

   public static float gunOffsetY(String gun) {
      return GUN_Y.get(gun);
   }

   public static float gunOffsetZ(String gun) {
      return GUN_Z.get(gun);
   }

   public static boolean keepAnimation() {
      return KEEP_ANIMATION.get();
   }

   public static float bodyStrength() {
      return BODY_STRENGTH.get();
   }

   public static float gunBob() {
      return GUN_BOB.get();
   }

   public static float gunSway() {
      return GUN_SWAY.get();
   }

   public static boolean proneFix() {
      return PRONE_FIX.get();
   }

   public static float proneStrength() {
      return PRONE_STRENGTH.get();
   }

   public static float proneLift() {
      return PRONE_LIFT.get();
   }

   public static boolean proneDebug() {
      return PRONE_DEBUG.get();
   }

   public static boolean aimEnabled() {
      return AIM.get();
   }

   public static boolean aimAnchor() {
      return AIM_ANCHOR.get();
   }

   public static float aimLift() {
      return AIM_LIFT.get();
   }

   public static float aimForward() {
      return AIM_FORWARD.get();
   }

   public static float aimInward() {
      return AIM_INWARD.get();
   }

   public static float aimShoulderLift() {
      return AIM_SHOULDER_LIFT.get();
   }

   public static float aimSmoothing() {
      return AIM_SMOOTHING.get();
   }

   public static boolean aimDebug() {
      return AIM_DEBUG.get();
   }

   public static float aimWinkThreshold() {
      return AIM_WINK.get();
   }

   public static float gunPitchDown() {
      return PITCH_DOWN.get();
   }

   public static float gunRaise() {
      return RAISE.get();
   }

   public static float gunForward() {
      return FORWARD.get();
   }

   public static float gunFollow() {
      return FOLLOW.get();
   }

   public static float gunFollowMax() {
      return FOLLOW_MAX.get();
   }

   public static float gunHandGap() {
      return HAND_GAP.get();
   }

   public static float gunSprintCarry() {
      return SPRINT_CARRY.get();
   }

   public static float gunSprintStyle() {
      return SPRINT_STYLE.get();
   }

   public static float gunTorsoClear() {
      return TORSO_CLEAR.get();
   }

   public static boolean turnBody() {
      return TURN_BODY.get();
   }

   public static boolean armTether() {
      return TETHER.get();
   }

   public static float armLimitIn() {
      return LIMIT_IN.get();
   }

   public static float armLimitOut() {
      return LIMIT_OUT.get();
   }

   public static float armLimitUp() {
      return LIMIT_UP.get();
   }

   public static float armLimitDown() {
      return LIMIT_DOWN.get();
   }

   public static float armLimitBack() {
      return LIMIT_BACK.get();
   }

   public static float armGripTwist() {
      return GRIP_TWIST.get();
   }

   public static float gunTorsoRoll() {
      return TORSO_ROLL.get();
   }

   public static float armTorsoGap() {
      return TORSO_GAP.get();
   }

   public static float armLimitForward() {
      return LIMIT_FORWARD.get();
   }

   public static float armAnchorForward() {
      return ANCHOR_FORWARD.get();
   }

   public static float armSwing(boolean right) {
      return (right ? RIGHT_SWING : LEFT_SWING).get();
   }

   public static float armSwingAngle(boolean right) {
      return (right ? RIGHT_SWING_ANGLE : LEFT_SWING_ANGLE).get();
   }

   public static boolean reloadPouch() {
      return POUCH.get();
   }

   public static float pouchX() {
      return POUCH_X.get();
   }

   public static float pouchY() {
      return POUCH_Y.get();
   }

   public static float pouchZ() {
      return POUCH_Z.get();
   }

   private static final class Range implements FirstToThirdConfig.Setting {
      private final String key;
      private final double fallback;
      private final double min;
      private final double max;
      private final DoubleValue value;

      Range(String key, double fallback, double min, double max, String comment) {
         this.key = key;
         this.fallback = fallback;
         this.min = min;
         this.max = max;
         this.value = FirstToThirdConfig.BUILDER
            .comment(comment)
            .translation("tacz_first_to_third.configuration." + key)
            .defineInRange(FirstToThirdConfig.path(key), fallback, min, max);
         FirstToThirdConfig.SETTINGS.add(this);
      }

      float get() {
         return (float)(FirstToThirdConfig.SPEC.isLoaded() ? (Double)this.value.get() : this.fallback);
      }

      float get(String gun) {
         String raw = FirstToThirdConfig.FILE.getProperty("gun." + gun + "." + this.key);
         return raw == null ? this.get() : (float)FirstToThirdConfig.parse(raw, (double)this.get(), this.min, this.max);
      }

      @Override
      public boolean load() {
         String raw = FirstToThirdConfig.FILE.getProperty(this.key);
         if (raw == null) {
            return false;
         } else {
            this.value.set(FirstToThirdConfig.parse(raw, this.fallback, this.min, this.max));
            return true;
         }
      }
   }

   private interface Setting {
      boolean load();
   }

   private static final class Toggle implements FirstToThirdConfig.Setting {
      private final String key;
      private final boolean fallback;
      private final BooleanValue value;

      Toggle(String key, boolean fallback, String comment) {
         this.key = key;
         this.fallback = fallback;
         this.value = FirstToThirdConfig.BUILDER
            .comment(comment)
            .translation("tacz_first_to_third.configuration." + key)
            .define(FirstToThirdConfig.path(key), fallback);
         FirstToThirdConfig.SETTINGS.add(this);
      }

      boolean get() {
         return FirstToThirdConfig.SPEC.isLoaded() ? (Boolean)this.value.get() : this.fallback;
      }

      @Override
      public boolean load() {
         String raw = FirstToThirdConfig.FILE.getProperty(this.key);
         if (raw == null) {
            return false;
         } else {
            String var2 = raw.trim().toLowerCase(Locale.ROOT);
            switch (var2) {
               case "true":
               case "1":
               case "yes":
                  this.value.set(true);
                  break;
               case "false":
               case "0":
               case "no":
                  this.value.set(false);
                  break;
               default:
                  return false;
            }

            return true;
         }
      }
   }
}
