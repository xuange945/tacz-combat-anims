package com.taczcombatanims.combat;

import com.tacz.guns.api.event.common.EntityHurtByGunEvent;
import com.taczcombatanims.TaCZCombatAnims;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import java.util.List;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * 四色伤害的「附加效果」部分。命中数字本身仍由枪包数据决定，这里只按颜色补上第二层：
 *
 * <ul>
 *   <li>红（物理）：无附加 —— 基准色，本包绝大多数近战武器是红伤。</li>
 *   <li>白（精神）：额外 10% 精神伤害（魔法伤，不吃护甲）+ 虚弱 4 秒。</li>
 *   <li>黑（侵蚀）：额外 18% 侵蚀伤害（魔法伤）+ 凋零 2 秒。</li>
 *   <li>苍白（灵魂）：额外 25% 灵魂伤害，清空目标的受击无敌帧，并抹去其一个正面效果（概念抹消）。</li>
 * </ul>
 */
@Mod.EventBusSubscriber(modid = TaCZCombatAnims.MOD_ID)
public final class DamageColorHandler {
    /**
     * 苍白（灵魂）伤的比例：按目标<b>最大生命</b>的百分比结算，所以越厚的目标越痛。
     * 参照原著「灵魂伤害是比例伤害」的设定。
     *
     * <p>比例由枪包的 {@code pale_percent} 决定（8 = 8% 最大生命），每刀都结算。
     * 以前这里还有 0.5 秒冷却，配上原版无敌帧会让「每 5 刀只生效 1 刀」，手感像伤害被吃掉。
     */
    /** 枪包没写 pale_percent 时的兜底比例（8% 最大生命）。 */
    private static final float PALE_DEFAULT_PERCENT = 8.0F;
    /** 苍白比例伤害对同一目标的冷却（tick）。 */
    private static final long PALE_COOLDOWN_TICKS = 1L;
    /** 目标 UUID -> 上次吃到苍白比例伤害的 gameTime。 */
    private static final java.util.Map<java.util.UUID, Long> PALE_LAST =
            new java.util.concurrent.ConcurrentHashMap<>();
    private static final ThreadLocal<Boolean> APPLYING = ThreadLocal.withInitial(() -> Boolean.FALSE);

    private DamageColorHandler() {
    }

    /**
     * 苍白武器（阿赖耶识这类 500 RPM 真近战）每次命中前清空目标的原版无敌帧。
     *
     * <p>原版每次受伤后 0.5 秒内免疫再次受伤，而这类武器 0.12 秒就砍一刀 ——
     * 不清的话每 5 刀里有 4 刀被当成未命中，表现为「伤害有时候被无视」。
     * 只对苍白武器生效，其它枪仍走原版节奏。
     */
    @SubscribeEvent
    public static void onGunHurtPre(EntityHurtByGunEvent.Pre event) {
        if (!event.getLogicalSide().isServer()) {
            return;
        }
        ResourceLocation gunId = event.getGunId();
        DamageColor color = DamageColorRegistry.of(gunId);
        if (color != DamageColor.PALE) {
            return;
        }
        if (event.getHurtEntity() instanceof LivingEntity target && target.isAlive()) {
            target.invulnerableTime = 0;
        }
    }

    @SubscribeEvent
    public static void onGunHurt(EntityHurtByGunEvent.Post event) {
        if (!event.getLogicalSide().isServer()) {
            return;
        }
        if (APPLYING.get()) {
            return;
        }
        if (!(event.getHurtEntity() instanceof LivingEntity target) || !target.isAlive()) {
            return;
        }
        DamageColor color = DamageColorRegistry.of(event.getGunId());
        if (color == null) {
            return;
        }
        if (color.isDual()) {
            // 圣宣：白枪打白伤、黑枪打黑伤
            color = com.taczcombatanims.compat.ShengxuanCompat.isWhiteBullet(event.getBullet())
                    ? DamageColor.WHITE : DamageColor.BLACK;
        }
        if (color == DamageColor.RED) {
            return;
        }
        float amount = Math.max(0.0F, event.getAmount());
        if (amount <= 0.0F) {
            return;
        }
        APPLYING.set(Boolean.TRUE);
        try {
            switch (color) {
                case WHITE -> {
                    dealRider(event, target, amount * 0.10F);
                    target.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 80, 0));
                }
                case BLACK -> {
                    dealRider(event, target, amount * 0.18F);
                    target.addEffect(new MobEffectInstance(MobEffects.WITHER, 40, 0));
                }
                case PALE -> {
                    // 苍白（灵魂）伤在原作里是「比例伤害」：按目标最大生命的百分比结算，不吃护甲。
                    // 「概念抹消」不属于伤害类型，它是天杀星刀/阿赖耶识自己的能力，走 weapon_effects。
                    if (paleReady(target)) {
                        float percent = DamageColorRegistry.palePercentOf(
                                event.getGunId(), PALE_DEFAULT_PERCENT);
                        dealRider(event, target, target.getMaxHealth() * (percent / 100.0F));
                    }
                }
                default -> {
                }
            }
            applyWeaponEffects(event, target);
        } catch (Exception ex) {
            TaCZCombatAnims.LOGGER.warn("[DamageColor] rider failed for {} / {}",
                    color.id(), event.getGunId(), ex);
        } finally {
            APPLYING.set(Boolean.FALSE);
        }
    }

    /** 同一目标 0.5 秒内只吃一次苍白比例伤害；顺带清理过期条目防止长期累积。 */
    private static boolean paleReady(LivingEntity target) {
        long now = target.level().getGameTime();
        java.util.UUID id = target.getUUID();
        Long last = PALE_LAST.get(id);
        if (last != null && now - last < PALE_COOLDOWN_TICKS && now >= last) {
            return false;
        }
        PALE_LAST.put(id, now);
        if (PALE_LAST.size() > 256) {
            PALE_LAST.entrySet().removeIf(e -> now - e.getValue() > 1200L);
        }
        return true;
    }

    /**
     * 武器专属效果：与伤害颜色解耦。苍白伤本身只是「比例伤害」，
     * 而「概念抹消（抹去目标一个正面状态）」是阿赖耶识/天杀星刀自己的能力，
     * 由枪包在 {@code damage_colors.json} 里用 {@code "effects": ["erase_buff"]} 声明。
     */
    private static void applyWeaponEffects(EntityHurtByGunEvent.Post event, LivingEntity target) {
        for (String effect : DamageColorRegistry.effectsOf(event.getGunId())) {
            switch (effect) {
                case "erase_buff" -> eraseOneBuff(target);
                default -> {
                }
            }
        }
    }

    /** 抹去目标身上的一个正面状态（阿赖耶识的「概念抹消」）。 */
    private static void eraseOneBuff(LivingEntity target) {
        for (MobEffectInstance instance : List.copyOf(target.getActiveEffects())) {
            if (instance.getEffect().isBeneficial()) {
                target.removeEffect(instance.getEffect());
                return;
            }
        }
    }
    private static void dealRider(EntityHurtByGunEvent.Post event, LivingEntity target, float extra) {
        if (extra <= 0.001F) {
            return;
        }
        Entity source = event.getAttacker() != null ? event.getAttacker() : event.getBullet();
        DamageSource ds = target.level().damageSources().indirectMagic(source, event.getAttacker());
        target.invulnerableTime = 0;
        target.hurt(ds, extra);
    }
}
