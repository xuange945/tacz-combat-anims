# 更新日志

## 1.9.12 — 天杀星刀伤害无法恢复

- 新增 `TianshaxingWoundHandler`：被 `limbus:tianshaxingdao` 造成的伤害会记录一个「可治疗上限」
  （`cap = min(旧 cap, 此击后剩余血量)`）；之后的任何治疗（含自然回血/药水/其他 mod）最多只能回到该上限，
  天杀星刀打掉的血量不会恢复。受到其它来源的伤害后再治疗仍只能回到该上限。
- 目标死亡或玩家重生后清除记录，复活后恢复正常治疗（弱引用实体记录，死亡事件移除）。
- 同时兼容 TaCZ 1023-073959 与 1.2.0 / 1.2.0-hotfix2。
- 枪包侧（月亮计划）无需额外 Lua 调用：子弹自带 gunId 即可识别，非弹丸伤害则按出手者主手是否为天杀星刀判断。

## 1.9.11 — 特效朝向回到 1.9.9 的表现

- 撤销 1.9.10 的特效朝向翻转：面片倾斜方向改回 `rotX(-xRot)`（与 1.9.9 一致），其余参数不变。
- 保留 1.9.10 的 TaCZ 1.2.0 / 1.2.0-hotfix2 兼容修复（`ScriptManagerMixin`）。

## 1.9.10 — 兼容 TaCZ 1.2.0-hotfix2；特效朝向改为朝前

- **修复 TaCZ 1.2.0 / 1.2.0-hotfix2 启动崩溃**：`ScriptManagerMixin` 不再用 `@Shadow` 直接取 `globals` 字段
  （1.2.x 已删除该字段并改为每次重载调用 `createGlobals(Map)`，缺失的 `@Shadow` 字段会让 mixin 应用直接失败）。
  现在同时挂 `createGlobals`（1.2.x）与 `initGlobals`（1023）两个可选注入点，旧版字段用反射读取。
- `mods.toml` 的 TaCZ 依赖下限改为 `[1.2.0,)`，并移除已失效的 Player Animator / YSM 软依赖声明。
- 特效渲染的倾斜方向翻转：正角度现在让面片法线指向玩家正前方/前上方（原为朝后/朝玩家）；其余不变。

## 1.9.9 — 天杀星刀全技能 / 25 弹丸 / 特效按角度生成

- 天杀星刀（`limbus:tianshaxingdao`）完整实现六个技能组：挥砍 / 涂抹 / 泼洒 / 描绘 / 天杀 / 强化三技能，
  逐段命中时间、伤害、击退、位移、强制击杀按动画时间表执行；每段攻击 25 颗弹丸，`calcSpread` 沿特效角度铺成扇面。
- 特效子弹：`ca.spawn_fx(api, ammoId[, angle])` 在服务器端直接生成原地不动的 `EntityKineticBullet`，
  零伤害、无重力、无碰撞，朝向玩家右方，仰俯角取固定角度（抬头为正），寿命取 `bullet_effects.json` 的 `life_ticks`。
- 新增 `ca.force_kill`；特效表双端注册重载；特效子弹 tick 冻结。
- 更新资源：天杀星刀新模型/贴图（含 `_n`/`_s`）、hud/slot/ammo_slot、20 个技能音效、完整 24 段动画及音效引用修正。
- 1.9.8：禁用 TaCZ 自带第三人称姿态与 Player Animator 动画。
- 1.9.6：第三人称枪械回放 + 手臂 IK 从 `tacz_first_to_third` 移植（GPL-3.0），替代旧版动作层。
- 1.9.7：移除旧版 `*_combat.json` 第三人称动作映射、Player Animator / YSM 动画桥接与旧配置文件。

版本号规则见 `README.md` §3（语义化 `MAJOR.MINOR.PATCH`）。
`1.1.x` 是内部开发流水号，**1.2.0 是首次公开发布**。

---

## 枪包侧（月亮计划，纯 Lua，无需重装 mod）
- 2026-11-28：枪包 **1.3.1** —— 修正「拿近战武器攻击却播枪械手持姿势」的一组数据缺陷：
  `black_slience_combat.json` 文件名拼写错（注册表按文件名取枪 id，`limbus:black_slience`
  匹配不上 `limbus:black_silence`，等于漆黑噤默完全没有 combat 配置）→ 改名 `black_silence_combat.json`；
  `black_silence_data.json` 缺 `exception_api_extension.melee_weapon.animation_3p.ysm_animation_type = "sword"`
  → 补上（YSM 因此不再把它当枪，不再套持枪动画）；`tiantuixing` / `vergilius` 的 `weapon_knife` 由 false 改 true；
  `murasame` / `murasame2` / `valencina` 原本没有任何 combat 配置 → 补上（全部 `weapon_knife: true`）。
- 2026-11-14：`black_silence_logic.lua` 的 furiso 第 14/15 段改为 **0:75（750ms）** 就切下一段（参数 `furiso_auto_ms`，默认 750），第 16 段仍完整播完。旧行为是等整段动画播完（1810ms / 1560ms）才推进，动作打完还空摆。
- 2026-11-14：招式书（`data\limbus\recipes\gun\redmit_manual.json`）从 13 页补到 **21 页**，新增漆黑噤默 7 页（总览 / 十把武器 2 页 / 窗口 / 冲刺 / furiso 就绪 / furiso 段表）与阿赖耶识 1 页；前 13 页逐字节未动。
- 同日：`lang/zh_cn.json`、`en_us.json` 里漆黑噤默的「单发/连发/全自动循环」改为「单发/连发循环」（数据 `fire_mode` 只有 semi/burst，没有全自动）。
- 同日：冲刺位移改由 `dash_dist`（默认 2.4 格）单向控制；`hold_gap_ms 60`、输入预排队（`chain_min_ms 60`）、furiso 抗打断 `furiso_cancel_ms 500`、逻辑工作室 `win/next`、rpm 600。

## 1.6.7 — 招式期间不再和 YSM 的待机动作叠加

### 修复
- **动作叠加**：YSM 的状态是分层叠加的。1.6.6 只静音了 `hold_* / swing / fire / use`，
  身体那层仍继续播 `idle / walk / run`，于是「待机 + 招式」同时出现在模型上。
- 新增 `ysm.suppress_locomotion`（默认 **true**）：我们的 clip 活跃期间，把 `idle / walk /
  run / sprint / sneak / sneaking / attacked` 一起静音，模型由我们的片段独占。
- 静音带 **2.6 秒上限**（`clipActiveWithin`）：当前模型里没有我们注册的片段时，最多定住 2.6 秒
  就会恢复待机，不会重演 1.6.4 那次「模型一直不动」。

## 1.6.6 — 手臂不再被 YSM 的持械 arm 动画盖掉

### 修复
- YSM 把手臂放在单独的 `arm.animation.json` 里，动画名带参数分片：`hold_mainhand:sword`、
  `swing:sword`、`hold_offhand:sword` …… 1.6.5 的静音名单是**精确同名**匹配（`hold_mainhand`），
  永远打不中这些真实名字，于是我们的招式 clip 播了，手臂仍然被 arm 动画覆盖。
- `YsmAnimationBridge.matchesWanted()` 现在按前缀匹配：`hold_mainhand` 也会命中
  `hold_mainhand:sword` / `hold_mainhand$minecraft:mace`。
- 枪包侧：漆黑噤默的 `ysm_animation_prefix` 改回模型实际使用的拼写 `black_slience`
  （罗兰-免费版本模型的 30 条 `black_slience_*` 手臂片段都带这个拼写；配置文件名仍是正确的
  `black_silence_combat.json`，不影响枪 id 注册）。

## 1.6.5 — 只静音 YSM 的持械动作，不再压待机/移动

### 修复
- 1.6.4 的 `suppress_states` 用了 `suppress_animations` 默认名单（idle / walk / run / sneak / attacked …），
  于是「我们播招式的那一帧」把 YSM 的待机与移动也一起静音了；一旦当前模型的动画文件里没有我们注册的
  `<前缀>_<动画名>` 片段（例如漆黑噤默在大部分模型里都没有），模型就**没有任何状态可播**，
  表现为「YSM 完全不播动作」。
- 现在 `suppress_states` 只静音 `fire / swing / use / hold_mainhand / hold_offhand / aim / reload`
  这七个持械动作状态，待机/移动/受击一律保留；`suppress_all`（需配合 `suppress.enabled`）行为不变。

## 1.6.4 — 自定义第三人称招式动画重新压过 YSM 自带动作

### 修复
- 1.6.3 不再屏蔽 EAE 的「当剑交给 YSM」映射之后，YSM 会把持械当成**剑**并播放它自己的
  swing/hold 状态，而状态列表是「首个命中即胜出」——它的战斗状态压过了我们注册的
  `<前缀>_<武器动画>` 状态，于是「攻击时不播自定义第三人称动画」。
- 新增 `ysm.suppress_states`（默认 **true**）：我们播招式期间，按 `suppress_animations`
  名单静音 YSM 自己的战斗状态，让我们注册的状态稳拿这一帧；它与 `suppress.enabled`
  总开关解耦，**不改变** YSM 对角色的持械判定，因此不会退化成枪械持枪动作。
- `suppress_all`（连招式以外全部静音）仍然要求 `suppress.enabled = true`，保持 1.6.2 的保守默认。

## 1.6.3 — 攻击时不再切回枪械持枪动作

### 修复
- **攻击时突然播放枪械手持动画**：`MixinEaeYsmAnimation` 在我们播招式期间把
  `GunEnchantHelper.isYsmAnimationActive()` 强制改成 false。这个返回值决定 exception_api_extension
  是否「把这把枪当剑交给 YSM」——改成 false 之后 YSM 把它当**枪**，于是攻击瞬间切回枪械持枪动作。
  该行为从 1.3.0（首次引入自定义第三人称动作）就存在，只是早期 YSM 桥还没开始推送状态、
  `activeClipCount()` 恒为 0，所以一直没被触发；后面 YSM 状态推送上线后它才开始生效。
- 现在这层压制由 `ysm.silence_sword_mapping` 控制，**默认 false**（不再干预 EAE 的剑映射），
  只有确实想让作者动画独占整身时才需要打开，代价就是上面那个枪械持枪动作。

## 1.6.2 — 第三人称动画回退（压制默认关闭）

### 修复
- **很多人反馈「第三人称动画失效」**：1.6.0 把「我们播招式期间停掉别人的动画」默认打开了三处 ——
  Player Animator 的层合成（`AnimationStackMixin` 只放行我们那一层）、YSM 所有动画状态
  （`ysm.suppress_all = true`）、TaCZ 自己的第三人称开火/换弹/近战动作（`isClipActive` 条件）。
  只要有一次招式动画没正常收尾（换维度、死亡、被踢回、渲染线程异常），这些层就会被一直压着，
  表现就是「拿枪没有第三人称动作」。
- `AnimationGate` 增加 `MAX_HOLD_MS = 10_000` 兜底：登记满 10 秒一律失效，下一帧恢复正常合成。
- `MixinEaeYsmAnimation` 不再用全局 `activeClipCount()`：原来只要场上任何人身上有我们的一小段
  动画，就会把 YSM 的「持械当剑」映射一起掐掉；现在只看本地玩家是否真的在播。

### 变更
- 新增配置段 `suppress`：`enabled` / `player_animator_stack` / `tacz_third_person`，**全部默认
  false**；`ysm.suppress_all` 默认改成 false。默认状态 = 1.5.1 的行为：只有近战枪才让 TaCZ 的
  第三人称姿势让路（那是设计需要，与开关无关）。
- 启动时打一行 `animation suppression: enabled=... player_animator_stack=... tacz_third_person=... ysm_suppress_all=...`，
  配置文件里写了什么一眼就能对上。
- 想吃回 1.6.0 的效果：`suppress.enabled = true` + `suppress.player_animator_stack = true`
  (+ `tacz_third_person = true` / `ysm.suppress_all = true`)。

## 1.6.1 — 冲刺真的能动 + 连段缓冲

### 修复
- **玩家位移无效**：`CombatAnimsApi.push()` 只 `setDeltaMovement()`，原版从不为玩家自己下发 `ClientboundSetEntityMotionPacket`，客户端不认 → 视觉上「原地推了 14 tick」。现在对 `ServerPlayer` 补发速度包。
- 段级字段（`dashDone`/`shotDone`/`multiDone`）改为在 `runSegment` 开头复位：旧逻辑只在 `finishSeg` 里复位，而 `finishSeg` 被段代次守卫挡住，提前接段后第 2/3 段会跳过位移。

### 变更
- 近战连段的输入改成「窗口内按下即排队，出招瞬间执行」；`chain_min_ms`（默认 60）控制最早执行点。
- furiso 瞄准丢失给 500 ms 宽限（`furiso_cancel_ms`），不再一帧清零；14/15/16 段改为自动播放。
- 第 10 段不再播放就绪提示音与 quote1（避免连段里混入非攻击音效）。

## 1.6.0 — 四色伤害修复 + 动画互斥

### 修复 · 四色伤害失效

- **根因**：资源重载监听器在客户端与服务端都会执行，而服务端的 ResourceManager 看不到枪包。
  单人游戏进/退世界、保存、重载数据包触发的**服务端**重载会先 clear() 再扫到 0 个文件 →
  四色表从此为空，直到下一次客户端重载（F3+T 或重新登录）。
- 现在扫不到枪包资源时**保留上一份好数据**（不再清空），并且客户端每 200 tick 自愈重扫一次
  （日志 `registries are empty ... rescanning`）。
- 枪包侧修正拼写 limbus:black_slience → limbus:black_silence（漆黑噤默原本落不进四色表）。

### 新增 · 动画互斥

- 新增配置 ysm.suppress_all（默认 true）与 ysm.keep_animations（默认 main/parallel/pre_parallel）：
  我们播放附属动画期间，压制 YSM 其余全部状态，只保留模型核心层（旧的名字名单模式仍可用：
  suppress_all = false）。
- 新增 AnimationStack 混入：我们那一层在播时，Player Animator 的合成本帧**只使用我们的层**，
  TaCZ 的持枪动画与其它模组叠加的动画层同时让路；我们的层一停立刻恢复，不改动别人的数据。
- TaCZ 的第三人称开火 / 近战 / 换弹动画在 ca 动画播放期间一并跳过（换弹时不再补播包内动画，
  以免打断连段）。

---
## 1.3.0 — 圣宣 E.G.O 装备（整合第三方内容）

把 shengxuan(2).jar（作者 wula）的**模组部分**移植进本模组，命名空间 com.taczcombatanims.ink：

- **墨蝶特效**：子弹轨迹与命中点生成墨蝶 / 墨片爆发。服务端只负责发事件包（tacz_combat_anims:ink_effects，PLAY_TO_CLIENT），绘制全在客户端。
- **双持交替**：一发白墨、一发黑墨轮流；瞄准时固定用右手白枪。
- **第一人称枪口**：枪口闪光 + 冲击环，并把 TaCZ 的原版弹道起点锚到枪口位置。
- **第三人称双枪**：手臂姿态 + 两把独立手枪网格（读枪包内的 models/third_black.json / third_white.json），注册第三人称动画名 limbus_ink_dual。
- **血液换弹**：每次换弹扣 2 点生命（1 颗心）；生命 ≤ 2 时无法换弹；换弹中途血掉到阈值以下会把弹药回滚并取消。
- 新增语言键 tacz_combat_anims.ink.need_heart / tacz_combat_anims.ink.not_enough_health（中 / 英 / 日 / 韩）。
- 枪械 id 固定为 limbus:dual（圣宣）——枪包侧改名时只需改 InkMod.GUN 一处。

---

## 1.2.0 — 首次公开发布

相对 1.1.0（上一个对外可见的版本号）的变化，按功能分组。

### 新增 · 渲染

- **第一人称的腿**：新增 `leftleg_pos` / `rightleg_pos` 定位组支持（`LegRender` + `PlayerLegRenderer`）。
  与 TaCZ 画手的实现完全同构（节点变换 → 转 180°(`Axis.ZP`) → `delegateRender` → 用玩家皮肤画原版
  `PlayerModel` 的腿，基础层 `entitySolid` + 裤腿外层 `entityTranslucent`）。
  画的是**玩家自己的皮肤**，所以装了 YSM 也照样有腿。
- 枪模型的 `bone` / `bone2` 双刀身、`wang` 分层外观这类"隐藏开关"骨骼不受影响（只接管运动通道）。

### 新增 · API（`ca` 表，共 45 个）

- `ca.knockback(api, target, power[, up])` —— 把**目标**沿"目标→你"反方向推开（此前只能推自己）
- `ca.face_horizontal(api, target)` —— 只转水平朝向，**保留玩家自己的仰俯角**（`ca.face` 会连俯仰一起改）
- `ca.is_alive(api, target)` —— 目标存活判定（尸体原地不动，`ca.distance_to` 照样有值，必须先验这个）
- `ca.holding_gun(api, target)` —— 目标主手那把 TaCZ 枪的 id（做"命中特定武器持有者"的彩蛋）
- `ca.clear_iframes(api, target)` —— 清掉目标的受击无敌帧（连段必需，原版 0.5 秒无敌帧会吃掉后续命中）
- `ca.ignore_dodge(api[, ticks])` —— 一段时间内自己的攻击无法被闪避（可选机制，示例枪包未使用）

### 新增 · 目标选择

- 目标优先级改为 **准星指向（窄锥）→ 上一次攻击过的目标 → 视野兜底（宽锥）**
- 死掉的目标会立刻失效，不会再朝尸体转向/瞬移

### 修复

- **mixin 类里不能有 `public/protected static` 字段** —— `BedrockGunModelLegMixin` 的常量改成
  `private static final`。此前会让 `BedrockGunModel` 注入失败，连带 TaCZ 报「注入冲突」崩在加载阶段
- 状态机请求的动画名曾被拼成 `meleemelee1_1`（`skillAnim()` 已带前缀，又传了带前缀的 id）→ 动画不播
- YSM 桥接：接管判定改用 `currentName()` 而不是 `isPlaying()`（后者在动画正常播完时为 false，导致无限重播）
- 状态注册成功后不再提前 return，保证 roulette 兜底一定会播（避免"装了 YSM 但看不到动画"）

### 变更

- 第三人称动画请求现在会把**实际动画名**打进日志（`YSM state registered: '<名字>'`），排错时先搜这行
- `mod_description` 更新为公开版文案

---

## 1.1.x 开发流水（内部，不对外）

| 版本 | 内容 |
|---|---|
| 1.1.28 | `ca.holding_gun`（彩蛋用）|
| 1.1.27 | `ca.ignore_dodge` + 闪避可被打碎 |
| 1.1.26 | `ca.clear_iframes` |
| 1.1.25 | `ca.is_alive`（死目标不再被锁定）|
| 1.1.24 | `ca.face_horizontal`（只转水平）|
| 1.1.23 | 修 mixin 静态字段可见性（崩溃修复）|
| 1.1.22 | `ca.knockback` |
| 1.1.21 | 腿部定位组渲染（`LegRender` / `PlayerLegRenderer`）|
| 1.1.16 ~ 1.1.20 | YSM 桥接的播放策略迭代（注册状态 → 自校准 → 声明式回退）|
| 1.1.0 ~ 1.1.15 | 三人称动画后端、弹药/子弹模型替换、闪避/限伤/血量 API、连携 API、Lua `ca` 注入 |

---

## 1.0.0

首个内部骨架：`combat/<枪>_combat.json` 注册表 + Player Animator 后端 + `/tacz_combat_anims` 指令。
