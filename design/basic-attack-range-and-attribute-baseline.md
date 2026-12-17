# 基础招式射程收回 + 四维面板显示「已投入点数」

日期：2026-12-17

## 1. 「刚觉醒就有这么多属性点加好了？」—— 不是加好了，是显示口径误导

### 实际规则（设计如此）

- `ProfileState.BASE = 20`：体魄 / 反应 / 负荷 / 威力四维各有一个**固定的 20 点基线**。
- `StageStats.effectivePoints(value) = value - 20`：所有百分比加成都从 20 起算；
  四维全是 20 时加成正好是 0（生命 60、能量 300、伤害 ×1.00、冷却 ×1.00）。
- 觉醒时只发 **3 点自由点**（`AwakeningService.awaken` → `grantPoints(3)`），
  之后每提升一档个人评定 +5 点（`onSkillUsed` → `grantPoints(gained * 5)`）。
- 评定上限：E 40 / D 50 / C 60 / B 75 / A 90 / S 100（`StageStats.STAT_CAP`）。
  也就是 E 级时四维最多能到 40，其中 20 是基线、20 是可投入。

### 之前为什么像「已经点了很多」

`StatusPage.statBar` 直接把原始值画成 `20 / 40`，并把 20/40 画成半管进度条：
四个 20 点看着像四维各被投了 20 点（共 80 点），实际上那些是零加成基线。
提示文案还写着「自由点 3」，更容易看成「加好了 20 还另外剩 3」。

### 本次修复（`StatusPage`）

- 数字改为 **已投入 / 可投入**：`value - 20` / `cap - 20`。刚觉醒时四行都是 `0 / 20`，条为空。
- 左侧顶部固定说明：`基础 20 · 以下为已投点数`。
- 自由点单列一行：`自由点 3 · 点击 + 加点`（没有时 `自由点 0`）。
- 页脚提示改成：`四维以基础 20 起算、条上显示已投入点数；点击 + 消耗自由点（剩余 N）。`
- 顺带把未觉醒状态的「尚未觉醒 · 点击选择异能」按钮统一成 `Chrome.button`。

未改动内部数值与公式（`ProfileState` / `StageStats` 不变），旧存档兼容。

## 2. 基础招式攻击距离太远

### 原因

`basic_strike` / `heavy_strike` / `combo` 的 `range` 都是 **8.0**，而其余近战招式的射程在
3.2–6.0 之间（`brute_jab` 3.5、`shadow_blades` 3.5、`harden_skin` 3.2 …），基础招是明显的离群值。

另外 `SkillHitbox` 的 `FORWARD_BOX` 命中盒从眼睛前方 0 一直延伸到 `1 + range`（见 `hz = 0.5 + range / 2`），
所以 `range = 8` 时实际能打到约 **9 格** 外的目标，比原版近战（3 格）远得多，也远超其他近战技能。

### 修复

| 技能 | 旧 range | 新 range | 命中盒最远（眼睛起算） |
|---|---|---|---|
| `basic_strike` 轻击 | 8.0 | **3.0** | ≈ 4.0 格 |
| `combo` 连击 | 8.0 | **3.3** | ≈ 4.3 格 |
| `heavy_strike` 重击 | 8.0 | **3.6** | ≈ 4.6 格 |

- `basic_flip`（后空翻）不动：它没有伤害，`range 0.5` 只是占位，位移由 `motion.distance = 5.0` 控制。
- 射程仍会随个人评定成长（`StageStats.RANGE_BONUS = {0,1,2,3,4,5}`），这是既有设计，未改。
- 技能轮盘的「射程」直接读 `SkillType.range()`，自动变为 `射程 3` 等新值，不需要改 UI。
- 连段间的 `next` 链、动画候选、音效/特效广播都按 `range` 计算，会自动跟着缩短。

### 连带调整

1. **`SelfTestCommands.SELFTEST_DISTANCE`：8.0 → 3.0**。
   `/dsh selftest` 默认把施法者与靶子摆在 `SELFTEST_DISTANCE` 处；沿用 8.0 会让基础招式（已收短）打空。
   注释同步为 3 格站位。
2. **`EnemySkillGoal` 的施法下限：3.0 → 1.5**。
   敌人 `wild_thug_e` 只带 `basic_strike`；原先「3 格内不能施法」+ 新射程 3.0（`canReach` 上限 ≈3.55 格）
   会把混混卡在只剩 0.55 格的可施法带里，走近就再也不会出招。
   改成 1.5 格下限后，近战敌人可以在 1.5–3.55 格内正常起手；有 `preferred_distance` 的远程敌人行为不变。
   `dsh selftest ai` 重新跑过，错误数 0。

## 3. 实机验证

- 新开测试世界觉醒「电流」后打开档案 → 状态页：四维显示 `0 / 20`、条为空，顶部 `基础 20 · 以下为已投点数`，
  `自由点 3 · 点击 + 加点`（截图：`.screenshots/ui-refresh-2026-12-17/13-status-invested-points.png`）。
- 技能轮盘（按住 G）：轻击详情显示 `消耗 20 · 射程 3 · 伤害 8`
  （截图：`.screenshots/ui-refresh-2026-12-17/14-wheel-range-3.png`）。
- `/dsh selftest`（默认 3.0 格）：`单段 距离=3.0 目标血量 20.0 -> 12.0 伤害=8.0` ✓
- `/dsh selftest 8`：`单段 距离=8.0 目标血量 20.0 -> 20.0 伤害=0.0` ✓（旧射程 8 格确实已经打不到）
- `/dsh selftest heavy`（4 格靶）、`/dsh selftest combo`（4 格靶）、`/dsh selftest charge`（4 格靶）全部通过 ✓
- `/dsh selftest ai`：`错误数=0` ✓
- 测试世界 `ui-fix` 已删除，客户端已关闭；`gradlew build` 通过。

## 4. 变更文件

- `src/client/java/com/dushiyineng/client/menu/page/StatusPage.java`
- `src/main/resources/data/dushiyineng/skill/basic_strike.json`
- `src/main/resources/data/dushiyineng/skill/heavy_strike.json`
- `src/main/resources/data/dushiyineng/skill/combo.json`
- `src/main/java/com/dushiyineng/command/SelfTestCommands.java`
- `src/main/java/com/dushiyineng/npc/enemy/EnemySkillGoal.java`
