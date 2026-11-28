package com.taczcombatanims.data;

import com.google.gson.annotations.SerializedName;
import java.util.Map;
import org.jetbrains.annotations.Nullable;

/**
 * One {@code <gun id>_combat.json} file.
 */
public class CombatAnimData {
    /** TaCZ configuration files are strings for historical reasons: {@code "true"}, not {@code true}. */
    @SerializedName("weapon_knife")
    private String weaponKnife = "false";

    @SerializedName("enabled")
    private boolean enabled = false;

    /** Namespace that is scanned for {@code player_animator/} (Player Animator) animations. */
    @SerializedName("player_animation_file")
    @Nullable
    private String playerAnimationFile;

    /**
     * Prefix used when looking for a Yes Steve Model animation. When absent the gun's own id path is
     * used ({@code limbus:murasame} -> {@code murasame}), so a YSM model only has to ship
     * {@code murasame_melee1}.
     */
    @SerializedName("ysm_animation_prefix")
    @Nullable
    private String ysmAnimationPrefix;

    /** Gun pack animation name -> player animation name. */
    @SerializedName("animations")
    @Nullable
    private Map<String, String> animations;

    /** Gun pack animation name -> YSM animation name override. */
    @SerializedName("ysm_animations")
    @Nullable
    private Map<String, String> ysmAnimations;

    /**
     * How long (in ticks) a bridged YSM animation stays on record. This is <b>not</b> a repeat timer:
     * the clip is triggered exactly once and never re-asserted (YSM restarts from frame 0 on every
     * call, which made the model twitch). The window only decides when the recorded entry expires and
     * how long an identical request is treated as "the same clip is already running".
     */
    @SerializedName("ysm_animation_ticks")
    private int ysmAnimationTicks = 40;

    public boolean isWeaponKnife() {
        return "true".equalsIgnoreCase(this.weaponKnife);
    }

    public boolean isEnabled() {
        return this.enabled;
    }

    @Nullable
    public String getPlayerAnimationFile() {
        return this.playerAnimationFile;
    }

    @Nullable
    public String getYsmAnimationPrefix() {
        return this.ysmAnimationPrefix;
    }

    @Nullable
    public Map<String, String> getAnimations() {
        return this.animations;
    }

    @Nullable
    public Map<String, String> getYsmAnimations() {
        return this.ysmAnimations;
    }

    public int getYsmAnimationTicks() {
        return this.ysmAnimationTicks <= 0 ? 40 : this.ysmAnimationTicks;
    }

    public boolean hasMappings() {
        return this.animations != null && !this.animations.isEmpty();
    }

    /**
     * @return the Player Animator animation name for a gun pack animation, or {@code null} when the
     *     gun pack does not map it (TaCZ behaviour is left untouched in that case).
     */
    @Nullable
    public String resolvePlayerAnimation(String gunpackAnimationName) {
        return resolve(this.animations, gunpackAnimationName);
    }

    @Nullable
    public String resolveYsmAnimation(String gunpackAnimationName) {
        return resolve(this.ysmAnimations, gunpackAnimationName);
    }

    @Nullable
    private static String resolve(@Nullable Map<String, String> map, @Nullable String key) {
        if (map == null || key == null) {
            return null;
        }
        String mapped = map.get(key);
        return mapped != null && !mapped.isEmpty() ? mapped : null;
    }
}
