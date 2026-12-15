# 参考拆解：DragonMineZ 的「表现」与「数值平衡」是怎么做出来的

> 结论先行：人家强的不是「特效多」「数字大」，而是三件事：
> 1. **所有数值都是可调的表**，而且每条强项都绑了代价与上限；
> 2. **表现在状态上，不只在命中那一下**：一套形态视觉参数包 + 持续存在的 3D 光环 + 关键时刻的屏幕后期；
> 3. **数值可感知**：战力、光环大小、HUD 都在持续把「你变强了」画出来。
>
> 本文件是方法论拆解。参考仓库是 GPL-3.0：可以读架构、读公式，不要把代码或资产复制进自己的项目。

## 0. 参考对象

| 项目 | 版本/加载器 | 为什么选它 |
|---|---|---|
| [DragonMineZ/dragonminez](https://github.com/DragonMineZ/dragonminez) | Forge 1.20.1，GPL-3.0，约 1467 个 Java 文件，仍在维护 | 目前开源最完整、系统最成体系的龙珠模组：属性、形态、技能、成长、战斗、后期、HUD 都有可读实现 |
| [Goudacraft/dbc-dev](https://github.com/Goudacraft/dbc-dev) | 1.7.10，「Dragon Block C」反编译源码 | 只做交叉验证（老牌 DBC 的数值直觉），不作为主参考 |

拆解用的源码只读放在 `E:\MC MOD Creat\_refs\dragonminez`（不在本项目目录内）。另外几个同题材项目（Dragon Block: Tenkaichi、Saiyan Ascension、Ultimate Destiny）也可以看，但它们的完成度和可参考的数值体系都不如 DragonMineZ，这里不展开。

---

## 1. 数值平衡：他们具体怎么做

### 1.1 所有数值外置，并且带版本号

不是「代码里写死常量」，而是多份 JSON 配置，每一项都带 `configVersion`（当前 2.2.0）：

- `previousConfigs/combat.json`：资源、格挡、闪避、击退、蓄力、击飞、连招……170+ 个键（含嵌套）
- `previousConfigs/races/<种族>/stats.json`：8 个职业的 6 维基础值、6 维成长系数、回复系数、被动
- `previousConfigs/races/<种族>/forms/*.json`：每个形态 70+ 个字段（数值 + 外观）
- `previousConfigs/skills.json` / `techniques.json`：技能学习成本（按等级逐档）、技能类型倍率与上限
- `previousConfigs/training.json`：训练小游戏（节奏/控制/记忆/精准/重力）的难度曲线与奖励系数
- `previousConfigs/general-server.json`：TP 来源、反刷衰减、难度/组队缩放、重力、时间屋倍率

**要抄的不是这些数字，是「这样做」**：改平衡 = 改 JSON，不重编；配置有版本，升级时能迁移；改过的旧键有 `@RemovedConfigKeys` 之类的迁移标记。

### 1.2 属性 → 战斗模型：不是一条线

6 个属性：STR（近战）、SKP（打击/连招）、RES（防御体力）、VIT（生命）、PWR（气/能量伤害）、ENE（能量）。

- 8 个职业各自有**属性换算系数**（Saiyan 的 8 类见 [stats.json](https://github.com/DragonMineZ/dragonminez/blob/main/src/main/resources/data/dragonminez/previousConfigs/races/saiyan/stats.json)）：
  warrior 的 STR×1.4、VIT×1.8；berserker 的 STR×1.7、VIT×3.0；spiritualist 的 PWR×1.9、ENE×3.7……
  同一颗属性点，对不同职业值多少钱不同。
- 伤害按来源分三条：
  - 近战 = `STR × 职业系数`
  - 打击 = `SKP × 职业系数 + 0.25 × STR × 职业系数`
  - 气功 = `PWR × 职业系数`
  - 三条都要再乘 `出力(0~100%)`，见下
- 生命、能量、体力上限分别由 VIT、ENE、RES 换算；三种资源的**每 5 秒回复量**也由属性 + 职业系数 + 附魔 + 冥想技能等共同决定。
- VIT 的生命换算与 DEF 的固定防御部分使用**曲线换算**（knee=16000/20000），不是纯线性：前段每点给的少、到 knee 之后给满，配合同样弯曲的 TP 成本，控制「前期堆防收益过高」。

**战力（BP）**是一个展示数值，公式见 [StatsData.getBattlePowerExact](https://github.com/DragonMineZ/dragonminez/blob/main/src/main/java/com/dragonminez/common/stats/StatsData.java)：

```
BP = 1200 × (rawPower / 100)^1.2 × (出力 / 100)
rawPower = STR·系数 + SKP·系数 + RES·系数 + PWR·系数  + 0.5 × (VIT·系数 + ENE·系数)
```

> 学的是思路：**输出看什么属性、生存看什么属性、成长曲线弯在哪里**，都有明确说法；并且给玩家一个可感知的综合数（战力）来读自己的强度。

### 1.3 他们的核心旋钮：出力（powerRelease，0~100%）

- 上限 = 50 + 5 × 潜力解放技能等级；玩家可随时压低。
- 出力同时乘：**近战/打击/气功伤害、防御、移速、战力 BP、形态维持消耗**。
- 这是「训练/切磋/潜行/在普通人面前收手」的公共旋钮，也是一个稳定器：高强度形态可以用低出力省资源，也可以全开换强度。

这套设计放在学园都市题材里很容易本土化：**能力出力限制器**——在管制区/学校/平民区必须压低输出，压低后伤害、评定判定、通缉暴露都下降。后面 P2 会再提。

### 1.4 防御不是「一个数」，是一份分层预算

伤害进 `calculatePostMitigationDamage`（同文件）后依次经过：

| 层 | 规则 | 参考值 |
|---|---|---|
| 固定吸收 | 防御的「固定部分」最多吸收本次伤害的 82% | `flatMitigationMaxAbsorbFraction = 0.82` |
| 破防 | 破防时防御先乘 0.34（衰退 66%） | `defenseDecayOnGuardBreak = 0.66` |
| 基础减伤 | `defense / (k + defense)`，受软上限/硬上限约束，总封顶 88% | `baseDamageReductionCap = 0.88` |
| 附魔减伤 | 保护附魔按 K=20 折算，且总减伤封顶 93% | `enchantmentDamageReductionCap = 0.93` |
| 自适应减伤 | 看「本次伤害 / 对方固定防御」的比值：比值 1.0 时给 35%，到 14 倍时归零，最多 65% | `adaptativeMitigationParityValue=0.35`、`ZeroRatio=14`、`Cap=0.65` |
| 极端差距 | 固定防御 ≥ 本次伤害 × 2.5 时，直接取消这次伤害事件 | `cancelDamageMitigationThreshold = 2.5` |

同一份 `combat.json` 里还有一整组「手感护栏」：格挡减伤上限 65%、招架窗口 150ms、完美闪避 200ms、基于速度/战力比的速度闪避（10% 基础，PVP 最高 35% / PVE 最高 50%）、破盾硬直 60 tick、每次受击消耗 `0.083 ×` 近战伤害的体力、攻击命中后 60 tick 全局冷却等。

**要学的**：
- 防御每一层都有上限，所以「堆防 = 无敌」不可能；
- 有**相对关系**（你的防御 vs 这一下的伤害），所以「越级打」和「同阶打」的体感不同；
- 强项都配代价（格挡扣体力、闪避有窗口、破防掉 66% 防御）。

### 1.5 技能费用是从「这招打出多少」推出来的

气功类技能不写死费用，而是 `KiAttackData.getCalculatedCost`：

```
cost = max(5, (damageDone × 0.5 + 体积×5 + 速度×5 + 穿甲×0.2)
                × 类型倍率 × 用途倍率 × 配置倍率 × 附加效果 × 超载倍率 / 2)
```

其中 `damageDone` 用的是「刨掉形态加成的基础气伤 × 这招的伤害倍率」。

**这解决了一个核心问题**：玩家变强之后，技能伤害涨了，费用也跟着涨，不会出现「费用还是 50、池子已经 1000，技能全白送」。而且体积、速度、穿甲这些「技能形状」也计价，所以强招贵得有道理。

同时它的视觉尺寸也随 PWR 做对数缩放（`sizePowerFloor=100 → sizePowerCeiling=1000000`，`log` 插值）：数值变成看得见的体积。

### 1.6 形态 = 一组数值参数 + 一组代价 + 熟练度 + 解锁门槛

每个形态在 JSON 里同时定义这些字段（见 [supersaiyan.json](https://github.com/DragonMineZ/dragonminez/blob/main/src/main/resources/data/dragonminez/previousConfigs/races/saiyan/forms/supersaiyan.json)）：

```
strMultiplier / skpMultiplier / pwrMultiplier / defMultiplier / vitMultiplier / eneMultiplier / speedMultiplier
energyDrain / staminaDrain / healthDrain / staminaDrainMultiplier
attackSpeed
masteryPerHitDealt / masteryPerHitReceived / passiveMasteryEveryFiveSeconds / maxMastery
maxStatsMultiplier / maxCostMultiplier / stackOnMastery / instantTransformOnMastery
unlockOnSkillLevel / levelRequisite / sagaRequisite / formRequisite
incompatibleWith / shareMasteryWith / shareMasteryMultiplier
formStackable / stackDrainMultiplier
auraType/auraColor/aura3DStyle…（外观，见第二节）
```

**同一条成长阶梯**（Glind 超形态，数值是 STR/SKP/PWR 倍率 / 防御倍率 / 能量消耗）：

| 阶 | 倍率 | 防御 | drain |
|---|---|---|---|
| 1 | 1.75 | 1.425 | 0.106 |
| 2 | 2.25 | 1.9375 | 0.24 |
| 3 | 2.85 | 2.3625 | 0.371 |
| 4 | 3.45 | 2.725 | 0.446 |
| 5 | 4.9 | 3.6875 | 0.62 |

**不是所有形态都只看倍率**：

- 赛亚人 SSJ：1.6（drain 0.101）→ SSJ2：2.45（0.25）→ SSJ3：3.3（0.618）；SSJ4 是 4.75。
- 高阶形态会**换速度**：如 Ultra Perfect 4.9 倍力量，但移速 ×0.6、攻速 ×0.55、drain 0.62（「壮但笨」）。
- 界王拳系（×2/×3/×4/×10/×20）：全属性 1.1 → 1.65，**扣的是血**不是能量（0.033 → 0.248）。
- 同组阶梯里形态越强、维持消耗越大；但存在「熟练形态」换低消耗（如 mastered 超赛 1.85 倍、drain 0.041），这正是值得学的设计——**不是一味加码，而是把「持久」和「爆发」做成两种选择**。
- 熟练度会反向降低消耗、提高收益。

**熟练度（mastery）**：上限 100，命中/受击 +0.025，挂机每 5 秒 +0.004。满熟练：
- 形态加成的数值 ×1.5（`maxStatsMultiplier`）
- 维持消耗 ×0.75（`maxCostMultiplier`）
- 熟练度 25 解锁叠层、40 解锁瞬变

**解锁靠多条线**：训练技能等级（`unlockOnSkillLevel`）、等级（`levelRequisite`）、剧情进度（`sagaRequisite`），而不是纯刷。

**乘区不是全乘**：`getTotalMultiplier` 默认把形态、叠层、药水等**增量相加**：`1 + Σ(mᵢ − 1)`，有一个配置开关可以切换成相乘。这避免了「双重变身 × 药水 × 装备」指数爆炸。叠层形态还有独立 `stackDrainMultiplier`。

### 1.7 成长曲线与反刷

- 属性练习曲线（`DynamicGrowthMath`）：升下一点需要的经验
  `XP(stat) = 70 + 2×stat + floor(stat^1.35)`
- TP 买属性的成本：基础 16，每点 1.25×累计属性；超过满值 5% 的 knee 后按 `0.7` 次幂放缓增长；累计 140 以内有早期折扣。
- **增益补偿**：`TP收益 × (1 + 0.75 × sqrt(当前成本 / 参考成本))`，避免「成本涨了、收益没涨」导致的后期死肝。
- TP 来源是「几乎一切都给」：命中 +2、挂机 +1、每走 20 格 +1、每挖一块 +1、每做一个物品 +1、训练小游戏按 `tpPerMinuteCoefficient = 62`，还有职业/种族/重力/时间屋/异世界/药水等倍率叠加。
- **反刷衰减**（`general-server.json` 的 `dynamicGrowth`）：
  - 同一目标 30 秒窗口：8 次后收益 ×0.5、24 次后 ×0.15；
  - 对低伤害目标 ×0.2、无风险练习 ×0.5、动物 ×0.5、村民 ×0.1、影分身靶 ×0.35；
  - 练习 XP 倍率 2.0。
- 难度/组队缩放：休闲 HP×0.75 伤害×0.5，困难 HP×2.0 伤害×1.5；每多一个队友敌人 HP×1.25、伤害×1.1；队伍 TP 分成 0.5。

---

## 2. 表现：为什么看起来「像动画」

### 2.1 持续表现：形态是一整套视觉参数包

外观也在形态 JSON 里，直接可调：

```
auraType / auraColor / auraLayer
aura3DStyle: size, flamePeaks, waveFrequency, waveSpeed, waveAmplitude, noiseDetail, upwardBias,
             coreAlpha, rimAlpha, rimPower, rimThreshold, coreColor, rimColor, noiseColor,
             bloomIntensity, spikeDensity, spikeBurstRate, spikeRarity, bandStart
hairType / hairColor / eye1Color / eye2Color / modelScaling / tintColor / tintIntensity
hasLightnings / lightningColor
outlineShader: enabled, primaryColor, secondaryColor, outlineThickness, fireIntensity, colorMode, bodyGlow
transformationAnimation
```

也就是说：**同一个形态的数值和外观在同一份数据里**，改强度不会忘了改气场。

配套的引擎有：

- 3D 光环（[Aura3DRenderer.java](https://github.com/DragonMineZ/dragonminez/blob/main/src/main/java/com/dragonminez/client/render/effects/Aura3DRenderer.java)，389 行）——不是原版粒子，是程序化网格壳 + 专用 shader；
- 2D 光环 / 光环边界 / 拖尾 / 残影（AuraRenderer 1685 行、AuraBorderRenderer、AuraTrailRenderer、AfterimageEffect）；
- 变身时的头发/眼睛/模型缩放；
- 服务端还会在玩家位置放一个 `LIGHT` 方块（`TickHandler.updateAuraLight`），让气场真的照亮环境。

### 2.2 3D 光环 shader 的关键做法

看 `aura_smooth.fsh`：

```glsl
float rim = clamp(pow(1.0 - abs(dot(V, N)), RimPower) / RimThreshold, 0.0, 1.0);
vec3 color = mix(CoreColor, RimColor, rim);
float alpha = mix(CoreAlpha, RimAlpha, rim);      // 内部几乎透明，只留剪影
// 噪声 UV 绑在视角空间法线上，随视角转动和上升流动
vec2 uv = vec2(N.x * 0.25 + 0.5, (N.y * 0.5 + 0.5) * 0.25 - Time * 0.25);
float shimmer = texture(NoiseTex, uv).g;
...
alpha = max(alpha, 0.25 * clamp(Growth, 0.0, 1.0)); // 留一层薄染色，保证看得到人
if (facing < 0.0) alpha *= BackFace;             // 背面压低，避免前后壁叠白
```

要点：
- 空心壳（hollow shell），只让**轮廓**发光，不遮住身体；
- 噪声按**视角空间法线**取样，所以转视角时纹理自然滑动；
- 背面处理防止「壳的前后两层叠成一片白」；
- 同一份 shader 还要给 **bloom mask** 输出一份（`BloomPass` 分支），由第二个 pass 做泛光。

### 2.3 变身：实体遮罩 + 后期链

`TransformationPostShaderManager`（472 行）的做法：

1. 把变身中实体渲染到单独的 `entity_mask` render target；
2. 解包 → 水平模糊 → 垂直模糊 → 泛光 → 合成 → 描边；
3. 与场景合成，形成「身体在发光、外缘有描边」的变身镜头；
4. 遇到 Iris/光影包会切到兼容路径，客户端还能整个关掉。

这就是「变身那一下像动画」的来源：不是加粒子，是**把角色的轮廓拿出来做后期**。

### 2.4 命中与镜头：按强度分级

- **冲击帧**（[ImpactFramesHandler](https://github.com/DragonMineZ/dragonminez/blob/main/src/main/java/com/dragonminez/client/systems/impactframes/ImpactFramesHandler.java)）：一个 PostChain，uniform 只有 `threshold / thresholdLerp / invert`，按 tick 排队、持续 2 tick 左右。触发非常克制：只在特定气功命中（`0.7, 0.1, 2, invert=true`）和重击把人打飞撞墙/落地（`0.6, 0.05, 2`）时发（见 [CombatEvent](https://github.com/DragonMineZ/dragonminez/blob/main/src/main/java/com/dragonminez/server/events/players/combat/CombatEvent.java)）。
- **镜头震动**：按来源方向、强度、半径衰减（KiBurst 8/16 tick）。
- **处决/对拼镜头**：`StrikeCinematicCamera` 与光束对拼的 `BeamClashCinematicCamera`，由服务端事件通知双方玩家。
- **残影/后像**：网络下发 afterimage 事件。
- **音效分层**：出手音 + 命中音，每个事件 2~3 个变体；命中音随伤害换强度。

共同点：**屏幕级效果是稀缺资源**，留给重击和关键动作；普通连击只用世界空间特效。

### 2.5 HUD 手感：让数字「有惯性」

`HudBarAnimator` 的常数：
- 前景条：指数逼近，`tau = 0.55s`
- 残影条：`tau = 0.32s`
- 受伤后的残影**停留 1.5s** 才开始掉
- 治疗时 0.25s 保持，超过 12% 的突变当作「大治疗」直接对齐

`HudStatNumberAnimator`：
- 数值变化时短暂脉冲 14 tick，颜色：上涨绿、掉血红；
- 显示保持 50 tick，淡出 20 tick，淡入 5 tick；
- 可关数值、可设常显。

这些常数都是「手调过的」，不是 0/1 硬切——这就是 HUD 看起来「顺」的原因。

### 2.6 数值可感知

- 战力 BP、侦察器（ScouterHUD）、气感知（KiSense 灰阶）、血/气/体三条资源、技能预览（TechniquePreview）都直接给数字；
- 形态越高，光环尺寸/颜色/闪电越多；
- 气功尺寸随 PWR 对数增长；
- 客户端配置可以关掉冲击帧、关掉数值、开 HUD 布局编辑器。

**数值平衡的另一半是「数值可感知」**：玩家不仅要有更强的数值，还要能看见自己变强。

---

## 3. 我们项目现在到哪一步（按代码实测）

### 3.1 已经有的（不弱）

- 165 个主源码文件 + 83 个客户端文件；52 个技能 JSON；9 个真异能；6 条后期 shader（color_grade、electric_flicker、hit_frame、impact_wave、spatial_warp、vfx_bloom）；29 个 VFX 类（帧、面片、拖尾、圆环、球壳、Bolt、MorphMesh、屏幕闪白/冲击帧/色散/着色/空间扭曲、镜头震动、FOV punch、连击热度、残影、碎片）。
- 命中停顿（2~4 tick，单目标 10 tick 冷却，最多 8 个目标）、技能特效事件广播、音效家族 + 音高抖动、客户端特效开关、`VfxLab`/`VfxCapture` 调试。
- 数值框架：E~S 六档 + 四维加点 + 异能稀有度；能量池单一化；防御有评定减伤 + 能量护盾；蓄力三档；防御/闪避状态机；数据包驱动的技能表。

### 3.2 我们现在的数值结构

**阶段表（`StageStats`，Java 常量）**

| 评定 | E | D | C | B | A | S |
|---|---|---|---|---|---|---|
| 最大生命 | 60 | 80 | 105 | 135 | 170 | 210 |
| 最大能量 | 300 | 400 | 520 | 660 | 820 | 1000 |
| 每 10 秒回能 | 15 | 18 | 22 | 26 | 30 | 35 |
| 伤害倍率 | 1.00 | 1.18 | 1.38 | 1.62 | 1.88 | 2.20 |
| 射程加成 | 0 | 1 | 2 | 3 | 4 | 5 |
| 单项上限 | 40 | 50 | 60 | 75 | 90 | 100 |

**四维（`ProfileState` / `StageStats`）**：基础 20，四项各 100 上限；从 20 起算前 40 点全额，之后每点效果减半（100 点 = 60 有效点）。

| 属性 | 每有效点效果 | 满值近似 |
|---|---|---|
| 体魄 | 生命 +0.35%，防御体力消耗 -0.3% | 生命 +21% |
| 反应 | 冷却 -0.4%，蓄力时间 -0.5% | 冷却 -24%，蓄力 -30% |
| 负荷 | 能量上限 +0.4%，回能 +0.3%，消耗 -0.2% | 上限 +24%，回能 +18%，消耗 -12% |
| 威力 | 伤害 +0.4%，击退 +0.3% | 伤害 +24% |

**防御（`GradeDefense`）**：E→S 固定减伤 0/4/8/12/16/20%，能量护盾承担 15/17/19/21/23/25%，每吸收 1 点伤害花 2 点能量。**只对 `ServerPlayer` 生效**，敌人只有原版护甲。

**能量**：觉醒后 3 秒延迟，回能 1.5→3.5/秒（未计负荷）；防御中不回；施法成本是绝对数值（0~200，中位 50，52 个技能里 6 个 0 费）。技能数据里 `damage/cost`：35 个伤害技能按整招（含多段）算分布在 0.18~0.58，多数纯输出技能约 0.45~0.52，控制/领域类偏低。

**敌人（`enemy/*.json` + 等阶乘数）**：E→S 实际面板 生命 55/102/195/378/726/988，护甲 2/4.6/7.8/15/25.2/39.6，伤害 6/10.4/18.2/32.4/55.2/96，能量 100/192/336/612/1040/2000（`CombatRank` 对数据里的原始值再乘生命 1.0~2.6、伤害 1.0~3.0、护甲 1.0~2.2、能量 1.0~2.5 倍）。

**个人评定成长**：E→S 需求 100/160/240/340/480（合计 1320）；每次施法按**实际消耗的能量**加进度；升档 +5 自由点，觉醒 +3。

### 3.3 差距：按影响排序

1. **能量是绝对成本，池子却是阶段 ×3.3。**
   - 同一招 50 费：E 级满条放 6 次、平均每放一次要等约 33s；S 级满条放 20 次、平均每次约 14s（不含负荷与 3s 延迟；含延迟各 +3s）。整条从空回满：E 约 203s，S 约 289s。
   - 结果：段位越高，技能相对越便宜——「蓝条压力」这个平衡轴在高段位基本消失。参考模组是用「费用随伤害成长」+ 能量上限独立由 ENE 属性控制来解决的。

2. **同阶对打随段位变肉。**
   用 12 点基础伤害的技能、双方同阶、含评定减伤 + 能量护盾（不计护甲/装备减伤与能量不足）估算命中数：

   | 评定 | E | D | C | B | A | S |
   |---|---|---|---|---|---|---|
   | 12 伤技能 | 6 | 8 | 9 | 10 | 12 | 14 |
   | 26 伤技能 | 3 | 4 | 4 | 5 | 6 | 7 |

   生命涨 3.5×、伤害只涨 2.2×，再叠加减伤与护盾。越级压制是够的，但同阶战斗会越来越拖。**这不一定是错**——但必须先定「同阶 TTK 目标带」，再决定是接受它还是压回去。

3. **敌人不吃等阶防御。** 玩家有评定减伤 + 护盾，敌人只有护甲（且敌人只有护甲值时，PvE 的换算口径和 PvP 不一致）。同阶对打公式在 PvE 里不成立，敌人「等阶」只影响它打你的伤害，不影响它挨打的能力。实测（`/dsh selftest balance`，白板 26 伤探针、原版护甲）：S 敌人 988 血 / 39.6 护甲，S 玩家**不蓄力要 31 下**才能打死它，满蓄 ×2.4 也要 11 下；E 玩家打它就是 191 下（满蓄 24 下）。而 S 敌人普攻 96 伤害，同阶 **4 下**就能打死白板 S 玩家（含护盾，不含玩家护甲）。

4. **没有反刷衰减。** 进度 = 每次消耗的能量；只要反复放技能就能稳定涨。参考模组对「同一目标 30 秒内 8 次、24 次」有两档硬衰减，对无风险、低伤害、村民、假人也有倍率。

5. **数值表在 Java 常量里。** `StageStats` 的六个数组、`GradeDefense` 的两个数组、`ProfileState` 的系数都是硬编码，改平衡要重编；也没有「平衡自测」把 TTK、可放次数、回满时间打印出来。

6. **表现层缺三块：**
   - **没有持续光环。** 所有特效都是事件驱动的瞬时效果；角色平时没有「我正处于什么状态」的持续视觉（搜索 `aura` 在源码里 0 命中）。
   - **没有升阶/觉醒/解放的镜头。** 换段位只有数值与技能解锁，没有对应的 post 镜头、角色描边、时间控制。
   - **HUD 是硬切。** 能量条直接按比例画，3 秒后 400ms 淡出；没有残影段、没有数字脉冲。
   另外，冲击帧/屏幕闪白/FOV/震动目前**每次近处的命中都触发**（`ScreenHitFrameFx.trigger(weight, 3~4 tick)`，`weight` 从 0.30 起），参考模组则只在特定重击/气功命中给 2 tick——「屏幕级效果」用得太频繁，关键时刻反而拉不开差距。

---

## 4. 我建议怎么做（按顺序）

### P0：先让数值「可测」（改代码之前）

已加 `/dsh selftest balance`（`BalanceAudit`，复用现有 `selftest` 管线），不依赖客户端，打印并检查：

- 6×6 的「同阶 TTK 矩阵」：用 1 个标准技能（例如 50 费、26 伤的纯输出技能，取中位费用 + 75 分位伤害）分别算「满能量带护盾 / 无护盾 / 无减伤」三种口径；
- 每个评定的「满条可放次数」「回一次标准技能的秒数」「整条从空回满的秒数」（含 3s 延迟）；
- 跨阶矩阵（E 打 S、S 打 E），玩家 ↔ 敌人双向；
- 每个技能的整招伤害/费用比，标出离群项；
- 敌人的「排行 E~S」攻击/受击 TTK。

**先把口径固定**（多段技能按整招还是按每段、是否计入护盾、是否计入护甲），否则讨论没有意义。这一步不改任何手感，只让后面每一次调表都能立刻看到后果。

### P1：修四个结构性的数值问题

1. **能量成本归一化。** 二选一，先定目标：
   - A. 保持「满条可放次数」恒定：费用随阶段乘 `能量上限(g) / 300`（50 → S 约 167）。代价：数据里的 cost 全部要按口径解释；
   - B. 走参考模组路线：**费用 = f(伤害)**，能量上限交给「负荷」属性单独控制。你们的 `damage/cost ≈ 0.5` 已经是这个思路的雏形，可以把 cost 从数据里拿掉（或作为基础值），由 `伤害 × k × 蓄力 × 负荷折扣` 实时算。
   - 目标带给出一个建议：**所有段位「满条可放 6~8 次标准技能」、回一次标准技能约 8~15 秒**（整条回满时间随之派生，不单独定）；再按你们的「高武」定位调。回归时用 P0 的报表验收。

2. **TTK 定带。** 先决定「同阶对打多少下算舒服」（参考模组没有统一答案，它是相对公式自然产生的结果）。若想维持现在的爆发感，把 S 的伤害倍率或减伤/护盾的成长压下来；若接受「高级越打越久」，就在表里写清楚目标并把护盾/减伤封顶（例如减伤总上限 60%、护盾吸收封顶为本次伤害的 X%），别让后续装备把这层继续推高。

3. **敌人也吃等阶防御。** 把 `GradeDefense` 从「只认 ServerPlayer」扩展成「ServerPlayer 或有 `SkillGradeProvider` 的敌人」，或者给敌人按 rank 写一份简化的减伤/护盾表。否则 PvE 的 TTK 会一直和 PvP 对不上。

4. **反刷衰减。** 直接借用参考模组的形状（不是数值）：
   - 同一目标 30 秒窗口内 8 次后进度/掉落 ×0.5、24 次后 ×0.15；
   - 无风险（木头人/训练场）按 0.5、低伤害目标按 0.2；
   - 把衰减放进「进度结算」一处，不要在技能表里各写一遍。

### P2：数值结构升级 + 表现（可以分开做）

**数值：**

- 把 `StageStats`、`GradeDefense`、`ProfileState` 的系数搬进数据包 JSON（带 `config_version`），配一份「旧键迁移」说明。这样调平衡不用重编，也方便做 A/B。
- 选做：**「解放/过载」状态层**。把参考模组的「形态 = 数值包 + 代价 + 熟练度 + 解锁门槛」搬成你们自己的东西：每种异能 2~3 个解放状态（例：极速·超频，重力·超重，空间·坍缩），各有倍率、维持消耗、移速/攻速代价、熟练度（命中/受击成长，满熟练提高加成、降低消耗）；解锁挂在评定/任务上。**不要引入二次元/龙珠名词**，用你们学园都市的「限制器解除」「过载许可」。
- 选做：**出力限制器（powerRelease）**。学园都市题材天然适合：在管制区/学校/平民区压低出力 → 伤害、射程、通缉暴露、能耗一起变；测评时全开。这是参考模组最值得抄的一个「旋钮」——它同时解决平衡、叙事和设定。
- 把「大小随数值增长」做成对数/开方曲线，别让高段位特效大到盖住屏幕。

**表现：**

1. **持续光环（优先级最高）。** 现有 `SphereShellFx`/`SkillFxEngine` 的管线可以直接长出「空心壳 + rim + 噪声 + bloom」；先做 9 个异能各一套颜色/噪声参数，强度由 `能量比例 / 连击热度 / 是否在蓄力 / 是否在解放` 驱动；写进 `AbilityType` 的数据包，客户端按已同步的异能绘制。参考模组的光环参数表（2.1）可直接当字段表照抄**字段名**（代码自己写）。
   - 工程红线：顶点批量合并、远处剔除、质量档、客户端可关；`VfxQuality` 已有基础。
2. **升阶/觉醒/解放镜头。** 服务端发一条一次性事件，客户端时间线跑 0.8~1.2 秒：FOV punch → 屏幕闪白/泛光 → 地面环 + 上升粒子 → 残影，最后落在光环增强上。若预算允许再做「实体遮罩 + 模糊 + 描边」的 post 链（参考模组的 2.3），否则先用已有的 `vfx_bloom` + 色散组合也能出效果。记得默认只在本人视角完整播，给旁人降级。
3. **HUD 手感。** 能量条加「残影段」（受伤/消耗后停留一段再衰减，`tau` 0.3~0.55s 级别）、蓄力条平滑、数值变化脉冲。参考模组的常数（停留 1.5s、`tau` 0.55/0.32、脉冲 14 tick、淡出 20 tick）可以当起点，再按你们的「第一人称 32 像素内不放东西」规则裁剪。
4. **冲击帧分级。** 现在每一下近处命中都触发 3~4 tick 的冲击帧 + 屏幕闪白 + FOV + 震动 + 连击热度，建议改成：轻击 = 世界空间火花/抖动；中击 = 冲击帧 1~2 tick；重击（伤害/热度阈值或终结段）= 冲击帧 3 tick + 闪白 + 镜头。给每个屏幕效果加一个「最短间隔」与「同时只允许一个」的仲裁，像参考模组那样把屏幕级效果留给关键时刻。
5. **数值可感知**：把「评定 + 能量/蓄力比例」映射到光环尺寸/亮度/粒子密度；角色面板里展示当前实际伤害/回能/减伤（现在 `StatusPage` 已显示四维和资源，可以补「推导后的数值」）；这样调表的结果玩家能直接看到。

---

## 5. 验收指标（建议直接写进自测）

| 指标 | 建议目标 | 现状（实测/估算） |
|---|---|---|
| 同阶 TTK（12 伤技能） | 先定带，例：E 4~6、S 6~9 下 | 6 → 14 |
| 同阶 TTK（26 伤技能） | 例：E 3~4、S 4~6 下 | 3 → 7 |
| 满条可放次数（50 费标准技能） | 全段 6~8 次 | 6 → 20 |
| 回一次标准技能（50 费，含 3s 延迟） | 全段 8~15 秒 | 36 → 17 秒（不含负荷） |
| 整条从空回满 | 派生值，只观察不比 | 203 → 289 秒（不含负荷） |
| 技能整招伤害/费用比 | 纯伤害 0.4~0.6，离群要说明 | 0.18~0.58 |
| 敌人 E→S 承伤 | 与玩家同阶 TTK 接近（同口径） | 敌人不吃等阶防御；S 敌人 988 血/39.6 护甲，S 玩家白板 26 伤不蓄力 31 下、满蓄 11 下 |
| 重复目标收益 | 8 次 ×0.5 / 24 次 ×0.15 | 无 |
| 冲击帧触发 | 仅重击/特定气功，2~3 tick | 每次近处命中 3~4 tick |
| 持续光环 | 1 次 draw call/玩家级，可关、有质量档 | 无 |
| 平衡自测 | `runServer` 可跑，越界即失败 | 无 |

> 上表「建议目标」只是先给一个讨论起点，**最终数值由你们自己定**。参考模组的数字是给它自己的 6 属性×100 万级上限的体系用的，不能照搬。

---

## 6. 不要照搬的东西

- **它的数值本身**（基准、成长倍率、上限都不同；而且它维护了一整套 1.7.10→2.x 的迁移与重平衡史，见 Modrinth 的 2.1.0 公告：「重算 BP/形态倍率、围绕 Defense 属性再平衡」）。
- **它的内容量**（6 个种族 × 8 个职业 × 几十个形态 × 一百多个技能）——这是多年堆出来的，不是「表现好」的原因。
- **代码与资产**：仓库是 GPL-3.0；纹理/模型/音效还有各自的版权。只借机制形状与参数思想，代码与美术全部自己写。
- **世界观**：不引入龙珠的角色、名词、设定；我们做的是都市异能/学园都市。

---

## 7. 参考文件索引

- [StatsData.java](https://github.com/DragonMineZ/dragonminez/blob/main/src/main/java/com/dragonminez/common/stats/StatsData.java)（BP、伤害/防御、形态乘区、熟练度、消耗、TP 成本）
- [KiAttackData.java](https://github.com/DragonMineZ/dragonminez/blob/main/src/main/java/com/dragonminez/common/stats/techniques/KiAttackData.java)（技能按输出计费、体积对数缩放）
- [DynamicGrowthMath.java](https://github.com/DragonMineZ/dragonminez/blob/main/src/main/java/com/dragonminez/common/stats/extras/DynamicGrowthMath.java)（练习经验曲线）
- [combat.json](https://github.com/DragonMineZ/dragonminez/blob/main/src/main/resources/data/dragonminez/previousConfigs/combat.json)
- [general-server.json](https://github.com/DragonMineZ/dragonminez/blob/main/src/main/resources/data/dragonminez/previousConfigs/general-server.json)（TP、反刷、难度/组队、重力）
- [races/saiyan/stats.json](https://github.com/DragonMineZ/dragonminez/blob/main/src/main/resources/data/dragonminez/previousConfigs/races/saiyan/stats.json)（8 职业系数）
- [races/saiyan/forms/supersaiyan.json](https://github.com/DragonMineZ/dragonminez/blob/main/src/main/resources/data/dragonminez/previousConfigs/races/saiyan/forms/supersaiyan.json) / [glind/forms/superforms.json](https://github.com/DragonMineZ/dragonminez/blob/main/src/main/resources/data/dragonminez/previousConfigs/races/glind/forms/superforms.json)（形态字段与数值阶梯）
- [Aura3DRenderer.java](https://github.com/DragonMineZ/dragonminez/blob/main/src/main/java/com/dragonminez/client/render/effects/Aura3DRenderer.java) / [aura_smooth.fsh](https://github.com/DragonMineZ/dragonminez/blob/main/src/main/resources/assets/dragonminez/shaders/core/aura_smooth.fsh)
- [TransformationPostShaderManager.java](https://github.com/DragonMineZ/dragonminez/blob/main/src/main/java/com/dragonminez/client/render/shader/TransformationPostShaderManager.java)
- [ImpactFramesHandler.java](https://github.com/DragonMineZ/dragonminez/blob/main/src/main/java/com/dragonminez/client/systems/impactframes/ImpactFramesHandler.java) / [CombatEvent.java](https://github.com/DragonMineZ/dragonminez/blob/main/src/main/java/com/dragonminez/server/events/players/combat/CombatEvent.java)
- [HudBarAnimator.java](https://github.com/DragonMineZ/dragonminez/blob/main/src/main/java/com/dragonminez/client/gui/hud/HudBarAnimator.java) / [HudStatNumberAnimator.java](https://github.com/DragonMineZ/dragonminez/blob/main/src/main/java/com/dragonminez/client/gui/hud/HudStatNumberAnimator.java)
- [TickHandler.java](https://github.com/DragonMineZ/dragonminez/blob/main/src/main/java/com/dragonminez/server/events/players/TickHandler.java)（形态维持消耗、回能、光环光源）
