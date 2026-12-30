package com.taczcombatanims.event;

import com.tacz.guns.entity.EntityKineticBullet;
import com.taczcombatanims.TaCZCombatAnims;
import com.taczcombatanims.util.GunIds;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.event.entity.living.LivingDamageEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.living.LivingEvent;
import net.minecraftforge.event.entity.living.LivingHealEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod.EventBusSubscriber;
import net.minecraftforge.fml.common.Mod.EventBusSubscriber.Bus;

/**
 * 天杀星刀专属机制：被天杀星刀造成的伤害无法恢复。
 *
 * <p>做法是给每个目标记一个「可恢复上限 cap」：每次受到天杀星刀伤害后，
 * {@code cap = min(旧 cap, 剩余血量)}。之后任何治疗最多只能把血回到 cap。
 * 受到别的伤害后再治疗也只会回到 cap（天杀星刀打掉的那部分始终回不来）。
 *
 * <p>目标死亡（{@link LivingDeathEvent}）或玩家重生后清除记录（新实体对象 /
 * 死亡时移除），因此“复活后可以恢复”。使用弱引用 key，避免卸载实体常驻内存。
 */
@EventBusSubscriber(modid = TaCZCombatAnims.MOD_ID, bus = Bus.FORGE)
public final class TianshaxingWoundHandler {
    /** 天杀星刀在月亮计划枪包里的枪 id。 */
    private static final ResourceLocation TIANSHANXINGDAO =
            new ResourceLocation("limbus", "tianshaxingdao");

    /** 每个存活目标当前最多能被治疗到的血量。 */
    private static final Map<LivingEntity, Float> HEAL_CAP = new WeakHashMap<>();

    private TianshaxingWoundHandler() {
    }

    @SubscribeEvent
    public static void onLivingDamage(LivingDamageEvent event) {
        LivingEntity target = event.getEntity();
        if (target.level().isClientSide() || event.getAmount() <= 0.0F) {
            return;
        }
        if (!isTianshaxingDamage(event.getSource())) {
            return;
        }
        float after = target.getHealth() - event.getAmount();
        if (after <= 0.0F) {
            // 这一击会致死（或触发不死图腾等）。死亡会清记录，复活后不再受限。
            HEAL_CAP.remove(target);
            return;
        }
        Float previous = HEAL_CAP.get(target);
        float cap = previous == null ? target.getMaxHealth() : previous;
        cap = Math.min(cap, after);
        if (cap < target.getMaxHealth()) {
            HEAL_CAP.put(target, Math.max(0.0F, cap));
        }
    }

    private static boolean isTianshaxingDamage(DamageSource source) {
        Entity direct = source.getDirectEntity();
        if (direct instanceof EntityKineticBullet bullet) {
            if (TIANSHANXINGDAO.equals(bullet.getGunId())) {
                return true;
            }
        }
        // 非弹丸伤害（例如枪包 Lua 直接调 ca.damage）：只要出手者手上拿着天杀星刀也算。
        Entity attacker = source.getEntity();
        if (attacker instanceof Player player) {
            return TIANSHANXINGDAO.equals(GunIds.gunIdOf(player.getMainHandItem()));
        }
        return false;
    }

    @SubscribeEvent
    public static void onLivingHeal(LivingHealEvent event) {
        LivingEntity entity = event.getEntity();
        if (entity.level().isClientSide()) {
            return;
        }
        Float cap = HEAL_CAP.get(entity);
        if (cap == null) {
            return;
        }
        if (!entity.isAlive()) {
            HEAL_CAP.remove(entity);
            return;
        }
        float allowed = cap - entity.getHealth();
        if (allowed <= 0.0F) {
            event.setAmount(0.0F);
        } else if (event.getAmount() > allowed) {
            event.setAmount(allowed);
        }
    }

    @SubscribeEvent
    public static void onLivingTick(LivingEvent.LivingTickEvent event) {
        LivingEntity entity = event.getEntity();
        if (entity.level().isClientSide()) {
            return;
        }
        if (HEAL_CAP.isEmpty()) {
            return;
        }
        Float cap = HEAL_CAP.get(entity);
        if (cap == null) {
            return;
        }
        if (!entity.isAlive() || entity.isRemoved()) {
            HEAL_CAP.remove(entity);
            return;
        }
        // 兜底：某些治疗（或别的 mod）直接 setHealth，不一定走 LivingHealEvent。
        if (entity.getHealth() > cap) {
            entity.setHealth(cap);
        }
    }

    @SubscribeEvent
    public static void onLivingDeath(LivingDeathEvent event) {
        HEAL_CAP.remove(event.getEntity());
    }

    /** 调试/查询用：目标当前的可恢复上限，无记录返回 -1。 */
    public static float healCapOf(LivingEntity entity) {
        Float cap = HEAL_CAP.get(entity);
        return cap == null ? -1.0F : cap;
    }
}
