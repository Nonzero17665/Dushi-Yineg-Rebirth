# 矢量操作 v4：一方通行式重做（A → S 级）

日期：2026-12-18
范围：`dushiyineng:vector` 一个本源的整体重做 —— 稀有度、7 个主动技能、两张常驻矢量场
（反射 / 偏移）、专属 VFX 与 4 张贴图、存档迁移、文档与生成脚本。
其它 12 个本源、既有 85 个技能、网络包字段、城市 / HUD / 装备 / 任务系统未动。

## 0. 为什么重做

v3 的矢量操作（`design/ability-expansion-v3.md` §2.1）是临时赶出来的：

- 7 个技能是「近身拳击 + 击退 + 引力井 / 坍缩」，把矢量操作做成了**又一个蛮力 / 重力**，
  没有一方通行最标志性的**矢量反射**；A 级稀有度也与「学园都市仅 7 名 Level 5」的设定不符。
- 客户端 `SkillFxLibrary` 里**没有任何 vector 专属分支**：起手 / 出手 / 命中全都落进家族
  通用（一圈白环 + 几粒火星 + 一套由 id 哈希决定的通用符文），再加 `fx=vector` 的赤红调色。
  实机截图（v3）看起来和任意一个近战本源几乎没有区别。
- 「矢量井 / 矢量坍缩」只是把重力使的 `gravity_well / gravity_collapse` 和 VFX 的
  `gravityField()` 原样复用了一遍，与矢量操作的原作定位无关。
- 实机复现：旧 `vector_deflect` 出手后画面会出现**紫黑色块状贴图**（旧通用符文 / 系列特效
  路径与矢量家族 palette 的叠加问题）。v4 把矢量家族整体从通用管线拆出来独立绘制后，该
  现象不再出现；所有旧 vector 技能文件也已删除。

## 1. 参考（GitHub）

参考对象是 AcademyCraft-Reborn 的 1.21.1 移植分支 `Tctiancan/AcademyCraft-Reborn@1.21.1port`：

- 技能清单：[docs/ABILITY_SKILL_USAGE_GUIDE.md — 矢量操作](https://github.com/Tctiancan/AcademyCraft-Reborn/blob/1.21.1port/docs/ABILITY_SKILL_USAGE_GUIDE.md)
  —— 14 个技能：矢量冲击、矢量加速、动能加持、导向踏击、矢量偏移、矢量反射、过滤网、
  风暴之翼、血流逆流、黑翼、白翼、白金翼、跨越深渊、等离子体。
- 技能源码（`src/main/java/org/academy/internal/common/ability/accelerator/skills/...`）：
  `lv1/VectorAccel.java`、`lv1/VectorBlast.java`、`lv3/VectorDeviation.java`、
  `lv4/VectorReflection.java`；反射的支撑逻辑在 `accelerator/reflection/`（`VectorReflectionRuntime`、
  `VectorDefenseProficiency`、`compat/VectorRedirectExecutor` 等）。
- 表现：[docs/vfx/ability_update/README.md](https://github.com/Tctiancan/AcademyCraft-Reborn/blob/1.21.1port/docs/vfx/ability_update/README.md)
  —— 矢量冲击 2026-09-19 重做为**白灰色云雾漏斗 / 风眼**（`cloud_vortex`，`eye_ratio=0.38`，
  第一人称透明度 ×0.22，不再用螺旋线 / 音爆环）；以及 `vfxgraph/vector_blast.json`、
  `black_wings*.json`、`plasma_cannon_*.json`，贴图 `plasma.png`、`tornado_ring.png`、
  `starfield.png` 等。

可借的是**机制与观感语言**（反射 / 偏移两张场、长距矢量炮、黑翼、等离子体、风眼云雾漏斗），
不是把 AC 的 CP / 熟练度 / 程序图搬过来；本模组依旧使用自己的能量池、DP 开发树、六槽装填、
蓄力三档与命中停顿。数值全部按本模组既有包络重新标定。

## 2. 稀有度：A → S

`data/dushiyineng/ability/vector.json`：`"rarity": "a"` → `"rarity": "s"`。

`AbilityTable.random()` 的抽取方式是「先按稀有度权重抽档位，再在该档位池里等概率抽本源」，
所以稀有度档位的概率只由 `AbilityRarity.weight()` 决定（E40 / D25 / C16 / B10 / A6 / S3）：

| 稀有度 | 档位概率 | 本源 | 单本源概率 |
|---|---:|---|---:|
| E | 40% | 蛮力、硬化 | 20% |
| D | 25% | 气流 | 25% |
| C | 16% | 电流、共振者 | 8% |
| B | 10% | 暗影行者、未元物质 | 5% |
| A | 6% | 重力使、心理掌握 | 3% |
| S | 3% | 空间使、极速者、原子崩坏、**矢量操作** | 0.75% |

`/dsh selftest ability` 6000 次实测：`e=2420 d=1467 c=961 b=574 a=392 s=186`（档位概率不变；
矢量操作从 A 池 3% 变成 S 池 0.75%）。S 级池从 3 个本源变为 4 个。

## 3. 七个技能

结构沿用本模组「1 起始 + 每档 1 个 + S 档 2 个」的 7 技能树；技能 id / 中文名尽量取 AC 原名，
选的是 AC 14 个里**最适合即时战斗、能在这套动作 / 命中 / 破坏系统上做到高保真**的 7 个：

| 评定 | 技能 id | 名称 | 形态 / 数值 | 定位 |
|---|---|---|---|---|
| 起始 | `vector_blast` | 矢量冲击 | 直线 24 / 伤 26 / 耗 36 / 冷 16t / 击退 1.55 / 上挑 .22 / hitstop 2 / 4+3+8t | **24 格矢量炮**：沿视线的直线冲击（AC 原版为 64 格），命中挂缓慢 I。白灰云雾漏斗 + 风眼 + 赤白轴线 |
| Lv1 | `vector_accel` | 矢量加速 | 盒 6 / 90° / 伤 22 / 耗 40 / 冷 20t / 冲刺 8 格（speed 1.4，起手） / iframe 10 / 4+2+8t | **蓄力矢量冲刺**：向前高速突进并打击路径上的敌人；收招快，可接其它技能 |
| Lv2 | `dir_strike` | 导向踏击 | 环 8.5 / 360° / 伤 26 / 耗 46 / 冷 24t / 击退 1.45 / 上挑 .5 / 破坏 r1.5 圆柱（硬度 2.4） / 5+2+10t | **贴地环形动能冲击**：把力灌进地面，三圈错峰外扩的冲击环 + 龟裂 + 尘墙 |
| Lv3 | `vector_deviation` | 矢量偏移 | 开关 / 半径 8 / 0 伤 / 冷 8t / 每 tick 抽 0.5 能量 | **偏移场**：场内生物持续缓慢 II + 虚弱 I + 挖掘疲劳 II（34t 刷新、10t 一次）；朝自己飞来的投射物被**折射 60° 侧上方**并改认施术者为主人（速度 ×1.2），其余路过投射物压到 12% 速度（v4.1） |
| Lv4 | `vector_reflection` | 矢量反射 | 开关 / **半径 4.0**（v4.2）/ 0 伤 / 冷 8t / 每 tick 抽 0.9 能量 | **反射场**：拦截身边（≤ 场半径 +1.0 格）的来袭伤害并 85% 反弹（上限 120）、把飞入场内的投射物掉头改主、每 5 tick 过滤一次负面状态（过滤网）；与偏移场互斥（v4.1） |
| Lv5 | `black_wing` | 黑翼 | 环 10 / 360° / 伤 30×2（hit_ticks 0、3）/ 耗 120 / 冷 60t / 击退 2.0 / 上挑 1.05 / hitstop 3 / 破坏 r2.2 / 8+6+14t | **黑翼展开 + 360° 两段翼斩**：两扇 12 片炭黑羽刃撑开，随后 20 片羽刃沿径向甩出；短暂压暗 + 暗红分级 |
| Lv5 | `plasma_generation` | 等离子体 | 瞄准 32 / 伤 78 / 耗 150 / 冷 85t / 击退 1.8 / 上挑 1.3 / hitstop 4 / 破坏 r3.0 / **4+2+16t**（v4.2，蓄力在 ChargeController 的按住 R 阶段） | **按住 R 蓄力时头顶聚能 → 松手扔出去 → 落点爆炸**：蓄力期间（`PlasmaChargeFx`）在头顶前 4 / 上 11 格把核心养到 5.0 格；松手 4 tick 后向视线选定位置（32 格内实体 / 方块命中点）扔出核心，1.5 格/tick 飞行；落点 10 格范围爆炸 + 三重环 + 12 道电弧 + 全屏白闪 / 泛光 / 蓝紫分级（详见 §9 / §10） |

- 5 个伤害技能都能长按 R 走三档蓄力（伤害 / 消耗 / 击退 / 上挑 / 射程按档位放大）；蓄力姿态统一
  `charge_vector`（侧身沉肩、掌心向前）。
- 被动 / Capstone 沿用原矢量树（动量掌控 / 偏转体质 / 惯性回路；矢量君主 / 绝对反射）。
- 原 v3 的 7 个旧技能（`vector_impact / vector_repel / vector_charge / vector_field /
  vector_deflect / vector_overdrive / vector_collapse`）连同图标、动作、语言键全部删除。

### 3.1 与 AC 14 个技能的取舍

| AC 技能 | 本版 | 说明 |
|---|---|---|
| 矢量冲击 `vector_blast` | ✅ 起始技能 | 24 格直线（AC 64 格），风眼云雾漏斗的观感按 AC 2026-09 重做版 |
| 矢量加速 `vector_accel` | ✅ Lv1 | 起手冲刺；AC 的「蓄力越久越快」由本模组蓄力三档的伤害 / 消耗 / 射程放大承载 |
| 导向踏击 `dir_strike` | ✅ Lv2 | 环形 8.5 格冲击 + 地形破坏 |
| 矢量偏移 `vector_deviation` | ✅ Lv3 | 开关型减速场：缓慢 / 虚弱 / 挖掘疲劳 + 投射物减速 |
| 矢量反射 `vector_reflection` | ✅ Lv4 | 开关型反射场：伤害反弹 + 投射物掉头 + 负面状态过滤 |
| 过滤网 `reflection_filter` | ◑ 并入反射 | 没有做白 / 黑名单 UI；反射场开着时持续过滤身上的**负面**状态（正面状态不受影响） |
| 黑翼 `black_wing` | ✅ Lv5 | AC 是「飞行 + 32 格扇形横扫」的开关形态；本版做成 360° 两段翼斩爆发（见 §3.2） |
| 等离子体 `plasma_generation` | ✅ Lv5 | AC 需蓄力 ≥3 秒再对瞄准点炸；本版是 12 tick 聚能后大范围爆炸，蓄力三档放大范围 / 伤害 |
| 白翼 / 白金翼 | — | 与黑翼同类的翼形态，7 个槽位装不下；留作后续 v4.1（数据里已预留 wing 配色） |
| 风暴之翼 `storm_wing` | — | 飞行形态需要独立的飞行控制 / 反重力 / 落地保护，本轮不做半吊子版 |
| 动能加持 `kinetic_energy_applied` | — | 开关型普攻强化会牵动整个普攻 / 武器数值管线，本轮不动 |
| 血流逆流 `bloodflow_reverse` | — | 「最大生命百分比 + 真实伤害」需要引入新的伤害类型与治疗上限逻辑，超出本轮 |
| 跨越深渊 `crossing_the_abyss` | — | 同上（压低治疗上限 / 三次免死处决） |

**为什么黑翼不做飞行**：本模组没有飞行权限 / 着陆保护 / 空中输入同步这一整套基础设施，
硬塞一个「会飞的开关」既容易把玩家摔死，也会绕过城市的区域管制。v4 把黑翼做成
**一次性爆发式的翼形态**：12 片羽刃从背后撑开（起手 8 tick）+ 两段 360° 翼斩（60 点总伤害 +
大范围破坏 + 强击飞），既保留「黑翼」最识别的剪影与压迫感，又不引入新的持续状态。

## 4. 新服务端机制：`combat/VectorFieldService`

两张场都是**开关型**：起手沿用 `SkillCaster.startSegment` 的扣费 / 冷却 / 动作 / 音效 / HUD
状态；按技能 id 触发（与空间系 `spatial_swap` / `spatial_domain` 的写法一致，不新增
`SkillType` 字段，保持旧技能 JSON 与协议零改动）。每 tick 在 `Dushiyineng` 的 `END_SERVER_TICK`
里推进，玩家掉线 / 死亡 / 维度切换即清。

### 4.1 矢量偏移（`vector_deviation`）

- 半径 = 技能 `range`（8.0，夹在 3–16）。每 tick 抽 0.5 能量，抽干自动关闭；开场需 ≥10 能量。
- 半径内 `FactionService.canHarm` 的生物：每 10 tick 刷新一次缓慢 II（34t）+ 虚弱 I（34t）+
  挖掘疲劳 II（34t，`ambient=true, visible=false, showIcon=true`）；非玩家每 tick 还把水平速度
  ×0.55 拖住（`hurtMarked` 同步）。
- 半径内不属于施术者的投射物：每 tick 速度 ×0.12（近乎悬停）。
- 视觉：`FIELD` 事件（`phase=2` 开场 / `1` 脉冲 / `0` 收场），由 `VectorFx.fieldDeviation()` 绘制。

### 4.2 矢量反射（`vector_reflection`）

- 半径 = 6.5。每 tick 抽 0.9 能量。
- **伤害拦截**：`ServerLivingEntityEvents.ALLOW_DAMAGE`（与闪避 / 格挡同一条入口）——
  - 只对 `ServerPlayer` 且反射场开着的玩家生效；`amount <= 0` 放行，`bypasses_invulnerability`
    （虚空 / `/kill`）不吃反射（否则永久免死）；自己打自己放行。
  - `attacker = source.getEntity() ?? source.getDirectEntity()`；若为活着的 `LivingEntity`：
    以 `DshDamageTypes.vectorReflect(level, player, 被弹回的投射物?)` 对 attacker 造成
    `min(amount × 0.85, 120)` 点伤害，并给 attacker 一个 0.55 的水平推力 + 0.22 上挑。
  - 返回 `false` 取消原伤害 → 不扣血、不打断施法、不触发受击反馈。
  - 反射伤害用独立伤害类型 `dushiyineng:vector_reflect`（`damage_type/vector_reflect.json`，
    已加入 `bypasses_cooldown` / `no_anger` / `no_knockback` / `pierces_grade_defense` 标签），
    并带 `ThreadLocal` 重入保护：两位玩家都开反射也不会无限乒乓。
  - 反射触发会广播 `SkillFxPayload.REFLECT = 10`（`position` 反射点、`dx/dy/dz` 弹回方向、
    `power` 伤害量），客户端在来袭者身上炸开晶格闪光 + 反冲环 + 一条回弹光带。
- **投射物掉头**：每 tick 扫描半径 6.5 + 0.75 内的所有 `Projectile`（箭、三叉戟、烈焰弹、
  恶魂火球、潜影贝子弹…凡是继承 `Projectile` 的）：`setOwner(施术者)` +
  `setDeltaMovement(v × -1)` + `hasImpulse=true`。改主之后这一箭打中谁就记谁的账
  （包括原射手）。每 tick 最多 12 个，防箭雨卡顿。**每 tick 扫描**（不是每 5 tick）——
  箭 3 格/tick，5 tick 看一次就穿过去了。
- **过滤网**：每 5 tick 遍历自身 `MobEffectInstance`，`MobEffectCategory.HARMFUL` 的全部
  `removeEffect`（中毒 / 凋零 / 缓慢 / 虚弱 / 失明 / 反胃 / 漂浮 …）；正面状态不动。
- 视觉：`FIELD` 事件由 `VectorFx.fieldReflection()` 绘制「面向镜头的六边晶格罩」+ 贴地环 +
  球壳；`REFLECT` 事件由 `VectorFx.reflect()` 绘制。
- 平衡取舍：0 伤、0 冷却进入开关，靠**每 tick 0.9 能量**约束——1000 能量的满配玩家约
  55 秒。反射本身不额外扣能量。

## 5. 专属 VFX：`client/vfx/VectorFx.java` + 4 张新贴图

`SkillFxLibrary.play()` 在开头分流：`VectorFx.handles(payload)` 为真（`style == VECTOR` 或
`kind == REFLECT`）时**整段交给 `VectorFx`**，不再走家族通用 / 个人符文 / 屏效等旧管线。
其它 12 个本源完全不受影响。

### 5.1 新贴图（`tools/vfx_vector_v4.py` 生成，`assets/dushiyineng/textures/vfx/`）

| 文件 | 尺寸 | 用途 |
|---|---|---|
| `plasma_core.png` | 512×512 | 等离子体：白热核心 → 冰蓝 → 紫的电离光球 + 4 个频率的放射丝 |
| `vector_wing.png` | 256×128 | 黑翼羽刃：炭黑羽片 + 赤红羽缘 + 白热羽脊（非叠加，带透明度） |
| `vector_funnel.png` | 512×512 | 矢量冲击的云雾风眼：4 层同心云环 + 3 组螺旋风带，中心挖空（风眼） |
| `vector_lattice.png` | 512×512 | 矢量反射阵：外圈双导轨 + 环带六边蜂窝晶格 + 6 个导体节点 |

### 5.2 每个技能的配方（`VectorFx`）

- **共同**：`Ev` 调色变体（黑翼 = 炭黑尘 / 赤红；等离子 = 白热 / 冰蓝 / 紫；其余 = 白热 / 赤红）。
- `vector_blast`：
  - 起手：掌心三圈朝前收束环 + 聚合光 + 6 条向心线。
  - 出手：贯穿 24 格的双层矢量轴线（赤红外层 + 白热芯）；沿射线 11 圈从小到大拉出锥形漏斗；
    4 层 `vector_funnel` 风眼贴图按 1 tick 间隔依次撑开并旋转（从 1.9 格到 6.75 格）；13 条
    速度线 + 3 团烟 + 两端爆闪；镜头震 + 轻闪 + `ScreenImpactFx`。
  - 命中：晶格感的同心反冲环（白 + 赤）+ 星芒 + 火花 + 柔光。
- `vector_accel`：
  - 起手：背后 8 条被扯断的残线 + 身前收束准星环 + 胸口聚光。
  - 出手：身后 3 道并行拖尾 + 16 条掠过速度线 + 落点扩环 / 反向细环 + 碎石 + 红橙分级 +
    `SpatialWarpFx` 扭曲 + bloom。
  - **第一人称补偿**：冲刺时玩家在飞，身后的拖尾全在镜头后面 → 另给前方 12 条迎面速度线、
    前方 3.4 格扩环 + 两道交叉的矢量斩线；`ScreenGradeFx` 红橙 0.14 / 7t。
- `dir_strike`：贴地三圈错峰（0/1/2t）外扩环（白热 / 赤红 / 亮线）+ 暗裂（70t）+ 赤红裂（14t）+
  24 片尘墙 + 碎石 + 烟 + 16 尘点 + 星芒 + 上冲火花；`ScreenImpactFx` 0.30 / 4t、
  `ScreenHitFrameFx` 0.32 / 3t、`ScreenFlash` 0.12 / 3t、bloom 0.14 / 5t、震屏 0.85。
- `vector_deviation`：开场 / 收场 / 每 4 tick 脉冲三层；脉冲 = 边界环（半径 0.97→0.90R，旋转）+
  内层细环 + `SphereShellFx(RING)` 球壳 + 5 条向心光带；开场 / 收场各有一圈大环 + 爆闪。
- `vector_reflection`：常驻每 4 tick 的六边晶格罩（面向镜头、随 `gameTime` 旋转、0.30 透明度的
  `vector_lattice`，尺寸 1.45R→1.85R）+ 贴地边界环 + 球壳；开场晶格从 0.6→1.9R 撑大并闪；
  收场反向收缩；每次 `REFLECT` 在来袭者身上炸开晶格（0.35→1.9×scale），加反冲环、星芒、
  0.35 格光带与 7 颗火星。
- `black_wing`：
  - 起手 8 tick：两扇 × 6 片 `vector_wing` 羽刃，从背后左右**错峰 1/2/3 tick** 撑开（roll 角
    0.30→1.45 rad，尺寸 1.05→2.6 格）；脚下黑红大环 + 反收细环 + 5 团黑雾 + 8 颗赤火屑；
    红色分级（0.34, 0.03, 0.08）+ 震屏。
  - 出手（hit_ticks 0 / 3 两次）：20 片 `vector_wing` 沿径向甩出 + 三圈冲击环（0.80→R 的
    赤红粗环、1t 后的 0.38 反色环、2t 后的面镜头细环）+ 10 团黑雾 + 暗裂纹 + 16 尘墙 + 14 碎石 +
    14 火屑 + 受控爆闪；`ScreenHitFrameFx` 0.55 / 4t、`ScreenImpactFx` 0.36 / 4t、
    红色 `ScreenGradeFx` 0.24 / 14t（vignette 0.80）、`ScreenFlash` 0.16 / 4t、bloom 0.20 / 8t、
    震屏 1.15 / 16t。
  - 命中：5 片黑羽劈入 + 赤红面镜头环 + 赤红爆闪 + 火屑 / 火花 + `ScreenHitFrameFx` 0.42 / 3t。
- `plasma_generation`：
  - 起手 12 tick：头顶 `plasma_core` 由 0.20 格长到 2.9 格并旋转；4 圈环绕收束环（白蓝 / 紫交替）；
    16 条向心电离丝；4 道 `BoltFx` 电弧；脚下一圈 3 格蓝环 + 尘点；蓝紫分级 + bloom + 轻震。
  - 出手：`plasma_core` 1.8→2.1R 主球 + 0.8→1.05R 紫蓝副球同时爆开；`glow` 1.6→1.7R；
    `flash` 1.2→1.25R（封顶 8 格，白热）；三重冲击环（1.2R 白热粗环 / 1t 后 1.1R 冰蓝 /
    2t 后 1.0R 紫面镜头环）；12 道从核心向外炸开的电弧；暗裂 + 26 尘墙 + 24 碎石 + 6 烟 +
    18 尘点；`ScreenHitFrameFx` 0.62 / 4t、`ScreenImpactFx` 0.38 / 4t、`ScreenFlash` 0.22 / 4t、
    `ScreenBloomFx` 0.36 / 14t、蓝紫 `ScreenGradeFx` 0.22 / 14t、震屏 1.5 / 20t。
  - 命中：小号 `plasma_core`（0.6→3.0×scale）+ 白环 + 白闪 + 3 道短电弧 + 火花 +
    `ScreenHitFrameFx` 0.48 / 3t。
- 共用的 `CRATER`（破坏坑位）由 `VectorFx.crater()` 重画：暗裂 120t + 赤红裂 16t + 尘环 +
  14 碎石 + 10 尘点 + 4 烟 + 震屏（不再走通用 crater 的橘红火色）。

> 关于旧版紫黑块：旧的 `vector_deflect` 等技能没有专属配方，落进 `SkillFxLibrary` 的通用
> 「签名符文 / 系列特效」路径，实机截图里会出现**紫黑块状贴图**。v4 把整个矢量家族
> （`style == VECTOR` 的全部 CAST/STRIKE/BURST/HIT/CRATER/FIELD 事件，以及新 `REFLECT`）
> 在 `SkillFxLibrary.play()` 入口就分流到 `VectorFx`，不再经过那条通用管线；v4 实机截图中
> 已不再出现紫黑块（验收见 §8）。

## 6. 存档迁移：`core/VectorLegacyMigration`

旧存档里已学会的 v3 矢量技能 / 已点亮的主动节点 / 装填槽 / 掌握度按「同档位一一对应」搬家：

| v3（A 级） | → v4（S 级） | 档位 |
|---|---|---|
| `vector_impact` 矢量冲击 | `vector_blast` 矢量冲击 | 起始 → 起始 |
| `vector_repel` 斥力脉冲 | `vector_accel` 矢量加速 | D → D |
| `vector_charge` 矢量突进 | `dir_strike` 导向踏击 | C → C |
| `vector_field` 矢量井 | `vector_deviation` 矢量偏移 | B → B |
| `vector_deflect` 矢量偏转 | `vector_reflection` 矢量反射 | A → A |
| `vector_overdrive` 过载冲拳 | `black_wing` 黑翼 | S → S |
| `vector_collapse` 矢量坍缩 | `plasma_generation` 等离子体 | S → S |

- 调用点：`Dushiyineng` 的 `ServerPlayConnectionEvents.JOIN`，**在 `LoadoutService.sync` 之前**
  （`sync` 会 `pruneUnknown` 清掉悬空技能 id，迁移必须先跑）。
- 同时迁移：`LoadoutState.known`、6 个装填槽、`DevelopmentState.learned` 的 `active:<技能>`
  节点、`AbilityState.mastery` 的键（新增 `AbilityState.renameMastery(from, to)`）。
- 幂等：对已经是新 id 的存档无操作；不扣 DP（新旧树每个档位的节点成本一致）；对非矢量本源
  的玩家也会执行（重置觉醒后保留的已学技能也不丢）。
- 实机验证：v3 测试存档（7 个旧技能全学）上线后日志出现
  `[vector] Player681 的矢量操作旧技能已迁移到 v4（7）`，HUD/技能树/装填槽全部换成新技能。

## 7. 文件清单

**新增**

- `src/main/java/com/dushiyineng/combat/VectorFieldService.java` — 反射 / 偏移两张场
- `src/main/java/com/dushiyineng/core/VectorLegacyMigration.java` — v3→v4 存档迁移
- `src/client/java/com/dushiyineng/client/vfx/VectorFx.java` — 全部矢量专属 VFX
- `src/main/resources/data/dushiyineng/damage_type/vector_reflect.json`
- `assets/dushiyineng/textures/vfx/{plasma_core,vector_wing,vector_funnel,vector_lattice}.png`
- `design/vector-rework-v4.md`（本文）
- `tools/ability_pack_v4.py`、`tools/vfx_vector_v4.py`
- 7 个 `data/dushiyineng/skill/*.json`、7 个图标、7 个释放动作（由 `ability_pack_v4.py` 生成）

**修改**

- `data/dushiyineng/ability/vector.json`（rarity s + 新 7 技能）
- `assets/dushiyineng/lang/{zh_cn,en_us}.json`（删 7 旧键、加 7 新名）
- `Dushiyineng.java` — 注册 `VectorFieldService.init/tickLevel/forget`，JOIN 里调用迁移
- `SkillCaster.java` — 按 id 触发 `VectorFieldService.toggleDeviation/toggleReflection`
- `SkillFxBroadcast.java` — `reflect(...)` 出口；`DshNetworking.SkillFxPayload.REFLECT = 10`
- `DshDamageTypes.java` — `VECTOR_REFLECT` 伤害类型 + `vectorReflect(...)`
- `AbilityState.java` — `renameMastery(from, to)`
- `SkillAnimationCatalog.java` — `dir_strike` / `black_wing` / `plasma_generation` 归入 `charge_vector`
- `client/vfx/SkillFxLibrary.java` — `play()` 入口分流到 `VectorFx`；`Ev` / `Palette` 与
  共用辅助方法改为包内可见
- `client/vfx/VfxTextures.java` — 4 个新贴图常量
- `assets/.../tags/damage_type/*` — `vector_reflect` 进 4 个标签
- `tools/ability_pack_v3.py` — 移除 vector 段，避免重跑把 v4 回退（其余三系仍由它生成）
- `README.md`、`design/ability-expansion-v3.md` — 文案与索引更新

**未改**：其它 12 个本源与 85 个技能、网络包字段结构（只新增一个 kind 常量）、
城市 / HUD / 装备 / 任务 / 数值面板 / `SkillType` 字段。

## 8. 验收记录（2026-12-18）

![矢量操作 v4 实机联系表](vector-v4-showcase.png)

（六格：矢量冲击 / 导向踏击 / 矢量偏移 / 矢量反射 / 黑翼 / 等离子体；原始单帧见
`.screenshots/vector-v4/`。旧版紫黑块截图留档为 `00-old-purple-bug.png`。）

### 8.1 构建与静态自测

| 项 | 结果 |
|---|---|
| `gradlew build` | `BUILD SUCCESSFUL`（jar 内含 4 张新贴图 / 7 个新图标 / 7 个新动作） |
| `/dsh selftest skill` | `本源=13 主动节点=88 技能=92 蓄力覆盖=71 蓄力姿态=13 种 错误=0` → 通过 |
| `/dsh selftest content` | `技能=92 有伤=71 射程>9=19 覆盖形状={FORWARD_BOX=68, HORIZONTAL_PLANE=4, VERTICAL_PLANE=5, LINE=15} 两招远程的本源=9 有中距的本源=12 结构错误=0 结论=通过` |
| `/dsh selftest ability` | `表=19 随机6000次 e=2420 d=1467 c=961 b=574 a=392 s=186`（S 池 4 个） |
| 客户端日志 | 无 ERROR / Exception / `Failed to load texture` / `[vfx] 写顶点失败` |

### 8.2 存档迁移（实机）

v3 测试存档（7 个旧矢量技能全部已学、旧主动节点已亮、装填槽 02 是 `vector_charge`）上线：

```
[vector] Player681 的矢量操作旧技能已迁移到 v4（7）
```

- HUD「ACTIVE SKILL」立即显示 `导向踏击`（旧 `vector_charge` → 新 `dir_strike`），槽位 02/06 保留；
- `/dsh dev learn active:<7 个新 id>` 全部返回 `ALREADY_LEARNED`（7 个节点都已点亮）；
- 技能树 / 装填 / 掌握度随迁移更新；旧 id 无残留（`LoadoutService.sync` 的 `pruneUnknown` 无删漏）。

### 8.3 矢量反射（实机，`/dsh cast dushiyineng:vector_reflection` 开 → 关闭）

| 测试 | 结果 |
|---|---|
| 能量消耗 | 1000 → 955.0（2.5s，0.9/tick）；再切一次关闭后 452.8 → 452.8（1.2s 稳定，已停扣） |
| 近战反射（铁傀儡 30 点） | 玩家 HP 210 → **210**（`/damage` 回执「对象免疫指定的伤害类型」＝被 `ALLOW_DAMAGE` 取消）；铁傀儡 100 → **74.5**（30×0.85） |
| 僵尸 20 点 | 玩家 210 → 210；僵尸 20 → **0**（17 点反射击杀，并记「怪物猎人」进度：归属反射施术者） |
| 箭矢反射 | 箭 `Motion` +1.5 → **-1.455**（掉头）；`Owner` 由空变为玩家 UUID；玩家 210 → **210** |
| 过滤网 | 反射场开 → `/effect give @s minecraft:poison 10 0` → `active_effects` 为空（已被滤掉） |
| 重入保护 | 反射类型 `dushiyineng:vector_reflect` 不再被反射（`IN_REFLECT` + 类型双保险） |

### 8.4 矢量偏移（实机，`/dsh cast dushiyineng:vector_deviation`）

| 测试 | 结果 |
|---|---|
| 能量 | 每 tick 0.5 抽能；切回关闭后能量稳定 |
| 场内僵尸 | `active_effects` = `slowness` amplifier 1（缓慢 II）+ `mining_fatigue` amplifier 1（挖掘疲劳 II）+ `weakness` amplifier 0（虚弱 I），duration 28（34t 刷新 / 10t 一次） |
| 场内箭矢 | `Motion` 1.5 → **3.5e-5**（几乎悬停） |
| 玩家 HP | 210 → 210（场本身无伤害） |

### 8.5 VFX 实机（`/dshvfx slow 6` + `/dsh cast`，每技能前重置石台）

- 7 个技能均触发专属配方（逐帧联系表 `build/v4e-sheet.png`、精简单帧 `.screenshots/vector-v4/`）：
  矢量冲击的 24 格同心矢量环 / 云雾风眼；矢量加速在 **正常速度** 下可见迎面速度线 + 前方扩环
  （慢放时冲刺先于特效推进，属验收台慢放与位移技能的时序现象，实机不受影响）；导向踏击的
  三圈地面环 + 龟裂；矢量偏移的红白边界环 + 球壳 + 向心线；矢量反射的六边晶格罩；黑翼的两扇
  羽刃展开 + 羽刃风暴；等离子体的聚能光球 + 白蓝爆炸 + 电弧。
- **旧版紫黑块不再出现**：v4 的 7 个技能在慢放/正常速度、第一/第三人称下均无紫黑块状贴图；
  矢量家族不再进入旧的通用签名 / 系列特效管线（见 §5.2 注）。

### 8.6 清理

- 测试用 `run/saves/vector-test`（`新的世界` 的副本）已删除；未改用户世界 `新的世界`。
- 验收后关闭 `runClient`；`build/` 下的临时截图 / 脚本不纳入提交。

## 9. v4.1 追补：按「学园都市项目」再对齐（2026-12-18 第二轮反馈）

第二轮用户反馈：

> 当前技能效果和学园都市项目不符合，例如矢量偏移和矢量反射这两个开关型技能，
> 还有电浆炮是蓄力在上空在扔出去

对照 AcademyCraft-Reborn 源码（`VectorDeviation.java`、`VectorReflection.java`、
`VectorReflectionClientRuntime.java`、`GlowCircleRenderer.java`、`PlasmaGeneration.java`、
`Plasma.java`、`PlasmaVfxClient.java`、`PlasmaChargeVisuals.java`）后改了三处。

### 9.1 等离子体：头顶蓄能 3 秒 → 扔向视线目标 → 落点爆炸

AC 的 `PlasmaGeneration`：蓄力时在**头顶上空**（`chargeFocus` = 前方 6 格 / 上方 31 格）
聚出 `Plasma` 核心；蓄力完成向**视线选定的位置**发射（目标 = 视线 128 格内的实体 / 方块
命中点 / 射程尽头，飞行 2.5 格/tick）；抵达后在那里爆炸，伤害半径 = stage×5、伤害 =
stage×50、地形破坏 = stage×2.5。

v4.0 的做法（不符）：12 tick 蓄能后在**自己脚下** 360° 炸开 —— 没有「蓄力在上空」，
也不是「扔出去」。v4.1 改为：

| 项 | v4.0 | v4.1 |
|---|---|---|
| `windup / impact_window / recovery` | 12 / 4 / 16 | **60 / 2 / 14**（总 3.8s，其中 3s 聚能） |
| `range` | 12（近身范围） | **32**（瞄准射线长度） |
| 爆炸中心 | 施术者脚下 | **视线目标点**（32+rangeBonus 格内实体 / 方块命中点 / 尽头） |
| 伤害半径 | `range`≈12 | **10**（`PlasmaStrike.EXPLOSION_RADIUS`） |
| 飞行 | 无 | 从头顶核心到目标，1.5 格/tick（`TRAVEL_SPEED`）；`travelTicks = clamp(round(dist/1.5), 3, 60)` |
| 破坏 | 自身 `destruction` at caster | 同一 `destruction`（r3.0 / 硬度 3.2 / 球）但挖在**落点** |
| 伤害 | 78 | 78 × 蓄力档（NONE 1.0 / MINOR 1.6 / MAJOR 2.4）× 既有面板倍率；10 格内 `canHarm` 目标；施术者不吃自己的爆炸 |

新增 `combat/PlasmaStrike.java`：

- `focusOf(caster)` = `caster.position() + 水平视线×4 + (0, 11, 0)`（AC 是前 6 / 上 31；
  按本模组 32 格射程与城市空间收近，客户端 `VectorFx.plasmaFocus()` 用同一组常量）。
- `launch(...)`：`pickTarget` 先对本射线附近 `canHarm` 的活体做 ray-AABB（inflate 0.35）取最近，
  否则 `level.clip(COLLIDER)` 取方块命中点（+0.15 法线偏移），再否则射程尽头。记 `Shot`
  （`travelTicks` / `explodeTick`），广播 `PLASMA_SHOT`，播发射音。
- `tickLevel(level)`（在 `Dushiyineng` 的 `END_SERVER_TICK` 里）：到 `explodeTick` → `explode`：
  - `SkillFxBroadcast.plasmaBoom(...)`、`SoundEvents.GENERIC_EXPLODE`（音量 2.6）；
  - 10 格内 `canHarm` 活体：`DshDamageTypes.skillImpact` 伤害 → `HitStop.punch`（击退/上挑/
    命中停顿，按档位倍率）→ `SkillFxBroadcast.hit`；`FactionService.canHarm` + 球形距离二次精筛；
  - `Craters.carve(level, center, destruction)` + `crater` 事件（在落点）。
- `clear()` 挂在 `ServerLifecycleEvents.SERVER_STOPPED`。

`SkillCaster.ImpactBehavior.onImpactTick` 最前面按 id 分流 `PlasmaStrike.SKILL`：命中帧调用
`launch(...)`（带 `type.damage() × context.damageMultiplier()` 与击退/上挑倍率、`rangeBonus`），
**不再**走 `SkillHitbox` 的 360° 近身判定、`strike` 事件、通用 destruction —— 等离子只从落点
结算一次。

协议（`DshNetworking.SkillFxPayload`，只加常量、不改结构）：

- `PLASMA_SHOT = 11`：`position` = 聚能核心起点，`dx/dy/dz` = **目标点绝对坐标**（同换位事件写法），
  `windup` = 飞行 tick 数。
- `PLASMA_BOOM = 12`：`position` = 爆炸中心，`radius` = 10，`power` = 伤害量。
- 出口：`SkillFxBroadcast.plasmaShot / plasmaBoom`。

客户端 `VectorFx`：

- `castPlasma`（`windup=60`）：在 focus 画**头顶聚能** —— `plasma_core` 0.28→5.2 格 + 5 圈围绕
  核心的收束环（冰蓝 / 紫交替）+ 20 条向心电离丝 + 6 道电弧 + 3 条从胸口连到核心的能量通道
  光带 + 6 束从地面升起的能量柱 + 脚下扩环 + 尘点；`w-6` 时再预爆一层 4.6→8 格的光。
  蓝紫分级 / 轻震全程。
- `plasmaShot` → 新 `PlasmaShotFx`：沿 start→target 匀速插值、镜头朝向、缓慢旋转的
  `plasma_core` 光球（3.2→6 格）+ 外紫蓝 / 内白热双层轨迹光带 + 5 道预约时刻的小电弧 +
  起点推出环 / 爆闪 / 柔光 + 轻 bloom。
- `plasmaBoom`：原 `burstPlasma` 的实现搬到落点（中心 = 事件 `center`）：`plasma_core`
  1.8→2.1R 主球 + 0.8→1.05R 紫蓝副球 + glow + flash + 三重冲击环 + 12 道向外电弧 + 暗裂 +
  尘墙 + 碎石 + 烟 + 尘点 + `ScreenHitFrameFx` 0.62 / `ScreenImpactFx` 0.38 / `ScreenFlash` 0.22 /
  `ScreenBloomFx` 0.36 / 蓝紫分级 0.22 / 震屏 1.5。
- `hit`（每个被炸到的目标）沿用原来的 plasma 命中配方（小号 `plasma_core` + 白环 + 3 道电弧）。
- 蓄力三档仍按 `SkillCaster` 的既有倍率乘伤害（`/dsh cast` 是 NONE 档；长按 R 松手 = 档位）。

### 9.2 矢量反射 / 矢量偏移：回到 AC 的「安静开关场 + 触发式折射环」

v4.0 的问题：把两张开关场做成了很醒目的**常驻六边晶格球罩 / 多层大环 + 球壳** —— AC 里没有
这种常驻大特效。AC 的开关场平时几乎不可见，只在**反射 / 折射发生的那一瞬间**在触发点弹出一枚
屏幕空间的 **distortion ring**（`GlowCircle` → `DISTORTION_RING`，`LIFE_TICKS=10`、半径约 3.3 格、
带屏幕折射）+ 音效；另外：

- 两张场**互斥**：`VectorReflection` 开启时会 `VectorDeviation.Server.forceDeactivate(player)`，
  `VectorDeviation` 的事件里也检查 `canMaintainLinearReflectionLease`；
- **矢量偏移**对来袭投射物是**折射**：`VectorDeviation.refractedDirection(view, incoming)` =
  `view×cos60° + tangent×sin60°` 再归一化、竖直分量夹 0～0.5；然后 `setOwner(player)`、
  `setPos(玩家中心 + 折射方向×(宽+0.5))`、速度 `max(speed,1.5)×1.2`（不是简单减速）；
- 反射：`ALLOW_DAMAGE` 拦截 / 85% 反弹 / 投射物掉头 / 过滤负面状态（v4.0 已做）。

v4.1 改动：

**服务端 `VectorFieldService`**

- 互斥：`toggleDeviation` 开时关掉已开的反射场（并发 `FIELD phase=0` 收场事件 + 收场音）；
  `toggleReflection` 开时同样关掉已开的偏移场。
- 偏移场投射物：朝施术者飞来的（`velocity·toOwner > 0`）→ `refractProjectile`：AC 同款
  `refractedDirection(owner.getLookAngle(), velocity)`、`setOwner(owner)`、
  `setPos(chest + out×(max(bbWidth,0.75)+0.6))`、`setDeltaMovement(out×max(speed,1.5)×1.2)`；
  广播 `REFLECT` 事件（复用折射环客户端配方）+ 音效（2 tick 节流）。不朝施术者飞来的路过
  投射物仍压到 12% 速度（近乎悬停）。生物 缓慢 II / 虚弱 I / 挖掘疲劳 II 不变。
- 反射场逻辑不变（拦截伤害 85% 反弹上限 120、`vector_reflect` 类型 + 重入保护、投射物掉头
  改主、每 5 tick 过滤负面状态、每 tick 扫投射物）。

**客户端 `VectorFx`**

- **删掉**常驻六边晶格球罩、大球壳、向心线、大爆光芒（`VfxTextures.VECTOR_LATTICE` 不再被
  任何配方使用 —— 贴图保留备用）。
- `field(...)` 改成 AC 风的「安静场」：
  - 开启（phase 2）：一圈很薄的红/白边界 0.5→R 推开（厚 0.16）+ 反向细环 + 顺滑环 + 小 flash；
    `SpatialWarpFx.trigger(0.16, 5)`（屏幕径向折射 = AC 的 distortion ring 观感）+ 轻震。
  - 持续（phase 1，每 4 tick）：只剩一圈极淡边界（alpha 0.22、厚 0.055、缓慢旋转）+ 内层细环
    （alpha 0.14）+ 一层几乎看不见的球壳（厚 0.06、亮度 0.2 左右）。不抢镜、不刷屏。
  - 关闭（phase 0）：边界往回收 + 收场 flash + `SpatialWarpFx.trigger(0.10, 4)`。
- `reflect(...)`（反射 / 折射触发）：去晶格闪光，改为「两层朝向来袭点的折射环（白 0.15→1.65×scale，
    1 tick 后反向细赤环 1.25×scale→0.12）+ 星芒 + 回弹光带 + 6 火星 + 柔光」+ 
  `SpatialWarpFx.trigger(0.16~0.30, 5)` + `ScreenFlash` 0.055 + 轻震。
- 起手 `cast` 的 `vector_reflection`：去身前晶格，改为 2 圈收束环 + 柔光。
- 起手 `cast` 的 `vector_deviation`：沿用原 3 圈收束环 + 柔光。

**HUD 开关状态**

- 新增 `client/state/ClientVectorFieldState`（`Set<ResourceLocation>`）：`VectorFx.field` 收到
  `FIELD phase=2` → 置 ON，`phase=0` → 置 OFF，`phase=1` 不动（修复了第一版把脉冲误当 OFF 的
  问题）；`SkillFxEngine.clear()`（断线 / 切世界）清空。
- `HudRenderer`：ACTIVE SKILL 面板右上标签新增 **`FIELD ON`**（青色呼吸）—— 选中的技能是
  `vector_deviation` / `vector_reflection` 且场开着时显示，关掉或换到别的技能即回 `READY`。
- 冷却：`vector_deviation` 20→**8**、`vector_reflection` 24→**8**（总时长 11 tick + 8 = 19 tick，
  开关切换跟手，不会被旧冷却卡住）。

### 9.3 随动

- `tools/ability_pack_v4.py`：plasma 改为 `w=60 / i=2 / r=14 / range=32 / pose=gather`；
  偏移 / 反射 `cooldown=8`；重新生成技能 JSON / 动作（`plasma_generation` 动作 3.8s）/
  lang（不变）/ 图标（不变）。
- `PlasmaStrike` 的 focus / 速度常量与 `VectorFx.plasmaFocus` 同值：前 4 / 上 11 / 1.5 格每 tick。
- 未改：`SkillType` 字段、`SkillLegacyMigration` 映射（技能 id 未变）、其它 12 本源。

### 9.4 验证（2026-12-18 第二轮）

> 注：本轮按用户要求「测试交给用户」，不再追加实机验收循环；以下为改完后跑过的快速核对。

| 项 | 结果 |
|---|---|
| `gradlew build` | BUILD SUCCESSFUL |
| 迁移（新拷贝的 v3 旧存档上线） | `[vector] Player628 的矢量操作旧技能已迁移到 v4（7）` |
| 偏移场折射 | 箭 `Motion` `(1.5, 0, 0)` → **`(-0.617, -0.0995, 1.653)`**（绕视线约 60° 偏到 +z 侧上方）；`Owner` 变为玩家 UUID；玩家 HP 210→210 |
| 偏移场 debuff | 场内僵尸 `active_effects` = slowness amp1 / mining_fatigue amp1 / weakness amp0，duration 34 |
| 反射场能量 | 1000 → 980.2（开启后 1s）；1.5s 后 980.2 → 953.2（27 = 0.9×30 tick，确认反射场开着） |
| 反射场 HUD | 选中 `vector_reflection` 且场开着 → 面板右上显示 **`FIELD ON`**（`.screenshots/vector-v4/10-field-on-hud.png`） |
| 等离子体 | `/dsh cast plasma_generation`：60 tick 头顶聚能（`plasma-02..06-charge.png`）；随后发射、落点爆炸；目标铁傀儡被清掉（伤害 > 100，含面板倍率），**施术者 HP 210→210**、落点留下爆坑（`plasma-08..11`）；无 ERROR / Exception / `[vfx]` 日志 |
| 互斥 | 偏移场开着时施放反射 → 能量抽取速率从 0.5/tick 变为 0.9/tick（偏移已关、反射已开），无报错 |

**未做的验证**：按用户要求停止继续实机循环；`vector_reflection` 的伤害反弹 / 投射物掉头 /
过滤阴性状态在 v4.0 已验证（本轮逻辑未改），偏移场折射与 HUD 已在上表核对。若数值或手感需要
再调，参数集中在：`VectorFieldService` 顶部常量、`PlasmaStrike` 顶部常量、`VectorFx` 的配色与
尺寸、`tools/ability_pack_v4.py` 的技能表。

## 10. v4.2 追补：等离子体并入标准蓄力体系；矢量反射范围收小（2026-12-18 第三轮反馈）

反馈：

> 当前等离子体怎么不是跟当前系统一套的蓄力体系？而且矢量反射的范围太大

### 10.1 等离子体：改用「按住 R 蓄力三档」的标准体系

v4.1 错在：把 3 秒聚能塞进技能自己的 `windup`（60 tick）。那是松手之后的「前摇」，
玩家按 R 的时候走的是标准的 `ChargeController` 蓄力条，松手后却又要被冻住 3 秒 ——
等于在既有蓄力体系外又造了第二套蓄力。v4.2 改回一套：

| 项 | v4.1 | v4.2 |
|---|---|---|
| `windup / impact_window / recovery` | 60 / 2 / 14（3.8s 特殊「蓄力」） | **4 / 2 / 16**（总 22t = 1.1s，普通出手前摇） |
| 蓄力 | 技能自己的 windup | **`ChargeController`（按住 R）**：HUD 的 `CHARGE LV.0/I/II/MAX` 条、`charge_vector` 蓄力架势、蓄力音效；`StageStats.chargeTicks(profile)`（默认 40t=2s）满蓄；松手按 `ChargeTier` 给伤害 / 消耗 / 击退倍率（1.0 / 1.6 / 2.4） |
| 头顶聚能 | windup 期间由 `castPlasma` 一次画完 | **蓄力期间**由新 `PlasmaChargeFx` 逐 tick 养出来，大小跟 `ClientChargeState.ratio()` 走 |

- 新增 `client/vfx/PlasmaChargeFx.java`（`SkillFxEngine.tick` 里每特效 tick 调用）：当
  `ClientChargeState.charging()` 且当前选中技能是 `plasma_generation` 时，在 `focusOf(player)`
  （前 4 / 上 11 格，与 `PlasmaStrike.focusOf` 同公式）持续生成：
  - 核心 `plasma_core` 0.9 → 5.0 格（随蓄力比例长大，每 tick 续一颗 4 tick 寿命的光球重叠生长）
    + `soft_glow` 光晕；
  - 每 2 tick：收束环（冰蓝 / 紫交替，越蓄越快）、2 条向心电离丝、2 束地面升起的能量柱、
    脚下随蓄力张开的聚能环；
  - 每 3 tick：绕核电弧；每 6 tick：身体 → 核心的通道光带。
  - 只画本地玩家（蓄力条本来就是本地状态）；其他玩家照常看到 `charge_vector` 架势，松手后的
    发射（`PLASMA_SHOT`）与落点爆炸（`PLASMA_BOOM`）仍是 64 格内全体广播。
- 松手后：`ChargeController.release` → `castCharged(tier)` → `SkillCaster` 开 windup=4 →
  `castPlasma(ev, 4)` 重写为短促「收束 + 出手」（3.4→5.0 核心亮起 + 3 圈收束环 + 8 条向心丝 +
  1 条通道光带 + 柔光 / 轻 bloom / 震屏）→ 4 tick 后命中帧 `PlasmaStrike.launch` 照旧把核心扔向
  视线目标（32 格内）→ 落点 10 格爆炸。
- 数值没动：伤害 78 × 档位（NONE 1.0 / MINOR 1.6 / MAJOR 2.4；`/dsh cast` 是 NONE）、消耗 150 ×
  档位（1.0 / 1.2 / 1.5）、冷却 85t、射程 32、落点爆炸半径 10、破坏 3.0。
- `plasma_generation` 动作改为 `pose=explode`、1.1s（与 22t 对齐）；蓄力阶段播的是既有
  `charge_vector` 架势（`SkillAnimationCatalog.chargeStance` 原本就把 plasma 归到 `CHARGE_VECTOR`）。
- 快速核对（CUA 按住 R 2.1s 松手）：HUD 显示 **`CHARGE LV.MAX` / `RELEASE R`**、蓄力条在涨，
  松手后 0.2s 内在落点炸开（`v42-03-hold21.png` / `v42-05-release2.png`）；激光炮轨迹与落点
  爆炸同 v4.1。

### 10.2 矢量反射范围：6.5 → 4.0，并给「反弹伤害」加距离闸门

- `vector_reflection` 的 `range` **6.5 → 4.0**（`tools/ability_pack_v4.py` 重新生成 skill JSON）。
  `VectorFieldService.radiusOf()` 取的就是这个值 → 场半径 4.0；`VectorFx.field` 的边界环 / 球壳 /
  脉冲环、以及投射物掉头扫描半径（`radius + 0.75 = 4.75`）全部跟着缩到 4.0。
- `VectorFieldService.allowDamage` 新增距离闸门：**只有攻击者距施术者 ≤ 场半径 + 1.0 格
  （= 5.0 格、给实体碰撞宽留的余量）才反弹伤害**；更远的近战/施法来源不在场内 → 正常吃伤害
  （以前是不管多远都反弹）。远处射来的箭矢仍会在飞进场边界时由投射物扫描掉头改主，不受此闸门影响。
- 其它不变：开关型、冷却 8t、每 tick 抽 0.9 能量、85% 反弹上限 120、`vector_reflect` 类型 +
  重入保护、每 5 tick 过滤负面状态、与矢量偏移互斥、HUD `FIELD ON`。
- 对照参考：AC 的反射「distortion ring」约 3.3 格半径 —— 4.0 的场半径与它同一档。
