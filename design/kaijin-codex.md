# 怪人 / 怪物图鉴：E～S 级灾害体系（v3 / 新生）

日期：2026-12-17
模组名：**都市异能：新生**（Dushi Yineg: Rebirth）· 作者 lzy_6

> 本篇同时记录「怪人 / 怪物」设定、实装内容，以及参考 JujutsuCraft 后对**怪物模型、人形模型战斗**
> 所做的一次修正。旧 10 个「失控觉醒者」敌人保留；新增 6 个怪人 + 6 个怪物。

![六只怪物的实机截图](kaijin-roster.png)
![六个怪人的 humanoid 图集（Bedrock box-UV）](kaijin-humanoid-atlas.png)

## 1. 世界观参考：一拳超人

参考的是《一拳超人》的**英雄 / 怪人双轨世界观**，不照搬角色与剧情：

- **英雄协会**：英雄按 C / B / A / S 分级，S 级是城市的最后防线；灾害发生后按威胁范围发布**灾害等级**。
- **灾害等级**：狼 → 虎 → 鬼 → 龙 → 神，对应「个人 / 小群 → 一座城 → 多座城 → 人类」的威胁范围。
- **怪人 / 怪人协会**：普通人因执念、环境、异质侵蚀或「怪人化」变成的异常生物；怪人协会由高阶怪人统领、
  干部各自镇守一层，向英雄协会宣战。
- **怪人细胞**：把「想吃下它、想变强」的欲望放大成怪人化的引子；本模组把它改成裂隙粉尘 / 异质渗入。

本模组的转译：

| 一拳超人 | 都市异能：新生 |
|---|---|
| 英雄协会 / 英雄等级 | 异能管理局 / 个人评定 E–S（另有 C/B/A/S 危险度只作战斗等阶） |
| 怪人协会 | 新阵营 **怪人结社「回廊」**（`kaijin`） |
| 怪人 / 怪物 | 新阵营 **异变兽**（`mutant`） + 原 `wild` 失控觉醒者 |
| 灾害等级 狼/虎/鬼/龙/神 | 新增 `threat` 字段：E=狼，D=虎，C/B=鬼（B 为鬼·上），A=龙，S=神 |
| 怪人协会干部 / 顶层 | 回廊画师、无面裁缝、千面怪人、渊鲸等；「回廊」与现有「深渊回廊」秘境同源 |
| 怪人化 | 旧城裂隙粉尘／潮汐湾沉船残骸／城市管网里的异质；保持「曾经是人」的怪人背景 |

**不照搬**：不引入英雄等级 C/B/A/S 作为玩家数值（继续用 E–S 个人评定）、不引入怪人细胞道具、
不做原作角色；只保留「灾害等级 → 管理局响应」这套可读的世界观骨架。

## 2. 灾害等级 × 战斗等阶

`EnemyDefinition` 新增两个可选字段（旧数据缺省为 `NONE` / 空）：

- `threat`: `none | wolf | tiger | demon | dragon | god` → 图鉴显示「狼 / 虎 / 鬼 / 龙 / 神」；
- `lore`: 一句图鉴设定；`/dsh enemy info <id>` 可在游戏里读出。

| 等阶 | 灾害等级 | 威胁尺度 | 文字定位 | 本模组代表 |
|---|---|---|---|---|
| E | 狼 | 个人 / 小队 | 一名路人或巡逻队能处理 | 霓虹灯蛾、垃圾桶鼠王 |
| D | 虎 | 一队人 / 一条街 | 需要觉醒者小队 | 静海水母、下水道蛞蝓 |
| C | 鬼 | 一个城区 | 管理局 A 级小队出动 | 百目螳螂、沉船藤壶 |
| B | 鬼（上） | 多个城区 | A 级精锐 / S 级协防 | 回廊画师、熔核臭虫 |
| A | 龙 | 多座城市 | S 级干部级 | 无面裁缝、天坠龙虱 |
| S | 神 | 城市圈 / 人类 | 全员 S 级紧急动员 | 千面怪人、渊鲸 |

> `ThreatLevel.forRank` 即上表映射：E 狼、D 虎、C/B 鬼、A 龙、S 神。旧 10 个敌人没有登记灾害等级
> （`threat=none`），图鉴只显示面板；它们仍是「失控觉醒者」，不是怪人。

## 3. 两个新阵营

| 阵营 id | 显示名 | 关系 | 说明 |
|---|---|---|---|
| `kaijin` | 怪人结社「回廊」 | 与管理局 / 学院 / 市民 / 野生觉醒者 / 异变兽敌对；黑市中立 | 由高阶怪人统率的结社，干部潜伏在城市各处的「回廊」裂隙里 |
| `mutant` | 异变兽 | 与管理局 / 学院 / 市民 / 野生觉醒者 / 怪人敌对；黑市中立 | 没有组织的异变生物，凭本能盘踞在旧城、管井、港区与高空 |

两阵营都不可加入、默认敌对、不受声望影响；旧 5 个阵营的关系表同步补上了对新阵营的敌对 / 中立，
所以玩家加入管理局或学院后，NPC 对怪人的态度与通缉逻辑一致。

## 4. 图鉴：6 个怪人（人形）

均使用 `humanoid.geo.json` + 专属 Bedrock box-UV 图集（见 §6），保留 humanoid 的 idle / walk /
attack / cast / hurt / death 控制器；大多数是「曾经是人」，所以仍保留人形轮廓。

| id | 名称 | 等阶 / 灾害 | 武器与战斗 | 设定（`lore`） |
|---|---|---|---|---|
| `kaijin_moth_e` | 霓虹灯蛾·E | E / 狼 | `basic_strike`, `gale_slash`；快、脆、贴脸挠 | 旧城区夜班工人在裂隙粉尘里与趋光灯下的蛾群纠缠、融合成的下级怪人。扑向霓虹灯下的人，翅膀落下发光的鳞粉。 |
| `kaijin_jelly_d` | 静海水母·D | D / 虎 | `electric_arc`, `sonic_ray`；中距离电/声 | 涨潮时在废弃变电所里浮肿的维修工，下半身化成半透明伞盖。它借电缆里的残余电流发声，走过积水的人会听见自己的名字。 |
| `kaijin_mantis_c` | 百目螳螂·C | C / 鬼 | `gale_slash`, `gale_step`, `gale_flurry`；高速连斩 | 一个被废弃舞台的刀片道具割伤后，在旧剧场里长出复眼与镰臂的怪人。它喜欢在灯架间无声地跳来跳去，一双镰臂收拢时像合十。 |
| `kaijin_painter_b` | 回廊画师·B | B / 鬼·上 | `gravity_hammer`, `brute_slam`, `brute_quake`；重击/震地 | 「回廊」招来的落选画师，在自己的作品里给自己画了一张不会老的脸。他挥笔时会把画布上的重力带到现实，走廊里的灯会一盏盏熄灭。 |
| `kaijin_tailor_a` | 无面裁缝·A | A / 龙 | `space_lance`, `brute_rift`, `shadow_blades`, `shadow_step`；突袭/破空 | 「回廊」里最沉默的干部。他从被遗弃的婚纱与校服里收集“脸”，再一针一线缝到客人身上。没人记得他原本长什么样——只记得他手里的金线从不打结。 |
| `kaijin_thousand_face_s` | 千面怪人·S | S / 神 | `space_cut`, `electric_storm`, `gale_vacuum`, `brute_rift`；范围压制 | 怪人结社「回廊」的支配者，曾经是湾岸都心的一名替身演员。他把每个曾给自己一句差评的人的脸都收进“面具”，如今已能在一座城里同时演完所有人。传说只要还看得见他的第一张脸，就能找到他的真身。 |

## 5. 图鉴：6 个怪物（独立 geo 模型）

每只怪物都是**自己的 GeckoLib geo 模型**（不是 humanoid 换皮）；骨骼沿用 `body / head /
right_arm / left_arm / right_leg / left_leg` 这组通用名，因此 humanoid 的动画控制器可以直接驱动，
并各自增加 `tail / crown / legs / wing` 等额外骨骼。

| id | 名称 | 等阶 / 灾害 | 模型结构 | 技能与 AI | 设定 |
|---|---|---|---|---|---|
| `beast_ratking_e` | 垃圾桶鼠王·E | E / 狼 | 四足鼠身 + 三尖垃圾王冠 + 长尾；17 个 cube | `basic_strike`, `brute_jab`；贴脸 | 旧城后巷的废弃垃圾站里，几十只老鼠被裂隙渗出的异质黏合成一体；尾巴缠成一只会走的“王冠”。护食、怕光，只威胁得到拾荒者。 |
| `beast_slug_d` | 下水道蛞蝓·D | D / 虎 | 长条软体 + 双触角眼柄 + 尾节 | `brute_jab`, `gale_slash`；贴脸缠斗 | 在下水道与排水沟的油脂层里长到犬只大小，外壳沾满腐蚀性黏液。它爬过的地方会泛起酸味和一层蓝绿色水光。 |
| `beast_barnacle_c` | 沉船藤壶·C | C / 鬼 | 钙壳蟹身 + 双螯 + 壳顶藤壶；举盾 | `brute_slam`, `gale_wall`, `harden_shock`, `gale_bind`；`guard` | 从潮汐湾沉船的龙骨上剥落、爬上岸的藤壶群。它们分泌的钙质连成厚壳，壳缝里透出橘色荧光。 |
| `beast_emberbug_b` | 熔核臭虫·B | B / 鬼·上 | 六足甲虫 + 背甲熔核 + 角；举盾 | `brute_slam`, `brute_sweep`, `gravity_hammer`, `gravity_crush`；`guard` | 栖身于城市供热管网的甲虫群，吃下裂隙残渣后在背壳里结成一颗暗红“熔核”。被打碎时熔核会漏出高温浆液。 |
| `beast_dragonfly_a` | 天坠龙虱·A | A / 龙 | 长腹蜻蜓 + 四片宽翼（前后翅）+ 复眼；高速 | `gale_vacuum`, `gale_wall`, `gale_sweep`, `gale_step`；`evade` | 写字楼玻璃幕墙外悬着的一只翼展数米的“蜻蜓”。它从高空俯冲时会把周围的空气抽干，再一口气吐下——玻璃和雨伞一起碎成细线。 |
| `beast_abyss_whale_s` | 渊鲸·S | S / 神 | 巨鲸身躯 + 腹褶 + 胸鳍/尾鳍 + 旧航图刻纹；大型 | `gale_vacuum`, `electric_storm`, `gale_wall`, `gale_bind`；`guard` | 潮汐湾港区外海曾沉没的一条白鲸，被裂隙底的旧时代潜艇残骸刺穿后重新游回岸上。它的皮肤上刻满会发光的航图，鸣叫时整片港区的水雾都会倒流进它的呼吸孔。 |

统计（`/dsh enemy selftest` 日志）：**敌人 22 = 旧失控觉醒者 10 + 怪人 6 + 怪物 6**，错误 0。

## 6. 参考 JujutsuCraft：怪物模型与人形模型战斗

参考对象（本地 Forge 1.20.1 模组，仅拆解结构、未复制资源）：
`JujutsuCraft-ver51-forge-1.20.1.jar`（作者 MCreator 工程）。

### 6.1 它怎么做模型

- `assets/jujutsucraft/geo/` 有 **159 个独立 `.geo.json`**：每只咒灵 / 式神 / 角色都有自己的模型
  （`cursedspirit0_*`、`cursedspirit1_*`、`divinedogtotality` …），而不是所有怪都套同一个玩家模型。
- `client/renderer/*` 为每个实体配一个 `DynamicGeoEntityRenderer` 子类（`getRenderType`、
  `preRender`、`getDeathMaxRotation`），由 GeckoLib 读取各自 geo 与纹理。
- 模型用 **512×512 级图集**与 `texture_width / texture_height` 对齐 UV；几何不是纯方块人，
  而是多块拼出的兽形（躯干、头、颈、四肢、翼、尾等骨骼）。
- 人形角色用 `clothes_*` / `biped` 等专用 geo（同样走独立模型），不是通用 humanoid 换皮。

### 6.2 它怎么做人形战斗

From `net.mcreator.jujutsucraft.entity.CurseUserEntity`（同类还有 `ItadoriYujiEntity` 等）：

- 实体实现 `GeoEntity`；网络同步一个 `ANIMATION` 字符串字段 + 本地 `animationprocedure`。
- `registerControllers` 注册三组控制器：
  1. **movement**：按 `state.isMoving()` 在 idle / walk / run 间切换；
  2. **attacking**：监听 `swinging` / `lastSwing`，出拳时播放 `punch_right` 等攻击动作；
  3. **procedure**：播放服务端同步过来的技能/受击/处决动画（`setAnimation(animationprocedure)`）。
- 攻击动画在**挥击开始**时就触发（`swing` 先于 `doHurtTarget`），而不是等伤害数字出来才播；
  技能动作由服务端同步，客户端只负责播放；动作名按招变化，不是所有人共用“cast”。

### 6.3 我们原来的问题

- 12 只异常体全部复用 `geo/humanoid.geo.json`，但 `humanoid.geo.json` 的 UV 是
  **Bedrock box-UV**（`body uv(0,0)`、`head uv(24,0)`、`rarm uv(0,20)`… 每个 box 展开成
  `2*(w+d) × (h+d)` 的图集），不是玩家 64×64 皮肤布局；
- `kaijin_pack.py` 第一版按玩家皮肤（头 8,8 / 身子 20,20 / 手臂 44,20 …）画贴图，于是
  人形模型的脸跑到躯干、四肢花纹错位，实机看起来像「模型坏了」；
- 6 只「怪物」也套 humanoid，轮廓完全不像怪物；没有独立模型与图集。

### 6.4 本次修正

1. **怪人**（6 个）：重写 `make_kaijin_skin`，按 `humanoid.geo.json` 的 box-UV 直接画 64×64
   图集：正面/背面/顶/底/左右六个面按真实 UV 摆放（见 `KAIJIN_FACES`），
   眼睛画在 head 的 `front` 面（`u+d, v+d`），不再使用玩家皮肤布局。
2. **怪物**（6 个）：新建 `tools/kaijin_models.py` → `assets/dushiyineng/geo/kaijin/*.geo.json`
   + 256×256 程序化图集。每个模型是独立的多块几何（鼠、蛞蝓、藤壶蟹、熔核甲虫、龙虱、渊鲸），
   每块分配独立 UV 并自动排进图集；`Beast._faces` 按 Bedrock 公式计算六个面。
3. **骨骼兼容**：怪物模型的四肢仍叫 `right_arm / left_arm / right_leg / left_leg`，所以
   `humanoid.animation.json` 的 idle / walk / attack / cast / hurt / death 继续生效；
   额外骨骼（crown/tail/legs）保持静止，不影响现有控制器。
4. **人形战斗节奏**：`DshHostileNpcEntity` 把 `attack` 动画从 `doHurtTarget()` 移到
   `swing(InteractionHand)` —— `MeleeAttackGoal` 先 `swing()`、再 `doHurtTarget()`，动画比
   伤害早半拍；技能起手仍由 `SkillCaster` 的广播在客户端触发 `cast`（等价它们 procedure 同步）。
5. 保留 `humanoid` 的 movement controller（idle/walk）与 action controller（triggerable
   attack/cast/hurt/death），不引入额外依赖，不改 Renderer 类型（仍 `DshGeoModel` +
   `DshHostileNpcRenderer` 按实体数据读路径）。

> 借鉴边界：只参考了它的资产组织、UV/控制器思路与动画触发时机；模型几何、贴图、动画与
> 代码全部为本模组原创（程序生成），没有从该 jar 复制任何文件。

## 7. 获取与遭遇

- 图鉴：`/dsh enemy info kaijin_moth_e`（或任意新 id）→ 等阶、怪人/怪物、灾害等级、缩放面板、lore。
- 生成：`/dsh enemy spawn <id>` 或 `/dsh enemy spawn <id> <x> <y> <z>`；`/dsh enemy list` 查看当前。
- **怪人回廊**（新秘境 `dushiyineng:kaijin`，`/dsh realm list` 可见）：
  - 通过 `rift_guide` 对话新增选项「进怪人回廊（A 级起，6 波，E→S 连战）」进入，或
    `/dsh realm enter kaijin`；需要 A 级登记等级（`/dsh assess force` 可快速测试）；
  - 6 波连战：E 灯蛾+鼠王 → D 水母+蛞蝓 → C 螳螂+藤壶 → B 画师+臭虫 → A 裁缝+龙虱 →
    S 千面+渊鲸；总时长 360 秒，冷却 180 秒；
  - 奖励：绿宝石 24、钻石 6、异能结晶 ×6、记忆合金 ×3、相位碎片 ×2、零核 ×1，
    开发进度 200、属性点 4（`realm/kaijin.json`）。
- 原有 5 个秘境、旧城风波、缓冲区裂隙的波次不变；新怪人只从怪人回廊与命令进入。

## 8. 数值与验收

- 新增敌人面板遵循既有 `CombatRank` 乘数；`/dsh selftest balance` 实测同阶击杀均值：
  `E=11.7 D=10.5 C=8.8 B=6.0 A=5.0 S=4.0`（按等阶严格递减，S ≤ 6；新怪人/怪物与原 10 个
  同阶敌人混算后仍通过 `balance-test`）。
- `/dsh enemy selftest`：22 条、怪人 6、怪物 6、旧觉醒者 10、错误 0（每只新敌都有
  与等阶匹配的 threat、非空 lore、合法主阵营、合法技能与掉落）。
- `/dsh selftest ai`：`[ai-test] 错误数=0`（22 个敌人的射程/权重/条件/守卫/闪避全部过）。
- `/dsh selftest realm`：模板 6、维度 true、场地搭清 true、引用错误 0。
- 实机（`kaijin-test`）：
  - 怪人回廊可进入，第 1 波生成 `霓虹灯蛾·E ×2 + 垃圾桶鼠王·E`；
  - `/dsh enemy info` 正确输出千面怪人 / 渊鲸 / 霓虹灯蛾的等阶、灾害等级、面板与 lore；
  - 6 个怪人 humanoid 皮肤已按新图集显示（百目螳螂：青绿甲壳 + 品红复眼 + 胸甲横纹）；
  - 6 只怪物独立模型逐一生成成功：鼠王有王冠与长尾；水母蛞蝓有双触角眼柄；藤壶有双螯与
    厚壳；熔核甲虫有背核与角；龙虱展开四翼；渊鲸为深蓝巨躯（见 `design/kaijin-roster.png`）。
  - `kaijin-test` 已删除、客户端已关闭；用户世界未动。
- `.screenshots/kaijin-v3/` 保留本轮验收截图（gitignore）。

## 9. 变更文件

- 新增：`tools/kaijin_pack.py`、`tools/kaijin_models.py`、`design/kaijin-codex.md`、
  `design/kaijin-roster.png`、`design/kaijin-humanoid-atlas.png`；
- 新增：`data/dushiyineng/faction/{kaijin,mutant}.json`、`data/dushiyineng/realm/kaijin.json`；
- 新增：12 个 `data/dushiyineng/enemy/{kaijin_*,beast_*}.json`；
- 新增：6 个 `assets/dushiyineng/geo/kaijin/*.geo.json`、12 张 `textures/npc/geo/{kaijin_*,beast_*}.png`；
- 修改：`EnemyDefinition`（+threat/+lore）、新 `ThreatLevel`、`EnemyService.selftest`、
  `DshCommands`（`enemy info`）、`DshHostileNpcEntity`（swing 触发 attack）、
  `dialogue/rift_guide.json`、5 个旧阵营关系；
- 改名：`fabric.mod.json` name → **都市异能：新生**；`DshGear` / `DshItems` 创造标签、
  `zh_cn` 键位分类 → 都市异能：新生；`en_us` 键位分类 → Dushi Yineg: Rebirth；description 更新。
