package com.taczcombatanims.event;

import com.tacz.guns.api.event.common.GunMeleeEvent;
import com.tacz.guns.entity.EntityKineticBullet;
import com.taczcombatanims.TaCZCombatAnims;
import com.taczcombatanims.api.CombatStateStore;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod.EventBusSubscriber;
import net.minecraftforge.fml.common.Mod.EventBusSubscriber.Bus;
import org.jetbrains.annotations.Nullable;

/**
 * Server side half of the combat API: dodge windows, damage caps and the health / timer bookkeeping.
 */
@EventBusSubscriber(modid = TaCZCombatAnims.MOD_ID, bus = Bus.FORGE)
public final class CombatEventHandler {
    private static boolean dodgeBreakLogged = false;

    private CombatEventHandler() {
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onLivingHurt(LivingHurtEvent event) {
        LivingEntity entity = event.getEntity();
        if (entity == null || entity.level().isClientSide()) {
            return;
        }
        long now = entity.level().getGameTime();
        CombatStateStore.State state = CombatStateStore.of(entity);

        float amount = event.getAmount();
        if (amount <= 0.0F) {
            return;
        }

        // who hit us - null for fall / fire / drowning style damage
        Entity attacker = attackerOf(event.getSource());

        // ★ 被"钉住"（ca.pin）的实体不能出手:它打出来的这一下直接取消
        if (attacker instanceof LivingEntity livingAttacker) {
            CombatStateStore.State attackerState = CombatStateStore.peek(livingAttacker);
            if (attackerState != null && attackerState.isSelfPinned(now)) {
                event.setCanceled(true);
                return;
            }
        }

        // 子弹命中确认:ca.bullet_hit_ticks() 靠这条记录
        if (event.getSource().getDirectEntity() instanceof EntityKineticBullet bullet
                && bullet.getOwner() instanceof LivingEntity shooter) {
            CombatStateStore.of(shooter).markBulletHit(now);
        }

        // ★ ca.damage(..., true):这一次伤害不记账(目标的反击逻辑看不到"我受伤了")
        boolean suppress = state.consumeSuppressHurt();

        // Record the attacker BEFORE the dodge is resolved: an attack that gets dodged still counts as
        // "someone attacked me", which is what counter-attack logic keys off. markHurt (below) stays
        // damage-only, so "was attacked" and "got hurt" remain two different questions.
        if (!suppress && attacker != null) {
            state.markAttacked(now, attacker);
        }

        if (state.isDodgeArmed(now)) {
            // tier 1: 保底 - hits at or below the guarantee are cancelled without a roll
            float guarantee = state.getDodgeGuarantee();
            boolean guaranteed = guarantee > 0.0F && amount <= guarantee;

            // an armed window only "applies" to hits it is meant to handle at all
            boolean applies = attacker != null || !state.isDodgeAttackerOnly();

            // ★ 破闪:攻击方带着"无法被闪避"的加成(维吉里乌斯的超高温罗马短剑)时,
            //   这一次的闪避窗口直接被打碎 —— 不掷骰、必定命中,并记一次闪避失败。
            if (applies && attacker instanceof LivingEntity livingAttacker) {
                CombatStateStore.State attackerState = CombatStateStore.peek(livingAttacker);
                if (attackerState != null && attackerState.isDodgeBreakArmed(now)) {
                    applies = false;
                    if (!dodgeBreakLogged) {
                        dodgeBreakLogged = true;
                        TaCZCombatAnims.LOGGER.info(
                                "[TaCZ Combat Anims] dodge shattered by {} (dodge break armed)",
                                livingAttacker.getType());
                    }
                }
            }

            if (state.markDodgeCheckLogged()) {
                // one-shot diagnostic: proves the handler runs and shows what the first hit looked like
                TaCZCombatAnims.LOGGER.info(
                        "[TaCZ Combat Anims] dodge check: amount={} threshold={} guarantee={} attacker={} applies={}",
                        amount, state.getDodgeThreshold(), guarantee,
                        attacker == null ? "none" : attacker.getType().toString(), applies);
            }

            if (applies) {
                // tier 2: everything up to the threshold gets a chance roll
                boolean inRange = guaranteed || amount <= state.getDodgeThreshold();
                if (inRange && (guaranteed || entity.getRandom().nextFloat() < state.getDodgeChance())) {
                    state.markDodged(now);
                    state.markDodgeResult(true);
                    event.setCanceled(true);
                    // the cancelled hit carries no knockback of its own, so a dodge pushes on its own
                    pushAwayFrom(entity, attacker, state.getDodgeBack());
                    return;
                }
                // 到这里都算"闪避失败":掷骰没过,或者伤害直接超过门槛打穿了
                // (两者对玩家是同一件事:该闪的那一击没闪掉,所以反馈音效共用一个)
                state.markDodgeResult(false);
                if (inRange && state.isDodgeSingleUse()) {
                    state.disarmDodge();
                }
            }
        }

        if (state.isDamageCapArmed(now)) {
            float capped = Math.min(amount, state.getDamageCapValue());
            if (capped < amount) {
                event.setAmount(capped);
                amount = capped;
            }
        }

        if (!suppress) {
            state.markHurt(now, amount);
        }
    }

    /** The entity that caused the damage, or null for fall / fire / drowning style damage. */
    @Nullable
    private static Entity attackerOf(DamageSource source) {
        if (source == null) {
            return null;
        }
        Entity direct = source.getEntity();
        return direct != null ? direct : source.getDirectEntity();
    }

    /**
     * Shoves the entity away from its attacker, horizontally. A dodged hit is cancelled before vanilla
     * knockback is applied, so this is the only thing that moves the entity.
     */
    private static void pushAwayFrom(LivingEntity entity, @Nullable Entity attacker, double power) {
        if (attacker == null || power <= 0.0D) {
            return;
        }
        Vec3 away = entity.position().subtract(attacker.position());
        away = new Vec3(away.x, 0.0D, away.z);
        if (away.lengthSqr() < 1.0E-6D) {
            return;
        }
        entity.setDeltaMovement(entity.getDeltaMovement().add(away.normalize().scale(power)));
        entity.hurtMarked = true;
        entity.hasImpulse = true;
    }

    @SubscribeEvent
    public static void onServerTick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        try {
            CombatStateStore.tick(event.getServer());
        } catch (Throwable t) {
            TaCZCombatAnims.LOGGER.error("[TaCZ Combat Anims] combat state tick failed", t);
        }
    }

    @SubscribeEvent
    public static void onServerStopped(ServerStoppedEvent event) {
        CombatStateStore.clear();
    }

    /**
     * 1.5.0: records the TaCZ melee key (V). {@code ca.melee_ticks(api)} polls it, which is how a gun
     * pack can put a skill behind the melee key even though TaCZ never hands that input to Lua.
     */
    @SubscribeEvent
    public static void onGunMelee(GunMeleeEvent event) {
        Object shooter = event.getShooter();
        if (shooter instanceof LivingEntity living && !living.level().isClientSide()) {
            try {
                CombatStateStore.of(living).markMelee(living.level().getGameTime());
            } catch (Throwable t) {
                TaCZCombatAnims.LOGGER.debug("[TaCZ Combat Anims] failed to record the melee key", t);
            }
        }
    }
}
