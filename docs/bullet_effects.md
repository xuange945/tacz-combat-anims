# 特效子弹（独立于角色之外的第三人称特效）

## 是什么

把 **TaCZ 的子弹实体当作特效载体**：子弹的 ammo id 命中特效表时，本模组的渲染器不再画子弹模型，
改画一张贴图（可多帧动画）——位置、朝向由表里配置，**不依赖角色模型 / YSM / PlayerAnimator**。

- 没装本模组：子弹就是普通 TaCZ 子弹（按枪包 `display/ammo/` 的模型渲染），不会崩也不会报错。
- 装了本模组但表里没有该 ammo：同样走 TaCZ 原版渲染。
- 命中表里的 ammo：走特效渲染（`EntityBulletRendererMixin` 取消原渲染，改画 quad）。

## 文件位置

```
<枪包>/data/<命名空间>/combat/bullet_effects.json
```

放 `data/` 而不是 `assets/`：fixed 模式的子弹要在**服务端**被冻结（速度归零、关碰撞），
服务端只能读 `data/`。客户端两种都能读。

## 配置字段

| 字段 | 默认 | 说明 |
|---|---|---|
| `texture` | （必填） | 贴图 id，如 `limbus:textures/effect/blade_trail_blue.png`（含 `textures/` 前缀和 `.png`）|
| `frames` | 1 | 总帧数（多帧动画，按 `frames`×`columns` 排布）|
| `columns` | 1 | 每行几列帧 |
| `fps` | 10 | 帧率（20 = 每 tick 一帧）|
| `width` / `height` | 1.0 | quad 尺寸（格）；只给 `width`/`scale` 时高度同宽 |
| `life_ticks` | 14 | 特效时长（仅用于淡出计算；实体实际寿命由弹药数据的 `bullet.life` 决定）|
| `mode` | `follow` | `fixed` = 留在原地；`follow` = 跟着射手 |
| `angle` | `velocity` | 朝向：`velocity`（子弹飞行方向）/ `yaw`（子弹水平朝向+俯仰）/ `pitch`（只俯仰）/ `camera`（永远面向镜头）|
| `offset` | `[0,0,0]` | 偏移：follow 时是 **`[右, 上, 前]`**（相对射手朝向）；fixed 时是**世界坐标 `[x,y,z]`** |
| `roll` | 0.0 | 绕法线自转（度）|
| `fade` | 3 | 最后多少 tick 线性淡出（0 = 不淡出）|

## 触发方式（枪包 Lua）

现有 `ca` API 即可，不需要新接口：

```lua
-- 往玩家右侧射出一颗特效弹（yaw 偏移 90°，仰角 0°，只 1 颗）
ca.set_shot_dir(api, 90, 0, 1)
-- 换成特效弹的 ammo id
ca.set_bullet(api, "limbus:slash_blue")
-- 真正开枪（不消耗背包里的弹药）
api:shootOnce(false)
```

`ca.set_shot_dir(api, yawOffset, pitchOffset, shots)` 的两个角度是**相对玩家当前朝向**的偏移；
子弹的仰角 / 飞行方向同时决定了 `angle=velocity` 下特效的朝向。

## 配套弹药数据（示例：月亮计划里的 `limbus:slash_blue`）

1. `data/<ns>/index/ammo/slash_blue.json` —— 弹药索引（需要 `display` 指向一个 display 文件）
2. `assets/<ns>/display/ammo/slash_blue_display.json` —— 弹药显示（没装模组时它就是普通子弹；缩放设小可减少存在感）
3. 弹药数据（枪的 `data/guns/<gun>_data.json` 或换弹时不需要）：特效弹只要求 `bullet.life` 足够长、`damage: 0`、`pierce: 0`、`gravity: 0`；
   固定模式会被服务端强制 `noGravity` + 零速度 + 关碰撞。

## 实现要点

- `BulletEffectRegistry`：扫描 `combat/bullet_effects.json`（`build` 端与 `assets` 端都支持），
  扫到 0 条时保留上次成功的表（与四色表一致）。
- `EntityBulletRendererMixin`：注入 `EntityBulletRenderer.render` 头部，命中表里的 ammo 时
  取消原渲染，用 `RenderType.entityTranslucent` 画正反两面 quad；任何异常都退回原渲染。
- `BulletModelHandler`（服务端）：`ca.set_bullet` 换掉 ammo id 后，若特效为 `fixed`，
  把子弹速度归零、`setNoGravity(true)`、`noPhysics = true`。
- 重载：客户端重载监听 + 进世界补扫 + `/tacz_combat_anims reload` 都会重扫这张表；服务端另有
  `BulletEffectReloadRegistrar` 注册重载监听（读 `data/` 里的表）。
