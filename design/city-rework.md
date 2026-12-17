# 城市建筑返修：删除自定义建筑装饰方块 + 重做现代都市立面

日期：2026-12-17

## 1. 删除的非广告牌城市方块

以下装饰方块已从方块注册表、物品、创造栏、贴图、模型、方块状态和语言文件中移除：

- `city_asphalt`：沥青
- `city_curb`：路缘
- `city_crosswalk`：斑马线
- `city_manhole`：井盖
- `city_neon_cyan`、`city_neon_magenta`、`city_neon_yellow`、`city_neon_red`：霓虹灯
- `city_lit_window`：城市亮窗

对应物品模型从 87 个降到 75 个；城市建筑本体现在完全由原版方块构成。

## 2. 保留的功能性方块

- `city_billboard`：广告牌，保留方块、物品、模型与渲染。
- `city_portal`：城市传送门，保留内部注册与功能。
- `city_elevator`：楼层电梯面板，保留内部注册与功能。
- `city_transit`：公交/地铁站牌，保留内部注册与功能。
- `city_bus`、`city_train`：BlockDisplay 车辆模型，保留内部注册与功能。

传送门、电梯、站牌、车辆是功能机制，不是建筑装饰；它们不再拥有创造物品、不再出现在物品栏中。城市可见物品只剩广告牌与城市电网设施。

## 3. 城市路网替换

`CityGridFeature` 已移除全部旧装饰方块引用：

| 位置 | 替换后的原版方块 |
|---|---|
| 机动车道 | `minecraft:black_concrete` |
| 斑马线 | `minecraft:white_concrete` |
| 路缘 | `minecraft:polished_andesite` |
| 井盖 | `minecraft:polished_blackstone` |
| 人行道 | `minecraft:smooth_stone`（保持） |
| 路灯 | `minecraft:sea_lantern`（保持） |
| 霓虹灯柱 | `sea_lantern` / `pearlescent_froglight` / `ochre_froglight` / `shroomlight` |
| 夜间亮窗 | 按种子以 20% 概率替换为上述四种原版光源 |

- `citygen.py` 的 `building_neon` 改用原版光源。
- 亮窗识别同时支持 `minecraft:glass` 与 `minecraft:light_blue_stained_glass`。
- 81 个 NBT 模板重新生成后，只包含 `dushiyineng:city_billboard` 与 `dushiyineng:city_portal` 两个自定义方块 id；其余均为原版方块。

## 4. 城市建筑优化

### 4.1 材质重做

对 `tools/citygen.py` 的 9 套建筑风格统一重新调色：

- 普通玻璃改为浅蓝染色玻璃，形成统一的现代幕墙；
- 白色混凝土改为石英块，保留白色但带材质纹理；
- 浅灰混凝土改为磨制安山岩；
- 灰色混凝土改为磨制深板岩；
- 黑色混凝土改为磨制黑石；
- 平滑石头改为磨制安山岩。

这样的主调是深灰石材 / 石英 / 蓝灰幕墙 / 金属深色压边，减少纯白大平面与透明玻璃造成的廉价感。

### 4.2 立面细节

`CityFacade` 的改造：

- 办公与实验室竖向遮阳翼改为磨制安山岩 / 青色混凝土；
- 阳台底板改为磨制安山岩半砖；
- 高端酒店使用石英与金块，店面雨棚使用深板岩、石英、深色橡木等现代材料，去掉随机羊毛；
- 店招从 5×2 彩色色块改成 5×1 细长灯带加中心光源；
- 新增每两层的 `beltCourses` 外挑薄檐，为玻璃幕墙提供水平阴影线；
- 保留并强化屋顶设备间、太阳能板、屋顶花园、医疗停机坪、酒店屋顶酒吧等程序化细节。

### 4.3 街道

- 深色机动车道、浅色人行道、磨制安山岩路缘、白色斑马线、磨制黑石井盖形成统一的路面系统。
- 霓虹灯柱与街角照明统一改用海晶灯 / 三种蛙明灯 / 菌光体，避免旧自定义发光贴图突兀。
- 广场、行道树、售货机、候车亭等原有街道家具保留。

## 5. 变更文件

- `src/main/java/com/dushiyineng/block/DshBlocks.java`
- `src/main/java/com/dushiyineng/item/DshItems.java`
- `src/main/java/com/dushiyineng/city/CityGridFeature.java`
- `src/main/java/com/dushiyineng/city/CityFacade.java`
- `src/main/java/com/dushiyineng/command/SelfTestCommands.java`
- `tools/citygen.py`
- 81 个 `src/main/resources/data/dushiyineng/structures/city/*.nbt`
- 删除的方块状态、方块模型、贴图、物品模型、旧语言键
- `src/main/resources/assets/dushiyineng/models/block/city_billboard.json`（粒子贴图引用修正）

## 6. 验证

- `gradlew build`：BUILD SUCCESSFUL。
- `gear-asset-contract: OK (6 套护甲 / 75 个物品模型)`；比之前少 12 个物品模型。
- `noUiLint`：通过。
- 81 个 NBT 模板扫描：自定义方块仅 `dushiyineng:city_billboard`（38 次）与 `dushiyineng:city_portal`（1 次）；无已删方块。
- 自测探针改为断言旧 `city_lit_window` 不在注册表。

## 7. 注意事项

- 已经生成并保存的旧城市区块不会被自动重绘；新生成区块使用新模板。若要旧城区也换新，需要重新生成城市维度。
- 旧存档中已有的 `city_asphalt` 等物品/方块会变成空气或未知物品，这是删除方块的预期结果。
- 电梯/站牌/传送门/车辆是功能方块，保留内部注册以维持城市交互；它们已不再是可放置物品。
