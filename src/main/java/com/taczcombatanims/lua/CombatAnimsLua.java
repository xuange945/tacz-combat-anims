package com.taczcombatanims.lua;

import com.mojang.logging.LogUtils;
import com.tacz.guns.item.ModernKineticGunScriptAPI;
import com.taczcombatanims.api.CombatAnimsApi;
import com.taczcombatanims.api.CombatStateStore;
import java.util.List;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import org.jetbrains.annotations.Nullable;
import org.luaj.vm2.LuaTable;
import org.luaj.vm2.LuaValue;
import org.luaj.vm2.Varargs;
import org.luaj.vm2.lib.VarArgFunction;
import org.luaj.vm2.lib.jse.CoerceJavaToLua;
import org.slf4j.Logger;

/**
 * Installs the {@code ca} table (alias {@code tacz_combat_anims}) into TaCZ's Lua sandbox, which is
 * what makes the whole API reachable from a gun pack's {@code *_logic.lua}.
 *
 * <pre>{@code
 * local M = {}
 * function M.shoot(api)
 *     api:shootOnce(api:isShootingNeedConsumeAmmo())
 *     ca.push_forward(api, 0.6)           -- dash forward along the facing direction
 *     ca.dodge(api, 0.35, 6, true, 40)    -- 35% chance to ignore hits of 6 or less for 2 s
 *     ca.dodge(api, 0.95, 30, false, 10, 14)  -- 14 以下必闪;14~30 有 95% 概率闪掉
 *     ca.dodge(api, 0.95, 30, false, 10, 14, true)  -- 同上,但坠落/火焰/溺水不闪
 *     ca.dodge(api, 0.95, 30, false, 10, 14, true, 0.6)  -- 再让被闪掉的那一下把自己弹开
 *     ca.play_sound(api, "limbus:valencina.dodge_ok", 1.0, 1.0)
 * end
 * return M
 * }</pre>
 *
 * <p>Every function tolerates being called on the wrong side: the mutating ones return {@code false}
 * and the lookups return {@code nil}. Both {@code ca.push(api, ...)} (the api object) and
 * {@code ca.push(api, ...)} with an explicit entity handle are understood.
 */
public final class CombatAnimsLua {
    public static final String TABLE_NAME = "ca";
    public static final String TABLE_ALIAS = "tacz_combat_anims";
    private static final Logger LOGGER = LogUtils.getLogger();

    private CombatAnimsLua() {
    }

    public static void install(@Nullable LuaValue globals) {
        if (globals == null) {
            return;
        }
        try {
            LuaTable table = new LuaTable();

            // ---- movement ----------------------------------------------------------------
            table.set("push", fn(CombatAnimsLua::push));
            table.set("push_forward", fn(CombatAnimsLua::pushForward));
            table.set("push_up", fn(CombatAnimsLua::pushUp));
            table.set("push_side", fn(CombatAnimsLua::pushSide));
            table.set("knockback", fn(CombatAnimsLua::knockback));

            // ---- being hit / dodge -------------------------------------------------------
            table.set("is_hurt", fn(CombatAnimsLua::isHurt));
            table.set("hurt_ticks", fn(CombatAnimsLua::hurtTicks));
            table.set("last_damage", fn(CombatAnimsLua::lastDamage));
            table.set("is_attacked", fn(CombatAnimsLua::isAttacked));
            table.set("attack_ticks", fn(CombatAnimsLua::attackTicks));
            table.set("last_attacker", fn(CombatAnimsLua::lastAttacker));
            table.set("distance_to", fn(CombatAnimsLua::distanceTo));
            table.set("is_alive", fn(CombatAnimsLua::isAlive));
            table.set("holding_gun", fn(CombatAnimsLua::holdingGun));
            table.set("clear_iframes", fn(CombatAnimsLua::clearIframes));
            table.set("dodge", fn(CombatAnimsLua::dodge));
            table.set("dodge_off", fn(CombatAnimsLua::dodgeOff));
            table.set("ignore_dodge", fn(CombatAnimsLua::ignoreDodge));
            table.set("dodge_success_count", fn(CombatAnimsLua::dodgeSuccessCount));
            table.set("dodge_fail_count", fn(CombatAnimsLua::dodgeFailCount));

            // ---- sound / diagnostics -----------------------------------------------------
            table.set("play_sound", fn(CombatAnimsLua::playSound));
            table.set("log", fn(CombatAnimsLua::log));

            // ---- facing ------------------------------------------------------------------
            table.set("rotate_facing", fn(CombatAnimsLua::rotateFacing));
            table.set("face", fn(CombatAnimsLua::face));
            table.set("face_horizontal", fn(CombatAnimsLua::faceHorizontal));
            table.set("facing_yaw", fn(CombatAnimsLua::facingYaw));

            // ---- targets -----------------------------------------------------------------
            table.set("target_in_view", fn(CombatAnimsLua::targetInView));
            table.set("target_random", fn(CombatAnimsLua::targetRandom));
            table.set("teleport_behind", fn(CombatAnimsLua::teleportBehind));

            // ---- values / state ----------------------------------------------------------
            table.set("health", fn(CombatAnimsLua::health));
            table.set("max_health", fn(CombatAnimsLua::maxHealth));
            table.set("on_health_below", fn(CombatAnimsLua::onHealthBelow));
            table.set("on_health_above", fn(CombatAnimsLua::onHealthAbove));
            table.set("damage_cap", fn(CombatAnimsLua::damageCap));
            table.set("damage_cap_off", fn(CombatAnimsLua::damageCapOff));
            table.set("set_bullet", fn(CombatAnimsLua::setBullet));
            table.set("clear_bullet", fn(CombatAnimsLua::clearBullet));
            table.set("spawn_fx", fn(CombatAnimsLua::spawnFx));
            table.set("force_kill", fn(CombatAnimsLua::forceKill));

            // ---- skill linking -----------------------------------------------------------
            table.set("find_partners", fn(CombatAnimsLua::findPartners));
            table.set("force_shoot", fn(CombatAnimsLua::forceShoot));
            table.set("force_melee", fn(CombatAnimsLua::forceMelee));
            table.set("link_attack", fn(CombatAnimsLua::linkAttack));
            table.set("link_skill", fn(CombatAnimsLua::linkSkill));

            // ---- generic per player flags ------------------------------------------------
            table.set("set_flag", fn(CombatAnimsLua::setFlag));
            table.set("get_flag", fn(CombatAnimsLua::getFlag));
            table.set("clear_flags", fn(CombatAnimsLua::clearFlags));

            // ---- 1.5.0: melee key / hit confirm / explosion / pin / directed damage -------
            table.set("melee_ticks", fn(CombatAnimsLua::meleeTicks));
            table.set("bullet_hit_ticks", fn(CombatAnimsLua::bulletHitTicks));
            table.set("explode", fn(CombatAnimsLua::explode));
            table.set("pin", fn(CombatAnimsLua::pin));
            table.set("damage", fn(CombatAnimsLua::damage));
            table.set("set_shot_count", fn(CombatAnimsLua::setShotCount));
            table.set("set_shot_dir", fn(CombatAnimsLua::setShotDir));
            table.set("y_of", fn(CombatAnimsLua::yOf));

            globals.set(TABLE_NAME, table);
            globals.set(TABLE_ALIAS, table);
            LOGGER.info("[TaCZ Combat Anims] combat API installed into the gun pack Lua sandbox as '{}'", TABLE_NAME);
        } catch (Throwable t) {
            LOGGER.error("[TaCZ Combat Anims] failed to install the Lua API", t);
        }
    }

    // ------------------------------------------------------------------------------------------
    // plumbing
    // ------------------------------------------------------------------------------------------

    private interface Body {
        Varargs invoke(Varargs args);
    }

    private static VarArgFunction fn(Body body) {
        return new VarArgFunction() {
            @Override
            public Varargs invoke(Varargs args) {
                try {
                    return body.invoke(args);
                } catch (Throwable t) {
                    LOGGER.warn("[TaCZ Combat Anims] Lua API call failed", t);
                    return LuaValue.FALSE;
                }
            }
        };
    }

    @Nullable
    private static Object raw(LuaValue value) {
        if (value == null || !value.isuserdata()) {
            return null;
        }
        return value.touserdata();
    }

    /** The acting entity: either a gun pack api object or an entity handle. */
    @Nullable
    private static LivingEntity self(Varargs args) {
        Object first = raw(args.arg1());
        if (first instanceof ModernKineticGunScriptAPI api) {
            return api.getShooter();
        }
        if (first instanceof LivingEntity living) {
            return living;
        }
        return null;
    }

    @Nullable
    private static Entity entity(LuaValue value) {
        Object raw = raw(value);
        return raw instanceof Entity entity ? entity : null;
    }

    @Nullable
    private static LivingEntity living(LuaValue value) {
        Object raw = raw(value);
        return raw instanceof LivingEntity living ? living : null;
    }

    private static LuaValue of(@Nullable Entity entity) {
        return entity == null ? LuaValue.NIL : CoerceJavaToLua.coerce(entity);
    }

    // ------------------------------------------------------------------------------------------
    // implementations
    // ------------------------------------------------------------------------------------------

    private static Varargs push(Varargs args) {
        LivingEntity self = self(args);
        if (self == null) {
            return LuaValue.FALSE;
        }
        return LuaValue.valueOf(CombatAnimsApi.push(self,
                args.arg(2).optdouble(0.0D), args.arg(3).optdouble(0.0D), args.arg(4).optdouble(0.0D)));
    }

    private static Varargs pushForward(Varargs args) {
        LivingEntity self = self(args);
        return LuaValue.valueOf(self != null && CombatAnimsApi.pushForward(self, args.arg(2).optdouble(0.0D)));
    }

    private static Varargs pushUp(Varargs args) {
        LivingEntity self = self(args);
        return LuaValue.valueOf(self != null && CombatAnimsApi.pushUp(self, args.arg(2).optdouble(0.0D)));
    }

    private static Varargs pushSide(Varargs args) {
        LivingEntity self = self(args);
        return LuaValue.valueOf(self != null && CombatAnimsApi.pushSide(self, args.arg(2).optdouble(0.0D)));
    }

    /**
     * {@code ca.knockback(api, target, power[, up])} - throws {@code target} away from the gun holder.
     * Same units as {@code ca.push} (metres per tick added to the current velocity).
     */
    private static Varargs knockback(Varargs args) {
        LivingEntity self = self(args);
        Entity target = entity(args.arg(2));
        if (!(target instanceof LivingEntity living)) {
            return LuaValue.FALSE;
        }
        double power = args.arg(3).optdouble(1.0D);
        double up = args.arg(4).optdouble(0.0D);
        return LuaValue.valueOf(CombatAnimsApi.knockbackAway(self, living, power, up));
    }

    private static Varargs isHurt(Varargs args) {
        LivingEntity self = self(args);
        return LuaValue.valueOf(self != null && CombatAnimsApi.isHurtRecently(self, args.arg(2).optint(10)));
    }

    private static Varargs hurtTicks(Varargs args) {
        LivingEntity self = self(args);
        return LuaValue.valueOf(self == null ? -1 : CombatAnimsApi.ticksSinceHurt(self));
    }

    private static Varargs lastDamage(Varargs args) {
        LivingEntity self = self(args);
        return LuaValue.valueOf(self == null ? 0.0D : CombatAnimsApi.lastHurtAmount(self));
    }

    /** Attack only version of {@link #isHurt}: fall / fire / drowning damage does not count. */
    private static Varargs isAttacked(Varargs args) {
        LivingEntity self = self(args);
        return LuaValue.valueOf(self != null && CombatAnimsApi.isAttackedRecently(self, args.arg(2).optint(10)));
    }

    private static Varargs attackTicks(Varargs args) {
        LivingEntity self = self(args);
        return LuaValue.valueOf(self == null ? -1 : CombatAnimsApi.ticksSinceAttacked(self));
    }

    /**
     * {@code local target = ca.last_attacker(api)} - the entity that last hit the shooter, or nil.
     * Feed it straight into {@code ca.teleport_behind} / {@code ca.face}.
     */
    private static Varargs lastAttacker(Varargs args) {
        LivingEntity self = self(args);
        return self == null ? LuaValue.NIL : of(CombatAnimsApi.lastAttacker(self));
    }

    /** {@code ca.distance_to(api, target)} - horizontal distance in blocks, -1 when unknown. */
    private static Varargs distanceTo(Varargs args) {
        LivingEntity self = self(args);
        return LuaValue.valueOf(CombatAnimsApi.distanceTo(self, entity(args.arg(2))));
    }

    /** {@code ca.is_alive(api, target)} - 目标是否还活着(死掉/已移除的实体不能再当目标)。 */
    private static Varargs isAlive(Varargs args) {
        return LuaValue.valueOf(CombatAnimsApi.isAliveTarget(entity(args.arg(2))));
    }

    /**
     * {@code ca.holding_gun(api, target)} - 目标主手那把 TaCZ 枪械的 id(如 {@code limbus:valencina});
     * 不是枪时返回 nil。用来做"命中特定武器持有者"的彩蛋。
     */
    private static Varargs holdingGun(Varargs args) {
        Entity target = entity(args.arg(2));
        if (!(target instanceof LivingEntity living)) {
            return LuaValue.NIL;
        }
        String id = CombatAnimsApi.mainHandGunId(living);
        return id == null ? LuaValue.NIL : LuaValue.valueOf(id);
    }

    /**
     * {@code ca.clear_iframes(api, target)} - 清掉目标的受击无敌帧。
     * 连段里两下间隔小于 0.5 秒时,第二下会被原版无敌帧吃掉,开火前先清一次。
     */
    private static Varargs clearIframes(Varargs args) {
        Entity target = entity(args.arg(2));
        if (!(target instanceof LivingEntity living)) {
            return LuaValue.FALSE;
        }
        return LuaValue.valueOf(CombatAnimsApi.clearInvulnerability(living));
    }

    private static Varargs dodge(Varargs args) {
        LivingEntity self = self(args);
        if (self == null) {
            return LuaValue.FALSE;
        }
        float chance = (float) args.arg(2).optdouble(0.3D);
        float threshold = (float) args.arg(3).optdouble(4.0D);
        boolean singleUse = args.arg(4).optboolean(true);
        int duration = args.arg(5).optint(20);
        // optional 6th argument: 保底 threshold, hits at or below it never roll at all
        float guarantee = (float) args.arg(6).optdouble(0.0D);
        // optional 7th argument: only real attacks count (no fall / fire / drowning dodging)
        boolean attackerOnly = args.arg(7).optboolean(false);
        // optional 8th argument: blocks per tick to be shoved away from the attacker on a dodge
        double back = args.arg(8).optdouble(0.0D);
        return LuaValue.valueOf(
                CombatAnimsApi.armDodge(self, chance, threshold, guarantee, attackerOnly, singleUse, duration, back));
    }

    private static Varargs dodgeOff(Varargs args) {
        LivingEntity self = self(args);
        if (self != null) {
            CombatAnimsApi.releaseDodge(self);
        }
        return LuaValue.TRUE;
    }

    /**
     * {@code ca.ignore_dodge(api[, ticks])} - 在这段时间(默认 20 tick)内,自己的攻击【无法被闪避】,
     * 目标的闪避窗口会被直接打碎(维吉里乌斯对瓦伦希娜)。
     */
    private static Varargs ignoreDodge(Varargs args) {
        LivingEntity self = self(args);
        if (self == null) {
            return LuaValue.FALSE;
        }
        return LuaValue.valueOf(CombatAnimsApi.armDodgeBreak(self, args.arg(2).optint(20)));
    }

    /** Monotonic counter: compare it with last tick's value to know a dodge just landed. */
    private static Varargs dodgeSuccessCount(Varargs args) {
        LivingEntity self = self(args);
        return LuaValue.valueOf(self == null ? 0 : CombatAnimsApi.dodgeSuccessCount(self));
    }

    private static Varargs dodgeFailCount(Varargs args) {
        LivingEntity self = self(args);
        return LuaValue.valueOf(self == null ? 0 : CombatAnimsApi.dodgeFailCount(self));
    }

    /**
     * {@code ca.play_sound(api, "limbus:valencina.dodge_ok", 1.0, 1.0)} - plays a real sound event at
     * the shooter's position. The id has to be declared in the pack's own {@code sounds.json}.
     */
    private static Varargs playSound(Varargs args) {
        LivingEntity self = self(args);
        if (self == null) {
            return LuaValue.FALSE;
        }
        String id = args.arg(2).optjstring("");
        float volume = (float) args.arg(3).optdouble(1.0D);
        float pitch = (float) args.arg(4).optdouble(1.0D);
        return LuaValue.valueOf(CombatAnimsApi.playSound(self, id, volume, pitch));
    }

    /** {@code ca.log(api, "text")} - one INFO line in the log, for diagnosing pack behaviour. */
    private static Varargs log(Varargs args) {
        LOGGER.info("[TaCZ Combat Anims][pack] {}", args.arg(2).optjstring(""));
        return LuaValue.TRUE;
    }

    private static Varargs rotateFacing(Varargs args) {
        LivingEntity self = self(args);
        if (self == null) {
            return LuaValue.FALSE;
        }
        return LuaValue.valueOf(CombatAnimsApi.rotateFacing(self,
                (float) args.arg(2).optdouble(0.0D), (float) args.arg(3).optdouble(0.0D)));
    }

    private static Varargs face(Varargs args) {
        LivingEntity self = self(args);
        Entity target = entity(args.arg(2));
        return LuaValue.valueOf(self != null && CombatAnimsApi.faceTarget(self, target));
    }

    /**
     * {@code ca.face_horizontal(api, target)} - 只把水平朝向转向目标,保留玩家自己的仰俯角。
     */
    private static Varargs faceHorizontal(Varargs args) {
        LivingEntity self = self(args);
        Entity target = entity(args.arg(2));
        return LuaValue.valueOf(self != null && CombatAnimsApi.faceTargetHorizontal(self, target));
    }

    private static Varargs facingYaw(Varargs args) {
        LivingEntity self = self(args);
        return LuaValue.valueOf(self == null ? 0.0D : self.getYRot());
    }

    private static Varargs targetInView(Varargs args) {
        LivingEntity self = self(args);
        if (self == null) {
            return LuaValue.NIL;
        }
        double distance = args.arg(2).optdouble(16.0D);
        double cone = args.arg(3).optdouble(12.0D);
        return of(CombatAnimsApi.targetInView(self, distance, cone));
    }

    private static Varargs targetRandom(Varargs args) {
        LivingEntity self = self(args);
        if (self == null) {
            return LuaValue.NIL;
        }
        double radius = args.arg(2).optdouble(12.0D);
        boolean playersOnly = args.arg(3).optboolean(false);
        return of(CombatAnimsApi.randomTarget(self, radius,
                playersOnly ? candidate -> candidate instanceof Player : null));
    }

    private static Varargs teleportBehind(Varargs args) {
        LivingEntity self = self(args);
        Entity target = entity(args.arg(2));
        double distance = args.arg(3).optdouble(1.5D);
        return LuaValue.valueOf(self != null && CombatAnimsApi.teleportBehind(self, target, distance));
    }

    private static Varargs health(Varargs args) {
        LivingEntity self = self(args);
        return LuaValue.valueOf(self == null ? 0.0D : CombatAnimsApi.health(self));
    }

    private static Varargs maxHealth(Varargs args) {
        LivingEntity self = self(args);
        return LuaValue.valueOf(self == null ? 0.0D : CombatAnimsApi.maxHealth(self));
    }

    private static Varargs onHealthBelow(Varargs args) {
        LivingEntity self = self(args);
        LuaValue callback = args.arg(3);
        if (self == null || callback.isnil()) {
            return LuaValue.FALSE;
        }
        float threshold = (float) args.arg(2).optdouble(6.0D);
        return LuaValue.valueOf(CombatAnimsApi.onHealthBelow(self, threshold, () -> {
            try {
                callback.call(CoerceJavaToLua.coerce(self));
            } catch (Throwable t) {
                LOGGER.warn("[TaCZ Combat Anims] health callback failed", t);
            }
        }));
    }

    private static Varargs onHealthAbove(Varargs args) {
        LivingEntity self = self(args);
        LuaValue callback = args.arg(3);
        if (self == null || callback.isnil()) {
            return LuaValue.FALSE;
        }
        float threshold = (float) args.arg(2).optdouble(18.0D);
        return LuaValue.valueOf(CombatAnimsApi.onHealthAbove(self, threshold, () -> {
            try {
                callback.call(CoerceJavaToLua.coerce(self));
            } catch (Throwable t) {
                LOGGER.warn("[TaCZ Combat Anims] health callback failed", t);
            }
        }));
    }

    private static Varargs damageCap(Varargs args) {
        LivingEntity self = self(args);
        if (self == null) {
            return LuaValue.FALSE;
        }
        float cap = (float) args.arg(2).optdouble(4.0D);
        int duration = args.arg(3).optint(20);
        return LuaValue.valueOf(CombatAnimsApi.capDamage(self, cap, duration));
    }

    private static Varargs damageCapOff(Varargs args) {
        LivingEntity self = self(args);
        if (self != null) {
            CombatAnimsApi.clearDamageCap(self);
        }
        return LuaValue.TRUE;
    }

    private static Varargs setBullet(Varargs args) {
        LivingEntity self = self(args);
        if (self == null) {
            return LuaValue.FALSE;
        }
        String id = args.arg(2).optjstring("");
        ResourceLocation ammoId = id.isEmpty() ? null : ResourceLocation.tryParse(id);
        int shots = args.arg(3).optint(1);
        return LuaValue.valueOf(CombatAnimsApi.setBulletModel(self, ammoId, shots));
    }

    /** ca.spawn_fx(api, ammoId[, angle]): spawns a stationary, zero-damage TaCZ bullet entity. */
    private static Varargs spawnFx(Varargs args) {
        LivingEntity self = self(args);
        if (self == null) {
            return LuaValue.FALSE;
        }
        String id = args.arg(2).optjstring("");
        ResourceLocation ammoId = id.isEmpty() ? null : ResourceLocation.tryParse(id);
        if (args.arg(3).isnumber()) {
            return LuaValue.valueOf(com.taczcombatanims.combat.EffectBulletSpawner.spawn(
                    self, ammoId, (float) args.arg(3).optdouble(0.0D)));
        }
        return LuaValue.valueOf(com.taczcombatanims.combat.EffectBulletSpawner.spawn(self, ammoId));
    }

    /** ca.force_kill(api, target): kills the target ignoring armor (and invulnerability). */
    private static Varargs forceKill(Varargs args) {
        LivingEntity self = self(args);
        LivingEntity target = living(args.arg(2));
        if (self == null || target == null) {
            return LuaValue.FALSE;
        }
        return LuaValue.valueOf(CombatAnimsApi.forceKill(self, target));
    }

    private static Varargs clearBullet(Varargs args) {
        LivingEntity self = self(args);
        if (self != null) {
            CombatAnimsApi.clearBulletModel(self);
        }
        return LuaValue.TRUE;
    }

    private static Varargs findPartners(Varargs args) {
        LivingEntity self = self(args);
        LuaTable result = new LuaTable();
        if (self == null) {
            return result;
        }
        double radius = args.arg(2).optdouble(8.0D);
        String filter = args.arg(3).optjstring("*");
        List<net.minecraft.server.level.ServerPlayer> partners = CombatAnimsApi.findLinkPartners(self, radius, filter);
        int index = 1;
        for (net.minecraft.server.level.ServerPlayer partner : partners) {
            result.set(index++, CoerceJavaToLua.coerce(partner));
        }
        return result;
    }

    private static Varargs forceShoot(Varargs args) {
        Entity target = entity(args.arg(2));
        if (!(target instanceof LivingEntity living)) {
            LivingEntity self = self(args);
            return LuaValue.valueOf(self != null && CombatAnimsApi.forceShoot(self));
        }
        return LuaValue.valueOf(CombatAnimsApi.forceShoot(living));
    }

    private static Varargs forceMelee(Varargs args) {
        Entity target = entity(args.arg(2));
        if (!(target instanceof LivingEntity living)) {
            LivingEntity self = self(args);
            return LuaValue.valueOf(self != null && CombatAnimsApi.forceMelee(self));
        }
        return LuaValue.valueOf(CombatAnimsApi.forceMelee(living));
    }

    /**
     * {@code ca.link_attack(api, partner, "skill_name")} - queues the skill on the partner and makes
     * them fire; their gun pack reads it back with {@code ca.link_skill(api)}.
     */
    private static Varargs linkAttack(Varargs args) {
        Entity partner = entity(args.arg(2));
        String skill = args.arg(3).optjstring("");
        if (!(partner instanceof LivingEntity living)) {
            return LuaValue.FALSE;
        }
        CombatStateStore.of(living).setPendingLinkSkill(skill.isEmpty() ? null : skill);
        boolean fired = CombatAnimsApi.forceShoot(living);
        return LuaValue.valueOf(fired);
    }

    private static Varargs linkSkill(Varargs args) {
        LivingEntity self = self(args);
        if (self == null) {
            return LuaValue.NIL;
        }
        String skill = CombatStateStore.of(self).consumePendingLinkSkill();
        return skill == null ? LuaValue.NIL : LuaValue.valueOf(skill);
    }

    private static Varargs setFlag(Varargs args) {
        LivingEntity self = self(args);
        if (self == null) {
            return LuaValue.FALSE;
        }
        String name = args.arg(2).optjstring("");
        if (name.isEmpty()) {
            return LuaValue.FALSE;
        }
        LuaValue value = args.arg(3);
        Object stored = null;
        if (value.isboolean()) {
            stored = value.toboolean();
        } else if (value.isnumber()) {
            stored = value.todouble();
        } else if (value.isstring()) {
            stored = value.tojstring();
        }
        CombatStateStore.of(self).setFlag(name, stored);
        return LuaValue.TRUE;
    }

    private static Varargs getFlag(Varargs args) {
        LivingEntity self = self(args);
        if (self == null) {
            return LuaValue.NIL;
        }
        CombatStateStore.State state = CombatStateStore.peek(self);
        Object value = state == null ? null : state.getFlag(args.arg(2).optjstring(""));
        if (value instanceof Boolean bool) {
            return LuaValue.valueOf(bool);
        }
        if (value instanceof Number number) {
            return LuaValue.valueOf(number.doubleValue());
        }
        if (value instanceof String string) {
            return LuaValue.valueOf(string);
        }
        return LuaValue.NIL;
    }

    private static Varargs clearFlags(Varargs args) {
        LivingEntity self = self(args);
        if (self != null) {
            CombatStateStore.State state = CombatStateStore.peek(self);
            if (state != null) {
                state.clearFlags();
            }
        }
        return LuaValue.TRUE;
    }

    // ------------------------------------------------------------------------------------------
    // 1.5.0 additions (Laevatain): melee key, hit confirmation, explosion, pin, directed damage,
    // volley shaping. All of them follow the same contract: server only, silent false/nil otherwise.
    // ------------------------------------------------------------------------------------------

    private static Varargs meleeTicks(Varargs args) {
        LivingEntity self = self(args);
        if (self == null) {
            return LuaValue.valueOf(-1);
        }
        return LuaValue.valueOf(CombatAnimsApi.meleeTicks(self, self.level().getGameTime()));
    }

    private static Varargs bulletHitTicks(Varargs args) {
        LivingEntity self = self(args);
        if (self == null) {
            return LuaValue.valueOf(-1);
        }
        return LuaValue.valueOf(CombatAnimsApi.bulletHitTicks(self, self.level().getGameTime()));
    }

    private static Varargs explode(Varargs args) {
        LivingEntity self = self(args);
        if (self == null) {
            return LuaValue.FALSE;
        }
        float power = (float) args.arg(2).optdouble(4.0D);
        boolean fire = args.arg(3).optboolean(false);
        return LuaValue.valueOf(CombatAnimsApi.explode(self, power, fire));
    }

    private static Varargs pin(Varargs args) {
        LivingEntity self = self(args);
        LivingEntity target = living(args.arg(2));
        int ticks = args.arg(3).optint(40);
        return LuaValue.valueOf(CombatAnimsApi.pin(self, target, ticks));
    }

    private static Varargs damage(Varargs args) {
        LivingEntity self = self(args);
        LivingEntity target = living(args.arg(2));
        float amount = (float) args.arg(3).optdouble(0.0D);
        boolean suppress = args.arg(4).optboolean(true);
        return LuaValue.valueOf(CombatAnimsApi.damage(self, target, amount, suppress));
    }

    private static Varargs setShotCount(Varargs args) {
        LivingEntity self = self(args);
        int shots = args.arg(2).optint(0);
        return LuaValue.valueOf(CombatAnimsApi.setShotCount(self, shots));
    }

    private static Varargs setShotDir(Varargs args) {
        LivingEntity self = self(args);
        if (self == null) {
            return LuaValue.FALSE;
        }
        float yaw = (float) args.arg(2).optdouble(0.0D);
        float pitch = (float) args.arg(3).optdouble(0.0D);
        int shots = args.arg(4).optint(1);
        return LuaValue.valueOf(CombatAnimsApi.setShotDirection(self, yaw, pitch, shots));
    }

    private static Varargs yOf(Varargs args) {
        LivingEntity self = self(args);
        return LuaValue.valueOf(CombatAnimsApi.yOf(self));
    }
}
