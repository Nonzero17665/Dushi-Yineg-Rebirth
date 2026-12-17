# 发电系统 · GeckoLib geo 全息简洁版（V4）

日期：2026-12-17  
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
| 体量 | 44–70 个 cube/台，噪声很大 | **10–21 个 cube/台**，一眼能看出是什么设备 |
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
| `wind_turbine` 风力涡轮机 | 21 | 16×16 深色底座 + 浅钢顶盘 + 4 条冷青方环；细拉丝钢塔杆（浅钢抱箍 + 极细导光条）；低压圆角机舱 + 顶盖 + 后罩；前法兰三叶转子（1×5×1 白青细叶片 ×3，120° 分布，发光轮毂） | `rotor` 绕 Z **8 s / 圈** 匀速旋转 |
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
