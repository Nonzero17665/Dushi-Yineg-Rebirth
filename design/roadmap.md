# 完成度补齐方案（2026-12-15）

> 这份文档回答「从现在到可以公开发布，具体要做什么、按什么顺序、怎么验收」。
> 不是许愿清单：每一条都写了落点文件、可量化的通过条件、以及不做的理由。
>
> 相关文档：
> - `design/combat-ai-audit.md` —— 生物 AI 三阶段审计与两轮落地记录
> - `design/intra-grade-power-gap.md` —— 档内差距（PR / 作用层级）设计稿
> - `design/reference-dragonminez-balance-and-visuals.md` —— 数值体系参考拆解

## 0. 基线：现在的项目到底是什么规模

实测（`git log` 至 `6bf463f`，`src` 统计）：

| 维度 | 数量 | 备注 |
|---|---|---|
| main Java | 178 文件 / 22 063 行 | |
| client Java | 83 文件 / 10 925 行 | |
| `src/test` | 0 文件 | 全部验收靠游戏内 `/dsh selftest` |
| `/dsh selftest` 子命令 | 20+ 个 | 另有 shop/quest/enemy/faction/npc 各自的 `selftest` |
| 技能 | 64（2026-12-16 远程第一批后） | 有伤 47，零伤 17 |
| 可选本源 | 9 | 另有 6 个 `sample_*` 模板（`selectable=false`） |
| 敌人 | 10（2026-12-16 扩容后） | 全部由事件/命令/秘境投放，无自然生成 |
| NPC | 31 | |
| 阵营 | 5 | |
| 委托 | 18（2026-12-16 扩容后） | 7 种目标类型 |
| 对话 | 11 | |
| 秘境 | 5（2026-12-16 扩容后） | |
| 配方 | 69 | |

技能射程分布（按 `SkillType.range` 统计全部 52 个技能，含零伤的位移/增益，
所以和「有伤 35」不是同一套分母；这是内容结构最关键的一张表）：

| 射程带 | 数量 | 占比 |
|---|---|---|
| 0–3 | 11 | 21% |
| 3–6 | 26 | 50% |
| 6–9 | 11 | 21% |
| 9–12 | 3 | 6% |
| 12–18 | 1 | 2% |
| > 18 | 0 | 0% |

- **有伤且射程 > 9 格的技能只有 `space_cut` 一个**：整套战斗实际上是近身战。
- 命中形状：`forward_box` 48、`vertical_plane` 3、`line` 1、**`horizontal_plane` 0**。
- 每个可选本源能给到的技能数：6 / 6 / 6 / 5 / 6 / 4 / 4 / 6 / 5。装填槽是 6 格，
  **gravity、resonance、spatial、umbra 四个本源填不满 6 格**。

三个已知数值告警（`/dsh selftest balance`）：

1. 12 伤 / 25 费，同阶击杀 E=6 下 → S=14 下（×2.33）
2. 26 伤 / 50 费，同阶击杀 E=3 下 → S=7 下（×2.33）
3. 50 费技能满条可放 E=6 次 → S=20 次（×3.33）

结论：**骨架完整度远高于内容密度**。缺口集中在四处——空壳界面、AI 的反应层、远程内容、
以及「等级只标距离、档内是平的」这条数值结构。

---

## 1. 排序原则

1. **先闭环，再扩容**。宁可 9 个本源每个都能填满 6 格并打出远程-近程两种节奏，
   也不要 20 个本源全是近战。
2. **先修空壳，再堆新系统**。玩家打开面板发现「队伍」「试炼」是假界面，伤害比缺内容更大。
3. **每阶段必须能一次命令回放**。没有 `/dsh selftest` 覆盖的功能不算完成；
   无法自动化的（视觉、多人）单独列出，不假装已验。
4. **数据优先于代码**。新技能、新敌人、新委托全部走 JSON；只有机制不够用时才加字段。
5. **不推倒重来**。已经在跑的伤害管线、能量池、Goal 结构都只增量改。

---

## 2. 工作流总览

| 编号 | 工作流 | 目标 | 阶段 | 依赖 |
|---|---|---|---|---|
| W1 | 空壳收口 | 去掉假界面，四个静态页变真数据 | S1 | — |
| W2 | 战斗 AI 收口 | 条件招、多目标威胁、受击反应、战后自疗 | S1–S2 | W3.1（自疗要技能数据） |
| W3 | 内容扩容 | 远程技能族、敌人 6→10、委托 18、秘境 5 | S2–S3 | — |
| W4 | 平衡与档内分层 | 三条告警清零；PR / 作用层级落地 | S3 | W3 |
| W5 | 世界与遭遇 | 荒野/工业区限定遭遇、旧城事件扩充 | S3 | W2 |
| W6 | 自动化验收 | `selftest all` + 一键脚本 + 手工清单 | 贯穿 | — |

---

## 3. 详细任务

### W1 空壳收口（S1）

#### W1.1 队伍系统（实装，不再是骨架）

**状态：已落地（2026-12-15），实施记录见 §8.3。**

现在：`src/client/java/com/dushiyineng/client/menu/page/PartyPage.java` 是纯静态绘制，
服务端**没有任何队伍代码**（`Party|party` 在 `src/main` 零命中）。

要做：

- **数据层**：`npc` 之外新建 `party` 包
  - `PartyState`：`leader`、`List<UUID> members`（上限 4）、创建时间
  - `PartyData extends SavedData`（照 `realm/RealmCooldownData.java` 的写法）：
    `Map<UUID, PartyState>` + `Map<UUID, UUID> memberToParty`，落盘，服务端唯一权威
  - 掉线保留：`onDisconnect` 只打标记，`PARTY_MEMBER_GRACE = 5 分钟`，
    期间回归直接回队，超时才移出；队长掉线时把队长顺延给最早的在线成员
- **网络**（`net/DshNetworking.java` 追加，全部 S2C/C2S 成对）
  - `PartySyncPayload`：成员列表（uuid、名字、在线、维度、血量比例、距离）
  - `PartyInvitePayload`：邀请者名字 + 超时 tick
  - `PartyActionPayload`：`invite / accept / decline / leave / kick / disband` 六种动作
- **服务端**：`PartyService`
  - `invite(inviter, target)`：距离 ≤ 24 格、目标无队、双方都无待处理邀请；30 秒超时
  - `accept / decline / leave / kick / disband`，全部先校验状态再改
  - `sync(player)`：加入、离开、跨维度、成员死亡、定时 5 秒心跳
- **客户端**：`client/state/ClientParty.java` + 重写 `PartyPage`
  - 左栏列成员（名字、在线、维度、血量条），中栏保持现有版式，右栏放「邀请附近玩家」
- **硬性约束**：队伍**不产生任何数值加成**、不共享能量、不合并本源（这条现在写在
  `PartyPage.hint()` 里，实装后要继续成立，并写进 selftest 断言）
- **验收**：新增 `/dsh selftest party`
  - 纯逻辑：`PartyState` 邀请/接受/拒绝/满员拒绝/队长顺延/掉线宽限/超时移出/跨维度保留
  - 集成：用命令给两个 NPC 之外的实体做不了多玩家，所以**本轮只做纯逻辑 + 服务端同步日志**；
    「无双客户端实测」这一条要写进 §5 验收缺口，不假装验过

#### W1.2 试炼系统（数据驱动）

**状态：已落地（2026-12-15），实施记录见 §8.2。**

现在：`TrialsPage` 里「八格靶 8/10、连段 3/3、格挡 2/5」是写死的字符串。

要做：

- **数据**：`data/dushiyineng/trial/*.json` 4 条（`eight_target` / `combo_chain` /
  `perfect_guard` / `collision`），字段：`name`、`kind`、`requirement`、`unlock`、`score_unit`
- **记录**：`TrialRecords extends SavedData`，按玩家存 `attempts / best / last_at`
- **服务端** `TrialService`：`start / stop / onHit / onChain / onPerfectGuard`
  - 八格靶：8 个固定靶位依次命中，记录命中数与用时
  - 连段：取消窗口内接续次数
  - 格挡：完美防御窗口内成功次数
  - 对撞：保持「未解锁」，解锁条件写成数据，不写死
- **网络**：`TrialSyncPayload`；客户端 `ClientTrials` + `TrialsPage` 改数据驱动
- **约束**：试炼**不计入个人评定**（现有文案已写死这条，实装后保持不变，并断言）
- **验收**：`/dsh selftest trial` —— 记录 round-trip、解锁条件、跨重登保留、不串号

#### W1.3 设置页两项收口

**状态：已落地（2026-12-15），实施记录见 §8.1。**

现状比表面上复杂一点：

- `hitStop()` **已接线**（`client/vfx/SkillFxLibrary.java:1461`），但设置页画成「待接入」；
- `guardSpark()` **完全没被用**（只有 getter/toggle），所以「格挡火花」开关是死代码。

要做：

- `SkillFxLibrary:215` 的 `GUARD_SPARK` 生成前判 `DshClientConfig.guardSpark()`
- `ConfigPage` 把两行改成真开关（`Content.toggle` + `clicked` 第 5/6 行）
- 验收：只能客户端手测（见 §5 缺口）；代码侧由 `gradlew build` + 人工核对开关读写一致

---

### W2 战斗 AI 收口（S1–S2）

第二轮已经落地：射程过滤、目标重评、施法让位、回能、危险反应、权重、走位。
`combat-ai-audit.md` §9.6 剩下的四件事，按这个顺序做。

#### W2.1 条件招（S1）

**状态：已落地（2026-12-15），实施记录见 §8.4。**

- `EnemyAiProfile` 增 `skill_conditions`：
  ```json
  "skill_conditions": {
    "dushiyineng:brute_quake": { "max_hp_ratio": 0.5, "chance": 0.6 },
    "dushiyineng:night_cloak":  { "min_hp_ratio": 0.3, "min_distance": 6.0 }
  }
  ```
  字段：`min_hp_ratio / max_hp_ratio / min_distance / max_distance / chance`
- `EnemyCombatBrain.filterByConditions(defender, target, hpRatio, distance, candidates, random)`
  纯函数，与现有 `reachableSkills` / `weightedOrder` 同一层
- `EnemySkillGoal` 在「射程 + 费用」过滤之后再过一层条件
- **验收**：`/dsh selftest ai` 加条件矩阵断言——
  血量 30% 时只出 `max_hp_ratio≥0.3` 的招、6 格外不出 `min_distance=6` 的招、`chance` 分布 ±5%

#### W2.2 多目标威胁评分（S1）

**状态：已落地（2026-12-15），实施记录见 §8.4。**

- `EnemyThreat.find` 改为扫描 24 格内**所有**正在起手且能伤到自己的实体（玩家 + NPC + 敌人），
  评分 `score = damage × ticksToImpact⁻¹ × distance⁻¹`，取最高分而非最先命中
- **验收**：构造两个施法者（一近一远），断言选中评分更高的那个

#### W2.3 受击反应（S1）

**状态：已落地（2026-12-15），实施记录见 §8.4。**

- `DshHostileNpcEntity.hurt` 后 5 tick 内置脏标记：强制重评目标、
  允许 `EnemyDefenseGoal` 忽略一次冷却（被围时先格挡再反击）
- **验收**：自测断言「挨打后目标立即被重评」「冷却被正确豁免一次」

#### W2.4 战后自疗（S2，需要 W3.1 的技能数据）

现在没有任何治疗类技能。做法**不加机制**，用现有零伤技能 + `effects.self`：

- 新增 2 个数据技能：`recovery_a`（`instant_health` 1 级）、`recovery_b`（`regeneration`）
- `EnemyAiProfile` 增 `heal_below`（默认 0，不启用）
- 新 `EnemyRecoveryGoal`：血量 < `heal_below`、`EnemyThreat.find == null`、技能冷却好 → 施放
- **验收**：自测断言「血量 20% 时施放后血量上升、能量下降、有威胁时不施放」

---

### W3 内容扩容（S2–S3）

#### W3.1 远程技能族（本方案最重要的一条）

**状态：已落地第一批（2026-12-15），实施记录见 §8.5。**

现状：射程 > 9 的**有伤**技能只有 1 个，`horizontal_plane` 一个都没有。

- **不做真弹道**。真弹道要新实体 + 网络同步 + 逐 tick 命中判定，代价远超收益。
  用 `line` hitscan + 客户端视觉表现（`SkillFxLibrary` 已有光束类）达到「远程」手感。
- **新增 12 个技能**（全部 JSON，不动代码）：

| 族 | 数量 | 形态 | 射程 | 定位 |
|---|---|---|---|---|
| 贯穿线 | 4 | `line` | 12 / 15 / 18 / 20 | 低伤高频、可穿透单排目标 |
| 中距冲击 | 4 | `forward_box` | 8 / 9 / 10 / 11 | 稳定输出、费用中等 |
| 横扫 | 3 | `horizontal_plane` | 4 / 5 / 6 | 补 `horizontal_plane` 空缺，清群 |
| 纵向劈落 | 1 | `vertical_plane` | 7 | 补 `vertical_plane` |

- **这 12 个同时承担「补齐」职责**（装填槽 6 格，现在有四个本源填不满）：
  `gravity` 5→7（+2）、`resonance` 4→6（+2）、`spatial` 4→6（+2）、`umbra` 5→6（+1），
  共 7 个；剩下 5 个用来丰富 `line` / `horizontal_plane` 两族。
  52 + 12 = 64，正好对齐 S2 的「64+」目标。
- **验收**：`/dsh selftest content` 断言
  1. 每个 `selectable` 本源技能数 ≥ 6
  2. 每个本源至少 2 个 `damage>0 && range≥8` 的技
  3. 四种 `SkillShape` 各至少 1 个被使用
  4. 全表射程 > 9 的有伤技能 ≥ 8 个（现在 1 个）

#### W3.2 敌人扩容 6 → 10（已落地 2026-12-16）

新增 4 个，每个都要有 profile：

| 定位 | 等阶 | 关键参数 | 用途 |
|---|---|---|---|
| 远程射手 | D | `preferred_distance=12`、权重偏 line 技能 | 补远程敌人空缺 |
| 控场型 | C | `guard=true`、`skill_conditions` 低血放控制 | 验证条件招 |
| 重甲型 | B | 高护甲、`guard` 长、近战 | 验证格挡与破防 |
| 精英 | A | `evade=true` + 自疗 | 验证全套 AI |

- **验收**：`enemy selftest` 0 错误；`selftest ai` 打印新敌人的距离带候选与 profile

#### W3.3 委托 10 → 18、秘境 3 → 5（已落地 2026-12-16）

- 委托：新增 8 条，覆盖现有 7 种目标类型中尚未被充分使用的（`SURVIVE`、`ITEM`、`TALK_TO`）
- 秘境：新增 2 个模板（一个高阶、一个限时）
- **验收**：`quest selftest` / `realm selftest` 0 错误

---

### W4 平衡与档内分层（S3）

#### W4.1 等级序守卫（已落地 2026-12-16）

**定调：S 级碾压下位，等级森严。** 三条旧「告警」不是缺陷，是阶梯本身：
同阶击次 6→14、满条可放 6→20 次、综合实力每档 1.76～2.10×。

- 不改任何数值；把三条告警改写成 `BalanceAudit#auditHierarchy` 的正向断言：
  同阶击次严格递增、跨阶单向（差两档 ≤0.6 倍）、S 打 E ≤4 下、E 打 S ≥4 倍、
  满条次数 S ≥3×E、综合实力每档 ≥1.5×；敌人侧同阶击杀均值单调不增、E≥10、S≤6。
- 跨阶（S 打 E 3 下 / E 打 S 30 下）与档内（PR/T）是两条轴，不互相替代。
- **验收**：`balance` 输出 `等级序=通过 等级序错误=0`；`selftest all` 全绿。
- 详见 `design/balance-plan.md`。

#### W4.2 PR + 作用层级（大改，单独阶段）

**状态：P1a（影子模式）已落地 2026-12-16；P1b/P1c 未做。** 见 intra-grade-power-gap.md §13。

按 `intra-grade-power-gap.md` §10 的顺序，分三步，**每步都能单独回退**：

1. ~~**Shadow 模式**：只计算 PR、只显示~~（已落地：core/PowerRating + AbilityState.mastery，
   alance 报表实测 E 2.46× → S 6.86×；/dsh stats 可看）
2. **接入伤害**：生命/能量改由 PR 出；`PIERCE_TAG` 作为 T2 穿透入口
3. **档内目标**：S 档内最强/最弱 ≥ 6 倍；用 `balance` 断言

- **验收**：`balance` 增「档内跨度」断言；兼容性按 `intra-grade-power-gap.md` §11 复查

---

### W5 世界与遭遇（S3）

- **自然遭遇**（现在完全没有）：`SpawnPlacements` + `BiomeModifications`，
  只在荒野/工业区刷 2–3 种低阶敌人，城市内不刷；用 `Zone` 数据判断
- **旧城事件扩充**：现有 `OldTownEventService` 增加 2 种（护送、围剿）
- **城市建筑**：保持骨架，**明确列为非目标**（美术资产不在本方案）

---

### W6 自动化验收（贯穿 S1–S4）

#### W6.1 `/dsh selftest all`

- 聚合现有 20+ 个子命令（含各系统的独立 `selftest`）：同步项直接跑；
  异步项（guard/damage/heavy/combo/charge/cdind/fx/world/time）串行排队等 tick
- 输出固定格式的 PASS/FAIL 表 + 汇总行

#### W6.2 `tools/run_selftests.ps1`

- 启 `runServer`，轮询日志到 `Done (`，发 `dsh selftest all`，等汇总行，解析，输出 JSON
- 失败时退出码非 0，可直接接 CI；`--quick` 只跑同步项（约 15 秒）

#### W6.3 手工验收清单

探针 jar 缺失，以下**无法自动验**，单独列清单，每轮发布前人工过一遍：

- HUD / 技能轮盘 / 面板四页 / 对话 / 商店的实际观感
- 特效与音效（`/dsh sfx`、`/dsh fx` 提供舞台，但画面要人看）
- 设置页两个开关的真实效果
- 多人：队伍、跨维度、掉线

### W6 已落地（2026-12-15）

- `SelfTestResults`：异步自测的结论登记点；`guard` / `damage` / `launch` / `combo` /
  `charge` / `cdind` / `fx` / `world.motion` / `world.hurt` / `time` 都会在出结论时记一笔。
- `SelfTestAll`（`/dsh selftest all`，另有 `.quick` 只跑同步项）：
  同步项用 Brigadier 重新派发并按返回值判通过；异步项**串行**执行（它们在同一片地面生成实体，
  并发会互相干扰），每项带超时，超时判失败而不是挂死。
- 清理了两个「永远返回 1」的假通过：`loadout`（改为校验 9 个 Result 组合）、
  `content`（改为校验 12 个技能全起手 + 硬化效果）。
- `tools/run_selftests.ps1`：一键起服务端 → 跑全量 → 打印 PASS/FAIL 表 → 退出码 = 失败数。
  `-Quick` 只跑同步项，`-NoBuild` 跳过构建。

实测（本机 JDK 25）：

| 命令 | 结果 |
|---|---|
| `selftest all quick` | PASS=15 FAIL=0 SKIP=2（assess/wanted 需要玩家） |
| `selftest all` | PASS=23 FAIL=0 SKIP=3（多 time 一项） |
| 脚本 `-Quick` | 退出码 0 |
| 脚本全量 | 退出码 0，连续两次稳定 |

过程中发现并修掉的三个**测试环境问题**（不是功能回归）：

1. **测试场地**：控制台原点是 (0,0,0)、常常在岩层里，实体生成后卡在方块中，射线判定直接失败。
   现在 `findArena` 会在出生点附近找一块 13×13 内高度一致、头顶 4 格全空、可见天空的地面。
2. **击飞的判定方式**：`hitstop` 会把目标速度清零，单点采样会把「已击飞」误判成「没击飞」。
   改为逐 tick 取峰值（`峰值 delta.y = 0.65`，正好等于 `heavy_strike` 的 `launch`）。
3. **FX 验收的间距**：施法者与靶子原为 3.2 格，`brute_jab` 射程 3.5，命中盒边缘容易打空；改 2.4 格。

另外记一条编码坑：日志里中文字符的编码随 JVM 默认字符集变化，
脚本里的正则**只用 ASCII 锚点**（`\[selftest-all\].*PASS=(\d+)`）才不会在别的机器上永远匹配不上；
`run_selftests.ps1` 因此整份保持 ASCII。

---

## 8. S1 实施记录（2026-12-15）

### 8.1 设置页收口（W1.3）

- 查出来两个问题：`hitStop()` 其实早就接在客户端特效路径上，但页面画成「待接入」；
  `guardSpark()` 有 getter/toggle，**没有任何渲染路径调用它** —— 是死开关。
- `SkillFxLibrary` 的格挡火花分支现在先判 `DshClientConfig.guardSpark()`；
  `ConfigPage` 的两行改成真开关（第 6/7 行），`clicked()` 行数上限 5 → 7。
- 只能靠客户端手测确认观感，代码侧由 `build` 保证接线正确。

### 8.2 试炼系统（W1.2）

与原计划的两处偏差是有意的：

1. **「对撞」改成 `duel_survive`（存活时长），不是「8 个靶位」**。本轮不做靶场实体，
   分数全部取自现有战斗路径的回调，零额外扫描。
2. **记分口径**：八格靶 = 一轮内命中过的不同目标数；连段 = 最长连续出手段数
   （间隔 ≤ 10 tick）；格挡 = 完美防御次数；对撞 = 存活 tick，中途倒下记 0。

落点：

- `trial/TrialKind`、`TrialDefinition`、`TrialTable`（数据包 `data/dushiyineng/trial/*.json`，4 条）
- `trial/TrialRecords`（`SavedData`，**固定写主世界**，否则跨维度成绩会分裂）
- `trial/TrialService`：开局/收卷/到点/死亡判 0；三个回调挂到既有路径
  （`SkillCaster` 起手与命中、`GuardController` 完美防御）
- 网络：`TrialSyncPayload`（S2C 整板）+ `TrialActionPayload`（C2S 起/停）
- 客户端：`ClientTrials` + `TrialsPage` 重写（列表、记录条、开始/停止按钮）
- 命令：`dsh trial list|start <id>|stop`；试炼表随 `/reload` 热更新
- 验收：`dsh selftest trial`（表结构、四种记分、记录增量断言），已并入 `selftest all`

实测：`PASS=24 FAIL=0 SKIP=3`，连续两次稳定。
验收写入存档时用零 UUID 且本轮新建才抹掉，不会污染玩家已有记录。

**未做**：多客户端/真实战斗下的观感确认；解锁门槛只实现了「觉醒 + 评定等级」，
没有「完成前置试炼」这类链式条件。

### 8.3 队伍系统（W1.1）

参考了三个公开项目的**机制形状**（没有复制代码，GPL 项目的实现也未抄）：

- [FTB Teams](https://github.com/FTBTeam/FTB-Teams)：队伍上限可配、邀请制、可选同步到原版记分板队伍；
- [Nova's Teams](https://modrinth.com/mod/novas-teams)：没有队伍时邀请自动建队、待处理邀请角标、离线成员灰显；
- [PartyAddon](https://github.com/Globox1997/PartyAddon)：Fabric 1.21.1 的最小队伍实现。

本项目只借「邀请制 + 上限 + 掉线宽限 + 自动建队」这几个形状，实现独立：

| 层 | 落点 | 说明 |
|---|---|---|
| 数据 | `party/Party` | 成员唯一、队长必在成员内、上限 4；队长离开自动顺延给最早成员 |
| 落盘 | `party/PartyData` | `SavedData`，固定写主世界；成员与离线时间戳都入库 |
| 流程 | `party/PartyService` | 邀请（24 格内）/接受/拒绝/离开/踢人/解散；邀请 30 秒过期、掉线保留 5 分钟 |
| 网络 | `PartySyncPayload`（S2C）+ `PartyActionPayload`（C2S） | 面板按钮与客户端状态 |
| 客户端 | `ClientParty` + 重写 `PartyPage` | 成员列表、邀请卡片、邀请附近/离开/解散 |
| 命令 | `dsh party list/invite/accept/decline/leave/kick/disband` | |

与参考项目不同的两个取舍：

1. **不做原版记分板同步**。FTB Teams 把队伍镜像成 scoreboard team 以获得发光/名字颜色，
   但本项目已有阵营与评定体系，再叠一层会让「谁是自己人」出现两套真源。
2. **面板只提供「邀请 24 格内最近玩家」**，不做可搜索的玩家列表 —— 那需要额外的在线名单同步，
   成本与收益不成比例；定向邀请走命令。

硬约束不变：队伍**不产生任何数值加成**、不共享能量、不合并本源。

验收：`dsh selftest party`（成员唯一、满员拒绝、队长顺延、换队长、移除、落盘索引），
已并入 `selftest all`；实测 `PASS=25 FAIL=0 SKIP=3`。

**未做（诚实说明）**：多客户端实测。当前环境没有假玩家框架也没有探针，
邀请/接受/掉线宽限只验了纯逻辑与服务端同步路径；面板观感只能人工看。

### 8.4 战斗 AI 收口（W2.1–W2.3）

三件事都落在既有 Goal 结构上，没有新增扫描循环：

- **条件招**：`EnemyAiProfile.skillConditions`（`min/max_hp_ratio`、`min/max_distance`、`chance`），
  由 `EnemyCombatBrain.filterByConditions` 纯函数过滤，在「射程可达」之后、「费用」之前执行。
  数据已给 `gravity_b`（血量 ≤60% 才放震地，70% 概率）与 `shadow_a`（低血且 5 格外才隐身、
  束缚要 3 格外）加上条件。
- **多目标威胁评分**：`EnemyThreat` 改为扫 24 格内所有正在起手、能伤到自己、射程够、朝向大致对得上的实体，
  `score = damage / (1 + 距命中帧 tick) / (1 + 距离)`，取代原来的「最先命中」。
  扫描按 5 tick 节流，与参考项目的防御扫描节奏一致。
- **受击反应**：`DshHostileNpcEntity` 记录最近受击 tick；防御 Goal 在「刚挨打」时豁免一次冷却，
  没有可识别威胁时也会立刻架一次盾（近战没有起手可扫，`hurt` 是唯一信号）。

验收（`dsh selftest ai`）：条件矩阵（满血屏蔽隐身 / 3 格上放束缚 / 低血 6 格放隐身 / 3.5 格放束缚）、
概率抽样 400 次的命中率 0.7±0.08、威胁分排序（近快 > 近慢 > 远快）、受击前后标志位。

### 8.5 远程技能第一批（W3.1）

新增 12 个技能（纯 JSON），并用结构断言把「远程不足」变成可判定的事实：

| 族 | 技能 | 射程 |
|---|---|---|
| `line` 贯穿 | arc_ray / wind_pierce / spatial_line / sonic_ray / shadow_lash | 14 / 16 / 20 / 12 / 13 |
| `forward_box` 中距 | gravity_lance / space_lance / umbra_bolt | 10 / 12 / 9 |
| `horizontal_plane` 横扫 | brute_sweep / sonic_sweep / gale_sweep | 5 / 5 / 6 |
| `vertical_plane` | gravity_drop | 7 |

同时把它们挂进对应本源的解锁档，并新增一只**远程敌人** `sniper_d`（保持 12 格、
`electric_arc` 用 `max_distance: 8` 限制成贴身补充）。

结构断言（`dsh selftest content`）实测：

```
技能=64 有伤=47 射程>9=8
覆盖形状={FORWARD_BOX=51, HORIZONTAL_PLANE=3, VERTICAL_PLANE=4, LINE=6}
两招远程的本源=5 有中距的本源=8 结构错误=0
```

也就是：射程 >9 的有伤技能从 1 个变成 8 个，`horizontal_plane` 从 0 个变成 3 个，
九个可选本源全部填满 6 格装填槽。

**已完成（2026-12-17）**：W3.2 还差 3 只敌人（控场/重甲/精英）。新技能的手感与动画复用检查
已收口：12 个 W3.1 技能补了专属释放动作、中英文名和图标；全部释放动作时长对齐 total；
非体术蓄力改用本源姿态（不再共用蓄拳）。详见 [skill-animation-v2.md](skill-animation-v2.md)。

---
## 4. 阶段与退出条件

| 阶段 | 内容 | 退出条件（可量化） | 粗估 |
|---|---|---|---|
| **S1 可玩闭环** | W1.1、W1.2、W1.3、W2.1、W2.2、W2.3、W6.1 | 面板四页无假数据；`selftest all` 全绿；一次「觉醒→委托→遇敌→秘境」流程无阻塞 | 6–8 轮 |
| **S2 内容 ×1.5** | W2.4、W3.1、W3.2 | 技能 52→64；射程 > 9 的有伤技能 ≥ 8；四 shape 全覆盖；敌人 6→10；每本源 ≥ 6 技 | 6–8 轮 |
| **S3 平衡与分层** | W3.3、W4.2、W5 | 等级序守卫全绿（同阶递增、跨阶碾压、敌人阶梯）；档内跨度 ≥ 6；委托 18；秘境 5 | 8–12 轮 |
| **S4 发布硬化** | W6.2、W6.3、文档同步 | 一键脚本可复现全绿；人工清单逐项签字；文档与代码一致 | 3–4 轮 |

（一轮 ≈ 一次完整「改—编译—runServer—自测—提交」循环。）

---

## 5. 量化目标对照

| 指标 | 起点（2026-12-15） | 现状（2026-12-16） | 终态目标 |
|---|---|---|---|
| 技能总数 | 52 | 64 | 70+ |
| 有伤且射程 > 9 | 1 | 8 | ≥ 8 |
| `horizontal_plane` | 0 | 3 | 3 |
| 每本源可用技能 | 4–6 | 6–8 | ≥ 6 |
| 敌人 | 6 | 10 | 12 |
| 委托 | 10 | 18 | 18 |
| 秘境 | 3 | 5 | 5 |
| `balance` 等级序错误 | 3（旧告警口径） | 0 | 0 |
| 同阶 TTK E→S 比值（森严） | 2.33 | 2.33（保持） | ≥ 2.0 |
| 满条可放次数比值（森严） | 3.33 | 3.33（保持） | ≥ 3.0 |
| 空壳界面 | 2 页 + 2 开关 | 0 | 0 |
| `src/test` | 0 | 0 | 可选 |
| 可一键回归 | 否 | 是 | 是 |

---

## 6. 风险与「明确不做」

**风险**

1. **队伍系统无法真验**：没有假玩家框架，也没有探针，多客户端行为只能纯逻辑测试 + 人工。
   缓解：逻辑层写足断言，UI 走手工清单，文档标注「未做多人实测」。
2. **W4.2 是大改**：PR 改生命/能量会打破现有敌人数据与 `balance` 基线。
   缓解：shadow 模式先跑一段，确认 PR 分布合理再接伤害；每步单独提交、可回退。
3. **远程技能是 hitscan 不是弹道**：观感上少了「飞行过程」。
   缓解：用光束/残影表现补；真弹道留给以后单独评估。
4. **自然遭遇会影响城市体验**：刷怪必须限定区域，否则会把「都市」变成「野外」。

**明确不做（本轮）**

- 城市建筑美术资产（`CityBuilder` 保持可玩骨架）
- 真弹道技能、飞行物实体
- 排序/排行/赛季
- 咒术回战相关任何内容（世界观、名词、资产）
- `src/test` 单测框架（收益低于 `selftest all`，等 W6 稳定后再评估）

---

## 7. 每阶段的验收命令清单

```text
S1: dsh selftest party / trial / ai / all
     dsh enemy selftest / npc selftest / faction selftest / quest selftest
     dsh selftest stages / energy / guard / damage / loadout
S2: 上面全部 + dsh selftest content / balance
S3: 上面全部 + dsh selftest realm / buffer / zone / wanted / world
S4: tools/run_selftests.ps1（--quick 与全量各一次）+ 手工清单
```

每轮提交前至少跑：`compileJava` → `build` → `selftest all` → 相关专项。

### 8.6 敌人扩容（W3.2，2026-12-16）

+3 只，覆盖原计划的三种定位，全部带 `ai` profile：

| 敌人 | 等阶 | 定位 | 关键参数 |
|---|---|---|---|
| `controller_c` | C | 控场 | 保持 9 格；`guard`；束缚要 4 格外、牢笼在血量 ≤70%、风缚只在 5 格内 |
| `bulwark_b` | B | 重甲 | 260 血 ×16 甲；`guard` 30 tick；横扫只对 6 格内 |
| `vanguard_a` | A | 精英 | `evade`；保持 7 格；裂隙 85% 血以下 60% 概率；影刃只对 5 格内 |

实测：
- `enemy selftest` **10 条，错误 0**；
- `selftest ai` 错误 0，三只新敌人的距离带候选都符合射程（控制器 9 格外无招、精英 18 格只剩位移）；
- 等级序仍通过：敌人同阶击杀均值 `E=12.0 D=10.5 C=9.0 B=6.0 A=5.0 S=4.0`，严格递减。
### 8.7 委托与秘境扩容（W3.3，2026-12-16）

- 委托 10 → 18：新增 8 条，覆盖此前用得少的 `survive`、`item`、`talk_to`、`coords` 组合；
  并新增两条「技能本源限定委托」（电弧 15 次 / 风刃 12 次），走 `prerequisites.ability`。
- 秘境 3 → 5：新增 `abyss`（高阶，A 级以上，3 波精锐/重装/控场混合）与
  `drill`（限时 120 秒，狙击手 + 控场执行官，考接近路线）。
- 新增 `QuestReferenceCheck`：逐条核对委托的 giver/turnIn 阵营、技能/物品/实体/方块/NPC/坐标，
  并带一条负向对照（故意写坏技能 id，检查器必须报错）——防止检查器自己失效还一直"通过"。
- `RealmService.selftest` 增加模板引用检查：波次敌人 id、奖励物品 id 必须存在；
  `realm-test` 现在输出 `引用错误=0`。
- `EnemyAiSelfTest` 的实体测试改到高空（`maxBuildHeight-32`）：之前在地面附近测，
  建筑/树冠会挡视线，让 `selftest ai` 偶发失败（已复现过一次 `FAIL ai`，之后连续通过）。
- 实测：`quest selftest` 18 条 0 错误（负向对照按预期报 1 条）；
  `realm-test` 模板=5、引用错误=0；`selftest all` 连续两次 `PASS=25 FAIL=0 SKIP=3`。

### 8.8 城市现代化 P0（2026-12-16）

对应 `design/city-modernization-audit.md` 的 P0：不动街区结构，只加"光、街具、人、车、声"。

- **亮窗**：`dushiyineng:city_lit_window`（亮度 11，进创造页）；生成时把模板里朝外的
  玻璃按世界坐标稳定抽取 38% 换掉。白天是浅色窗格，夜里整栋楼有窗亮着。
- **街具与霓虹**：街具 1/127（原 1/173），种类扩为长椅、盆栽、垃圾桶、行道树、售货机、自动机器；
  路口四角都有霓虹（原来只亮一个象限）。
- **行人**：全城上限 18 → 48，检查间隔 60 → 40 tick，每轮最多补 3 个。
- **车辆**：公交 1 → 4 辆、地铁 1 → 2 列，同线车辆错开节点/段内进度。
- **环境音**：`tools/cityambience.py` 合成 20 秒无缝循环（车流底噪 + 远处车声 + 极轻鸣笛），
  客户端只在 `dushiyineng:city` 维度循环播放，离开即停。
- **自测**：新增 `dsh selftest city`（并入 `selftest all`）：中央大道宽 24、人行道、主建筑 33、
  行人上限 48、亮窗方块与环境音注册、`tower_a` 朝外玻璃探针 2497。

实测：`build` 通过、`selftest all` 为 `PASS=26 FAIL=0 SKIP=3`；
新世界 121 个城市区块生成后，区块调色板里出现了 `city_lit_window`。
未做（诚实说明）：客户端截图/听感手测；P1 的路网加密、立面参数化、天际线编排与 P2 仍未动。

### 8.9 城市模块化建筑与室内（P1，2026-12-16）

详细设计见 `design/city-modular-buildings.md`。按现实办公/酒店/住宅尺度重做 32×32 楼板模块：

- 层高 4m、32×32m、中央 4m 走廊、南北约 12m 进深；窗到核心筒 ≤12m（对照 UK GPA 指引）。
  电梯厅固定在本地 (15,15)，楼梯井在西北角，`stairs()`/`part_stairs()` 打通上下层落脚口。
- 9 类 `PartBuilding`：office / apartment / hotel / retail / civic / hospital / lab / academy / library；
  运行时按分区抽选（CBD 办公 + 酒店/实验室，住宅区公寓/临街店，市政区图书馆/学院/医院/实验室/政务）。
- 模块从旧 14 个 Part 模板扩为 **38 个**：9 lobby、20 楼层、9 roof；完整建筑改用全 32×32
  楼层（去掉退台），高度 `floors*4+5`，屋顶加机电/太阳能/屋顶花园/酒店酒吧/医院停机坪。
- 室内按业态填充：玻璃会议室/开放工位/茶水间/洗手间；酒店客房大床/双床 + 卫浴带；公寓客餐厅/
  厨房/卫浴/书房；医院病房/诊室/护士站；图书馆阅览大厅 + 书库；学院四教室（黑板/讲台/课桌）；
  商店 4 种陈设 + 收银；实验室/服务器机房；工业仓储/车间/控制室；食堂就餐区/取餐口/后厨。
- 修复：`minecraft:smooth_quartz_block` 不是合法方块 id（旧桌台实际都是空气），全部改
  `minecraft:smooth_quartz`；模板加载统计未知方块，缺失/为空/未知都会让 `selftest city` 失败。
- 自测扩展：布局 33 + 各填充池 + 独立地标 + 38 个模块，共 81 个模板逐个加载。

实测：`build` 通过；`selftest all` `PASS=26 FAIL=0 SKIP=3`；
新世界 4 个地块区共 324 个城市区块在约 10 秒内生成，无异常/未知方块警告。
未做（诚实说明）：第一人称走查（门洞/家具碰撞/灯具亮度/楼梯手感）；旧存档不会自动更新。

### 8.10 城市参数化街墙与天际线（P1.2，2026-12-16）

对应 `design/city-facade-skyline.md`：在 P1 模块楼外侧补程序化构造层。

- 按地块开放边生成：公寓/酒店阳台、办公/实验室竖向遮阳翼、零售/政务/医院/
  学院/图书馆的彩色雨棚和招牌；中间地块不向 2 格缝伸阳台。
- 主楼高度 ≥48 加屋顶桅杆/航空灯；CBD 距离 2–4 的转角办公/酒店额外 +2–4 层，
  形成中央地标簇。
- 实测：`build` 通过；干净世界 `selftest all PASS=26 FAIL=0 SKIP=3`；真机新世界
  抽查到塔顶抛光黑石/海晶灯、公寓阳台/雨棚、办公室竖翼，客户端无新异常。
- 仍未做：128→64/96 格路网加密、参数化楼体/城外过渡、远景 LOD、完整逐间
  第一人称走查。

### 8.11 高等级装备装甲化（2026-12-16）

低阶 E/D/C 保持学院/运动日常服；B/A/S 统一改为都市异能外勤装甲。

- 第一版“在旧衣上叠甲”真机出现贴面深度冲突、头部/腿部几乎读不出；已重做。
- 重做版改为共享第七分局已验证外骨骼底盘 + 阵营套件：白塔浅灰/白陶瓷+青色目镜+
  风衣下摆/背部扫描桅杆（118 cube）；夜莺深紫复合板+兜帽/后摆/翼徽（117 cube）；
  零号原型深钢外骨骼+脊冠/双推进器/胸口核心（118 cube）。
- 第七分局（B）保留 111 cube 原战术甲。
- 三套在真机第三人称前后视角均完整显示头/胸/臂/腿/靴，不再出现“只显示胸甲”。
- 同步更新 12 个物品图标、12 个物品名和 4 个套装名；不改变属性数值。
- 实测：build 通过，gear-asset-contract 6 套护甲/82 个物品模型；真机装备三套
  第三人称截图无渲染错误。设计与剩余项见 `design/equipment-high-tier-armor.md`。
