package com.taczcombatanims.api;

import com.tacz.guns.api.entity.IGunOperator;
import com.tacz.guns.api.entity.ShootResult;
import com.tacz.guns.api.item.IGun;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.function.Predicate;
import net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

/**
 * The combat / movement API gun pack scripts call.
 *
 * <p>Everything here is server authoritative and safe to call from either side: on the client the
 * mutating calls simply do nothing (the effects are applied by the server and replicated by vanilla
 * movement / damage handling), so a Lua script can call them unconditionally.
 *
 * <p>The vector convention follows the entity's <b>facing</b> (yaw), not the camera: "forward" is the
 * horizontal direction the player is looking along, "side" is the player's right, "up" is +Y.
 */
public final class CombatAnimsApi {
    private static final double GRAVITY_COMPENSATION = 0.0D;

    private CombatAnimsApi() {
    }

    // ------------------------------------------------------------------------------------------
    // movement
    // ------------------------------------------------------------------------------------------

    /** Horizontal forward unit vector from the entity's yaw. */
    public static Vec3 forwardVector(float yawDegrees) {
        double yaw = Math.toRadians(yawDegrees);
        return new Vec3(-Math.sin(yaw), 0.0D, Math.cos(yaw));
    }

    /** Horizontal right hand unit vector from the entity's yaw. */
    public static Vec3 rightVector(float yawDegrees) {
        double yaw = Math.toRadians(yawDegrees);
        return new Vec3(-Math.cos(yaw), 0.0D, -Math.sin(yaw));
    }

    /**
     * Gives the entity a velocity change in its own facing frame.
     *
     * @param forward metres per tick along the facing direction (negative = backwards)
     * @param up metres per tick upwards (negative = downwards)
     * @param side metres per tick to the player's right (negative = left)
     */
    public static boolean push(LivingEntity entity, double forward, double up, double side) {
        if (entity == null || entity.level().isClientSide()) {
            return false;
        }
        Vec3 impulse = forwardVector(entity.getYRot()).scale(forward)
                .add(rightVector(entity.getYRot()).scale(side))
                .add(0.0D, up + GRAVITY_COMPENSATION, 0.0D);
        if (impulse.lengthSqr() < 1.0E-6D) {
            return false;
        }
        entity.setDeltaMovement(entity.getDeltaMovement().add(impulse));
        entity.hurtMarked = true;
        entity.hasImpulse = true;
        // Vanilla only sends a velocity packet for players when they are *attacked*
        // (Player#attack -> ClientboundSetEntityMotionPacket). A server-side
        // setDeltaMovement on a player therefore never reaches their own client, which
        // made every dash a no-op in game while looking fine in the Lua unit tests.
        if (entity instanceof ServerPlayer serverPlayer) {
            serverPlayer.connection.send(new ClientboundSetEntityMotionPacket(serverPlayer));
        }
        return true;
    }

    public static boolean pushForward(LivingEntity entity, double forward) {
        return push(entity, forward, 0.0D, 0.0D);
    }

    public static boolean pushUp(LivingEntity entity, double up) {
        return push(entity, 0.0D, up, 0.0D);
    }

    public static boolean pushSide(LivingEntity entity, double side) {
        return push(entity, 0.0D, 0.0D, side);
    }

    /**
     * Pushes a <em>different</em> entity away from {@code source} - the knockback a gun pack wants on
     * the target it just hit. {@link #push} only moves the gun holder itself, and TaCZ's per-bullet
     * knockback cannot be overridden from a pack script, so melee skills that must throw the enemy
     * around (Vergilius 追随流向 / 闭嘴) need this.
     *
     * @param source usually the attacker; when null the target is pushed opposite its own facing
     * @param power  metres per tick along the line from {@code source} to the target
     * @param up     metres per tick upwards
     */
    public static boolean knockbackAway(@Nullable Entity source, @Nullable LivingEntity target, double power, double up) {
        if (target == null || target.level().isClientSide()) {
            return false;
        }
        Vec3 away;
        if (source != null) {
            Vec3 delta = target.position().subtract(source.position());
            delta = new Vec3(delta.x, 0.0D, delta.z);
            away = delta.lengthSqr() < 1.0E-6D ? forwardVector(target.getYRot()).scale(-1.0D) : delta.normalize();
        } else {
            away = forwardVector(target.getYRot()).scale(-1.0D);
        }
        Vec3 impulse = away.scale(power).add(0.0D, up + GRAVITY_COMPENSATION, 0.0D);
        if (impulse.lengthSqr() < 1.0E-6D) {
            return false;
        }
        target.setDeltaMovement(target.getDeltaMovement().add(impulse));
        target.hurtMarked = true;
        target.hasImpulse = true;
        return true;
    }

    // ------------------------------------------------------------------------------------------
    // being hit / dodge
    // ------------------------------------------------------------------------------------------

    /** @return ticks since the last accepted hit, or -1 when the entity was never hit */
    public static int ticksSinceHurt(LivingEntity entity) {
        if (entity == null) {
            return -1;
        }
        CombatStateStore.State state = CombatStateStore.peek(entity);
        if (state == null || state.getLastHurtTime() < 0L) {
            return -1;
        }
        long delta = entity.level().getGameTime() - state.getLastHurtTime();
        return delta < 0L ? 0 : (int) delta;
    }

    public static boolean isHurtRecently(LivingEntity entity, int windowTicks) {
        int since = ticksSinceHurt(entity);
        return since >= 0 && since <= Math.max(0, windowTicks);
    }

    /** Damage of the last accepted hit, 0 when the entity was never hit. */
    public static float lastHurtAmount(LivingEntity entity) {
        CombatStateStore.State state = entity == null ? null : CombatStateStore.peek(entity);
        return state == null ? 0.0F : state.getLastHurtAmount();
    }

    /**
     * @return ticks since the last hit that came from an actual attacker (mob melee, projectile, gun).
     *     Fall / fire / drowning damage does not count. An attack that was <b>dodged</b> still counts:
     *     the attacker is recorded before the dodge is resolved, so a counter-attack can answer a hit
     *     that never dealt damage. -1 when the entity was never attacked.
     */
    public static int ticksSinceAttacked(LivingEntity entity) {
        if (entity == null) {
            return -1;
        }
        CombatStateStore.State state = CombatStateStore.peek(entity);
        if (state == null || state.getLastAttackTime() < 0L) {
            return -1;
        }
        long delta = entity.level().getGameTime() - state.getLastAttackTime();
        return delta < 0L ? 0 : (int) delta;
    }

    public static boolean isAttackedRecently(LivingEntity entity, int windowTicks) {
        int since = ticksSinceAttacked(entity);
        return since >= 0 && since <= Math.max(0, windowTicks);
    }

    /**
     * The entity that landed the last attack on this living entity (the shooter for a projectile),
     * or null when the entity was never attacked. Pairs with {@link #teleportBehind} and
     * {@link #faceTarget} to build a counter-attack: counter-target, reposition, turn, hit.
     */
    @Nullable
    public static Entity lastAttacker(LivingEntity entity) {
        CombatStateStore.State state = entity == null ? null : CombatStateStore.peek(entity);
        return state == null ? null : state.getLastAttacker();
    }

    /** Horizontal distance to another entity, in blocks; -1 when either side is null. */
    public static double distanceTo(LivingEntity entity, @Nullable Entity target) {
        if (entity == null || target == null) {
            return -1.0D;
        }
        double dx = entity.getX() - target.getX();
        double dz = entity.getZ() - target.getZ();
        return Math.sqrt(dx * dx + dz * dz);
    }

    /**
     * Arms the dodge window: while it lasts, a hit whose damage is at most {@code threshold} is
     * cancelled with probability {@code chance}.
     *
     * @param singleUse when true the window closes after the first hit regardless of the roll
     *     ("只免疫单次伤害")
     */
    public static boolean armDodge(LivingEntity entity, float chance, float threshold, boolean singleUse, int durationTicks) {
        return armDodge(entity, chance, threshold, 0.0F, singleUse, durationTicks);
    }

    /**
     * Two tier version of {@link #armDodge(LivingEntity, float, float, boolean, int)}: a hit whose
     * damage is at most {@code guarantee} is always cancelled (no roll), while a hit up to {@code
     * threshold} is cancelled with probability {@code chance}.
     *
     * @param guarantee the guaranteed ("保底") threshold. Must be at most {@code threshold}; 0 or less
     *     disables the tier and leaves the plain single tier behaviour.
     */
    public static boolean armDodge(LivingEntity entity, float chance, float threshold, float guarantee,
            boolean singleUse, int durationTicks) {
        return armDodge(entity, chance, threshold, guarantee, false, singleUse, durationTicks);
    }

    /**
     * Full version: dodge window with a guaranteed tier and an optional attacker filter.
     *
     * @param attackerOnly when true, damage whose source has no attacking entity (fall, fire,
     *     drowning, starvation ...) is never dodged - only real attacks are.
     */
    public static boolean armDodge(LivingEntity entity, float chance, float threshold, float guarantee,
            boolean attackerOnly, boolean singleUse, int durationTicks) {
        return armDodge(entity, chance, threshold, guarantee, attackerOnly, singleUse, durationTicks, 0.0D);
    }

    /**
     * Full version: dodge window with a guaranteed tier, an optional attacker filter and a knockback
     * that replaces the vanilla one (a cancelled hit never knocks the entity back on its own).
     *
     * @param attackerOnly when true, damage whose source has no attacking entity (fall, fire,
     *     drowning, starvation ...) is never dodged - only real attacks are.
     * @param back blocks per tick to shove the entity away from its attacker when a dodge lands.
     */
    public static boolean armDodge(LivingEntity entity, float chance, float threshold, float guarantee,
            boolean attackerOnly, boolean singleUse, int durationTicks, double back) {
        if (entity == null || entity.level().isClientSide()) {
            return false;
        }
        CombatStateStore.of(entity).armDodge(chance, threshold, guarantee, attackerOnly, singleUse,
                entity.level().getGameTime(), durationTicks, back);
        return true;
    }

    // ------------------------------------------------------------------------------------------
    // sound
    // ------------------------------------------------------------------------------------------

    /**
     * Plays a registered sound event at the entity's position (server side).
     *
     * <p>The id must be a real sound <b>event</b>: the pack declares it in its own {@code
     * assets/<namespace>/sounds.json} and ships the ogg under {@code assets/<namespace>/sounds/...}.
     * This deliberately avoids TaCZ's gun-sound plumbing, which resolves names through the gun's
     * display file instead of the sound registry.
     */
    public static boolean playSound(LivingEntity entity, @Nullable String soundId, float volume, float pitch) {
        if (entity == null || entity.level().isClientSide() || soundId == null) {
            return false;
        }
        ResourceLocation id = ResourceLocation.tryParse(soundId);
        if (id == null) {
            return false;
        }
        SoundEvent event = SoundEvent.createVariableRangeEvent(id);
        entity.level().playSound(null, entity.getX(), entity.getY(), entity.getZ(), event,
                SoundSource.PLAYERS, Math.max(0.0F, volume), Math.max(0.0F, pitch));
        return true;
    }

    public static void releaseDodge(LivingEntity entity) {
        if (entity == null) {
            return;
        }
        CombatStateStore.State state = CombatStateStore.peek(entity);
        if (state != null) {
            state.disarmDodge();
        }
    }

    /**
     * Monotonic counter of successful dodges. A gun pack polls this and compares it with the value it
     * saw on the previous tick: a change means "a dodge just landed, play your feedback".
     */
    public static int dodgeSuccessCount(LivingEntity entity) {
        CombatStateStore.State state = entity == null ? null : CombatStateStore.peek(entity);
        return state == null ? 0 : state.getDodgeSuccessCount();
    }

    /**
     * Monotonic counter of failed dodges: the roll missed, or the hit was over the threshold and could
     * not be dodged at all (both are "the armed dodge did not save you").
     */
    public static int dodgeFailCount(LivingEntity entity) {
        CombatStateStore.State state = entity == null ? null : CombatStateStore.peek(entity);
        return state == null ? 0 : state.getDodgeFailCount();
    }

    // ------------------------------------------------------------------------------------------
    // facing
    // ------------------------------------------------------------------------------------------

    /** Rotates the entity's facing by the given amounts relative to where it already looks. */
    public static boolean rotateFacing(LivingEntity entity, float yawDegrees, float pitchDegrees) {
        if (entity == null) {
            return false;
        }
        float yaw = entity.getYRot() + yawDegrees;
        float pitch = clampPitch(entity.getXRot() + pitchDegrees);
        return forceLook(entity, yaw, pitch);
    }

    /**
     * Points the entity's facing (and head) at another entity's <b>eyes</b>.
     *
     * <p>Eyes, not the middle of the hitbox: aiming at {@code position() + height * 0.5} sends the
     * view at the feet of small mobs, and a gun pack that follows up with a shot then fires into the
     * ground.
     */
    public static boolean faceTarget(LivingEntity entity, @Nullable Entity target) {
        if (entity == null || target == null) {
            return false;
        }
        Vec3 from = entity.getEyePosition();
        Vec3 to = target.getEyePosition();
        Vec3 delta = to.subtract(from);
        double horizontal = Math.sqrt(delta.x * delta.x + delta.z * delta.z);
        float yaw = (float) (Math.toDegrees(Math.atan2(-delta.x, delta.z)));
        float pitch = (float) (-Math.toDegrees(Math.atan2(delta.y, horizontal)));
        return forceLook(entity, yaw, clampPitch(pitch));
    }

    /**
     * Turns the entity towards the target <b>horizontally only</b>: yaw is aimed at the target, the
     * entity's own pitch (仰俯角) is left untouched.
     *
     * <p>{@link #faceTarget} aims at the eyes and therefore also rewrites the pitch, which feels awful
     * when the player was already looking up or down - melee gun packs that teleport / dash around want
     * the camera to keep the player's own vertical aim.
     */
    public static boolean faceTargetHorizontal(LivingEntity entity, @Nullable Entity target) {
        if (entity == null || target == null) {
            return false;
        }
        Vec3 delta = target.position().subtract(entity.position());
        if (delta.x * delta.x + delta.z * delta.z < 1.0E-6D) {
            return false;
        }
        float yaw = (float) Math.toDegrees(Math.atan2(-delta.x, delta.z));
        return forceLook(entity, yaw, entity.getXRot());
    }

    private static boolean forceLook(LivingEntity entity, float yaw, float pitch) {
        entity.setYRot(yaw);
        entity.setYHeadRot(yaw);
        entity.setXRot(pitch);
        if (entity instanceof ServerPlayer player) {
            // the client owns its own rotation, so the only reliable way is a teleport packet
            player.connection.teleport(player.getX(), player.getY(), player.getZ(), yaw, pitch);
        } else {
            entity.setYBodyRot(yaw);
        }
        return true;
    }

    private static float clampPitch(float pitch) {
        return Math.max(-90.0F, Math.min(90.0F, pitch));
    }

    // ------------------------------------------------------------------------------------------
    // target marking
    // ------------------------------------------------------------------------------------------

    /** The entity closest to the centre of the view, up to {@code maxDistance} blocks away. */
    @Nullable
    public static Entity targetInView(LivingEntity entity, double maxDistance, double coneDegrees) {
        if (entity == null) {
            return null;
        }
        Vec3 eye = entity.getEyePosition();
        Vec3 look = entity.getLookAngle().normalize();
        double cosLimit = Math.cos(Math.toRadians(Math.max(0.0D, coneDegrees)));
        AABB box = entity.getBoundingBox().inflate(maxDistance);
        Entity best = null;
        double bestScore = Double.MAX_VALUE;
        for (Entity candidate : entity.level().getEntities(entity, box)) {
            if (!isValidTarget(entity, candidate)) {
                continue;
            }
            Vec3 delta = candidate.position().add(0.0D, candidate.getBbHeight() * 0.5D, 0.0D).subtract(eye);
            double distance = delta.length();
            if (distance < 1.0E-4D || distance > maxDistance) {
                continue;
            }
            double dot = delta.scale(1.0D / distance).dot(look);
            if (dot < cosLimit) {
                continue;
            }
            // prefer things close to the crosshair, then things that are close
            double score = (1.0D - dot) * 10.0D + distance;
            if (score < bestScore) {
                bestScore = score;
                best = candidate;
            }
        }
        return best;
    }

    public static Entity targetInView(LivingEntity entity, double maxDistance) {
        return targetInView(entity, maxDistance, 12.0D);
    }

    /** A random valid entity within {@code radius} blocks. */
    @Nullable
    public static Entity randomTarget(LivingEntity entity, double radius, @Nullable Predicate<Entity> filter) {
        if (entity == null) {
            return null;
        }
        AABB box = entity.getBoundingBox().inflate(radius);
        List<Entity> candidates = new ArrayList<>();
        for (Entity candidate : entity.level().getEntities(entity, box)) {
            if (!isValidTarget(entity, candidate)) {
                continue;
            }
            if (candidate.distanceTo(entity) > radius) {
                continue;
            }
            if (filter != null && !filter.test(candidate)) {
                continue;
            }
            candidates.add(candidate);
        }
        if (candidates.isEmpty()) {
            return null;
        }
        return candidates.get(entity.level().getRandom().nextInt(candidates.size()));
    }

    /**
     * Clears the target's hurt invulnerability so the next hit of a fast combo actually lands.
     *
     * <p>Vanilla gives a living entity ~10 ticks (0.5 s) of invulnerability after a hit. A melee combo
     * that lands two blows less than that apart loses the second one silently - the animation and the
     * burst both happen, the damage does not. Gun packs that author their own timing need this.
     */
    public static boolean clearInvulnerability(@Nullable LivingEntity target) {
        if (!isAliveTarget(target)) {
            return false;
        }
        target.invulnerableTime = 0;
        target.hurtTime = 0;
        return true;
    }

    /**
     * Makes this entity's attacks undodgeable for a short while - the target's dodge window is
     * shattered instead of rolling (Vergilius 超高温罗马短剑 counters Valencina's dodge).
     */
    public static boolean armDodgeBreak(LivingEntity attacker, int durationTicks) {
        if (attacker == null || attacker.level().isClientSide()) {
            return false;
        }
        CombatStateStore.of(attacker).armDodgeBreak(attacker.level().getGameTime(), durationTicks);
        return true;
    }

    /** The TaCZ gun id in this entity's main hand (e.g. {@code limbus:valencina}), or null. */
    @Nullable
    public static String mainHandGunId(@Nullable LivingEntity entity) {
        if (entity == null) {
            return null;
        }
        ItemStack stack = entity.getMainHandItem();
        IGun gun = IGun.getIGunOrNull(stack);
        if (gun == null) {
            return null;
        }
        ResourceLocation id = gun.getGunId(stack);
        return id == null ? null : id.toString();
    }

    /** True when {@code target} is still a valid thing to aim at (alive and not removed yet). */
    public static boolean isAliveTarget(@Nullable Entity target) {
        return target != null && target.isAlive() && !target.isRemoved();
    }

    private static boolean isValidTarget(LivingEntity self, Entity candidate) {
        if (candidate == self || !candidate.isAlive() || !candidate.isPickable()) {
            return false;
        }
        if (candidate instanceof Player player && player.isCreative() && player.isSpectator()) {
            return false;
        }
        return candidate.isAttackable() || candidate instanceof LivingEntity;
    }

    // ------------------------------------------------------------------------------------------
    // repositioning
    // ------------------------------------------------------------------------------------------

    /**
     * Moves the entity along the line between itself and the target.
     *
     * @param distance how far from the target to stop, measured towards the entity; a negative value
     *     overshoots and lands behind the target (relative to the current line)
     */
    public static boolean teleportBehind(LivingEntity entity, @Nullable Entity target, double distance) {
        if (entity == null || target == null || entity.level().isClientSide()) {
            return false;
        }
        Vec3 targetPos = target.position();
        Vec3 entityPos = entity.position();
        Vec3 direction = entityPos.subtract(targetPos);
        direction = new Vec3(direction.x, 0.0D, direction.z);
        if (direction.lengthSqr() < 1.0E-6D) {
            direction = forwardVector(target.getYRot()).scale(-1.0D);
        } else {
            direction = direction.normalize();
        }
        Vec3 destination = targetPos.add(direction.scale(distance));
        double y = findGroundY(entity, destination);
        if (entity instanceof ServerPlayer player) {
            player.connection.teleport(destination.x, y, destination.z, player.getYRot(), player.getXRot());
        } else {
            entity.teleportTo(destination.x, y, destination.z);
        }
        entity.setDeltaMovement(Vec3.ZERO);
        entity.hurtMarked = true;
        return true;
    }

    /**
     * Y coordinate (feet) to stand at near {@code destination}, or the destination's own Y as a last
     * resort.
     *
     * <p>Old behaviour scanned downwards from {@code +2} and returned the first position with air +
     * air above it - which is true almost anywhere in the air, so the entity ended up floating. This
     * one requires <b>solid ground directly below</b> and two blocks of clearance, and only then
     * returns that spot.
     */
    private static double findGroundY(LivingEntity entity, Vec3 destination) {
        if (!(entity.level() instanceof ServerLevel level)) {
            return destination.y;
        }
        net.minecraft.core.BlockPos base = net.minecraft.core.BlockPos.containing(destination.x,
                destination.y, destination.z);
        // start one above the anchor (slabs / stairs / snow layers) and walk downwards
        for (int dy = 1; dy >= -6; dy--) {
            net.minecraft.core.BlockPos feet = base.offset(0, dy, 0);
            if (isStandable(level, feet)) {
                return feet.getY();
            }
        }
        return destination.y;
    }

    /** Two blocks of passable space sitting on something solid. */
    private static boolean isStandable(ServerLevel level, net.minecraft.core.BlockPos feet) {
        net.minecraft.world.level.block.state.BlockState atFeet = level.getBlockState(feet);
        net.minecraft.world.level.block.state.BlockState atHead = level.getBlockState(feet.above());
        net.minecraft.world.level.block.state.BlockState below = level.getBlockState(feet.below());
        return atFeet.getCollisionShape(level, feet).isEmpty()
                && atHead.getCollisionShape(level, feet.above()).isEmpty()
                && !below.getCollisionShape(level, feet.below()).isEmpty();
    }

    // ------------------------------------------------------------------------------------------
    // health
    // ------------------------------------------------------------------------------------------

    public static float health(LivingEntity entity) {
        return entity == null ? 0.0F : entity.getHealth();
    }

    public static float maxHealth(LivingEntity entity) {
        return entity == null ? 0.0F : entity.getMaxHealth();
    }

    /** Runs {@code callback} the next time the entity's health drops to or below {@code threshold}. */
    public static boolean onHealthBelow(LivingEntity entity, float threshold, Runnable callback) {
        if (entity == null || callback == null || entity.level().isClientSide()) {
            return false;
        }
        CombatStateStore.of(entity).armHealthLow(threshold, callback);
        return true;
    }

    /** Runs {@code callback} the next time the entity's health reaches or exceeds {@code threshold}. */
    public static boolean onHealthAbove(LivingEntity entity, float threshold, Runnable callback) {
        if (entity == null || callback == null || entity.level().isClientSide()) {
            return false;
        }
        CombatStateStore.of(entity).armHealthHigh(threshold, callback);
        return true;
    }

    public static void clearHealthTriggers(LivingEntity entity) {
        CombatStateStore.State state = entity == null ? null : CombatStateStore.peek(entity);
        if (state != null) {
            state.disarmHealthTriggers();
        }
    }

    // ------------------------------------------------------------------------------------------
    // damage cap
    // ------------------------------------------------------------------------------------------

    /** Clamps every hit the entity takes to {@code cap} for the next {@code durationTicks} ticks. */
    public static boolean capDamage(LivingEntity entity, float cap, int durationTicks) {
        if (entity == null || entity.level().isClientSide()) {
            return false;
        }
        CombatStateStore.of(entity).armDamageCap(cap, entity.level().getGameTime(), durationTicks);
        return true;
    }

    public static void clearDamageCap(LivingEntity entity) {
        CombatStateStore.State state = entity == null ? null : CombatStateStore.peek(entity);
        if (state != null) {
            state.disarmDamageCap();
        }
    }

    // ------------------------------------------------------------------------------------------
    // bullet model
    // ------------------------------------------------------------------------------------------

    /**
     * Forces the bullets fired by this entity to use the given ammo item (which is what TaCZ uses for
     * the bullet model and tracer) for the next {@code shots} projectiles.
     *
     * @param ammoId full item id, e.g. {@code tacz:762x39}
     */
    public static boolean setBulletModel(LivingEntity entity, @Nullable ResourceLocation ammoId, int shots) {
        if (entity == null || entity.level().isClientSide()) {
            return false;
        }
        CombatStateStore.of(entity).setBulletAmmo(ammoId, shots);
        return true;
    }

    public static void clearBulletModel(LivingEntity entity) {
        CombatStateStore.State state = entity == null ? null : CombatStateStore.peek(entity);
        if (state != null) {
            state.setBulletAmmo(null, 0);
        }
    }

    // ------------------------------------------------------------------------------------------
    // skill linking (连携)
    // ------------------------------------------------------------------------------------------

    /**
     * Finds other players nearby whose held gun satisfies {@code gunFilter}.
     *
     * @param gunFilter lower case gun id or id path, {@code *} to accept any TaCZ gun
     */
    public static List<ServerPlayer> findLinkPartners(LivingEntity entity, double radius, String gunFilter) {
        List<ServerPlayer> result = new ArrayList<>();
        if (entity == null || !(entity.level() instanceof ServerLevel level)) {
            return result;
        }
        String filter = gunFilter == null ? "*" : gunFilter.toLowerCase(Locale.ENGLISH).trim();
        for (ServerPlayer candidate : level.players()) {
            if (candidate == entity || !candidate.isAlive() || candidate.isSpectator()) {
                continue;
            }
            if (candidate.distanceTo(entity) > radius) {
                continue;
            }
            ResourceLocation gunId = CombatAnimRegistryAccess.gunIdOf(candidate.getMainHandItem());
            if (gunId == null) {
                continue;
            }
            if (!filter.equals("*") && !filter.isEmpty()
                    && !filter.equals(gunId.toString().toLowerCase(Locale.ENGLISH))
                    && !filter.equals(gunId.getPath().toLowerCase(Locale.ENGLISH))) {
                continue;
            }
            result.add(candidate);
        }
        result.sort(Comparator.comparingDouble(candidate -> candidate.distanceTo(entity)));
        return result;
    }

    public static List<ServerPlayer> findLinkPartners(LivingEntity entity, double radius) {
        return findLinkPartners(entity, radius, "*");
    }

    /** Makes another living entity fire the gun it is holding (used by the link / combo API). */
    public static boolean forceShoot(LivingEntity entity) {
        if (entity == null || entity.level().isClientSide()) {
            return false;
        }
        try {
            IGunOperator operator = IGunOperator.fromLivingEntity(entity);
            ShootResult result = operator.shoot(entity::getXRot, entity::getYRot);
            return result == ShootResult.SUCCESS;
        } catch (Throwable t) {
            return false;
        }
    }

    /** Makes another living entity perform a TaCZ melee attack. */
    public static boolean forceMelee(LivingEntity entity) {
        if (entity == null || entity.level().isClientSide()) {
            return false;
        }
        try {
            IGunOperator.fromLivingEntity(entity).melee();
            return true;
        } catch (Throwable t) {
            return false;
        }
    }

    // ------------------------------------------------------------------------------------------
    // 1.5.0: melee key / hit confirmation / explosion / pin / directed damage / volley shaping
    // ------------------------------------------------------------------------------------------

    /** @return ticks since the last melee-key swing of {@code entity}, or -1 when never */
    public static long meleeTicks(@Nullable LivingEntity entity, long now) {
        if (entity == null) {
            return -1L;
        }
        CombatStateStore.State state = CombatStateStore.peek(entity);
        return state == null ? -1L : state.getMeleeTicks(now);
    }

    /** @return ticks since one of {@code entity}'s bullets last hit an entity, or -1 */
    public static long bulletHitTicks(@Nullable LivingEntity entity, long now) {
        if (entity == null) {
            return -1L;
        }
        CombatStateStore.State state = CombatStateStore.peek(entity);
        return state == null ? -1L : state.getBulletHitTicks(now);
    }

    /**
     * Creates an explosion at the entity's feet that never damages the entity itself.
     *
     * <p>Vanilla has no "friendly" explosion, so the health is snapshotted and restored right after -
     * the blast still hits everything else, including mobs and blocks.
     */
    public static boolean explode(@Nullable LivingEntity entity, float power, boolean fire) {
        if (entity == null || entity.level().isClientSide()) {
            return false;
        }
        float before = entity.getHealth();
        try {
            entity.level().explode(entity, entity.getX(), entity.getY() + 0.5D, entity.getZ(),
                    Math.max(0.0F, power), fire, Level.ExplosionInteraction.NONE);
        } catch (Throwable t) {
            return false;
        }
        if (entity.getHealth() < before) {
            entity.setHealth(before);
        }
        return true;
    }

    /**
     * Makes {@code target} unable to move or attack for {@code durationTicks}: the server drags it back
     * to its anchor every tick, and any hit it lands is cancelled by the combat handler.
     *
     * <p>Players are never pinned (that would fight the client's own position reconciliation).
     */
    public static boolean pin(@Nullable LivingEntity actor, @Nullable LivingEntity target, int durationTicks) {
        if (actor == null || target == null || actor.level().isClientSide() || target.level().isClientSide()) {
            return false;
        }
        if (target instanceof Player) {
            return false;
        }
        CombatStateStore.of(actor).pin(target, actor.level().getGameTime(), durationTicks);
        return true;
    }

    /**
     * Damages a specific entity.
     *
     * @param suppressCounter when true the target does not record the hit, so counter-attack logic
     *     keyed off "was I just hurt / attacked" never fires for it
     */
    public static boolean damage(@Nullable LivingEntity actor, @Nullable LivingEntity target, float amount,
            boolean suppressCounter) {
        if (actor == null || target == null || actor.level().isClientSide() || target.level().isClientSide()) {
            return false;
        }
        if (amount <= 0.0F) {
            return false;
        }
        if (suppressCounter) {
            CombatStateStore.of(target).suppressNextHurt();
        }
        DamageSource source = actor.damageSources().mobAttack(actor);
        if (actor instanceof Player player) {
            source = actor.damageSources().playerAttack(player);
        }
        target.invulnerableTime = 0;
        try {
            return target.hurt(source, amount);
        } catch (Throwable t) {
            return false;
        }
    }

    /**
     * Kills {@code target} outright, ignoring armor and invulnerability (vanilla generic_kill
     * damage bypasses both). Falls back to clearing health + die() if the damage was refused.
     */
    public static boolean forceKill(@Nullable LivingEntity actor, @Nullable LivingEntity target) {
        if (actor == null || target == null || actor.level().isClientSide() || target.level().isClientSide()) {
            return false;
        }
        if (!target.isAlive()) {
            return false;
        }
        DamageSource credited = actor instanceof Player player
                ? actor.damageSources().playerAttack(player)
                : actor.damageSources().mobAttack(actor);
        target.invulnerableTime = 0;
        try {
            target.hurt(actor.damageSources().genericKill(), Float.MAX_VALUE);
        } catch (Throwable ignored) {
        }
        if (target.isAlive()) {
            target.setHealth(0.0F);
            target.die(credited);
        }
        return !target.isAlive();
    }

    /** Limits the current volley to {@code shots} projectiles (0 = unlimited). */
    public static boolean setShotCount(@Nullable LivingEntity entity, int shots) {
        if (entity == null) {
            return false;
        }
        CombatStateStore.of(entity).setShotAllowance(shots, entity.level().getGameTime());
        return true;
    }

    /**
     * @return the entity's Y coordinate, or 0 when unknown. Gun packs use it to hold a target (or
     *     themselves) at a fixed height: compare against an anchor and push up / down by the delta.
     */
    public static double yOf(@Nullable LivingEntity entity) {
        return entity == null ? 0.0D : entity.getY();
    }

    /**
     * Forces the next {@code shots} projectiles to fly along the shooter's aim plus the given offsets,
     * ignoring the camera pitch (that is how a skill keeps its bullet pointing straight down).
     */
    public static boolean setShotDirection(@Nullable LivingEntity entity, float yawOffset, float pitchOffset,
            int shots) {
        if (entity == null) {
            return false;
        }
        CombatStateStore.of(entity).setShotDirection(yawOffset, pitchOffset, shots);
        return true;
    }

    /** Small indirection so the API class does not need the data package directly. */
    private static final class CombatAnimRegistryAccess {
        static ResourceLocation gunIdOf(ItemStack stack) {
            return com.taczcombatanims.util.GunIds.gunIdOf(stack);
        }

        static boolean isGun(ItemStack stack) {
            try {
                IGun iGun = IGun.getIGunOrNull(stack);
                return iGun != null && iGun.getGunId(stack) != null;
            } catch (Throwable t) {
                return false;
            }
        }
    }
}
