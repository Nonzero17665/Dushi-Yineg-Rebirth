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
| Lv3 | `vector_deviation` | 矢量偏移 | 开关 / 半径 8 / 0 伤 / 冷 20t / 每 tick 抽 0.5 能量 | **减速场**：场内生物持续缓慢 II + 虚弱 I + 挖掘疲劳 II（34t 刷新、10t 一次），投射物每 tick 保留 12% 速度 |
| Lv4 | `vector_reflection` | 矢量反射 | 开关 / 半径 6.5 / 0 伤 / 冷 24t / 每 tick 抽 0.9 能量 | **反射场**：拦截来袭伤害并 85% 反弹（上限 120）、把飞入场内的投射物掉头改主、每 5 tick 过滤一次负面状态（过滤网） |
| Lv5 | `black_wing` | 黑翼 | 环 10 / 360° / 伤 30×2（hit_ticks 0、3）/ 耗 120 / 冷 60t / 击退 2.0 / 上挑 1.05 / hitstop 3 / 破坏 r2.2 / 8+6+14t | **黑翼展开 + 360° 两段翼斩**：两扇 12 片炭黑羽刃撑开，随后 20 片羽刃沿径向甩出；短暂压暗 + 暗红分级 |
| Lv5 | `plasma_generation` | 等离子体 | 环 12 / 360° / 伤 78 / 耗 150 / 冷 85t / 击退 1.8 / 上挑 1.3 / hitstop 4 / 破坏 r3.0 / 12+4+16t | **蓄能等离子爆炸**：12 tick 聚集（光球从光点长到 2.9 格 + 16 道电离丝 + 4 道绕核电弧），出手时 2.1 倍半径光球爆开 + 三重环 + 12 道电弧 + 全屏白闪 / 泛光 / 蓝紫分级 |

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
