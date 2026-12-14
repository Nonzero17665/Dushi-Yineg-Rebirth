"""下载第二版战斗音效的候选素材（全部 CC0）。

来源：Robj1925/free-sfx-library（聚合了 sfx-kit / soundkit / plinkfx /
lavender-cc0-sounds 等 CC0 素材），通过 jsDelivr 镜像拉取，不需要 GitHub API。
素材只落在 build/sfx-src/（构建缓存），不进入模组 jar。

运行：python -I tools/fetch_sfx_v2.py
"""

from __future__ import annotations

import sys
import time
import urllib.error
import urllib.parse
import urllib.request
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
OUT = ROOT / "build/sfx-src"
MIRRORS = [
	"https://gcore.jsdelivr.net/gh/Robj1925/free-sfx-library@main/",
	"https://testingcf.jsdelivr.net/gh/Robj1925/free-sfx-library@main/",
]

# 仓库内相对路径
FILES = [
	# --- soundkit/sfx（Soundza，CC0；专业设计的视频/游戏音效） ---
	"sounds/soundkit/sfx/air-whoosh.wav",
	"sounds/soundkit/sfx/quick-air-whoosh.wav",
	"sounds/soundkit/sfx/compressed-air-whoosh.wav",
	"sounds/soundkit/sfx/fast-cloth-whoosh.wav",
	"sounds/soundkit/sfx/fast-cloth-swish.wav",
	"sounds/soundkit/sfx/punch-swish.wav",
	"sounds/soundkit/sfx/deep-bass-thump.wav",
	"sounds/soundkit/sfx/deep-sub-drop.wav",
	"sounds/soundkit/sfx/digital-zap.wav",
	"sounds/soundkit/sfx/glassy-reverse-sweep.wav",
	"sounds/soundkit/sfx/glassy-shimmer.wav",
	"sounds/soundkit/sfx/teleport-shimmer.wav",
	"sounds/soundkit/sfx/magic-shimmer-burst.wav",
	"sounds/soundkit/sfx/crystalline-shimmer-sting.wav",
	"sounds/soundkit/sfx/fast-ascend-riser.wav",
	"sounds/soundkit/sfx/explosive-impact-whoosh.wav",
	"sounds/soundkit/sfx/big-whoosh-swipe.wav",
	"sounds/soundkit/sfx/space-swoosh.wav",
	"sounds/soundkit/sfx/reverse-whoosh.wav",
	"sounds/soundkit/sfx/white-noise-sweep.wav",
	"sounds/soundkit/sfx/power-down-sweep.wav",
	"sounds/soundkit/sfx/muffled-sub-drop.wav",
	"sounds/soundkit/sfx/distant-bass-boom.wav",
	"sounds/soundkit/sfx/cinematic-braam.wav",
	"sounds/soundkit/sfx/glass-3.wav",
	"sounds/soundkit/sfx/whoosh-for-whip-zoom.wav",
	"sounds/soundkit/sfx/super-slow-whoosh.wav",
	"sounds/soundkit/sfx/sliding-trailer-whoosh.wav",
	# --- sfx-kit（Wyzowl，CC0；whoosh/impact/riser/boom 系列，同一套母带风格） ---
	"sounds/sfx-kit/whooshes/whoosh-fast-hard.wav",
	"sounds/sfx-kit/whooshes/whoosh-fast-medium.wav",
	"sounds/sfx-kit/whooshes/whoosh-fast-soft.wav",
	"sounds/sfx-kit/whooshes/whoosh-medium-hard.wav",
	"sounds/sfx-kit/whooshes/whoosh-medium-medium.wav",
	"sounds/sfx-kit/whooshes/whoosh-medium-soft.wav",
	"sounds/sfx-kit/whooshes/whoosh-slow-hard.wav",
	"sounds/sfx-kit/whooshes/whoosh-slow-medium.wav",
	"sounds/sfx-kit/impacts/impact-deep-hard.wav",
	"sounds/sfx-kit/impacts/impact-deep-firm.wav",
	"sounds/sfx-kit/impacts/impact-deep-soft.wav",
	"sounds/sfx-kit/impacts/impact-heavy-hard.wav",
	"sounds/sfx-kit/impacts/impact-heavy-firm.wav",
	"sounds/sfx-kit/impacts/impact-heavy-soft.wav",
	"sounds/sfx-kit/impacts/impact-medium-hard.wav",
	"sounds/sfx-kit/impacts/impact-medium-firm.wav",
	"sounds/sfx-kit/impacts/impact-medium-soft.wav",
	"sounds/sfx-kit/impacts/impact-light-hard.wav",
	"sounds/sfx-kit/impacts/impact-light-firm.wav",
	"sounds/sfx-kit/impacts/impact-light-soft.wav",
	"sounds/sfx-kit/booms-and-bass/bass-808-short.wav",
	"sounds/sfx-kit/booms-and-bass/bass-rumble-short.wav",
	"sounds/sfx-kit/booms-and-bass/bass-sub-drop-short.wav",
	"sounds/sfx-kit/booms-and-bass/boom-hit-strong.wav",
	"sounds/sfx-kit/booms-and-bass/boom-hit-medium.wav",
	"sounds/sfx-kit/booms-and-bass/boom-hit-soft.wav",
	"sounds/sfx-kit/booms-and-bass/boom-drop-soft.wav",
	"sounds/sfx-kit/cinematic-hits/cinematic-slam-big.wav",
	"sounds/sfx-kit/cinematic-hits/cinematic-drum-big.wav",
	"sounds/sfx-kit/cinematic-hits/cinematic-thunder-big.wav",
	"sounds/sfx-kit/reverse-whooshes/reverse-whoosh-short-strong.wav",
	"sounds/sfx-kit/reverse-whooshes/reverse-whoosh-short-soft.wav",
	"sounds/sfx-kit/reverse-whooshes/reverse-whoosh-medium-strong.wav",
	"sounds/sfx-kit/reverse-whooshes/reverse-whoosh-medium-soft.wav",
	"sounds/sfx-kit/risers-and-fallers/riser-1s-soft.wav",
	"sounds/sfx-kit/risers-and-fallers/riser-1s-strong.wav",
	"sounds/sfx-kit/risers-and-fallers/riser-2s-soft.wav",
	"sounds/sfx-kit/risers-and-fallers/riser-2s-strong.wav",
	"sounds/sfx-kit/risers-and-fallers/faller-1s-soft.wav",
	"sounds/sfx-kit/risers-and-fallers/faller-1s-strong.wav",
	"sounds/sfx-kit/risers-and-fallers/faller-2s-strong.wav",
	"sounds/sfx-kit/swishes-and-zips/swish-hard.wav",
	"sounds/sfx-kit/swishes-and-zips/swish-medium.wav",
	"sounds/sfx-kit/swishes-and-zips/swish-soft.wav",
	"sounds/sfx-kit/swishes-and-zips/zip-in-hard.wav",
	"sounds/sfx-kit/swishes-and-zips/zip-in-medium.wav",
	"sounds/sfx-kit/swishes-and-zips/zip-out-hard.wav",
	"sounds/sfx-kit/swishes-and-zips/zip-out-soft.wav",
	"sounds/sfx-kit/shimmers/shimmer-short-sparkle.wav",
	"sounds/sfx-kit/shimmers/shimmer-medium-sparkle.wav",
	"sounds/sfx-kit/shimmers/shimmer-short-bright.wav",
	"sounds/sfx-kit/shimmers/shimmer-medium-bright.wav",
	"sounds/sfx-kit/shimmers/shimmer-short-soft.wav",
	# --- plinkfx（游戏向素材，每种 4 个 take） ---
	"sounds/plinkfx/magic/fireball-1.wav",
	"sounds/plinkfx/magic/fireball-2.wav",
	"sounds/plinkfx/magic/lightning-1.wav",
	"sounds/plinkfx/magic/lightning-2.wav",
	"sounds/plinkfx/magic/ice-1.wav",
	"sounds/plinkfx/magic/ice-2.wav",
	"sounds/plinkfx/magic/magic-missile-1.wav",
	"sounds/plinkfx/magic/spell-cast-1.wav",
	"sounds/plinkfx/magic/spell-cast-2.wav",
	"sounds/plinkfx/magic/teleport-1.wav",
	"sounds/plinkfx/magic/teleport-2.wav",
	"sounds/plinkfx/magic/portal-1.wav",
	"sounds/plinkfx/magic/sparkle-1.wav",
	"sounds/plinkfx/magic/sparkle-2.wav",
	"sounds/plinkfx/magic/curse-1.wav",
	"sounds/plinkfx/magic/dispel-1.wav",
	"sounds/plinkfx/magic/enchant-1.wav",
	"sounds/plinkfx/explosion/shockwave-1.wav",
	"sounds/plinkfx/explosion/shockwave-2.wav",
	"sounds/plinkfx/explosion/implosion-1.wav",
	"sounds/plinkfx/explosion/implosion-2.wav",
	"sounds/plinkfx/explosion/explosion-small-1.wav",
	"sounds/plinkfx/explosion/explosion-small-2.wav",
	"sounds/plinkfx/explosion/debris-1.wav",
	"sounds/plinkfx/explosion/debris-2.wav",
	"sounds/plinkfx/world/glass-break-1.wav",
	"sounds/plinkfx/world/glass-break-2.wav",
	"sounds/plinkfx/world/swing-1.wav",
	"sounds/plinkfx/world/swing-2.wav",
	"sounds/plinkfx/world/thud-1.wav",
	"sounds/plinkfx/world/thud-2.wav",
	"sounds/plinkfx/world/whoosh-1.wav",
	"sounds/plinkfx/world/whoosh-2.wav",
	"sounds/plinkfx/world/wind-1.wav",
	"sounds/plinkfx/world/force-field-1.wav",
	"sounds/plinkfx/world/dash-1.wav",
	"sounds/plinkfx/world/rock-crumble-1.wav",
	"sounds/plinkfx/hit/punch-1.wav",
	"sounds/plinkfx/hit/punch-2.wav",
	"sounds/plinkfx/hit/kick-1.wav",
	"sounds/plinkfx/hit/kick-2.wav",
	"sounds/plinkfx/hit/hit-heavy-1.wav",
	"sounds/plinkfx/hit/hit-heavy-2.wav",
	"sounds/plinkfx/hit/hit-1.wav",
	"sounds/plinkfx/hit/hit-2.wav",
	"sounds/plinkfx/hit/hit-light-1.wav",
	"sounds/plinkfx/hit/block-1.wav",
	"sounds/plinkfx/hit/block-2.wav",
	"sounds/plinkfx/hit/stomp-1.wav",
	"sounds/plinkfx/hit/bonk-1.wav",
	"sounds/plinkfx/powerup/charge-up-1.wav",
	"sounds/plinkfx/powerup/charge-up-2.wav",
	"sounds/plinkfx/powerup/shield-on-1.wav",
	"sounds/plinkfx/powerup/shield-on-2.wav",
	"sounds/plinkfx/powerup/speed-up-1.wav",
	"sounds/plinkfx/powerup/speed-up-2.wav",
	"sounds/plinkfx/powerup/powerup-1.wav",
	"sounds/plinkfx/powerup/invincible-1.wav",
	"sounds/plinkfx/shoot/zap-1.wav",
	"sounds/plinkfx/shoot/zap-2.wav",
	"sounds/plinkfx/shoot/plasma-1.wav",
	"sounds/plinkfx/shoot/plasma-2.wav",
	"sounds/plinkfx/shoot/laser-1.wav",
	"sounds/plinkfx/shoot/laser-2.wav",
	"sounds/plinkfx/shoot/laser-soft-1.wav",
	"sounds/plinkfx/shoot/railgun-1.wav",
	"sounds/plinkfx/shoot/blaster-1.wav",
	"sounds/plinkfx/horror/static-burst-1.wav",
	"sounds/plinkfx/nature/thunder-crack-1.wav",
	"sounds/plinkfx/nature/thunder-crack-2.wav",
	"sounds/plinkfx/nature/stone-drop-1.wav",
	# --- lavender-cc0-sounds（其他人打包的 CC0 游戏音效） ---
	"sounds/lavender-cc0-sounds/100-CC0-SFX/hit_01.ogg",
	"sounds/lavender-cc0-sounds/100-CC0-SFX/hit_02.ogg",
	"sounds/lavender-cc0-sounds/100-CC0-SFX/hit_03.ogg",
	"sounds/lavender-cc0-sounds/100-CC0-SFX/slam_01.ogg",
	"sounds/lavender-cc0-sounds/100-CC0-SFX/slam_04.ogg",
	"sounds/lavender-cc0-sounds/100-CC0-SFX/slam_05.ogg",
	"sounds/lavender-cc0-sounds/100-CC0-SFX/slam_06.ogg",
	"sounds/lavender-cc0-sounds/100-CC0-SFX/explosion.ogg",
	"sounds/lavender-cc0-sounds/100-CC0-SFX/noise_01.ogg",
	"sounds/lavender-cc0-sounds/75-cc0-breaking-falling-hit-sfx/bfh1_glass_breaking_01.ogg",
	"sounds/lavender-cc0-sounds/75-cc0-breaking-falling-hit-sfx/bfh1_glass_breaking_03.ogg",
	"sounds/lavender-cc0-sounds/75-cc0-breaking-falling-hit-sfx/bfh1_glass_hit_01.ogg",
	"sounds/lavender-cc0-sounds/75-cc0-breaking-falling-hit-sfx/bfh1_hit_03.ogg",
	"sounds/lavender-cc0-sounds/75-cc0-breaking-falling-hit-sfx/bfh1_hit_08.ogg",
	"sounds/lavender-cc0-sounds/75-cc0-breaking-falling-hit-sfx/bfh1_hit_12.ogg",
	"sounds/lavender-cc0-sounds/75-cc0-breaking-falling-hit-sfx/bfh1_rock_breaking_01.ogg",
	"sounds/lavender-cc0-sounds/75-cc0-breaking-falling-hit-sfx/bfh1_rock_breaking_02.ogg",
	"sounds/lavender-cc0-sounds/75-cc0-breaking-falling-hit-sfx/bfh1_rock_breaking_03.ogg",
	"sounds/lavender-cc0-sounds/80-CC0-RPG-SFX/blade_01.ogg",
	"sounds/lavender-cc0-sounds/80-CC0-RPG-SFX/blade_02.ogg",
	"sounds/lavender-cc0-sounds/80-CC0-RPG-SFX/spell_01.ogg",
	"sounds/lavender-cc0-sounds/80-CC0-RPG-SFX/spell_02.ogg",
	"sounds/lavender-cc0-sounds/80-CC0-RPG-SFX/spell_fire_01.ogg",
	"sounds/lavender-cc0-sounds/80-CC0-RPG-SFX/stones_01.ogg",
	"sounds/lavender-cc0-sounds/80-CC0-RPG-SFX/stones_02.ogg",
	"sounds/lavender-cc0-sounds/80-CC0-RPG-SFX/stones_04.ogg",
]


def local_name(rel: str) -> str:
	return rel.removeprefix("sounds/").replace("/", "__")


def fetch(rel: str) -> bytes:
	last = None
	for attempt in range(4):
		base = MIRRORS[attempt % len(MIRRORS)]
		url = base + urllib.parse.quote(rel)
		req = urllib.request.Request(url, headers={"User-Agent": "Mozilla/5.0 dsh-sfx"})
		try:
			with urllib.request.urlopen(req, timeout=90) as r:
				data = r.read()
			if len(data) < 200:
				raise RuntimeError(f"内容过短 {len(data)}")
			return data
		except Exception as e:  # noqa: BLE001
			last = e
			time.sleep(1.5 * (attempt + 1))
	raise RuntimeError(f"下载失败 {rel}: {last}")


def main():
	OUT.mkdir(parents=True, exist_ok=True)
	got = skipped = failed = 0
	for rel in FILES:
		dst = OUT / local_name(rel)
		if dst.exists() and dst.stat().st_size > 200:
			skipped += 1
			continue
		try:
			data = fetch(rel)
		except Exception as e:  # noqa: BLE001
			print("FAIL", rel, e)
			failed += 1
			continue
		dst.write_bytes(data)
		got += 1
	print(f"下载 {got}，跳过 {skipped}，失败 {failed}，目标目录 {OUT}")
	sys.exit(1 if failed else 0)


if __name__ == "__main__":
	main()
