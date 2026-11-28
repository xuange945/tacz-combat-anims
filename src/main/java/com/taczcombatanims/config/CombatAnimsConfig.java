package com.taczcombatanims.config;

import java.util.List;
import net.minecraftforge.common.ForgeConfigSpec;
import org.apache.commons.lang3.tuple.Pair;

/**
 * 客户端配置。
 *
 * <p>{@code ysm.suppress_animations}：附属动画播放期间要<b>停用</b>的 YSM 动画名。
 *
 * <p>为什么需要它：YSM 把每个动画注册成 {@code (name, layer, priority, predicate)} 状态，
 * 求值时按 priority 0→4 顺序遍历，<b>第一个命中者独占</b>。只靠优先级压不住所有情况
 * （例如模型自带的高优先级动作，或者某些第三方层），所以这里提供按名字停用的开关。
 *
 * <p>默认留空：压制 locomotion（idle/walk/run）会让角色在我们播放动画时完全定住，
 * 是否要这样由使用者决定。
 */
public final class CombatAnimsConfig {
    public static final ForgeConfigSpec SPEC;
    public static final Common COMMON;

    static {
        Pair<Common, ForgeConfigSpec> pair = new ForgeConfigSpec.Builder().configure(Common::new);
        COMMON = pair.getLeft();
        SPEC = pair.getRight();
    }

    private CombatAnimsConfig() {
    }

    public static final class Common {
        /**
         * 默认停用清单（用户指定）：
         * <ul>
         *   <li>locomotion：idle / walk / run / sneak / sneaking —— 否则玩家一走动 YSM 就把姿势抢回去</li>
         *   <li>attacked —— 受击抽搐不该盖过招式</li>
         *   <li>YSM 自带的战斗动画：fire / swing / use / hold_mainhand / hold_offhand，
         *       这几个就是它用来盖住枪械与近战动作的那一套</li>
         * </ul>
         * {@code main} / {@code parallel} / {@code pre_parallel} 这些是模型核心层，<b>不能</b>停用。
         *
         * <p>只有「确实在播附属动画」的那一帧才生效，没有走第三人称方案的武器完全按 YSM 原逻辑。
         */
        private static final List<String> DEFAULT_SUPPRESS = List.of(
                "idle", "walk", "run", "sneak", "sneaking", "attacked",
                "fire", "swing", "use", "hold_mainhand", "hold_offhand");

        /** 永远不能停用的 YSM 核心层（停了模型会散架/丢姿态）。 */
        private static final List<String> DEFAULT_KEEP = List.of("main", "parallel", "pre_parallel");

        public final ForgeConfigSpec.BooleanValue suppressAll;
        public final ForgeConfigSpec.ConfigValue<List<? extends String>> suppressAnimations;
        public final ForgeConfigSpec.ConfigValue<List<? extends String>> keepAnimations;

        /**
         * 我们播招式时，是否要把 exception_api_extension 的「把这把枪当剑交给 YSM」映射关掉。
         *
         * <p>默认 <b>true</b>（1.3.0 行为）。打开后，只要我们的招式动画在播，EAE 的
         * {@code GunEnchantHelper.isYsmAnimationActive()} 会返回 false，于是 YSM 把这把刀当成
         * <b>枪</b>，攻击时会切回枪械持枪动作 —— 这正是「攻击时突然播放枪械手持动画」。
         */
        public final ForgeConfigSpec.BooleanValue silenceYsmSwordMapping;

        /**
         * 我们播招式期间，按 {@code suppress_animations} 名单静音 YSM 自己的战斗状态
         * （fire / swing / use / hold_* 等）。默认 <b>true</b>。
         *
         * <p>默认 <b>true</b>：1.7.1 起改为「轮盘直接播 + 静音 YSM 自己的持械动作」的融合方案。
         * 之前和「状态注册」一起用时才会出现四肢定住；轮盘模式下没有状态被占用，静音是安全的。
         */
        public final ForgeConfigSpec.BooleanValue suppressStates;

        /**
         * 我们播招式期间，连 YSM 的待机/移动（idle / walk / run / sneak / attacked）一起静音。
         *
         * <p>默认 <b>true</b>：与 {@code suppress_states} 一起构成「除核心层外全部让位」——
         * 我们播招式期间只保留 main / parallel / pre_parallel 三个模型核心层。
         * 静音有 2.6 秒上限，模型缺片段时最多定住这么久就会恢复。
         */
        public final ForgeConfigSpec.BooleanValue suppressLocomotion;

        /**
         * 是否由本模组接管 YSM 模型的动作（注册 {@code <前缀>_<动画名>} 状态并静音冲突状态）。
         *
         * <p>默认 <b>true</b>：与 1.3.0（最早的自定义第三人称动作）一致 ——
         * 注册 {@code <前缀>_<动画名>} 状态并由我们驱动模型。
         */
        public final ForgeConfigSpec.BooleanValue driveModel;

        /**
         * 用 YSM 的「状态列表」驱动（1.1.20+ 的做法），还是用「轮盘直接播」（1.1.0 ~ 1.1.17 的做法）。
         *
         * <p>默认 <b>false</b> = 轮盘直接播。早期版本就是这条路：不注册状态、不跟 YSM 的
         * idle/sword 状态抢，所以不会出现四肢定住或待机叠加；代价是 YSM 自己的动作仍可能同时播。
         */
        public final ForgeConfigSpec.BooleanValue useStates;

        /**
         * 总开关，默认 <b>false</b>。
         *
         * <p>1.6.0 默认把「我们播招式期间停掉别人所有动画」打开，结果很多人反馈第三人称动画失效
         * （招式期间 TaCZ 持枪姿势 / YSM 模型动作被整段吃掉，门控异常时还会一直停着）。
         * 1.6.2 起改成默认关闭 = 回到 1.5.1 的行为：只有近战枪才让 TaCZ 的第三人称姿势让路。
         */
        public final ForgeConfigSpec.BooleanValue suppression;

        /** 关着的时候不动 Player Animator 的层合成（{@code AnimationStackMixin} 整段放行）。 */
        public final ForgeConfigSpec.BooleanValue playerAnimatorStack;

        /** 关着的时候 TaCZ 自己的第三人称持枪 / 开火 / 近战动作只在「近战枪」时让路（1.5.1 行为）。 */
        public final ForgeConfigSpec.BooleanValue taczThirdPerson;

        private Common(ForgeConfigSpec.Builder builder) {
            builder.comment("Yes Steve Model integration").push("ysm");
            suppressAll = builder
                    .comment("When true, EVERY YSM animation state is muted while one of our combat animations plays",
                            "(except the names in keep_animations and our own registered states).",
                            "When false only the names in suppress_animations are muted.")
                    .define("suppress_all", false);
            suppressAnimations = builder
                    .comment("YSM animation names to disable while one of our combat animations is playing.",
                            "Only used when suppress_all = false.",
                            "Defaults cover locomotion + YSM's own combat clips (fire/swing/use/hold_*).",
                            "These are ignored whenever no combat animation of ours is active.")
                    .defineListAllowEmpty("suppress_animations", DEFAULT_SUPPRESS,
                            o -> o instanceof String s && !s.isBlank());
            keepAnimations = builder
                    .comment("YSM animation names that are NEVER muted, even with suppress_all = true.",
                            "main / parallel / pre_parallel are the model core layers; removing them breaks the model.")
                    .defineListAllowEmpty("keep_animations", DEFAULT_KEEP,
                            o -> o instanceof String s && !s.isBlank());
            silenceYsmSwordMapping = builder
                    .comment("While one of our clips plays, tell exception_api_extension to stop handing the gun to YSM as a sword.",
                            "WARNING: this makes YSM treat the weapon as a GUN, so it plays its gun-holding animation on attack.",
                            "Default false - only enable if the author animation must own the pose completely.")
                    .define("silence_sword_mapping", true);
            suppressStates = builder
                    .comment("While one of our clips plays, mute YSM's own combat states listed in suppress_animations.",
                            "Independent of suppress.enabled (that one silences whole animation stacks).",
                            "Keeps our registered state from being outranked by YSM's swing/hold clip.")
                    .define("suppress_states", false);
            suppressLocomotion = builder
                    .comment("Also mute YSM's idle/walk/run/sneak/attacked while our clip plays.",
                            "YSM blends states, so leaving idle on makes the body keep idling under our arm clip.",
                            "Bounded to 1.5s per clip so a model without our clips only freezes briefly.")
                    .define("suppress_locomotion", false);
            driveModel = builder
                    .comment("Let this mod drive YSM's model animation (register our clip states, mute conflicts).",
                            "Default false: YSM keeps its own animation, no frozen limbs / no blended idle.",
                            "Enable only for models that actually ship our clip names and need them.")
                    .define("drive_model", true);
            useStates = builder
                    .comment("Drive YSM through its animation-state list (1.1.20+).",
                            "Default false = play through YSM's roulette like 1.1.0-1.1.17: no state registration,",
                            "so our clip can never freeze the limbs or fight YSM's idle state.")
                    .define("use_states", false);
            builder.pop();

            builder.comment("Stopping other mods' animations while our combat animations play.",
                    "All of these default to false: 1.6.0 turned them on and broke third person animations for many players.",
                    "Enable only if you actually want the author animation to own the whole pose.").push("suppress");
            suppression = builder
                    .comment("Master switch. When false nothing below is applied and no animation stack is gated.")
                    .define("enabled", false);
            playerAnimatorStack = builder
                    .comment("While one of our clips plays, skip every other Player Animator layer for that player.",
                            "Needs enabled = true.")
                    .define("player_animator_stack", false);
            taczThirdPerson = builder
                    .comment("While one of our clips plays, also mute TaCZ's own third person fire/melee/reload clips.",
                            "Needs enabled = true. Melee guns keep muting TaCZ's pose either way (that is 1.5.1 behaviour).")
                    .define("tacz_third_person", false);
            builder.pop();
        }
    }
}
