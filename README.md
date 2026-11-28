# TaCZ Combat Animations

> 给 TaCZ（Timeless and Classics Zero）近战 / 冷兵器枪械用的**第三人称全身动作层 + 战斗 API**。
> 枪包作者可以用它把枪包动画桥接到 Player Animator / Yes Steve Model、在第一人称画出玩家自己的腿，
> 并通过一张 45 个函数的 Lua `ca` 表做闪避、击退、位移、瞬移、无敌帧控制、音效等效果。

**English TL;DR** — A third-person combat animation layer and a Lua combat API for TaCZ gun packs.
It bridges gun-pack animations to Player Animator and Yes Steve Model, draws the player's own legs from
`leftleg_pos` / `rightleg_pos` locator nodes (first person, works even with YSM installed), and exposes a
45-function `ca` API (dodge, knockback, targeting, teleport, i-frame control, sounds, flags).
Everything is opt-in: a pack that does not use the API behaves exactly as before.

| | |
|---|---|
| Minecraft | 1.20.1 |
| Forge | 47.x |
| 硬依赖 | [TaCZ](https://www.curseforge.com/minecraft/mc-mods/timeless-and-classics-zero) `tacz` ≥ 1.1.0 |
| 软依赖 | Player Animator（作者动画）、Yes Steve Model ≥ 2.0（YSM 桥接）|
| 版本 | `1.2.0` |
| 许可 | MIT |

---

## 作者 / 维护

| 名字 | 角色 | 主要贡献 |
|---|---|---|
| **Mocha** | 原作者 | 第三人称动画兼容（Player Animator 后端 + `combat/<枪id>_combat.json` 注册表骨架）|
| **木林科夫** | **现任维护** | 战斗 API（`ca` 表，45 个接口）、YSM 桥接、第一人称腿部渲染、之后的开发与维护 |

发布、Issue、功能请求都找现任维护者。

---

## 1. 它到底做什么

| 能力 | 说明 |
|---|---|
| **第三人称全身动画** | 枪包状态机 `runAnimation("melee1", …)` 时，把同名动画播到玩家身上（Player Animator 后端）|
| **YSM 桥接** | 同名动画改播 YSM 动画 `<前缀>_<动画名>`；前缀默认取枪 id 路径，可在配置里改/显式映射 |
| **YSM/作者动画二选一** | 装了 YSM 时不会和 Player Animator 抢同一套骨骼；两者都没装则完全静默 |
| **腿部定位组** | TaCZ 只有 `lefthand_pos` / `righthand_pos`，本 mod 补 `leftleg_pos` / `rightleg_pos`，第一人称能看见玩家自己皮肤的腿（装了 YSM 也有） |
| **武器跟随手** | 第三人称按作者动画的 `rightItem` / `leftItem` 骨骼移动枪的位置 |
| **战斗 API** | 闪避窗口、限伤、血量阈值回调、受击/攻击计时、目标搜索、瞬移、击退、面向、动火、连携 |
| **四色伤害** | 枪包用 `assets/<ns>/combat/damage_colors.json` 给每把枪标 红 / 白 / 黑 / 苍白；简介里显示图标与「伤害类型」，命中后附加对应效果（白 +10% 魔法伤 + 虚弱；黑 +18% + 凋零；苍白 按 `pale_percent` 最大生命真伤 + 抹去一个增益；红 无附加）|
| **动画互斥** | 可选（默认关）。打开 `suppress.enabled` 后，我们播附属动画期间 YSM 的其它状态、其它模组的 Player Animator 层、TaCZ 自带的第三人称开火/近战/换弹动作全部让路，只留枪包自己的第三人称动画；`ysm.keep_animations` 默认保 `main/parallel/pre_parallel` 核心层。1.6.0 曾默认打开，导致很多玩家第三人称动画失效，所以 1.6.2 起默认关、改成显式开启 |
| **枪包配置** | `assets/<ns>/combat/<枪id>_combat.json` 声明这把枪用哪套第三人称方案 |
| **指令** | `/tacz_combat_anims` 查看状态、调热栏位姿、热重载 |

**不做什么**：不改枪包自己的伤害数值、不接管枪的射击逻辑、不替换弹药/弹道 —— 那些仍然由枪包自己的 Lua 决定（四色伤害的附加段是上表里独立的一层，枪包不标色就什么也不加）。

---
- **圣宣 E.G.O 装备（1.3.0 起）**：把第三方 E.G.O 双枪的墨蝶特效、双持交替、第一人称枪口闪光、第三人称双枪网格与「换弹扣血」规则一并内置；对应枪包只需提供模型 / 动画 / 贴图，功能由本模组接管。

## 2. 安装

1. 装好 Forge 1.20.1 + TaCZ（必需）。
2. 想要第三人称作者动画 → 装 Player Animator；想要 YSM 兼容 → 装 Yes Steve Model 2.x。
3. 把 `tacz_combat_anims-1.2.0.jar` 丢进 `mods/`。
4. 客户端与服务器都要装（服务端负责伤害/闪避/位移这类权威判定）。

**卸载是安全的**：所有功能都是"枪包主动调用才有"的，删掉 mod 后枪包脚本里的 `ca.*` 调用需要
自己用 `type(ca) == "table"` 保护（本 mod 的示例枪包就是这么写的）。

---

## 3. 版本号规则

语义化版本 `MAJOR.MINOR.PATCH`：

| 段 | 什么时候加 |
|---|---|
| **MAJOR** | 破坏性改动 —— 枪包必须跟着改：删除/改名 `ca.*` 接口、数据文件格式变更、依赖的 TaCZ 主版本变化 |
| **MINOR** | 向后兼容的新功能 —— 新增 `ca.*` 接口、新增渲染能力、新增数据字段；老枪包不改也能跑 |
| **PATCH** | 只修 bug / 调数值，不动接口与数据格式 |

- 打包文件名 = `<mod_id>-<mod_version>.jar`，例：`tacz_combat_anims-1.2.0.jar`
- `1.1.x` 是内部开发流水号（1.1.0 → 1.1.28 逐个功能递增），**首次发布统一收成 1.2.0**
- 完整历史见 `CHANGELOG.md`

---

## 4. 枪包作者：三分钟上手

### 4.1 让这把枪用上第三人称方案

`assets/<ns>/combat/<枪id>_combat.json`：

```jsonc
{
  "weapon_knife": "false",          // 字符串！true = 用作者动画接管整身；false = 交给 TaCZ/附属 mod 的真近战
  "enabled": true,
  "player_animation_file": "my_mod:player/valencina",   // Player Animator 动画文件（可选）
  "animations": { "melee1": "my_mod:valencina_slash" }, // 玩家动画映射（可选）
  "ysm_animations": { "melee1": "valencina_melee1" },   // YSM 显式映射（可选，优先于前缀规则）
  "ysm_animation_prefix": "valencina",                  // YSM 默认前缀 = 枪 id 路径
  "ysm_animation_ticks": 40                             // YSM 动画保持时长（tick）
}
```

YSM 动画名规则：**`<ysm_animation_prefix>_<状态机请求的动画名>`**
（`runAnimation("melee1_2_1", …)` → YSM 里找 `valencina_melee1_2_1`）。

### 4.2 Lua 里用战斗 API

```lua
function M.tick_heat(api, heat_time)
    if type(ca) ~= "table" then return end              -- 没装本 mod：安静跳过

    -- 常驻闪避窗口：14 点以下必闪，14~30 有 95% 概率闪
    ca.dodge(api, 0.95, 30.0, false, 10, 14.0, true, 0.6)

    -- 命中时把目标推开 4~6 格
    local target = ca.target_in_view(api, 8.0, 60.0)
    if target and ca.is_alive(api, target) then
        ca.clear_iframes(api, target)                   -- 连段必备，否则被无敌帧吃掉
        ca.knockback(api, target, 2.0, 0.15)
    end
end
```

完整 45 个接口见下面 §6。

### 4.3 第一人称的腿

在枪的 `geo_models/gun/<weapon>_geo.json` 里加两个骨骼（名字必须完全一致，**不要**加 `cubes`）：

```json
{ "name": "leftleg_pos",  "parent": "<髋骨>" },
{ "name": "rightleg_pos", "parent": "<髋骨>" }
```

- `pivot` 就是腿的挂点，动画里驱动它就能动腿
- 渲染方式与 TaCZ 画手完全一致：节点变换 → 转 180°(`Axis.ZP`) → `delegateRender` 里用玩家皮肤画原版 `PlayerModel` 的腿（基础层 + 裤腿外层）
- 走的是**玩家皮肤**，所以装了 YSM 也照样有腿；模型里没有这两个骨 → 完全不生效

---

## 5. 数据文件与音效

| 用途 | 位置 |
|---|---|
| 本 mod 的枪配置 | `assets/<ns>/combat/<枪id>_combat.json` |
| 逻辑机参数 | `<枪>_data.json` 的 `script_param`（`api:getScriptParams()`）|
| 状态机参数 | `<枪>_display.json` 的 `state_machine_param`（`context:getStateMachineParams()`）|
| 动画自带音效 | `assets/<ns>/tacz_sounds/<path>.ogg`（动画 `sound_effects` 引用）|
| 脚本主动播放 | `assets/<ns>/sounds/<path>.ogg` + `assets/<ns>/sounds.json` 注册事件，`ca.play_sound(api, "ns:事件名")` |

⚠️ `ca.play_sound` 的 id **必须带冒号**（`"limbus:xxx"`），少写会变成 `minecraft:` 命名空间 → 静默无声。

**跨端共用参数要写两份且一致**：逻辑机（服务端）读 `script_param`，状态机（客户端）读
`state_machine_param`。两边不一致 → 动画和伤害错位。

---

## 6. `ca` API 速查（45 个，全部 `ca.xxx(api, ...)`）

| 分组 | 接口 |
|---|---|
| 自身状态 | `health` `max_health` `is_hurt` `hurt_ticks` `last_damage` `is_attacked` `attack_ticks` `last_attacker` `on_health_below` `on_health_above` |
| 位移/朝向 | `push` `push_forward` `push_up` `push_side` `knockback` `face` `face_horizontal` `rotate_facing` `facing_yaw` `teleport_behind` |
| 目标 | `target_in_view` `target_random` `distance_to` `is_alive` `holding_gun` |
| 闪避/防护 | `dodge` `dodge_off` `dodge_success_count` `dodge_fail_count` `ignore_dodge` `clear_iframes` `damage_cap` `damage_cap_off` |
| 子弹 | `set_bullet` `clear_bullet` |
| 音效/日志 | `play_sound` `log` |
| flag/连携 | `set_flag` `get_flag` `clear_flags` `find_partners` `force_shoot` `force_melee` `link_attack` `link_skill` |

完整签名与默认值见 `src/main/java/com/taczcombatanims/lua/CombatAnimsLua.java`，
枪包侧的用法说明见仓库外的《月亮计划-交接文档》。

几处容易踩的点：

- **`ca.face` vs `ca.face_horizontal`**：前者连俯仰一起对准目标眼睛，后者**只转水平朝向**（保留玩家自己的仰角）——位移/瞬移时用后者手感更好
- **`ca.teleport_behind(api, target, d)`**：`d` 为正 = 停在目标**面前** `d` 格，为负 = 落到**背后**
- **`ca.clear_iframes(api, target)`**：原版每次受伤有 0.5 秒无敌帧，连段两下间隔小于它就只有前几下生效
- **`ca.push` / `ca.knockback`** 的单位都是 **格/tick**，加到当前速度上；地面滑行 ≈ 值 × 2.2 格，空中会远得多

---

## 7. 指令

```
/tacz_combat_anims status                 # 各后端是否可用 + 已加载的枪配置
/tacz_combat_anims reload                 # 重载 combat 配置与动画资源
/tacz_combat_anims display <枪> <槽位> …   # 热栏位姿覆盖（可导出成 display json 片段）
```

---

## 8. 已知限制

- **YSM 状态优先级**：YSM 不评估运行期新注册的状态，所以无法"提高优先级"，只能用模型侧的
  `animations/tac.animation.json` 里的 `tac:*` 片段来覆盖/对齐
- **强依赖 TaCZ 内部类**：TaCZ 大版本更新（类名/方法名变化）可能让某几个 mixin 失效；
  所有 mixin 都是 `require = 0`，失效时对应功能安静关闭而不是崩游戏
- **只覆盖第一人称的腿**：第三人称的腿仍然由玩家模型 / YSM 模型负责
- **服务端权威**：力、闪避、限伤、瞬移都是服务端结算，客户端只做表现

---

## 9. 构建

需要 JDK 17：

```powershell
$env:JAVA_HOME = "<jdk-17>"
.\gradlew.bat --offline build      # → build/libs/tacz_combat_anims-1.2.0.jar
```

`libs/` 下的 `tacz-1.0.jar` / `playeranimator-1.0.jar` / `ysm-1.0.jar` 只用于**编译 + 开发环境运行**，
不会打进产物；`luaj-core.jar` / `luaj-jse.jar` 是 TaCZ jarjar 的 LuaJ（3.0.8-figura），编译期需要。

```
src/main/java/com/taczcombatanims/
├── TaCZCombatAnims.java                  # @Mod 主类
├── api/
│   ├── CombatAnimsApi.java               # 战斗 / 位移 / 数值 API（服务端权威）
│   └── CombatStateStore.java             # 每玩家的闪避 / 限伤 / 血量 / 子弹 / flag 状态
├── client/
│   ├── CombatAnimationPlayer.java        # 唯一入口：把枪包动画分发给两个后端
│   ├── PlayerAnimatorBackend.java        # 所有 Player Animator 调用都关在这里
│   ├── PlayerAnimatorSupport.java        # 「装没装 Player Animator」（不链接它的类）
│   ├── YsmAnimationBridge.java           # 「现在该播哪条 YSM 动画」
│   ├── YsmSupport.java                   # 「装没装 YSM」
│   ├── LegBoneMapper.java                # left_leg / right_leg → leftLeg / rightLeg
│   ├── LegRender.java                    # leftleg_pos / rightleg_pos 节点 → 画玩家的腿
│   ├── PlayerLegRenderer.java            # 读玩家皮肤，按原版 PlayerModel 画一条腿
│   ├── WeaponTransformApplier.java       # rightItem / leftItem 骨骼 → 枪的位置
│   └── DisplayShowOverride.java          # /display 指令的热栏位姿覆盖
├── command/CombatAnimsCommand.java       # /tacz_combat_anims
├── data/                                 # <枪>_combat.json 的模型、注册表、重载
├── event/                                # Forge 事件：注册层、受击、子弹、补扫
├── lua/CombatAnimsLua.java               # ca 表：把 API 暴露给枪包 Lua
└── mixin/                                # 9 个 TaCZ mixin + 1 个 YSM mixin + 1 个 Player Animator mixin
```

---

## 10. 安全性

- 所有 mixin 都是 `remap = false` + `require = 0`：目标方法改名只是让该功能安静失效，不会炸游戏
- 引用 Player Animator / YSM 的类全部隔离在独立类里，且只在 `ModList.isLoaded` 之后才被链接 →
  「没装」不会变成 `NoClassDefFoundError`
- 枪包侧所有 API 调用都可以用 `type(ca) == "table"` 判空降级（示例枪包即如此）
- 所有运行时效果都是**服务端权威**，客户端只做表现

---

## 11. 许可

MIT。可以自由用于整合包、二次分发、闭源枪包。
