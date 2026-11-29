# PlayerAnimator 待机动画：给你的骨架与模板

这份目录是给**手写 idle 动画**用的：一个可直接编辑的骨架模板 + 骨骼/单位说明。
我们的 mod 已经把「招式动画」接到 PlayerAnimator 层上了，待机只要再补一条循环动画即可。

## 1. 文件放哪

```
<枪包>/assets/<命名空间>/player_animator/<名字>.player_animation.json
```

例：`assets/limbus/player_animator/black_silence_idle.player_animation.json`

## 2. 模板长什么样

`idle_ready.player_animation.json`（同目录）就是模板，结构：

```json
{
  "format_version": "1.8.0",
  "animations": {
    "idle_ready": {
      "animation_length": 2.0,
      "bones": {
        "body":      { "rotation": { "0.0": [0,0,0], "1.0": [1.5,0,0], "2.0": [0,0,0] } },
        "head":      { "rotation": { ... } },
        "rightArm":  { "rotation": { ... }, "position": { ... } },
        "leftArm":   { "rotation": { ... } },
        "rightLeg":  { "rotation": { ... } },
        "leftLeg":   { "rotation": { ... } },
        "rightItem": { "rotation": { ... } },
        "leftItem":  { "rotation": { ... } }
      }
    }
  }
}
```

## 3. 可用的骨骼（PlayerAnimator 标准人形）

| 骨骼 | 作用 |
|---|---|
| `body` | 躯干（整体前倾/扭转）|
| `head` | 头 |
| `rightArm` / `leftArm` | 上臂（**没有前臂骨**，前臂动作要并到上臂里）|
| `rightLeg` / `leftLeg` | 大腿 |
| `rightItem` / `leftItem` | 手上物品（枪的位置/朝向）|

> 注意：这 8 根是 PlayerAnimator 的固定骨架，不是 YSM 模型里的 `LeftArm` / `RightForeArm`。
> YSM 的手臂片段如果要转成 PA，前臂旋转只能并到上臂。

## 4. 单位与插值

- `rotation`：**角度制**，顺序 `[x, y, z]`；`x` 正 = 前倾/前摆，`y` = 左右转，`z` = 侧倾。
- `position`：**方块单位**（1 = 1 格），一般只用 y 做呼吸起伏，幅度 0.02 ~ 0.2。
- 时间键是**秒**（字符串，如 `"0.0"`、`"0.5"`），`animation_length` 是总长；播完自动从头循环。
- 每个骨骼的每个通道都可以只写部分关键帧，缺的按线性/常量补。

## 5. 怎么让 mod 用到它

1. 文件放进 `assets/<ns>/player_animator/`；
2. 在 `assets/<ns>/combat/<枪id>_combat.json` 里挂上文件并做映射：

```jsonc
{
  "weapon_knife": "true",
  "enabled": true,
  "player_animation_file": "limbus:player_animator/black_silence_idle",
  "animations": {
    "static_idle": "idle_ready",
    "idle_durandal": "idle_ready",
    "idle_zelkova": "idle_ready"
  }
}
```

- 左边是**状态机请求的动画名**，右边是 PA 文件里的动画名；
- 状态机空闲时会推 `bsi|idle_<武器>` / `static_idle`，这些名字进了 `animations` 映射，
  PlayerAnimator 层就会一直有动画 → 那一层始终 active；
- 我们的层一 active，配合 `suppress.enabled = true` + `suppress.player_animator_stack = true`，
  TaCZ 自己的「持枪待机」层就会被跳过，待机也就变成你写的这套了。

## 6. 怎么快速试

1. 改完文件重启游戏（资源重载不够，PA 文件是启动时加载的）；
2. 手持对应枪站住不动，看第三人称是否变姿势；
3. 如果没变：`/tacz_combat_anims status` 看配置有没有加载，日志里搜 `loaded ... combat.json` 确认 `anim file=` 指向你新写的文件。

## 7. 常用参数速查

| 想要的效果 | 怎么改 |
|---|---|
| 手臂抬高/放下 | `rightArm.rotation[0]`（x），负值抬手 |
| 手臂外展/内收 | `rightArm.rotation[2]`（z），正负控制内外 |
| 呼吸起伏 | `body.position.y` + `body.rotation[0]` 小幅度正弦的关键帧 |
| 枪口朝向 | `rightItem.rotation` |
| 待机总时长 | `animation_length`（推荐 1.6 ~ 2.4 秒，太短会显得抽搐）|
