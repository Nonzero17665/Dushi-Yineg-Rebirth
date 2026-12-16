# 架构说明（2026-12-15）

> 这份文档记录包的职责边界、命令层的拆分方式、构建期的资源契约，
> 以及「什么文件可以删、怎么证明它没用」的判定流程。
> 目的只有一个：下次要动结构或清理时，不用重新摸索一遍。

## 1. 包结构

| 包 | 职责 | 备注 |
|---|---|---|
| `core` | 数据表、成长、评定、能力、通缉、附件、粒子/音效常量 | 全局状态与服务都在这里 |
| `combat` | 技能定义与施法、命中盒、能量、防御、位移、特效广播 | 服务端权威 |
| `npc` | 城市 NPC、敌人、阵营、对话、商店；`npc/ai` 是目标与走位 Goal | 实体与 Goal 分开放 |
| `npc/enemy` | E～S 敌人：定义、生成、AI（射程/权重/防御/走位/威胁） | |
| `city` | 城市生成、区域管制、通勤、旧城事件 | |
| `quest` / `realm` / `buffer` | 委托、秘境实例、缓冲区裂隙 | 各自带 `SavedData` |
| `trial` | 试炼：数据表、成绩存档、会话与记分 | 记分只挂既有战斗回调 |
| `party` | 队伍：成员数据（`Party` + `PartyData`）、邀请/加入/离开/踢人流程 | 落盘固定写主世界 |
| `gear` / `item` / `block` | 装备、物品、方块与方块实体 | 数据驱动 |
| `net` | 全部 C2S/S2C 包（`DshNetworking` 单文件 + payload record） | |
| `mixin` | 入伤、等级、玩家伤害、视线 | 客户端 mixin 在 `src/client` |
| `command` | 命令层，见 §2 | |
| `command`（子类） | `SelfTestCommands` / `CommandSupport` / `SelfTestAll` / `SelfTestResults` | 验收与测试 |
| `client/*` | HUD、面板、VFX、动画、粒子、渲染器 | `src/client` 源集 |

`src/client` 是独立 Fabric 源集（`build.gradle` 里 `splitSourceSets`），
服务端代码不允许引用它，反之亦然。

## 2. 命令层拆分（本次重构）

拆分前 `DshCommands` 是 2377 行的「所有命令 + 所有自测 + 所有探针」。
现在按职责分三块：

| 文件 | 行数 | 内容 |
|---|---|---|
| `DshCommands` | 1282 | 游戏内命令树：cast/charge/awaken/grade/stats/assess/wanted/zone/realm/buffer/shop/quest/loadout/city/enemy/faction/npc；`fx`/`sfx` 预览 |
| `SelfTestCommands` | 1159 | `/dsh selftest` 全部子命令 + 探针状态（`Probe`/`FX_EVENTS` 等）+ 6 个 tick 入口 |
| `CommandSupport` | 143 | 生成测试实体、取地表坐标、取执行者；自测与 fx/sfx 共用 |

- `DshCommands.register()` 只做两件事：注册根命令树（其中 `selftest` 子树来自
  `SelfTestCommands.subtree()`），以及 `SelfTestCommands.registerTicks()`。
- 探针的 tick 监听全部收在 `SelfTestCommands.registerTicks()`；
  `TICK_SFX`/`DEMOS` 仍由 `DshCommands` 自己注册（它们是预览通道，不是验收）。
- 搬迁是机械的：方法体逐字未改，行为等价由 `/dsh selftest all` 全绿证明。

## 3. 构建期资源契约

`build.gradle` 里的 `gearAssetContract`（挂在 `check`，即 `gradlew build` 会跑）检查：

1. 六套护甲的 `geo/armor_<set>.geo.json` 存在，且 `textures/models/armor/<set>_layer_{1,2}.png`
   的尺寸与骨骼里的 `texture_width/height` 一致；
2. `gear-art-b9buv489/` 下的**每一张 png 都必须已经进了资源树** —— 这是生成流水线的
   「临时目录 → 正式资源」交接检查；
3. `models/item/*.json` 引用的贴图存在，`handheld` 模型必须有几何；
4. 护甲精度预算：单套 ≤ 120 cube、贴图 ≤ 256px。

**因此 `gear-art-b9buv489/` 不是垃圾目录**，它被构建读取。要清空它，
必须同时删掉对应资源里的文件，否则契约会报「临时美术未接入资源树」。

## 4. 删文件前怎么证明「没用」

文本搜索会骗人：资源路径常常是拼出来的，例如
`"geo/armor_" + set + ".geo.json"`、`"textures/npc/" + skin`。
直接按文件名搜会得出大量假阳性。本轮的判定顺序：

1. **代码类**：类名/方法名在全部 `.java` + `.json` 里搜索，0 命中才进候选；
   再确认它不在 `*.mixins.json` 与 `fabric.mod.json` 的入口表里。
2. **资源类**：先确认有没有「构造式引用」（搜前缀，如 `geo/armor_`、`textures/npc/`），
   再确认是否在 `gearAssetContract` 的检查范围里。
3. **构建/工具产物**：查 `build.gradle` 与 `tools/*.py` 是否读它。
4. 删完立刻 `gradlew build`（会跑资源契约）+ `selftest all`。

## 5. 本轮删除与保留

**删除（已证明无引用、且不被构建契约需要）**

- `src/client/.../hud/HudElement.java` —— 枚举定义了 ENERGY/SLOTS/TIP，但 HUD 用的是
  自己的布局常量，全工程零引用。
- `textures/armor/{bureau,night,prototype}_3d.png` —— 旧「3D 图标」方案残留，
  代码与 json 里零引用（现在护甲走 GeckoLib geo）。
- `textures/npc/geo/{black_market_agent,school_ace}.png` —— 没有任何 NPC/敌人定义或代码引用它们。

**保留（看起来像垃圾但有用）**

- `gear-art-b9buv489/` —— 构建契约的暂存目录，见 §3；武器旧 `*_model.png` 与旧
  item model 已移除，只剩仍在使用的护甲/其他物品美术。
- 武器改为 2D 写实精灵：`tools/weapon_sprites.py` 生成 17 张 128×128 贴图 +
  `builtin/entity` 模型；`DshWeaponSpriteRenderer` 用 full-UV quad 渲染，display 只写在
  模型 JSON 中。旧 3D geo/atlas 方案已删除。
- `design/*.html` —— 面板/预览设计稿，属于交付物。

**其他**

- `.workbuddy/`、`.zcode/` 是外部工具的工作区状态，已从索引移除并写进 `.gitignore`
  （本地文件仍在，避免破坏工具）；同时把 `gear-art-*/`、`.screenshots/` 加入忽略表。

## 6. 下一步可以继续拆的地方

- `SkillFxLibrary`（2385 行）是客户端 VFX 的唯一大文件，按技能族拆成
  `vfx/library/{brute,electric,gale,shadow,spatial}.java` 是下一步最值得做的拆分；
  它没有构建契约依赖，风险主要在客户端观感，需要人工看一遍。
- `DshNetworking`（1051 行）可以按「战斗 / 面板 / 社交（对话/商店/委托）」拆 payload，
  但类型被两边同时引用，属于纯机械搬运，建议在下次动网络层时顺手做。
