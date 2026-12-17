# 异能扩充 v3：矢量操作 / 原子崩坏 / 未元物质 / 心理掌握

> **v4 更新（2026-12-18）**：本文件的 §2.1「矢量操作」是 v3 的初版（A 级、7 个近战/引力技能），
> 已被 [`design/vector-rework-v4.md`](vector-rework-v4.md) **整体重做并取代**：
> 稀有度 A → **S 级**，7 个技能换成 矢量冲击 / 矢量加速 / 导向踏击 / 矢量偏移 / 矢量反射 /
> 黑翼 / 等离子体，新增反射场与偏移场的服务端机制、专属 VFX 与 4 张新贴图，并带 v3→v4 存档迁移。
> 下面 §2.1 与 §3 稀有度表中涉及矢量的行仅作 v3 历史留档；其余三系（原子崩坏 / 未元物质 /
> 心理掌握）仍以本文件为准。

日期：2026-12-17（v3）；矢量操作部分 2026-12-18 由 v4 取代
范围：在原有 9 个本源、64 个技能基础上新增 **4 个本源 × 7 个主动技能 = 28 个新技能**。
结果：**13 个可选本源、92 个技能**（解放/开发树主动节点 88 个 + 4 个基础体术），与
AcademyCraft-Reborn 的 7 大类 92 技能的体量对齐；但技能与资源体系完全按本模组自己的
能量 / 评定 / DP / 掌握度 / 六槽装填重写，**不是**把 AC 的 CP 与数值表搬过来。

![觉醒界面：13 个可选本源](ability-v3-awakening.png)
![28 个新技能图标（每行一个本源）](ability-v3-icons.png)

## 0. 参考来源（GitHub）

- 仓库：[Tctiancan/AcademyCraft-Reborn · 1.21.1port](https://github.com/Tctiancan/AcademyCraft-Reborn/tree/1.21.1port)
- 技能清单：[docs/ABILITY_SKILL_USAGE_GUIDE.md](https://github.com/Tctiancan/AcademyCraft-Reborn/blob/1.21.1port/docs/ABILITY_SKILL_USAGE_GUIDE.md)
  —— 7 个能力类别（电气掌控 16、空间移动 16、矢量操作 14、原子崩坏 10、气流操控 15、
  未元物质 7、心理掌握 9）与本模组对照。
- 类别注册：[AbilityCategories.java](https://github.com/Tctiancan/AcademyCraft-Reborn/blob/1.21.1port/src/main/java/org/academy/internal/common/ability/AbilityCategories.java)
- 技能注册：[Skills.java](https://github.com/Tctiancan/AcademyCraft-Reborn/blob/1.21.1port/src/main/java/org/academy/internal/common/ability/Skills.java)
- 技能布局/依赖：[ability-skill-layout.md](https://github.com/Tctiancan/AcademyCraft-Reborn/blob/1.21.1port/docs/ability-skill-layout.md)、
  [ability_skill_dependencies.md](https://github.com/Tctiancan/AcademyCraft-Reborn/blob/1.21.1port/docs/ability_skill_dependencies.md)

选型结论：本模组原有 **电流 ≈ 电气掌控、空间 ≈ 空间移动、气流 ≈ 气流操控**，另外 6 系
（蛮力、重力、硬化、共振、极速、暗影）是原创或旁支。缺口正是 AC 的另外 4 大类别：
**矢量操作、原子崩坏、未元物质、心理掌握**。因此本轮不重复造已有类别，而是补齐这 4 个。

## 1. 设计原则

1. **每个本源有唯一玩法重心**，不是数值换皮：
   - 矢量操作：近身爆发 + 击退/位移 + 牵引控制；
   - 原子崩坏：长射程直线电子束 + 熔穿地形；
   - 未元物质：中近距离多段/侵蚀 + 自我修补 + 暗域；
   - 心理掌握：精神伤害 + 缓慢/反胃/漂浮/黑暗等认知干扰。
2. **沿用现有资源**：能量、4 维（体魄/反应/负荷/威力）、E–S 评定、DP 开发树、掌握度、
   6 槽装填、蓄力三档、击退/上挑、命中停顿、破坏地形全部复用；不引入 CP / Overload /
   世界电网。
3. **可实现的先落地**：AC 里依赖大系统（程序图、精神接管玩家、未元物质塑形编辑器、
   持续照射方块、八只独角仙召唤）的技能，本版只取其**设计意图**，用本模组已有机制表达
   （例如精神控制 → 缓慢/漂浮/黑暗等原版减益；矢量反射 → 无敌帧 + 抗性 + 偏转主题；
   暗域 → 复用 `ShadowField`）。这些取舍在 §5 明列，不把尚未实现的效果写进技能描述。
4. **数值落在既有包络内**：新技能 E 级 14–24 伤害、30–46 能量；S 级 46–62 伤害、120–160
   能量、55–78 tick 冷却；与旧 9 系同级技能同一量级。全部 23 个伤害技能都能走蓄力三档。
5. **零侵入旧内容**：不改旧 64 个技能、旧 9 个本源的 JSON 与表现；只新增文件与新前缀映射。

## 2. 四个新本源

### 2.1 矢量操作 `dushiyineng:vector`（v3 初版 · 已被 v4 重做取代）

> ⚠ 本节只保留 v3 历史记录。现行矢量操作是 **S 级**，7 个技能与 v3 完全不同，见
> [`vector-rework-v4.md`](vector-rework-v4.md)。v3 的 7 个旧技能 id（`vector_impact` /
> `vector_repel` / `vector_charge` / `vector_field` / `vector_deflect` / `vector_overdrive` /
> `vector_collapse`）已从数据包删除，旧存档由 `core/VectorLegacyMigration` 自动迁到 v4 技能。

v3 定位（历史）：**动能与方向**。正面硬撼、把敌人推开、以敌人为支点突进，再用「矢量井」把战场聚拢。
关键词：高击退、位移、无敌帧、范围重击。视觉是白热核心 + 赤红冲击线。

| 评定 | 技能 | 形态 / 射程 | 伤害 | 能量 | 冷却 | 效果 / 定位 |
|---|---|---|---:|---:|---:|---|
| E | 矢量冲击 `vector_impact` | 扇/盒 4.2 / 100° | 16 | 30 | 12t | 起手快的正面冲击；高击退 + 缓慢 I |
| D | 斥力脉冲 `vector_repel` | 扇/盒 6.0 / 130° | 24 | 48 | 22t | 扇形斥力；击退 2.0 + 缓慢 II |
| C | 矢量突进 `vector_charge` | 扇/盒 4.2 / 110° | 22 | 42 | 22t | 向前冲刺 7.5 格并打击；8t 无敌帧 |
| B | 矢量井 `vector_field` | 扇/盒 7.0 / 90° | 0 | 0 | 20t | **开关**：范围 7 引力井，牵引/压制（`gravity_well`） |
| A | 矢量偏转 `vector_deflect` | 扇/盒 1.0 / 360° | 0 | 46 | 42t | 16t 无敌帧 + 抗性 II 3.5s |
| S | 过载冲拳 `vector_overdrive` | 扇/盒 7.0 / 360° | 58 | 140 | 58t | 360° 重击 + 2.6 格地形破坏；缓慢 III |
| S | 矢量坍缩 `vector_collapse` | 扇/盒 9.0 / 90° | 0 | 130 | 180t | **限时**：3.5s 坍缩，牵引 + 持续伤害 + 终爆（`gravity_collapse`） |

- 被动：动量掌控（伤害 +8%）/ 偏转体质（冷却 −6%）/ 惯性回路（消耗 −6%）；（v4 沿用）
- Capstone：矢量君主（伤害 +20%、冷却 −5%）/ 绝对反射（生命 +16%、回能 +12%）。（v4 沿用）

### 2.2 原子崩坏 `dushiyineng:meltdowner`（S · 酸绿 / 电子黄）

定位：**超远射程的直线电子束**，唯一能高效熔穿方块的长手炮台。近身后用「光盾」自保，
用「电子弹散射」覆盖闪避路线；S 级「解离射线」与「临界熔毁」负责清场。
视觉是电子黄绿核心 + 酸绿直线光束（并沿用 `electric` 电弧演化）。

| 评定 | 技能 | 形态 / 射程 | 伤害 | 能量 | 冷却 | 效果 / 定位 |
|---|---|---|---:|---:|---:|---|
| E | 粒机波形高速炮 `meltdown_beam` | 直线 20 / 20° | 24 | 46 | 18t | 20 格直线电子束；命中发光标记 4s |
| D | 电子弹散射 `meltdown_scatter` | 扇/盒 8.5 / 75° | 11×3 | 58 | 26t | 3 段（0/3/6t）独立命中；附加虚弱 I |
| C | 采矿光束 `meltdown_mine` | 直线 14 / 16° | 18 | 38 | 22t | 熔穿 1.6 格地形，低耗采矿/破墙 |
| B | 光盾 `meltdown_aegis` | 扇/盒 4.8 / 360° | 20 | 70 | 40t | 自身抗性 II 4s + 近身光盾脉冲 |
| A | 波形粒子炮 `meltdown_wave` | 直线 24 / 28° | 44 | 96 | 44t | 宽幅粒子炮 + 2.0 格地形破坏；弱化 II |
| S | 解离射线 `meltdown_disintegrate` | 直线 26 / 22° | 58 | 135 | 62t | 26 格解离射线 + 凋零 3s + 2.2 格破坏 |
| S | 临界熔毁 `meltdown_burst` | 扇/盒 8.0 / 360° | 62 | 160 | 78t | 360° 大爆炸 + 3.0 格地形坑；发光 |

- 被动：电子回路（伤害 +8%）/ 冷却液回路（冷却 −6%）/ 聚束透镜（消耗 −6%）；
- Capstone：粒机炮台（伤害 +20%、冷却 −6%）/ 裁决之光（能量上限 +15%、回能 +10%）。

### 2.3 未元物质 `dushiyineng:darkmatter`（B · 品红 / 紫）

定位：**不属于此世的物质**——锐利切割、长枪穿刺、物质绽放与自我修补。它不靠爆发，
靠「切割 → 耗血 → 修补」的循环与范围地形侵蚀立足；A 级「照射」与 S 级「六翼崩落」
负责把敌人拖入自己的节奏。视觉是品红核心 + 紫黑余烬。

| 评定 | 技能 | 形态 / 射程 | 伤害 | 能量 | 冷却 | 效果 / 定位 |
|---|---|---|---:|---:|---:|---|
| E | 未元物质切割 `darkmatter_edge` | 扇/盒 5.2 / 105° | 18 | 30 | 12t | 近距斜斩；附加虚弱 I |
| D | 未元物质枪刺 `darkmatter_shard` | 直线 14 / 18° | 20 | 40 | 20t | 14 格细长枪刺；附加发光 |
| C | 未元物质绽放 `darkmatter_bloom` | 扇/盒 6.2 / 150° | 27 | 55 | 28t | 扇形绽放 + 1.8 格地形破坏；缓慢 II |
| B | 未元物质修补 `darkmatter_mend` | 自身 | 0 | 55 | 70t | 自身再生 II 4.5s；无伤害、无蓄力 |
| A | 未元物质照射 `darkmatter_ray` | 直线 18 / 26° | 16×3 | 88 | 42t | 3 段（0/3/6t）凋零照射 |
| S | 六翼崩落 `darkmatter_six_wings` | 竖面 5.5 / 120° | 46 | 120 | 55t | 跃起 4.5 格下砸 + 2.4 格破坏；击飞 + 缓慢 II |
| S | 未元物质·蚀界 `darkmatter_domain` | 扇/盒 8.0 / 90° | 0 | 0 | 20t | **开关**：范围 8 蚀界，持续黑暗 + 缓慢（`shadow_field`） |

- 被动：物质重铸（伤害 +8%）/ 自我修补（回能 +12%）/ 不定形（冷却 −6%）；
- Capstone：六翼真身（伤害 +20%、冷却 −5%）/ 无尽物质（生命 +16%、消耗 −8%）。

### 2.4 心理掌握 `dushiyineng:mentalout`（A · 长春花蓝 / 冷白）

定位：**认知干扰与精神伤害**。伤害不是最高，但能控制敌方节奏：缓慢、反胃、漂浮（浮空
窗口）、黑暗（近身失明）。适合先手开团、打断突进和为队友创造命中。
（本模组不做玩家接管 / NPC 附身：那会与 PvP 公平性、AI 和现有网络模型冲突。）
视觉是冷白核心 + 长春花蓝弧线。

| 评定 | 技能 | 形态 / 射程 | 伤害 | 能量 | 冷却 | 效果 / 定位 |
|---|---|---|---:|---:|---:|---|
| E | 心灵探针 `mental_probe` | 直线 16 / 22° | 14 | 30 | 14t | 16 格探针；附加虚弱 I |
| D | 威压低语 `mental_dread` | 扇/盒 6.0 / 100° | 18 | 40 | 22t | 近距威压；缓慢 II |
| C | 呆然自失 `mental_stupor` | 扇/盒 5.5 / 90° | 12 | 55 | 32t | 5.5 格扇面；缓慢 III 5s |
| B | 感官扭曲 `mental_vertigo` | 扇/盒 6.5 / 120° | 20 | 64 | 34t | 6.5 格扇面；反胃 II 5s |
| A | 提线木偶 `mental_puppet` | 扇/盒 6.2 / 80° | 24 | 80 | 42t | 窄扇；漂浮 II 3s，制造浮空窗口 |
| S | 心智崩坏 `mental_shatter` | 直线 18 / 28° | 46 | 135 | 55t | 18 格线性精神冲击；凋零 4s |
| S | 全知镇压 `mental_requiem` | 横面 7.0 / 180° | 34 | 150 | 65t | 7 格 180° 横扫；黑暗 7s + 强击退 |

- 被动：读心（伤害 +8%）/ 平静水面（消耗 −6%）/ 意志力（冷却 −6%）；
- Capstone：绝对心理（伤害 +20%、回能 +10%）/ 蜂巢女王（冷却 −12%、能量上限 +10%）。

## 3. 获取、枚举与稀有度权重

觉醒候选现在由 13 个可选本源组成（排序：先稀有度，再 id）：

| 稀有度 | 权重（档位概率） | 本源（v4 起） | 单本源概率 |
|---|---:|---|---:|
| E | 40（40%） | 蛮力、硬化 | 20% |
| D | 25（25%） | 气流 | 25% |
| C | 16（16%） | 电流、共振者 | 8% |
| B | 10（10%） | 暗影行者、未元物质 | 5% |
| A | 6（6%） | 重力使、心理掌握（v4 起矢量操作已升至 S） | 3% |
| S | 3（3%） | 空间使、极速者、原子崩坏、**矢量操作** | 0.75% |

（`AbilityTable.random()` 是「先按稀有度权重抽档位，再在档位池里等概率抽本源」，
档位权重合计 100，所以档位概率就是 weight/100 —— v3 初稿表里的「单源基础概率」把
档位概率再按本源数均摊时算错了，已更正。6000 次实测 `e=2420 d=1467 c=961 b=574 a=392 s=186`
与档位概率一致；v4 矢量操作升 S 后档位概率不变，只是 S 池从 3 个本源变成 4 个。）

获取路径与旧本源完全一致：

- 觉醒 `/dsh awaken <id>` 或觉醒界面选择 → `ensureInitialized` 自动学会起始（E）技能并送初始 DP；
- 评定 D/C/B/A/S 时在能力开发树（J）用 DP 点出新主动；
- 3 个被动 + 2 个 Capstone 走既有 `DevelopmentTree` 结构（`passive:` / `capstone:` 节点）；
- 6 槽装填与轮盘（G）选择；伤害技能均可长按 R 蓄力三档。

## 4. 实现的系统接入

### 4.1 数据与内容

- `data/dushiyineng/ability/{vector,meltdowner,darkmatter,mentalout}.json`；
- `data/dushiyineng/skill/*.json` 新增 28 个（每个 1 起始 + D/C/B/A 各 1 + S 各 2）；
- `assets/dushiyineng/textures/gui/skill/*.png` 新增 28 个 16×16 图标（`tools/skill_icons_v3.py`）；
- `assets/dushiyineng/player_animations/` 新增 28 个专属释放动作 + 4 个蓄力姿态；
- `lang/zh_cn.json`、`lang/en_us.json` 新增 4 个本源名与 28 个技能名；
- `tools/ability_pack_v3.py` 是上述内容的可重复生成脚本（幂等）。

### 4.2 代码

- `SkillAnimationCatalog`：新增 `CHARGE_VECTOR/MELTDOWNER/DARKMATTER/MENTALOUT`，按前缀
  `vector_ / meltdown_ / darkmatter_ / mental_` 映射；13 种蓄力姿态（体术 + 12 系）。
- `DevelopmentTree`：4 组各 3 被动 + 2 Capstone 注册；其余节点由能力 JSON 自动生成。
- `SkillFx`：新增 `VECTOR / MELTDOWNER / DARKMATTER / MENTALOUT` 四个表现家族（枚举追加在
  末尾，旧 ordinal 0–9 不变），音色分别复用速度/电流/暗影/共振音高变体。
- `client.vfx.SkillFxLibrary`：新增 4 套 `Palette`（核心 / 强调 / 尘 / 线），
  `palette(style)` 新增 10–13 分支；命中实体粒子按新家族分支；`electric` 电弧标记对
  原子崩坏同样开启（电子束走电弧管线）。
- `SelfTestCommands.skillTest`：覆盖门槛更新为 **本源≥13 / 主动节点≥88 / 技能≥92 /
  可蓄力≥70 / 蓄力姿态≥13**，并在日志中打印实际数字。
- 未改任何既有技能 JSON 与旧本源；未改网络包结构（`SkillFxPayload.style` 原本就是
  VarInt，新增值无需新协议）。

### 4.3 玩法边界（有意不做 / 本版替代）

| AC 能力 | 本版处理 |
|---|---|
| 矢量反射 / 过滤网 / 白翼黑翼白金翼 | 用「矢量偏转」（无敌帧+抗性）、「矢量突进」与高击退、强击飞表达；不做弹道反射实体。 |
| 原子崩坏自动巡航 / 持续维持 85 格射束 | 用 20–26 格直线/宽幅炮与 3 段命中模拟；不做锁定炮台与无限引导。 |
| 未元物质塑形编辑器 / 八只独角仙 / 六翼飞行 | 用切割/枪刺/绽放/修补/照射/跃起六翼崩落/蚀界表达；不做创造式塑形、召唤物与飞行形态。 |
| 心理掌握接管玩家 / 精密操作程序图 / 目标误认 / 心智破坏剥离免疫 | 用精神伤害 + 缓慢/反胃/漂浮/黑暗/凋零的减益链表达；不做玩家控制、AI 改写或程序编排。 |
| CP、Overload、发电网络、设备等级 | 不引入；继续使用本模组能量、4 维、评定、DP 与掌握度。 |

这些是 v3.0 的内容边界；如后续要做「专属机制 v4」，优先顺序建议：
矢量反射（`SkillBehavior` 级伤害拦截）→ 原子崩坏持续炮台（引导状态机）→ 未元物质塑形/召唤
→ 心理掌握的 NPC 控制（先在非玩家生物上做）。

## 5. 验收与实机

- `gradlew build`：`BUILD SUCCESSFUL`（含资源打包）。
- `/dsh selftest skill`：`本源=13 主动节点=88 技能=92 蓄力覆盖=70 蓄力姿态=13 种 错误=0`。
- `/dsh selftest ability`：`abilitytest 完成`；6000 次分布正常；旧内容检查保持通过。
- 觉醒界面：13 个选项全部显示（2 列 × 7 行，含新的未元物质 / 心理掌握 / 矢量操作 / 原子崩坏）；
- 实机（`ability-v3-test` 世界）：
  - 原子崩坏：`/dsh loadout 5 dushiyineng:meltdown_beam` → 长按 R：绿白电子束 + 酸绿命中光 + HUD `CAST`；
  - 矢量操作：`vector_impact` 命中冲击环（赤白）；`vector_field` 施放/收回不崩溃；
  - 未元物质：`darkmatter_edge` 起手与品红命中；`darkmatter` 名称/图标在 HUD 与树中正确；
  - 心理掌握：`mental_probe` 施放与长春花蓝 VFX、名称 `心灵探针` 正确；
  - 四个本源的起始技能均可经开发树自动学会并装填；无资源 / 动作 / VFX 报错。
- 测试世界 `ability-v3-test` 已删除，客户端已关闭；用户世界未动。
- 本地验收截图（gitignore）：`.screenshots/ability-v3/`；图标验收拼图：`design/ability-v3-icons.png`。

## 6. 新文件与改动

新增：

- `tools/ability_pack_v3.py`、`tools/skill_icons_v3.py`；
- `data/dushiyineng/ability/{vector,meltdowner,darkmatter,mentalout}.json`；
- 28 个 `data/dushiyineng/skill/<new>.json`、28 个图标 PNG、28 + 4 个动画 JSON；
- `design/ability-expansion-v3.md`、`design/ability-v3-awakening.png`、`design/ability-v3-icons.png`。

修改：

- `src/main/java/com/dushiyineng/combat/SkillFx.java`
- `src/main/java/com/dushiyineng/combat/SkillAnimationCatalog.java`
- `src/main/java/com/dushiyineng/core/DevelopmentTree.java`
- `src/main/java/com/dushiyineng/command/SelfTestCommands.java`
- `src/client/java/com/dushiyineng/client/vfx/SkillFxLibrary.java`
- `assets/dushiyineng/lang/zh_cn.json`、`en_us.json`

未改：旧 9 个本源 / 64 个技能、网络包字段、服务端战斗判定、
城市 / HUD / UI / 装备 / 任务 / 存档结构。
