package com.taczcombatanims.combat;

import com.tacz.guns.entity.EntityKineticBullet;
import com.taczcombatanims.TaCZCombatAnims;
import com.taczcombatanims.mixin.EntityKineticBulletAccessor;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

/**
 * Spawns a real, stationary TaCZ bullet entity used purely as an effect:
 * <ul>
 *   <li>position: shooter's eye + effect offset (x = right, y = up, z = along the view vector);</li>
 *   <li>facing: shooter's right (yaw + 90 degrees);</li>
 *   <li>pitch: the effect's fixed angle, positive = up (entity xRot = -angle);</li>
 *   <li>no velocity, no gravity, no collision, zero damage;</li>
 *   <li>lifetime: {@code life_ticks} from bullet_effects.json.</li>
 * </ul>
 */
public final class EffectBulletSpawner {
    private static final Set<String> LOGGED = ConcurrentHashMap.newKeySet();

    private EffectBulletSpawner() {
    }

    public static boolean spawn(LivingEntity shooter, @Nullable ResourceLocation ammoId) {
        BulletEffectRegistry.Effect effect = ammoId == null ? null : BulletEffectRegistry.of(ammoId);
        return spawn(shooter, ammoId, effect == null ? 0.0F : effect.pitch());
    }

    public static boolean spawn(LivingEntity shooter, @Nullable ResourceLocation ammoId, float angle) {
        if (shooter == null || ammoId == null) {
            return false;
        }
        BulletEffectRegistry.Effect effect = BulletEffectRegistry.of(ammoId);
        if (effect == null) {
            return false;
        }
        if (!(shooter.level() instanceof ServerLevel level)) {
            return false;
        }

        float yaw = shooter.getYRot();
        double yawRad = Math.toRadians(yaw);
        // 只取水平朝向：offset[2] 向前平移但不随抬头/低头改变高度（固定在腰间）
        Vec3 forward = new Vec3(-Math.sin(yawRad), 0.0D, Math.cos(yawRad));
        Vec3 right = new Vec3(-Math.cos(yawRad), 0.0D, -Math.sin(yawRad));
        float[] offset = effect.offset();
        // 实体出生点 = 玩家脚下 + [右, 上, 前]；当前 offset = [0, 0.9(腰间), 1.2(前方)]
        Vec3 pos = shooter.position()
                .add(right.scale(offset[0]))
                .add(0.0D, offset[1], 0.0D)
                .add(forward.scale(offset[2]));

        EntityKineticBullet bullet = new EntityKineticBullet(EntityKineticBullet.TYPE, level);
        // yaw + 90: faces the player's right; xRot = -angle so positive angle looks up
        bullet.moveTo(pos.x, pos.y, pos.z, yaw + 90.0F, -angle);
        bullet.setOwner(shooter);
        EntityKineticBulletAccessor accessor = (EntityKineticBulletAccessor) bullet;
        accessor.ca$setAmmoId(ammoId);
        accessor.ca$setLife(effect.lifeTicks());
        accessor.ca$setDamageModifier(0.0F);
        bullet.setDeltaMovement(Vec3.ZERO);
        bullet.setNoGravity(true);
        bullet.noPhysics = true;
        if (!level.addFreshEntity(bullet)) {
            return false;
        }
        if (LOGGED.add(ammoId.getPath())) {
            TaCZCombatAnims.LOGGER.info(
                    "[BulletEffect] spawned effect bullet: ammo={} yaw={} pitch={} pos={} life={}",
                    ammoId, yaw + 90.0F, angle, pos, effect.lifeTicks());
        }
        return true;
    }
}
