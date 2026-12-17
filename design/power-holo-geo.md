# 发电系统 · GeckoLib geo 全息简洁版（V5）

日期：2026-12-17（V4）/ 2026-12-18（V5 风力多块）  
对应提交：`feat(power): 发电系统 GeckoLib geo 全息动画模型`（紧随 `ae8e1fa`）

![发电系统五台设备与夜景](power-holo-geo.png)

## 1. 为什么重做

上一版（V3 静态 JSON）把五台设备做成了「黄黑警示条 + 黄铜 + 玫红 + 大徽章/文字面板 +
几十个 cube」的堆砌，结果：

1. 过于花哨、信息噪声大，不像全息设备；
2. 只是静态方块模型，没有 AcademyCraft-Reborn 那种风机转动 / 舱体活动 / 全息屏；
3. **底座小于 16×16**（10–14 宽），从上方看会露出方块下面的方块 —— 用户反馈
   「当前模型底座会透视下方方块」。

本轮按用户要求改成 **GeckoLib geo 动画版**，并按「全息简洁、看起来舒服」重画。

**V5 追加（用户反馈：风力发电装置太小）**：AcademyCraft-Reborn 的风力发电机是
`WindGenBase + 可堆叠 WindGenPillar（≥20 节才算完整）+ WindGenTop` 的多块高塔，
顶部扇叶半径约 1.6 格；我们的单方块 V4 只有 1 格高、0.31 格半径，确实太小。
V5 把风力涡轮机改成 **5 格高多块结构**：底座（电网节点/BER/动画在底座）+ 3 节塔杆占位 +
1 节顶舱占位；塔杆/顶舱不可见但带细柱碰撞与整套拆除逻辑；转子半径 0.94 格、
整体约 5.4 格高，并改用 2 格宽叶片 + 更高对比的白青材质。详见 §8。

## 2. 参考 AcademyCraft-Reborn（MohistMC/AcademyCraft 的 1.21.1 分支）

看了 `build/ref-academy-reborn` 里发电相关实现（本地参考，仅读结构、未复制资源）：

- **WindGenBase / Pillar / Top**：独立的风机基座 / 塔杆 / 顶部机舱模型；塔杆与基座分块，
  顶部有旋转的扇叶；`WindGenBaseRenderer` / `WindGenTopRenderer` 按 facing 旋转；
- **SolarGen**：独立的光伏组件模型 + `SolarGenRenderer`，板面可追踪阳光；
- **AbilityDeveloper**：独立的大舱体（pod）模型，带开启 / 关闭 / 站立 / 躺下状态动画，
  舱体玻璃进行开合缩放（`opening` / `closing` / `standing` / `lyingDown`）；
- 当前上游的方块渲染主要用原版 `ModelPart` + `AnimationDefinition` 驱动（其仓库里也保留了
  `geckolib/models/block/ability_developer.json` 历史资源）；本质都是**每台设备独立建模 +
  独立动画状态**，而不是用一个方块图标硬贴。

本次保留这种「每台设备独立造型 + 独立动画 + 朝向」的思路，并按你指定的
**GeckoLib 4.9.6 geo + GeoBlockRenderer** 落地（项目已经依赖 GeckoLib，也能直接复用
现有的 `GeoModel` / 动画资源流程）。

## 3. 设计语言：全息简洁 Holo Clean

| 项目 | V3 静态版（已废弃） | V4 geo 版 |
|---|---|---|
| 主色 | 青 + 玫红 + 黄铜 + 警示黄黑 | **深海军蓝拉丝钢 + 浅冰蓝陶瓷 + 单一冷青全息光** |
| 表面 | 大徽章、`ESPER/13` 文字牌、大量线缆/散热片 | 无文字、无徽章；只保留细缝、倒角、极细导光条 |
| 体量 | 44–70 个 cube/台，噪声很大 | **10–30 个 cube/台**，一眼能看出是什么设备 |
| 光 | 发光条多且饱和 | 只在焦点发光：转子白青叶片、光伏板冷青前缘、电池 3 段电量条、中继塔菱形光珠与环、开发机扫描环 + 屏幕 |
| 底座 | 10–14×8–10，边缘露出下层方块 | **全部 16×16 不透明底板**，完整盖住方块底面 |
| 动画 | 无 | 每台都有独立 `idle` 骨骼动画（见 §4） |
| 朝向 | 无 | 新增 `facing`（玩家放置时正面朝玩家），GeckoLib BER 按 facing 旋转 |

全息亮度：不使用 translucency（会造成半透明排序穿帮），而是 **`entitySolid` 不透明渲染 +
渲染时把 packedLight 提升到 full-bright `0xF000F0`**。图集按「所见即所得」的深蓝钢与冷青光
显示：白天干净，夜里依然保持同一套冷青发光（夜景测试见上图像素）。

## 4. 五台设备

| 设备 | 立方体 | 造型 | `idle` 动画 |
|---|---|---|---|
| `wind_turbine` 风力涡轮机 | 30（V5） | **5 格高多块结构**（底座 + 3 节塔杆 + 顶舱）：16×16 深色底座 + 冷青方环；三节细拉丝钢塔杆（每 16 单位一圈浅钢抱箍 + 贯穿冷青导光条，正好落在结构方块边界）；顶舱为放大版圆角机舱 + 顶盖 + 后罩；前法兰三叶转子（**2×15×1 白青叶 ×3**，120° 分布，轮毂中心 y71.5，转子半径 ≈0.94 格），整体约 5.4 格高 | `rotor` 绕 Z **8 s / 圈** 匀速旋转 |
| `solar_array` 光伏阵列 | 10 | 16×16 深色底板 + 钢框基座；单柱浅钢追踪支架 + 浅钢抱箍；斜置双联光伏板（-22.5° 静倾角），玻璃蓝网格电池片 + 浅钢边框 + 前缘冷青条 | `panel` 绕 X 在 **-22.5° ↔ -19.5°** 之间缓慢追踪（相对静倾角 +3°，**10 s** 来回） |
| `battery_bank` 储能电池组 | 17 | 16×16 底板 + 两段深蓝机柜（深色腰线 + 浅钢顶盖 + 两侧浅钢轨）；正面 2 条亮 + 1 条短的冷青电量条（约 2/3 电量）；顶部 1×1 方环 + 居中全息光珠 | `ring` 绕 Y 慢转 **16 s / 圈**；`orb` 上下轻浮 0.4 格（2 s 一周期） |
| `grid_relay` 城市电网中继塔 | 18 | 16×16 底板 + 冷青方环；细钢塔杆 + 抱箍；三片绝缘盘 + 两段冷青光间隙；悬浮菱形光珠；菱形全息环（4 条 8×1×1 细梁绕 Y 45°） | `halo` 12 s 慢转一圈；`orb` 自转 720° + 上下轻浮 |
| `ability_developer` 能力开发机 | 19 | 16×16 底座 + 轻瓷坐垫台（顶面同心冷青环）+ 前缘灯；两根细钢柱 + 深色背板 + 顶梁；轻瓷座椅 + 深蓝布垫靠背；背板上悬浮全息屏（极简 UI：三条数据条 / 小菱形 / 折线）；腰部菱形扫描环 | `ring` 14 s 慢转一圈；`screen` 上下轻浮 0.25 格（7 s 周期） |

所有模型：`x/z ∈ [-8, 8]`、`y ∈ [0, 16]`（16 单位 = 1 方块，与 GeckoLib 的 /16 渲染一致）；
立方体尺寸均为整数单位；`root` 之外的动画骨骼只有 `rotor`、`panel`、`ring`、`orb`、`halo`、`screen`。

## 5. 实现

### 5.1 方块的朝向与渲染形态

`PowerBlock`：

- 新增 `FACING = BlockStateProperties.HORIZONTAL_FACING`；
- `getStateForPlacement` → `context.getHorizontalDirection().getOpposite()`（正面朝玩家）；
- `createBlockStateDefinition` 注册 FACING；`RenderShape.ENTITYBLOCK_ANIMATED`；
- `blockstates/<id>.json` 生成 `facing=south/east/north/west` 四个变体（south 为模型正面 +Z）。

已有存档中的旧方块读取为默认 `facing=north`；玩家重新放置即得到正确朝向。

### 5.2 GeckoLib 方块实体

`PowerBlockEntity implements GeoBlockEntity`：

- `AnimatableInstanceCache`（`GeckoLibUtil.createInstanceCache`）；
- 一个 `idle` 控制器：`new AnimationController<>(this, "idle", 0, state -> state.setAndContinue(IDLE))`；
- `RawAnimation.begin().thenLoop("idle")`；动画时间由 GeckoLib 的 block entity tick 驱动，无需
  服务端同步包或额外 ticker；
- 原有 `stored / research / active` 电网数据与 `PowerGridService` 完全不变。

### 5.3 模型与渲染器

`src/client/java/com/dushiyineng/client/power/`：

- `PowerGeoModel extends GeoModel<PowerBlockEntity>`：按 `kind().id` 返回
  - `geo/power/<id>.geo.json`（-geo）
  - `textures/block/<id>.png`（256×256 box-UV 图集）
  - `animations/power/<id>.animation.json`
  - `getRenderType` → `RenderType.entitySolid(texture)`（不透明、写深度、关闭透过/排序穿帮）
- `PowerGeoRenderer extends GeoBlockRenderer<PowerBlockEntity>`：
  - `getFacing` 显式读取 `PowerBlock.FACING`（不依赖 GeckoLib 默认方向属性表的版本差异）；
  - `rotateBlock` 显式映射：south=0°、east=+90°、north=180°、west=270°；
  - `render(...)` 覆写，把 `packedLight` 设为 `0xF000F0` 实现全息自发光（见 §3）；
  - 在 `DushiyinengClient` 注册到 `DshBlockEntities.POWER_NODE`（与 CityBillboard 的 BER 并列）。

### 5.4 资源生成器（可重复执行）

`tools/power_geo.py` 一条命令生成：

- `geo/power/<id>.geo.json`：五台设备的 geo（中心坐标，含动画骨骼）；
- `textures/block/<id>.png`：256×256 box-UV 图集（深蓝钢 / 金属 / 浅瓷 / 冷青 /
  光伏玻璃 / 布垫 / 叶片 / 屏幕 等简洁材质，按面法线做柔和明暗）；
- `animations/power/<id>.animation.json`：`idle` 动画关键帧；
- `models/block/<id>.json`：**从同一 geo 自动转换的静态物品模型**（box-UV → 面 UV；
  风机 ±120° 叶片在物品中折成 ±45° 三叶扇；继承 `minecraft:block/block` 的标准 display）；
- `blockstates/<id>.json`：四个 facing 变体；
- `build/power-geo-atlases.png`：图集总览。

旧的 V3 生成器（`tools/power_models.py` / `tools/power_textures.py`）与
`textures/block/power/*` 临时材质已删除；`textures/block/{wind_turbine,...}.png` 现在就是
新的 256×256 图集（旧路径复用）。

## 6. 验收

- `gradlew build` → **BUILD SUCCESSFUL**；jar 5.74 MB；客户端日志无模型/贴图加载错误。
- 实机（`power-test` 世界，干净天空平台；仅测试用，验收后已删除）：
  - 五台设备逐一生成、正面（facing=south）观察：造型、渐变、冷青光、底座完整；
  - **底座不再透视下方方块**：底座改为 16×16 深色底板 + `entitySolid` 不透明渲染；
    清空周围后平台灰色地面不再从底座中透出（见 `design/power-holo-geo.png`）；
  - 全息自发光：正午与午夜都保持同样的冷青观感（夜景图在联系表右下）；
  - 物品栏：五台设备的物品模型来自同一 geo 的静态转换；创造标签/手里可正常显示；
  - 动画：对相邻 ~1.8–3 s 的两帧做像素差（区域）：风轮 10.99%、中继环 10.67%、
    电池 10.66%、开发机 6.77%、光伏 1.15%（±3° 的缓慢追踪，像素变化较小属预期）；
  - GeckoLib 日志/资源加载无错误。
- 旧的 `power-test` 测试世界已删除；用户世界「新的世界」未触碰。

## 7. 变更文件

- 新增：`tools/power_geo.py`、`design/power-holo-geo.md`、`design/power-holo-geo.png`；
- 新增：`assets/dushiyineng/geo/power/*.geo.json`（5）、`animations/power/*.animation.json`（5）；
- 修改：`assets/dushiyineng/textures/block/{wind_turbine,solar_array,battery_bank,grid_relay,ability_developer}.png`
  （改为 256×256 图集）、`models/block/*.json`（静态物品模型）、`blockstates/*.json`（facing）；
- 修改：`PowerBlock.java`（FACING + placement + ENTITYBLOCK_ANIMATED）、
  `PowerBlockEntity.java`（GeoBlockEntity + idle controller）、
  `DushiyinengClient.java`（注册 POWER_NODE 的 GeckoLib BER）；
- 新增客户端：`PowerGeoModel.java`、`PowerGeoRenderer.java`；
- README 增加「全息发电系统」与本文档链接。

## 8. V5：风力涡轮机放大为 5 格高多块结构（参考 AcademyCraft-Reborn）

### 8.1 AcademyCraft 的风机到底多大

再细看 `build/ref-academy-reborn`（对应 GitHub `MohistMC/AcademyCraft` 1.21.1 分支）：

- `WindGenBaseBlock` → `WindGenPillarBlock` × N → `WindGenTopBlock` 三段式多块结构；
  `WindGenBaseBlockEntity.updateState()` 从底座上方扫描，**`pillars >= 20` 且找到 Top
  才算 `COMPLETE`**（上限 64 节），否则是 `NO_TOP` / `BASE_ONLY`——完整风机是 22 格以上的高塔；
- 基座 / 塔杆的碰撞体只有 `3.57/16 .. 12.43/16`（中间约 0.55 格宽）的细柱；
  `WindGenBaseRenderer` 把塔杆模型缩放到 15/16 高再渲染；`WindGenTopRenderer` 单独渲染顶舱，
  并在 `hasFan` 时把扇叶绕 Z 轴以 `ageInTicks * 5°` 旋转；
- 顶舱的 VoxelShape 中主机舱是 `x1..15、y1..15、z12..29`（约 2 格长的机舱），
  扇叶半径为 1 格以上；相比我们 V4 的单方块风机（整台只 1 格高、转子 0.31 格半径），
  视觉差距明显 —— 用户反馈「太小了」成立。

### 8.2 本模组的 V5 做法

没有照搬 20+ 节的超高塔（那会需要 20 个实体方块、20 次碰撞检查与更复杂的多块依赖），
而是保留 AC 的「**底座 + 多节塔杆 + 顶舱**」结构，压缩成 **5 格高**：

```
y+4   wind_turbine_top        顶舱占位（不可见；模型由底座 BER 绘制）
y+3   wind_turbine_tower      塔杆占位
y+2   wind_turbine_tower      塔杆占位
y+1   wind_turbine_tower      塔杆占位
y+0   wind_turbine            底座（PowerBlock / POWER_NODE / GeckoLib BER / 动画）
```

- **底座**：仍是原来的 `dushiyineng:wind_turbine`，拥有方块实体、电网节点、GeckoLib
  geo 与 `idle` 动画；该模型（`geo/power/wind_turbine.geo.json`）现在从底座一直画到
  y≈86.5 单位（约 5.4 格高）：3 节塔杆（每 16 单位一圈浅钢抱箍，正好在结构方块边界）、
  放大顶舱（y68..76）、轮毂（y71.5）、**三片 2×15×1 白青叶片**（半径 ≈0.94 格，
  比 V4 的 0.31 格大 3 倍）。共 **30 个 cube**，图集仍 256×256。
- **塔杆 / 顶舱占位块**：新增 `wind_turbine_tower`（3 节）与 `wind_turbine_top`（1 节），
  `WindPartBlock`：`RenderShape.INVISIBLE`、无方块实体、无物品、无掉落表；碰撞体为
  中间 3/16 的细柱（顶舱 8/16），可以走近/绕行，不挡路；右键任意一节转发到底座，
  打开同一个城市电网终端。
- **放置**：`PowerBlock.getStateForPlacement` 对 WIND 检查上方 4 格是否可替换（不够净空
  则不放置）；`setPlacedBy` 自动补齐 3 节塔杆 + 顶舱（还是一件物品）。
  实机用右键放置验证：`BASE_OK / TOWER1_OK / TOWER2_OK / TOWER3_OK / TOP_OK`。
- **拆除**：`WindPartBlock.onRemove` → `findBase` 找到底座 → `removeTower` 一次拆掉 5 格
  并掉落 1 个风力涡轮机；`PowerBlock.onRemove` 在底座被拆时清理 4 节占位块（不掉落重复物品）。
  带 `cleaning` 递归守卫；实测拆中间塔杆后 5 格全空、背包外只生成 1 个物品；
  实测拆底座后 `TOWER_CLEANED / TOP_CLEANED`。
- **物品图标**：5 格高的模型直接当 GUI 图标会过长；`models/item/wind_turbine.json` 改为
  `item/generated` 的 **64×64 全息徽标** `textures/item/wind_turbine_icon.png`
  （深蓝玻璃底 + 冷青圆环 + 三叶白青转子 + 细塔杆/底座，颜色与 3D 模型一致）。
  原版方块模型 `models/block/wind_turbine.json` 只保留 `particle` 贴图；世界渲染完全走
  geo + BER。塔杆/顶舱的 blockstate 也指向该粒子模型（`RenderShape.INVISIBLE`）。
- **朝向**：整体跟随底座 `FACING`（放置时正面朝玩家）；塔杆/顶舱无朝向状态。
- 其余 4 台设备的模型/动画/物品图标保持不变。

### 8.3 V5 验收

- `gradlew build` → BUILD SUCCESSFUL；客户端日志 0 个 ERROR / 模型贴图加载错误；
- `power-test` 世界新建天空平台：创造模式给出 `dushiyineng:wind_turbine`，右键成功放置
  5 格结构（逐格断言全部 OK）；
- 拆除中间 `wind_turbine_tower` → 底座/塔杆/顶舱全部变空气并生成 1 个掉落物；
  拆底座 → 上方 4 节全部清理；
- 高空视角（`design/power-wind-multiblock.png` 右图与 `design/power-holo-geo.png`）：
  完整高塔 + 三叶转子清晰可见，不再是单方块小玩具；
- 动画仍为 `rotor` 8 s/圈；全息 full-bright、16×16 底座不透视保留；
- `power-test` 测试世界验收后已删除；「新的世界」未动。

### 8.4 V5 变更文件

- 新增：`src/main/java/com/dushiyineng/block/WindPartBlock.java`；
- 修改：`DshBlocks.java`（注册 `wind_turbine_tower` / `wind_turbine_top`）、
  `PowerBlock.java`（净空检查 / 自动补齐 / 拆除清理）、
  `PowerGeoRenderer.java`（V5 移除了不适用的旧包围盒钩子；保持 getFacing/rotate/full-bright）；
- 重新生成：`geo/power/wind_turbine.geo.json`（30 cubes，5 格高）、
  `textures/block/wind_turbine.png`（新图集）、
  `models/item/wind_turbine.json`（2D 图标）、`textures/item/wind_turbine_icon.png`、
  `models/block/wind_turbine.json`（粒子用）、
  `blockstates/wind_turbine_tower.json`、`blockstates/wind_turbine_top.json`；
- 文档：`design/power-wind-multiblock.png`（V4/V5 同角度对比）、
  `design/power-holo-geo.png` 更新；lang 增加两节占位的名称。
