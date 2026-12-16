# 模块化城市建筑与室内标准（2026-12-16）

> 对应 `design/city-modernization-audit.md` 的 P1：把城市建筑从"低层骨架 + 半层室内"
> 升级为可堆叠的 32×32 现代楼板模块，并补齐室内。生成器：`tools/citygen.py`；
> 运行时组装：`CityGridFeature` 的 lobby / floors / roof 与 `PartBuilding`。

## 1. 现实参照

| 参照 | 结论 | 在项目中的落点 |
|---|---|---|
| UK GPA《Architectural Technical Annex》：办公工位应在距窗 ≤12m；窗到核心筒 6–12m；楼板到楼板 3.8–4.5m | 层高定为 **4m**；每层 32×32m，中央 4m 走廊，南北房间各约 12m 进深 | `FLOOR_H=4`；走廊 z=14..17；房间 z=1..12 / 19..30 |
| 酒店双人房常见 18–34㎡（Springer 酒店客房研究）；连锁酒店双床房 19–28㎡ | 客房按"卫浴/玄关带 + 卧室带"纵向分带，不堆大通间 | `_hotel_room`：入口/卫浴 z=10..12，卧室 z=1..9 |
| 住宅 2 房约 51㎡（Headland Residences 547 sq ft 两房平面）、厨房靠入口、卧室靠窗 | 每层 2–3 户；客厅居中、卧室靠窗、厨卫靠走廊 | `_apartment_unit` |
| 混合用途塔楼：底层商业/裙楼 + 上部办公/住宅（Novel Deep Ellum 等） | 首层 lobby 按业态换接待，上层用同一 32×32 模块堆叠 | `compact_lobby(kind)` + `compact_floor(kind)` |
| 现代办公楼：玻璃幕墙 + 每 4m 竖梃 + 层间窗下墙；屋顶设备/太阳能；公共走廊 4m | 保留原幕墙语法，新增屋顶机电、太阳能、屋顶花园；走廊加吊顶灯/长椅/绿植 | `facade` 沿用；`roof` 按类型分派 |
| 医院/机场：屋顶停机坪；酒店：屋顶酒吧/露台 | 增加风格化屋顶 | `roof` 的 hospital/hotel 分支 |

链接：

- UK Government Property Agency, *Architectural Technical Annex*:
  https://gpa.gov.uk/wp-content/uploads/2023/09/GPA_Architectural_Technical_Annex_V1.0_Document_uploaded_via_email._A_Accepted_as_Stage_Complete_6.pdf
- Springer, *Hotel room types and sizes*:
  https://link.springer.com/content/pdf/10.1007/978-3-319-20687-5_46.pdf
- MIRU Collection, *Rooms*（双床房 28㎡ / 豪华房 19㎡）:
  https://mirucollection.com/wander/kyoto-nanajo/rooms/
- The Headland Residences, *Furniture Layout Plans*（2 房 547 sq ft）:
  https://www.theheadlandresidences.hk/api/file/THR_FurniturePamphlet_EN_20250815.pdf
- HCM Design, *Novel Deep Ellum*（底层商业 + 上部住宅混合用途）:
  https://www.hcmdesign.com/projects/novel-deep-ellum/

## 2. 统一的 32×32 楼板模块

- 楼板 **32×32m**，层高 **4m**（`Canvas(32,32,4)` 的模块；完整建筑每层在 y=0/4/8… 生成）。
- 中央走廊 **4m**：z=14..17，贯通 1..30；两端接电梯厅。
- 通道/核心：
  - 电梯厅固定在楼层本地 **(15,15)**；`CityGridFeature` 在每层 y+1 放 `dushiyineng:city_elevator`。
  - 楼梯井在西北角 **(x=2..6, z=9..13)**，门开向 z=13 的走廊；`stairs()`/`part_stairs()` 生成
    3 步直跑（4m 层高），并在上一层楼板打透落脚口。
- 房间：北带 z=1..12，南带 z=19..30，各约 12m 进深（窗到核心筒 ≤12m）。
- 首层大堂保留入口（z=0 中央 5 格）到电梯的直线通道，接待台放在东侧。
- 幕墙保持每 4m 一根竖梃/层间窗下墙；P0 的 38% 朝外玻璃换亮窗继续生效。

> 设计取舍：完整建筑的旧 `tower_margin` 退台会让上层只剩 24×24 房间，无法放下新的
> 12m 进深平面。现在 `add_standard` **统一使用完整 32×32**（`podium/tower_margin`
> 参数保留但不再退台），把变化放到屋顶（酒店酒吧、住宅花园、医院停机坪、太阳能阵列）
> 和立面/霓虹；完整建筑高度改为 `floors*4 + 5`，给屋顶设备留两格。

## 3. 业态与模块清单

### 3.1 运行时 PartBuilding（9 类）

| 预设 | lobby | floors | roof | 随机层数 |
|---|---|---|---|---|
| `PART_OFFICE` | `part_lobby_a` | `part_office_floor_a/b/c` | `part_roof_a` | 4–15 |
| `PART_APARTMENT` | `part_lobby_b` | `part_apartment_floor_a/b/c` | `part_roof_b` | 3–7 |
| `PART_HOTEL` | `part_lobby_hotel` | `part_hotel_floor_a/b/c` | `part_roof_hotel` | 4–11 |
| `PART_RETAIL` | `part_lobby_shop` | `part_retail_floor_a/b` | `part_roof_c` | 2–4 |
| `PART_CIVIC` | `part_lobby_civic` | `part_civic_floor_a/b` | `part_roof_civic` | 3–5 |
| `PART_HOSPITAL` | `part_lobby_hospital` | `part_hospital_floor_a/b` | `part_roof_hospital` | 3–6 |
| `PART_LAB` | `part_lobby_lab` | `part_lab_floor_a/b` | `part_roof_lab` | 3–7 |
| `PART_ACADEMY` | `part_lobby_academy` | `part_academy_floor_a/b` | `part_roof_academy` | 3–5 |
| `PART_LIBRARY` | `part_lobby_library` | `part_library_floor_a` | `part_roof_library` | 3–5 |

填充规则（`partFor`）按分区使用：CBD 前两 lot 办公、lot 2 抽酒店/实验室；住宅区公寓 + 临街店；
市政区在 12 个 hash 桶里抽图书馆/学院/医院/实验室，其余政务；混合区办公 + 酒店/零售。
工业区仍保留完整厂房/停车楼 NBT。

### 3.2 生成的模块数量

- 9 个 lobby、20 个标准层、9 个 roof，**共 38 个 Part 模板**；
- 连同 33 栋布局建筑、各填充池、mall/bus_terminal/subway/gateway/park/construction_site，
  共 **81 个 NBT 文件、81 个被引用的不同模板**（`selftest city` 逐个加载验证）。
- 楼层变体：办公按楼层号切换协作层/黑板会议室，公寓切换书桌/阅读角，酒店在双床/大床外
  增加套房沙发，零售按楼层切换四种店面陈设。

### 3.3 各业态室内

- **办公**：东端玻璃会议室（长桌、白板、8 椅）、开放工位（显示器/椅子分三排）、茶水间
  （操作台、水槽、炉灶、冰箱、餐桌）、储藏/打印间、洗手间（隔间/洗手池）、走廊长椅与绿植。
- **酒店**：每侧 4–5 间客房；入口/卫浴带 + 卧室带；偶数层大床/奇数层双床；书桌、电视、
  迷你吧、淋浴/洗手池；布草间；走廊楼层牌与行李区。
- **公寓**：北侧 2 户 + 南侧 3 户；卧室靠窗、客餐厅居中、厨房靠右墙、卫浴封闭在入口旁；
  西北角给 A 户做书房/洗衣储物；走廊信箱/通知板/长椅。
- **医院**：北侧 3 间病房（3 床、床帘、床头柜、医疗柜）；南侧 4 间诊室（诊桌、检查床、
  候诊椅）；走廊护士站（台面 + 标识）。
- **政务/图书馆/学院**：政务为档案/阅览 + 会议 + 窗口服务 + 办公室；图书馆为北侧阅览大厅
  （长桌/椅子/吊灯）+ 南侧双排书库 + 馆员室；学院为四间教室（黑板、讲台、四排课桌、
  教具室）。
- **商店/商场层**：北 2 店 + 南 3 店，玻璃店面 + 门洞；店内有 4 种陈设（服装/书店/电子/杂货）
  与收银台；走廊楼层牌/绿植；首层是便利店式临街铺（收银、货架、商品区）。
- **实验室**：北侧两间湿/干实验室（操作台、样品柜、通风橱）；南侧服务器机房（机柜排）+
  研究办公 + 会议室；首层为安检/样品柜大堂。
- **工业/食堂**：仓储货架 + 车间 + 控制室；食堂为长桌就餐区 + 取餐口 + 后厨。
- **屋顶**：所有楼都有设备间/通风口/灯带；办公/酒店/医院/政务/实验室/商场加太阳能阵列；
  住宅/学院/图书馆做屋顶花园；酒店做屋顶酒吧平台；医院做停机坪；工业做水塔/排风。

## 4. 顺带修掉的问题

- **`minecraft:smooth_quartz_block` 不是方块 id**（正确是 `minecraft:smooth_quartz`）。
  旧生成器里所有桌面/柜台/吧台其实一直静默变成空气；本次全部替换。
- `template()` 现在统计解析不到的方块 id：`validateAllTemplates` 把这部分算作失败，
  不再出现"模板能读、家具其实是空气"。
- 旧 `office_floor`…`lobby`、旧 `compact_lobby/compact_floor` 已删除，生成器只保留一套
  32×32 楼层实现。
- 电梯井从 (8,8) 迁到 (15,15)（`CityGridFeature.CORE_LOCAL_X/Z`）；旧存档已生成区块
  不会自动更新。
- `dsh selftest city` 扩展：33 栋主建筑、各填充模板、独立地标、38 个 Part 模板合计
  81 个模板逐个加载，缺失/为空/未知方块都会失败。

## 5. 验证

- `python tools/citygen.py`：生成全部 NBT；无异常。
- `gradlew build`：通过；`gear-asset-contract` 82 个物品模型。
- `dsh selftest city`：
  `布局/填充/地标/模块模板合计 81 个，错误=0`；
  `tower_a 外窗=3757 模板错误=0 错误=0`。
- 新世界（临时）用 `forceload` 生成 4 个地块区共 324 个城市区块，约 10 秒；
  日志无异常、无未知方块警告；验证后临时世界与临时配置已恢复。
- `selftest all`：`PASS=26 FAIL=0 SKIP=3`。

**未做**：客户端第一人称走查（门洞/家具是否挡路、灯具亮度、楼梯落脚手感）。
这些只能人工进游戏看；当前环境读不了客户端截图。**旧存档的城市区块不会重生成**，
要看到新模块必须开新世界，或备份后删除 `dushiyineng:city` 维度的 region。
