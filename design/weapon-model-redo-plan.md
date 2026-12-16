# 武器模型重做方案（v2，2026-12-16）

## 0. 结论

当前武器实现不再继续打补丁，按“**真 GeckoLib geo + 单一 display 变换 + 逐武器美术**”重做。

范围：17 把武器，全部改成有独立骨骼、独立几何、独立材质的 GeckoLib 物品模型；
不改武器 id、伤害/攻速/标签、技能 VFX 和音效。

## 1. 复盘：为什么现在不行

已经确认的失败链：

1. 最初武器是 `item/handheld` 的 JSON cuboid/单板，不是 GeckoLib geo，所以“全部像一块板”。
2. 中途生成 geo 后，item model 仍是 `handheld`，Fabric 不会进入 BEWLR，Geo 渲染器根本没有被调用。
3. 改成 `builtin/entity` 后 Geo 能渲染，但又在 `renderByItem` 里手写了一次 perspective 变换；
   BEWLR 本身已经应用 item model 的 `display`，两层变换叠加，武器被推到镜头中央/错位。
4. 模型本身是“大量同材质方块堆叠”，没有骨骼、没有清晰握柄/刃脊/护手层次，
   第三人称下尺寸、倾角和手部支点也没有按视角校准。

这四条必须一起解决，单独换贴图或继续加 cube 不会变成好模型。

## 2. 参考项目（只参考工程做法，不复制资源）

- GeckoLib 官方 Items Wiki：
  <https://github.com/bernie-g/geckolib/wiki/Geckolib-Items-(Geckolib4)>
- GeckoLib 官方示例（`Multiloader-1.21.1` 分支）：
  <https://github.com/bernie-g/geckolib-examples>
  - `JackInTheBoxItem` + `JackInTheBoxRenderer`
  - `assets/examplemod/models/item/jack_in_the_box.json`：`builtin/entity` + 完整 display 表，
    renderer 里没有手写 perspective。
- 用户提供的 `BleedZone7-0.0.9-forge-1.20.1.jar`：
  - `gaotangangjian` / `chixiao` / `guowang` 等物品模型都有按视角调过的 display 表；
  - `gusuizhen` 使用 `builtin/entity`，靠 item model display 定位，不靠 renderer 猜位置；
  - 结论：**display 是资产的一部分**，不是 renderer 的补丁。

## 3. 目标架构

### 3.1 一种入口

- 每把武器：`GeoItem` + 一个缓存 `GeoItemRenderer`。
- item model 固定：
  ```json
  {
    "parent": "builtin/entity",
    "textures": { "particle": "dushiyineng:item/<id>_model" },
    "display": { "...": "按 archetype 的视角表" }
  }
  ```
- `DshWeaponGeoRenderer` **不 override `renderByItem`**，只负责 GeoModel/贴图/render layer。
- 所有位置、旋转、缩放只写在 item model 的 `display` 里，只应用一次。
- 握柄 pivot 固定为模型原点（约握柄中段），刀身/锤头沿 +Y 展开；禁止让手抓在刀尖或锤头上。

### 3.2 模型

每把武器独立 `.geo.json`，使用命名骨骼而不是单 bone 堆 cube：

- `grip`、`guard`、`blade`/`head`、`core`、`tip`；
- 12–24 个 cuboid，允许 GeckoLib 的 cube rotation 做斜护手/弧刀；
- 贴图：每把 128×128（复杂武器 256×256），6 个材质区：
  握柄、主金属、深色、镶件、能量、透明/目镜；
- 能量边缘单独放可见发光层（GeoRenderLayer），不要只靠亮色贴图。

逐武器风格目标：

| 武器 | 造型重点 |
|---|---|
| 训练木刀 / 竹刀 | 木纹、竹片分缝、缠带；低阶但有明确刀形 |
| 铝棒球棍 | 收腰握柄、锥形棒身、端帽、胶带 |
| 折叠伞 / 长伞 | J 钩柄、收拢伞骨/张开伞面；不能再像一根细棍 |
| 防暴棍 / 碳棍 / 电击棍 | 伸缩节、护手、叉形电弧；三者轮廓必须不同 |
| 记忆棍 | 分节、记忆合金环、顶部核心 |
| 反射弧刀 | 真正弧形刀身、棱镜护手、外弧高光 |
| 压电陶瓷刀 | 陶瓷刃、电极节点、双面能量缝 |
| 高频锯齿刀 | 厚背、单侧锯齿、振荡器 |
| 抑制杖 | 抑制环、发射叉、绿色抑制场 |
| 惯性骑枪 | 细长枪杆、惯性环、倒刺枪尖、底部配重 |
| 重力锤 | 横向配重锤头、重力核心、宽握柄 |
| 相位断刃 | 上下断开的刃段、相位缝、侧向碎片 |
| 零号分裂长枪 | 红色双叉、中央能量槽、长枪杆 |

### 3.3 第三人称/第一人称视角

以参考值作为起点，按 archetype 微调并在真机确认：

- 第三人称右手：`rotation [0,-90,55]`，`translation [0,4.359,0.437]`，
  scale 约 `0.78–0.90`（不再用 z 轴 0.5 把 3D 压扁）；
- 第一人称右手：`rotation [0,-90,25]`，`translation [1.13,3.474,1.23]`，
  scale 约 `0.48–0.60`；
- GUI：`rotation [30,45,0]`，scale 约 `0.70–0.80`；
- ground/fixed 各自单独校准；
- 每个 archetype 录 3 张验收图：第三人称正面/背面、第一人称；锤/伞/枪额外加一张。

## 4. 工具与验收

### 4.1 生成器

`tools/weapon_geo.py`（替代现有 `weapons_hd.py` 的拼装逻辑）：

- `WeaponSpec`：id、archetype、palette、骨骼、cuboid、display 表、贴图区域；
- 同时输出：
  - `assets/dushiyineng/geo/weapon_<id>.geo.json`
  - `assets/dushiyineng/textures/item/<id>_model.png`（128×128 / 256×256）
  - `assets/dushiyineng/models/item/<id>.json`（`builtin/entity` + display）
- 生成前校验：坐标范围、cube 数、UV 不越界、每把 weapon 有独立模型。

### 4.2 预览与构建闸门

新增 `tools/preview_weapon_geo.py`：

- 读取 geo + 贴图 + display，输出 **GUI / 第一人称 / 第三人称 / 地面** 四列 contact sheet；
- 不是简单线框，而是按 UV 取色的软渲染，能提前看到贴图拉伸、模型比例和手部支点。

`gearAssetContract` 增加武器规则：

- 17 把武器 item model 必须是 `builtin/entity`；
- 对应 geo 必须存在，且 cube 数 ≤ 预算；
- 贴图尺寸与 geo 声明一致；
- display 六个视角键齐全；
- 不允许再出现 `item/handheld + 0 elements` 的“平板武器”。

### 4.3 真机验收

固定 `weapon-view` 测试流程：

1. 创造模式空平台，白天；
2. 给 17 把武器；
3. 依次装备到主手；
4. 第三人称正面/背面 + 第一人称各截一张；
5. 检查：手是否握住握柄、武器是否插进身体/地面、比例是否读得出、GUI 是否可辨认；
6. 客户端日志不得有 GeckoLib/模型/贴图错误。

## 5. 执行分阶段

**P0（先做 3 把原型，冻结风格）**

- 木刀、折叠伞、重力锤：覆盖 blade / umbrella / hammer 三种最难的手部姿态；
- 建好 gen + preview + display 表；
- 先真机验收 P0，不通过不铺量。

**P1（全量 17 把）**

- 按 P0 风格补完剩余 14 把；
- 每把独立贴图/骨骼/display；
- 生成 17 份 geo + item models + textures。

**P2（视角与渲染）**

- 逐 archetype 校准第三人称/第一人称/GUI/ground/fixed；
- 加入能量边缘 render layer；
- 可选：待机轻微浮动、攻击摆动动画。

**P3（收口）**

- 构建闸门全绿；
- 17×4 列预览 + 真机图归档；
- 提交与设计文档更新。

## 6. 明确不做

- 不复制 `BleedZone7` 或任何参考项目的贴图/geo；
- 不把武器改回单张 2D 贴图；
- 不改武器数值、技能逻辑和 VFX；
- 不在 renderer 里叠加 perspective 变换，不保留当前失败的实现。
