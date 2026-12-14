"""第二版战斗音效：用专业设计的 CC0 素材（sfx-kit / soundkit / plinkfx / lavender）
重新配 26 个事件，每个事件 2–3 个变体，统一响度与峰值。

素材由 tools/fetch_sfx_v2.py 下载到 build/sfx-src/。
运行：python -I tools/sfx_v2.py

设计原则：
- 起手音短（≤0.45s）且比命中音轻 3–4 LU，避免盖住紧随其后的命中拍；
- 命中音以"瞬态 + 低频体 + 元素色"三层叠，低频层做轻度饱和加谐波，
  这样小喇叭也听得见（纯 <100Hz 的 boom 在笔记本上等于没声）；
- 每个事件多个变体 + 运行时随机变调（见 SkillFx），连续出招不重复；
- 避开铃/金属余韵（用户明确要求），不再用慢起音的 curse 类素材做主体；
- 统一 K 加权响度（起手 -18 / 命中 -15 / 蓄力三级递增 / 领域 -14 LUFS），
  真峰值 ≤ -1 dBFS，全程 48kHz 单声道 OGG。
"""

from __future__ import annotations

import json
import shutil
import subprocess
import sys
from pathlib import Path

import numpy as np
from scipy import signal
from scipy.io import wavfile
from scipy.ndimage import maximum_filter1d

ROOT = Path(__file__).resolve().parents[1]
SRC = ROOT / "build/sfx-src"
CACHE = SRC / "decoded"
WORK = ROOT / "build/sfx-work-v2"
OUT = ROOT / "src/main/resources/assets/dushiyineng/sounds"
SOUNDS_JSON = ROOT / "src/main/resources/assets/dushiyineng/sounds.json"
SOURCES_JSON = ROOT / "build/sfx-sources-used.json"
SR = 48000
LAYER_LUFS = -18.0
# 源文件峰值留 -1.5 dBFS：Vorbis 在瞬态上会过冲出 0.5–1 dB，
# 按 -1 dB 做会在解码后顶到 0 附近（实测出现过 +0.29 dBFS 的越界样本）。
CEILING = 0.841
# 命中族整段落地的绝对电平：这是"打上去有多响"的定盘星，
# 其余事件按 GROUP_OFFSET 相对它摆动，所以起手永远比命中轻。
TARGET_HIT_LUFS = -16.0
EVENT_ORDER = [
	"cast_brute", "hit_brute", "cast_stone", "hit_stone", "cast_electric", "hit_electric",
	"cast_gale", "hit_gale", "cast_speed", "hit_speed", "cast_gravity", "hit_gravity",
	"cast_sonic", "hit_sonic", "cast_shadow", "hit_shadow", "cast_spatial", "hit_spatial",
	"guard_block", "guard_parry", "guard_break", "charge_1", "charge_2", "charge_3",
	"dodge", "domain_open",
]


# ---------------------------------------------------------------------------
# 声学工具
# ---------------------------------------------------------------------------

def kweight(x: np.ndarray) -> np.ndarray:
	"""BS.1770 K 加权（48kHz 系数）。"""
	b1 = [1.53512485958697, -2.69169618940638, 1.19839281085285]
	a1 = [1.0, -1.69065929318241, 0.73248077421585]
	b2 = [1.0, -2.0, 1.0]
	a2 = [1.0, -1.99004745483398, 0.99007225036621]
	y = signal.lfilter(b1, a1, x)
	return signal.lfilter(b2, a2, y)


def loudness(x: np.ndarray) -> float:
	"""K 加权响度（不门限；本项目的短音效没有长静音段）。"""
	y = kweight(x.astype(np.float64))
	ms = float(np.mean(y * y))
	return -0.691 + 10.0 * np.log10(max(ms, 1e-12))


def fade(x: np.ndarray, fin_ms: float, fout_ms: float) -> np.ndarray:
	n = len(x)
	ni = min(n, max(1, int(SR * fin_ms / 1000.0)))
	no = min(n, max(1, int(SR * fout_ms / 1000.0)))
	if ni > 1:
		x[:ni] *= np.sin(np.linspace(0.0, np.pi / 2, ni)) ** 2
	if no > 1:
		x[-no:] *= np.cos(np.linspace(0.0, np.pi / 2, no)) ** 2
	return x


def limit(x: np.ndarray, ceiling: float = CEILING) -> np.ndarray:
	"""前视 2ms 的砖墙限幅（瞬时下压 + 80ms 释放）。"""
	look = int(0.002 * SR)
	env = maximum_filter1d(np.abs(x), size=2 * look + 1, mode="nearest")
	target = np.minimum(1.0, ceiling / np.maximum(env, 1e-9))
	rel = float(np.exp(-1.0 / (0.080 * SR)))
	g = np.empty_like(target)
	cur = 1.0
	for i in range(len(target)):
		t = float(target[i])
		if t < cur:
			cur = t
		else:
			cur = t + (cur - t) * rel
		g[i] = cur
	return x * g


def soft_knee(x: np.ndarray, knee: float = 0.80, ceiling: float = CEILING) -> np.ndarray:
	"""拐点以上用 tanh 渐进压缩峰值，峰值上限 ceiling。

	和砖墙限幅的区别：不动拐点以下的波形，只把超过拐点的瞬态柔和地压下去，
	所以平均响度不会像限幅器那样被"按住"（旧版响度收敛失败的根因就在这里）。
	"""
	a = np.abs(x)
	over = a > knee
	out = a.copy()
	out[over] = knee + (ceiling - knee) * np.tanh((a[over] - knee) / (ceiling - knee))
	return np.sign(x) * out


def peak_normalize(x: np.ndarray, peak: float = 0.95) -> np.ndarray:
	m = float(np.max(np.abs(x))) or 1.0
	return x * (peak / m)


def shot_loudness(x: np.ndarray, pre_ms: float = 10.0, win_ms: float = 240.0) -> float:
	"""打击类短音按"锤击窗口"量响度：起音前 10ms 到起音后 240ms。

	为什么不用整段：一次命中的响度感知由起音那一下决定，尾巴长短不该改变
	"这一下有多重"。整段量会把尾巴长的变体算得更轻，让同一套音效忽大忽小。
	返回值只用于横向比较，不是绝对 LUFS。
	"""
	a = np.abs(x)
	k = max(1, int(0.004 * SR))
	env = np.convolve(a, np.ones(k) / k, mode="same")
	onset = int(np.argmax(env >= 0.35 * float(np.max(env))))
	start = max(0, onset - int(pre_ms * SR / 1000.0))
	end = min(len(x), onset + int(win_ms * SR / 1000.0))
	seg = x[start:end]
	if len(seg) < int(0.02 * SR):
		seg = x
	y = kweight(seg.astype(np.float64))
	ms = float(np.mean(y * y))
	return 10.0 * np.log10(max(ms, 1e-12))


def decode(name: str) -> np.ndarray:
	if "." in Path(name).name:
		path = SRC / name.replace("/", "__")
	else:
		path = SRC / (name.replace("/", "__") + ".wav")
	if not path.exists():
		raise FileNotFoundError(f"缺少素材 {path}（先跑 tools/fetch_sfx_v2.py）")
	cache = CACHE / (path.stem + ".npy")
	if cache.exists():
		arr = np.load(cache)
		if arr.dtype == np.float32 and len(arr) > 0:
			return arr.astype(np.float32)
	data = subprocess.run(
		["ffmpeg", "-v", "error", "-i", str(path), "-f", "f32le", "-ac", "1", "-ar", str(SR), "-"],
		capture_output=True, check=True).stdout
	arr = np.frombuffer(data, dtype=np.float32).copy()
	cache.parent.mkdir(parents=True, exist_ok=True)
	np.save(cache, arr)
	return arr


# ---------------------------------------------------------------------------
# 配方
# ---------------------------------------------------------------------------

def ly(src: str, gain_db: float = 0.0, at_ms: float = 0.0, start_ms: float = 0.0,
	   end_ms: float | None = None, pitch: float = 1.0, sat: float = 0.0,
	   fade_in_ms: float = 2.0, fade_out_ms: float = 30.0) -> dict:
	return {"src": src, "gain": gain_db, "at": at_ms, "start": start_ms, "end": end_ms,
			"pitch": pitch, "sat": sat, "fin": fade_in_ms, "fout": fade_out_ms}


def ev(target: float, trim_s: float, variants: list[list[dict]], fade_out_ms: float = 50.0) -> dict:
	return {"target": target, "trim": trim_s, "fade_out_ms": fade_out_ms, "variants": variants}


RECIPES: dict[str, dict] = {
	# ---- 极速（基础轻击 / 连击 / 闪避类）----
	"cast_speed": ev(-18.5, 0.30, [
		[ly("sfx-kit/whooshes/whoosh-fast-hard", 0.0, fade_out_ms=70),
		 ly("sfx-kit/swishes-and-zips/zip-out-hard", -9.0, at_ms=20, fade_out_ms=40)],
		[ly("sfx-kit/whooshes/whoosh-fast-medium", 0.3, fade_out_ms=70),
		 ly("sfx-kit/swishes-and-zips/swish-hard", -8.0, at_ms=40, end_ms=160, fade_out_ms=40)],
		[ly("plinkfx/world/swing-1", 0.0, fade_out_ms=70)],  # 取源前 0.30s
	], fade_out_ms=60),

	"hit_speed": ev(-15.0, 0.28, [
		[ly("sfx-kit/impacts/impact-medium-hard", 0.0, fade_out_ms=40),
		 ly("plinkfx/hit/kick-1", -6.0, end_ms=220, fade_out_ms=60)],
		[ly("sfx-kit/impacts/impact-medium-firm", 0.5, fade_out_ms=40),
		 ly("plinkfx/hit/hit-light-1", -6.0, end_ms=110, fade_out_ms=30),
		 ly("sfx-kit/whooshes/whoosh-fast-soft", -10.0, end_ms=180, fade_out_ms=40)],
		[ly("plinkfx/hit/kick-2", -1.0, end_ms=230, fade_out_ms=50),
		 ly("sfx-kit/impacts/impact-light-hard", -3.0, fade_out_ms=30),
		 ly("sfx-kit/swishes-and-zips/swish-hard", -10.0, end_ms=140, fade_out_ms=30)],
	], fade_out_ms=40),

	# ---- 蛮力（重击）----
	"cast_brute": ev(-18.0, 0.42, [
		[ly("sfx-kit/whooshes/whoosh-medium-hard", 0.0, end_ms=400, fade_out_ms=90),
		 ly("soundkit/sfx/punch-swish", -8.0, at_ms=30, end_ms=260, fade_out_ms=50)],
		[ly("sfx-kit/whooshes/whoosh-medium-medium", 0.3, end_ms=400, fade_out_ms=90),
		 ly("plinkfx/world/swing-1", -8.0, at_ms=20, end_ms=300, pitch=0.92, fade_out_ms=60)],
		[ly("plinkfx/world/whoosh-1", 0.0, end_ms=400, fade_out_ms=90),
		 ly("plinkfx/world/thud-1", -12.0, at_ms=60, end_ms=230, fade_out_ms=60)],
	], fade_out_ms=70),

	"hit_brute": ev(-14.5, 0.52, [
		[ly("sfx-kit/impacts/impact-heavy-hard", 0.0, fade_out_ms=50),
		 ly("soundkit/sfx/deep-bass-thump", -4.0, at_ms=20, end_ms=500, sat=1.6, fade_out_ms=140)],
		[ly("sfx-kit/impacts/impact-heavy-firm", 0.3, fade_out_ms=50),
		 ly("soundkit/sfx/deep-bass-thump", -4.0, at_ms=0, end_ms=480, sat=1.6, fade_out_ms=140),
		 ly("plinkfx/hit/punch-2", -8.0, end_ms=330, fade_out_ms=90)],
		[ly("plinkfx/hit/hit-heavy-1", -1.0, end_ms=500, fade_out_ms=110),
		 ly("sfx-kit/impacts/impact-heavy-hard", -3.0, fade_out_ms=50),
		 ly("soundkit/sfx/deep-bass-thump", -8.0, at_ms=0, end_ms=420, sat=1.5, fade_out_ms=120)],
	], fade_out_ms=80),

	# ---- 硬化（石化 / 石甲）----
	"cast_stone": ev(-18.0, 0.44, [
		[ly("sfx-kit/whooshes/whoosh-medium-hard", -3.0, end_ms=400, fade_out_ms=90),
		 ly("plinkfx/world/rock-crumble-1", -7.0, end_ms=420, fade_out_ms=140),
		 ly("soundkit/sfx/deep-bass-thump", -9.0, end_ms=400, sat=1.4, fade_out_ms=120)],
		[ly("plinkfx/powerup/shield-on-1", 0.0, end_ms=430, fade_out_ms=110),
		 ly("sfx-kit/whooshes/whoosh-medium-medium", -6.0, end_ms=400, fade_out_ms=90),
		 ly("soundkit/sfx/deep-bass-thump", -9.0, end_ms=380, sat=1.4, fade_out_ms=110)],
	], fade_out_ms=80),

	"hit_stone": ev(-14.5, 0.58, [
		[ly("sfx-kit/impacts/impact-heavy-hard", 0.0, fade_out_ms=60),
		 ly("plinkfx/world/rock-crumble-1", -7.0, at_ms=30, end_ms=540, fade_out_ms=160),
		 ly("lavender-cc0-sounds/80-CC0-RPG-SFX/stones_04.ogg", -9.0, at_ms=10, end_ms=380, fade_out_ms=80)],
		[ly("sfx-kit/impacts/impact-heavy-firm", 0.3, fade_out_ms=60),
		 ly("plinkfx/explosion/debris-1", -6.0, end_ms=550, sat=1.3, fade_out_ms=160),
		 ly("plinkfx/nature/stone-drop-1", -9.0, at_ms=20, end_ms=220, fade_out_ms=60)],
		[ly("sfx-kit/impacts/impact-heavy-soft", 0.5, fade_out_ms=60),
		 ly("lavender-cc0-sounds/75-cc0-breaking-falling-hit-sfx/bfh1_rock_breaking_03.ogg", -4.0, end_ms=450, fade_out_ms=140),
		 ly("sfx-kit/impacts/impact-medium-hard", -3.0, fade_out_ms=40)],
	], fade_out_ms=110),

	# ---- 电流 ----
	"cast_electric": ev(-18.0, 0.40, [
		[ly("soundkit/sfx/fast-ascend-riser", -2.0, end_ms=400, fade_out_ms=70),
		 ly("soundkit/sfx/digital-zap", -6.0, at_ms=120, fade_out_ms=40),
		 ly("plinkfx/shoot/zap-1", -8.0, at_ms=200, end_ms=350, fade_out_ms=50)],
		[ly("plinkfx/shoot/plasma-1", -2.0, end_ms=300, fade_out_ms=60),
		 ly("soundkit/sfx/digital-zap", -4.0, at_ms=60, fade_out_ms=40),
		 ly("sfx-kit/whooshes/whoosh-fast-soft", -8.0, end_ms=300, fade_out_ms=60)],
		[ly("plinkfx/shoot/zap-2", -2.0, end_ms=160, fade_out_ms=40),
		 ly("soundkit/sfx/fast-ascend-riser", -6.0, end_ms=360, fade_out_ms=70),
		 ly("plinkfx/shoot/plasma-2", -6.0, at_ms=80, end_ms=300, fade_out_ms=60)],
	], fade_out_ms=60),

	"hit_electric": ev(-15.0, 0.48, [
		[ly("sfx-kit/impacts/impact-medium-hard", 0.0, fade_out_ms=50),
		 ly("plinkfx/shoot/zap-1", -4.0, fade_out_ms=40),
		 ly("plinkfx/nature/thunder-crack-1", -10.0, end_ms=450, sat=1.3, fade_out_ms=140)],
		[ly("sfx-kit/impacts/impact-medium-firm", 0.3, fade_out_ms=50),
		 ly("plinkfx/shoot/zap-2", -4.0, fade_out_ms=40),
		 ly("plinkfx/magic/lightning-1", -10.0, end_ms=450, sat=1.3, fade_out_ms=140)],
		[ly("soundkit/sfx/digital-zap", -3.0, fade_out_ms=40),
		 ly("plinkfx/shoot/plasma-2", -2.0, end_ms=300, fade_out_ms=60),
		 ly("plinkfx/hit/kick-1", -6.0, end_ms=220, fade_out_ms=60),
		 ly("sfx-kit/swishes-and-zips/swish-hard", -8.0, end_ms=140, fade_out_ms=30)],
	], fade_out_ms=70),

	# ---- 气流 ----
	"cast_gale": ev(-18.5, 0.42, [
		[ly("sfx-kit/whooshes/whoosh-medium-soft", 0.0, end_ms=400, fade_out_ms=90),
		 ly("soundkit/sfx/quick-air-whoosh", -8.0, at_ms=60, end_ms=360, fade_out_ms=70)],
		[ly("soundkit/sfx/air-whoosh", -4.0, end_ms=420, fade_out_ms=90),
		 ly("sfx-kit/whooshes/whoosh-medium-medium", -6.0, end_ms=400, fade_out_ms=90)],
		[ly("sfx-kit/whooshes/whoosh-slow-medium", 0.0, end_ms=420, pitch=1.1, fade_out_ms=90),
		 ly("sfx-kit/swishes-and-zips/swish-soft", -8.0, at_ms=30, end_ms=230, fade_out_ms=50)],
	], fade_out_ms=70),

	"hit_gale": ev(-15.0, 0.44, [
		[ly("sfx-kit/impacts/impact-medium-soft", 0.0, fade_out_ms=50),
		 ly("soundkit/sfx/compressed-air-whoosh", -3.0, end_ms=420, fade_out_ms=100),
		 ly("sfx-kit/swishes-and-zips/swish-hard", -8.0, at_ms=30, end_ms=170, fade_out_ms=40)],
		[ly("sfx-kit/impacts/impact-medium-firm", 0.3, fade_out_ms=50),
		 ly("soundkit/sfx/air-whoosh", -8.0, end_ms=400, fade_out_ms=100),
		 ly("soundkit/sfx/quick-air-whoosh", -6.0, at_ms=60, end_ms=380, fade_out_ms=80)],
		[ly("plinkfx/world/whoosh-2", -2.0, end_ms=420, fade_out_ms=100),
		 ly("sfx-kit/impacts/impact-medium-soft", 0.0, fade_out_ms=50),
		 ly("soundkit/sfx/deep-bass-thump", -12.0, end_ms=300, fade_out_ms=90)],
	], fade_out_ms=70),

	# ---- 重力 ----
	"cast_gravity": ev(-18.0, 0.55, [
		[ly("soundkit/sfx/deep-sub-drop", -2.0, end_ms=550, sat=2.2, fade_out_ms=160),
		 ly("sfx-kit/whooshes/whoosh-slow-medium", -8.0, end_ms=550, fade_out_ms=120)],
		[ly("sfx-kit/booms-and-bass/bass-sub-drop-short", -2.0, end_ms=550, sat=2.2, fade_out_ms=160),
		 ly("sfx-kit/reverse-whooshes/reverse-whoosh-short-soft", -6.0, end_ms=510, fade_out_ms=100)],
		[ly("soundkit/sfx/deep-bass-thump", -3.0, end_ms=550, sat=1.8, fade_out_ms=160),
		 ly("sfx-kit/whooshes/whoosh-slow-hard", -8.0, end_ms=500, fade_out_ms=120)],
	], fade_out_ms=120),

	"hit_gravity": ev(-14.5, 0.58, [
		[ly("sfx-kit/booms-and-bass/boom-hit-strong", 0.0, end_ms=580, sat=1.6, fade_out_ms=160),
		 ly("sfx-kit/impacts/impact-heavy-firm", -3.0, fade_out_ms=60),
		 ly("soundkit/sfx/deep-bass-thump", -6.0, end_ms=520, sat=1.5, fade_out_ms=140)],
		[ly("sfx-kit/booms-and-bass/boom-hit-medium", 0.3, end_ms=580, sat=1.6, fade_out_ms=160),
		 ly("sfx-kit/impacts/impact-deep-hard", -5.0, end_ms=500, sat=1.4, fade_out_ms=140),
		 ly("sfx-kit/impacts/impact-medium-hard", -4.0, fade_out_ms=40)],
		[ly("plinkfx/explosion/shockwave-1", -4.0, end_ms=580, sat=1.5, fade_out_ms=160),
		 ly("sfx-kit/impacts/impact-heavy-hard", 0.0, fade_out_ms=50),
		 ly("plinkfx/hit/kick-2", -5.0, end_ms=230, fade_out_ms=60)],
	], fade_out_ms=120),

	# ---- 共振（声波）----
	"cast_sonic": ev(-18.0, 0.42, [
		[ly("sfx-kit/risers-and-fallers/riser-1s-strong", -2.0, start_ms=500, end_ms=920, fade_in_ms=20, fade_out_ms=80),
		 ly("sfx-kit/whooshes/whoosh-fast-soft", -8.0, end_ms=380, fade_out_ms=80)],
		[ly("sfx-kit/reverse-whooshes/reverse-whoosh-short-strong", 0.0, end_ms=500, fade_out_ms=90),
		 ly("sfx-kit/swishes-and-zips/swish-soft", -8.0, at_ms=20, end_ms=240, fade_out_ms=50)],
		[ly("soundkit/sfx/fast-ascend-riser", 0.0, end_ms=420, fade_out_ms=80),
		 ly("soundkit/sfx/digital-zap", -10.0, at_ms=100, fade_out_ms=40)],
	], fade_out_ms=70),

	"hit_sonic": ev(-15.0, 0.42, [
		[ly("sfx-kit/impacts/impact-medium-hard", 0.0, fade_out_ms=40),
		 ly("sfx-kit/booms-and-bass/boom-hit-medium", -6.0, end_ms=420, sat=1.5, fade_out_ms=120),
		 ly("sfx-kit/shimmers/shimmer-short-bright", -12.0, at_ms=40, end_ms=420, fade_out_ms=100)],
		[ly("sfx-kit/impacts/impact-heavy-soft", 0.0, fade_out_ms=50),
		 ly("sfx-kit/impacts/impact-light-hard", -2.0, fade_out_ms=30),
		 ly("soundkit/sfx/compressed-air-whoosh", -8.0, end_ms=380, fade_out_ms=100)],
		[ly("plinkfx/shoot/plasma-1", -4.0, end_ms=300, fade_out_ms=60),
		 ly("sfx-kit/impacts/impact-medium-firm", 0.0, fade_out_ms=40),
		 ly("sfx-kit/booms-and-bass/boom-hit-soft", -8.0, end_ms=400, sat=1.5, fade_out_ms=120)],
	], fade_out_ms=70),

	# ---- 暗影 ----
	"cast_shadow": ev(-18.0, 0.52, [
		[ly("sfx-kit/reverse-whooshes/reverse-whoosh-medium-strong", 0.0, end_ms=520, fade_out_ms=110),
		 ly("sfx-kit/booms-and-bass/bass-rumble-short", -10.0, end_ms=500, sat=1.4, fade_out_ms=140)],
		[ly("sfx-kit/reverse-whooshes/reverse-whoosh-short-strong", 0.0, end_ms=490, fade_out_ms=100),
		 ly("plinkfx/world/wind-1", -8.0, end_ms=520, pitch=0.85, fade_out_ms=140),
		 ly("sfx-kit/whooshes/whoosh-slow-medium", -6.0, end_ms=500, fade_out_ms=120)],
		[ly("plinkfx/world/whoosh-1", -3.0, end_ms=450, fade_out_ms=100),
		 ly("sfx-kit/reverse-whooshes/reverse-whoosh-medium-soft", -4.0, end_ms=500, fade_out_ms=110),
		 ly("sfx-kit/booms-and-bass/bass-rumble-short", -10.0, end_ms=450, sat=1.4, fade_out_ms=120)],
	], fade_out_ms=100),

	"hit_shadow": ev(-15.0, 0.46, [
		[ly("sfx-kit/impacts/impact-heavy-soft", 0.0, fade_out_ms=60),
		 ly("sfx-kit/swishes-and-zips/swish-soft", -8.0, at_ms=20, end_ms=200, fade_out_ms=50),
		 ly("plinkfx/hit/block-2", -8.0, end_ms=340, fade_out_ms=90)],
		[ly("sfx-kit/impacts/impact-heavy-firm", 0.3, fade_out_ms=60),
		 ly("sfx-kit/reverse-whooshes/reverse-whoosh-short-soft", -8.0, end_ms=400, fade_out_ms=90),
		 ly("plinkfx/hit/kick-1", -6.0, end_ms=220, fade_out_ms=60)],
		[ly("plinkfx/hit/hit-heavy-2", -3.0, end_ms=450, fade_out_ms=110),
		 ly("sfx-kit/impacts/impact-medium-firm", 0.0, fade_out_ms=50),
		 ly("sfx-kit/swishes-and-zips/swish-soft", -10.0, at_ms=20, end_ms=220, fade_out_ms=50)],
	], fade_out_ms=90),

	# ---- 空间 ----
	"cast_spatial": ev(-18.0, 0.50, [
		[ly("soundkit/sfx/glassy-reverse-sweep", 0.0, end_ms=500, fade_out_ms=100),
		 ly("soundkit/sfx/teleport-shimmer", -8.0, end_ms=480, fade_out_ms=120)],
		[ly("sfx-kit/shimmers/shimmer-short-bright", -2.0, end_ms=480, fade_out_ms=110),
		 ly("soundkit/sfx/glassy-reverse-sweep", -4.0, end_ms=450, fade_out_ms=100),
		 ly("soundkit/sfx/quick-air-whoosh", -10.0, at_ms=100, end_ms=400, fade_out_ms=90)],
		[ly("plinkfx/magic/teleport-2", -2.0, end_ms=500, fade_out_ms=110),
		 ly("soundkit/sfx/glassy-reverse-sweep", -6.0, end_ms=480, fade_out_ms=100)],
	], fade_out_ms=90),

	"hit_spatial": ev(-15.0, 0.54, [
		[ly("plinkfx/world/glass-break-1", 0.0, end_ms=520, fade_out_ms=120),
		 ly("sfx-kit/impacts/impact-medium-hard", -2.0, fade_out_ms=40),
		 ly("soundkit/sfx/glass-3", -6.0, at_ms=20, end_ms=120, fade_out_ms=30)],
		[ly("lavender-cc0-sounds/75-cc0-breaking-falling-hit-sfx/bfh1_glass_breaking_03.ogg", -2.0, end_ms=530, fade_out_ms=130),
		 ly("sfx-kit/impacts/impact-medium-firm", 0.0, fade_out_ms=40),
		 ly("sfx-kit/swishes-and-zips/swish-hard", -8.0, end_ms=140, fade_out_ms=30)],
		[ly("plinkfx/world/glass-break-2", -2.0, end_ms=520, fade_out_ms=120),
		 ly("sfx-kit/impacts/impact-light-hard", -3.0, fade_out_ms=30),
		 ly("sfx-kit/booms-and-bass/boom-hit-soft", -10.0, end_ms=380, sat=1.3, fade_out_ms=110)],
	], fade_out_ms=110),

	# ---- 格挡 ----
	"guard_block": ev(-15.0, 0.38, [
		[ly("sfx-kit/impacts/impact-heavy-firm", 0.0, fade_out_ms=50),
		 ly("plinkfx/hit/block-1", -6.0, end_ms=340, fade_out_ms=90)],
		[ly("sfx-kit/impacts/impact-heavy-hard", 0.3, fade_out_ms=50),
		 ly("plinkfx/hit/block-2", -6.0, end_ms=340, fade_out_ms=90),
		 ly("soundkit/sfx/deep-bass-thump", -10.0, end_ms=340, fade_out_ms=100)],
		[ly("plinkfx/hit/block-1", 0.0, end_ms=360, fade_out_ms=100),
		 ly("sfx-kit/impacts/impact-medium-hard", -3.0, fade_out_ms=40)],
	], fade_out_ms=70),

	"guard_parry": ev(-15.0, 0.34, [
		[ly("sfx-kit/impacts/impact-light-hard", 0.0, fade_out_ms=30),
		 ly("sfx-kit/swishes-and-zips/swish-hard", -4.0, at_ms=10, end_ms=150, fade_out_ms=40),
		 ly("plinkfx/hit/block-1", -10.0, end_ms=240, fade_out_ms=70)],
		[ly("sfx-kit/impacts/impact-medium-hard", 0.0, fade_out_ms=40),
		 ly("sfx-kit/swishes-and-zips/zip-out-hard", -6.0, end_ms=190, fade_out_ms=40),
		 ly("sfx-kit/swishes-and-zips/swish-soft", -10.0, at_ms=20, end_ms=200, fade_out_ms=50)],
		[ly("sfx-kit/impacts/impact-light-firm", 0.0, fade_out_ms=30),
		 ly("plinkfx/hit/block-2", -8.0, end_ms=270, fade_out_ms=80),
		 ly("sfx-kit/swishes-and-zips/swish-hard", -6.0, at_ms=10, end_ms=160, fade_out_ms=40)],
	], fade_out_ms=60),

	"guard_break": ev(-14.5, 0.58, [
		[ly("sfx-kit/impacts/impact-heavy-hard", 0.0, fade_out_ms=50),
		 ly("plinkfx/hit/block-2", -4.0, end_ms=400, pitch=0.9, fade_out_ms=100),
		 ly("sfx-kit/booms-and-bass/boom-hit-medium", -8.0, end_ms=540, sat=1.5, fade_out_ms=150)],
		[ly("sfx-kit/impacts/impact-heavy-soft", 0.0, fade_out_ms=50),
		 ly("plinkfx/explosion/debris-1", -2.0, end_ms=540, sat=1.3, fade_out_ms=150),
		 ly("sfx-kit/impacts/impact-medium-hard", -4.0, fade_out_ms=40)],
		[ly("sfx-kit/impacts/impact-deep-hard", -3.0, end_ms=560, sat=1.4, fade_out_ms=160),
		 ly("plinkfx/hit/block-1", -6.0, end_ms=340, fade_out_ms=90),
		 ly("plinkfx/hit/kick-1", -6.0, end_ms=230, fade_out_ms=60)],
	], fade_out_ms=100),

	# ---- 蓄力：同一段 riser 切成三段，依次播放像一条连续的升调 ----
	"charge_1": ev(-20.0, 0.58, [
		[ly("sfx-kit/risers-and-fallers/riser-2s-strong", 0.0, start_ms=0, end_ms=580,
			fade_in_ms=20, fade_out_ms=70)],
	], fade_out_ms=50),

	"charge_2": ev(-18.5, 0.78, [
		[ly("sfx-kit/risers-and-fallers/riser-2s-strong", 0.0, start_ms=580, end_ms=1360,
			fade_in_ms=25, fade_out_ms=70)],
	], fade_out_ms=50),

	"charge_3": ev(-16.5, 0.60, [
		[ly("sfx-kit/risers-and-fallers/riser-2s-strong", 0.0, start_ms=1360, end_ms=1960,
			fade_in_ms=25, fade_out_ms=110)],
	], fade_out_ms=70),

	# ---- 闪避 ----
	"dodge": ev(-19.0, 0.30, [
		[ly("sfx-kit/whooshes/whoosh-fast-soft", 0.0, fade_out_ms=70),
		 ly("soundkit/sfx/quick-air-whoosh", -8.0, at_ms=20, end_ms=250, fade_out_ms=60)],
		[ly("sfx-kit/whooshes/whoosh-fast-medium", 0.2, fade_out_ms=70),
		 ly("plinkfx/world/dash-1", -8.0, end_ms=190, fade_out_ms=50)],
		[ly("plinkfx/world/swing-2", 0.0, fade_out_ms=70),
		 ly("sfx-kit/whooshes/whoosh-fast-soft", -8.0, end_ms=240, fade_out_ms=60)],
	], fade_out_ms=60),

	# ---- 领域展开 ----
	"domain_open": ev(-14.0, 1.65, [
		[ly("sfx-kit/reverse-whooshes/reverse-whoosh-medium-strong", -6.0, end_ms=840, fade_out_ms=120),
		 ly("sfx-kit/booms-and-bass/boom-hit-strong", 0.0, at_ms=340, end_ms=1500, sat=1.5, fade_out_ms=260),
		 ly("sfx-kit/shimmers/shimmer-medium-sparkle", -12.0, at_ms=380, end_ms=1500, fade_out_ms=240)],
		[ly("soundkit/sfx/big-whoosh-swipe", -2.0, start_ms=300, end_ms=900, fade_out_ms=160),
		 ly("sfx-kit/booms-and-bass/boom-hit-strong", 0.0, at_ms=480, end_ms=1400, sat=1.5, fade_out_ms=240),
		 ly("soundkit/sfx/deep-sub-drop", -6.0, at_ms=430, end_ms=1450, sat=2.0, fade_out_ms=240)],
	], fade_out_ms=200),
}


# ---------------------------------------------------------------------------
# 构建
# ---------------------------------------------------------------------------

def render_layer(spec: dict) -> tuple[np.ndarray, int]:
	key = spec["src"]
	x = decode(key).astype(np.float64)
	s0 = int(spec["start"] * SR / 1000.0)
	s1 = len(x) if spec["end"] is None else min(len(x), int(spec["end"] * SR / 1000.0))
	if s1 - s0 < int(0.02 * SR):
		raise ValueError(f"切片过短 {key} {s0}:{s1}")
	x = x[s0:s1].copy()
	pitch = float(spec.get("pitch", 1.0))
	if abs(pitch - 1.0) > 1e-3:
		new_len = max(64, int(round(len(x) / pitch)))
		x = signal.resample(x, new_len)
	x = fade(x, spec.get("fin", 2.0), spec.get("fout", 30.0))
	sat = float(spec.get("sat", 0.0))
	if sat > 0.0:
		m = float(np.max(np.abs(x))) or 1.0
		x = np.tanh(x / m * sat) / np.tanh(sat)
	# 层先按 K 加权响度归一到 LAYER_LUFS，gain 才是真正可比的 dB
	cur = loudness(x)
	x *= 10.0 ** ((LAYER_LUFS - cur + float(spec.get("gain", 0.0))) / 20.0)
	return x, int(spec["at"] * SR / 1000.0)


def render_variant(layers: list[dict], trim: float, fade_out_ms: float) -> np.ndarray:
	"""只做混音与整形，不做响度归一（响度在事件层统一对齐，见 main）。"""
	total = int(round(trim * SR))
	mix = np.zeros(total, dtype=np.float64)
	for layer in layers:
		x, at = render_layer(layer)
		if at >= total:
			continue
		n = min(len(x), total - at)
		mix[at:at + n] += x[:n]
	# 28Hz 高通去直流与次声
	sos = signal.butter(2, 28.0, btype="highpass", fs=SR, output="sos")
	mix = signal.sosfilt(sos, mix)
	mix = fade(mix, 3.0, fade_out_ms)
	return peak_normalize(mix, 0.95)


def apply_level(x: np.ndarray, gain_db: float) -> np.ndarray:
	"""施加增益并用软拐点压住峰值；增益为正时峰值会被柔和削顶而不是硬压。"""
	y = x * 10.0 ** (gain_db / 20.0)
	return soft_knee(y)


# 事件族的相对电平（命中基准 0）。
# 起手比命中轻 3 dB：空挥不该和打中一样重，这是"出手有层次"的最小前提。
GROUP_OFFSET = {
	"cast": -3.0,
	"hit": 0.0,
	"guard": -1.5,
	"guard_break": 0.5,
	"charge_1": -6.0,
	"charge_2": -4.5,
	"charge_3": -3.0,
	"dodge": -4.0,
	"domain_open": 1.0,
}
MAX_SHIFT = 5.0


def group_of(event: str) -> str:
	if event.startswith("cast_"):
		return "cast"
	if event.startswith("hit_"):
		return "hit"
	if event.startswith("guard_") and event != "guard_break":
		return "guard"
	if event.startswith("charge_"):
		return event
	return event


def align_event(raw: list[np.ndarray], desired: float) -> tuple[list[np.ndarray], list[float]]:
	"""把同一事件的所有变体对齐到 desired（按锤击窗口响度），移动量受限。

	变体之间一致比"绝对到表"重要：连招时同一招播不同变体，响度一跳就难听。
	"""
	l = [shot_loudness(r) for r in raw]
	median = float(np.median(l))
	shift = float(np.clip(desired - median, -MAX_SHIFT, MAX_SHIFT))
	out, levels = [], []
	for r in raw:
		y = apply_level(r, shift)
		for _ in range(3):
			diff = desired - shot_loudness(y)
			if abs(diff) < 0.15:
				break
			y = apply_level(y, diff * 0.7)
		out.append(y)
		levels.append(shot_loudness(y))
	return out, levels


def encode_ogg(wav: Path, ogg: Path) -> None:
	subprocess.run(["ffmpeg", "-y", "-loglevel", "error", "-i", str(wav), "-ac", "1", "-ar", str(SR),
					"-c:a", "libvorbis", "-q:a", "6", str(ogg)], check=True)


def measure_ogg(path: Path) -> tuple[float, float, float]:
	raw = subprocess.run(["ffmpeg", "-v", "error", "-i", str(path), "-f", "f32le", "-ac", "1", "-ar", str(SR), "-"],
						 capture_output=True, check=True).stdout
	x = np.frombuffer(raw, dtype=np.float32).astype(np.float64)
	peak = 20.0 * np.log10(max(float(np.max(np.abs(x))), 1e-9))
	return len(x) / SR, loudness(x), peak


def main():
	if not SRC.exists():
		raise SystemExit("build/sfx-src 不存在，先跑 tools/fetch_sfx_v2.py")
	if not shutil.which("ffmpeg"):
		raise SystemExit("找不到 ffmpeg")
	# 只清理本脚本自己的产物
	WORK.mkdir(parents=True, exist_ok=True)
	OUT.mkdir(parents=True, exist_ok=True)
	for old in OUT.glob("*.ogg"):
		old.unlink()

	sounds_json = {}
	used_sources: dict[str, list[str]] = {}
	rows = []
	raw_all: dict[str, list[np.ndarray]] = {}
	for event in EVENT_ORDER:
		spec = RECIPES[event]
		raw_all[event] = [render_variant(layers, spec["trim"], spec["fade_out_ms"])
						  for layers in spec["variants"]]

	# 命中族的中位响度作为基准，其它事件按 GROUP_OFFSET 相对它定级
	hit_medians = [float(np.median([shot_loudness(r) for r in raw_all[e]]))
				   for e in EVENT_ORDER if e.startswith("hit_")]
	base = float(np.median(hit_medians))
	print(f"命中族基准（锤击窗口）: {base:.2f} dB，范围 "
		  f"{min(hit_medians):.2f} … {max(hit_medians):.2f}")

	# 第一阶段：事件内按组内相对电平对齐（相对关系是对的，绝对值还没定）
	aligned: dict[str, tuple[list[np.ndarray], list[float], float]] = {}
	for event in EVENT_ORDER:
		desired = base + GROUP_OFFSET[group_of(event)]
		mixed, levels = align_event(raw_all[event], desired)
		aligned[event] = (mixed, levels, desired)

	# 第二阶段：整体加一个统一增益，让命中族落到绝对电平（相对关系不变）
	hit_file_lufs = [loudness(a) for e in EVENT_ORDER if e.startswith("hit_")
					 for a in aligned[e][0]]
	median_file = float(np.median(hit_file_lufs))
	global_gain = TARGET_HIT_LUFS - median_file
	global_gain = float(np.clip(global_gain, -6.0, 8.0))
	print(f"命中族整段响度中位 {median_file:.2f} LUFS → 目标 {TARGET_HIT_LUFS:.1f} LUFS，"
		  f"统一增益 {global_gain:+.2f} dB")

	for event in EVENT_ORDER:
		spec = RECIPES[event]
		mixed, levels, desired = aligned[event]
		desired_final = desired + global_gain
		entries = []
		for i, (mix, layers) in enumerate(zip(mixed, spec["variants"]), start=1):
			name = f"{event}_{i}"
			mix = apply_level(mix, global_gain)
			# 统一增益后再补一次：软拐点对不同峰值的变体压得不一样，
			# 不补回来事件内就会出现 ~1 dB 的忽大忽小
			for _ in range(2):
				diff = desired_final - shot_loudness(mix)
				if abs(diff) < 0.15:
					break
				mix = apply_level(mix, diff * 0.7)
			wav = WORK / f"{name}.wav"
			wavfile.write(wav, SR, mix.astype(np.float32))
			ogg = OUT / f"{name}.ogg"
			encode_ogg(wav, ogg)
			dur, lufs, peak = measure_ogg(ogg)
			entries.append({"name": f"dushiyineng:{name}"})
			for layer in layers:
				used_sources.setdefault(layer["src"], []).append(name)
			rows.append((name, dur, lufs, peak, ogg.stat().st_size / 1024.0,
						 shot_loudness(mix), desired_final))
		sounds_json[event] = {"category": "player", "sounds": entries}

	SOUNDS_JSON.write_text(json.dumps(sounds_json, ensure_ascii=False, indent="\t") + "\n", encoding="utf-8")
	SOURCES_JSON.write_text(json.dumps(used_sources, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
	# 生成器标记：旧的三个脚本看到它就会拒绝覆盖这套音效
	(ROOT / "tools/sfx-credits/GENERATOR").write_text(
		"这套音效由 tools/sfx_v2.py 生成。要换方案请改这个脚本，"
		"不要用 soundgen.py / soundfetch.py / realsfx.py 覆盖。\n", encoding="utf-8")

	print(f"{'name':<18} {'dur':>5} {'LUFS':>7} {'peak':>7} {'KB':>6} {'shot':>7} 偏差")
	worst = 0.0
	worst_in_event = 0.0
	for event in EVENT_ORDER:
		evl = [r[5] for r in rows if r[0].rsplit("_", 1)[0] == event]
		if len(evl) > 1:
			worst_in_event = max(worst_in_event, max(evl) - min(evl))
	for name, dur, lufs, peak, kb, shot, desired in rows:
		off = shot - desired
		worst = max(worst, abs(off))
		print(f"{name:<18} {dur:5.2f} {lufs:7.2f} {peak:7.2f} {kb:6.1f} {shot:7.2f}  ({off:+.2f})")
	print(f"事件 {len(EVENT_ORDER)} 个，变体 {len(rows)} 个")
	print(f"事件内变体极差 {worst_in_event:.2f} dB（目标 ≤1.0）；离目标电平最大偏差 {worst:.2f} dB")
	clipped = [r for r in rows if r[3] > -0.2]
	if clipped:
		print(f"WARN: {len(clipped)} 个文件解码后峰值超过 -0.2 dBFS（会削波）："
			  + ", ".join(r[0] for r in clipped))
	bad = worst_in_event > 1.0 or worst > 1.0 or bool(clipped)
	if bad:
		print("WARN: 电平仍未对齐（限幅已到上限，需要改配方而不是加增益）")
	return 1 if bad else 0


if __name__ == "__main__":
	sys.exit(main())
