package com.taczcombatanims.combat;

import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.Nullable;

/**
 * 月亮计划包的四色伤害（脑叶公司体系）：红=物理、白=精神、黑=侵蚀、苍白=灵魂。
 *
 * <p>{@link #WHITE_BLACK} 不是第五种伤害，而是「左右手交替白/黑」的枪（圣宣）在数据里的写法：
 * 具体是哪一色由子弹产生时的那一侧决定，见 {@code InkMod#isWhiteBullet}。
 */
public enum DamageColor {
    RED("red", "§c", "tacz_combat_anims.damage.red"),
    WHITE("white", "§f", "tacz_combat_anims.damage.white"),
    BLACK("black", "§5", "tacz_combat_anims.damage.black"),
    PALE("pale", "§b", "tacz_combat_anims.damage.pale"),
    WHITE_BLACK("white_black", "§7", "tacz_combat_anims.damage.white_black");

    private final String id;
    private final String textColor;
    private final String translationKey;

    DamageColor(String id, String textColor, String translationKey) {
        this.id = id;
        this.textColor = textColor;
        this.translationKey = translationKey;
    }

    public String id() {
        return this.id;
    }

    public String textColor() {
        return this.textColor;
    }

    public String translationKey() {
        return this.translationKey;
    }

    public boolean isDual() {
        return this == WHITE_BLACK;
    }

    /** 图标贴图；交替型（WHITE_BLACK）返回白色那一枚，黑色由调用方并排画。 */
    @Nullable
    public ResourceLocation icon() {
        String file = switch (this) {
            case RED -> "red";
            case WHITE, WHITE_BLACK -> "white";
            case BLACK -> "black";
            case PALE -> "pale";
        };
        return new ResourceLocation("tacz_combat_anims", "textures/gui/damage_" + file + ".png");
    }

    @Nullable
    public static DamageColor byId(@Nullable String id) {
        if (id == null) {
            return null;
        }
        String key = id.trim().toLowerCase(java.util.Locale.ROOT);
        for (DamageColor color : values()) {
            if (color.id.equals(key)) {
                return color;
            }
        }
        return null;
    }
}
