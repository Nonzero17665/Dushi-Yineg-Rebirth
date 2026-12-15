# 生物战斗 AI 审计（2026-12-15）

> 参考：`D:\MC\1.20.1\.minecraft\versions\咒术回战 -夏知安-\mods\JujutsuCraft-ver51-forge-1.20.1.jar`
> 只读拆解，反编译副本在 `E:\MC MOD Creat\_refs\jujutsucraft`；不复制代码、资产、名词。
> 该 jar 是 MCreator 生成的 Forge 1.20.1 模组（`net.mcreator.jujutsucraft`，6558 个条目、约 1195 个 procedure 类）。
> 本条只记录机制形状，不引入对方世界观/角色。
>
> **状态（2026-12-15）：§1–§2 是修复前的现状记录；P0 + P1 见 §8，P2 第一批见 §9。**

## 0. 一句话结论

**能完成「接近 → 平A → 偶尔放技能」的基础循环，作为第一版敌人够用；但只做到了「站桩追人」这一层。**
和参考模组相比，缺的不是技能数量，而是三样：**攻击选择的距离感知、对目标的实时重评、以及防御/反应层**。
另外现有实现里有四个能直接用数据证明的硬问题（见 §2）。

## 1. 现在的实现

### 1.1 实体与 Goal（`src/main/java/com/dushiyineng/npc/`）

`DshHostileNpcEntity`（E～S 敌人）的 goals：

| 优先级 | Goal | 作用 |
|---|---|---|
| 0 | `FloatGoal` | 防溺水 |
| 1 | `EnemySkillGoal` | 中距离（3～24 格）释放技能 |
| 2 | `MeleeAttackGoal` | 原版近战追击 |
| 6 | `LookAtPlayerGoal` | 8 格内看向玩家 |
| 7 | `RandomLookAroundGoal` | 随机张望 |
| 目标 1 | `HurtByTargetGoal` | 被谁打就还手（原版行为） |
| 目标 2 | `EnemyTargetGoal` | 每 10 tick 扫玩家，32 格内选第一个敌对玩家 |

`DshNpcEntity`（服务 NPC）：有 `MeleeAttackGoal` + `NpcHostileTargetGoal`（24 格、只选玩家），**没有任何技能 AI**，敌对时只会平A。

### 1.2 目标选择（`npc/enemy/EnemyTargetGoal.java`、`npc/ai/NpcHostileTargetGoal.java`）

- 只在 `getTarget() == null` 时扫描；冷却 10 tick；只扫 `level.players()`。
- `canContinueToUse` 只检查「目标还活着」：不检查距离、视线、阵营是否已变友好、是否创造/旁观、是否已经跑出 32 格。
- 扫描时只排除 spectator；不排除创造模式（创造玩家不会掉血，但敌人会一直以他为目标）。
- 候选按玩家列表顺序取第一个，不是最近/最优。
- 结果：**目标一旦锁定，除非目标死亡，否则不会重评**；一个玩家跑远、切创造、声望变友好，敌人仍会追着空目标；也不能在这期间换一个更近的敌人。

### 1.3 技能选择（`npc/enemy/EnemySkillGoal.java`）

- 进入条件：有目标、目标活着、有视线、距离² ∈ (9, 576]，即 **3～24 格**；全局冷却（`skillInterval`，28～70 tick）。
- 选招：按数据里的 `skills` 列表**顺序**试，第一个 `SkillCaster.cast` 成功的就放；不比较射程、不比较伤害/费用、不带权重。
- 不检查某个技能的 `range` 是否够得到目标；不区分伤害招与自身/位移/增益招；不读取目标正在施法/蓄力的状态。
- 施法后若都失败，冷却置 20 tick；不区分「蓝不够」「全部在冷却」「距离不对」。
- `EnemySkillGoal` 没设置任何 `Goal.Flag`，所以和 `MeleeAttackGoal`（MOVE/LOOK）**可以并行运行**；AI 不读 `CombatState`，施法期间继续追击/接近，风窗内接近了就平A。
- `start()` 里 `setLookAt(target, 30°, 30°)` 后**立刻** `SkillCaster.cast`；技能判定用的是命中帧时施法者的当前朝向（`SkillHitbox` 用 `getLookAt` 由 yaw/pitch 构造），没有保证命中帧时已经对准。

### 1.4 能量

- 敌人的 `EnergyPool` 只在生成时 `setMax` + 补满，之后**没有任何回能**：`EnergyPool.tickLevel` 只遍历 `ServerPlayer`。
- 于是每次战斗每个敌人能放的技能次数有硬上限；打完就永久只剩平A，AI 还会每 20 tick 继续尝试（每次都失败）。

### 1.5 数据（`data/dushiyineng/enemy/*.json`）

| 敌人 | 能量 | skill_interval | 技能（射程/费用/冷却） | 能量打空前的上限次数 | ≥8 格还有技能吗 |
|---|---|---|---|---|---|
| wild_thug_e | 100 | 70 | basic_strike 8 / 20 / 8 | 5 | 无 |
| electric_d | 160 | 55 | electric_arc 5 / 30 / 14；electric_lance 5.5 / 50 / 22 | 5 | 无 |
| gale_c | 240 | 45 | gale_slash 6 / 25 / 12；gale_step 3 / 30 / 18；gale_flurry 5.5 / 60 / 34 | 9 | 无 |
| gravity_b | 360 | 40 | gravity_hammer 4 / 75 / 34；brute_slam 4 / 70 / 30；brute_quake 6 / 100 / 45 | 5 | 无 |
| shadow_a | 520 | 35 | shadow_blades 3.5 / 55 / 36；shadow_step 2 / 35 / 30；night_cloak 0.5 / 35 / 90；shadow_bind 6 / 40 / 28 | 14 | 无 |
| spatial_s | 800 | 28 | space_cut 18 / 80 / 40；electric_storm 8.5 / 130 / 60；gale_vacuum 8 / 120 / 55；brute_rift 7 / 140 / 60 | 10 | 只有 space_cut（18 格内） |

「上限次数」= `floor(能量 / 最低技能费用)`，没算冷却/顺序，所以是理论上最多。

**关键结论**：AI 的施法窗口是 3～24 格，但 E～A 级敌人的**全部技能**射程 ≤8 格（S 级 4 个技能里只有空间斩 18 格）；在 8～24 格这段，AI 依然会选列表第一招并成功起手、扣蓝、进冷却——**攻击必然打空**。

## 2. 问题清单（按影响排序）

| # | 问题 | 证据 | 影响 |
|---|---|---|---|
| 1 | 选招不看技能射程 | `EnemySkillGoal` 只比较距离 3～24，不读 `SkillType.range()`；数据表见 §1.5 | 8 格外 5/6 个敌人**所有**技能打空；S 级 18 格外也打空；白扣蓝和冷却 |
| 2 | 敌人能量永不复原 | `EnergyPool.tickLevel` 只遍历玩家；敌人无其他回能路径 | 开场 5～14 次技能后永久沉默，退化成只会平A |
| 3 | 目标不重评 | `EnemyTargetGoal.canUse` 要求 target==null；`canContinueToUse` 只看 alive；不查距离/视线/阵营/创造/旁观 | 追空目标；阵营变化后仍打；不能换最近的目标；创造玩家被无意义锁定 |
| 4 | 施法与近战不互斥 | `EnemySkillGoal` 无 flags、不读 `CombatState`；`MeleeAttackGoal` 正常并行 | 放技能时继续追人/平A；没有「站定施法」「保持射程」「开火时停步」的概念 |
| 5 | 完全无防御/反应 | 敌人没有 guard、backstep、闪避、治疗；不读目标是否正在出招/蓄力；不看飞行物 | 玩家蓄力大招时敌人不会躲/格挡；AI 只有进攻一种状态 |
| 6 | 行为同质化 | `CombatRank` 只乘生命/伤害/护甲/能量；所有敌人共用同一套 Goal | E 级混混和 S 级敌人行为一模一样，只是数值不同 |
| 7 | 技能列表扁平 | `EnemyDefinition.skills` 是一串 id；没有权重、条件、距离带、优先级 | 自增益/位移/伤害招混排，按 JSON 顺序决定一切；想做「血量 <50% 才放」「近距才用」必须改代码 |
| 8 | 无 AI 行为测试 | `EnemyService.selftest()` 只做数据引用检查；没有 AI 行为自测 | 上面 1～4 这类问题没有任何自动检查能发现 |
| 9 | 默认目标只有玩家 | `EnemyTargetGoal` 只遍历 `level.players()`；阵营关系只在选目标时查 | 敌对 NPC/怪物不会主动互斗；只有被打了才由 `HurtByTargetGoal` 还手（且不走阵营校验） |
| 10 | 平A 不查验敌我 | `DshHostileNpcEntity.doHurtTarget` 直接 `super`；`FactionService.canHarm` 只在 `SkillHitbox` 的技能命中里用 | 目标中途变友军（声望/阵营改变）时，技能打不中但平A仍能造成伤害 |

补充：自然生成还没做（`EnemyService` 写明「先不做」），敌人目前由缓冲区/旧城区事件等放置。这是内容问题，不是 AI 问题。

## 3. 参考模组是怎么做的（只取机制形状）

反编译的入口有四个，结构很清晰：

| 类 | 作用 |
|---|---|
| `AIMobProcedure` | 通用每 tick 入口：按 power 加永久力量/抗性效果；冷却计数器 `cnt_x` >10 且无技能时调用 `CalculateAttackProcedure` |
| `AIActiveProcedure` | 目标存在时按等级加移速/跳跃/疾跑；按「自身/目标是否 combat_type」决定是否追击 |
| `AIActive2Procedure` | 防御/恢复层：检测目标出招、飞行物、敌方施法；触发格挡、后跳、治疗；限制次数/冷却 |
| `CalculateAttackProcedure` | 选招器：7 个攻击槽位 + 距离带 + 标签门控 + 随机重试 + 危险检查 |

### 3.1 目标与关系

- 目标使用原版 `MeleeAttackGoal` / `NearestAttackableTargetGoal`，但 `canUse` 与 `canContinueToUse` 同调一个 predicate，**每 tick 重评**。
- 目标类不止玩家：`Monster` 和 `Player` 都有候选；`LogicAttackTargetStartProcedure` 判断 PvP gamerule、主人链（owner 最多追 5 层）、友军编号、同一群体的标签、朋友的敌人、当前目标的目标等。
- 单独的 `LogicAttackTargetProcedure` 在目标变成友军/无效时清空它并重置 `cnt_target`。
- 这是「关系决定能不能打，不在选目标时一次性算死」。

### 3.2 选招器（最值得借的结构）

- **7 个攻击槽位**，由实体标签决定哪些可用（弹幕、跳跃攻击、跑动攻击、下砸、速度攻击…），不是硬编码每种怪的技能表。
- **距离带**（相对 2.5 / 5 / 10 / 20 × `range`，`range = 体型² × √(武器长度 × 触及)`）决定哪些槽位可选；距离带内再随机，最多重试 32 次；没有可用招就返回失败，等下一轮。
- **危险检查**：扫描前方区域，看到敌方飞行物、正在出招且 `Damage > 0` 的敌人，就改选更安全的招。
- **冷却**：每个槽位有 5/15/20/100/200/50/50 tick 不等；攻击后挂「战斗冷却」效果；选中的招写入持久状态（`skill = 4199 + 槽位`），所以**动作是有互斥的**。
- **每只怪可以扩展**：在通用选招之后，特定 AI 过程按距离/血量/随机概率插入特殊招（例：距离 <6 且 10%/25% 概率，血量低于 50% 才有…）。

### 3.3 防御/反应层

- 每 5 tick 检查目标是否在施法（目标持久状态 `skill !=0 && Damage >0`）或附近 24～36 格内有没有敌方飞行物/正在出招的敌人。
- 有危险：自动进入格挡（`StartGuardProcedure`，计数器 20 tick）或后跳（`WhenBackStepProcedure`，清导航）。
- 自动治疗：低血量且不在危险中时放治疗技能；有取消条件、次数上限与冷却。
- 移速/跳跃按 power 等级提升（上限 6），常态疾跑；这些都是「会走位」的观感来源。

### 3.4 反面教材 / 不要学的地方

- 1195 个 procedure、大量硬编码字符串（阵营、角色名、特殊效果）、跨角色特判——维护成本极高；这是 MCreator 的风格，不是干净架构。
- 每 5 tick 对 24～36 格做全实体扫描；怪一多就是性能负担。我们应只对**已交战**的敌人做、且降频。
- 目标关系用 persistentData 字符串 + 编号，难读难改；我们有 `FactionService` / `NpcAttitude`，应走类型化 API。

## 4. 改进方案

### P0：先把 AI 变成可测、可解释的（不改手感）

- 把「选招」抽成纯函数（例如 `EnemyCombatBrain.choose(enemyDef, target, distance, energy, cooldowns, ...)`），不依赖世界即可测试。
- 扩 `dsh selftest ai`：
  - 对每个敌人打印 §1.5 的表：射程覆盖、能量上限次数、每个距离带（3/6/9/12/18/24 格）可选招与实际会选的招；
  - 目标有效性用例（目标死亡/旁观/创造/友好/距离 40 格）；
  - 能量耗尽后是否还会起手；
  - 回归时任何「选中了射程不够的招」直接失败。
- 可选：用 `/dsh selftest` 现有 mob 自测机制，spawn 敌人 + 僵尸，故意打一下（`HurtByTargetGoal` 会设目标）来跑一个活的技能循环，断言起手距离与射程匹配。
- **这一层不碰现有行为，只把问题固定成数字。**

### P1：修四个硬伤（行为改动，但都是「修 bug」级）

1. **选招按射程过滤**：从数据里取 `SkillType.range()`；
   对每个候选算「目标距离 − 目标碰撞半径」；射程够不到的直接跳过；若全部够不到就不要 `cast`（让 `MeleeAttackGoal` 继续接近）。
   同时区分伤害招与自身/位移/增益招：`damage <= 0` 的招不应抢占攻击位；自身增益要有条件（未生效、血量、冷却）。
2. **敌人回能**：给敌人一条可配置的回能（如每秒 1%～2% 最大能量，或 `enemy` JSON 增加 `energy_regen` 字段，默认与 `skill_interval` 匹配）；能量低于最低技能费用时不再每 20 tick 徒劳尝试，直接交给近战。
3. **目标重评**：`canContinueToUse` 重查存活/距离/是否 spectator/创造/阵营敌对；连续 N tick 失去视线或超出 40 格就清目标；每 10～20 tick 重新选最近的敌对目标；`HurtByTargetGoal` 的目标也要过 `FactionService.canHarm`（或接受「被打就还手」但排除友军）。
4. **施法状态协调**：在 `CombatState` 非 idle 时不要执行 `MeleeAttackGoal` 的推进/攻击；给 `EnemySkillGoal` 设 flags 或用一个优先级 0 的「施法锁」Goal；施法开始和命中帧前保证朝向目标（不依赖 LookControl 的渐变）。

### P2：让它像「会打」（借参考模组的形状，不借它的特判）

- **危险扫描 + 防御**：已交战的敌人每 5 tick 看一次目标是否在蓄力/出招（读 `CombatState`/技能数据，而不是 NBT 字符串）、附近是否有敌方飞行物；按每只怪的 profile 决定格挡/后跳/走位/硬吃；复用现有 `GuardController`、`DodgeState`，但它们目前主要服务玩家——需要给敌人接入防御层。
- **每敌人的 AI profile**：在 `EnemyDefinition` 加可选 `ai` 字段（角色类型：近战/混合/远程/游击、偏好距离带、权重、是否允许格挡/闪避、血量阈值条件等），替代「一个技能表打天下」；参考模组用实体标签做这件事，我们用数据字段做，类型安全、可校验。
- **攻击权重与条件**：伤害招/位移招/增益招分槽位；按距离带加权随机；条件（血量、目标状态、冷却）在数据或 profile 里声明；特殊招（高优先级）按概率与距离触发——参考模组每只怪的一小段特殊逻辑可以做成 profile 里的 override。
- **威胁/多目标**：目标评分（距离、血量、是否正在攻击、是否是威胁来源）；能从受伤还给攻击者、队友被打能支援；用 `FactionService` 统一「谁能打谁」。
- **可读的状态机**：敌人当前动作 = idle / chase / cast / guard / backstep / recover；所有转换写在一处，便于 selftest 和调试（参考模组用 `skill` 数字 + 效果计时，可读性差）。

## 5. 验收建议（写进 `dsh selftest ai`）

- 对每个敌人、每个距离带，选中的攻击招射程 ≥ 距离（或明确选择「不施法，继续接近」）——0 次射程外起手。
- 敌方能量在 60 秒交战后仍能继续放技能（或在回能规则下周期性恢复），不存在「打空后永远沉默」。
- 目标在死亡/变友军/切旁观/切创造/远离 40 格/失去视线 N tick 后被清除并重选（≤20 tick）。
- 施法中（`CombatState` 非 idle）敌人不会执行近战攻击；破坏性技能（位移/格挡）自身照常。
- AI 活跃敌人数量上限下，每 tick 的成本有界；扫描只在有目标且到间隔时执行。
- 现有 `enemy selftest`（数据引用/掉落/阵营）继续通过。

## 6. 不要照抄

- 不引入参考模组的角色名、派系、技能名、文本、模型、音效；本模组是学园都市/都市异能。
- 不复制它的 1195 个 procedure 和硬编码性格逻辑；用类型化数据 + 少量 profile。
- 不把每 tick/每 5 tick 的 24～36 格全实体扫描照搬（性能）。
- AI 修复不要顺手改伤害/血量/费用数值；数值是另一条线（见 balance 文档）。

## 7. 附：参考文件索引

反编译副本位置：`E:\MC MOD Creat\_refs\jujutsucraft\decomp\`

- `AIMobProcedure.java`（每 tick 入口、力量/抗性、`cnt_x` 计数）
- `AIActiveProcedure.java`（距离 >32 / combat_type 标签 / 移速跳跃）
- `AIActive2Procedure.java`（格挡、后跳、治疗、5 tick 危险扫描）
- `CalculateAttackProcedure.java`（7 槽位、距离带、随机重试、冷却）
- `LogicAttackTargetStartProcedure.java` / `LogicAttackTargetProcedure.java`（目标关系重评）
- 若干 `AI*Procedure.java`（每个角色的特殊招、距离/血量条件、随机概率示例；文件名带角色名，这里不展开）

## 8. 已落地（2026-12-15，P0 + P1）

### 8.1 射程过滤 + 现场自测

- 新增 `npc/enemy/EnemyCombatBrain`（纯计算）：`effectiveRange = SkillType.range() + StageStats.rangeBonus(rank)`；
  伤害技能只在「眼睛到目标中心 <= 有效射程 + 目标半宽 + 0.25」时成为候选；
  `damage <= 0` 的位移/增益技能不做目标距离过滤。
- `EnemySkillGoal` 只尝试候选列表；无候选或没有付得起的技能时不 cast，交给近战继续接近。
- `dsh selftest ai` 用真实实体做同步验收：`electric_d` 在 12 格 `canUse=false`、4 格 `canUse=true`，
  起手 `electric_arc`、扣能 30.0、进入施法态、Goal 保持；实测通过。

### 8.2 目标实时重评

- 新增 `npc/ai/NpcTargetRules`：只认存活、非旁观/创造、同维度、40 格内且 `FactionService.canHarm` 为真的目标。
- `EnemyTargetGoal` / `NpcHostileTargetGoal` 改为**选最近的**敌对玩家（不再按玩家列表顺序）。
- 新增 `NpcTargetWatcher`，`DshHostileNpcEntity` 与 `DshNpcEntity` 每 5 tick 检查：
  死亡/变友军/切创造/切旁观/跨维度/超 40 格立即清目标；失去视线 80 tick 后清目标。
  `HurtByTargetGoal` 抓来的目标也走同一检查。
- 近战 `doHurtTarget` 增加 `FactionService.canHarm` 校验（技能命中早已有），防止目标变友军后仍被平A。
- 自测：目标 4 格内被保留、移到 40 格外后被清除，均通过。

### 8.3 施法与近战协调

- `EnemySkillGoal` 占用 `MOVE`/`LOOK` 两个 flag，并在施法期间保持自身运行
  （`canContinueToUse = casting && SkillCaster.isCasting`）、`requiresUpdateEveryTick = true`、
  起手时 `getNavigation().stop()`，每 tick 把朝向对准目标。
- 新增 `EnemyMeleeGoal`（MeleeAttackGoal 子类）：`SkillCaster.isCasting` 期间不追、不平A。
- 实测：施法时 Goal 仍在运行、Move/Look flags 已设置。

### 8.4 敌人回能

- `EnemyDefinition` 新增 `energy_regen`（最大能量百分比/秒，默认 2.0，数据包可改）；六个敌人 JSON 均显式写入 2.0。
- `DshHostileNpcEntity.tick()` 每 tick 按 `maxEnergy * energy_regen / 100 / 20` 回能（不需要额外延迟）。
- 当前值（含等阶能量倍率后）：E 2.0/s、D 3.8/s、C 6.7/s、B 12.2/s、A 20.8/s、S 40.0/s。
- `dsh selftest ai` 逐敌人打印 `regen=/s`，可核对。

### 8.5 回归结果

- `dsh selftest ai`：错误 0；`dsh enemy selftest`：6 条 0 错误。
- `dsh selftest stages / balance / energy / guard / damage` 全部通过；
  另实跑生成一只 `electric_d` 让它 tick 4 秒，无异常。

### 8.6 还没做（下一轮，P2）

- 每敌人的 AI profile（角色/权重/偏好距离/血量条件）与条件招；目前仍按 JSON 顺序。
- 危险扫描与防御/后跳/自动治疗；目前敌人仍然只有进攻逻辑。
- 多目标/威胁评分；目标目前仍只主动扫玩家（HurtByTarget 仍可接其他攻击者）。
- 更多远程技能与异能（数据内容，另开一批）；AI 已具备按射程使用它们的能力。

## 9. P2 第一批（2026-12-15）：危险反应 + AI profile + 权重 + 走位

§8.6 里「权重」「危险扫描与防御/后跳」已在本节落地；偏好距离先给 A/S 两只，
其余见 §9.6。没有引入新技能数据，只用现有技能和现有 Guard 系统。

### 9.1 `EnemyDefinition.ai`（全部可选，旧数据行为不变）

```json
"ai": {
  "guard": true,
  "evade": true,
  "guard_ticks": 20,
  "guard_cooldown": 80,
  "preferred_distance": 4.5,
  "skill_weights": { "dushiyineng:skill_id": 3 }
}
```

| 敌人 | guard | evade | preferred_distance | 权重 |
|---|---|---|---|---|
| wild_thug_e | - | - | 0（近战） | 无，保持顺序 |
| electric_d | - | - | 0（近战） | 2 条 |
| gale_c | - | 是（gale_step 后撤） | 0（近战） | 3 条 |
| gravity_b | 是 | - | 0（近战） | 3 条 |
| shadow_a | - | 是（shadow_step / night_cloak） | 4.5 | 4 条 |
| spatial_s | 是（24 tick，冷却 60） | - | 9.0 | 4 条 |

`EnemyAiProfile` 是独立 record，`EnemyDefinition` 只增加一个 `ai` 字段（14 个组件，仍在
RecordCodecBuilder 的 16 字段上限内）。

### 9.2 加权选招

- `EnemyCombatBrain.weightedOrder` 只在写了 `skill_weights` 时启用；没有权重表就保持原顺序。
  未列出的技能按权重 1 计；流程是加权无放回排列，`SkillCaster.cast` 失败的会继续试下一个。
- `EnemySkillGoal` 先过滤「射程可达 + 能量够付」，再对这批候选洗牌，不会为了权重去放付不起的招。
- 实测 electric_d 两次自测分别抽到 electric_arc 与 electric_lance，扣费分别为 30 / 50，均通过。

### 9.3 危险扫描与防御/闪避

- 新增 `EnemyThreat`：读取当前目标和同维度所有玩家的施法状态。威胁条件：
  正在起手、伤害 > 0、还没过命中帧、`FactionService.canHarm`、视线、射程（含对方评定/等阶射程加成、
  我方半宽和 0.25 余量）、非旋身技能要求水平朝向点积 ≥ 0.2。取最先命中者。
- 新增 `EnemyDefenseGoal`（优先级 0，占 MOVE/LOOK）：
  - `evade`：优先尝试无伤且带无敌帧或位移的技能。iframe 看剩余无敌帧；位移按距离/速度估算覆盖 tick；
    位移型闪避起手前转成背对威胁（shadow_step/gale_step 的后撤效果）。测试自测选了 shadow_step 和 gale_step。
  - 没有可用的闪避技能时才 `guard`：走 `GuardController.startNormal`，**不占完美防御窗口**，
    普通 60% 减伤、按伤害扣能量；持续 `guard_ticks`，冷却 `guard_cooldown`。
  - 施法中不防；防御/闪避/施法/近战通过优先级与 flags 互斥；能量回复在防御期间暂停（和玩家一致）。
- `GuardController` 新增 `canStart` 与 `startNormal`，原有 `start` 行为不变。
- 实测：对 10 点怪物攻击伤害，普通防御后为 **4.0**（不是完美窗口的 0.8），扣除能量 20，
  防御期间 Goal 保持，松开后 `isGuarding=false`。

### 9.4 保持距离（A/S 先启用）

- 新增 `EnemyAiProfile.preferred_distance` 与 `EnemySpacingGoal`：
  - 0 = 完全沿用原来的近战追击；
  - > 0 时禁用该敌人的 `EnemyMeleeGoal`，由 SpacingGoal 用原版寻路保持「偏好距离 ±1」：
    太远接近、太近背向目标的后退点、带内站定。每 10 tick 才重新下发寻路，避免目标移动时抖动。
  - 有偏好距离的敌人不再受「3 格内不能施法」下限限制，避免被贴脸（或逼到角落）时无招可用。
- 当前数据：shadow_a 4.5 格；spatial_s 9.0 格。它们各技能的射程在偏好距离都能覆盖。
- 已验证：走位决策带（接近/退开/带内/无偏好）通过；`EnemySpacingGoal` 的 canUse→start→tick→保持
  路径同步通过。没有宣称完成了真实寻路逐 tick 的位移测试。

### 9.5 回归

- `dsh selftest ai`：错误 0（射程、目标、权重随机、guard 4.0、闪避、位移闪避、走位路径）。
- `dsh enemy selftest`、`stages`、`balance`、`energy`、`guard`、`damage`、`zone`、`realm`、`buffer`
  全部通过。

### 9.6 仍未做

- 按血量/状态切换的条件招与战后自疗；当前没有治疗类技能数据，条件也只有权重 + 危险反应。
- 多目标威胁评分：防御会看到所有玩家的起手；但主动选目标仍是最近敌对玩家。
- 弹道危险扫描：本模组技能是即时命中盒，没有独立弹道；当前危险扫描覆盖的是「施法者起手」。
- 更多远程技能与异能内容（另开一批）；A/S 的走位参数是第一批数据点，仍需实际手感校准。

## 10. P2 第二批（2026-12-15）：条件招、威胁评分、受击反应

§9.6 里剩下的三件事已经落地，都没有新增扫描循环：

### 10.1 条件招

- `EnemyAiProfile.skillConditions`：`min_hp_ratio` / `max_hp_ratio` / `min_distance` /
  `max_distance` / `chance`。
- `EnemyCombatBrain.filterByConditions(definition, hpRatio, distance, candidates, random)`
  是纯函数，自测直接喂数据；过滤位置在「射程可达」之后、「费用/冷却」之前。
- 数据：`gravity_b` 的震地（血量 ≤60%、70% 概率）、`shadow_a` 的隐身（低血 + 5 格外）与束缚（3 格外）。

### 10.2 多目标威胁评分

- `EnemyThreat` 扫 24 格内所有正在起手、能伤到防守者、射程够、朝向对得上的实体
  （玩家 / NPC / 其它敌人都算），评分 `damage / (1 + ticksToImpact) / (1 + distance)`，
  取代原来的「按玩家列表顺序取最先命中」。
- 扫描按 5 tick 节流：`EnemyDefenseGoal` 每 5 tick 才扫一次，中间 tick 只处理受击反应。

### 10.3 受击反应

- `DshHostileNpcEntity.hurt` 记录最近受击 tick，暴露 `hurtWithin(ticks)`。
- 防御 Goal 在「刚挨打（≤10 tick）」时豁免一次格挡冷却；
  没有可识别起手威胁时（近战没有前摇可扫），若 5 tick 内挨过打也会立刻架一次盾。
- 风险控制：豁免只给一次并立刻把下次冷却推到 `now + 20`，不会变成「挨打即无限格挡」。

### 10.4 验收

`dsh selftest ai` 现在包含：

- 条件矩阵：满血屏蔽隐身 / 3 格上放束缚 / 低血 6 格放隐身 / 3.5 格放束缚；
- 概率抽样 400 次，命中率 0.668（期望 0.7±0.08）；
- 威胁分排序：近·快 > 近·慢 > 远·快，零伤恒为 0；
- 受击反应：受伤前 `hurtWithin=false`、受伤后 `true`。

全部并入 `dsh selftest all`；实测 `PASS=25 FAIL=0 SKIP=3`。