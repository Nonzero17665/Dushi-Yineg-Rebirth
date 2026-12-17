# 学园都市 · 湾岸都心 —— v2 实施记录 / 验收

> **2026-12-17 后续：v3 / P4 已续做**（蓝绿 31.45%、翡翠绿环、68 格林带、3 座副塔、16 个新模板、
> 542 栋建筑）。见 [city-map-v3-p4.md](city-map-v3-p4.md)。下文保留为 v2 基线记录。

> 日期：2026-12-17 · 对应方案 [city-map-v2-proposal.md](city-map-v2-proposal.md) · 概念图 [city-map-v2-concept.png](city-map-v2-concept.png)
>
> 用户确认：**「① 走 v2 滨水现代都市方向，按最高要求标准完成」**。
> 本文件记录真正落进 `dushiyineng:city` 的东西：数据、代码、系统迁移、验收与已知缺口。

---

## 1. 结果一览

| 项目 | 落地结果 |
|---|---|
| 世界生成 | `CityGridFeature` 重写为「**蓝图驱动**」：读 `bayfront_surface.bin.gz` 铺地表，再按 `bayfront_buildings.json` 放建筑 |
| 地表 | 2048×2048 蓝图；水面 **578,058** 格（13.8%）、公园绿地 **313,983** 格（7.5%）、人行道 **658,965** 格、道路+标线 **1,045,957** 格（24.9%） |
| 水系 | 东侧**澄湾**（月牙湾）+ 自西向东的**澄川** + 中央公园湖 + 月牙岛；跨河/跨海道路自动变成桥面 |
| 路网 | 环海高速 30 格 · 主干道 18–24 格 · 次干 15 格 · 支路 6 格 · 人行道 4 格外扩 · 黄色中线 + 白色车道虚线 |
| 建筑 | **515 栋**（56 个模板）：12 景 + 29 个命名服务设施 + 程序化街坊；最高 **云塔 170 格**（y64→234） |
| 12 景 | 云塔·观景台 / 中央车站 / 中央公园·市民广场 / 学园都市大学 / 市立图书馆·博物馆 / 滨海大剧院 / 国际会展中心 / 学园都市体育馆 / 星海摩天轮·游艇码头 / 河埠老街·钟楼 / 潮汐灯塔 / 学园之门·钟楼 |
| 新模板 | 6 个：`yunta`(32×32×170) `central_station`(64×64×32) `grand_theater`(48×48×28) `ferris_wheel`(48×48×68) `lighthouse`(34×34×48) `academy_gate`(20×44×24)；另复用 v1 新增的 `clock_tower / gymnasium / expo_center / old_town_gate / hub / institute / observatory / tv_station / health_station` 等 |
| 交通 | 4 条线 **31 站**：M1 学园线 7 · M2 中央线 8 · M3 湾环线 10 · T1 滨海观光电车 6；`CityTransitService` 站位自动吸附到最近可走格 |
| 行人 / 车辆 | `CityRoadGraph` 重写为 **8 格网格 + 主连通分量** 的节点图；行人只走道路/人行道/广场/公园步道，不穿楼、不穿水；公交与湾环线列车按线路站点自动寻路（实测 4 公交 + 2 列车） |
| NPC | 29 个锚点（19 个原 NPC + 10 个地标员工）；全部按新建筑位置重排并逐点位检查「地板实心、脚下三格空气」 |
| 旧城 | 老城 = 河埠（x −1024…300 / z 120…600）；B 级管制区 = **河埠东·旧城废墟**（x 0…300 / z 360…560）；旧城三波事件移到三座 `ruin` 旁 |
| 自测 | `/dsh selftest city` → **0 错误**：`[city-test] 湾岸都心不变量通过` |
| 地图屏 | `/dshdev map`：`design/city-map-v2-concept.png` 已同步为 `assets/dushiyineng/textures/gui/city_map.png`（3200×2010） |

验收截图见 `.screenshots/city-v2/`（10 张，见 §7）。

---

## 2. 蓝图：数据从哪来、怎么改

### 2.1 文件

| 文件 | 大小 | 内容 |
|---|---|---|
| `tools/city_map_v2_concept.py` | — | 概念总图绘制（浅色制图风；9 区、路网、地铁、12 景、右栏）。输出 `design/city-map-v2-concept.png` |
| `tools/city_blueprint_v2.py` | — | 从同一套几何生成**世界生成蓝图**：`bayfront_surface.bin.gz` + `bayfront_buildings.json` + 调试缩略图 |
| `src/main/resources/data/dushiyineng/city/bayfront_surface.bin.gz` | 64 KB | 2048² 地表码，gzip 压缩（原始 4,194,304 字节） |
| `src/main/resources/data/dushiyineng/city/bayfront_buildings.json` | 52 KB | 515 条建筑放置：模板名、原点（西北角）x/z、kind（landmark/service/fill）、name、w/h/d；`landmarks` 另有最终坐标 |
| `build/bayfront-blueprint-preview.png` | 调试 | 蓝图缩略图（色块=地表码，深色=建筑），改蓝图时先看它 |

**重生成命令**（每次改完概念几何后按顺序）：

```powershell
python tools/city_blueprint_v2.py
python tools/city_map_v2_concept.py
Copy-Item design\city-map-v2-concept.png src\main\resources\assets\dushiyineng\textures\gui\city_map.png -Force
```

> 新地标的 NBT 由 `tools/citygen.py` 的 `build_yunta / build_central_station / build_grand_theater /
> build_ferris_wheel / build_lighthouse / build_academy_gate` 生成；`build_landmarks()` 现在会调用它们。
> **注意**：直接 `python tools/citygen.py` 会重生成全部模板（旧模板的 billboard `ad` 用 Python 随机 hash，
> 可能被改写）；只补新模板时请单独调用对应 `build_*()`。

### 2.2 地表码（`bayfront_surface.bin.gz`，1 格 = 1 字节，行优先 `z*2048+x`）

| 码 | 含义 | 生成方块（y=64） |
|---|---|---|
| 0 | 城市铺地 | light_gray_concrete |
| 1 | 水面（y64 空气、y63 水） | water |
| 2 | 公园草地 | grass_block（+ 按 hash 自动种橡树/白桦/樱花） |
| 3 | 沙滩 | sand |
| 4 | 老城铺地 | stone_bricks |
| 5 | 学园城铺地 | smooth_stone |
| 6 | CBD 铺地 | polished_andesite |
| 7 | 广场景观铺地 | polished_andesite |
| 8 | 人行道 | smooth_stone（+ 路灯 / 行道树） |
| 9 | 公园步道 | dirt_path |
| 10 | 支路 | gray_concrete |
| 11 | 次干道 | black_concrete |
| 12 | 主干道 | black_concrete |
| 13 | 环海高速 | black_concrete |
| 14 | 白色标线 | white_concrete |
| 15 | 黄色标线 | yellow_concrete |
| 16 | 桥面（y64 路，y63 水） | black_concrete |
| 17 | 桥栏（y64 石，y63 水） | polished_andesite |
| 18 | 木栈道 | dark_oak_planks |
| 19 | 停车场 | gray_concrete |
| 20 | 市民广场（预留） | smooth_quartz_block |
| 22 | 滨水步道 | smooth_stone |

> 代码常量与上表一一对应：`BayfrontPlan.S_*`。

### 2.3 蓝图生成顺序（`city_blueprint_v2.py`）

1. 9 个片区铺底色（每区地表码 + `zone` 索引）。
2. 澄川绿岸、中央公园、滨海公园带、学园城草坪、光子谷绿轴、居住区公园 → 公园码；澄湾 + 澄川 + 湖 → 水码；近岸沙滩。
3. 公园步道（环湖、十字、滨海、滨河、学园城林荫道）→ 步道码；市民广场、云塔广场 → 广场码。
4. **支路**（每区一套 local 网格，裁掉公园/水面/广场）→ 次干 15 → 主干（宽度由 `ARTERIALS` 给出）→ 环海高速 30。
5. 人行道 = 道路膨胀 4 格；水上自动变桥面/桥栏（16/17）。
6. 标线：主干/高速黄中线虚线、白车道虚线；次干白虚线。
7. 可建地 = ¬水 ¬公园 ¬路 ¬人行道 ¬步道 ¬广场；**先放 12 景 + 命名设施，再程序化街坊填充**
   （8 格候选随机序列吸附：每点试 4 个模板，放得下就占位；每区有独立 `pool / step / margin / dens`）。
8. 输出 surface / buildings / 预览图。

### 2.4 12 景最终落位（blueprint `landmarks`）

| # | 名称 | 模板 | 中心 (x,z) | 尺寸(w×h×d) |
|---|---|---|---|---|
| 1 | 云塔·观景台 | yunta | (656,−68) | 32×170×32 |
| 2 | 中央车站·站前广场 | central_station | (252,−668) | 64×32×64 |
| 3 | 中央公园·市民广场 | 地形（湖/路/林/广场） | (−100,−110) | — |
| 4 | 学园都市大学 | academy | (−728,−620) | 32×29×32 |
| 5 | 市立图书馆·博物馆 | library（+civic_hall 博物馆） | (224,−140) | 32×25×32 |
| 6 | 滨海大剧院 | grand_theater | (396,382) | 48×28×48 |
| 7 | 国际会展中心 | expo_center | (556,474) | 64×24×64 |
| 8 | 学园都市体育馆 | gymnasium | (−790,−500) | 32×18×32 |
| 9 | 星海摩天轮·游艇码头 | ferris_wheel | (682,388) | 48×68×48 |
| 10 | 河埠老街·钟楼 | clock_tower | (−536,444) | 32×30×32 |
| 11 | 潮汐灯塔·港区 | lighthouse | (812,872) | 34×48×34 |
| 12 | 学园之门·钟楼 | academy_gate（横跨学园大道） | (−360,−300) | 20×24×44 |

命名设施（`kind=service`，锚点绑定）：
`bureau_hq` 管理局总部 (364,−692)、`police_station` (502,−760)、`fire_station` (540,−580)、
`hospital` 中心医院 (272,−416)、`bank` (642,−188)、`mall` 蓝马商城 (389,−172)、
`hotel` 湾岸大酒店 (628,100)、`tv_station` (656,64)、`hub` 换乘枢纽 (159,−480)、
`institute` 光子谷研究所 (−776,−236)、`observatory` (−760,−94)、`health_station` (−100,872)、
`training_hall` (−508,−548)、`dormitory` (−796,−614)、`cafeteria` (−512,−450)、
`market` 河埠市场 (−320,280)、`bus_terminal` (234.5,−607.5)、`power_station` (832,792)、
`water_tower` (−296,704)、`warehouse` (492,636)、`shop` (−154,712)、`clinic` (−256,764)、
`convenience` (−80,980)、`community_center` (−472,700)、`old_town_gate` (−380,500)、
`gateway` 空间枢纽 (96,−492)、`ruin_a/b/c` (58,450)/(160,450)/(222,490)。

---

## 3. Java 侧改动

### 3.1 新类 `BayfrontPlan`

`src/main/java/com/dushiyineng/city/BayfrontPlan.java`

- 懒加载 `bayfront_surface.bin.gz` 与 `bayfront_buildings.json`（classloader 资源；一次约 4 MB + 4 MB 建筑遮挡位图）。
- 常量：`HALF=1024`、`SIZE=2048`、`BASE_Y=64`，以及全部 `S_*` 地表码。
- API：`surface(x,z)`、`walkable(x,z)`（排除建筑、越界；= 人行道/广场/步道/路面/桥/栈道/停车）、
  `inBuilding(x,z)`、`nearestWalkable(x,z,maxRadius)`、`buildingsInChunk(cx,cz)`、`count(code)`、
  `landmarkBuildings()`、`templates()`。
- 启动日志：`[bayfront] 蓝图载入：515 栋建筑、56 个模板、11 个地标`。

### 3.2 `CityGridFeature` 重写

- `place()` 只做三件事：① 按蓝图铺地表（水/草/路/标线/桥…）；② 公园树（±3 格扫描以补全跨 chunk 树冠）、
  人行道路灯/行道树；③ 从 `plan.buildingsInChunk` 取建筑，把模板中落在当前 chunk 的方块写入。
- 树：橡树 60% / 白桦 20% / 樱花 20%；树冠 persistent 叶；路灯 = 磨制黑石 + 海晶灯；行道树带树池。
- 建筑：模板 NBT 读取/亮窗抽取/旋转/方块状态/BlockEntity 逻辑沿用 v1（`CityFacade.decorateLandmark` 仍用于 ≥48 格的非地标高楼）。
- 电梯：仅 32×32 标准楼且不在 `NO_AUTO_ELEVATOR` 里时注入 `CITY_ELEVATOR` 面板；
  新地标（云塔/车站/剧院/摩天轮/灯塔/学园之门等）不插。
- `validateAllTemplates(ServerLevel)`：现在校验蓝图 `templates()` 用到的全部 56 个模板；未知方块计错误。
- 旧的 128 格 `roadWidth/isRoad/isSidewalk` 已从新类移除（旧 `CityLayoutTable/layout.json` 不再是生成输入，仅作遗留代码保留）。

### 3.3 道路图 / 行人 / 车辆

- **`CityRoadGraph`** 重写：节点 = 8 格网格上的 `BayfrontPlan.walkable` 点；相邻节点整条 8 格线段都要可走（`canStep`）；
  先并查集求连通分量、**只保留最大分量**（实测 28,124 个可走节点中 24,995 个在主分量；否则公园孤立小径会让站点/行人走进死胡同）。
  `nodesNear`、`nearestNode`、`pathBetween`（BFS）、`route`（随机街道路线）接口保持不变，`CityPedestrianManager` 不用改。
- **`CityTransitVehicleService`**：`BUS_LINE="M1 学园线"`、`TRAIN_LINE="M3 湾环线"`；路径按站点 `pathBetween` 生成并按
  `ServerLevel` 缓存（避免每 tick 跑 BFS）。旧硬编码的 `TRAIN_PATH` 已删除。
- **`CityPedestrianManager`** 未改：仍在玩家周围维持 ≤48 个 `city_walker_*`，现在沿新道路图走。

### 3.4 线路 / 站点

`CityTransitService.STOPS` 改成 4 条线 31 站；`stop()` 用 `BayfrontPlan.nearestRoadside(target, ≤300)` 吸附到最近的
**人行道/路面/桥面**（不落建筑、不落水；避免吸到公园孤立小径），再用道路图 `nearestNode` 落到主连通分量节点。
每条线上一站/下一站逻辑不变（右键 transit 方块 → 同线下一点）。
换乘靠走到同一站的另一条线站牌（同名站：中央车站 / 学园城 / 梧桐里 / 潮汐湾 / 国际会展 / 星海广场 / 云湾站）。

| 线 | 站点 |
|---|---|
| M1 学园线 | 中央车站 → 市民中心 → 中央公园 → 云湾站 → 星海广场 → 国际会展 → 潮汐湾 |
| M2 中央线 | 学园城北 → 学园城 → 中央车站 → 学园大道 → 中央公园南 → 河埠 → 梧桐里 → 南城 |
| M3 湾环线 | 中央车站 → 学园城 → 光子谷 → 河埠 → 梧桐里西 → 梧桐里 → 潮汐湾 → 国际会展 → 星海广场 → 云湾站 → 中央车站 |
| T1 滨海观光电车 | 滨海公园北 → 星海广场 → 游艇码头 → 国际会展 → 渔人码头 → 潮汐湾 |

> 入口 `CityService.enter()` 会调用 `CityTransitService.ensureStops(city)`；每 100 tick 补一次未加载站点的 transit 方块。
> 实测 `中央公园` 站方块在 (−100,65,−110)，用 `world.findBlocks` 验过。

### 3.5 NPC 锚点 / 旧城 / 管制区

- `CityService.ANCHORS` 29 条全部重排（19 原 NPC + 10 地标员工）。逐条用脚本检查：
  `y0=地板实心，y1..y3=air`（室内 NPC）或 `sit on plaza/path`（广场 NPC）；坐标见 `CityService.java`。
- 实测广场锚点：`测定员`、`管理局守卫`、`裂隙引导员`、`守林人` 在传送后 ~15 s 内生成。
- `OldTownEventService.AREA` → `AABB(0,60,380 → 300,90,560)`；三波敌人位置改到三座废墟旁
  (`60.5,452.5)/(100.5,470.5)`、`162.5,452.5)/(196.5,470.5)`、`224.5,492.5)/(252.5,480.5)`（`findGround` 落地自适配）。
- `data/dushiyineng/zone/old_town_b.json` → 河埠东旧城废墟：x 0…300 / z 360…560，min_assessed 3 不变。
- `CityService.info()` 将显示蓝图建筑数/线路数。

### 3.6 客户端

- 恢复并保留 `CityMapScreen` + `/dshdev map`（v1 实现）；贴图换成 v2 概念图。
  实测：`/dshdev map` → 标题 `学园都市 · 城市总体规划`；1.0× 全图，滚轮最高 4×，左键拖动，R 复位，ESC 关闭。
- `DevelopmentClientCommand` 含 `map` 子命令。

---

## 4. 复现 / 验证步骤

```powershell
$env:JAVA_HOME='E:\MC MOD Creat\JDK\jdk-25.0.5.1+2'
.\gradlew.bat build --console=plain
```

1. 新世界（`baycity-test`，创造，开命令），觉醒后 `/dsh city enter` → 玩家在 `dushiyineng:city` (0.5,65,20.5)。
2. `/dsh selftest city` → `[city-test] 湾岸都心不变量通过`。
3. `/dsh city info` → 湾岸蓝图 515 栋 / 锚点 29 / 4 条线 31 站。
4. `/dshdev map` → v2 地图屏。
5. 实机巡览（`/tp`，`/time set noon`，可 `/gamemode spectator`）：
   中央车站 (252,−668)、云塔 (656,−68)、学园之门 (−360,−300)、大剧院 (396,382)、
   会展 (556,474)、摩天轮 (682,388)、灯塔 (812,872)、中央公园 (−100,−110)、
   梧桐里/老城等。
6. 已验证：`world.findBlocks` 找到 `dushiyineng:city_transit`；`entities.query` 在广场看到锚点 NPC + 行人；
   实机截图显示道路标线、水岸、树木、建筑、钟楼钟面、摩天轮轿厢、灯塔灯室等。
7. `entities.query`（`dushiyineng:city`，半径 400）实测：**6 个 `minecraft:block_display`**
   = 4 辆公交（M1 学园线）+ 2 列湾环线列车（M3）；另有 51 个 `dushiyineng:npc` 与 1 个 `special_npc`。
   说明 `CityRoadGraph` 主连通分量修复后，车辆线路真正连通并生成（修复前节点图碎片化，车辆不出现）。

### 4.1 `/dsh selftest city` 实测输出

```
[city-test] 蓝图模板 56 个，错误=0
[city-test] 水=578058 绿地=313983 人行道=658965 道路=1045957 建筑=515 地标=11 线路=4条/31站 行人上限=48 亮窗=false 环境音=true tower_a 外窗=3757 模板错误=0 错误=0
[city-test] 湾岸都心不变量通过
```

### 4.2 本轮的坑（已修，避免复发）

- **`walkable()` 越界返回 true → BFS 无限扩张 → OOM**：`BayfrontPlan.walkable` 先校验 `inBounds`；越界返回 false。
  另外把可走集合收窄到「道路/人行道/广场/步道/桥/栈道/停车」，不再把整块城市铺地算作可走。
- **支路切进公园/水面**：`city_blueprint_v2.py` 的 local 支路 mask 必须与 `~water & ~park & ~plazas` 相交后
  再写 `road_class`；否则本地网格会横穿中央公园与湖。
- 设计蓝图时注意：主干/次干可以跨水（自动成桥），**支路不能**（会被裁掉）。
- 内存：4 GB 默认堆在加载 12 视距新城市时曾触发 `OutOfMemoryError`（另外当时并行跑着 Badlion）；
  修复 BFS 后，在空闲内存 ≥4 GB 时 12 视距运行正常。若开发机内存紧张，可设 `-Xmx2G` 并降视距。
- `Statef` 宽 `maxFps` 等无关项未改；`run/options.txt` 的视距被 MC 自己改回 12。
- 旧的 `CityLayoutTable` / `layout.json` 还在编译，但 schema 与 v2 无关；`CityService.info` 不再引用 `CityBuilder.isBuilt`。

---

## 5. 已知缺口 / 下一轮（P4）

1. **蓝绿比例未达 ≥30%**：当前水域 13.8% + 公园绿地 7.5% ≈ **21.3%**。可补：行道树/街心口袋公园、
   楼顶花园、更多滨河绿地、公园内花坛草甸。
2. **翡翠绿环**还不是连续铺装的慢行道：目前是概念图虚线 + 公园实景；可在 blueprint 里把环线路径
   落成 `S_PARK_PATH` / `S_PROMENADE` 并补涂装/导视。
3. **天际线可再强化**：CBD 塔群以 77–93 格为主（1 座 170 云塔 + 1 座 133 塔在车站后），
   可加 2–3 座 110–140 格的副塔与塔冠灯。
4. **建筑重复感**：程序化街坊主要是既有 32×32 模板轮换；下一轮可加：
   现代街屋/公寓（带底商）、退台塔楼、写字楼裙房、港区大跨仓库、码头吊机等新模板。
5. **交通**：站点方块目前只有右键传送（v1 行为）；换乘为步行换乘；没有到站时刻表/车辆实体座位。
   城际铁路 / 机场仍未做。
6. **旧世界**：v1 旧城存档已生成的区块不会自动变 v2；需要新世界（或删旧 city 维度 region）。旧存档请备份。
7. **蓝图数据没有版本号校验**（`version:2` 在 JSON 里但 Java 未校验）；改格式时记得同时改 `BayfrontPlan` 的码表。
8. 真正的「蓝图可编辑」还没抽出编辑器；现在编辑 = 改 `city_blueprint_v2.py` 里的数据并重跑。
   未来可参考 Arnis/MapGenerator 做一个 `city_plan.json` 可视化编辑。

---

## 6. 文件清单（本轮 v2）

**新增**：
- `src/main/java/com/dushiyineng/city/BayfrontPlan.java`
- `src/main/resources/data/dushiyineng/city/bayfront_surface.bin.gz`
- `src/main/resources/data/dushiyineng/city/bayfront_buildings.json`
- 6 个新模板：`structures/city/{yunta,central_station,grand_theater,ferris_wheel,lighthouse,academy_gate}.nbt`
- `tools/city_blueprint_v2.py`
- `design/city-map-v2-implementation.md`
- `src/client/java/com/dushiyineng/client/menu/CityMapScreen.java`（从 v1 暂存恢复）
- 10 个 NPC json + `dialogue/landmark_staff.json`（从 v1 暂存恢复，锚点改到 v2）
- 12 个 v1 新模板（clock_tower / gymnasium / expo_center / hub / institute / observatory / tv_station /
  health_station / old_town_gate / central_park / forest_glade / forecourt / sports_field，从 v1 暂存恢复）

**修改**：
- `tools/citygen.py`（+6 个 v2 地标 builder、`build_landmarks` 调用）
- `tools/city_map_v2_concept.py`（老城区扩到 x=300 补上中央公园南的空白；12 景图钉改最终坐标；学园都市体育馆名）
- `design/city-map-v2-concept.png`（重绘）
- `design/city-map-v2-proposal.md`（实施状态 + 最终落位 + 偏差记录）
- `src/main/java/.../city/CityGridFeature.java`（蓝图驱动重写）
- `.../city/CityRoadGraph.java`（8 格节点 + 主连通分量 + 蓝图可走）
- `.../city/CityService.java`（锚点 29 条 / spawn / info）
- `.../city/CityTransitService.java`（4 线 31 站，吸附可走格）
- `.../city/CityTransitVehicleService.java`（M1/M3 路线 + 缓存）
- `.../city/OldTownEventService.java`（新 AABB / 三波位置）
- `.../command/SelfTestCommands.java`（cityTest 全换 v2 断言）
- `src/main/resources/data/dushiyineng/zone/old_town_b.json`（新管制区）
- `src/main/resources/assets/dushiyineng/textures/gui/city_map.png`（v2 概念图 3200×2010）
- `src/client/java/.../command/DevelopmentClientCommand.java`（map 子命令，从 v1 暂存恢复）

**不再作为生成输入但保留**：`CityLayoutTable` / `CityBuildingSpec` / `layout.json` / `CityBuilder`（旧 v1 遗留；后续可删）。

---

## 7. 验收截图（`.screenshots/city-v2/`，856×512 实机）

| 文件 | 内容 |
|---|---|
| `01-central-station.png` | 中央车站北立面：双钟楼、玻璃拱厅、站前广场、背后高楼 |
| `02-yunta-cbd.png` | 云塔 170 格 + 滨海大道 + 澄湾 |
| `03-academy-gate.png` | 学园之门横跨学园大道，两侧校区高楼 |
| `04-grand-theater.png` | 滨海大剧院玻璃门厅 + 壳体穹顶（西侧） |
| `05-expo-center.png` | 国际会展中心（大屋顶 + 玻璃幕墙） |
| `06-ferris-wheel.png` | 星海摩天轮夜景：彩色观景舱 + A 字支架 + 滨海公园 |
| `07-lighthouse.png` | 潮汐灯塔：红白塔身 + 玻璃灯室 |
| `08-central-park.png` | 中央公园：樱花/橡树林、十字步道、远处湖面 |
| `09-city-oblique.png` | 城市俯瞰（梧桐里一带）：路网、标线、街坊、绿化 |
| `10-city-map-screen.png` | 游戏内 `/dshdev map` 地图屏（v2 概念图全图） |

> `.screenshots/` 被 `.gitignore` 忽略；需要随包可移到 `design/` 或 build artifact。
