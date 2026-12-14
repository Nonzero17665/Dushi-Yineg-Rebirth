"""候选音效特征分析（只读 build/sfx-src，不写模组资源）。

运行：python -I tools/sfx_analyze.py [关键字...]
输出：时长 / 峰值 / RMS / 起音时间 / 频谱重心 / 低中高频占比 / 半衰时间。
"""

from __future__ import annotations

import subprocess
import sys
from pathlib import Path

import numpy as np

ROOT = Path(__file__).resolve().parents[1]
SRC = ROOT / "build/sfx-src"
SR = 48000


def decode(path: Path) -> np.ndarray:
	raw = subprocess.run(
		["ffmpeg", "-v", "error", "-i", str(path), "-f", "f32le", "-ac", "1", "-ar", str(SR), "-"],
		capture_output=True, check=True).stdout
	return np.frombuffer(raw, dtype=np.float32).copy()


def db(v: float) -> float:
	return 20.0 * np.log10(max(v, 1e-9))


def analyze(path: Path) -> dict:
	x = decode(path)
	n = len(x)
	if n == 0:
		return {"dur": 0.0}
	peak = float(np.max(np.abs(x)))
	rms = float(np.sqrt(np.mean(x * x)))
	# 包络 5ms 平滑
	k = max(1, int(0.005 * SR))
	env = np.convolve(np.abs(x), np.ones(k) / k, mode="same")
	ipk = int(np.argmax(env))
	epk = max(float(env[ipk]), 1e-9)
	attack = ipk / SR
	# 起音 10% -> 90%
	above10 = np.argmax(env >= 0.1 * epk)
	above90 = np.argmax(env >= 0.9 * epk)
	rise = (above90 - above10) / SR
	# 峰值后衰减到 10% 的时间
	after = np.where(env[ipk:] <= 0.1 * epk)[0]
	fall = float(after[0] / SR) if len(after) else (n - ipk) / SR
	# 频谱（整段）
	spec = np.abs(np.fft.rfft(x * np.hanning(n)))
	freqs = np.fft.rfftfreq(n, 1.0 / SR)
	p = spec ** 2
	tot = max(float(np.sum(p)), 1e-12)
	cent = float(np.sum(spec * freqs) / max(float(np.sum(spec)), 1e-12))
	low = float(np.sum(p[freqs < 200]) / tot)
	mid = float(np.sum(p[(freqs >= 200) & (freqs < 2000)]) / tot)
	high = float(np.sum(p[freqs >= 2000]) / tot)
	return {
		"dur": n / SR, "peak": db(peak), "rms": db(rms), "crest": db(peak / max(rms, 1e-9)),
		"attack_ms": attack * 1000, "rise_ms": rise * 1000, "peak_at_ms": ipk / SR * 1000,
		"fall_ms": fall * 1000, "cent": cent, "low": low, "mid": mid, "high": high,
	}


def main():
	keys = [k.lower() for k in sys.argv[1:]]
	files = sorted(SRC.glob("*"))
	if keys:
		files = [f for f in files if any(k in f.name.lower() for k in keys)]
	print(f"{'file':<62} {'dur':>5} {'peak':>6} {'rms':>6} {'crst':>5} {'rise':>6} {'pk@':>6} {'fall':>6} {'cent':>6} {'lo':>4} {'mid':>4} {'hi':>4}")
	for f in files:
		try:
			a = analyze(f)
		except Exception as e:  # noqa: BLE001
			print(f"{f.name:<62} ERR {e}")
			continue
		name = f.name if len(f.name) <= 62 else f.name[:59] + "..."
		print(f"{name:<62} {a['dur']:5.2f} {a['peak']:6.1f} {a['rms']:6.1f} {a['crest']:5.1f} "
			  f"{a['rise_ms']:6.0f} {a['peak_at_ms']:6.0f} {a['fall_ms']:6.0f} {a['cent']:6.0f} "
			  f"{a['low']*100:4.0f} {a['mid']*100:4.0f} {a['high']*100:4.0f}")


if __name__ == "__main__":
	main()
