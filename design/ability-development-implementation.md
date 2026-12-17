# 能力开发系统 + 高科技 UI + 技能指针修复：实现记录

日期：2026-12-17
对应方案：[ability-development-and-power-plan.md](ability-development-and-power-plan.md)

> 后续扩充（异能 v3）：新增矢量操作、原子崩坏、未元物质、心理掌握 4 个本源 × 7 技能，
> 可选本源由 9 → **13**、技能 64 → **92**；旧 9 系的实现记录仍以下文为准。见
> [ability-expansion-v3.md](ability-expansion-v3.md)。

## 1. 已实现（能力开发）

### 服务端

- `DevelopmentState`（`dushiyineng:development` attachment）：保存 `dp`、`spent`、`learned`、`mastery_bonus`、`respec_count`、`last_respec_at`；死亡保留，旧存档自动迁移。
- `DevelopmentTree`：9 个能力各生成一棵树：
  - 起始技能为免费节点，自动学会；
  - `AbilityType.unlocks` 里的技能成为需要 DP 的主动节点；
  - 每系 3 个被动 + 2 个 Capstone 选项（2 选 1）；
  - 前置依赖、层级门槛、choiceGroup 与坐标全部由服务端统一下发。
- `DevelopmentService`：
  - 觉醒送 2 DP；评定升级送 D2/C2/B3/A3/S4，共 14 点；
  - 首次把技能掌握度练满 +1 DP，最多 4 次；
  - 被动修正覆盖：技能伤害、冷却、消耗、能量上限、回能、最大生命；
  - 掌握度分 0～4 阶（每 25 掌握度一阶），每阶给对应技能伤害、消耗、冷却的小幅加成；
  - 重置开发：返还已花 DP，保留免费起始技能与掌握度，冷却 2400 tick（2 分钟）；
  - 旧存档：已学技能对应的节点全部免费保留，并按当前评定补发全部 DP；不会剥夺旧技能；
  - 重置时清理已付费但不再会的技能与装填槽。
- `AwakeningService`：
  - 新角色评定升级不再自动发放全部解锁技能，改为发 DP；
  - 旧角色保留已学技能；
  - 觉醒时自动挂载起始节点并送初始 DP。
- `SkillCaster` / `EnergyPool` / `StageStats` 接入开发被动与掌握阶：
  - 伤害 / 冷却 / 消耗乘区；
  - 回能、能量上限、最大生命；
  - 掌握度获取加速；
  - 命中涨掌握 0.08/次（原 0.025）。
- 网络：`DevelopmentSyncPayload`（S2C JSON 快照）、`DevelopmentActionPayload`（C2S：0 学习 / 1 重置 / 2 请求快照）。
- 管理命令：`/dsh dev`、`/dsh dev grant <n>`、`/dsh dev learn <node>`、`/dsh dev reset`、`/dsh dev sync`。
- 客户端验收命令：`/dshdev open`、`/dshdev panel`、`/dshdev skills`。

### 客户端

- 默认 J 打开 `AbilityTreeScreen`（档案面板仍是 K）。
- 树界面：520×300 逻辑布局、左侧树 + 右侧节点档案 + 底部说明；支持：
  - 节点悬停高亮与详情（名称、类型、层级、花费、掌握/R 阶、前置、效果）；
  - 左键学习、节点花费角标、可用 / 已学 / 锁定状态；
  - Capstone 二选一；
  - 重置开发按钮；
  - 鼠标命中与绘制共用 `nodeRect`，不存在第二套坐标。
- 档案面板 / 技能页 / 技能轮盘全部切换到新的高科技配色与组件。

## 2. 高科技 UI

- `Palette`：深海军蓝底、青色信息色、品红危险色、骨白标题、亮绿成功色。
- `Chrome`：
  - 八边形切角 `shape`；
  - 双描边 + 扫描线 + 顶部数据条 + 左右状态条的全息 `panel`；
  - 全屏透视网格、扫描线、角落定位括号的 `backdrop`；
  - 青色激活页签、品红下划线；
  - 品红 / 青色斜向全息带 `band`；
  - 双色进度条与右下勾角。
- `DshScreen`（档案面板）：
  - 全息底板、英文副标题、实时状态；
  - 三栏面板用新 `Chrome.panel`；
  - 页签、页脚、底部提示换新配色。
- `SkillsPage` / `Content.slot`：青色描边的玻璃技能槽，替代反色纸白槽。
- `SkillWheelScreen`：外圈刻度线、双环、青色 / 品红高亮。
- `AwakeningScreen`、`NpcDialogueScreen`、`NpcShopScreen`：接入 `backdrop` / 新面板色。
- HUD：能量条改成青色双段、槽位边框改为青色 / 品红、深色玻璃底。

## 3. 鼠标偏移修复

### 3.1 档案面板切页

根因：`DshScreen.drawColumns()` 在 180ms 横向滑入动画期间按 offset 平移了列和悬停坐标，
但 `mouseClicked` 直接用未平移的坐标做命中，导致刚切页时点击偏约 120 逻辑像素。

修复：`mouseClicked` 先把 `switchedAt` 置为动画结束时刻，让列立即落位后再做命中测试；
渲染与点击换算统一为 `origin + uiScale` 一套坐标。

### 3.2 技能轮盘

根因：`updateHover` 只用中心角度反推扇区；图标框在半径中点，图标边缘 / 外沿可能没选中。

修复：抽出 `iconRect(i, centerX, centerY, scale)`，绘制与命中都用它；先做图标框命中，再回退角度扇区。
同时把轮盘配色更新为新主题。

### 3.3 技能页

`SkillsPage` 的槽 / 行命中区域与绘制采用相同的 `SLOT_PITCH` / `ROW_PITCH`；切页偏移由 `DshScreen` 统一处理。

## 4. 验证

- `gradlew build`：BUILD SUCCESSFUL；`gear-asset-contract: OK (6 套护甲 / 82 个物品模型)`；`noUiLint` 通过。
- 真机验证（`dev-test` 世界）：
  - J 打开能力树，电气使（C 级、DP 31、已用 5）树正常显示；
  - 鼠标悬停节点显示详情面板；
  - 左键学习「电击突刺」：DP 24→23、已用 0→1、节点亮青边；
  - 左键学习「导体体质」等被动节点，节点状态与 DP 正常；
  - 重置开发按钮：DP 返还、节点清空、免费起始节点保留；
  - 档案面板技能页：新主题显示正常，鼠标悬停行与点击命中与显示一致；
  - 测试世界已删除，客户端已关闭，用户世界保留。

## 5. 已知边界 / 下一步

- 电力系统已后续实装（见 [power-system-implementation.md](power-system-implementation.md)）：风力/光伏/储能/中继塔/能力开发机，开发机可凭研究进度提供最多 6 点受限 DP。
- 开发点任务奖励尚未接任务系统（目前只有评定升级与掌握度）；可接 `QuestService` 时补。
- 能力开发机已在世界中实装，可右键打开电网终端；便携开发平板实体尚未实装。日常开发入口仍是 J / `/dshdev open` / `/dshdev skills`。
- 第 7 技能槽、预设等 Utility 节点尚未实现；先保留为后续扩展。
- 27 个被动 + 18 个 Capstone 选项（每系 2 选 1）目前是数值 / 通用乘区实现；更有机制感的被动（连锁、护盾反震等）需要按系单独写服务端逻辑。
- 当前树内容在 `DevelopmentTree` 代码表中，未落到 data JSON；接口已经按节点 DTO 走，迁 JSON 不影响 UI / 网络。
- 技能轮盘的指针修复已按几何统一实现，真机轮盘交互可再验收一次。

## 6. 2026-12-17：新增技能补全与“点亮没拿到异能”修复

- `DevelopmentService.repairMissingSkills`：上线时按已点亮主动节点把缺失技能补回 `known` 并同步装填；
  正常路径仍由 `learn` 同时写节点与技能。已在实机确认 6 个电气主动节点全部进入技能页。
- 主动节点档案会显示伤害 / 射程 / 消耗 / 冷却 / 动作时长速览（`DevelopmentTree.activeDesc`）。
- W3.1 的 12 个远程技能补齐中英文名、图标与专属释放动作；非体术蓄力改为按本源的
  8 种姿态。详见 [skill-animation-v2.md](skill-animation-v2.md)，自测命令 `/dsh selftest skill`。
