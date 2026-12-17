# 技能动作 v2 + W3.1 技能补全 + 加点技能修复

日期：2026-12-17
参考：[AcademyCraft-Reborn（1.21.1port）](https://github.com/Tctiancan/AcademyCraft-Reborn)

## 1. 问题与参考结论

此前 `ChargeController` 对所有 `damage > 0` 的技能开放按住蓄力，但客户端只有一个
`charge_stance`（双手握拳、扭身蓄拳的体术姿态），所以电气 / 气流 / 重力 / 空间等
非体术技能蓄力时也在“摆蓄拳”。同时 W3.1 的 12 个远程新技能：

- 复用了同族的 7 个旧动作（`arc_ray→electric_lance`、`brute_sweep→brute_slam` 等）；
- 缺少中英文技能名（语言键直接返回 `skill.dushiyineng.xxx`）；
- 缺少图标（`SkillIcons` 回退成默认菱形）。

在能力树里，这 12 个主动节点因此显示为“默认菱形 + 原始 key”，点开档案没有对应的
技能信息；看起来就像“光点点亮了却没拿到对应的异能”。

参考项目的做法（`docs/ABILITY_SKILL_USAGE_GUIDE.md`、`internal/common/ability/aeromanip/charge/*`、
`api/client/render/vfx/RailgunChargeVfxClient.java`、`internal/client/model/KeyframeAnimationApplier.java`、
`mixin/client/MixinHumanoidModel.java`、`docs/vfx/electromaster_arcs/charge_*.png|mp4`）：

- 电磁炮、矢量加速、等离子聚能、散射炸弹、波形粒子炮等蓄力/引导技能各有自己的动作与时间轴，
  不是“所有技能共用同一个蓄拳”；
- 蓄力状态按本源/技能分别维护（`AeromanipChargeContext / Progress / Tier / Sync`），
  客户端按动作时间轴播人形姿态；
- 技能动作按 `windup → impact → recovery` 的节奏走完，关键帧都有明确的预备 / 释放 / 收势。

## 2. 已实现

### 2.1 按本源区分的蓄力姿态（体术才用蓄拳）

新增 `combat/SkillAnimationCatalog`：按技能 id 前缀归到本源，蓄力时由服务端随
`ChargeStatePayload` 下发姿态 id（新增 `chargeAnimation` 字段，`writeUtf/readUtf`）。

| 技能归属 | 蓄力姿态 | 姿态要点 |
|---|---|---|
| 基础体术 / 蛮力 | `charge_stance`（保留原蓄拳） | 握拳扭身，唯一的体术蓄拳 |
| 电气 | `charge_electricity` | 单臂高举聚电、另一手引导 |
| 气流 | `charge_gale` | 双臂张如揽风、重心后坐 |
| 重力 | `charge_gravity` | 双掌托举过头、身体后仰 |
| 硬化 | `charge_hardening` | 交臂沉腰、屈膝扎稳 |
| 共振 | `charge_resonance` | 一手按耳侧“调频”、一手托胸前 |
| 空间 | `charge_spatial` | 侧身单手切线、另一手侧后定形 |
| 极速 | `charge_speedster` | 压低重心的一臂前探、一臂后摆起跑 |
| 暗影 | `charge_umbra` | 蜷身拢影、双臂收在身前 |

- 8 个新姿态都是 1.2s 循环动作，有 0.6s 中帧的细微呼吸，避免“定格贴图”。
- `ClientSkillAnim.setCharging(player, charging, chargeAnimation)` 才触发；
  找不到时日志警告并回退 `charge_stance`，不会出现“没有动作 / 卡住姿态”。
- 蓄力释放仍走 `ChargeController.release → SkillCaster.castCharged`：
  先停循环姿态，再播该技能自己的释放动作（`SkillStartPayload`）。

### 2.2 补全 W3.1 的 12 个远程技能

| 技能 | 中文名 | 专属释放动作 | 动作时长 | 形状 |
|---|---|---|---:|---|
| `arc_ray` | 电弧射线 | 双手前推直射电弧 | 0.70s | line |
| `brute_sweep` | 蛮力横扫 | 扭腰大摆臂横扫 | 0.80s | horizontal_plane |
| `gale_sweep` | 烈风横扫 | 双臂风车横扫 | 0.55s | horizontal_plane |
| `gravity_drop` | 重力坠击 | 双掌举顶后下压 | 0.95s | vertical_plane |
| `gravity_lance` | 重力矛 | 右掌推出重力枪、左手收腰 | 0.90s | forward_box |
| `shadow_lash` | 影鞭 | 手臂从后上方甩出影鞭 | 0.65s | line |
| `sonic_ray` | 声波射线 | 双掌合拢发音波射线 | 0.55s | line |
| `sonic_sweep` | 音爆横扫 | 双臂由内向外撑开音爆 | 0.65s | horizontal_plane |
| `space_lance` | 空间矛 | 左手扶腕、右掌直刺 | 0.75s | forward_box |
| `spatial_line` | 空间线 | 双手交叉划出贯穿线 | 0.85s | line |
| `umbra_bolt` | 暗影弹 | 低身右手从胸前推暗影弹 | 0.60s | forward_box |
| `wind_pierce` | 风贯穿 | 拧腰送肩、右掌直刺 | 0.55s | line |

- 12 个技能 JSON 的 `animations` 已指向各自同名动作；64 个主动技能的释放动作与
  64 个技能一一对应（不再有技能共用动作；基础轻/重击的 3 个空手变体除外）。
- 补齐中英文名（`zh_cn.json` / `en_us.json`）和 12 张 16×16 图标（与旧图标同样是
  深色玻璃底 + 本源色发光符号；`tools/skill_icons_v2.py` 生成，验收图在
  `build/skill-icons-v2-sheet.png`）。
- 主动节点档案新增一行速览（`DevelopmentTree.activeDesc`）：
  伤害 / 射程 / 消耗 / 冷却 / 动作时长。例：`Arc Ray — 伤害 16 · 射程 14 · 消耗 42 ·
  冷却 22t · 动作 0.7s`。这样点亮前就能确认“这个光点给的是哪个异能”。
- `ClientDevelopment.Node.displayName()` 在数据包新增技能但尚缺 lang 时回退成
  技能 id path，不再直接把 `skill.namespace.path` 原始键显示给玩家。

### 2.3 释放动作时长对齐

此前 64 个技能里只有 21 个动作长度正好等于技能 `total / 20`；短的比值低到 0.52
（例如 `electric_lance` 动作 0.42s，但技能总时长 0.80s），动作会在收招前播完。
武器动作（`blade_* / blunt_* / pole_*`）本来就与 `basic_strike / heavy_strike / combo`
的 total 严格相等，说明基准一直是 total。

`tools/skill_anims_v2.py` 对 64 个技能引用的全部释放动作按 `total / 20` 重定时
（关键帧时间等比缩放，保留 easing / 旋转 / 位置数据），现在所有引用动作长度都等于
技能总时长（0.4s–1.1s）；蓄力、格挡、武器动作不动。Java 自测也会逐个读 JSON 校验
`animation_length == type.total()/20`。

### 2.4 “光点点亮却没拿到对应异能”的修复

正常路径其实会同时写 `DevelopmentState.learned` 与 `LoadoutState.known`（本次也
在实机走通了：点亮 6 个电气主动节点，DP 117→109，已用 0→8，技能页出现全部 6 个
新技能）。但旧存档 / 中途异常可能留下“节点已亮、技能没进 known”的残局。

- 新增 `DevelopmentService.repairMissingSkills`：玩家上线时按已学主动节点把缺失技能
  补回 `LoadoutState.known`，随后立即 `LoadoutService.sync`；不动 DP、不重复扣费、
  不移除任何已有技能。正常状态的玩家每次上线只是一次 30 节点左右的只读检查。
- 修复了 12 个新技能缺翻译/缺图标导致的节点“无对应异能”观感（见 2.2）。
- 主动节点档案的速览信息（见 2.2）让玩家在花费 DP 前能看到对应技能。

## 3. 验证

- `gradlew build`：`BUILD SUCCESSFUL`。
- 新增 `/dsh selftest skill`（并入 `dsh selftest all` 的同步项），断言：
  - 9 个可选本源、60 个主动节点、64 个技能；
  - 每个本源的树覆盖 `allSkillsThrough(S)`，所有主动节点按前置可达；
  - 每个技能有释放动作、文件存在、动作长度 == total/20、资源文件存在、动作与技能一一对应；
  - 64 个技能都有中英文名与图标；
  - 47 个 `damage > 0` 技能全部有蓄力姿态；非体术不得回退到 `charge_stance`；共 9 种蓄力姿态且都是循环动作。
- 实机（`skill-test` 世界，电气觉醒）：
  - `/dsh selftest skill` → `[skilltest] 本源=9 主动节点=60 技能=64 蓄力覆盖=47 蓄力姿态=9 种 错误=0`；
  - `/dsh dev grant 100` + 连续 `/dsh grade up` → DP 117；依次学习
    `electric_lance / electric_chain / electric_cage / electric_field / electric_storm / arc_ray`
    → `开发：DP=109 已用=8 已点节点=7`；技能页可见全部 6 个新学技能，能力树 S 档出现
    `Arc Ray` 的新图标、名字与速览档案；
  - 选中 `electric_chain` 后 `/dsh charge`：日志 `[charge] … 开始蓄力 dushiyineng:electric_chain · 姿态 charge_electricity`，
    第三人称可见单臂高举聚电姿态与蓄力条；松开后 `40 tick → MAJOR`，正常接手
    `electric_chain` 的释放动作；无 `找不到蓄力动作` 警告。
  - `/dsh cast dushiyineng:arc_ray`：无动作缺失警告，播的是 `arc_ray` 专属动作。
- 证据截图：`.screenshots/skill-anim-v2/`（`charge-electricity.png`、`release-electric-chain.png`、
  `release-arc-ray.png`、`ability-tree-arc-ray.png`），`.screenshots/` 已在 `.gitignore`。

## 4. 工具 / 文件

- `tools/skill_anims_v2.py`：生成 8 个蓄力姿态 + 12 个专属释放动作、改 12 个技能 JSON、
  重定时全部释放动作。可重复执行。
- `tools/skill_icons_v2.py`：生成 12 张技能图标与验收拼图。
- 新增：`combat/SkillAnimationCatalog.java`、8 个 `charge_*.json`、12 个同名释放动作 JSON、
  12 张技能图标；修改 `ChargeController`、`DshNetworking`、`DushiyinengClient`、
  `ClientSkillAnim`、`DevelopmentService`、`DevelopmentTree`、`ClientDevelopment`、
  `SelfTestCommands`、`SelfTestAll`、两份 lang、12 个 skill JSON、32 个旧动作 JSON 时长。
- 未改：技能数值 / 命中形状 / 平衡表（本批只补表现与补全，不动 64 技能的伤害、射程、消耗、冷却）。
