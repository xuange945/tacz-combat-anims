package com.taczcombatanims.event;

import com.tacz.guns.entity.EntityKineticBullet;
import com.taczcombatanims.TaCZCombatAnims;
import com.taczcombatanims.api.CombatStateStore;
import com.taczcombatanims.mixin.EntityKineticBulletAccessor;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.entity.EntityJoinLevelEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod.EventBusSubscriber;
import net.minecraftforge.fml.common.Mod.EventBusSubscriber.Bus;
import org.jetbrains.annotations.Nullable;

/**
 * Applies the {@code ca.set_bullet(...)} override: the projectile's ammo id is swapped for the one the
 * gun pack asked for, which is what TaCZ renders the bullet model and tracer from.
 */
@EventBusSubscriber(modid = TaCZCombatAnims.MOD_ID, bus = Bus.FORGE)
public final class BulletModelHandler {
    private static final java.util.Set<String> LOGGED_EFFECTS = java.util.concurrent.ConcurrentHashMap.newKeySet();

    private BulletModelHandler() {
    }

    @SubscribeEvent
    public static void onEntityJoin(EntityJoinLevelEvent event) {
        if (event.getLevel().isClientSide() || !(event.getEntity() instanceof EntityKineticBullet bullet)) {
            return;
        }
        // Directly-spawned effect bullets already carry an effect ammo id; never let the shot
        // allowance / set_bullet bookkeeping touch (or discard) them.
        if (com.taczcombatanims.combat.BulletEffectRegistry.of(bullet.getAmmoId()) != null) {
            return;
        }
        Player owner = shooterOf(bullet);
        if (owner == null) {
            return;
        }
        CombatStateStore.State state = CombatStateStore.peek(owner);
        if (state == null) {
            return;
        }

        // ★ 1.5.0: ca.set_shot_count(n) 限流(拆包 / 剑本体那两段只要一颗)
        long now = owner.level().getGameTime();
        if (!state.consumeShotAllowance(now)) {
            bullet.discard();
            return;
        }

        // ★ 1.5.0: ca.set_shot_dir(yaw, pitch, n) 强制飞行方向(子弹始终向下那种)
        float[] dir = state.consumeShotDirection();
        if (dir != null) {
            double speed = bullet.getDeltaMovement().length();
            if (speed < 1.0E-4D) {
                speed = 1.0D;
            }
            double yaw = Math.toRadians(owner.getYRot() + dir[0]);
            double pitch = Math.toRadians(Math.max(-89.9D, Math.min(89.9D, owner.getXRot() + dir[1])));
            Vec3 vec = new Vec3(
                    -Math.sin(yaw) * Math.cos(pitch),
                    -Math.sin(pitch),
                    Math.cos(yaw) * Math.cos(pitch)).scale(speed);
            bullet.setDeltaMovement(vec);
        }

        ResourceLocation ammoId = state.consumeBulletAmmo();
        if (ammoId == null) {
            return;
        }
        try {
            ((EntityKineticBulletAccessor) bullet).ca$setAmmoId(ammoId);
            // 特效子弹：fixed 模式让它停在原地（不飞行、不碰撞），靠生命周期自然消失
            var effect = com.taczcombatanims.combat.BulletEffectRegistry.of(ammoId);
            if (effect != null) {
                if (LOGGED_EFFECTS.add(ammoId.getPath())) {
                    TaCZCombatAnims.LOGGER.info("[BulletEffect] server effect bullet spawned: ammo={} owner={} life={} mode={}",
                            ammoId, owner.getName().getString(), effect.lifeTicks(), effect.mode());
                }
                // 特效子弹：无论 fixed / follow 都不飞行、不碰撞、不造成伤害；
                // 实际存在时间用特效表里的 life_ticks（12 秒 = 240 tick 之类）。
                EntityKineticBulletAccessor accessor = (EntityKineticBulletAccessor) bullet;
                bullet.setDeltaMovement(Vec3.ZERO);
                bullet.setNoGravity(true);
                bullet.noPhysics = true;
                accessor.ca$setLife(effect.lifeTicks());
                accessor.ca$setDamageModifier(0.0F);
            }
        } catch (Throwable t) {
            TaCZCombatAnims.LOGGER.warn("[TaCZ Combat Anims] failed to swap the bullet model", t);
        }
    }

    @Nullable
    private static Player shooterOf(EntityKineticBullet bullet) {
        Entity owner = bullet.getOwner();
        return owner instanceof Player player ? player : null;
    }
}
