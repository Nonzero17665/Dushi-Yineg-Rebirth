# 都市异能：新生

**Dushi Yineg: Rebirth** · Minecraft 1.21.1 · Fabric · 作者 lzy_6

高自由度都市异能沙盒：13 种异能本源、92 个技能，E～S 级怪物与怪人威胁，以及一座可探索的
湾岸都心。

## 内容

- **13 个可选异能本源**：蛮力、硬化、气流、电流、共振者、暗影行者、空间使、极速者、重力使，
  以及矢量操作、原子崩坏、未元物质、心理掌握；共 92 个技能。
- **矢量操作（S 级 · 一方通行式重做，v4 / v4.1）**：矢量冲击（24 格矢量炮）、矢量加速、
  导向踏击、矢量偏移（开关场：减速 / 虚弱 / 挖掘疲劳，并把来袭投射物折射 60°）、
  矢量反射（开关场：反弹伤害与投射物、过滤负面状态；与偏移互斥）、黑翼、
  等离子体（头顶上空蓄能 3 秒 → 扔向视线目标 → 落点 10 格爆炸）；专属云雾风眼 / 黑羽 /
  电离光球特效与 4 张新贴图，开关场 HUD 显示 FIELD ON。见
  [矢量操作 v4](design/vector-rework-v4.md)。
- **成长**：E–S 个人评定、体魄/反应/负荷/威力四维、DP 能力开发树（被动 + Capstone）、
  技能掌握度、六槽装填、长按蓄力三档。
- **湾岸都心**：2048×2048 城市维度、542 栋建筑、71 种模板、4 条公交/轨道线路共 31 站、
  翡翠绿环、环城林带、88 个口袋公园；写字楼、学园城、体育场、光子谷、澄川绿岸、云湾 CBD、
  潮汐湾港区与旧城废墟。
- **怪人与怪物图鉴**：一阶 E–S 各 1 个怪人 + 1 个怪物（共 12 个新敌人），参考《一拳超人》
  的灾害等级（狼 / 虎 / 鬼 / 龙 / 神），新阵营「怪人结社·回廊」与「异变兽」，以及
  A 级起可进入的 6 波连战秘境「怪人回廊」。
- **城市系统**：通勤终端、城市电网与能力开发机、装备/武器/饰品、NPC、阵营、委托、试炼、
  秘境、旧城裂隙事件。
- **全息发电系统**：风力涡轮机、光伏阵列、储能电池组、电网中继塔、能力开发机均采用
  GeckoLib geo 动画模型（风机转子、追踪面板、全息环、悬浮屏），简洁冷青全息风、可朝向放置；
  风力涡轮机为 **5 格高多块结构**（底座 + 3 塔杆 + 顶舱，三叶转子半径约 1 格）。
- **界面**：左上角全息技能面板、档案 / 能力开发 / 通勤 / 电网等全息终端。

## 前置需求

- Minecraft 1.21.1，Fabric Loader 0.20.1+，Java 21+
- 必需模组：Fabric API、Player Animation Library、GeckoLib、Trinkets、
  Cardinal Components（Base & Entity）

## 常用命令（需管理员 / 单人世界开启作弊）

- `/dsh awaken <ability>`、`/dsh grade up`、`/dsh dev grant <n>`、`/dsh dev learn <node>`
- `/dsh enemy info <id>` — 查看怪人 / 怪物等阶、灾害等级与设定
- `/dsh enemy spawn <id>` — 生成指定敌人
- `/dsh realm enter kaijin` — 进入「怪人回廊」（需要 A 级登记等级）
- `/dsh selftest` — 全套自测

## 设计文档

- [矢量操作 v4 · 一方通行式重做（S 级）](design/vector-rework-v4.md)
- [异能扩充 v3](design/ability-expansion-v3.md)
- [怪人 / 怪物图鉴与模型修正](design/kaijin-codex.md)
- [第一人称 HUD](design/hud-v2-hologram.md)
- [湾岸都心 v3](design/city-map-v3-p4.md)
- [发电系统 · GeckoLib 全息 geo 模型](design/power-holo-geo.md)

## 致谢

灵感来自 AcademyCraft / AcademyCraft-Reborn 等经典学园都市异能模组，以及《一拳超人》的
英雄 / 怪人与灾害等级设定。本项目为独立原创作品，与上述项目及原作无关联或官方背书。

## 许可协议

本项目采用 **GNU General Public License v3.0（GPL-3.0）** 发布，完整条款见根目录
[LICENSE](LICENSE)。你可以自由使用、修改、分发与再分发本模组（包括商业用途与整合包收录）；
若分发修改版本或衍生作品，必须以相同许可开源，并保留版权与许可声明。

音效为 CC0 1.0 公共领域素材，来源记录在 [tools/sfx-credits/](tools/sfx-credits/)；
其余代码、模型、贴图、城市蓝图与文档均为项目原创，同样按 GPL-3.0 发布。

Copyright (c) 2026 lzy_6
