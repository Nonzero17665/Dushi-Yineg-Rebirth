## Context
当前装备已经有 17 把武器、6 套服装、21 件 Trinkets 饰品及 69 张程序生成的 16×16 图标，但视觉差距来自表现层：多把装备复用同一轮廓、护甲层是对原版皮革 UV 染色、武器仍使用原版 handheld/generated 平面模型、Trinkets 只负责槽位而饰品没有角色身上的渲染。用户要求“素材重置”，目标是整体提升到可辨识、统一 Minecraft 像素风且穿戴/持握时确实可见；参考 jar 已只读检查，不会复制其资源或代码。

## 方案
分两层实施，先完成素材本身，再完成让素材可见的必要渲染接线；不引入新的前置，沿用当前 Fabric 1.21.1、GeckoLib 与 Trinkets。

1. **重建 69 件物品图标**
   - 替换 `tools/geargen.py` 当前按少数几何轮廓批量生成的方案，建立明确的物品清单、分辨率与五阶材质调色板。
   - 每件武器按具体类型绘制独立剪影与结构标识；证件、腕带、耳机、挂饰各用不同构图；材料保留可一眼区分的形状和材质纹理。
   - 在最终目标像素网格上绘制，先验收 16×16 可读性；需要更多结构的 S 级武器/饰品提供 32×32 版本，避免先画 32 再压小导致关键细节消失。
   - 文件名、item id、模型路径保持兼容；重制过程不再依赖 `/tmp` 中的 vanilla 文件，修正当前生成器对 `DSH_LEATHER_DIR` 的外部路径依赖，并改成先生成到临时目录、全部验证通过后再替换目标，避免半途留下混合版本。

2. **重制六套护甲贴图**
   - 保持 64×32 原版 armor-layer UV 和现有 `ArmorMaterial.Layer` 资源路径，逐套按 UV 区域绘制而非全图染色/固定行条纹。
   - 为白鸦学院、疾走运动、第七分局、白塔研究所、夜莺黑市、零号原型建立一致的套装符号、布料/金属/发光材质和边缘高光。
   - 先保证原版穿戴模型下贴图对齐、透明区正确、盔甲四部位区分明确；保留耐久条、附魔 glint 和染色兼容性预期。

3. **武器持握与动作表现**
   - 保留现有 70 份 PAL 玩家动画和 `WeaponStyle` 分类，不重写已经可用的动作系统。
   - 给武器物品 JSON 增加适当的原版 display transforms；检查剑/钝器/长柄的第一和第三人称大小、朝向、左手/展示框效果。
   - 将现有 `weaponStrike()` 和 `SkillFxLibrary` 家族动作作为基础，为刀、棍/锤、长柄三类分别整理挥击轨迹、命中火花/冲击波，让特效的方向、长度和武器类别一致。
   - 本阶段不另写自定义持手渲染器，优先使用原版 item model transforms，避免与 PAL 第一人称模型及物品渲染图集冲突。

4. **护甲与饰品角色显示**
   - 先用现有 `ArmorItem`/`ArmorMaterial` 穿戴渲染展示重制护甲贴图；单独安排三套代表性护甲（第七分局、夜莺、零号）验证贴图与遮挡。
   - 使用 Trinkets 现有槽位和 API 为证件、腕带、耳机、挂饰接入可见的 `TrinketRenderer`：胸前、腕部/手部、头部、腰部各有适合像素尺度的附着位置；处理第一/第三人称、盔甲遮挡与玩家模型缩放。
   - 装饰优先采用简单稳定的像素物品贴图/几何挂件，不为每个饰品强制新增 GeckoLib 前置或模型动画。

## 关键文件
- 素材生成与资源：`tools/geargen.py`、`assets/dushiyineng/textures/item/`、`textures/models/armor/`、`models/item/`
- 装备注册与套装：`src/main/java/com/dushiyineng/gear/DshGear.java`、`GearMaterials.java`、`DshWeaponItem.java`、`DshArmorItem.java`、`DshTrinketItem.java`
- 动作与挥击：`src/main/java/com/dushiyineng/combat/WeaponStyle.java`、`src/client/java/com/dushiyineng/client/state/ClientSkillAnim.java`、`src/client/java/com/dushiyineng/client/vfx/SkillFxLibrary.java`
- 渲染初始化：`src/client/java/com/dushiyineng/client/DushiyinengClient.java`；现有 NPC GeckoLib renderer 只作项目内部 API 参考，不复用 NPC 几何作为装备模型。

## 验证
- 构建期运行 `./gradlew build`，校验资源 JSON、引用路径、物品图标尺寸、armor UV 贴图尺寸、Trinkets 物品槽标签，以及所有注册装备都有对应图标/模型/语言键。
- 检查最终 jar 包含新图标、六套护甲层、物品模型和饰品 renderer 代码。
- 不启动游戏代替用户做玩法/视觉测试；输出后由用户在游戏里检查背包图标、第一/第三人称武器、六套护甲穿戴和四种饰品位置。
- 当前已确认的约束：不增加额外前置；继续沿用已批准的 Trinkets 前置。