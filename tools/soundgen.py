"""生成 P0 战斗音效的**后备方案**（程序合成）。

注意：正式资源已换成 Kenney CC0 音效（见 tools/soundfetch.py）。
如果 sounds/ 下存在 LICENSE-kenney.txt，这个脚本会拒绝运行，避免用合成音覆盖。
运行：python -I tools/soundgen.py（仅在无网络、需要临时占位时）
"""

from __future__ import annotations

import json
import math
import shutil
import subprocess
import wave
from pathlib import Path

import numpy as np

ROOT = Path(__file__).resolve().parents[1]
OUT = ROOT / "src/main/resources/assets/dushiyineng/sounds"
WORK = ROOT / "build/sound-work"
SR = 44100
RNG = np.random.default_rng(20261214)


def t(dur):
	return np.arange(int(SR * dur)) / SR


def fade(x, a=0.004, r=0.03):
	n = len(x)
	na, nr = max(1, int(SR * a)), max(1, int(SR * r))
	na, nr = min(na, n), min(nr, n)
	x[:na] *= np.linspace(0.0, 1.0, na)
	x[-nr:] *= np.linspace(1.0, 0.0, nr)
	return x


def norm(x, peak=0.85):
	m = float(np.max(np.abs(x))) or 1.0
	return x / m * peak


def noise(dur, seed=0):
	return np.random.default_rng(seed).normal(0.0, 1.0, int(SR * dur))


def lowpass(x, cutoff):
	alpha = 1.0 - math.exp(-2.0 * math.pi * cutoff / SR)
	y = np.empty_like(x)
	acc = 0.0
	for i, v in enumerate(x):
		acc += alpha * (v - acc)
		y[i] = acc
	return y


def highpass(x, cutoff):
	return x - lowpass(x, cutoff)


def sine(freq, dur, phase=0.0):
	return np.sin(2.0 * math.pi * freq * t(dur) + phase)


def sweep(f0, f1, dur, decay=0.0):
	tt = t(dur)
	f = f0 * (f1 / f0) ** (tt / dur)
	phase = np.cumsum(2.0 * math.pi * f / SR)
	out = np.sin(phase)
	if decay > 0:
		out *= np.exp(-tt * decay)
	return out


def add_at(dst, src, offset=0.0):
	i = int(SR * offset)
	n = min(len(dst) - i, len(src))
	if n > 0:
		dst[i:i + n] += src[:n]


def boom(dur=0.5, f0=70.0, f1=34.0, noise_amt=0.45):
	tt = t(dur)
	body = np.sin(2.0 * math.pi * (f0 * (f1 / f0) ** (tt / dur)) * tt)
	body *= np.exp(-tt * 7.0)
	crack = lowpass(noise(dur, 11), 900.0) * np.exp(-tt * 26.0) * noise_amt
	return body + crack


def clank(dur=0.35, freqs=(320.0, 487.0, 811.0), decay=14.0, noise_amt=0.35):
	tt = t(dur)
	out = np.zeros_like(tt)
	for i, f in enumerate(freqs):
		out += np.sin(2.0 * math.pi * f * tt + i) * np.exp(-tt * decay * (1.0 + i * 0.35)) / (i + 1.0)
	out += lowpass(noise(dur, 21), 2600.0) * np.exp(-tt * 30.0) * noise_amt
	return out


def whoosh(dur=0.35, f0=700.0, f1=2200.0, peak=0.5):
	tt = t(dur)
	body = highpass(noise(dur, 31), 380.0) * peak
	amp = np.sin(math.pi * np.clip(tt / dur, 0.0, 1.0)) ** 1.6
	tone = sweep(f0, f1, dur) * 0.16
	return body * amp + tone * amp


def crackle(dur=0.35, density=90.0):
	tt = t(dur)
	n = noise(dur, 41)
	gate = (np.random.default_rng(42).random(len(tt)) < density / SR).astype(float)
	gate = np.convolve(gate, np.ones(12) / 12, mode="same")
	return highpass(n * gate, 1200.0) * np.exp(-tt * 3.0)


def glass(dur=0.55):
	out = lowpass(noise(dur, 51), 5200.0) * 0.6
	tt = t(dur)
	for i in range(7):
		f = 1400.0 + RNG.random() * 2600.0
		off = RNG.random() * 0.10
		seg = np.sin(2.0 * math.pi * f * tt) * np.exp(-np.maximum(0.0, tt - off) * 26.0)
		seg[: int(SR * off)] = 0.0
		out += seg * 0.16
	return out * np.exp(-tt * 2.2)


def hum(dur=0.6, f=120.0, rise=1.6):
	tt = t(dur)
	base = np.sin(2.0 * math.pi * f * tt) * 0.5
	base += np.sin(2.0 * math.pi * f * 2.01 * tt) * 0.2
	base += lowpass(noise(dur, 61), 400.0) * 0.10
	env = np.clip(tt / 0.08, 0.0, 1.0) * np.clip((dur - tt) / 0.12, 0.0, 1.0)
	return base * env * (1.0 + rise * tt / dur)


def mix(*parts):
	n = max(len(p) for p in parts)
	out = np.zeros(n)
	for p in parts:
		out[: len(p)] += p
	return out


def build():
	made = {}

	made["cast_brute"] = mix(whoosh(0.30, 320.0, 780.0, 0.55), boom(0.28, 120.0, 70.0, 0.10) * 0.5)
	made["hit_brute"] = mix(boom(0.45, 78.0, 40.0, 0.55),
							lowpass(noise(0.45, 71), 1400.0) * np.exp(-t(0.45) * 24.0) * 0.5)
	made["cast_stone"] = mix(lowpass(noise(0.38, 81), 900.0) * np.exp(-t(0.38) * 3.0),
							 clank(0.25, (180, 260), 24, 0.2) * 0.3)
	made["hit_stone"] = mix(boom(0.55, 62.0, 36.0, 0.55),
							lowpass(noise(0.55, 91), 1600.0) * np.exp(-t(0.55) * 12.0) * 0.55)
	made["cast_electric"] = mix(sweep(320.0, 2100.0, 0.30, 2.0) * 0.5, crackle(0.30) * 0.4)
	made["hit_electric"] = mix(crackle(0.35, 140) * 0.7, sweep(1500.0, 300.0, 0.30, 6.0) * 0.3,
							   boom(0.35, 90, 40, 0.35) * 0.5)
	made["cast_gale"] = whoosh(0.38, 500.0, 2600.0, 0.7)
	made["hit_gale"] = mix(whoosh(0.32, 900.0, 320.0, 0.65), boom(0.30, 110, 60, 0.25) * 0.6)
	made["cast_speed"] = whoosh(0.22, 1400.0, 3800.0, 0.6)
	made["hit_speed"] = mix(clank(0.18, (900, 1500), 40, 0.55), whoosh(0.18, 2400, 600, 0.4) * 0.6)
	made["cast_gravity"] = mix(hum(0.62, 55.0, 1.2) * 0.7, sweep(40.0, 90.0, 0.62, 0.4) * 0.25)
	made["hit_gravity"] = mix(boom(0.65, 48.0, 26.0, 0.6),
							  lowpass(noise(0.65, 101), 700.0) * np.exp(-t(0.65) * 8.0) * 0.35)
	made["cast_sonic"] = mix(sweep(700.0, 2600.0, 0.32, 1.0) * 0.55, hum(0.32, 1200.0, 0.4) * 0.15)
	made["hit_sonic"] = mix(clank(0.28, (1800, 2600), 30, 0.5), crackle(0.22, 60) * 0.25)
	made["cast_shadow"] = mix(lowpass(noise(0.45, 111), 500.0) * np.exp(-t(0.45) * 2.0) * 0.8,
							  sweep(90.0, 40.0, 0.45, 1.0) * 0.25)
	made["hit_shadow"] = mix(lowpass(noise(0.30, 121), 800.0) * np.exp(-t(0.30) * 18.0) * 0.7,
							 boom(0.30, 80, 45, 0.2) * 0.4)
	made["cast_spatial"] = mix(glass(0.42) * 0.55, sweep(400.0, 1800.0, 0.42, 1.2) * 0.25)
	made["hit_spatial"] = mix(glass(0.55), boom(0.45, 70, 38, 0.25) * 0.5)
	made["guard_block"] = clank(0.30, (300, 460, 690), 16, 0.35)
	made["guard_parry"] = mix(clank(0.38, (780, 1170, 1690), 9, 0.3),
							  sweep(900.0, 2400.0, 0.22, 2.0) * 0.25)
	made["guard_break"] = mix(boom(0.50, 90, 40, 0.5), clank(0.33, (600, 900), 16, 0.5))
	made["charge_1"] = hum(0.45, 120.0, 0.7) * 0.55
	made["charge_2"] = hum(0.55, 160.0, 1.0) * 0.65
	made["charge_3"] = hum(0.70, 220.0, 1.4) * 0.75
	made["crit"] = mix(clank(0.32, (1400, 2100), 18, 0.5), boom(0.32, 100, 50, 0.35) * 0.6)
	made["dodge"] = whoosh(0.24, 2000.0, 400.0, 0.55)
	made["domain_open"] = mix(hum(1.20, 55.0, 0.8) * 0.6, sweep(220.0, 880.0, 1.20, 0.5) * 0.25,
							  clank(0.9, (520, 780), 3.0, 0.2) * 0.35)

	out = {}
	for name, x in made.items():
		x = norm(np.nan_to_num(x), 0.82)
		x = fade(x)
		out[name] = x
	return out


def write_wav(path, x):
	pcm = np.clip(x, -1.0, 1.0)
	pcm = (pcm * 32767.0).astype("<i2")
	with wave.open(str(path), "wb") as w:
		w.setnchannels(1)
		w.setsampwidth(2)
		w.setframerate(SR)
		w.writeframes(pcm.tobytes())


def main():
	if (ROOT / "tools/sfx-credits/GENERATOR").exists():
		raise SystemExit("现有音效由 tools/sfx_v2.py 生成，程序合成方案已弃用，拒绝覆盖。")
	if (ROOT / "tools/sfx-credits/LICENSE-plinkfx.txt").exists():
		raise SystemExit("已使用 plinkfx 写实音效，拒绝用合成音覆盖。")
	if (ROOT / "tools/kenney-sounds/LICENSE-kenney.txt").exists():
		raise SystemExit("已使用 Kenney CC0 音效，拒绝用合成音覆盖。要回退请先删除 tools/kenney-sounds/LICENSE-kenney.txt。")
	ffmpeg = shutil.which("ffmpeg")
	if not ffmpeg:
		raise SystemExit("找不到 ffmpeg，先把它放进 PATH")
	OUT.mkdir(parents=True, exist_ok=True)
	WORK.mkdir(parents=True, exist_ok=True)
	sounds = build()
	for name, x in sounds.items():
		wav = WORK / f"{name}.wav"
		ogg = OUT / f"{name}.ogg"
		write_wav(wav, x)
		subprocess.run([ffmpeg, "-y", "-loglevel", "error", "-i", str(wav),
						"-c:a", "libvorbis", "-q:a", "5", str(ogg)], check=True)
		print(f"{name}: {len(x) / SR:.2f}s  {ogg.stat().st_size / 1024:.1f} KB")

	events = {
		name: {"category": "player", "sounds": [{"name": f"dushiyineng:{name}"}]}
		for name in sounds
	}
	(OUT.parent / "sounds.json").write_text(
		json.dumps(events, ensure_ascii=False, indent="\t") + "\n", encoding="utf-8")
	print(f"共 {len(sounds)} 个音效，sounds.json 已写入")


if __name__ == "__main__":
	main()
