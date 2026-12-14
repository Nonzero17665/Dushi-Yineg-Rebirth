#!/usr/bin/env python3
"""战斗音效（第二版）的素材来源与许可。

当前 `src/main/resources/assets/dushiyineng/sounds/*.ogg` 由
`tools/fetch_sfx_v2.py`（下载素材）+ `tools/sfx_v2.py`（混音/电平/编码）生成。

所有素材都来自 **Robj1925/free-sfx-library** —— 这是一个把多个 CC0 库聚合在一起、
并逐个上游仓库核对许可的合集（7,863 个音频，13 个来源）。本模组只用到下面四个来源：

| 来源 | 上游 | 许可 | 本模组用到的内容 |
|---|---|---|---|
| sfx-kit | https://github.com/wyzowl/sfx-kit | CC0 1.0 | whooshes / impacts / booms-and-bass / risers-and-fallers / reverse-whooshes / swishes-and-zips / shimmers / cinematic-hits |
| soundkit | https://github.com/soundza/soundkit | CC0 1.0（音频） | sfx 目录下的 design 音效（whoosh / punch-swish / deep-bass-thump / glassy-reverse-sweep / fast-ascend-riser 等） |
| plinkfx | https://github.com/maximilianfeix/plinkfx | CC0 1.0（音效） | magic / explosion / hit / shoot / powerup / world 里少量 take |
| lavender-cc0-sounds | https://github.com/lavenderdotpet/CC0-Public-Domain-Sounds | CC0 1.0 | 100-CC0-SFX、75-CC0-Breaking-Falling-Hit、80-CC0-RPG-SFX 里少量 take |

- 合集仓库：https://github.com/Robj1925/free-sfx-library
- 合集许可说明（逐来源核对结论）：`LICENSE-NOTES.md`（已复制进本目录）
- CC0 1.0 全文：https://creativecommons.org/publicdomain/zero/1.0/
  （CC0 不要求署名，这里保留来源只为以后能追溯）

## 我们做了什么处理

不是"下载即用"，素材经过 `tools/sfx_v2.py` 的统一加工：

1. **三层叠**：瞬态（打击/挥空）+ 低频体（boom / bass，做轻度 tanh 饱和产生谐波，
   这样笔记本小喇叭也听得见纯 <100Hz 的能量）+ 元素色（电/风/石/空间/暗影）。
2. **电平**：层先按 K 加权响度归一到同一基准（gain 才是真可比 dB）；事件内按
   "锤击窗口（起音前 10ms ~ 后 240ms）"对齐到同一电平；事件族之间按
   `GROUP_OFFSET` 拉开（起手比命中轻 3 dB，蓄力三级逐级升，领域最重）；
   最后一轮统一增益把命中族整段响度落到 −16 LUFS。
3. **峰值**：软拐点（tanh）压峰，源文件峰值压在 −1.5 dBFS ——
   Vorbis 在瞬态上会过冲 0.5–1 dB，按 −1 dB 做会削波（实测出现过 +0.29 dBFS）。
4. **编码**：48kHz 单声道 Vorbis（`-q:a 6`），每个事件 2–3 个变体，
   由 `sounds.json` 列出，客户端随机挑选；`SkillFx` 再叠 ±5% 音高抖动。

## 刻意避开的东西

- 铃、钟、金属余韵：用户明确要求去铃声，配方里不再有任何 bell / metal-clash 主体层。
- 慢起音素材（curse 类，attack 380–550ms）：听感是"闷响 + 噪声"，已从主体中移除。
- 单文件事件：旧版每个事件只有一个 ogg，连招时机械重复。

## 历史方案（已弃用，脚本会拒绝覆盖）

- `tools/soundgen.py`：numpy 程序合成（2026-12 上旬的占位方案）
- `tools/soundfetch.py`：Kenney 音效包（太卡通，与技能对不上）
- `tools/realsfx.py`：plinkfx 单层写实近战（有声但缺乏层次，且多个事件 RMS 低到听不见）
