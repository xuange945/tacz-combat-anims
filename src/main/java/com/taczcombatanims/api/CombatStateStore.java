package com.taczcombatanims.api;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

/**
 * Server side bookkeeping for everything the combat API arms on a player: dodge windows, damage
 * caps, health triggers and bullet model overrides.
 *
 * <p>Server authoritative on purpose - the client is never trusted with any of it.
 */
public final class CombatStateStore {
    private static final Map<UUID, State> STATES = new ConcurrentHashMap<>();

    private CombatStateStore() {
    }

    public static State of(LivingEntity entity) {
        return STATES.computeIfAbsent(entity.getUUID(), uuid -> new State());
    }

    @Nullable
    public static State peek(LivingEntity entity) {
        return STATES.get(entity.getUUID());
    }

    public static void remove(LivingEntity entity) {
        STATES.remove(entity.getUUID());
    }

    public static void clear() {
        STATES.clear();
    }

    public static void tick(MinecraftServer server) {
        if (STATES.isEmpty()) {
            return;
        }
        long now = server.overworld() == null ? 0L : server.overworld().getGameTime();
        STATES.entrySet().removeIf(entry -> {
            State state = entry.getValue();
            ServerPlayer player = server.getPlayerList().getPlayer(entry.getKey());
            if (player == null) {
                // keep the state only while a dodge / cap window is still running
                return !state.hasLiveWindow(now);
            }
            state.tick(player, now);
            return false;
        });
    }

    public static final class State {
        /** game time of the last accepted hit, -1 when the entity was never hit */
        private long lastHurtTime = -1L;
        private float lastHurtAmount;

        /** game time of the last hit that came from an actual attacker (not fall / fire / drowning) */
        private long lastAttackTime = -1L;
        /** who landed that hit, so a gun pack can turn a counter-attack into a target */
        @Nullable
        private Entity lastAttacker;

        private boolean dodgeArmed;
        private float dodgeChance;
        private float dodgeThreshold;
        /** hits at or below this amount are always dodged; 0 disables the second tier */
        private float dodgeGuarantee;
        /** when true only damage that comes from an attacking entity can be dodged */
        private boolean dodgeAttackerOnly;
        private boolean dodgeSingleUse;
        private long dodgeExpireTime;
        /** blocks per tick the entity is shoved away from the attacker when a dodge lands */
        private double dodgeBack;

        /**
         * While running, this entity's own attacks cannot be dodged at all - the target's dodge window
         * is simply shattered (Vergilius / 超高温罗马短剑).
         */
        private long dodgeBreakExpireTime;
        /** diagnostics: the "handler saw an armed window" line is logged once per state */
        private boolean dodgeCheckLogged;

        private boolean damageCapArmed;
        private float damageCapValue;
        private long damageCapExpireTime;

        private boolean healLowArmed;
        private float healthLowThreshold;
        private Runnable onHealthLow;
        private boolean healHighArmed;
        private float healthHighThreshold;
        private Runnable onHealthHigh;

        @Nullable
        private ResourceLocation bulletAmmoId;
        private int bulletShots;

        private long lastDodgeTime = -1L;
        /** monotonic counters so a gun pack can poll for results and play its own feedback */
        private int dodgeSuccessCount;
        private int dodgeFailCount;

        /** free form per player script flags: the building block gun pack skills use to carry state */
        private final Map<String, Object> flags = new java.util.concurrent.ConcurrentHashMap<>();

        @Nullable
        private String pendingLinkSkill;

        public void setFlag(String name, @Nullable Object value) {
            if (value == null) {
                flags.remove(name);
            } else {
                flags.put(name, value);
            }
        }

        @Nullable
        public Object getFlag(String name) {
            return flags.get(name);
        }

        public void clearFlags() {
            flags.clear();
            pendingLinkSkill = null;
        }

        public void setPendingLinkSkill(@Nullable String skill) {
            this.pendingLinkSkill = skill;
        }

        /** @return the skill queued by another player's link attack, consumed on read */
        @Nullable
        public String consumePendingLinkSkill() {
            String skill = pendingLinkSkill;
            pendingLinkSkill = null;
            return skill;
        }


        public long getLastHurtTime() {
            return lastHurtTime;
        }

        public float getLastHurtAmount() {
            return lastHurtAmount;
        }

        public void markHurt(long gameTime, float amount) {
            this.lastHurtTime = gameTime;
            this.lastHurtAmount = amount;
        }

        public long getLastAttackTime() {
            return lastAttackTime;
        }

        /** Records a hit that came from an attacking entity (mob, projectile, gun). */
        public void markAttacked(long gameTime, @Nullable Entity attacker) {
            this.lastAttackTime = gameTime;
            this.lastAttacker = attacker;
        }

        /** The entity that landed the last attack, or null. Cleared by {@link #clearAttacker()}. */
        @Nullable
        public Entity getLastAttacker() {
            return lastAttacker;
        }

        public void clearAttacker() {
            this.lastAttacker = null;
        }

        // ---- dodge break -------------------------------------------------------------------

        /** Makes this entity's attacks undodgeable for {@code durationTicks} ticks (game time units). */
        public void armDodgeBreak(long now, int durationTicks) {
            long until = now + Math.max(1, durationTicks);
            if (until > this.dodgeBreakExpireTime) {
                this.dodgeBreakExpireTime = until;
            }
        }

        public boolean isDodgeBreakArmed(long now) {
            return this.dodgeBreakExpireTime > 0L && now < this.dodgeBreakExpireTime;
        }

        // ---- dodge -------------------------------------------------------------------------

        public void armDodge(float chance, float threshold, boolean singleUse, long now, int durationTicks) {
            armDodge(chance, threshold, 0.0F, singleUse, now, durationTicks);
        }

        /**
         * @param guarantee hits whose damage is at most this are cancelled unconditionally, without a
         *     roll ("保底必闪"). Crawls under {@code threshold}; 0 or less turns the tier off.
         */
        public void armDodge(float chance, float threshold, float guarantee, boolean singleUse, long now,
                int durationTicks) {
            armDodge(chance, threshold, guarantee, false, singleUse, now, durationTicks);
        }

        /**
         * @param attackerOnly when true fall / fire / drowning style damage (a source without an
         *     attacking entity) is never dodged, only actual attacks are.
         */
        public void armDodge(float chance, float threshold, float guarantee, boolean attackerOnly,
                boolean singleUse, long now, int durationTicks) {
            armDodge(chance, threshold, guarantee, attackerOnly, singleUse, now, durationTicks, 0.0D);
        }

        /**
         * @param back blocks per tick the entity is shoved away from its attacker when a dodge lands.
         *     0 keeps the entity in place (the vanilla knockback never happens, the hit is cancelled).
         */
        public void armDodge(float chance, float threshold, float guarantee, boolean attackerOnly,
                boolean singleUse, long now, int durationTicks, double back) {
            this.dodgeArmed = true;
            this.dodgeChance = Math.max(0.0F, Math.min(1.0F, chance));
            this.dodgeThreshold = threshold;
            this.dodgeGuarantee = Math.max(0.0F, guarantee);
            this.dodgeAttackerOnly = attackerOnly;
            this.dodgeSingleUse = singleUse;
            this.dodgeExpireTime = now + Math.max(1, durationTicks);
            this.dodgeBack = Math.max(0.0D, back);
        }

        public double getDodgeBack() {
            return dodgeBack;
        }

        /** @return true the first time it is called, so the handler can log a one-shot diagnostic */
        public boolean markDodgeCheckLogged() {
            if (dodgeCheckLogged) {
                return false;
            }
            dodgeCheckLogged = true;
            return true;
        }

        public void disarmDodge() {
            this.dodgeArmed = false;
        }

        public boolean isDodgeArmed(long now) {
            return dodgeArmed && now <= dodgeExpireTime;
        }

        public float getDodgeChance() {
            return dodgeChance;
        }

        public float getDodgeThreshold() {
            return dodgeThreshold;
        }

        /** Damage amount at or below which a hit is always dodged; 0 when the tier is disabled. */
        public float getDodgeGuarantee() {
            return dodgeGuarantee;
        }

        /** True when only damage with an attacking entity may be dodged. */
        public boolean isDodgeAttackerOnly() {
            return dodgeAttackerOnly;
        }

        public boolean isDodgeSingleUse() {
            return dodgeSingleUse;
        }

        public void markDodged(long now) {
            this.lastDodgeTime = now;
            if (dodgeSingleUse) {
                this.dodgeArmed = false;
            }
        }

        public long getLastDodgeTime() {
            return lastDodgeTime;
        }

        /** Records the outcome of a dodge roll so the gun pack can play its own feedback. */
        public void markDodgeResult(boolean dodged) {
            if (dodged) {
                dodgeSuccessCount++;
            } else {
                dodgeFailCount++;
            }
        }

        public int getDodgeSuccessCount() {
            return dodgeSuccessCount;
        }

        public int getDodgeFailCount() {
            return dodgeFailCount;
        }

        // ---- melee key / bullet hits / shot shaping -----------------------------------------
        // 1.5.0: added for the Laevatain pack (melee key poll, hit confirmation, one-bullet shots,
        // forced flight direction, pinning and single-target damage).

        /** game time of the last melee-key swing, -1 when it never happened */
        private long lastMeleeTime = -1L;
        /** game time of the last time one of this entity's bullets hit something, -1 when never */
        private long lastBulletHitTime = -1L;

        /** 0 = unlimited, >0 = shots left in this volley, -1 = exhausted (reset next tick) */
        private int shotAllowance;
        private long shotAllowanceExpire = -1L;

        private float shotYawOffset;
        private float shotPitchOffset;
        private int shotDirShots;

        /** one-shot: the next damage this entity takes is not recorded as hurt / attacked */
        private boolean suppressNextHurt;

        /** this entity itself is pinned until then: its attacks are cancelled */
        private long pinnedUntil;

        /** entities this player pinned: dragged back to their anchor every tick */
        private final List<Pin> pinned = new ArrayList<>();

        public void markMelee(long gameTime) {
            this.lastMeleeTime = gameTime;
        }

        /** @return ticks since the last melee-key press, or -1 when never pressed */
        public long getMeleeTicks(long now) {
            return lastMeleeTime < 0L ? -1L : Math.max(0L, now - lastMeleeTime);
        }

        public void markBulletHit(long gameTime) {
            this.lastBulletHitTime = gameTime;
        }

        /** @return ticks since one of this entity's bullets last hit an entity, or -1 */
        public long getBulletHitTicks(long now) {
            return lastBulletHitTime < 0L ? -1L : Math.max(0L, now - lastBulletHitTime);
        }

        /** Limits how many projectiles the current volley may keep; 0 restores unlimited. */
        public void setShotAllowance(int shots, long now) {
            this.shotAllowance = Math.max(0, shots);
            this.shotAllowanceExpire = this.shotAllowance == 0 ? -1L : now + 1L;
        }

        /** @return true when this projectile may spawn (the allowance is consumed) */
        public boolean consumeShotAllowance(long now) {
            if (shotAllowance == 0) {
                return true;
            }
            if (now > shotAllowanceExpire) {
                shotAllowance = 0;
                return true;
            }
            if (shotAllowance > 0) {
                if (--shotAllowance == 0) {
                    shotAllowance = -1;
                }
                return true;
            }
            return false;
        }

        /** Forces the next {@code shots} projectiles to fly along the shooter's angles plus offsets. */
        public void setShotDirection(float yawOffset, float pitchOffset, int shots) {
            this.shotYawOffset = yawOffset;
            this.shotPitchOffset = pitchOffset;
            this.shotDirShots = Math.max(1, shots);
        }

        /** @return {yawOffset, pitchOffset} for the next projectile, or null */
        @Nullable
        public float[] consumeShotDirection() {
            if (shotDirShots <= 0) {
                return null;
            }
            if (--shotDirShots <= 0) {
                shotDirShots = 0;
            }
            return new float[] {shotYawOffset, shotPitchOffset};
        }

        public void suppressNextHurt() {
            this.suppressNextHurt = true;
        }

        /** @return true once, when the next damage must not be recorded */
        public boolean consumeSuppressHurt() {
            if (!suppressNextHurt) {
                return false;
            }
            suppressNextHurt = false;
            return true;
        }

        /** Pins the target at its current position; it cannot move while pinned. */
        public void pin(LivingEntity target, long now, int durationTicks) {
            if (target == null || target.level().isClientSide()) {
                return;
            }
            long until = now + Math.max(1, durationTicks);
            for (Pin pin : pinned) {
                if (pin.entity == target) {
                    pin.expires = Math.max(pin.expires, until);
                    CombatStateStore.of(target).setPinned(until);
                    return;
                }
            }
            Vec3 pos = target.position();
            pinned.add(new Pin(target, pos.x, pos.y, pos.z, until));
            CombatStateStore.of(target).setPinned(until);
        }

        /** Marks this very entity as pinned (its own attacks are cancelled until then). */
        public void setPinned(long until) {
            this.pinnedUntil = Math.max(this.pinnedUntil, until);
        }

        public boolean isSelfPinned(long now) {
            return pinnedUntil > now;
        }

        /** @return true while {@code target} is pinned by this player */
        public boolean isPinned(LivingEntity target, long now) {
            for (Pin pin : pinned) {
                if (pin.entity == target) {
                    return now <= pin.expires;
                }
            }
            return false;
        }

        void tickPins(long now) {
            if (pinned.isEmpty()) {
                return;
            }
            pinned.removeIf(pin -> {
                LivingEntity entity = pin.entity;
                if (entity == null || !entity.isAlive() || now > pin.expires) {
                    return true;
                }
                if (entity.level().isClientSide()) {
                    return true;
                }
                entity.setPos(pin.x, pin.y, pin.z);
                entity.setDeltaMovement(Vec3.ZERO);
                entity.hurtMarked = true;
                return false;
            });
        }

        private static final class Pin {
            final LivingEntity entity;
            final double x;
            final double y;
            final double z;
            long expires;

            Pin(LivingEntity entity, double x, double y, double z, long expires) {
                this.entity = entity;
                this.x = x;
                this.y = y;
                this.z = z;
                this.expires = expires;
            }
        }

        // ---- damage cap --------------------------------------------------------------------

        public void armDamageCap(float cap, long now, int durationTicks) {
            this.damageCapArmed = true;
            this.damageCapValue = Math.max(0.0F, cap);
            this.damageCapExpireTime = now + Math.max(1, durationTicks);
        }

        public void disarmDamageCap() {
            this.damageCapArmed = false;
        }

        public boolean isDamageCapArmed(long now) {
            return damageCapArmed && now <= damageCapExpireTime;
        }

        public float getDamageCapValue() {
            return damageCapValue;
        }

        // ---- health triggers ---------------------------------------------------------------

        public void armHealthLow(float threshold, Runnable callback) {
            this.healLowArmed = true;
            this.healthLowThreshold = threshold;
            this.onHealthLow = callback;
        }

        public void armHealthHigh(float threshold, Runnable callback) {
            this.healHighArmed = true;
            this.healthHighThreshold = threshold;
            this.onHealthHigh = callback;
        }

        public void disarmHealthTriggers() {
            this.healLowArmed = false;
            this.healHighArmed = false;
            this.onHealthLow = null;
            this.onHealthHigh = null;
        }

        // ---- bullet model ------------------------------------------------------------------

        public void setBulletAmmo(@Nullable ResourceLocation ammoId, int shots) {
            this.bulletAmmoId = ammoId;
            this.bulletShots = ammoId == null ? 0 : Math.max(1, shots);
        }

        /** @return the ammo id to force onto the next bullet, or null; consumes one charge */
        @Nullable
        public ResourceLocation consumeBulletAmmo() {
            if (bulletAmmoId == null || bulletShots <= 0) {
                return null;
            }
            if (--bulletShots <= 0) {
                bulletAmmoId = null;
            }
            return bulletAmmoId;
        }

        boolean hasLiveWindow(long now) {
            return isDodgeArmed(now) || isDamageCapArmed(now) || healLowArmed || healHighArmed
                    || bulletAmmoId != null || pinnedUntil > now;
        }

        void tick(ServerPlayer player, long now) {
            tickPins(now);
            if (dodgeArmed && now > dodgeExpireTime) {
                dodgeArmed = false;
            }
            if (damageCapArmed && now > damageCapExpireTime) {
                damageCapArmed = false;
            }
            float health = player.getHealth();
            if (healLowArmed && health <= healthLowThreshold) {
                healLowArmed = false;
                Runnable callback = onHealthLow;
                if (callback != null) {
                    callback.run();
                }
            }
            if (healHighArmed && health >= healthHighThreshold) {
                healHighArmed = false;
                Runnable callback = onHealthHigh;
                if (callback != null) {
                    callback.run();
                }
            }
        }
    }
}
