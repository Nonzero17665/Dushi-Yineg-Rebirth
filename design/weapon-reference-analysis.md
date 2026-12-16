# 参考项目武器拆解与重做方案（2026-12-16）

参考对象：`E:\RPG\Save\Rpg插件\BleedZone7-0.0.9-forge-1.20.1.jar`

## 1. 先给结论

它的普通武器**不是 GeckoLib / 3D geo**，而是：

1. **高分辨率 2D 物品贴图**（32×32、64×64、少量 128×128）；
2. item model 只声明 `layer0` 和 **逐武器的 display 变换表**，没有 `elements`；
3. 武器类只继承 `SwordItem`，没有自定义 3D renderer；
4. “写实/手感”主要来自 **贴图质量 + 视角摆放**；
5. 第一人称还叠了一套自定义 `dcanim/fpanim` 手持动画系统，负责攻击、跑动、待机摆动。

所以它的武器看起来像真武器，靠的是**美术 + 动画**，不是堆 3D 方块。
我们当前用程序生成的 cuboid geo 去追这个效果，方向就是错的：几何越堆越像玩具。

## 2. 拆解证据

### 2.1 item model

抽查普通武器：

- `assets/dumbcatmod/models/item/gaotangangjian.json`
- `assets/dumbcatmod/models/item/chixiao.json`
- `assets/dumbcatmod/models/item/guowang.json`
- `assets/dumbcatmod/models/item/chixiaoxianhuoqiang.json`

共同点：

```json
{
  "parent": "item/handheld",
  "textures": { "layer0": "dumbcatmod:item/gaotangangjian" },
  "elements": []
}
```

并且每个模型都有单独调过的 `display`，例如 `gaotangangjian`：

- 第三人称：`rotation [0,-90,55]`，`translation [0,4.359,0.437]`，`scale [0.81,0.81,0.5]`
- 第一人称：`rotation [0,-90,25]`，`translation [1.13,3.474,1.23]`，`scale [0.648,0.648,0.5]`
- GUI：`scale [0.991,0.991,0.75]`

不同武器的 `display` 差异很大，例如 `guowang` / `gusuizhen` 的旋转和位移都是单独手工调过的。
**位置问题不是靠 renderer 补，而是资产里就带一套视角表。**

### 2.2 武器类

- `GaotangangjianItem extends SwordItem`
- `ChixiaoItem extends SwordItem`
- `GuowangItem extends SwordItem`
- `DuankongItem extends SwordItem`

只有攻击/附魔/耐久等逻辑，没有 `getRenderProvider` 或 BEWLR。
普通武器的形状完全来自 2D 贴图。

### 2.3 哪些东西才是 3D

参考 jar 的 512 个物品模型中：

- 170 个 `builtin/entity`
- 140 个 `item/generated`
- 23 个 `item/handheld`
- 4 个含 `elements`

`builtin/entity` 主要是法器/技能/特殊展示物品，例如 `gusuizhen`；
不改变“普通刀剑枪是 2D 精灵”的结论。

### 2.4 第一人称动画

jar 内有：

- `assets/dumbcatmod/fpanim/*.dcfp`、`items.json`
- `net/mcreator/dumbcatmod/client/dcanim/fp/FpAnimClient`
- `FpAnimClient$State`、`FpClipSet`、`FpPose`
- `custom/weapon/PlayFpAnim`

这不是模型系统，而是**第一人称手持姿态动画**：攻击、连击、跑动、待机、切武器。
它把 2D 武器和手臂绑定到一个可播放的姿态状态机里，所以看起来不像“贴着镜头的板”。

## 3. 为什么我们的 Geo 方案会像玩具

- 程序生成的 cuboid 只有大块长方体，缺少真实武器的薄刃、倒角、渐缩、护手曲线；
- 每个面基本是单色材质，缺少磨损、拉丝、边缘高光、局部暗部；
- 没有第一人称姿态动画，只有静态 display；
- 用高饱和整色区分稀有度，视觉上更像塑料玩具。

结论：如果目标是“写实”，继续程序化堆 cube 不可行；要么换成**手绘 2D 精灵**，要么请真正会建模的人做 geo。

## 4. 推荐方案：参考项目路线（2D 写实精灵 + 姿态表 + 第一人称动画）

### 4.1 资产

- 每把武器一张 **64×64 或 128×128** 手绘/半手绘像素贴图；
- 结构分层：暗轮廓、主体底色、金属渐变、刃口高光、磨损/划痕、少量能量色；
- 普通武器 item model 用 `item/handheld` + `display`；只有特殊法器才用 `builtin/entity`；
- 不再保留当前失败的 geo 武器资产；GeckoLib 继续只服务护甲/实体/特殊法器。

### 4.2 视角

- 建立 `weapon_pose.py` / JSON 表：按剑、棍、伞、枪、锤、法器六类；
- 每把武器单独覆盖 3rd/1st/GUI/ground/fixed；
- 初始值直接采用参考项目的数值，再在真机截图校准；
- 武器 GUI 用同一张贴图的裁剪/缩放，不额外画 16×16 图标，避免手持和图标不一致。

### 4.3 第一人称动画（分两级）

**L1（先做）**

- 待机轻微呼吸/摆动；
- 攻击时挥砍/下砸/突刺三段姿态；
- 跑动时枪口/刃尖略滞后；
- 切武器时抬起/落下。

**L2（可选，接近参考）**

- 连击状态机、蓄力、格挡、处决、特殊武器 idle flourish；
- 参考项目的 `.dcfp` 系统规模很大，不建议第一版就全量复刻。

实现上优先用客户端 `ItemInHandRenderer` / 玩家手臂渲染 hook 或轻量 mixin；
不要把这些姿态写进物品模型里，否则第三人称会一起被扭曲。

### 4.4 不建议的方案

- 继续用自动生成的 3D cuboid geo 追写实：做不到参考质感；
- 直接复制参考项目的贴图/模型：版权与风格都不合适，只参考结构和数值；
- 把所有武器改成 `builtin/entity`：普通武器会失去原版物品管线优势，且会重新引入第一人称位置问题。

## 5. 执行计划

**P0 风格锁定**

- 做 3 把原型：训练木刀、折叠伞、重力锤；
- 每把 64×64 手绘贴图 + 单独 display 表；
- 真机截图：第三人称正/背、第一人称、GUI；
- 验收标准：不浮空、不穿模、不玩具化、GUI 能读出武器类型。

**P1 全量 17 把**

- 按 P0 的风格铺完 17 把；
- 生成/整理 17 张 64/128 贴图；
- 移除当前 geo 武器和 GeoItem 接线，恢复 `item/handheld` 路线。

**P2 第一人称动画**

- L1 待机/攻击/跑动；
- 用状态机驱动，不影响第三人称。

**P3 收口**

- 武器资产契约：模型引用的贴图存在、display 五键齐全、无空 elements；
- 17 把真机四视角截图归档；
- 文档与提交。

## 6. 需要确认的选择

- **A（推荐）**：走参考项目的 2D 写实路线，接受“武器不是 geo”；
- **B**：坚持 3D geo，但必须改为真正手工建模的 17 把武器，程序生成不再作为最终方案；
- **C**：混合——普通武器 2D 精灵，S 级/法器用 3D geo + 特殊 renderer。

按“写实 + 最高完成度 + 不再反复返工”衡量，建议选 **A**。

## 7. 实施结果（2026-12-16）

已按 A 路线落地：

- 删除全部旧武器素材：17 张 `*_model.png`、旧 item model、旧 geo、旧贴图 atlas，
  以及 `gear-art-b9buv489` 中对应的武器暂存文件；旧的 3D 武器生成器已移除。
- 新增 `tools/weapon_sprites.py`：17 张 128×128 写实 2D 精灵（金属/皮革/木纹/磨损/
  局部能量色）。
- 每把武器 item model 使用 `builtin/entity` + `display` 表；普通武器类仍是
  `SwordItem`，不接 GeckoLib。
- Fabric 的 `item/generated` 管线会把高分辨率贴图按 16px 裁剪，因此新增
  `DshWeaponSpriteRenderer`（Fabric DynamicItemRenderer）绘制 full-UV quad；
  位置、旋转、缩放全部来自 item model 的 `display`，不在 renderer 里叠加 perspective。
- 第三人称宽度用相反 90° yaw 修正（自定义 quad 法线与 vanilla 生成面不同），
  第一人称/GUI/地面/fixed 分别保留独立 display。
- 真机已验证：第三人称剑身完整可见、手部位置正确；第一人称和生存背包 17 把武器均可辨认。

### 7.1 第三人称尺寸补充

初次实现的第三人称 scale 为 1.12，真机里武器明显偏小。参考项目 `chixiao` /
`guowang` 等 2D 武器的 display scale 为 1.5–2.8；`gaotangangjian` 的 0.81 建立在其
贴图几乎铺满整张图的前提下。现统一改为第三人称 1.75（第一人称 0.78），并在真机
确认重力锤/木刀不再缩成手里的小棍。
