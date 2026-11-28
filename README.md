# TaCZ Combat Animations

> **给 TaCZ 冷兵器 / 近战枪用的第三人称动作层 + 战斗 API。**
> TaCZ 原版的冷兵器枪在第三人称只有「举枪姿势」，第一人称也看不到自己的腿；本附属补上这两块，
> 再把闪避、击退、位移、瞬移、无敌帧、目标搜索、四色伤害这些东西做成一张 Lua API 表交给枪包。

**English TL;DR** — A third-person combat animation layer and a Lua combat API for TaCZ gun packs.
It bridges gun-pack animations to Player Animator (and Yes Steve Model), renders the player's own legs
from `leftleg_pos` / `rightleg_pos` locator nodes in first person, and exposes a 45-function `ca` API
(dodge, knockback, targeting, teleport, i-frame control, sounds, flags) plus a four-colour damage layer.
Everything is opt-in: a pack that never calls the API behaves exactly as it did before.

| | |
|---|---|
| Minecraft | 1.20.1 |
| Forge | 47.x（开发基线 47.4.13）|
| 硬依赖 | [TaCZ](https://www.curseforge.com/minecraft/mc-mods/timeless-and-classics-zero) ≥ 1.1.0（开发基线 `1023-073959`）|
| 软依赖 | Player Animator（作者动画）、Yes Steve Model ≥ 2.0（YSM 桥接）|
| 当前版本 | **1.7.1** |
| 许可 | MIT |

---

## 目录

- [1. 这个附属解决什么问题](#1-这个附属解决什么问题)
- [2. 它提供了什么（功能总览）](#2-它提供了什么功能总览)
- [3. 每条功能的细节](#3-每条功能的细节)
- [4. 配置文件与数据文件](#4-配置文件与数据文件)
- [5. `ca` API 速查（53 个）](#5-ca-api-速查45-个)
- [6. 枪包作者：三分钟上手](#6-枪包作者三分钟上手)
- [7. 兼容性与已知问题](#7-兼容性与已知问题)
- [8. 安装 / 升级 / 卸载](#8-安装--升级--卸载)
- [9. 构建](#9-构建)
- [10. 版本号规则](#10-版本号规则)
- [11. 安全性与许可](#11-安全性与许可)
- [12. 作者](#12-作者)

---

## 1. 这个附属解决什么问题

TaCZ 本体把「枪」做得很完整，但**冷兵器枪**（刀、剑、镰刀这类用子弹判定的近战武器）在它眼里仍然是枪：

| 问题 | TaCZ 原版表现 | 本附属的做法 |
|---|---|---|
| 第三人称没有招式动作 | 只会摆「双手持枪」的姿势，枪包的近战动画只在第一人称的枪模型上播 | 把枪包状态机的 `runAnimation("melee1")` 桥接到 **Player Animator** 或 **Yes Steve Model**，在玩家身上播全身动作 |
| 第一人称看不到自己的腿 | TaCZ 只提供 `lefthand_pos` / `righthand_pos` 两个手部定位组 | 新增 `leftleg_pos` / `rightleg_pos` 两个**腿部定位组**，用玩家皮肤画原版 `PlayerModel` 的腿 |
| 冷兵器没有战斗手感 | 没有闪避、无敌帧管理、位移、击退、目标搜索 | 提供 **53 个 `ca.*` Lua 接口**，全部服务端权威 |
| 伤害没有类型 | 所有伤害都是普通物理伤害 | 提供**四色伤害层**（红 / 白 / 黑 / 苍白），在简介里显示图标与类型，命中附加对应效果 |
| 枪包之间互相踩动画 | 各播各的 | 提供可选的**动画互斥**开关（默认关），需要时只留枪包自己的动画 |

一句话：**它不改变枪的数值与射击逻辑，只给枪包一张"能操作玩家身体和战斗状态"的桌子。**

---

## 2. 它提供了什么（功能总览）

| # | 能力 | 默认 | 由谁触发 |
|---|---|---|---|
| 1 | **第三人称全身动画**（Player Animator 后端） | 装了 Player Animator 才生效 | 枪包状态机 `runAnimation(...)` |
| 2 | **YSM 桥接**：同名动画改播 `<前缀>_<动画名>` | 装了 YSM 才生效 | 同上 |
| 3 | **第一人称腿部渲染**（`leftleg_pos` / `rightleg_pos`） | 模型里加了骨骼才生效 | 模型 + 玩家皮肤 |
| 4 | **武器跟随手**（`rightItem` / `leftItem` 骨骼移动枪） | 装了 Player Animator 才生效 | 作者动画 |
| 5 | **战斗 API**：闪避 / 限伤 / 血量回调 / 计时 / 目标 / 位移 / 击退 / 面向 / 音效 / 连携 | 枪包调用才有 | 枪包 Lua |
| 6 | **四色伤害**：简介显示图标 + 命中附加效果 | 枪包标色才有 | `damage_colors.json` |
| 7 | **动画互斥**：播附属动画时让别人的动画让路 | **关** | 配置开关 |
| 8 | **指令**：状态查看 / 重载 / 热栏位姿 | 始终可用 | `/tacz_combat_anims` |
| 9 | **调试日志**：后端可用性、YSM 状态、压制列表 | 启动时打印 | 自动 |

**明确不做的**：不改枪包伤害数值、不接管射击与弹道、不替换弹药、不修改 TaCZ 的资源格式。

### 关于公开构建与第三方内容

- **公开构建（默认）不含圣宣（第三方 E.G.O 双枪，作者 wula）的实现**：`com.taczcombatanims.ink` 包在构建时被排除，
  相关能力通过 `ShengxuanCompat` 反射桥静默降级。需要它的私有构建：`gradlew build -PincludeShengxuan=true`。
- 本仓库与 Release **不包含任何第三方模型 / 贴图 / 音效 / 枪数据**；圣宣的素材始终由第三方枪包提供。
- 四色伤害只读枪包里的 `damage_colors.json`，不打包任何枪包资源。

---

## 3. 每条功能的细节

### 3.1 第三人称全身动画（Player Animator）

- 入口只有一个：`CombatAnimationPlayer.playGunAnimation(player, file, animationName)`。
- 枪包在 `combat/<枪id>_combat.json` 里给 `player_animation_file` + `animations` 映射，就会走这条路。
- 动画文件格式是 Player Animator 的 `*.player_animation.json`（GeckoLib 风格，`animations` 下按名字放 `bones`）。
- 播放层注册名：`tacz_combat_anims:combat_anim`，优先级 97，只影响该玩家自己。

### 3.2 YSM 桥接（Yes Steve Model）

- 动画名规则：**`<ysm_animation_prefix>_<状态机请求的动画名>`**（可用 `ysm_animations` 显式覆盖）。
- 当前默认走 **roulette（轮盘直接播放）**：`ysm.use_states = false`。这是 1.1.0 ~ 1.1.17 的做法，
  不往 YSM 的状态列表里注册东西，因此不会和 YSM 的 `idle / hold_mainhand:sword` 抢帧、不会把四肢定住。
- 若你确认模型自带完整片段、想让我们的状态完全接管，可把 `ysm.use_states` 打开（会注册状态并可用
  `ysm.suppress_states` 静音 YSM 自己的持械动作）。
- 启动/播放时会打印 `YSM probe: ours='…' ysmCurrent='…' ysmPlaying=true`，用来确认"我们请求的到底播上没有"。

### 3.3 第一人称腿部渲染

在枪的 `geo_models/gun/<weapon>_geo.json` 里加两个骨骼（名字必须完全一致，**不要**加 `cubes`）：

```json
{ "name": "leftleg_pos",  "parent": "<髋骨>" },
{ "name": "rightleg_pos", "parent": "<髋骨>" }
```

- `pivot` 就是腿的挂点；渲染方式与 TaCZ 画手完全一致：节点变换 → 转 180°(`Axis.ZP`) →
  用玩家皮肤画原版 `PlayerModel` 的腿（基础层 + 裤腿外层）。
- 走的是**玩家皮肤**，所以装了 YSM 也照样有腿；模型里没有这两个骨 → 完全不生效。

### 3.4 武器跟随手

按作者动画里 `rightItem` / `leftItem` 骨骼的变换，把枪摆到手上（`WeaponTransformApplier`）。
没有对应骨骼就不做任何事。

### 3.5 战斗 API（45 个 `ca.*`）

见 [§5](#5-ca-api-速查45-个)。全部服务端权威，客户端只做表现。

### 3.6 四色伤害

`assets/<ns>/combat/damage_colors.json`：

```jsonc
{
  "limbus:valencina": "red",                       // 红·物理：无附加
  "limbus:murasame":  { "color": "pale", "pale_percent": 3, "effects": ["erase_buff"] },
  "limbus:dual":      "white_black"                // 白·精神 / 黑·侵蚀 双枪交替
}
```

| 颜色 | 命中附加 |
|---|---|
| 红 `red` | 无 |
| 白 `white` | +10% 魔法伤害、目标虚弱 |
| 黑 `black` | +18% 伤害、目标凋零 |
| 苍白 `pale` | 按 `pale_percent` 结算目标最大生命的真伤、抹去目标一个正面效果 |
| `white_black` | 按枪的实际开火侧交替（双枪类） |

枪的简介（工具提示）会在子弹行右侧显示图标与「伤害类型」，图标是位图字体
`assets/tacz_combat_anims/font/damage_icons.json`（码位 U+E000..E003）。

### 3.7 动画互斥（默认关）

播附属动画期间，让其它层让路：

| 开关 | 默认 | 作用 |
|---|---|---|
| `suppress.enabled` | false | 总开关 |
| `suppress.player_animator_stack` | false | 只放行我们那一层（Player Animator） |
| `suppress.tacz_third_person` | false | 跳过 TaCZ 的第三人称开火 / 换弹 / 近战动作 |
| `ysm.suppress_all` | false | 停用 YSM 全部状态（保留 `ysm.keep_animations` 核心层） |
| `ysm.suppress_states` | false | 只静音 `fire / swing / use / hold_* / aim / reload` |
| `ysm.suppress_locomotion` | false | 再静音 `idle / walk / run / sneak / attacked`（带 2.6 秒上限） |

⚠️ 这些默认全关是有原因的：1.6.0 曾默认全开，导致大量玩家"第三人称动画整体消失"。

### 3.8 指令

```
/tacz_combat_anims status                 # 各后端是否可用 + 已加载的枪配置
/tacz_combat_anims reload                 # 重载 combat 配置与动画资源
/tacz_combat_anims display <枪> <槽位> …   # 热栏位姿覆盖（可导出成 display json 片段）
```

---

## 4. 配置文件与数据文件

| 用途 | 位置 |
|---|---|
| 本 mod 的配置 | `config/tacz_combat_anims-common.toml` |
| 枪的第三人称方案 | `assets/<ns>/combat/<枪id>_combat.json` |
| 四色伤害表 | `assets/<ns>/combat/damage_colors.json` |
| Player Animator 动画 | `assets/<ns>/player_animator/<名字>.player_animation.json` |
| 逻辑机参数 | `<枪>_data.json` 的 `script_param`（`api:getScriptParams()`）|
| 状态机参数 | `<枪>_display.json` 的 `state_machine_param`（`context:getStateMachineParams()`）|
| 动画自带音效 | `assets/<ns>/tacz_sounds/<path>.ogg`（动画 `sound_effects` 引用）|
| 脚本主动播放 | `assets/<ns>/sounds/<path>.ogg` + `sounds.json` 注册，`ca.play_sound(api, "ns:事件名")` |

`combat/<枪id>_combat.json` 全字段：

```jsonc
{
  "weapon_knife": "true",                                // 字符串！true = 作者动画接管整身，TaCZ 的持枪姿势让路
  "enabled": true,
  "player_animation_file": "my_mod:player_animator/x_3p",// Player Animator 文件（可选）
  "animations": { "melee1": "x_melee1" },                // 状态机动画名 → PA 动画名（可选）
  "ysm_animations": { "melee1": "x_melee1" },            // 显式 YSM 映射（可选，优先于前缀）
  "ysm_animation_prefix": "x",                           // YSM 前缀（默认取枪 id 路径）
  "ysm_animation_ticks": 40                              // YSM 动画保持时长（tick）
}
```

⚠️ **文件名必须等于枪 id 的路径部分**：`limbus:black_silence` → `assets/limbus/combat/black_silence_combat.json`。
注册表是按文件名反推枪 id 的，拼错等于这把枪没有配置。

⚠️ `ca.play_sound` 的 id **必须带冒号**（`"limbus:xxx"`），少写会变成 `minecraft:` → 静默无声。

⚠️ **跨端共用参数要写两份且一致**：逻辑机读 `script_param`，状态机读 `state_machine_param`。
两边不一致 → 动画与伤害错位。

---

## 5. `ca` API 速查（53 个）

全部形如 `ca.xxx(api, ...)`，**枪包里请先用 `type(ca) == "table"` 判空**。

| 分组 | 接口 |
|---|---|
| 自身状态 | `health` `max_health` `is_hurt` `hurt_ticks` `last_damage` `is_attacked` `attack_ticks` `melee_ticks` `last_attacker` `on_health_below` `on_health_above` |
| 位移/朝向 | `push` `push_forward` `push_up` `push_side` `knockback` `face` `face_horizontal` `rotate_facing` `facing_yaw` `teleport_behind` `y_of` `pin` |
| 目标 | `target_in_view` `target_random` `distance_to` `is_alive` `holding_gun` |
| 闪避/防护 | `dodge` `dodge_off` `dodge_success_count` `dodge_fail_count` `ignore_dodge` `clear_iframes` `damage_cap` `damage_cap_off` |
| 子弹/伤害 | `set_bullet` `clear_bullet` `set_shot_count` `set_shot_dir` `damage` `explode` `bullet_hit_ticks` `melee_ticks` |
| 音效/日志 | `play_sound` `log` |
| flag/连携 | `set_flag` `get_flag` `clear_flags` `find_partners` `force_shoot` `force_melee` `link_attack` `link_skill` |

几处容易踩的点：

- **`ca.face` vs `ca.face_horizontal`**：前者连俯仰一起对准目标眼睛，后者**只转水平朝向**（保留玩家仰角）——位移/瞬移用后者手感更好。
- **`ca.teleport_behind(api, target, d)`**：`d` 为正 = 停在目标**面前** `d` 格，为负 = 落到**背后**。
- **`ca.clear_iframes(api, target)`**：原版每次受伤有 0.5 秒无敌帧，连段两下间隔小于它就只有前几下生效。
- **`ca.push` / `ca.knockback`** 单位是 **格/tick**，加到当前速度上；地面滑行 ≈ 值 × 2.2 格，空中远得多。
- **`ca.push` 对玩家自己**：1.6.1 起补发了 `ClientboundSetEntityMotionPacket`，否则服务端改速度客户端不认。

完整签名与默认值见 `src/main/java/com/taczcombatanims/lua/CombatAnimsLua.java`。

---

## 6. 枪包作者：三分钟上手

### 6.1 让这把枪用上第三人称方案

`assets/<ns>/combat/<枪id>_combat.json` 最少写这些：

```jsonc
{
  "weapon_knife": "true",
  "enabled": true,
  "ysm_animation_prefix": "my_gun"
}
```

### 6.2 在 Lua 里用战斗 API

```lua
function M.tick_heat(api, heat_time)
    if type(ca) ~= "table" then return end              -- 没装本 mod：安静跳过

    -- 常驻闪避窗口：14 点以下必闪，14~30 有 95% 概率闪
    ca.dodge(api, 0.95, 30.0, false, 10, 14.0, true, 0.6)

    -- 命中时把目标推开，并清无敌帧保证连段
    local target = ca.target_in_view(api, 8.0, 60.0)
    if target and ca.is_alive(api, target) then
        ca.clear_iframes(api, target)
        ca.knockback(api, target, 2.0, 0.15)
    end
end
```

### 6.3 让模型带上腿部挂点

见 [§3.3](#33-第一人称腿部渲染)。

---

## 7. 兼容性与已知问题

| 场景 | 结果 |
|---|---|
| 只装 TaCZ | 本 mod 只提供 API 与四色伤害；第三人称动画不生效（没有动画后端）|
| TaCZ + Player Animator | 作者动画生效，武器跟随手生效 |
| TaCZ + YSM | YSM 桥接生效（默认 roulette 播放） |
| TaCZ + YSM + Player Animator | 两个后端都可用，按 `combat` 配置选择 |
| 只装本 mod 没装 TaCZ | 会被 Forge 的依赖检查拦下，不会崩 |

**已知问题 / 限制**

- **YSM 模型不渲染 Player Animator 层**：YSM 换了模型渲染管线，所以给 YSM 模型做全身动作只能靠
  YSM 自己的片段（`animations/tac.animation.json`、`arm.animation.json`）；给 YSM 模型配
  `player_animation_file` 不会显示。手臂/腿要动，需要模型侧提供对应片段。
- **YSM 状态优先级**：YSM 不评估运行期新注册状态的优先级，无法"提权"，只能用模型侧片段覆盖。
- **只覆盖第一人称的腿**：第三人称的腿仍由玩家模型 / YSM 模型负责。
- **强依赖 TaCZ 内部类**：TaCZ 大版本更新可能让个别 mixin 失效；所有 mixin 都是 `require = 0`，
  失效时该功能安静关闭而不是崩游戏。
- **服务端权威**：力、闪避、限伤、瞬移都是服务端结算。

---

## 8. 安装 / 升级 / 卸载

1. 装好 Forge 1.20.1 + TaCZ（必需）。
2. 想要第三人称作者动画 → 装 Player Animator；想要 YSM 兼容 → 装 Yes Steve Model 2.x。
3. 把 `tacz_combat_anims-<版本>.jar` 丢进 `mods/`。
4. **客户端与服务器都要装**（服务端负责伤害/闪避/位移这类权威判定）。

**升级**：替换 jar，旧版改名 `.disabled` 或删掉；配置会自动补新键。
**卸载是安全的**：所有功能都是"枪包主动调用才有"，删掉后枪包脚本里的 `ca.*` 调用请用
`type(ca) == "table"` 保护（本 mod 的示例枪包就是这么写的）。

---

## 9. 构建

需要 **JDK 17**（JDK 21 会因为 Gradle 8.1.1 的构建脚本编译失败）：

```powershell
$env:JAVA_HOME = "<jdk-17>"
.\gradlew.bat build            # → build/libs/tacz_combat_anims-<版本>.jar
```

`libs/` 下的 `tacz-*.jar` / `playeranimator-1.0.jar` / `ysm-1.0.jar` 只用于**编译 + 开发环境运行**，
不会打进产物，也**不在本仓库里**（第三方 jar 不随源码分发）；`luaj-core.jar` / `luaj-jse.jar`
是 TaCZ jarjar 里的 LuaJ（3.0.8-figura），编译期需要。

```
src/main/java/com/taczcombatanims/
├── TaCZCombatAnims.java                  # @Mod 主类
├── api/CombatAnimsApi.java               # 战斗 / 位移 / 数值 API（服务端权威）
├── api/CombatStateStore.java             # 每玩家的闪避 / 限伤 / 血量 / 子弹 / flag 状态
├── client/CombatAnimationPlayer.java     # 唯一入口：把枪包动画分发给两个后端
├── client/PlayerAnimatorBackend.java     # 所有 Player Animator 调用都关在这里
├── client/YsmAnimationBridge.java        # YSM：注册状态 / 轮盘播放 / 静音冲突状态
├── client/LegRender.java                 # leftleg_pos / rightleg_pos → 画玩家的腿
├── client/WeaponTransformApplier.java    # rightItem / leftItem 骨骼 → 枪的位置
├── combat/                               # 四色伤害：注册表、处理器、工具提示
├── command/CombatAnimsCommand.java       # /tacz_combat_anims
├── data/                                 # <枪>_combat.json 的模型、注册表、重载
├── event/                                # Forge 事件：注册层、受击、子弹、补扫
├── lua/CombatAnimsLua.java               # ca 表：把 API 暴露给枪包 Lua
└── mixin/                                # TaCZ / YSM / Player Animator 的注入点
```

---

## 10. 版本号规则

语义化版本 `MAJOR.MINOR.PATCH`：

| 段 | 什么时候加 |
|---|---|
| **MAJOR** | 破坏性改动：删除/改名 `ca.*`、数据格式变更、依赖的 TaCZ 主版本变化 |
| **MINOR** | 向后兼容的新功能：新增 `ca.*`、新增渲染能力、新增数据字段 |
| **PATCH** | 只修 bug / 调数值 |

`1.1.x` 是内部开发流水号，**首次公开发布统一收成 1.2.0**。完整历史见 [`CHANGELOG.md`](CHANGELOG.md)。

---

## 11. 安全性与许可

- 所有 mixin 都是 `remap = false` + `require = 0`：目标方法改名只会让该功能安静失效，不会炸游戏。
- 引用 Player Animator / YSM 的类全部隔离在独立类里，只在 `ModList.isLoaded` 之后才被链接 →
  「没装」不会变成 `NoClassDefFoundError`。
- 本仓库**不包含**任何第三方 jar（TaCZ / YSM / Player Animator / LuaJ 依赖都在 `libs/`，已被 `.gitignore` 排除）。
- MIT：可自由用于整合包、二次分发、闭源枪包。

---

## 12. 作者

| 名字 | 角色 | 主要贡献 |
|---|---|---|
| **Mocha** | 原作者 | 第三人称动画兼容（Player Animator 后端 + `combat/<枪id>_combat.json` 注册表骨架）|
| **木林科夫** | **现任维护** | 战斗 API（`ca` 表，53 个接口）、YSM 桥接、第一人称腿部渲染、四色伤害、之后的开发与维护 |

发布、Issue、功能请求都找现任维护者。
