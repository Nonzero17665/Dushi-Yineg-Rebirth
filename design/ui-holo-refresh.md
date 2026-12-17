# 全系 UI 全息化重做（UI 3.0）

日期：2026-12-17

> 后续：第一人称 HUD 已按用户验收意见单独重做为「左上角只显示当前选中技能」的 v2.2 面板，
> 旧 HUD（六格技能栏 / 右下能量条 / 右上状态）已停用；其他 Screen 保持本文记录。见
> [hud-v2-hologram.md](hud-v2-hologram.md)。

## 0. 参考与目标

参考：AcademyCraft-Reborn 的 `AbilityDeveloperScreen` / `AbilityDeveloperLayoutEditor` / GUI 贴图资源。

Reborn 的界面观感可以拆成几条：

1. **底色深、留白多**：大面积深色画布，只在关键位置放信息；
2. **强调色很少**：白色/浅蓝为主，强调元素只占很小面积；
3. **卡片轻**：细描边 + 轻微底色，不堆扫描线、括号、发光条；
4. **层级清楚**：标题字重高、section 用小字标签、正文弱一档；
5. **交互简单**：页签 + 图标节点 + 悬停详情，其余信息收起。

本轮按这些原则，替换原来偏"重装仪表盘"的视觉 —— 深海军蓝底、青色主信息、品红警示、金色通用、绿色成功；全部 UI 只使用一套色板与一组图形基元。

## 1. 设计 token（`Palette`）

| token | 值 | 用途 |
|---|---|---|
| INK | `#050A12` | 全屏最深底色 |
| PANEL | `#0A1624` | 一级面板 |
| SURFACE | `#0D1B2B` | 卡片 / 输入槽 |
| SURFACE_HI | `#14283C` | 悬浮 / 选中 |
| BORDER | `#1B3A52` | 面板描边 |
| BORDER_HI | `#2E6A8A` | 高亮描边 |
| LINE | `#183247` | 分隔线 |
| CYAN | `#52E6FF` | 主信息 / 可交互 |
| BLOOD | `#FF4D7A` | 警示 / 强调 / Capstone 选中 |
| GOLD | `#FFC857` | 通用素养 / 稀有 A |
| GREEN | `#58F0B0` | 成功 / 在线 |
| VIOLET | `#A98BFF` | 稀有 B / Capstone |
| PAPER | `#F2FAFF` | 标题 / 关键数值 |
| GRAY | `#9AB0C4` | 次要正文 |
| DIM | `#5F7B94` | 弱化说明（比旧版提亮，暗底上也读得清） |

附带 `Palette.alpha(color, a)` 与 `Palette.mix(from, to, t)` 两个小工具，各页不再硬编码色值。

## 2. 图形基元（`Chrome` v2）

| 基元 | 变化 |
|---|---|
| `rounded()` | 新增：真正圆角矩形（逐行收缩），替代旧斜切块 |
| `shape()` | 兼容旧调用，现在是圆角矩形 |
| `panel()` | 轻投影 + 1px 描边 + 顶部细高光，去掉扫描线/左侧条/角标 |
| `accentPanel()` | 左侧 2px 色条版本，留给需要强调的卡片 |
| `backdrop()` | 去掉密集网格、扫描线、四角括号、状态点；改为顶部冷光渐隐 + 23px 稀疏点阵 + 极细顶线 + 底部暗角 |
| `tab()` | 设为下划线样式：选中青字 + 2px 高光下划线；未选中灰字 + 短底线 |
| `button()` | 新增：`primary` 强调按钮（强调色填充 + 深色字）、ghost 按钮（描边 + 悬浮高亮）；另有 disabled 态 |
| `chip()` | 新增：圆角胶囊小标签（设施类型、状态、稀有度等） |
| `dot()` | 新增：3×3 状态点 |
| `keycap()` | 新增：键帽提示（ESC 等） |
| `bar()` | 圆角轨道 + 圆角填充 + 顶部高光 |
| `band()` | 从大块红色斜带改为极淡的全息光晕（人物后方）+ 三条淡淡数据线 |
| `corner()` / `figure()` | 保留，尺寸略收紧 |

核心变化是「**减少边框、发光与纹理**」：所有面板只留描边 + 顶部高光 + 轻投影，层次靠明度而不是多层框线。

## 3. 逐屏改造

### 3.1 觉醒 `AwakeningScreen`

- 顶部品牌条 + 英文副标题 + 右上「共 N 项」胶囊；
- 选项从 20px 高条状变为圆角卡片：左侧稀有度徽标（小胶囊，按稀有度上色）、中间名称、右侧「选择 / 觉醒 →」；
- 消除红底悬停；悬停改为青色描边 + 抬亮底色；
- 底部「随机觉醒」改为青色主按钮，「稍后再说」为 ghost 按钮；
- 滚动条改为圆角细条。

### 3.2 能力开发 `AbilityTreeScreen`

- 顶栏：3px 青色竖条 + 标题 + 副标题；右侧「评定 E级」+ 青色胶囊「DP 03」；
- 页签：分段控件（圆角底槽 + 激活色块胶囊）；能力专精=青，通用素养=金；
- 树画布：稀疏点阵代替网格；底部 E～S 刻度；
- 节点：圆角卡片（主动 26px / Capstone 32px），投影 + 悬浮外发光；
  - 已学：主题色描边 + 深色混合底 + 左上绿点；
  - 可学：描边在主题色与亮色间呼吸；
  - 锁定：描边混入 34% 主题色，图标 68% 透明度，可读但不抢眼；
  - 花费角标改为右下小胶囊；
  - 悬停 / 待确认 / 前置链节点高亮描边；
- 边：`s-type` 三次贝塞尔；高亮链最后绘制并加粗到 2px；其余按状态分三档透明度；
- 右侧「节点档案」：改为标题 + 小标签 + key/value 行（层级 / 花费 / 掌握 + 掌握条）+ 描述 + 前置条件列表；底部确认按钮悬停才变亮；重置为 ghost 按钮；
- 空状态提示文字重排；页脚为操作提示 + ESC 键帽。

### 3.3 档案面板 `DshScreen` + 全部页面

- 顶栏：竖条 + 「档案」+ `ANOMALY ARCHIVE`；页签右对齐，改为下划线样式；顶部分隔线只一条；
- 三栏卡片：`Chrome.panel` 新皮肤；列头加青色/品红状态点 + 标题 + 细线；
- 页脚：状态点 + 页面提示 + 右侧「实时在线 / 防御中」；
- 内容起始位置微调（+5px），页面内容自动适配；
- 页面级清理：
  - 所有硬编码暖灰/纸白颜色统一改为 Palette token；
  - 状态页：属性条改用新 `Chrome.bar`，体质/反应/负荷/威力分别青/白/品红/金；「+」改为圆角小按钮；人物区能量改为圆角玻璃胶囊（2× 大数字 + 青色能量条 + 「能量」标签）；
  - 队伍/任务/试炼：操作按钮改为 `Chrome.button`（邀请=青，解散/离开=品红，领取/开始=青）；
  - 技能页：槽位圆角边框 + 图标暗底圆角；底部提示缩短不再被裁切；人物区能量改为小胶囊；
  - 设置页：开关改为轨道 + 圆点；提示文字颜色统一。

### 3.4 城市通勤终端 `CommuterTerminalScreen`

- 顶栏品牌条 + 右上当前维度胶囊（主世界绿 / 学园都市金）+ 冷却显示 + 分隔线；
- 返程记录卡片：状态点标题、维度 chip、大号坐标、说明、细分隔线、两行通勤说明；
- 「进入学园都市」青色主按钮；「取消」ghost；城市内主按钮为品红「返回主世界 · 上次位置」，次按钮 ghost「返回世界出生点」；
- 页脚 ESC 键帽 + 右侧说明。

### 3.5 城市电网终端 `PowerMonitorScreen`

- 顶栏品牌条 + 右侧角色金色 chip + 设施名 + 分隔线；
- 两张卡片：状态点标题 + 小 chip（在线 / 供电正常）；圆角进度条；key/value 对齐；
- 开发机底部：研究进度条 + 进度数值 + 实验室 DP + 「提取 N DP」主按钮（不可用时 disabled ghost）；
- 非开发机显示说明。

### 3.6 技能轮盘 `SkillWheelScreen`

- 背景压暗改为深蓝半透明；
- 扇区配色改为青蓝系：悬停扇区亮青、当前扇区稍暗青，空槽更暗；
- 图标框改为圆角卡片 + 投影 + 6px 圆角，当前槽用小红点标记；
- 刻度 / 内外环 / 分隔线换新色；
- 中心提示「松开确认 / 点击选择」用 PAPER；
- 详情行颜色：冷却中金色、可切换/当前青色。

### 3.7 HUD

- 能量条：圆角胶囊外描边 + 深底 + 圆角青蓝填充 + 顶部高光（替代矩形双色条）；
- 蓄力条：同样胶囊化；
- 技能槽：圆角边框 + 投影 + 圆角暗底。

### 3.8 对话 / 商店

- 面板换新皮肤，去角标；立绘框改圆角描边；
- 对话选项改为圆角卡片 + 左侧色条，悬停青描边；
- 商店列表项改为圆角行，选中行青色半透明描边；购买按钮用主按钮；数量按钮圆角化；
- 文字色全部改为 Palette token。

## 4. 验证

- `gradlew build`：BUILD SUCCESSFUL；`gear-asset-contract: OK (6 套护甲 / 76 个物品模型)`；`noUiLint` 通过。
- 真机（`ui-polish` 测试世界，854×480 窗口）逐屏截图确认：
  - 觉醒界面：卡片列表、稀有度徽标、主按钮；
  - 能力开发：能力专精 11 节点 + 通用素养 8 节点；悬停高亮前置链；右侧详情；成本胶囊；双页签切换；
  - 档案面板：状态、队伍、技能、任务、试炼五页；
  - 城市通勤终端；城市电网终端（开发机，3.9k / 19.2k 研究进度、按钮 disabled 态）；
  - 技能轮盘（按住 G）；HUD 槽位与能量胶囊。
- 截图保存在 `.screenshots/ui-refresh-2026-12-17/`（该目录被 `.gitignore` 忽略，仅作本地验收证据）。
- 测试世界已删除，客户端已关闭。

## 5. 变更文件

- `src/client/java/com/dushiyineng/client/menu/Palette.java`
- `src/client/java/com/dushiyineng/client/menu/Chrome.java`
- `src/client/java/com/dushiyineng/client/menu/Txt.java`
- `src/client/java/com/dushiyineng/client/menu/DshScreen.java`
- `src/client/java/com/dushiyineng/client/menu/AbilityTreeScreen.java`
- `src/client/java/com/dushiyineng/client/menu/AwakeningScreen.java`
- `src/client/java/com/dushiyineng/client/menu/CommuterTerminalScreen.java`
- `src/client/java/com/dushiyineng/client/menu/PowerMonitorScreen.java`
- `src/client/java/com/dushiyineng/client/menu/Content.java`
- `src/client/java/com/dushiyineng/client/menu/page/{StatusPage,PartyPage,SkillsPage,QuestsPage,TrialsPage,ConfigPage}.java`
- `src/client/java/com/dushiyineng/client/menu/dialogue/NpcDialogueScreen.java`
- `src/client/java/com/dushiyineng/client/menu/shop/NpcShopScreen.java`
- `src/client/java/com/dushiyineng/client/hud/HudRenderer.java`
- `src/client/java/com/dushiyineng/client/hud/SkillWheelScreen.java`

## 6. 已知边界

- 字体仍是 Minecraft 默认位图字体；没有引入外部字体/贴图资源，纯代码基元实现，方便跟随资源包切换。
- 对话与商店界面通过了编译与代码级改造，但本轮没有在真机里触发 NPC 对话/商店逐屏截图；它们和已验证屏幕共用同一套 `Chrome`/`Palette` 基元。
- 技能树节点坐标仍由服务端布局生成；布局编辑器与手调坐标 JSON 仍属后续项。
