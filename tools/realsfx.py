"""用 CC0 写实近战音效重新合成 27 个战斗事件。

源文件：Robj1925/free-sfx-library 里的 plinkfx（CC0 1.0）。
正式音效在 assets/dushiyineng/sounds/，事件名与 sounds.json 不变。
运行：python -I tools/realsfx.py
"""

from __future__ import annotations

import shutil
import subprocess
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
SRC = ROOT / "build/real-sfx"
OUT = ROOT / "src/main/resources/assets/dushiyineng/sounds"
TARGET_PEAK = -1.0

# (事件, [(源文件, 线性音量, 变调, 延迟ms)], 截断秒数)
RECIPES = [
	("cast_brute", [("swing-2", 1.0, 1.0, 0), ("body-fall-1", 0.30, 1.0, 0)], 0.55),
	("hit_brute", [("punch-3", 1.0, 1.0, 0), ("body-fall-1", 0.35, 1.0, 0)], 0.70),
	("cast_stone", [("rock-crumble-1", 1.0, 1.0, 0), ("swing-1", 0.25, 1.0, 0)], 0.65),
	("hit_stone", [("rock-crumble-2", 1.0, 1.0, 0), ("punch-2", 0.35, 1.0, 0)], 0.75),
	("cast_electric", [("zap-1", 1.0, 1.0, 0), ("whoosh-1", 0.30, 1.0, 0)], 0.45),
	("hit_electric", [("zap-2", 1.0, 1.0, 0), ("punch-1", 0.35, 1.0, 0)], 0.50),
	("cast_gale", [("whoosh-1", 1.0, 1.0, 0), ("swing-1", 0.30, 1.0, 0)], 0.50),
	("hit_gale", [("punch-2", 1.0, 1.0, 0), ("whoosh-1", 0.25, 1.0, 0)], 0.50),
	("cast_speed", [("swing-1", 1.0, 1.0, 0), ("whoosh-1", 0.25, 1.0, 0)], 0.40),
	("hit_speed", [("punch-1", 1.0, 1.0, 0), ("whoosh-1", 0.15, 1.0, 0)], 0.40),
	("cast_gravity", [("curse-1", 1.0, 0.85, 0), ("rock-crumble-1", 0.30, 1.0, 0)], 0.85),
	("hit_gravity", [("body-fall-1", 1.0, 1.0, 0), ("curse-1", 0.25, 0.90, 0)], 0.75),
	("cast_sonic", [("whoosh-1", 1.0, 1.25, 0), ("zap-1", 0.20, 1.0, 0)], 0.40),
	("hit_sonic", [("whoosh-1", 1.0, 1.35, 0), ("zap-1", 0.25, 1.0, 0)], 0.45),
	("cast_shadow", [("curse-1", 1.0, 0.95, 0), ("whoosh-2", 0.30, 1.0, 0)], 0.75),
	("hit_shadow", [("punch-2", 1.0, 1.0, 0), ("curse-2", 0.25, 0.90, 0)], 0.60),
	("cast_spatial", [("curse-1", 1.0, 1.10, 0), ("whoosh-1", 0.30, 1.0, 0)], 0.65),
	("hit_spatial", [("whoosh-2", 1.0, 1.25, 0), ("curse-2", 0.30, 1.0, 0)], 0.55),
	("guard_block", [("body-fall-2", 1.0, 1.0, 0), ("punch-1", 0.35, 1.0, 0)], 0.45),
	("guard_parry", [("punch-1", 1.0, 1.0, 0), ("whoosh-1", 0.25, 1.0, 0)], 0.45),
	("guard_break", [("body-fall-2", 1.0, 1.0, 0), ("punch-2", 0.35, 1.0, 0)], 0.65),
	("charge_1", [("curse-1", 1.0, 0.85, 0)], 0.70),
	("charge_2", [("curse-1", 1.0, 0.95, 0)], 0.80),
	("charge_3", [("curse-1", 1.0, 1.05, 0)], 0.90),
	("dodge", [("whoosh-2", 1.0, 1.0, 0), ("swing-1", 0.20, 1.0, 0)], 0.40),
	("domain_open", [("curse-1", 1.0, 0.80, 0), ("body-fall-1", 0.25, 1.0, 0),
					 ("whoosh-2", 0.30, 1.0, 0)], 1.20),
]


def peak(path: Path) -> float | None:
	r = subprocess.run(["ffmpeg", "-hide_banner", "-i", str(path), "-af", "volumedetect",
						"-f", "null", "NUL"], capture_output=True, text=True)
	for line in r.stderr.splitlines():
		if "max_volume:" in line:
			return float(line.split("max_volume:")[1].split("dB")[0].strip())
	return None


def normalize(path: Path):
	m = peak(path)
	if m is None or abs(TARGET_PEAK - m) < 0.1:
		return
	gain = TARGET_PEAK - m
	tmp = path.with_suffix(".norm.ogg")
	subprocess.run(["ffmpeg", "-y", "-loglevel", "error", "-i", str(path),
					"-af", f"volume={gain:.2f}dB,alimiter=limit=0.95:level=false",
					"-c:a", "libvorbis", "-q:a", "5", str(tmp)], check=True)
	tmp.replace(path)


def build(event: str, layers, trim: float):
	args = ["ffmpeg", "-y", "-loglevel", "error"]
	for name, _, _, _ in layers:
		args += ["-i", str(SRC / f"{name}.ogg")]
	filters = []
	for i, (name, gain, pitch, delay) in enumerate(layers):
		chain = []
		if abs(pitch - 1.0) > 0.001:
			chain.append(f"asetrate={int(44100 * pitch)}")
			chain.append("aresample=44100")
		chain.append(f"volume={gain}")
		if delay:
			chain.append(f"adelay={delay}|{delay}")
		filters.append(f"[{i}:a]{','.join(chain)}[a{i}]")
	inputs = "".join(f"[a{i}]" for i in range(len(layers)))
	filters.append(
		f"{inputs}amix=inputs={len(layers)}:duration=longest:normalize=0,"
		f"atrim=0:{trim},afade=t=in:st=0:d=0.004,"
		f"afade=t=out:st={max(0.0, trim - 0.12):.3f}:d=0.12,"
		f"alimiter=limit=0.95:level=false[a]")
	out = OUT / f"{event}.ogg"
	args += ["-filter_complex", ";".join(filters), "-map", "[a]",
			 "-c:a", "libvorbis", "-q:a", "5", str(out)]
	subprocess.run(args, check=True)
	normalize(out)
	print(f"{event:14s} {trim:.2f}s {out.stat().st_size / 1024:.1f} KB")


def main():
	if (ROOT / "tools/sfx-credits/GENERATOR").exists():
		raise SystemExit("现有音效由 tools/sfx_v2.py 生成，本脚本（单层写实方案）已弃用，拒绝覆盖。")
	if not SRC.exists():
		raise SystemExit("build/real-sfx 不存在，先下载 plinkfx 素材")
	if not shutil.which("ffmpeg"):
		raise SystemExit("找不到 ffmpeg")
	for event, layers, trim in RECIPES:
		build(event, layers, trim)
	print(f"完成 {len(RECIPES)} 个事件")


if __name__ == "__main__":
	main()
