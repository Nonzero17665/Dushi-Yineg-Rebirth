"""用 Kenney CC0 音效替换 tools/soundgen.py 的合成音。

来源仓库（CC0 1.0，Kenney / www.kenney.nl）：
  https://github.com/receptron/mulmocast-media/tree/main/soundeffects/kenney
  - impact-sounds（撞击/脚步）
  - rpg-audio（布料/刀剑/皮革）
  - digital-audio（phaser/zap/powerUp）
  - interface-sounds（玻璃/UI）

只下载 27 个事件需要的文件，按现有 sounds.json 的事件名落盘；
不改 Java、不改 sounds.json。下载后会在 sounds/ 里留下 LICENSE-kenney.txt 和 SOURCES.md。
运行：python -I tools/soundfetch.py
"""

from __future__ import annotations

import base64
import json
import shutil
import subprocess
import time
import urllib.error
import urllib.request
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
OUT = ROOT / "src/main/resources/assets/dushiyineng/sounds"
CREDITS = ROOT / "tools/kenney-sounds"
API = "https://api.github.com/repos/receptron/mulmocast-media/contents/soundeffects/kenney"

# 事件名 -> (Kenney 子包, 文件名)
MAP = {
	"cast_brute": ("rpg-audio", "knifeSlice2.ogg"),
	"hit_brute": ("impact-sounds", "impactPunch_heavy_002.ogg"),
	"cast_stone": ("impact-sounds", "impactMining_000.ogg"),
	"hit_stone": ("impact-sounds", "impactMining_003.ogg"),
	"cast_electric": ("digital-audio", "phaserUp4.ogg"),
	"hit_electric": ("digital-audio", "zap1.ogg"),
	"cast_gale": ("rpg-audio", "cloth3.ogg"),
	"hit_gale": ("impact-sounds", "impactSoft_medium_002.ogg"),
	"cast_speed": ("rpg-audio", "knifeSlice.ogg"),
	"hit_speed": ("impact-sounds", "impactGeneric_light_002.ogg"),
	"cast_gravity": ("digital-audio", "phaserDown1.ogg"),
	"hit_gravity": ("impact-sounds", "impactSoft_heavy_000.ogg"),
	"cast_sonic": ("digital-audio", "phaserUp6.ogg"),
	"hit_sonic": ("impact-sounds", "impactBell_heavy_001.ogg"),
	"cast_shadow": ("digital-audio", "phaserDown2.ogg"),
	"hit_shadow": ("impact-sounds", "impactSoft_medium_000.ogg"),
	"cast_spatial": ("interface-sounds", "glass_003.ogg"),
	"hit_spatial": ("impact-sounds", "impactGlass_heavy_002.ogg"),
	"guard_block": ("impact-sounds", "impactMetal_medium_001.ogg"),
	"guard_parry": ("impact-sounds", "impactMetal_light_001.ogg"),
	"guard_break": ("impact-sounds", "impactPlate_heavy_000.ogg"),
	"charge_1": ("digital-audio", "powerUp1.ogg"),
	"charge_2": ("digital-audio", "powerUp2.ogg"),
	"charge_3": ("digital-audio", "powerUp3.ogg"),
	"crit": ("impact-sounds", "impactPunch_heavy_004.ogg"),
	"dodge": ("rpg-audio", "cloth2.ogg"),
	"domain_open": ("digital-audio", "phaserUp7.ogg"),
}

# 有些包的原音尾巴太长（钟声/电击/采矿），战斗中会盖住下一拍。
# 只对这些事件做截断 + 尾部淡出，不改变音色。
TRIM = {
	"hit_sonic": 0.55,
	"hit_stone": 0.60,
	"cast_stone": 0.55,
	"charge_1": 0.80,
	"charge_3": 0.85,
}

TARGET_PEAK_DB = -1.0


def get(url):
	req = urllib.request.Request(url, headers={
		"User-Agent": "dushiyineng-soundfetch",
		"Accept": "application/vnd.github+json",
	})
	with urllib.request.urlopen(req, timeout=60) as r:
		return r.read()


def fetch_file(pack, name):
	url = f"{API}/{pack}/{name}"
	meta = json.loads(get(url))
	content = meta.get("content")
	if not content:
		raise RuntimeError(f"GitHub 没有返回内容: {name}")
	raw = base64.b64decode(content)
	if not raw.startswith(b"OggS"):
		raise RuntimeError(f"不是 OGG: {name}")
	return raw


def normalize(path, ffmpeg):
	"""把峰值拉到 -1 dB。Kenney 各文件响度差异很大，不统一会出现"有的没声、有的炸耳"。"""
	r = subprocess.run([ffmpeg, "-hide_banner", "-i", str(path), "-af", "volumedetect",
						"-f", "null", "NUL"], capture_output=True, text=True)
	m = None
	for line in r.stderr.splitlines():
		if "max_volume:" in line:
			m = float(line.split("max_volume:")[1].split("dB")[0].strip())
	if m is None:
		return
	gain = TARGET_PEAK_DB - m
	if abs(gain) < 0.1:
		return
	tmp = path.with_suffix(".norm.ogg")
	subprocess.run([ffmpeg, "-y", "-loglevel", "error", "-i", str(path),
					"-af", f"volume={gain:.2f}dB,alimiter=limit=0.95:level=false",
					"-c:a", "libvorbis", "-q:a", "5", str(tmp)], check=True)
	tmp.replace(path)


def main():
	if (ROOT / "tools/sfx-credits/GENERATOR").exists():
		raise SystemExit("现有音效由 tools/sfx_v2.py 生成，Kenney 方案已弃用，拒绝覆盖。")
	if (ROOT / "tools/sfx-credits/LICENSE-plinkfx.txt").exists():
		raise SystemExit("已使用 plinkfx 写实音效，拒绝用 Kenney 音效覆盖。")
	OUT.mkdir(parents=True, exist_ok=True)
	for event, (pack, name) in MAP.items():
		try:
			raw = fetch_file(pack, name)
		except urllib.error.HTTPError as e:
			raise SystemExit(f"{event}: HTTP {e.code}（可能是 API 限流，稍后重跑）")
		out = OUT / f"{event}.ogg"
		out.write_bytes(raw)
		trim = TRIM.get(event)
		ffmpeg = shutil.which("ffmpeg")
		if trim and ffmpeg:
			tmp = OUT / f"{event}.trim.ogg"
			subprocess.run([ffmpeg, "-y", "-loglevel", "error", "-i", str(out),
							"-t", str(trim), "-af", f"afade=t=out:st={max(0.0, trim - 0.12)}:d=0.12",
							"-c:a", "libvorbis", "-q:a", "5", str(tmp)], check=True)
			tmp.replace(out)
		if ffmpeg:
			normalize(out, ffmpeg)
		print(f"{event:14s} <- kenney/{pack}/{name}  {out.stat().st_size / 1024:.1f} KB")
		time.sleep(0.15)

	# 许可与来源：CC0 不要求署名，但把来源留在仓库里，避免以后不知道音效从哪来
	license_text = base64.b64decode(
		json.loads(get(f"{API}/impact-sounds/License.txt"))["content"]).decode("utf-8", "ignore")
	CREDITS.mkdir(parents=True, exist_ok=True)
	(CREDITS / "LICENSE-kenney.txt").write_text(license_text, encoding="utf-8")
	(CREDITS / "SOURCES.md").write_text(
		"# 音效来源\n\n"
		"全部音效来自 Kenney（www.kenney.nl）的 CC0 1.0 公共领域音效包：\n\n"
		"- Impact Sounds\n- RPG Audio\n- Digital Audio\n- Interface Sounds\n\n"
		"GitHub 镜像：https://github.com/receptron/mulmocast-media/tree/main/soundeffects/kenney\n\n"
		"许可：CC0 1.0，可商用、可修改、无需署名。本目录下的 OGG 仅按事件名重命名，"
		"并对少数过长尾音做了截断/淡出。\n", encoding="utf-8")
	print("许可与来源已写入 LICENSE-kenney.txt / SOURCES.md")


if __name__ == "__main__":
	main()
