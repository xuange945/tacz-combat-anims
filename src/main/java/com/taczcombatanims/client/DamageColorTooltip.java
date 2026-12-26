package com.taczcombatanims.client;

import com.taczcombatanims.TaCZCombatAnims;
import com.taczcombatanims.combat.DamageColor;
import com.taczcombatanims.combat.DamageColorRegistry;
import com.taczcombatanims.util.GunIds;
import java.lang.reflect.Field;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderTooltipEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.jetbrains.annotations.Nullable;

/**
 * 在枪的 tooltip 里，把「伤害类型：X」接在 TaCZ <b>子弹名</b>同一行的后面。
 *
 * <p>走过的弯路都写在这里，免得以后重犯：
 * <ul>
 *   <li>不能往 tooltip 元素列表追加新行 —— TaCZ 的枪正文是<b>单个</b>
 *       {@code ClientGunTooltip} 组件，追加的内容会跑到正文之后（掉进 NBT 信息里）。</li>
 *   <li>不能在 {@code RenderTooltipEvent.Color} 里画 —— 它早于背景绘制，画了会被盖掉。</li>
 *   <li>不能在 {@code ScreenEvent.Render.Post} 里按算出来的坐标画 —— 那时 GUI 矩阵还残留着
 *       上一段渲染的变换，位置会乱飞（实测飘到屏幕底部）。</li>
 * </ul>
 *
 * <p>现在的做法：把四色图标做成<b>位图字体字形</b>（{@code assets/tacz_combat_anims/font/damage_icons.json}，
 * 字符 U+E000..U+E003），然后用反射把字形与文字<b>拼接到 TaCZ 的 ammoName 上</b>。
 * 位置、基线、行高全部由字体渲染负责，不需要任何坐标计算。
 */
@Mod.EventBusSubscriber(modid = TaCZCombatAnims.MOD_ID, value = Dist.CLIENT)
public final class DamageColorTooltip {
    private static final String GUN_TOOLTIP_CLASS = "com.tacz.guns.client.tooltip.ClientGunTooltip";
    private static final String LABEL = "tacz_combat_anims.damage.label";
    /** 位图字体里四个图标对应的字符（红/白/黑/苍白）。 */
    private static final char[] GLYPHS = {'\ue000', '\ue001', '\ue002', '\ue003'};
    /** 四色图标的位图字体（assets/tacz_combat_anims/font/damage_icons.json）。 */
    private static final ResourceLocation ICON_FONT =
            new ResourceLocation("tacz_combat_anims", "damage_icons");
    /** 已经拼接过的标记，避免同一实例反复追加。 */
    private static final String MARKER = "\ue000";

    private static Field ammoNameField;
    private static boolean fieldsResolved;
    private static final Set<DamageColor> logged = ConcurrentHashMap.newKeySet();

    private DamageColorTooltip() {
    }

    @Nullable
    private static DamageColor colorOf(@Nullable ItemStack stack) {
        if (stack == null || stack.isEmpty()) {
            return null;
        }
        ResourceLocation gunId = GunIds.gunIdOf(stack);
        return DamageColorRegistry.of(gunId);
    }

    @SubscribeEvent
    public static void onPre(RenderTooltipEvent.Pre event) {
        DamageColor color = colorOf(event.getItemStack());
        if (color == null) {
            return;
        }
        Object gunTooltip = null;
        for (Object component : event.getComponents()) {
            if (component != null && GUN_TOOLTIP_CLASS.equals(component.getClass().getName())) {
                gunTooltip = component;
                break;
            }
        }
        if (gunTooltip == null) {
            return;
        }
        resolveFields(gunTooltip.getClass());
        if (ammoNameField == null) {
            return;
        }
        try {
            Object current = ammoNameField.get(gunTooltip);
            if (!(current instanceof Component ammoName)) {
                return;
            }
            if (ammoName.getString().contains(MARKER)) {
                return;
            }
            ammoNameField.set(gunTooltip, ammoName.copy().append(buildSuffix(color)));
            if (logged.add(color)) {
                TaCZCombatAnims.LOGGER.info("[DamageColor] damage type appended to ammo line ({})", color.id());
            }
        } catch (Exception ex) {
            TaCZCombatAnims.LOGGER.warn("[DamageColor] failed to append damage type", ex);
        }
    }

    /** TaCZ 这个字段是私有的；取不到就安静退出（换 TaCZ 版本不会崩）。 */
    private static void resolveFields(Class<?> type) {
        if (fieldsResolved) {
            return;
        }
        fieldsResolved = true;
        try {
            Field field = type.getDeclaredField("ammoName");
            field.setAccessible(true);
            ammoNameField = field;
        } catch (Exception ex) {
            ammoNameField = null;
            TaCZCombatAnims.LOGGER.warn("[DamageColor] TaCZ gun tooltip field 'ammoName' not accessible; "
                    + "the damage type line will not be shown");
        }
    }

    private static Component buildSuffix(DamageColor color) {
        String label = Component.translatable(LABEL).getString();
        if (color.isDual()) {
            String white = Component.translatable(DamageColor.WHITE.translationKey()).getString();
            String black = Component.translatable(DamageColor.BLACK.translationKey()).getString();
            return Component.literal("  ")
                    .append(glyphComponent(GLYPHS[1]))
                    .append(glyphComponent(GLYPHS[2]))
                    .append(Component.literal(" §8" + label + "：§f" + white + "§8 + §5" + black));
        }
        String name = Component.translatable(color.translationKey()).getString();
        return Component.literal("  ")
                .append(glyphComponent(glyph(color)))
                .append(Component.literal(" §8" + label + "：" + color.textColor() + name));
    }

    /** 图标字形必须显式指定我们的位图字体，否则默认字体会把它画成方块。 */
    private static Component glyphComponent(char glyph) {
        return Component.literal(String.valueOf(glyph))
                .withStyle(Style.EMPTY.withFont(ICON_FONT).withColor(0xFFFFFF));
    }

    private static char glyph(DamageColor color) {
        return switch (color) {
            case RED -> GLYPHS[0];
            case WHITE, WHITE_BLACK -> GLYPHS[1];
            case BLACK -> GLYPHS[2];
            case PALE -> GLYPHS[3];
        };
    }
}
