package com.taczcombatanims.client;

import com.mojang.logging.LogUtils;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.world.entity.player.Player;
import org.jetbrains.annotations.Nullable;
import org.slf4j.Logger;

/**
 * Yes Steve Model bridge: make a player's YSM model play a named animation.
 *
 * <p>Uses YSM's own "animation roulette" entry point
 * ({@code oo0OoO00oOoo000O0000o0oo(String)}) through the player model capability. That method
 * validates the name against the model's own animation list, so a model that does not ship
 * {@code <weapon>_<animation>} simply ignores the call - exactly the "如果没有相应定位组则不处理"
 * behaviour we want, and it never throws.
 *
 * <p><b>Play it once.</b> YSM's entry point always restarts the clip from frame 0, so touching it
 * every client tick makes the model snap back to the first frame over and over - visually that reads
 * as twitching while TaCZ's own animation keeps running. This class therefore only calls into YSM
 * when a clip actually starts, and uses the pending window purely as bookkeeping: to remember what is
 * playing, to suppress a restart of the same clip, and to expire the entry on its own.
 *
 * <p>No class of this file may be touched before {@link YsmSupport#AVAILABLE} is known to be true: the
 * YSM types only appear inside method bodies, so the class loads fine when YSM is absent and the guard
 * keeps the code that would link them from ever running.
 */
public final class YsmAnimationBridge {
    private static final Logger LOGGER = LogUtils.getLogger();
    private static final Map<UUID, Pending> PENDING = new HashMap<>();
    /** clip names already reported once at INFO, so a session log lists what the mod asked YSM to play */
    private static final Set<String> LOGGED = new HashSet<>();
    /** clip<-thief pairs already reported once, so takeover diagnostics do not spam */
    private static final Set<String> LOGGED_OVERRIDE = new HashSet<>();
    /** clip names whose one-shot "what does YSM report" probe has been printed */
    private static final Set<String> probed = new HashSet<>();

    // ---- YSM animation-state registration ------------------------------------------------
    // YSM builds every pose from a registered state list: (name, layer, priority, condition).
    // Its own locomotion states (idle/walk/run/sneak/...) sit at priority 0..2 on the default
    // layer, and "attacked" demonstrates the way to override them: the *override* layer at
    // priority 2. Registering our clip on the override layer with a much higher priority makes
    // YSM itself hold the pose for as long as our clip is active - no per-tick re-triggering,
    // nothing for walking / sneaking / attacking to interrupt.
    /**
     * YSM 的 State 构造器会把优先级 {@code Mth.clamp(n, 0, 4)} 截断，而求值是从 0 到 4 顺序遍历、
     * <b>首个命中即胜出</b>——所以数字越小越先被检查。曾经这里写 100，被截成 4（最低优先级），
     * 于是只要玩家在走动，YSM 的 walk(3)/idle(4) 就会抢先命中，我们的 clip 永远轮不到。
     * 现在用 0，并在注册后插到该桶首位（见 moveToFront）。
     */
    private static final int STATE_PRIORITY = 0;
    @Nullable
    private static java.lang.reflect.Method stateRegister;
    @Nullable
    private static Object stateOverrideLayer;
    /** null = not probed yet, TRUE = registration works, FALSE = fall back to the roulette call */
    @Nullable
    private static Boolean stateMode;
    private static final Set<String> statesRegistered = new HashSet<>();
    /**
     * YSM 状态名 -> 已经把 predicate 包过一层。压制可以重复跑（每注册一个新状态补一次），
     * 靠这个集合保证同一个状态不会被包两层。
     */
    private static final Set<String> suppressedNames = new HashSet<>();

    /** suppress_states 模式下只静音这些「持械动作」状态，绝不碰移动/待机。 */
    /** 待机/移动类状态：只有 suppress_locomotion 打开时才一起静音。 */
    private static final java.util.List<String> LOCOMOTION_STATES = java.util.List.of(
            "idle", "walk", "run", "sprint", "sneak", "sneaking", "attacked");

    /**
     * 我们的 clip 是否正在播、且开始不超过 {@code maxAgeMs}。
     * 用来给「静音待机」加上限，避免模型里没有对应片段时被长时间定住。
     */
    private static boolean clipActiveWithin(@Nullable Player player, long maxAgeMs) {
        if (player == null) {
            return false;
        }
        Pending pending = PENDING.get(player.getUUID());
        if (pending == null) {
            return PlayerAnimatorSupport.AVAILABLE
                    && player instanceof AbstractClientPlayer client
                    && PlayerAnimatorBackend.isPlaying(client);
        }
        long age = (long) (System.currentTimeMillis() - lastStartMillis.getOrDefault(player.getUUID(), 0L));
        return age >= 0 && age <= maxAgeMs;
    }

    /** 每个玩家的 clip 起始毫秒（给 clipActiveWithin 用）。 */
    private static final java.util.Map<java.util.UUID, Long> lastStartMillis = new java.util.concurrent.ConcurrentHashMap<>();

    private static final java.util.List<String> COMBAT_STATES_ONLY = java.util.List.of(
            "fire", "swing", "use", "hold_mainhand", "hold_offhand", "aim", "reload");
    /** 已经包过的原版谓词（按身份比较），避免同一次注册里套两层、同时允许模型重载后重新包。 */
    private static final java.util.Set<java.util.function.BiPredicate<?, ?>> wrappedPredicates =
            java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<>());
    /**
     * Per clip: {times YSM evaluated our condition, times it matched}. Empty match count means the
     * registration never reached YSM's per-frame evaluation, which is a different problem from
     * "evaluated but did not match" - the log line says which one it is.
     */
    private static final Map<String, int[]> stateStats = new HashMap<>();
    private static final Set<String> stateLiveLogged = new HashSet<>();

    /**
     * Only a re-submit that lands essentially in the same instant as the previous one is ignored
     * (TaCZ occasionally reports one animation twice). Anything later is a genuine new move - the
     * player swinging the same skill again must replay the clip.
     */
    private static final int SAME_CLIP_GUARD_TICKS = 2;

    /**
     * How many times a clip may be re-requested after something else took the pose over (YSM's own
     * locomotion layer, or its built-in TaCZ melee / gun layer, win the moment they become active).
     * Each re-request restarts the clip from frame 0, so this is capped and spaced out - fighting
     * forever, or every tick, would look exactly like the twitching we removed.
     */
    private static final int MAX_REASSERTS = 4;

    /** Minimum client ticks between two re-requests of the same clip. */
    private static final int REASSERT_INTERVAL_TICKS = 10;

    /** Monotonic client tick counter, used by {@link #SAME_CLIP_GUARD_TICKS}. */
    private static int clientTicks;

    private YsmAnimationBridge() {
    }

    /**
     * Starts a YSM animation.
     *
     * <p>Two routes, in order:
     * <ol>
     *   <li><b>Registered state</b> (preferred): the clip name is registered once as a YSM animation
     *       state on the override layer with a high priority, and the "is it active" condition is our
     *       own pending entry. YSM then drives the pose itself for as long as the entry lives, so
     *       walking / sneaking / attacking cannot interrupt it and nothing has to be re-triggered.</li>
     *   <li><b>Roulette entry</b> (fallback, older YSM or a signature mismatch): play it once and let
     *       {@link #tick()} handle takeovers. YSM restarts from frame 0 on every call, so this path
     *       must never fire per tick.</li>
     * </ol>
     *
     * <p>A request for the very same clip that arrives within {@link #SAME_CLIP_GUARD_TICKS} ticks is
     * a duplicate submit and is ignored.
     *
     * @param animationName YSM animation name, e.g. {@code murasame_melee1}
     * @param ticks how long the request stays on record
     */
    public static boolean request(@Nullable AbstractClientPlayer player, String animationName, int ticks) {
        if (player == null || animationName == null || animationName.isEmpty() || !YsmSupport.AVAILABLE) {
            return false;
        }
        // 1.6.9: 默认不接管模型（yml.drive_model = false）。注册状态 + 静音别人这两件事
        // 在模型片段不完整时只会造成「四肢被固定 / 待机与招式叠加」，交给 YSM 自己最稳。
        try {
            if (!com.taczcombatanims.config.CombatAnimsConfig.COMMON.driveModel.get()) {
                return false;
            }
        } catch (Throwable ignored) {
            return false;
        }
        // 1.7.3: 轮盘模式下 registerState 会提前返回，压制逻辑原本永远不执行（日志里没有
        // YSM suppression 行）。这里补一次，保证 suppress_states 在两种模式下都生效。
        try {
            applySuppression();
        } catch (Throwable ignored) {
        }
        UUID id = player.getUUID();
        int window = Math.max(1, ticks);

        Pending pending = PENDING.get(id);
        if (pending != null
                && animationName.equals(pending.animationName)
                && clientTicks - pending.lastStartTick <= SAME_CLIP_GUARD_TICKS) {
            // duplicate submit of the clip that just started: keep it alive, do not restart it
            pending.remainingTicks = window;
            LOGGER.debug("[TaCZ Combat Anims] YSM animation '{}' duplicate submit, not restarted", animationName);
            return true;
        }

        // route 1: register the clip as a YSM animation state (idempotent, best effort)
        registerState(animationName);

        // route 2 is still used until YSM proves it evaluates our state: without evidence that the
        // registration took effect, skipping the roulette call would mean "no animation at all".
        if (!stateDriven()) {
            boolean played = play(player, animationName);
            if (!played) {
                return false;
            }
        }
        PENDING.put(id, new Pending(animationName, window, clientTicks));
        lastStartMillis.put(id, System.currentTimeMillis());
        if (LOGGED.add(animationName)) {
            LOGGER.info("[TaCZ Combat Anims] YSM animation '{}' started ({})", animationName,
                    stateDriven() ? "registered state" : "roulette");
        }
        return true;
    }

    /**
     * Registers {@code clipName} as a YSM animation state on the override layer (see the field
     * comments). Idempotent and best effort: any mismatch with the installed YSM version just switches
     * this bridge back to the roulette entry point.
     *
     * @return true when the clip is now driven by YSM itself
     */
    private static boolean registerState(String clipName) {
        // 1.7.1: 默认走轮盘直接播（1.1.0~1.1.17 的行为），不注册状态列表。
        try {
            if (!com.taczcombatanims.config.CombatAnimsConfig.COMMON.useStates.get()) {
                stateMode = Boolean.FALSE;
            }
        } catch (Throwable ignored) {
            stateMode = Boolean.FALSE;
        }
        if (Boolean.FALSE.equals(stateMode)) {
            return false;
        }
        if (stateMode == null) {
            try {
                Class<?> states = Class.forName("com.elfmcys.yesstevemodel.OOoOOoOO00ooo0Ooo0o000O0");
                Class<?> layerEnum = Class.forName("com.elfmcys.yesstevemodel.OooOO0OOOoO0oOO0OOOO0Ooo");
                // same layer YSM uses for "attacked": the one that beats locomotion
                Object overrideLayer = layerEnum.getField("o0OOooo0o0OO00OoOOOo0o0O").get(null);
                java.lang.reflect.Method register = states.getDeclaredMethod("Oo0Oo0o00O00Oo0OOoOOoooo",
                        String.class, layerEnum, int.class, java.util.function.BiPredicate.class);
                register.setAccessible(true);
                stateRegister = register;
                stateOverrideLayer = overrideLayer;
                stateMode = Boolean.TRUE;
            } catch (Throwable t) {
                stateMode = Boolean.FALSE;
                LOGGER.warn("[TaCZ Combat Anims] YSM state registration unavailable ({}), "
                        + "falling back to the roulette animation", t.toString());
                return false;
            }
        }
        if (statesRegistered.contains(clipName)) {
            return true;
        }
        try {
            java.util.function.BiPredicate<Player, Object> active = (player, ignored) -> {
                boolean on = isClipActive(player, clipName);
                int[] stats = stateStats.computeIfAbsent(clipName, k -> new int[2]);
                stats[0]++;
                if (on) {
                    stats[1]++;
                }
                if (stats[0] == 200 && stateLiveLogged.add(clipName)) {
                    LOGGER.info("[TaCZ Combat Anims] YSM state evaluated '{}': {} times, matched {}",
                            clipName, stats[0], stats[1]);
                }
                return on;
            };
            stateRegister.invoke(null, clipName, stateOverrideLayer, STATE_PRIORITY, active);
            moveToFront(clipName);
            statesRegistered.add(clipName);
            applySuppression();
            LOGGER.info("[TaCZ Combat Anims] YSM state registered: '{}' (override layer, priority {})",
                    clipName, STATE_PRIORITY);
            return true;
        } catch (Throwable t) {
            stateMode = Boolean.FALSE;
            LOGGER.warn("[TaCZ Combat Anims] YSM state registration failed ({}), "
                    + "falling back to the roulette animation", t.toString());
            return false;
        }
    }


    /**
     * 把刚注册的状态挪到 priority 桶的首位：YSM 的 register 是 append，同桶内先注册的先命中，
     * 而我们的 state 是后注册的，不挪的话会被桶里已有的同优先级状态压住。
     */
    private static void moveToFront(String clipName) {
        try {
            Object[] buckets = ysmBuckets();
            if (buckets == null) {
                return;
            }
            for (Object bucket : buckets) {
                if (!(bucket instanceof java.util.List<?> list)) {
                    continue;
                }
                @SuppressWarnings("unchecked")
                java.util.List<Object> typed = (java.util.List<Object>) list;
                for (int i = 0; i < typed.size(); i++) {
                    if (clipName.equals(nameOf(typed.get(i)))) {
                        if (i > 0) {
                            Object state = typed.remove(i);
                            typed.add(0, state);
                        }
                        return;
                    }
                }
            }
        } catch (Throwable t) {
            LOGGER.debug("[TaCZ Combat Anims] could not move YSM state to front", t);
        }
    }

    /**
     * 按配置停用 YSM 动画：把这些状态的 predicate 包一层 —— 我们的 clip 活跃时返回 false，
     * 否则照旧调用原 predicate。
     *
     * <p>{@code ysm.suppress_all = true}（默认）时压制<b>所有</b>状态，只有
     * {@code ysm.keep_animations}（默认 main/parallel/pre_parallel 核心层）和我们自己注册的
     * 状态例外；{@code suppress_all = false} 时退回按名字清单压制。
     *
     * <p>YSM 的 State 字段是 final，所以这里重建一个同 name/layer/priority 的新状态对象
     * 替换掉列表元素，不改变 YSM 自己的求值结构。每注册一个新状态都会补跑一次（幂等）。
     */
    private static void applySuppression() {
        boolean all;
        boolean muteLocomotion = false;
        java.util.List<? extends String> names;
        java.util.List<? extends String> keep;
        try {
            com.taczcombatanims.config.CombatAnimsConfig.Common cfg =
                    com.taczcombatanims.config.CombatAnimsConfig.COMMON;
            // 1.6.4: 总开关 (suppress.enabled) 关着时仍然做「按名单静音 YSM 自己的战斗状态」，
            // 否则 YSM 的 swing/hold 会压过我们注册的状态，自定义第三人称招式动画根本播不出来。
            // 只有 suppress_all（连招式以外的一切都停）仍然需要总开关。
            if (!cfg.suppression.get() && !cfg.suppressStates.get()) {
                return;
            }
            all = cfg.suppression.get() && cfg.suppressAll.get();
            // 只有「我们招式 vs YSM 自己的持械动作」才需要让位：枪械以外的一切（idle/walk/run/
            // sneak/attacked）都必须保留，否则模型没有片段可播时会被我们压成静止姿势。
            names = cfg.suppression.get()
                    ? cfg.suppressAnimations.get()
                    : COMBAT_STATES_ONLY;
            muteLocomotion = cfg.suppressLocomotion.get();
            if (muteLocomotion) {
                java.util.List<String> merged = new java.util.ArrayList<>(names);
                merged.addAll(LOCOMOTION_STATES);
                names = merged;
            }
            keep = cfg.keepAnimations.get();
        } catch (Throwable t) {
            return;
        }
        java.util.Set<String> wanted;
        if (all) {
            wanted = null;
        } else {
            if (names == null || names.isEmpty()) {
                return;
            }
            wanted = new java.util.HashSet<>(names);
        }
        java.util.Set<String> keepSet = keep == null
                ? java.util.Set.of()
                : new java.util.HashSet<>(keep);
        try {
            Class<?> stateClass = Class.forName("com.elfmcys.yesstevemodel.oOoO0Oo0oO0o00O0oO0ooooo");
            java.lang.reflect.Constructor<?> ctor = stateClass.getDeclaredConstructor(
                    String.class,
                    Class.forName("com.elfmcys.yesstevemodel.OooOO0OOOoO0oOO0OOOO0Ooo"),
                    int.class, java.util.function.BiPredicate.class);
            ctor.setAccessible(true);
            java.lang.reflect.Field predField = stateClass.getDeclaredField("oOOOo0OOO0ooooo0O00OO0o0");
            java.lang.reflect.Field layerField = stateClass.getDeclaredField("o0OOooo0o0OO00OoOOOo0o0O");
            java.lang.reflect.Field prioField = stateClass.getDeclaredField("O00OOOooOoooOoo0o0o0oO0O");
            predField.setAccessible(true);
            layerField.setAccessible(true);
            prioField.setAccessible(true);

            Object[] buckets = ysmBuckets();
            if (buckets == null) {
                return;
            }
            int replaced = 0;
            java.util.Set<String> justWrapped = new java.util.HashSet<>();
            for (Object bucket : buckets) {
                if (!(bucket instanceof java.util.List<?> list)) {
                    continue;
                }
                @SuppressWarnings("unchecked")
                java.util.List<Object> typed = (java.util.List<Object>) list;
                for (int i = 0; i < typed.size(); i++) {
                    Object state = typed.get(i);
                    String name = nameOf(state);
                    if (name == null
                            || keepSet.contains(name)
                            || statesRegistered.contains(name)) {
                        continue;
                    }
                    if (wanted != null && !matchesWanted(name, wanted)) {
                        continue;
                    }
                    @SuppressWarnings("unchecked")
                    java.util.function.BiPredicate<Player, Object> original =
                            (java.util.function.BiPredicate<Player, Object>) predField.get(state);
                    if (original != null && wrappedPredicates.contains(original)) {
                        continue; // 已经包过（同一状态被多次扫到），别套两层
                    }
                    boolean loco = muteLocomotion && LOCOMOTION_STATES.contains(name)
                            || muteLocomotion && name.startsWith("idle:") || muteLocomotion && name.startsWith("walk:");
                    java.util.function.BiPredicate<Player, Object> wrapped = loco
                            ? (player, model) -> !clipActiveWithin(player, 2600L) && original.test(player, model)
                            : (player, model) -> !anyClipActive(player) && original.test(player, model);
                    typed.set(i, ctor.newInstance(name, layerField.get(state), prioField.get(state), wrapped));
                    wrappedPredicates.add(wrapped);
                    suppressedNames.add(name);
                    justWrapped.add(name);
                    replaced++;
                }
            }
            if (replaced > 0) {
                LOGGER.info("[TaCZ Combat Anims] YSM suppression: {} state(s) muted while our clips play (mode={}, keep={})",
                        justWrapped, all ? "all" : "list", keepSet);
            }
        } catch (Throwable t) {
            LOGGER.warn("[TaCZ Combat Anims] YSM animation suppression unavailable ({})", t.toString());
        }
    }

    /**
     * 名单匹配：除了完全同名，还要认 YSM 的「带参数」写法。
     *
     * <p>YSM 的模型里持械动作是按物品类型分片的 —— {@code hold_mainhand:sword}、
     * {@code swing:sword}、{@code hold_mainhand$minecraft:mace} …… 只按同名匹配永远打不中，
     * 手臂就会被这些 arm 动画盖掉（玩家看到的「手臂动作被某个动画覆盖」）。
     */
    private static boolean matchesWanted(String stateName, java.util.Set<String> wanted) {
        if (wanted.contains(stateName)) {
            return true;
        }
        for (String w : wanted) {
            if (stateName.startsWith(w + ":") || stateName.startsWith(w + "$")) {
                return true;
            }
        }
        return false;
    }

    /** YSM 的 5 个 priority 桶（private static ReferenceArrayList[]）。 */
    @Nullable
    private static Object[] ysmBuckets() {
        try {
            Class<?> registry = Class.forName("com.elfmcys.yesstevemodel.ooOoOOO00OO0OO0ooOOOo0Oo");
            java.lang.reflect.Field field = registry.getDeclaredField("Oo0Oo0o00O00Oo0OOoOOoooo");
            field.setAccessible(true);
            return (Object[]) field.get(null);
        } catch (Throwable t) {
            return null;
        }
    }

    @Nullable
    private static String nameOf(@Nullable Object state) {
        if (state == null) {
            return null;
        }
        try {
            java.lang.reflect.Method m = state.getClass().getMethod("o0OOooo0o0OO00OoOOOo0o0O");
            m.setAccessible(true);
            Object v = m.invoke(state);
            return v instanceof String s ? s : null;
        } catch (Throwable t) {
            return null;
        }
    }

    private static boolean anyClipActive(@Nullable Player player) {
        if (player == null) {
            return false;
        }
        if (PENDING.containsKey(player.getUUID())) {
            return true;
        }
        return PlayerAnimatorSupport.AVAILABLE
                && player instanceof AbstractClientPlayer client
                && PlayerAnimatorBackend.isPlaying(client);
    }

    /** 这个玩家身上有没有我们正在播的 YSM 动画（供 mixin / 其它模组交互判断用）。 */
    public static boolean isClipActive(@Nullable net.minecraft.world.entity.Entity entity) {
        return entity != null && PENDING.containsKey(entity.getUUID());
    }

    /** True once YSM has proven that it evaluates our registered states <b>and</b> one of them matched. */
    private static boolean stateDriven() {
        for (int[] stats : stateStats.values()) {
            if (stats[1] > 0) {
                return true;
            }
        }
        return false;
    }

    /** Is this clip the one currently on screen for that player? (YSM calls this every frame.) */
    private static boolean isClipActive(@Nullable Player player, String clipName) {
        if (player == null) {
            return false;
        }
        Pending pending = PENDING.get(player.getUUID());
        return pending != null && clipName.equals(pending.animationName);
    }

    public static void clear(@Nullable AbstractClientPlayer player) {
        if (player != null) {
            PENDING.remove(player.getUUID());
        }
    }

    public static void clearAll() {
        PENDING.clear();
    }

    /**
     * Called once per client tick.
     *
     * <p>Does <b>not</b> re-trigger the animation every tick - YSM restarts from frame 0 on each call,
     * which is what made the model twitch. Instead it asks YSM which clip it believes is current and
     * only re-requests ours when something else took over (usually YSM's locomotion layer as soon as
     * the player walks). That is capped by {@link #MAX_REASSERTS} so a stubborn takeover cannot turn
     * into a restart loop.
     */
    public static void tick() {
        clientTicks++;
        if (PENDING.isEmpty()) {
            return;
        }
        if (stateDriven()) {
            // YSM drives the registered state itself: only expire our entries, never touch the model
            PENDING.entrySet().removeIf(entry -> --entry.getValue().remainingTicks <= 0);
            return;
        }
        PENDING.entrySet().removeIf(entry -> {
            Pending pending = entry.getValue();
            if (--pending.remainingTicks <= 0) {
                return true;
            }
            if (pending.reasserts >= MAX_REASSERTS) {
                return false;
            }
            AbstractClientPlayer player = resolve(entry.getKey());
            if (player == null) {
                return true;
            }
            String current = currentAnimation(player);
            boolean stillPlaying = isPlaying(player);
            if (probed.add(pending.animationName)) {
                // one-shot probe: what YSM actually reports for our clip. This is the evidence needed to
                // tell "YSM's own TaCZ melee layer took the pose" apart from "our clip simply finished".
                LOGGER.info("[TaCZ Combat Anims] YSM probe: ours='{}' ysmCurrent='{}' ysmPlaying={}",
                        pending.animationName, current, stillPlaying);
            }
            if (pending.animationName.equals(current)) {
                // still ours. Note: isPlaying() is deliberately NOT part of this test - YSM clears that
                // flag when the clip finishes normally, so treating it as "taken over" restarted every
                // animation a few times and looked like an endless loop of the same move.
                return false;
            }
            if (clientTicks - pending.lastReassertTick < REASSERT_INTERVAL_TICKS) {
                return false;       // too soon: restarting again right now would look like a stutter
            }
            if (play(player, pending.animationName)) {
                pending.reasserts++;
                pending.lastReassertTick = clientTicks;
                if (LOGGED_OVERRIDE.add(pending.animationName + "<-" + current)) {
                    // one INFO per (clip, thief) pair: shows what took the pose over
                    LOGGER.info("[TaCZ Combat Anims] YSM animation '{}' was taken over (current='{}' playing={}), re-requested ({}/{})",
                            pending.animationName, current, stillPlaying, pending.reasserts, MAX_REASSERTS);
                }
            }
            return false;
        });
    }

    public static void onReload() {
        clearAll();
    }

    public static int size() {
        return PENDING.size();
    }

    /**
     * How many players currently have one of our clips on screen. Used by the exception_api_extension
     * bridge mixin: while this is non-zero, that mod's "treat the gun as a YSM sword" flag is muted so
     * its own melee animation cannot take the pose away from ours.
     */
    public static int activeClipCount() {
        return PENDING.size();
    }

    @Nullable
    private static AbstractClientPlayer resolve(UUID uuid) {
        if (Minecraft.getInstance().level == null) {
            return null;
        }
        Player player = Minecraft.getInstance().level.getPlayerByUUID(uuid);
        return player instanceof AbstractClientPlayer clientPlayer ? clientPlayer : null;
    }

    /**
     * The clip YSM believes is current for this player (its "last requested animation" field), or null.
     * Used only to detect that something else - typically YSM's locomotion layer - has taken over.
     */
    @Nullable
    private static String currentAnimation(AbstractClientPlayer player) {
        try {
            var capability = com.elfmcys.yesstevemodel.O0OooOo0oOOoOoOoOooO000o.Oo0Oo0o00O00Oo0OOoOOoooo;
            com.elfmcys.yesstevemodel.o0OOO0o0o0OOo000oO00o00O model =
                    player.getCapability(capability).orElse(null);
            return model == null ? null : model.OOOoOOo0oO00O0OoOO0oO00O();
        } catch (Throwable t) {
            return null;
        }
    }

    /**
     * Whether YSM considers a "roulette" animation to be playing right now. Together with
     * {@link #currentAnimation} this is the only window we have into what the model is doing: YSM's own
     * state layers (locomotion, its built-in TaCZ melee / gun animations) composite below that and are
     * not visible through this API.
     */
    private static boolean isPlaying(AbstractClientPlayer player) {
        try {
            var capability = com.elfmcys.yesstevemodel.O0OooOo0oOOoOoOoOooO000o.Oo0Oo0o00O00Oo0OOoOOoooo;
            com.elfmcys.yesstevemodel.o0OOO0o0o0OOo000oO00o00O model =
                    player.getCapability(capability).orElse(null);
            return model != null && model.O0OooOo0oOOoOoOoOooO000o();
        } catch (Throwable t) {
            return false;
        }
    }

    /** The single place that talks to Yes Steve Model. */
    private static boolean play(AbstractClientPlayer player, String animationName) {
        try {
            var capability = com.elfmcys.yesstevemodel.O0OooOo0oOOoOoOoOooO000o.Oo0Oo0o00O00Oo0OOoOOoooo;
            com.elfmcys.yesstevemodel.o0OOO0o0o0OOo000oO00o00O model =
                    player.getCapability(capability).orElse(null);
            if (model == null) {
                return false;
            }
            if (model.OOOOo0O0oO0OOo0O0O0Oo0O0(animationName) == null) {
                LOGGER.debug("[TaCZ Combat Anims] this YSM model has no animation '{}', ignored", animationName);
                return false;
            }
            model.oo0OoO00oOoo000O0000o0oo(animationName);
            LOGGER.debug("[TaCZ Combat Anims] YSM animation '{}' requested", animationName);
            return true;
        } catch (Throwable t) {
            LOGGER.debug("[TaCZ Combat Anims] failed to drive the YSM model", t);
            return false;
        }
    }

    private static final class Pending {
        final String animationName;
        final int lastStartTick;
        int remainingTicks;
        int reasserts;
        int lastReassertTick;

        Pending(String animationName, int remainingTicks, int lastStartTick) {
            this.animationName = animationName;
            this.remainingTicks = remainingTicks;
            this.lastStartTick = lastStartTick;
            this.lastReassertTick = lastStartTick;
        }
    }
}
