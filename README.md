# TaCZ Combat Anims

> **TaCZ（Timeless and Classics Zero）1.20.1 的火控/表现扩展。**
> 它把 **tacz_first_to_third** 的第三人称持枪回放与手臂 IK 移植到 Forge 1.20.1，补上第一人称自己的腿，
> 并给枪包提供一张 Lua 战斗 API 表（`ca`）、四色伤害层和「特效子弹」系统。

**English TL;DR** — A Forge 1.20.1 companion mod for TaCZ gun packs: third-person gun replay + real
arm IK ported from `tacz_first_to_third` (TaCZ's own 3P pose/animation is disabled), first-person
player legs drawn from `leftleg_pos` / `rightleg_pos` locator nodes, a 55-function server-authoritative
Lua combat API (`ca`), a four-colour damage layer, and a "bullet effect" system that turns real TaCZ
bullet entities into stationary, zero-damage visual effects.

| | |
|---|---|
| Minecraft | 1.20.1 |
| Forge | 47.x（开发基线 47.2.0）|
| 硬依赖 | TaCZ 1.20.1 **build `1023-073959` 或 `1.2.0` / `1.2.0-hotfix2`**（1.1.8-hotfix2 不支持）|
| 软依赖 | 无（YSM 玩家的模型不受影响；Player Animator / YSM 动画桥接已移除）|
| 当前版本 | **1.9.12** |
| 许可 | GNU GPL v3（见文末「许可与致谢」）|

---

## 目录

- [1. 功能总览](#1-功能总览)
- [2. 第三人称回放与手臂 IK](#2-第三人称回放与手臂-ik)
- [3. 第一人称腿部定位组](#3-第一人称腿部定位组)
- [4. 特效子弹系统](#4-特效子弹系统)
- [5. 四色伤害层](#5-四色伤害层)
- [6. Lua `ca` API（55 个）](#6-lua-ca-api55-个)
- [7. 从旧版本迁移](#7-从旧版本迁移)
- [8. 兼容性与已知问题](#8-兼容性与已知问题)
- [9. 安装 / 升级 / 卸载](#9-安装--升级--卸载)
- [10. 构建](#10-构建)
- [11. 许可与致谢](#11-许可与致谢)

---

## 1. 功能总览

| 能力 | 默认 | 由谁触发 |
|---|---|---|
| 第三人称枪械回放 + 真实手臂 IK | 所有 TaCZ 枪在第三人称自动生效 | 1.9.6 起接管原版手持层渲染 |
| 禁用 TaCZ 自带第三人称姿态 / Player Animator 动画 | 总是开启 | 避免两套第三人称动作叠加 |
| 第一人称腿部（玩家皮肤） | 仅当枪模型有 `leftleg_pos` / `rightleg_pos` 节点 | TaCZ 第一人称渲染时自动挂接 |
| Lua 战斗 API `ca.*` | 表始终存在（55 个函数） | 枪包状态机 / 逻辑 Lua 调用 |
| 四色伤害层 | 仅当枪包提供 `damage_colors.json` | 物品简介 + 命中效果 |
| 特效子弹 | 仅当枪包提供 `bullet_effects.json` | 枪包 Lua 调 `ca.spawn_fx` |
| 调试命令 `/tacz_combat_anims` | 需要 OP | 重载 / 状态 / 热栏展示位姿调试 |
| 天杀星刀伤害锁疗 | 对 `limbus:tianshaxingdao` 造成的伤害自动生效 | 目标被天杀星刀打掉的血量无法被治疗恢复；死亡/复活后解除 |

本模组**不改枪的数值、配方、弹药消耗**，只提供表现层与战斗状态 API。

---

## 2. 第三人称回放与手臂 IK

1.9.6 起，第三人称不再使用「把枪挂在手上 + TaCZ 自带持枪姿势」的结构，而是照搬参考模组
[`tacz_first_to_third`](https://github.com/raiiiden) 的做法：

- `ItemInHandLayer` 在第三人称下被取消，原版「挂在手上」的枪不再绘制；
- **GunReplay** 用枪自己的状态机动画在身前重放整把枪（含瞄准、奔跑、换弹、收枪等枪模型姿态）；
- **真实 `PlayerModel` 手臂**通过 IK（`HandRig` / `ArmFit` / `ArmSwing` / `ArmTether`）从肩膀连到枪的
  `lefthand_pos` / `righthand_pos` 握持点，而不是画两条独立的假手臂；
- 附带参考模组的 **BodyFollow**（身体跟随/下蹲）、**AimTracker**、**SightAnchor**、**GunClear** /
  **TorsoClear**（防穿模）、**PouchReload**（换弹弹匣）、**DrawGate**、**ProneCorrection** 等；
- 第三人称下取消 TaCZ 的镜头后坐/镜头动画（`CameraSetupEvent`），避免镜头和回放打架；
- 本地玩家每帧捕获枪骨姿态（`PoseTracker`），经 Forge `SimpleChannel`
  （`tacz_combat_anims:first_to_third_pose`）同步给 64 格内的其他玩家，远端用同一套回放绘制；
- **TaCZ 自带的第三人称姿态被禁用**：`InnerThirdPersonManager.setRotationAnglesHead` 被取消，
  `com.tacz.guns.compat.playeranimator.animation.AnimationManager` 的整套第三人称 Player Animator
  动画（持枪/奔跑/瞄准/开火/换弹/近战/旋转层）也被取消。现在第三人称只由本模组的回放 + IK 驱动。

> **YSM / 其他玩家模型**：该移植只作用于 `PlayerModel`（原版/普通玩家模型），YSM 替换的模型不经过
> `PlayerModel`，因此 YSM 玩家的模型与动画保持原样。

移植代码位于 `com.raiiiden.taczfirsttothird.*`，使用独立的 `tacz_first_to_third.mixins.json`。

---

## 3. 第一人称腿部定位组

TaCZ 只提供手部定位组 `lefthand_pos` / `righthand_pos`。本模组在 `BedrockGunModel` 构造完成后补充注册：

- `leftleg_pos` → 左腿
- `rightleg_pos` → 右腿

枪模型（geo JSON）里**有这两个骨头时才会绘制**，没有就什么也不做。
渲染只发生在第一人称（`ItemDisplayContext.firstPerson()`），使用**当前玩家自己的皮肤**烘焙原版
`PlayerModel` 腿部，不依赖任何额外模组。变量/动画驱动这两个节点即可控制腿的位置与摆动。

---

## 4. 特效子弹系统

把 **TaCZ 的子弹实体**当作纯视觉特效载体：不移动、无重力、无碰撞、零伤害，但真实存在、会同步给其他玩家。

### 4.1 文件位置（两份都要放）

```
<枪包>/assets/<命名空间>/combat/bullet_effects.json   ← 客户端读取（渲染表）
<枪包>/data/<命名空间>/combat/bullet_effects.json     ← 服务端读取（生成/寿命表；与上面保持一致）
```

和 `damage_colors.json` 一样，这两份文件都是「资源重载」时重新扫描的；`/tacz_combat_anims reload`
可强制客户端重扫，`/tacz_combat_anims status` 可看当前加载条目数。

### 4.2 条目格式

```json
{
  "limbus:tianshaxing_fx_right": {
    "texture": "limbus:textures/effect/tianshaxing_fx.png",
    "frames": 1, "columns": 1, "fps": 0,
    "width": 2.4, "height": 2.4,
    "life_ticks": 600,
    "mode": "fixed",
    "offset": [0.0, 0.0, 0.0],
    "pitch": 0.0,
    "fade": 20,
    "tint": [0.35, 0.6, 1.0],
    "use_ammo_model": true
  }
}
```

| 字段 | 说明 |
|---|---|
| `texture` | 必填（非空）；贴图资源位置。`use_ammo_model=false` 时用于旧版 quad 渲染 |
| `life_ticks` | **特效存在时间**（tick，20 tick = 1 秒）。由代码读取，不写死 |
| `offset` | 出生位置偏移 `[右, 上, 前]`，相对于玩家实体原点 `(0,0,0)`（脚底） |
| `pitch` | 固定仰俯角（度，**抬头为正、低头为负**）；`ca.spawn_fx` 不传角度时使用 |
| `mode` | `"fixed"` / `"follow"`，仅旧版 quad 路径使用 |
| `use_ammo_model` | `true`：绘制该特效弹药在 `display/ammo` 里配置的 `entity` 模型与贴图；`false`：旧版 billboard quad（`frames/columns/fps/width/height/fade/tint`） |
| `frames` / `columns` / `fps` / `width` / `height` / `fade` / `tint` | 旧版 quad 路径的帧动画与着色参数 |

`use_ammo_model=true` 时，对应的特效弹药需要：
`data/<ns>/index/ammo/<id>.json` + `assets/<ns>/display/ammo/<id>_display.json`（带 `entity.model` 与 `entity.texture`）。

### 4.3 生成方式：`ca.spawn_fx`

```lua
ca.spawn_fx(api, "limbus:tianshaxing_fx_right", 45)  -- 角度 45°（抬头为正）
ca.spawn_fx(api, "limbus:tianshaxing_fx_left", -30)  -- 不传第三个参数则用条目的 pitch
```

服务器端直接生成一颗 `EntityKineticBullet`（不经过 `shootOnce` / `set_bullet`）：

- 位置 = 玩家实体原点 + `offset`（`offset = [0,0,0]` 时就在玩家原点出生）；
- 朝向 = **玩家右方**（`yaw = 玩家 yaw + 90°`），`xRot = -角度`（正角度抬头）；
- 伤害 `damageModifier = 0`、速度 0、无重力、无碰撞；
- 寿命 = 条目的 `life_ticks`；到点由 `EffectBulletTickMixin` 移除；
- `EffectBulletTickMixin` 对特效弹取消 TaCZ 的 tick（否则 TaCZ 会按 0 速度把 `yaw/xRot` 改回 0）；
- `BulletModelHandler` 对特效弹直接放行，不走 `set_bullet` / 齐射次数 / 弹药替换；
- 渲染（`EntityBulletRendererMixin`）：`use_ammo_model=true` 时用弹药 display 的模型/贴图，
  在实体原点 `(0,0,0)`、按 `yaw` 与固定角度摆放；否则走旧 quad 路径。

首次生成/首次渲染时日志会打印 `[BulletEffect] ...`，排查时可在 `latest.log` 里搜索。

> 1.9.9 中特效弹药实体使用「面片立起 + 按固定仰俯角倾斜」的摆放（`rotY(270° - yaw)` 再 `rotX(角度)`）；
> 1.10.x 的几种镜头朝向实验未包含在本版本。

---

## 5. 四色伤害层

枪包在 `assets/<命名空间>/combat/damage_colors.json` 中按枪 id 配置伤害颜色：

- **红（物理）**：普通伤害，无附加效果；
- **白（精神）**：命中附带虚弱；
- **黑（侵蚀）**：命中附带凋零；
- **苍白（灵魂）**：按目标最大生命百分比结算，无视护甲（可配 `pale_percent`）。

物品简介里会显示对应的颜色标记与伤害类型，命中时由模组施加对应状态。四色图标直接复用 TaCZ 渲染。

---

## 6. Lua `ca` API（55 个）

`ca` 表自动注入 TaCZ 枪包 Lua 环境（由 `ScriptManagerMixin` 在 `initGlobals` 末尾安装）。
所有接口都是**服务端权威**，客户端调用会静默返回 `false` / `nil`；第一个参数始终是 Lua 脚本拿到的 `api`。

### 位移 / 闪避 / 无敌帧（10）

`push`、`push_forward`、`push_up`、`push_side`、`dodge`、`dodge_off`、`ignore_dodge`、
`dodge_success_count`、`dodge_fail_count`、`clear_iframes`

### 伤害 / 状态 / 击退（18）

`knockback`、`damage`、`explode`、`pin`、`force_kill`、`damage_cap`、`damage_cap_off`、
`health`、`max_health`、`on_health_below`、`on_health_above`、`is_alive`、`is_hurt`、`hurt_ticks`、
`is_attacked`、`attack_ticks`、`last_damage`、`last_attacker`

- `force_kill(api, target)`：无视护甲与无敌帧直接击杀（`generic_kill`，失败时回退为清血 + `die`）；
- `damage_cap` / `damage_cap_off`：限制单次受击伤害上限。

### 目标 / 朝向（8）

`target_in_view`、`target_random`、`distance_to`、`face`、`face_horizontal`、`rotate_facing`、
`facing_yaw`、`teleport_behind`

### 枪 / 弹丸 / 连携 / 特效（13）

`holding_gun`、`set_bullet`、`clear_bullet`、`spawn_fx`、`set_shot_count`、`set_shot_dir`、
`bullet_hit_ticks`、`force_shoot`、`force_melee`、`melee_ticks`、`find_partners`、`link_attack`、`link_skill`

### 标志 / 音效 / 杂项（6）

`set_flag`、`get_flag`、`clear_flags`、`play_sound`、`log`、`y_of`

> 具体参数与返回值以 `CombatAnimsLua.java` / `CombatAnimsApi.java` 中的实现为准。

---

## 7. 从旧版本迁移

- **≤1.9.6 的第三人称动作映射已移除**：不再读取 `assets/<ns>/combat/<gun>_combat.json`，
  也不再有任何 Player Animator / YSM 全身动画桥接。枪包里这些 `*_combat.json` 可以直接删除，
  留着也不会被加载。
- **配置文件 `tacz_combat_anims-client.toml` 已移除**（旧版只有 YSM/压制动画相关选项）。
- **第三人称完全由 1.9.6 移植的 `tacz_first_to_third` 回放接管**，并在 1.9.8 禁用了 TaCZ 自带的
  第三人称姿态与 Player Animator 动画。
- **特效系统**：1.9.7 起特效改为服务器端直接生成子弹实体；1.9.9 起支持按角度生成、`force_kill`、
  特效表双端重载。旧的 `ca.set_bullet` + `shootOnce` 生成方式仍可作为普通弹丸替换逻辑使用，但不再推荐用于特效。
- 1.9.10 起同时支持 TaCZ `1023-073959` 与 `1.2.0` / `1.2.0-hotfix2`；`1.1.8-hotfix2` 不在支持范围内。

---

## 8. 兼容性与已知问题

- **TaCZ 版本**：同时支持 `1023-073959` 与 `1.2.0` / `1.2.0-hotfix2`（两者的客户端 API 与 mixin 目标一致；
  `ScriptManager` 在 1.2.x 中改成每次重载创建新的 `Globals`，模组已同时兼容两种布局）。
  `1.1.8-hotfix2` 缺少所需客户端 API，不支持。
- **YSM**：只接管原版 `PlayerModel`；YSM 模型不受第三人称回放影响。YSM 下第一人称腿部仍然渲染玩家皮肤腿。
- **Player Animator**：参考模组自带的 `PlayerAnimatorCompat` 仍可被玩家自身的 Player Animator 动画触发，
  但 TaCZ 枪包通过 `AnimationManager` 触发的第三人称动画已被禁用。本版本不再提供旧版「枪包动画 → Player Animator/YSM」桥接。
- **EMF**：参考模组的 `EmfArmHook` 没有移植（未安装 EMF 的环境无影响）；反射型兼容代码保留但不会生效。
- **特效弹只看 ammo id**：任何子弹只要 ammo id 在 `bullet_effects.json` 里都会被冻结成特效弹，
  因此不要把伤害弹药的 ammo id 配进特效表（或用独立 ammo id）。
- **专用服**：`bullet_effects.json` 必须同时存在于 `data/<ns>/combat/`，否则服务端无法生成特效弹。
- **兼容类**：LrTactical / Eject / Lean / Player Animator 的可选兼容类保留，未安装对应模组时自动空转。

---

## 9. 安装 / 升级 / 卸载

1. 安装 Minecraft 1.20.1 + Forge 47.x（推荐 47.4.13）；
2. 把 TaCZ 1.20.1 `1023-073959` 放入 `mods/`；
3. 把 `tacz_combat_anims-<版本>.jar` 放入 `mods/`；
4. 枪包（含 `bullet_effects.json` / `damage_colors.json`）放入游戏目录的 `tacz/` 文件夹；
5. 启动客户端（本模组逻辑为双端通用，客户端与专用服都需要安装）。

卸载：删除 jar 即可。枪包里的 `bullet_effects.json` / `damage_colors.json` 不影响原版 TaCZ（会被忽略）。

---

## 10. 构建

要求：JDK 17、ForgeGradle 6（Gradle Wrapper 已包含）。

`libs/` 不随仓库分发，需要自行准备以下 jar 放进 `libs/`：

| 文件名 | 来源 |
|---|---|
| `libs/tacz-1023-1.0.jar` | TaCZ 1.20.1 build `1023-073959` 的 `tacz-1.20.1-1023-073959-all.jar`（也可以换成 `tacz-forge-1.20.1-1.2.0-hotfix2.jar` 并把 `build.gradle` 里的文件名改掉）|
| `libs/luaj-core.jar`、`libs/luaj-jse.jar` | LuaJ 3.0.8（TaCZ 内置的同一版本）|
| `libs/simplebedrockmodel.jar` | 从 TaCZ 1023 jar 中提取的 `simplebedrockmodel` 类（`com.github.mcmodderanchor.simplebedrockmodel.*`；TaCZ 的 `AnimateGeoItemRenderer` 继承它，编译需要）|

```bash
./gradlew build
# 产物：build/libs/tacz_combat_anims-<mod_version>.jar
```

版本号在 `gradle.properties` 的 `mod_version` 里；版本规则：不兼容改动升 MAJOR、向下兼容的新功能升 MINOR、修复升 PATCH。
构建脚本会把 `jar` 按 *Forge* 的 SRG 名称重混淆（`reobfJar`），并写入两份 mixin 配置
（`tacz_combat_anims.mixins.json` 与 `tacz_first_to_third.mixins.json`）。

---

## 11. 许可与致谢

- 本项目整体按 **GNU General Public License v3.0 (GPL-3.0-only)** 分发，全文见 `LICENSE`。
- 第三人称枪械回放 / 手臂 IK（`com.raiiiden.taczfirsttothird.*` 及 `tacz_first_to_third.mixins.json`）
  移植自 **tacz_first_to_third**（作者 raiiiden，GPL-3.0），按其许可条款再分发。
- 依赖 **TaCZ (Timeless and Classics Zero)** 的客户端 API；不包含其代码或资源。
- 作者：木林科夫（GitHub [`xuange945`](https://github.com/xuange945)）
- 仓库：<https://github.com/xuange945/tacz-combat-anims>
