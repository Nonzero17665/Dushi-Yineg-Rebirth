"""护甲穿模审计：静态覆盖率、埋没件、共面 z-fighting、行走/攻击姿态互相穿插。

这不是"看一眼预览"的替代，而是把肉眼容易漏掉的三类问题量化：
  1. 玩家皮肤露出护甲应有的覆盖区（coverage）。
  2. 两个 cube 完全重合/完全埋没（buried），以及不同骨骼间的共面（coplanar）。
  3. 行走/攻击姿态下，非相邻骨骼之间的体积穿插（cross）。

运行：python -I tools/armor_audit.py [套装...]
输出：build/armor-audit/report.txt
"""

from __future__ import annotations

import json
import math
import sys
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent))
import armor_sets as A

ROOT = A.ROOT
OUT = ROOT / "build/armor-audit"
SETS = ["school", "sports", "lab", "night", "prototype", "bureau"]

# 玩家本体（模型空间，y 0 脚底 / 32 头顶）
BODY = {
	"head": ((-4, 24, -4), (4, 32, 4)),
	"body": ((-4, 12, -2), (4, 24, 2)),
	"armR": ((-8, 12, -2), (-4, 24, 2)),
	"armL": ((4, 12, -2), (8, 24, 2)),
	"legR": ((-4, 0, -2), (0, 12, 2)),
	"legL": ((0, 0, -2), (4, 12, 2)),
}
PIVOT = {
	"head": (0, 24, 0), "body": (0, 24, 0),
	"armR": (-5, 22, 0), "armL": (5, 22, 0),
	"legR": (-2, 12, 0), "legL": (2, 12, 0),
	"bootR": (-2, 12, 0), "bootL": (2, 12, 0),
}
# 同槽位：腿甲+靴一起覆盖腿
SLOT_CUBES = {
	"head": ["armorHead"],
	"body": ["armorBody"],
	"armR": ["armorRightArm"], "armL": ["armorLeftArm"],
	"legR": ["armorRightLeg", "armorRightBoot"],
	"legL": ["armorLeftLeg", "armorLeftBoot"],
}

POSES = {
	"rest": {},
	"walk": {
		"legR": ("x", 30), "legL": ("x", -30),
		"bootR": ("x", 30), "bootL": ("x", -30),
		"armR": ("x", -25), "armL": ("x", 25),
	},
	"attack": {
		"armR": ("x", 75), "armL": ("x", -20),
		"legR": ("x", 12), "bootR": ("x", 12),
	},
	"headturn": {"head": ("y", 45)},
}

ADJACENT = {
	frozenset(("head", "body")),
	frozenset(("body", "armR")), frozenset(("body", "armL")),
	frozenset(("body", "legR")), frozenset(("body", "legL")),
	frozenset(("legR", "bootR")), frozenset(("legL", "bootL")),
}
# 相邻骨骼本来就该有接缝重叠；超过这个深度才算异常
ADJ_LIMIT = {"head-body": 0.45, "body-armR": 0.95, "body-armL": 0.95,
			 "body-legR": 0.5, "body-legL": 0.5, "legR-bootR": 99.0, "legL-bootL": 99.0}


def load(name):
	data = json.loads((A.GEO / f"armor_{name}.geo.json").read_text(encoding="utf-8"))
	bones = []
	for b in data["minecraft:geometry"][0]["bones"]:
		cubes = []
		for q in b["cubes"]:
			c = A.Cube(q["origin"], [q["origin"][i] + q["size"][i] for i in range(3)], "x")
			c.uv = list(q["uv"])
			cubes.append(c)
		bones.append((b["name"], b["pivot"], cubes))
	return bones


def part_of(bone):
	return A.PART_OF_BONE.get(bone, bone)


def rot_of(part, pose):
	spec = pose.get(part)
	return A.axis_rot(*spec) if spec else None


def cube_obb(cube, R, pivot):
	mn, mx = cube.mn, cube.mx
	c = [(mn[i] + mx[i]) / 2 for i in range(3)]
	half = [(mx[i] - mn[i]) / 2 for i in range(3)]
	if R:
		c = A.apply_rot(c, pivot, R)
		axes = ((R[0][0], R[1][0], R[2][0]),
				(R[0][1], R[1][1], R[2][1]),
				(R[0][2], R[1][2], R[2][2]))
	else:
		axes = ((1, 0, 0), (0, 1, 0), (0, 0, 1))
	return {"c": c, "h": half, "axes": axes}


def aabb_of(obb):
	ext = [sum(obb["h"][i] * abs(obb["axes"][i][k]) for i in range(3)) for k in range(3)]
	return ([obb["c"][k] - ext[k] for k in range(3)],
			[obb["c"][k] + ext[k] for k in range(3)])


def dot(a, b):
	return a[0] * b[0] + a[1] * b[1] + a[2] * b[2]


def cross(a, b):
	return (a[1] * b[2] - a[2] * b[1],
			a[2] * b[0] - a[0] * b[2],
			a[0] * b[1] - a[1] * b[0])


def norm(a):
	return math.sqrt(dot(a, a))


def sat(a, b):
	"""返回 (最小穿透深度, 轴)；不相交返回 None。"""
	t = [b["c"][i] - a["c"][i] for i in range(3)]
	axes = list(a["axes"]) + list(b["axes"])
	for i in range(3):
		for j in range(3):
			ax = cross(a["axes"][i], b["axes"][j])
			if norm(ax) > 1e-7:
				axes.append(ax)
	best = (1e9, None)
	for ax in axes:
		n = norm(ax)
		if n < 1e-7:
			continue
		ax = (ax[0] / n, ax[1] / n, ax[2] / n)
		ra = sum(a["h"][i] * abs(dot(ax, a["axes"][i])) for i in range(3))
		rb = sum(b["h"][i] * abs(dot(ax, b["axes"][i])) for i in range(3))
		pen = ra + rb - abs(dot(ax, t))
		if pen <= 1e-6:
			return None
		if pen < best[0]:
			best = (pen, ax)
	return best


def aabb_overlap(a, b, pad=0.0):
	return all(a[0][i] - pad <= b[1][i] and b[0][i] - pad <= a[1][i] for i in range(3))


def inside(cube, box, eps=0.001):
	mn, mx = box
	return all(cube.mn[i] >= mn[i] - eps and cube.mx[i] <= mx[i] + eps for i in range(3))


def point_in_cube(p, cube, eps=1e-6):
	return all(cube.mn[i] - eps <= p[i] <= cube.mx[i] + eps for i in range(3))


def cube_face_rects(cube):
	"""返回 (axis, plane, sign, (u_axis, u0, u1), (v_axis, v0, v1))，用于共面检查。"""
	x0, y0, z0 = cube.mn
	x1, y1, z1 = cube.mx
	return [
		(0, x0, -1, (1, y0, y1), (2, z0, z1)),
		(0, x1, 1, (1, y0, y1), (2, z0, z1)),
		(1, y0, -1, (0, x0, x1), (2, z0, z1)),
		(1, y1, 1, (0, x0, x1), (2, z0, z1)),
		(2, z0, -1, (0, x0, x1), (1, y0, y1)),
		(2, z1, 1, (0, x0, x1), (1, y0, y1)),
	]


def overlap_len(a0, a1, b0, b1):
	return max(0.0, min(a1, b1) - max(a0, b0))


def audit(name):
	bones = load(name)
	lines = [f"=== {name} ==="]

	# 1) 完全埋没：一个 cube 整个在另一个 cube 里（最少两面也接触不到）
	all_cubes = [(bn, i, c) for bn, _, cs in bones for i, c in enumerate(cs)]
	buried = []
	for i in range(len(all_cubes)):
		bn_i, idx_i, ci = all_cubes[i]
		for j in range(len(all_cubes)):
			if i == j:
				continue
			bn_j, idx_j, cj = all_cubes[j]
			if inside(ci, (cj.mn, cj.mx), 0.01):
				buried.append((bn_i, idx_i, ci.mn, bn_j, idx_j, cj.mn))
	lines.append(f"buried cubes: {len(buried)}")
	for b in buried[:12]:
		lines.append(f"  {b[0]}#{b[1]} {b[2]} 埋在 {b[3]}#{b[4]} {b[5]}")

	# 2) 覆盖率：玩家表面有多少点没被同槽位护甲包住（rest）
	cover = []
	for part, (mn, mx) in BODY.items():
		cubes = [c for bn, _, cs in bones if bn in SLOT_CUBES[part] for c in cs]
		step = 0.5
		counts = {"total": 0, "covered": 0}
		faces = {}
		for axis in range(3):
			for side in (mn[axis], mx[axis]):
				key = f"{'xyz'[axis]}{'+' if side == mx[axis] else '-'}"
				faces.setdefault(key, [0, 0])
				u_axis, v_axis = [k for k in range(3) if k != axis]
				u = mn[u_axis]
				while u <= mx[u_axis] + 1e-6:
					v = mn[v_axis]
					while v <= mx[v_axis] + 1e-6:
						p = [0, 0, 0]
						p[axis], p[u_axis], p[v_axis] = side, u, v
						hit = any(point_in_cube(p, c) for c in cubes)
						counts["total"] += 1
						counts["covered"] += 1 if hit else 0
						faces[key][0] += 1
						faces[key][1] += 1 if hit else 0
						v += step
					u += step
		pct = 100.0 * counts["covered"] / max(1, counts["total"])
		face_txt = " ".join(f"{k}:{100 * v[1] // max(1, v[0])}%" for k, v in faces.items())
		cover.append((part, pct, face_txt, counts["total"]))
	lines.append("coverage (同槽位护甲包住的比例):")
	for part, pct, ft, total in cover:
		lines.append(f"  {part:5s} {pct:5.1f}%  {ft}")
	# 关键区域：躯干/四肢不该大面积露皮肤
	warn = [c for c in cover if c[0] in ("body", "armR", "armL", "legR", "legL") and c[1] < 92.0]
	for w in warn:
		lines.append(f"  !! {w[0]} 覆盖率偏低：{w[1]:.1f}%")

	# 3) 靴子比裤腿窄（会被裤腿整体盖住）
	narrow = []
	for bn, _, cs in bones:
		if bn not in ("armorRightBoot", "armorLeftBoot"):
			continue
		side = "legR" if "Right" in bn else "legL"
		legs = [c for b, _, cc in bones if b == ("armorRightLeg" if "Right" in bn else "armorLeftLeg") for c in cc]
		for c in cs:
			if c.mn[1] < 0.55:
				continue  # 鞋底/鞋跟本来会外扩
			for leg in legs:
				if leg.mx[1] <= c.mn[1] + 0.1 or leg.mn[1] >= c.mx[1] - 0.1:
					continue
				narrow_x = c.mn[0] > leg.mn[0] + 0.05 and c.mx[0] < leg.mx[0] - 0.05
				narrow_z = c.mn[2] > leg.mn[2] + 0.05 and c.mx[2] < leg.mx[2] - 0.05
				if narrow_x and narrow_z:
					narrow.append((bn, c.mn, c.mx, leg.mn, leg.mx))
	lines.append(f"boot narrower than pant-leg: {len(narrow)}")
	for n in narrow[:8]:
		lines.append(f"  {n[0]} {n[1]}..{n[2]} vs 腿 {n[3]}..{n[4]}")

	# 4) 共面（不同骨骼，同向面共面且重叠面积 > 0.1）
	cop = []
	for bn_a, _, cs_a in bones:
		for bn_b, _, cs_b in bones:
			if bn_a >= bn_b:
				continue
			for ca in cs_a:
				for cb in cs_b:
					for ra in cube_face_rects(ca):
						for rb in cube_face_rects(cb):
							if ra[0] != rb[0] or ra[2] != rb[2]:
								continue
							if abs(ra[1] - rb[1]) > 1e-4:
								continue
							du = overlap_len(ra[3][1], ra[3][2], rb[3][1], rb[3][2])
							dv = overlap_len(ra[4][1], ra[4][2], rb[4][1], rb[4][2])
							if du * dv > 0.1:
								cop.append((bn_a, ca.mn, bn_b, cb.mn, du * dv))
	lines.append(f"coplanar face pairs (cross-bone): {len(cop)}")
	for c in cop[:10]:
		lines.append(f"  {c[0]} {c[1]} <-> {c[2]} {c[3]} area={c[4]:.2f}")

	# 5) 姿态穿插：跳过 leg/boot 同心包覆，分开打印非相邻与相邻
	for pname, pose in POSES.items():
		obbs = []
		for bn, pivot, cs in bones:
			R = rot_of(part_of(bn), pose)
			for i, c in enumerate(cs):
				obbs.append((bn, i, c, cube_obb(c, R, pivot)))
		issues = []
		for i in range(len(obbs)):
			bn_a, ia, ca, oa = obbs[i]
			ba = aabb_of(oa)
			for j in range(i + 1, len(obbs)):
				bn_b, ib, cb, ob = obbs[j]
				if bn_a == bn_b:
					continue
				pa, pb = part_of(bn_a), part_of(bn_b)
				if {pa, pb} in ({"legR", "bootR"}, {"legL", "bootL"}):
					continue
				if not aabb_overlap(ba, aabb_of(ob), 0.02):
					continue
				adj = frozenset((pa, pb)) in ADJACENT
				res = sat(oa, ob)
				if not res:
					continue
				depth = res[0]
				if adj:
					key = "-".join(sorted((pa, pb)))
					if depth <= ADJ_LIMIT.get(key, 0.45):
						continue
				elif depth <= 0.12:
					continue
				issues.append((depth, pa, ia, ca.mn, pb, ib, cb.mn, adj))
		issues.sort(key=lambda t: -t[0])
		non = [it for it in issues if not it[7]]
		adj = [it for it in issues if it[7]]
		lines.append(f"pose {pname}: non-adjacent {len(non)}, adjacent {len(adj)}")
		for it in non[:12]:
			lines.append(f"  !! depth={it[0]:.2f} {it[1]}#{it[2]} {it[3]} <-> {it[4]}#{it[5]} {it[6]}")
		for it in adj[:3]:
			lines.append(f"  (adjacent) depth={it[0]:.2f} {it[1]}#{it[2]} <-> {it[4]}#{it[5]}")

	return lines


def main():
	OUT.mkdir(parents=True, exist_ok=True)
	names = [a for a in sys.argv[1:] if a in SETS] or SETS
	report = []
	for name in names:
		report.extend(audit(name))
		report.append("")
	text = "\n".join(report)
	(OUT / "report.txt").write_text(text, encoding="utf-8")
	print(text)


if __name__ == "__main__":
	main()
