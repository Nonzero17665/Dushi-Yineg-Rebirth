# 第一人称 HUD v2 —— 左上角「当前选中技能」全息面板

日期：2026-12-17
参考：[AcademyCraft-Reborn](https://github.com/Tctiancan/AcademyCraft-Reborn) 的 HUD / UI 视觉语言与
`AbilityInfoHud`、`ToggleStatusHud`、`AeromanipChargeHud`、`MixinHud`。

## 1. 最终形态（按实机反馈连续收敛）

用户验收意见依次为：

1. 「优化第一人称UI显示，参考学园都市项目，做成高科技全息现代化UI」
2. 「删除中间的技能栏，保留你新增的就行，只需要显示选中的技能就行了」
3. 「删除中间的，只需要保留左上角的就行了」
4. 「其他UI别乱改，当前改了屏幕中心还有四个角，帮我修回去，只需要左上角的技能选中框」
5. 「左上角的框内只需要显示选中的技能接下来」

最终实现：**第一人称 HUD 只有一个常驻元素 —— 左上角的「当前选中技能」全息框**。

- 不再绘制旧的中下方六格技能栏；
- 不再绘制中下方选中技能卡、右上角地点/时间/状态芯片；
- 不再绘制自绘准星（原版准星恢复）、屏幕四角括号、右侧刻度尺；
- 不再在 HUD 中显示个人评定 / 能力名；这些留在档案面板；
- **v4.3 增补**：面板底部重新加回一条能量条（实时显示当前能量 / 上限），见 §7；
- 其他任何 Screen（档案、能力树、觉醒、地图、技能轮盘、商店、对话等）**一律未改**；
  原版快捷栏、血条、饥饿、准星、聊天也保持原样。

## 2. 左上角面板

位置：`x=18*s, y=16*s`（s = `HudLayout.scale(guiHeight)`，参考高度 360）；尺寸 `208×62` 参考单位。

```
┌ ACTIVE SKILL                         ◆ READY ┐
│ ┌──┐  Heavy Strike                          │
│ │图标│  SLOT 02 / 06 · R CAST · G WHEEL       │
│ └──┘  ─────────────────────────────────────  │
└──────────────────────────────────────────────┘
```

- 左上小标 `ACTIVE SKILL`（tracked 字距）；
- 右上状态标签（同时驱动外发光、左上角标与右侧菱形点）：
  - `READY`（青） / `IDLE`（空槽，灰白）；
  - `CHARGE LV.0 / I / II / MAX`（琥珀 → 金 → 青），满蓄时标签为 `FULL`；
  - `GUARD`（青） —— 防御展开；
  - `CAST`（白）；
  - `TEMPORAL` / `HASTE`（紫）。
- 26 参考单位方形切角图标框 + 16×16 技能图标（`SkillIcons` 按实际分辨率绘制）；
- 技能名 `ClientLoadout.name(activeSlot)`；空槽显示 `NO SKILL`；
- 副行 `SLOT 02 / 06 · R CAST · G WHEEL`；蓄力时变为 `RELEASE R`；空槽显示 `EMPTY SLOT · G WHEEL`；
- 底部细轨：
  - 蓄力：琥珀→金→青的分段充能条（`ClientChargeState.ratio()`，I / II 档位刻度）；
  - 冷却：`ClientCooldowns.ratio` 的恢复进度（冷灰白）；
  - 空闲：1px 发丝线 + 两端小竖标 + 中心小菱形（淡青）；
- 冷却时图标仍叠暗色遮罩（沿用旧 HUD 的“只表达节奏、不写秒数”原则）。

## 3. 数据与状态

| HUD 元素 | 数据源 |
|---|---|
| 当前槽 / 技能 | `ClientLoadout.active()`、`ClientLoadout.slot(i)`、`ClientLoadout.name()` |
| 技能图标 | `SkillIcons.draw`（`assets/dushiyineng/textures/gui/skill/*.png`） |
| 就绪 / READY | 有技能且任一状态未占用 |
| 冷却 | `ClientCooldowns.ratio(skill)` |
| 蓄力 | `ClientChargeState.charging() / ratio() / minorRatio() / majorRatio()` |
| 防御 | `ClientProfile.guarding()` |
| 施放 | `ClientCastState.isCasting()` |
| 时缓 / 加速 | `ClientTimeState.active() / hasting() / flowPercent()` |

`ClientChargeState` 新增只读访问器：`maxTicks()`、`minorRatio()`、`majorRatio()`；仍按
`12 / 28` tick 门槛换算，HUD 只用来显示档位，不做任何服务端判定。

## 4. 视觉基元（`HoloUi`）

参考 AcademyCraft-Reborn 的 `visual-language.md`：

- **对比优先的层级**：透明深色平面（约 82% 深海军蓝）→ 1px 白 40% 线 → 白色正文 → 单一语义色；
- **方形 + 小切角**（`chamfer / plate`）取代圆角卡片；1px 线条与 L 形角括号有明确端点；
- **语义色克制**：青=在线/就绪/防御，琥珀=蓄力，金=高蓄力/高评定，玫红=能量告急保留 token，
  紫=时缓/加速；其余全部灰阶；
- **轻动效**：`pulse()` 后 3.2s 内全亮、480ms 平滑回落到 72% 待机亮度；蓄力时外轮廓呼吸；
  状态切换（READY→CHARGE→READY、GUARD 等）即时换色与换标签；
- **不依赖贴图**：所有形状运行时用 `GuiGraphics.fill` 逐行绘制，任意 GUI Scale 都保持锐利；
- 文本使用现有 `Txt.scaled`；所有超长技能名会按可用宽度裁剪并加省略号；默认界面字号在
  256×GUI 高度下约 11–16 屏幕像素。

## 5. 验证

- `gradlew build`：`BUILD SUCCESSFUL`（含资源打包）。
- 实机（`hud-test` 世界，856×512 窗口）：
  - 进入世界后左上角显示 `ACTIVE SKILL / READY / Heavy Strike / SLOT 02 · R CAST · G WHEEL`；
  - `/dsh charge` 与长按 R：面板转为琥珀色 `CHARGE LV.II`、副行 `RELEASE R`、底部充能条推进；
    松开后恢复 `READY`，并出现冷却恢复细轨；
  - 全屏仅左上角一块模组 HUD；原版准星、快捷栏、血条、饥饿与其它 Screen 均未改动；
  - 截图：`.screenshots/hud-v2/final-01-ready.png`、`.screenshots/hud-v2/final-02-charging.png`
    （`.screenshots/` 已 gitignore）。
- 测试世界 `hud-test` 已删除，客户端已关闭；用户世界未动。

## 6. 变更文件

- `src/client/java/com/dushiyineng/client/hud/HoloUi.java`（新增）：切角面、角括号、菱形、刻度、
  scaled 文本与裁剪工具；
- `src/client/java/com/dushiyineng/client/hud/HudRenderer.java`：完全重写为「只绘制左上角
  选中技能面板」；保留 `pulse()`、`alpha()`、`insideCrosshairSafeZone()` 兼容 API；
- `src/client/java/com/dushiyineng/client/state/ClientChargeState.java`：只读 `maxTicks / minorRatio / majorRatio`。
- 未改：`Chrome` / `Palette` / `Txt` / `DshScreen` / `AbilityTreeScreen` / `SkillWheelScreen` /
  其他任何 Screen、mixins、网络包、服务端逻辑。

## 7. v4.3 增补：面板内能量条（2026-12-18）

用户要求：「帮我在玩家第一人称左上角的 HUD 框内添加能量条，实时显示玩家当前的能量」。

- 数据源：`ClientProfile.energy()` / `ClientProfile.max()`（服务端 `DshNetworking.sendProfile`
  每 5 tick = 4 Hz 广播一次，施法扣能、每 tick 回能都会反映出来；`ClientProfile.energyRatio()`
  已存在）。不新增网络包、不改服务端。
- 位置：仍在唯一的左上角面板内。面板高度 **62 → 87** 参考单位（`x=18*s, y=16*s, w=208*s`），
  原技能内容坐标不动（底部细轨改为固定 `y + 54*s`，不再贴面板底），新块接在细轨下面。
- 能量块布局（新增 `HudRenderer.drawEnergySection`）：
  - 左侧小标 `ENERGY`（tracked 字距，`micro` 字号，`TEXT_DIM`）；
  - 右侧数值 `当前 / 上限`（`%.0f / %.0f`，例如 `432 / 1000`，右对齐，颜色随能量状态）；
  - 一条宽 `w-2*pad`、高 `6*s` 的连续填充条：1px 半透明白描边 + 深色轨 `0xB008111A`，
    填充为 `ENERGY` 青绿 `0xFF7DF7E4`，顶部压一条 1/3 高亮；未满时填充头一根白色刻线；
    25 / 50 / 75% 三道压暗刻度。
  - 语义色（沿用 HUD v2）：正常青绿 → ≤30% 琥珀 `AMBER` → ≤12% 玫红 `ROSE` 且 150ms 正弦呼吸；
    数值文字同色。
  - 面板淡出（待机 72% 透明度）照旧作用于整块面板；**能量下降超过 0.5（施法 / 蓄力 / 开关节流）
    时调用 `pulse()` 唤醒面板**（`lastEnergy` 追踪），纯回能不会一直钉在满亮。
- 未动：`SkillWheelScreen`、任何 Screen、mixins、网络协议、服务端逻辑、原版快捷栏/血条。