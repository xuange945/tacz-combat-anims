# MC百科词条稿 · TaCZ Combat Animations

> 这份文件是**提交给 MC百科**用的词条正文与字段清单，不参与构建。
> 图片：`docs/mcmod-cover.png`（1200×675 封面）、`logo.png`（256×256 图标）。

---

## 一、填表字段

| 字段 | 内容 |
|---|---|
| 中文名 | TaCZ 战斗动画 |
| 英文名 | TaCZ Combat Animations |
| 简称 / 别名 | TaCZ Combat Anims、TCA |
| 模组ID | `tacz_combat_anims` |
| 支持版本 | Minecraft **1.20.1** |
| 运行环境 | **Forge 47.x**（开发基线 47.4.13） |
| 前置模组 | **TaCZ（Timeless and Classics Zero）≥ 1.1.0，必需**（开发基线 `1023-073959`） |
| 联动模组 | Player Animator（作者动画后端）、Yes Steve Model ≥ 2.0（YSM 桥接）—— 均为**可选** |
| 客户端/服务端 | 两端都要装（服务端负责伤害 / 闪避 / 位移的权威结算） |
| 开源协议 | MIT |
| 源码 / 发布 | https://github.com/xuange945/tacz-combat-anims |
| 作者 | Mocha（原作者）、木林科夫（现任维护） |
| 图标 | `logo.png` |

---

## 二、一句话简介

> **TaCZ 的附属模组**：把冷兵器 / 近战枪的第三人称全身动作、第一人称腿部渲染，以及 53 个战斗 Lua 接口交给枪包作者使用。

---

## 三、它和 TaCZ 是什么关系（重点）

本模组是 **TaCZ（Timeless and Classics Zero）的附属模组**，不是独立的枪械模组：

- **它不提供任何枪械**：枪、弹药、模型、动画、贴图全部仍由枪包（Tacz 枪包）提供；本模组只提供“让枪包能操作玩家身体与战斗状态”的底层能力。
- **它必须依赖 TaCZ 才能运行**：`mods.toml` 里把 TaCZ 声明为必需前置，没有 TaCZ 会被 Forge 拦下，不会崩游戏。
- **它不修改 TaCZ 本体的数据**：不改变枪支数值、弹道、伤害公式、资源格式；所有改动都是“枪包主动调用才有”的可选能力。
- **它是 TaCZ 生态的补位**：TaCZ 把冷兵器也当作“枪”处理，因此第三人称只有举枪姿势、第一人称没有玩家的腿、冷兵器也没有闪避/位移这类手感。本模组补的正是这三块。
- **它与 TaCZ 的对接方式**：通过 TaCZ 的公开 API（`ModernKineticGunScriptAPI`、`AnimationStateContext`、`GunAnimationStateContext` 等）与少量 `require = 0` 的 mixin；TaCZ 大版本更新导致注入点消失时，对应功能会安静关闭而不是崩游戏。

---

## 四、它提供什么

### 1. 第三人称全身动作

- 枪包状态机执行 `runAnimation("melee1", …)` 时，把同名动画播到**玩家身上**；
- 后端可选 **Player Animator**（作者动画文件）或 **Yes Steve Model**（`<前缀>_<动画名>` 的模型片段）；
- 装了 YSM 时使用 YSM 后端，两者不会抢同一套骨骼；两个后端都没装则完全静默。

### 2. 第一人称的腿

- TaCZ 只提供 `lefthand_pos` / `righthand_pos` 两个手部定位组，本模组补 `leftleg_pos` / `rightleg_pos`；
- 用**玩家自己的皮肤**绘制原版 `PlayerModel` 的腿（基础层 + 裤腿外层），因此装了 YSM 也照样有腿；
- 模型里没有这两个骨骼则不生效（零成本）。

### 3. 武器跟随手

- 按作者动画里 `rightItem` / `leftItem` 骨骼的变换移动枪的位置。

### 4. 53 个战斗 Lua 接口（`ca.*`）

| 分组 | 接口 |
|---|---|
| 自身状态 | `health` `max_health` `is_hurt` `hurt_ticks` `last_damage` `is_attacked` `attack_ticks` `melee_ticks` `last_attacker` `on_health_below` `on_health_above` |
| 位移 / 朝向 | `push` `push_forward` `push_up` `push_side` `knockback` `face` `face_horizontal` `rotate_facing` `facing_yaw` `teleport_behind` `y_of` `pin` |
| 目标 | `target_in_view` `target_random` `distance_to` `is_alive` `holding_gun` |
| 闪避 / 防护 | `dodge` `dodge_off` `dodge_success_count` `dodge_fail_count` `ignore_dodge` `clear_iframes` `damage_cap` `damage_cap_off` |
| 子弹 / 伤害 | `set_bullet` `clear_bullet` `set_shot_count` `set_shot_dir` `damage` `explode` `bullet_hit_ticks` |
| 音效 / 日志 | `play_sound` `log` |
| flag / 连携 | `set_flag` `get_flag` `clear_flags` `find_partners` `force_shoot` `force_melee` `link_attack` `link_skill` |

全部**服务端权威**，客户端只做表现。枪包里用 `type(ca) == "table"` 判空即可安全降级。

### 5. 四色伤害（可选）

枪包在 `assets/<命名空间>/combat/damage_colors.json` 里给每把枪标色，本模组负责：

| 颜色 | 命中附加 |
|---|---|
| 红（物理） | 无 |
| 白（精神） | +10% 魔法伤害、目标虚弱 |
| 黑（侵蚀） | +18% 伤害、目标凋零 |
| 苍白（灵魂） | 按 `pale_percent` 结算目标最大生命的真伤、抹去目标一个正面效果 |

枪的简介里会在子弹行右侧显示对应图标与「伤害类型」文字。

### 6. 动画互斥（默认关）

需要时可以让“附属动画播放期间，其它动画层让路”（Player Animator 层 / TaCZ 第三人称开火动作 / YSM 其它状态）。
**默认全部关闭**——因为默认开启会让没有对应碎片的模型显得“动画消失”。

### 7. 指令

```
/tacz_combat_anims status
/tacz_combat_anims reload
/tacz_combat_anims display <枪> <槽位> …
```

---

## 五、安装

1. 装好 **Forge 1.20.1（47.x）** 与 **TaCZ**（必需）；
2. 想用作者动画 → 装 **Player Animator**；想用 YSM 兼容 → 装 **Yes Steve Model 2.x**（可选）；
3. 把 `tacz_combat_anims-<版本>.jar` 放进 `mods/`；
4. **客户端与服务端都要装**；
5. 进游戏后 `/tacz_combat_anims status` 可确认三个后端是否可用。

**卸载是安全的**：所有能力都是“枪包主动调用才有”，删掉模组后枪包脚本里的 `ca.*` 调用会被 `type(ca) == "table"` 判空跳过。

---

## 六、配置

`config/tacz_combat_anims-common.toml`：

| 键 | 默认 | 说明 |
|---|---|---|
| `suppress.enabled` | false | 动画互斥总开关 |
| `suppress.player_animator_stack` | false | 只放行本模组的 Player Animator 层 |
| `suppress.tacz_third_person` | false | 跳过 TaCZ 的第三人称开火 / 换弹 / 近战动作 |
| `ysm.suppress_all` | false | 停用 YSM 全部状态（保留核心层） |
| `ysm.suppress_animations` | 列表 | 需要静音的 YSM 状态名 |
| `ysm.keep_animations` | `main/parallel/pre_parallel` | 永不静音的 YSM 核心层 |
| `ysm.drive_model` | true | 是否由本模组驱动 YSM 模型动画 |
| `ysm.use_states` | false | false = 轮盘直接播放（推荐）；true = 注册 YSM 状态列表 |

---

## 七、兼容性与已知问题

- **只装 TaCZ**：本模组只提供 API 与四色伤害，第三人称动作不生效（没有动画后端）。
- **TaCZ + Player Animator**：作者动画与武器跟随手生效。
- **TaCZ + YSM**：YSM 桥接生效（默认轮盘播放）。
- **YSM 模型不渲染 Player Animator 层**：YSM 换了模型渲染管线，给 YSM 模型做全身动作只能靠 YSM 自己的片段（`animations/tac.animation.json`、`arm.animation.json`）。
- **只覆盖第一人称的腿**：第三人称的腿仍由玩家模型 / YSM 模型负责。
- **强依赖 TaCZ 内部类**：TaCZ 大版本更新可能让个别 mixin 失效；所有 mixin 都是 `require = 0`，失效时该功能安静关闭。

---

## 八、相关视频

- 【TaC：Zero】巴勒莫之剑 —— https://www.bilibili.com/video/BV1yApJ6HECn/
- 【TaC：Zero】天退星刀 —— https://www.bilibili.com/video/BV15Qpw6dEma/
- 【TaC：Zero 月亮计划枪包】莱瓦汀 —— https://www.bilibili.com/video/BV1TxxC6vEpz/
- 【TaC：Zero 月亮计划枪包】漆黑噤默手套 furioso —— https://www.bilibili.com/video/BV1K1Wz6EEBy/

（这些视频演示的是使用本模组能力的枪包，不是模组本身的功能单测。）

---

## 九、更新日志（摘要）

完整历史见 `CHANGELOG.md`。

- **1.7.4**：新增模组图标。
- **1.7.1 ~ 1.7.3**：YSM 集成改为“轮盘直接播放”（不再注册状态、不再静音 YSM 动作），修复四肢被固定的问题。
- **1.6.x**：四色伤害修复（服务端重载不再清空颜色表）、玩家位移补发速度包、连段输入缓冲、furiso 抗打断。
- **1.3.0**：内置第三方 E.G.O 双枪（圣宣）的墨蝶特效与换弹规则。
- **1.2.0**：首次公开发布（从 1.1.x 内部流水线收敛）。

---

## 十、致谢与协议

- 原作者 **Mocha**（第三人称动画兼容与数据注册表骨架）
- 现任维护 **木林科夫**（战斗 API、YSM 桥接、腿部渲染、四色伤害）
- MIT 协议，可自由用于整合包与闭源枪包

> 本模组不包含任何第三方 jar（TaCZ、Yes Steve Model、Player Animator 均作为依赖由玩家自行安装）。

---

## 十一、提交前检查清单

- [ ] 已在 MC百科搜索 TaCZ，并在词条“前置模组”里关联它
- [ ] 上传 `docs/mcmod-cover.png` 作为封面、`logo.png` 作为图标
- [ ] 正文按“短段落 + 表格”粘贴（MC百科编辑器不支持嵌套列表）
- [ ] 视频区插入 4 条 B 站链接
- [ ] 下载区填 GitHub Release：https://github.com/xuange945/tacz-combat-anims/releases
- [x] 确认公开版本**不包含**未获授权的第三方内容（1.7.5 起公开构建已移除圣宣实现，jar 内 `ink` 类为 0）
