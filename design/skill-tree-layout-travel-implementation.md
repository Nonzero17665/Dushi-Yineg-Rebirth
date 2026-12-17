# 技能树排版重做 + 删除传送门与通勤终端：实现记录

日期：2026-12-17

## 1. Reborn 统计结论

以 `1.21.1port` 当前源码 `Skills.java` 为准：

- 共注册 **99 个技能 = 91 个能力专属 + 8 个通用被动**。
- 能力专属页：9～16 个；通用页：8 个；每个能力可见 **17～24 个节点**。
- 详细信息与参考文件见 [skill-tree-layout-and-city-return-plan.md](skill-tree-layout-and-city-return-plan.md)。

## 2. 技能树实现

### 2.1 双页签

- `AbilityTreeScreen` 改为两个页签：
  - `能力专精`：当前能力主动 + 2 个能力被动 + 2 个 Capstone 选项；11～13 节点。
  - `通用素养`：8 个所有能力共享的被动；全能力通用、重置专精时保留。
- 每个能力可见节点数：**19～21**。

### 2.2 通用被动

新增 8 个通用被动：

1. 脑域开发：回能 +8%
2. 耐力训练：最大生命 +6%
3. 体术训练：技能消耗 -4%
4. 输出控制：技能伤害 +5%、消耗 -4%
5. 多重脑域分割：冷却 -5%
6. 思考并列演算：掌握度获取 +15%
7. 意识完全解析：能量上限 +8%
8. 自我绝对控制：伤害 +6%、最大生命 +4%、回能 +4%

- 每个 1 DP；与评定层级挂钩；通用被动在重置专精时不会被清空，也不退还已花 DP。
- `DevelopmentService.modifier` 自动聚合通用被动；学习/重置逻辑不变。

### 2.3 布局

- 从竖向自动堆叠改为 Reborn 式**横向课程图**：
  - 根节点在最左；评定等级 E→D→C→B→A→S 从左向右推进；
  - 主动技能主链在中央 lane，第二个主动技能下移一 lane；
  - 能力被动放在下方独立 lane；
  - Capstone 放在最右侧，上下分叉；
  - 通用页 8 个节点按 6 列、上下两层排布。
- 坐标由 `DevelopmentTree` 按层级/lane 计算，布局稳定；不再按索引随机抖动。
- 底部显示 E～S 横轴刻度；通用页显示 COMMON CURRICULUM 标记。

### 2.4 交互与视觉

- 悬停节点时高亮**完整前置闭包**，其他边淡化。
- 点击节点进入确认态；再次点击节点或侧栏「确认学习」才扣 DP，避免误触。
- 未学习/可用/锁定/通用/Capstone 分别使用不同边框和填充；可用节点轻微呼吸。
- 双页签切换保留独立状态；每 40 tick 自动请求一次开发快照。
- 保留重置专精按钮；重置后免费起始技能与通用被动保留。

### 2.5 DP 调整

- 新角色初始 DP：**3**（原 2）。
- 起始技能免费；非 Capstone 主动 1 DP（5 级 2 DP）；能力被动 1/2/2；Capstone 4 DP。
- 通用被动 8 × 1 DP。
- 旧存档 DP 不回退，只影响后续学习成本。

## 3. 删除传送门

- 删除 `CityPortalBlock` 类、`DshBlocks.CITY_PORTAL` 注册、方块状态/模型/贴图、语言键。
- `CityBuilder.buildGate` 改为原版**通勤站**：磨制深板岩站台、石英立柱、雨棚、海晶灯、浅蓝玻璃导视板、中央 lodestone 定位基座。
- `CityService.ensureOverworldGate` 用 lodestone 判断站点是否已建，不再检查传送门。
- `CityGridFeature.placeGate` 删除。
- `citygen.py` 的 gateway 模板改为通勤站信息屏与闸机，不再写 `city_portal`；重新生成 81 个 NBT，扫描结果只剩 `dushiyineng:city_billboard`。
- 自测新增/保留旧方块不存在的检查。

## 4. 通勤终端与返程

### 4.1 物品

- 新增 `CommuterTerminalItem` 与 `dushiyineng:commuter_terminal`：
  - 右键打开 `CommuterTerminalScreen`；
  - 不消耗；
  - 首次加入、重生后自动补发；丢失可在 `/city terminal` 补领。
- 合成配方：铁/铜/末影珍珠/红石。

### 4.2 服务端

- `CityTravelState` attachment：
  - 上次主世界维度、x/y/z；
  - 冷却截止时间；
  - 死亡保留。
- `CityTravelService`：
  - `enter`：记录当前非城市维度坐标，再调用 `CityService.enter` 送入城市；
  - `leave(saved/worldSpawn)`：优先回记录位置，安全落点检测失败则回世界出生点；
  - 安全落点：两格空气 + 脚下实心；找不到则用 MOTION_BLOCKING_NO_LEAVES 地表高度；
  - 60 tick 冷却；服务端校验，不信任客户端坐标；
  - 自动补发终端。
- 玩家加入与重生时调用 `CityTravelService.onJoin/ensureTerminal`。
- `/city enter`、`/city leave` 改走 CityTravelService；新增 `/city terminal` 补发终端。

### 4.3 客户端

- `ClientTravel` 保存快照。
- `CommuterTerminalScreen`：
  - 显示当前所在、返程维度/坐标、通勤冷却；
  - 主世界：`进入学园都市` / `取消`；
  - 城市：`返回主世界 · 上次位置` / `返回主世界出生点`；
  - 每 20 tick 刷新；ESC 关闭。
- 网络：`CityTravelSyncPayload` / `CityTravelActionPayload`；action 0/1/2/3/4。
- 调试：`/dshdev travel` 打开终端。

### 4.4 真机验证

已在 `ui-test` 世界验证：

- 新技能树双页签显示；
- 能力页 11～13 节点横向布局；通用页 8 节点；
- `CommuterTerminalScreen` 可打开；
- 从主世界点击「进入学园都市」成功传送；
- 城市内打开终端，显示记录 `overworld X 6.5 Y 66.0 Z -7.5`；
- 点击「返回主世界 · 上次位置」成功回到原主世界位置；
- HUD、物品栏、通勤终端正常。
- 测试世界已删除，客户端已关闭。

## 5. 构建与资产

- `gradlew build`：BUILD SUCCESSFUL。
- `gear-asset-contract: OK (6 套护甲 / 76 个物品模型)`。
- `noUiLint` 通过。
- 81 个城市 NBT 扫描：仅 `dushiyineng:city_billboard`（38 次）；无 `city_portal`、旧装饰方块。
- 源码/资源已无 `city_portal` 引用。

## 6. 当前边界

- 城市通勤主入口是随身终端；主世界原版通勤站是景观与补领点，没有额外交互方块。
- 返程记录只保留最近一次主世界位置 + 世界出生点，没有多坐标书签。
- 旧存档中已存在的 `city_portal` 方块在注册删除后会消失；旧城市区块不会自动重绘。
- 技能树坐标仍是代码内计算布局，尚未实现游戏内拖拽布局编辑器；当前布局已按能力/等级稳定生成。
- 78 个旧 NBT 模板因调色/移除传送门重新生成，建筑形状不变，只替换材质与 gateway 内部。
- 通用被动效果仍是数值乘区，尚未做独特机制。
