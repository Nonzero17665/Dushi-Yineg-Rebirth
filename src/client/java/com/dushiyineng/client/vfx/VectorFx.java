package com.dushiyineng.client.vfx;

import com.dushiyineng.client.state.ClientVectorFieldState;
import com.dushiyineng.combat.SkillFx;
import com.dushiyineng.net.DshNetworking.SkillFxPayload;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;

/**
 * 矢量操作 v4「一方通行」的专属特效配方（AcademyCraft-Reborn Accelerator 风格）。
 *
 * <p>v3 的矢量技能没有自己的配方，落到家族通用里只剩一圈白环 + 几粒火星 —— 看不出
 * 是"矢量操作"。v4 把整个矢量家族从通用管线里独立出来，按每个技能一一重写：
 *
 * <ul>
 *   <li><b>矢量冲击</b>：白灰云雾漏斗（{@code vector_funnel.png}）沿 24 格射线层层排开，
 *       中间是贯通的赤白矢量轴线，外圈是一圈圈收紧的矢量环；不是一根激光，是"空气被
 *       推成一管风"。</li>
 *   <li><b>矢量加速</b>：三道并行拖尾 + 掠过的速度线 + 落点扩环。</li>
 *   <li><b>导向踏击</b>：贴地三圈错峰外扩的动能环 + 龟裂 + 尘墙 + 冲击帧。</li>
 *   <li><b>矢量偏移</b>：常驻红白边界环 + 半透明球壳 + 向心收束线，每 4 tick 一次脉冲。</li>
 *   <li><b>矢量反射</b>：面向镜头的六边晶格罩（{@code vector_lattice.png}）缓慢旋转 +
 *       每次反弹在来袭者身上炸开一圈晶格闪光。</li>
 *   <li><b>黑翼</b>：两扇 12 片炭黑羽刃（{@code vector_wing.png}）从背后依次撑开，
 *       360° 甩出 20 片羽刃，压暗画面、堆暗红雾、震屏。</li>
 *   <li><b>等离子体</b>：头顶 {//}等离子核心（{@code plasma_core.png}）从光点长成光球，
 *       16 道电离丝往核心收，4 道电弧绕核；出手时 2.6 倍半径的光球爆开 + 三重冲击环 +
 *       12 道向外炸的电弧 + 全屏白闪/泛光/色彩分级。</li>
 * </ul>
 *
 * <p>颜色跟着事件走的两种特殊调色：黑翼用「炭黑尘 + 赤红」，等离子用「冰蓝 + 白热」，
 * 其余矢量招式统一「白热核心 + 赤红强调」。
 */
final class VectorFx {
	private static final Vec3 UP = new Vec3(0.0, 1.0, 0.0);

	private static final float[] WHITE = {1.00F, 0.97F, 0.94F};
	private static final float[] CORE = {1.00F, 0.94F, 0.88F};
	private static final float[] ACCENT = {1.00F, 0.34F, 0.26F};
	private static final float[] LINE = {1.00F, 0.72F, 0.62F};
	private static final float[] DUST = {0.56F, 0.44F, 0.42F};
	private static final float[] DARK = {0.07F, 0.06F, 0.05F};

	/** 黑翼：炭黑尘、赤红强调、暖白热芯。 */
	private static final float[] WING_CORE = {1.00F, 0.86F, 0.82F};
	private static final float[] WING_ACCENT = {0.96F, 0.15F, 0.11F};
	private static final float[] WING_DUST = {0.16F, 0.10F, 0.20F};
	private static final float[] WING_LINE = {1.00F, 0.56F, 0.46F};
	/** 等离子：白热核心、冰蓝强调、冷灰尘、淡蓝线。 */
	private static final float[] ICE = {0.58F, 0.80F, 1.00F};
	private static final float[] VIOLET = {0.55F, 0.38F, 1.00F};
	private static final float[] PLASMA_DUST = {0.36F, 0.42F, 0.62F};
	private static final float[] PLASMA_LINE = {0.82F, 0.92F, 1.00F};

	private VectorFx() {
	}

	/** 只有矢量家族（style = VECTOR）与反射事件走这一套。 */
	static boolean handles(SkillFxPayload payload) {
		return payload.style() == SkillFx.VECTOR.ordinal() || payload.kind() == SkillFxPayload.REFLECT;
	}

	static void play(ClientLevel level, SkillFxPayload payload, SkillFxLibrary.Ev base) {
		String path = payload.skill().getPath();
		// 黑翼 / 等离子各自一套调色（尘、线、强调色都换掉，通用辅助函数跟着走）
		SkillFxLibrary.Ev ev = base;
		if (path.equals("black_wing")) {
			ev = variant(base, WING_CORE, WING_ACCENT, WING_DUST, WING_LINE);
		} else if (path.equals("plasma_generation")) {
			ev = variant(base, WHITE, ICE, PLASMA_DUST, PLASMA_LINE);
		}
		switch (payload.kind()) {
			case SkillFxPayload.CAST -> cast(ev, path);
			case SkillFxPayload.STRIKE -> strike(ev, path);
			case SkillFxPayload.BURST -> burst(ev, path);
			case SkillFxPayload.HIT -> hit(ev, path);
			case SkillFxPayload.CRATER -> crater(ev);
			case SkillFxPayload.FIELD -> field(ev, path, payload.power());
			case SkillFxPayload.REFLECT -> reflect(ev, payload);
			case SkillFxPayload.PLASMA_SHOT -> plasmaShot(ev, payload);
			case SkillFxPayload.PLASMA_BOOM -> plasmaBoom(ev, payload);
			default -> {
			}
		}
	}

	private static SkillFxLibrary.Ev variant(SkillFxLibrary.Ev ev, float[] core, float[] accent, float[] dust,
			float[] line) {
		return new SkillFxLibrary.Ev(ev.level(), ev.at(), ev.dir(), ev.eye(),
				new SkillFxLibrary.Palette(core, accent, dust, line, false),
				ev.scale(), ev.radius(), ev.windup(), ev.weapon(), ev.electric(), ev.casterAt(),
				ev.self(), ev.firstPerson(), ev.rng(), ev.power());
	}

	/** 在镜头平面（right/up）里取一个单位方向。 */
	private static Vec3 ringDir(Vec3 right, Vec3 up, double angle) {
		return right.scale(Math.cos(angle)).add(up.scale(Math.sin(angle)));
	}

	// ==================================================================
	// 起手（蓄势 / 聚能）
	// ==================================================================

	private static void cast(SkillFxLibrary.Ev ev, String path) {
		int w = Math.max(1, ev.windup());
		Vec3 feet = ev.at().add(0.0, 0.04, 0.0);
		Vec3 fwd = ev.dir();
		Vec3 right = ev.right();
		Vec3 up = ev.up();
		Vec3 chest = ev.chest();
		float scale = ev.scale();

		// 通用：脚下一圈把力场压实
		SkillFxEngine.add(SkillFxLibrary.ring(feet, UP).life(w + 4).radius(0.25F, 1.25F * scale)
				.thickness(0.22F, 0.04F).alpha(0.45F, 0.0F).color(ev.accent())
				.turbulence(0.55F).spin(1.4F).build());
		SkillFxLibrary.motes(ev, feet.add(0.0, 0.06, 0.0), 5, 0.55, new Vec3(0.0, 0.03, 0.0), 0.10, 0.5F);

		switch (path) {
			case "vector_blast" -> {
				Vec3 palm = chest.add(fwd.scale(0.65)).add(0.0, 0.05, 0.0);
				for (int i = 0; i < 3; i++) {
					SkillFxEngine.add(SkillFxLibrary.ring(palm, fwd).life(w + 3 - i)
							.radius(1.35F + 0.32F * i, 0.16F).thickness(0.06F, 0.02F)
							.alpha(0.60F - 0.08F * i, 0.0F).color(i == 0 ? ev.core() : ev.accent())
							.spin(0.9F + 0.5F * i).build());
				}
				SkillFxLibrary.glow(palm, 0.28F, 1.05F, w, w + 2, ev.core(), 0.0F, 0.55F);
				SkillFxLibrary.flash(palm, 0.3F, 0.8F, w + 1, ev.accent(), 0.35F);
				for (int i = 0; i < 6; i++) {
					double a = i * Mth.TWO_PI / 6.0 + 0.3;
					Vec3 out = ringDir(right, up, a);
					Vec3 from = palm.add(out.scale(1.5 + 0.5 * (i % 2))).add(fwd.scale(0.5));
					SkillFxLibrary.streak(VfxTextures.STREAK, from, palm, 0.008F, 0.05F,
							ev.accent(), ev.core(), 0.55F, w + 1, palm.subtract(from).scale(0.14));
				}
			}
			case "vector_accel" -> {
				Vec3 back = fwd.scale(-1.0);
				for (int i = 0; i < 8; i++) {
					Vec3 side = right.scale((i - 3.5) * 0.16).add(up.scale((i % 3 - 1) * 0.18));
					Vec3 from = feet.add(side).add(back.scale(2.4 + (i % 3) * 0.35)).add(0.0, 0.55, 0.0);
					Vec3 to = feet.add(side).add(fwd.scale(0.35)).add(0.0, 0.55, 0.0);
					SkillFxLibrary.streak(VfxTextures.STREAK, from, to, 0.012F, 0.055F,
							ev.accent(), ev.core(), 0.55F, Math.max(2, w - 1), fwd.scale(0.26));
				}
				SkillFxLibrary.glow(chest, 0.30F, 1.10F, w, w + 2, ev.core(), 0.0F, 0.42F);
				SkillFxEngine.add(SkillFxLibrary.ring(feet, UP).life(w + 3).radius(0.3F, 1.5F * scale)
						.thickness(0.10F, 0.02F).alpha(0.55F, 0.0F).color(ev.core())
						.turbulence(0.4F).spin(2.2F).build());
				// 蓄势时正前方收一圈准星环：第一人称也能看出「下一次要往哪冲」
				Vec3 front = chest.add(fwd.scale(1.5));
				for (int i = 0; i < 2; i++) {
					SkillFxEngine.add(SkillFxLibrary.ring(front, fwd).facingCamera().life(w + 2 - i)
							.radius(1.45F - 0.3F * i, 0.3F).thickness(0.06F, 0.02F)
							.alpha(0.52F - 0.1F * i, 0.0F).color(i == 0 ? ev.core() : ev.accent())
							.spin(1.2F + i).build());
				}
				SkillFxLibrary.glow(front, 0.25F, 1.0F, w, w + 1, ev.core(), 0.0F, 0.45F);
			}
			case "dir_strike" -> {
				SkillFxEngine.add(SkillFxLibrary.ring(feet, UP).life(w + 3).radius(2.1F, 0.32F)
						.thickness(0.10F, 0.30F).alpha(0.55F, 0.15F).color(ev.accent())
						.turbulence(0.6F).spin(1.6F).build());
				SkillFxEngine.add(SkillFxLibrary.ring(feet, UP).life(w + 3).radius(1.4F, 0.2F)
						.thickness(0.06F, 0.16F).alpha(0.5F, 0.1F).color(ev.core()).spin(-1.3F).build());
				SkillFxLibrary.glow(feet.add(0.0, 0.28, 0.0), 0.22F, 0.95F, w, w + 2, ev.accent(), 0.0F, 0.5F);
				SkillFxLibrary.flash(feet.add(0.0, 0.2, 0.0), 0.3F, 1.0F, w, ev.core(), 0.35F);
				SkillFxLibrary.motes(ev, feet.add(0.0, 0.12, 0.0), 8, 0.9, new Vec3(0.0, 0.05, 0.0), 0.12, 0.6F);
			}
			case "vector_deviation" -> {
				Vec3 palm = chest.add(fwd.scale(0.55));
				for (int i = 0; i < 3; i++) {
					SkillFxEngine.add(SkillFxLibrary.ring(palm, fwd).facingCamera().life(w + 4 - i)
							.radius(1.55F - i * 0.28F, 0.22F).thickness(0.07F, 0.02F)
							.alpha(0.50F - 0.08F * i, 0.0F).color(i == 0 ? ev.core() : ev.accent())
							.spin(1.1F + 0.6F * i).build());
				}
				SkillFxLibrary.glow(palm, 0.22F, 0.95F, w + 1, w + 3, ev.core(), 0.0F, 0.42F);
			}
			case "vector_reflection" -> {
				Vec3 front = chest.add(fwd.scale(0.85));
				SkillFxEngine.add(new QuadFx(VfxTextures.VECTOR_LATTICE, true, front.x, front.y, front.z, w + 6)
						.size(0.45F, 2.4F * scale, w + 2).roll(0.3F, -0.25F)
						.color(ev.core(), ev.accent()).alpha(0.0F, 0.78F));
				SkillFxEngine.add(SkillFxLibrary.ring(front, fwd).facingCamera().life(w + 4)
						.radius(1.45F, 0.3F).thickness(0.07F, 0.02F).alpha(0.62F, 0.0F)
						.color(ev.core()).spin(1.5F).build());
				SkillFxLibrary.glow(front, 0.30F, 1.25F, w + 2, w + 3, ev.accent(), 0.0F, 0.45F);
				SkillFxLibrary.flash(front, 0.35F, 0.9F, w + 1, ev.core(), 0.45F);
			}
			case "black_wing" -> castBlackWing(ev, w);
			case "plasma_generation" -> castPlasma(ev, w);
			default -> {
			}
		}
	}

	/** 黑翼起手：两扇羽刃从背后按顺序撑开（0/1/2/3 tick 错峰），压暗画面。 */
	private static void castBlackWing(SkillFxLibrary.Ev ev, int w) {
		Vec3 feet = ev.at().add(0.0, 0.05, 0.0);
		Vec3 fwd = ev.dir();
		Vec3 right = ev.right();
		Vec3 up = ev.up();
		Vec3 chest = ev.chest();
		SkillFxEngine.add(SkillFxLibrary.ring(feet, UP).life(w + 8).radius(0.4F, 3.6F)
				.thickness(0.36F, 0.05F).alpha(0.60F, 0.0F).color(ev.accent())
				.turbulence(0.85F).spin(1.7F).build());
		SkillFxEngine.add(SkillFxLibrary.ring(feet, UP).life(w + 6).radius(1.5F, 0.25F)
				.thickness(0.08F, 0.30F).alpha(0.55F, 0.1F).color(ev.core()).spin(-1.2F).build());
		int feathers = 6;
		for (int side = -1; side <= 1; side += 2) {
			for (int i = 0; i < feathers; i++) {
				float t = i / (float) (feathers - 1);
				double angle = side > 0 ? (0.30 + t * 1.15) : (Math.PI - 0.30 - t * 1.15);
				double lateral = 0.42 + t * 0.95;
				double lift = -0.12 + t * 0.48;
				final Vec3 p = chest.add(right.scale(side * lateral)).add(up.scale(lift))
						.add(fwd.scale(-0.25 + 0.12 * t));
				float length = (1.05F + t * 1.55F) * (0.9F + 0.2F * ev.scale());
				final double a0 = angle;
				final int life = w + 12 + i;
				SkillFxEngine.add(new ScheduledFx(p.x, p.y, p.z, i / 2 + 1, () ->
						new QuadFx(VfxTextures.VECTOR_WING, false, p.x, p.y, p.z, life)
								.size(length * 0.35F, length, Math.min(5, w))
								.roll((float) a0 - 0.14F, (float) a0 + 0.10F)
								.color(WHITE).alpha(0.0F, 0.96F).fadeIn(2)));
			}
		}
		// 背后的暗红辉光 + 黑雾
		SkillFxLibrary.glow(chest.add(fwd.scale(-0.3)), 0.5F, 2.4F, w, w + 6, ev.accent(), 0.0F, 0.30F);
		for (int i = 0; i < 5; i++) {
			Vec3 at = chest.add((ev.rng().nextDouble() - 0.5) * 1.6, (ev.rng().nextDouble() - 0.3) * 1.2,
					(ev.rng().nextDouble() - 0.5) * 1.6).add(fwd.scale(-0.4));
			SkillFxEngine.add(new QuadFx(VfxTextures.SMOKE, false, at.x, at.y, at.z, w + 8 + i)
					.size(0.5F, 1.7F, w + 2).color(0.10F, 0.06F, 0.14F).alpha(0.42F, 0.0F).fadeIn(2)
					.roll(ev.rng().nextFloat() * 6.0F, ev.rng().nextFloat() * 6.0F + 0.5F)
					.motion(0.0, 0.02, 0.0, 0.0, 0.96).lit());
		}
		SkillFxLibrary.embers(ev, chest.add(fwd.scale(-0.2)), up, 8, 0.22);
		if (SkillFxLibrary.near(ev)) {
			ScreenGradeFx.trigger(0.16F + 0.04F * ev.scale(), w + 6, 0.34F, 0.03F, 0.08F, 0.70F);
			CameraShake.add(feet, 0.35F, w + 4);
		}
	}

	/** 等离子体起手（windup=60t）：在**头顶上空**（前 5 / 上 16 格）把核心从光点养成 3.8 格光球。 */
	private static void castPlasma(SkillFxLibrary.Ev ev, int w) {
		Vec3 feet = ev.at().add(0.0, 0.05, 0.0);
		Vec3 chest = ev.chest();
		Vec3 focus = plasmaFocus(ev);
		RandomSource rng = ev.rng();
		SkillFxEngine.add(new QuadFx(VfxTextures.PLASMA_CORE, true, focus.x, focus.y, focus.z, w + 4)
				.size(0.28F, 5.2F, w).roll(0.0F, 3.4F).color(ICE, WHITE).alpha(0.0F, 0.95F).fadeIn(2));
		SkillFxLibrary.glow(focus, 0.4F, 4.2F, w, w + 4, ICE, 0.0F, 0.55F);
		SkillFxEngine.add(new ScheduledFx(focus.x, focus.y, focus.z, w - 6, () ->
				new QuadFx(VfxTextures.PLASMA_CORE, true, focus.x, focus.y, focus.z, 10)
						.size(4.6F, 8.0F, 6).roll(0.0F, 1.4F).color(ICE, WHITE).alpha(0.0F, 0.55F).fadeIn(1)));
		for (int i = 0; i < 5; i++) {
			SkillFxEngine.add(SkillFxLibrary.ring(focus, i % 2 == 0 ? UP : ev.dir()).life(w + 3 - i)
					.radius(5.6F - i * 0.55F, 0.4F).thickness(0.13F, 0.02F)
					.alpha(0.60F - 0.06F * i, 0.0F).color(i % 2 == 0 ? ICE : VIOLET)
					.spin((i % 2 == 0 ? 1.0F : -1.0F) * (1.2F + i * 0.5F)).build());
		}
		for (int i = 0; i < 20; i++) {
			double a = rng.nextDouble() * Mth.TWO_PI;
			double b = (rng.nextDouble() - 0.5) * 1.8;
			Vec3 out = new Vec3(Math.cos(a) * 0.85, b, Math.sin(a) * 0.85);
			Vec3 from = focus.add(out.scale(4.4 + rng.nextDouble() * 2.6));
			SkillFxLibrary.streak(VfxTextures.STREAK, from, focus, 0.010F, 0.07F, ICE, WHITE, 0.6F,
					Math.max(3, w - 4 - i % 4), focus.subtract(from).scale(0.10));
		}
		for (int i = 0; i < 6; i++) {
			Vec3 off = new Vec3((rng.nextDouble() - 0.5) * 4.0, (rng.nextDouble() - 0.5) * 2.6,
					(rng.nextDouble() - 0.5) * 4.0);
			Vec3 a = focus.add(off.scale(0.35));
			Vec3 b = focus.add(off.scale(1.6));
			SkillFxEngine.add(new BoltFx(VfxTextures.STREAK, true, a.x, a.y, a.z, b.x, b.y, b.z,
					w + 2, 9, 0.08F, 0.30F, ICE, 0.6F, 0.0F));
		}
		// 从身体连到核心的「通道」光带（三道）—— 不抬头也能看见能量往天空聚
		for (int i = -1; i <= 1; i++) {
			Vec3 side = ev.right().scale(i * 0.22).add(ev.up().scale(i * 0.08));
			SkillFxEngine.add(RibbonFx.segment(VfxTextures.STREAK, true,
					chest.x + side.x, chest.y + side.y, chest.z + side.z,
					focus.x + side.x * 0.4, focus.y + side.y * 0.4, focus.z + side.z * 0.4)
					.width(0.03F, 0.14F - 0.03F * Math.abs(i))
					.tailColor(ICE[0], ICE[1], ICE[2]).headColor(WHITE[0], WHITE[1], WHITE[2])
					.alpha(0.42F - 0.08F * Math.abs(i), 0.0F).life(w + 2).build());
		}
		// 头顶上方的能量柱：几束从地面附近一路升到核心的光带
		for (int i = 0; i < 6; i++) {
			double a = rng.nextDouble() * Mth.TWO_PI;
			Vec3 out = new Vec3(Math.cos(a), 0.0D, Math.sin(a)).scale(1.4 + rng.nextDouble() * 1.4);
			Vec3 from = new Vec3(focus.x + out.x, feet.y + 0.2D, focus.z + out.z);
			SkillFxLibrary.streak(VfxTextures.STREAK, from, focus, 0.012F, 0.07F, ICE, WHITE, 0.40F,
					Math.max(4, w - 6 - i), new Vec3(0.0D, 0.26D, 0.0D));
		}
		SkillFxEngine.add(SkillFxLibrary.ring(feet, UP).life(w + 4).radius(0.4F, 3.8F)
				.thickness(0.26F, 0.04F).alpha(0.45F, 0.0F).color(ICE).turbulence(0.5F).spin(1.5F).build());
		SkillFxLibrary.motes(ev, feet.add(0.0, 0.12, 0.0), 8, 1.3, new Vec3(0.0, 0.06, 0.0), 0.12, 0.55F);
		if (SkillFxLibrary.near(ev)) {
			ScreenGradeFx.trigger(0.10F, 12, 0.30F, 0.46F, 1.0F, 0.35F);
			CameraShake.add(focus, 0.22F, w + 6);
		}
	}

	// ==================================================================
	// 出手：定向（矢量冲击 / 矢量加速）
	// ==================================================================

	private static void strike(SkillFxLibrary.Ev ev, String path) {
		switch (path) {
			case "vector_blast" -> strikeBlast(ev);
			case "vector_accel" -> strikeAccel(ev);
			default -> {
			}
		}
	}

	/** 矢量冲击：24 格白灰云雾漏斗。沿射线排 4 层风眼贴图 + 11 圈矢量环 + 贯穿的赤白轴线。 */
	private static void strikeBlast(SkillFxLibrary.Ev ev) {
		Vec3 fwd = ev.dir();
		Vec3 right = ev.right();
		Vec3 up = ev.up();
		Vec3 origin = ev.chest().add(fwd.scale(0.45));
		float range = Math.max(4.0F, (float) ev.radius());
		RandomSource rng = ev.rng();
		Vec3 end = origin.add(fwd.scale(range));

		// 贯穿的矢量轴线：赤红外层 + 白热芯
		SkillFxLibrary.streak(VfxTextures.STREAK, origin, end, 0.10F, 0.34F, ACCENT, CORE, 0.90F, 8, fwd.scale(0.55));
		SkillFxLibrary.streak(VfxTextures.STREAK, origin, end, 0.05F, 0.16F, CORE, WHITE, 0.95F, 10, fwd.scale(0.45));

		// 沿路径排开的矢量环：越远越大，拉出锥形漏斗
		int steps = 11;
		for (int i = 0; i < steps; i++) {
			double t = i / (double) (steps - 1);
			Vec3 at = origin.add(fwd.scale(0.6 + t * (range - 0.6)));
			float radius = 0.34F + (float) t * 1.45F;
			SkillFxEngine.add(SkillFxLibrary.ring(at, fwd).life(7 + (i % 3))
					.radius(radius * 0.55F, radius).thickness(0.10F, 0.03F)
					.alpha(0.52F - 0.03F * i, 0.0F).color(i % 2 == 0 ? ev.core() : ev.accent())
					.turbulence(0.75F).spin((i % 2 == 0 ? 1.0F : -1.0F) * (1.4F + (float) t)).build());
		}

		// 4 层云雾风眼：从近到远依次撑开（空心朝镜头，中心保留风眼）
		for (int i = 0; i < 4; i++) {
			double t = i / 3.0;
			Vec3 at = origin.add(fwd.scale(1.8 + t * (range * 0.82 - 1.8)));
			float size = 1.9F + (float) t * 3.4F;
			final Vec3 p = at;
			final float s = size;
			final float roll0 = rng.nextFloat() * 6.0F;
			SkillFxEngine.add(new ScheduledFx(at.x, at.y, at.z, i, () ->
					new QuadFx(VfxTextures.VECTOR_FUNNEL, true, p.x, p.y, p.z, 11)
							.size(s * 0.35F, s, 6).roll(roll0, roll0 + 1.2F)
							.color(ev.core(), ev.accent()).alpha(0.0F, 0.70F).fadeIn(1)));
		}

		// 两侧掠过的速度线
		for (int i = 0; i < 13; i++) {
			double t = rng.nextDouble();
			Vec3 at = origin.add(fwd.scale(0.8 + t * range * 0.85));
			Vec3 side = ringDir(right, up, rng.nextDouble() * Mth.TWO_PI).scale(0.3 + t * 1.3);
			Vec3 from = at.add(side);
			SkillFxLibrary.streak(VfxTextures.STREAK, from, from.add(fwd.scale(2.0 + rng.nextDouble() * 3.0)),
					0.008F, 0.035F, ev.accent(), ev.core(), 0.5F, 4 + rng.nextInt(3), fwd.scale(0.8));
		}
		for (int i = 0; i < 3; i++) {
			SkillFxLibrary.smokeBurst(ev, origin.add(fwd.scale(2.0 + i * range * 0.28)).add(0.0, 0.1, 0.0), 2);
		}
		SkillFxLibrary.flash(origin.add(fwd.scale(1.0)), 0.6F, 2.4F, 5, ev.core(), 0.65F);
		SkillFxLibrary.flash(end, 0.8F, 3.6F, 7, ev.core(), 0.55F);
		if (SkillFxLibrary.near(ev)) {
			CameraShake.add(origin, 0.32F, 7);
			ScreenFlash.trigger(ev.accent(), 0.08F, 3);
			ScreenImpactFx.trigger(0.12F, 3);
		}
	}

	/** 矢量加速：三道并行拖尾 + 掠过速度线 + 落点扩环。 */
	private static void strikeAccel(SkillFxLibrary.Ev ev) {
		Vec3 feet = ev.at();
		Vec3 fwd = ev.dir();
		Vec3 right = ev.right();
		Vec3 up = ev.up();
		Vec3 start = feet.subtract(fwd.scale(8.4)).add(0.0, 0.9, 0.0);
		Vec3 end = ev.chest();
		for (int i = 0; i < 3; i++) {
			Vec3 off = right.scale((i - 1) * 0.26).add(up.scale((i - 1) * 0.12));
			Vec3 a = start.add(off);
			Vec3 b = end.add(off);
			SkillFxEngine.add(RibbonFx.segment(VfxTextures.STREAK, true, a.x, a.y, a.z, b.x, b.y, b.z)
					.width(0.03F, 0.16F - 0.03F * i)
					.tailColor(ev.accent()[0], ev.accent()[1], ev.accent()[2])
					.headColor(ev.core()[0], ev.core()[1], ev.core()[2])
					.alpha(0.75F, 0.0F).life(8 + i).build());
		}
		RandomSource rng = ev.rng();
		for (int i = 0; i < 16; i++) {
			double t = rng.nextDouble();
			Vec3 at = start.add(fwd.scale(t * 8.2)).add(right.scale((rng.nextDouble() - 0.5) * 1.1))
					.add(up.scale((rng.nextDouble() - 0.5) * 0.9));
			SkillFxLibrary.streak(VfxTextures.STREAK, at, at.add(fwd.scale(1.8 + rng.nextDouble() * 2.6)),
					0.008F, 0.035F, ev.accent(), ev.core(), 0.55F, 4 + rng.nextInt(3), fwd.scale(0.7));
		}
		// 第一人称也要看得到：冲刺时人在往前飞，身后的拖尾全在镜头后面。
		// 所以另给一层「迎面掠过」的速度线 + 正前方的圆形冲击环 + 两道交叉的矢量斩线。
		Vec3 ahead = feet.add(fwd.scale(0.6)).add(0.0, 0.85, 0.0);
		for (int i = 0; i < 12; i++) {
			double lat = (rng.nextDouble() - 0.5) * 3.4;
			double upo = (rng.nextDouble() - 0.5) * 2.2;
			Vec3 at = ahead.add(right.scale(lat)).add(up.scale(upo)).add(fwd.scale(rng.nextDouble() * 3.5));
			SkillFxLibrary.streak(VfxTextures.STREAK, at, at.add(fwd.scale(2.0 + rng.nextDouble() * 2.4)),
					0.010F, 0.045F, ev.accent(), ev.core(), 0.62F, 4 + rng.nextInt(3), fwd.scale(0.9));
		}
		SkillFxEngine.add(SkillFxLibrary.ring(ahead.add(fwd.scale(2.4)), fwd).facingCamera().life(8)
				.radius(0.6F, 3.4F).thickness(0.26F, 0.03F).alpha(0.85F, 0.0F)
				.color(ev.core()).turbulence(0.5F).spin(2.6F).build());
		SkillFxEngine.add(SkillFxLibrary.ring(ahead.add(fwd.scale(2.4)), fwd).facingCamera().life(7)
				.radius(0.2F, 2.2F).thickness(0.10F, 0.02F).alpha(0.8F, 0.0F)
				.color(ev.accent()).spin(-3.0F).build());
		for (int side = -1; side <= 1; side += 2) {
			Vec3 a = ahead.add(fwd.scale(0.4)).add(right.scale(side * 1.5)).add(up.scale(side * 0.35));
			Vec3 b = ahead.add(fwd.scale(7.2)).add(right.scale(-side * 1.1)).add(up.scale(-side * 0.25));
			SkillFxEngine.add(RibbonFx.segment(VfxTextures.STREAK, true, a.x, a.y, a.z, b.x, b.y, b.z)
					.width(0.02F, 0.12F)
					.tailColor(ev.accent()[0], ev.accent()[1], ev.accent()[2])
					.headColor(ev.core()[0], ev.core()[1], ev.core()[2])
					.alpha(0.85F, 0.0F).life(6).build());
		}
		SkillFxEngine.add(SkillFxLibrary.ring(feet.add(0.0, 0.06, 0.0), UP).life(8).radius(0.3F, 2.2F)
				.thickness(0.26F, 0.04F).alpha(0.65F, 0.0F).color(ev.core()).turbulence(0.6F).spin(1.8F).build());
		SkillFxEngine.add(SkillFxLibrary.ring(feet.add(0.0, 0.07, 0.0), UP).life(9).radius(0.3F, 1.6F)
				.thickness(0.10F, 0.02F).alpha(0.55F, 0.0F).color(ev.accent()).spin(-1.5F).build());
		SkillFxLibrary.glow(end, 0.3F, 1.4F, 3, 6, ev.core(), 0.45F, 0.0F);
		SkillFxLibrary.glow(ahead.add(fwd.scale(2.4)), 0.4F, 2.6F, 4, 7, ev.accent(), 0.5F, 0.0F);
		SkillFxLibrary.shards(ev, feet.add(0.0, 0.2, 0.0), 6, 0.24);
		if (SkillFxLibrary.near(ev)) {
			CameraShake.add(feet, 0.35F, 7);
			ScreenImpactFx.trigger(0.16F, 3);
			ScreenGradeFx.trigger(0.14F, 7, 1.0F, 0.38F, 0.30F, 0.55F);
			SpatialWarpFx.trigger(0.14F, 4);
			ScreenBloomFx.trigger(0.12F, 4);
		}
	}

	// ==================================================================
	// 爆发：360° 环形（导向踏击 / 黑翼 / 等离子体）
	// ==================================================================

	private static void burst(SkillFxLibrary.Ev ev, String path) {
		switch (path) {
			case "dir_strike" -> burstDirStrike(ev);
			case "black_wing" -> burstBlackWing(ev);
			case "plasma_generation" -> burstPlasma(ev);
			default -> {
			}
		}
	}

	/** 导向踏击：贴地三圈错峰外扩的动能环 + 龟裂 + 尘墙 + 冲击帧。 */
	private static void burstDirStrike(SkillFxLibrary.Ev ev) {
		Vec3 feet = ev.at();
		float radius = Math.max(3.0F, (float) ev.radius());
		float scale = ev.scale();
		Vec3 ground = ev.ground(feet);
		float roll = ev.rng().nextFloat() * Mth.TWO_PI;
		SkillFxEngine.add(SkillFxLibrary.ring(ground.add(0.0, 0.05, 0.0), UP).life(10).radius(0.5F, radius)
				.thickness(0.62F, 0.06F).alpha(0.92F, 0.0F).color(ev.core())
				.turbulence(0.75F).spin(2.0F).build());
		SkillFxEngine.add(new ScheduledFx(ground.x, ground.y, ground.z, 1, () ->
				SkillFxLibrary.ring(ground.add(0.0, 0.07, 0.0), UP).life(11).radius(0.4F, radius * 1.06F)
						.thickness(0.36F, 0.04F).alpha(0.78F, 0.0F).color(ev.accent())
						.turbulence(0.9F).spin(-1.2F).build()));
		SkillFxEngine.add(new ScheduledFx(ground.x, ground.y, ground.z, 2, () ->
				SkillFxLibrary.ring(ground.add(0.0, 0.09, 0.0), UP).life(12).radius(0.3F, radius * 0.62F)
						.thickness(0.30F, 0.03F).alpha(0.55F, 0.0F).color(ev.line())
						.turbulence(0.5F).spin(1.0F).build()));
		SkillFxEngine.add(SkillFxLibrary.groundCrack(ground, radius * 1.5F, 70, roll, false, DARK)
				.alpha(0.92F, 0.0F));
		SkillFxEngine.add(SkillFxLibrary.groundCrack(ground.add(0.0, 0.005, 0.0), radius * 1.35F, 14, roll,
				true, ev.accent()).alpha(0.85F, 0.0F));
		SkillFxLibrary.dustWall(ev, ground, radius * 0.9F, 24);
		SkillFxLibrary.shards(ev, feet.add(0.0, 0.3, 0.0), 18, 0.38);
		SkillFxLibrary.smokeBurst(ev, feet.add(0.0, 0.3, 0.0), 5);
		SkillFxLibrary.motes(ev, feet.add(0.0, 0.2, 0.0), 16, radius * 0.55, new Vec3(0.0, 0.10, 0.0), 0.15, 0.7F);
		SkillFxLibrary.flash(feet.add(0.0, 0.9, 0.0), 1.0F, Math.min(3.6F, radius * 0.42F), 6, ev.core(), 0.55F);
		SkillFxLibrary.sparks(ev, feet.add(0.0, 0.4, 0.0), UP, 10, 0.4);
		if (SkillFxLibrary.near(ev)) {
			CameraShake.add(feet, 0.85F * Math.min(1.4F, scale), 12);
			ScreenImpactFx.trigger(0.30F, 4);
			ScreenHitFrameFx.trigger(0.32F, 3);
			ScreenFlash.trigger(ev.accent(), 0.12F, 3);
			ScreenBloomFx.trigger(0.14F, 5);
		}
	}

	/** 黑翼：360° 甩出 20 片羽刃 + 三圈冲击环 + 暗红雾 + 压暗画面。hit_ticks 两段各来一次。 */
	private static void burstBlackWing(SkillFxLibrary.Ev ev) {
		Vec3 feet = ev.at();
		Vec3 fwd = ev.dir();
		Vec3 up = ev.up();
		Vec3 chest = ev.chest();
		float radius = Math.max(4.0F, (float) ev.radius());
		RandomSource rng = ev.rng();
		Vec3 ground = ev.ground(feet);
		SkillFxEngine.add(SkillFxLibrary.ring(ground.add(0.0, 0.05, 0.0), UP).life(11).radius(0.8F, radius)
				.thickness(0.80F, 0.06F).alpha(0.95F, 0.0F).color(ev.accent())
				.turbulence(0.8F).spin(2.4F).build());
		SkillFxEngine.add(new ScheduledFx(feet.x, feet.y, feet.z, 1, () ->
				SkillFxLibrary.ring(ground.add(0.0, 0.09, 0.0), UP).life(12).radius(0.6F, radius * 1.05F)
						.thickness(0.38F, 0.04F).alpha(0.80F, 0.0F).color(ev.core())
						.turbulence(0.9F).spin(-1.6F).build()));
		SkillFxEngine.add(new ScheduledFx(feet.x, feet.y, feet.z, 2, () ->
				SkillFxLibrary.ring(chest, fwd).facingCamera().life(10).radius(0.5F, radius * 0.9F)
						.thickness(0.24F, 0.03F).alpha(0.70F, 0.0F).color(WHITE)
						.turbulence(0.5F).spin(1.8F).build()));
		int blades = 20;
		for (int i = 0; i < blades; i++) {
			double angle = Mth.TWO_PI * i / blades + rng.nextDouble() * 0.25;
			Vec3 out = new Vec3(Math.cos(angle), 0.08 + rng.nextDouble() * 0.25, Math.sin(angle)).normalize();
			Vec3 at = chest.add(out.scale(0.9)).add(0.0, (rng.nextDouble() - 0.5) * 0.6, 0.0);
			float bladeRoll = (float) angle + (float) (rng.nextDouble() * 0.6 - 0.3);
			float size = 0.9F + rng.nextFloat() * 1.5F;
			SkillFxEngine.add(new QuadFx(VfxTextures.VECTOR_WING, false, at.x, at.y, at.z, 9 + rng.nextInt(4))
					.size(0.35F, size, 5).roll(bladeRoll, bladeRoll + 0.22F).color(WHITE).alpha(0.96F, 0.0F)
					.fadeIn(1).motion(out.x * (0.75 + rng.nextDouble() * 0.5), out.y * 0.4,
							out.z * (0.75 + rng.nextDouble() * 0.5), 0.008, 0.90));
		}
		for (int i = 0; i < 10; i++) {
			double angle = rng.nextDouble() * Mth.TWO_PI;
			Vec3 out = new Vec3(Math.cos(angle), 0.0, Math.sin(angle));
			Vec3 at = chest.add(out.scale(0.5 + rng.nextDouble() * 1.3));
			SkillFxEngine.add(new QuadFx(VfxTextures.SMOKE, false, at.x, at.y + 0.1, at.z, 12 + rng.nextInt(6))
					.size(0.5F, 2.0F, 10).color(0.11F, 0.06F, 0.15F).alpha(0.55F, 0.0F).fadeIn(2)
					.roll(rng.nextFloat() * 6.0F, rng.nextFloat() * 6.0F + 0.4F)
					.motion(out.x * 0.28, 0.03, out.z * 0.28, 0.0, 0.93).lit());
		}
		SkillFxLibrary.crack(ev, feet, radius * 1.25F);
		SkillFxLibrary.dustWall(ev, ground, radius * 0.85F, 16);
		SkillFxLibrary.shards(ev, feet.add(0.0, 0.3, 0.0), 14, 0.36);
		SkillFxLibrary.embers(ev, chest, up, 14, 0.42);
		SkillFxLibrary.flash(chest, 1.0F, Math.min(4.2F, radius * 0.45F), 6, WING_CORE, 0.55F);
		SkillFxLibrary.glow(chest, 0.8F, Math.min(7.0F, radius * 0.62F), 6, 8, WING_ACCENT, 0.42F, 0.0F);
		if (SkillFxLibrary.near(ev)) {
			CameraShake.add(feet, 1.15F, 16);
			ScreenHitFrameFx.trigger(0.55F, 4);
			ScreenImpactFx.trigger(0.36F, 4);
			ScreenGradeFx.trigger(0.24F, 14, 0.50F, 0.04F, 0.10F, 0.80F);
			ScreenFlash.trigger(WING_ACCENT, 0.16F, 4);
			ScreenBloomFx.trigger(0.20F, 8);
		}
	}

	/** 等离子体：2.6 倍半径的光球爆开 + 三重冲击环 + 12 道电弧 + 全屏白闪/泛光/蓝紫分级。 */
	private static void burstPlasma(SkillFxLibrary.Ev ev) {
		Vec3 feet = ev.at();
		Vec3 fwd = ev.dir();
		Vec3 chest = ev.chest();
		Vec3 corePos = chest.add(0.0, 0.4, 0.0);
		float radius = Math.max(5.0F, (float) ev.radius());
		RandomSource rng = ev.rng();
		Vec3 ground = ev.ground(feet);
		SkillFxEngine.add(new QuadFx(VfxTextures.PLASMA_CORE, true, corePos.x, corePos.y, corePos.z, 12)
				.size(1.8F, radius * 2.1F, 7).roll(0.0F, 1.8F).color(ICE, WHITE).alpha(0.0F, 0.92F).fadeIn(1));
		SkillFxEngine.add(new QuadFx(VfxTextures.PLASMA_CORE, true, corePos.x, corePos.y, corePos.z, 9)
				.size(0.8F, radius * 1.05F, 4).roll(1.0F, 3.0F).color(VIOLET, ICE).alpha(0.0F, 0.62F).fadeIn(1));
		SkillFxLibrary.glow(corePos, 1.6F, radius * 1.7F, 8, 11, ICE, 0.55F, 0.0F);
		SkillFxLibrary.flash(corePos, 1.2F, Math.min(8.0F, radius * 1.25F), 7, WHITE, 0.66F);
		SkillFxEngine.add(SkillFxLibrary.ring(ground.add(0.0, 0.06, 0.0), UP).life(12).radius(0.8F, radius * 1.2F)
				.thickness(1.2F, 0.08F).alpha(1.0F, 0.0F).color(WHITE).turbulence(0.5F).spin(1.6F).build());
		SkillFxEngine.add(new ScheduledFx(feet.x, feet.y, feet.z, 1, () ->
				SkillFxLibrary.ring(ground.add(0.0, 0.08, 0.0), UP).life(13).radius(0.5F, radius * 1.1F)
						.thickness(0.6F, 0.05F).alpha(0.9F, 0.0F).color(ICE)
						.turbulence(0.7F).spin(-1.4F).build()));
		SkillFxEngine.add(new ScheduledFx(feet.x, feet.y, feet.z, 2, () ->
				SkillFxLibrary.ring(chest, fwd).facingCamera().life(12).radius(1.0F, radius * 1.0F)
						.thickness(0.35F, 0.03F).alpha(0.8F, 0.0F).color(VIOLET)
						.turbulence(0.6F).spin(2.0F).build()));
		for (int i = 0; i < 12; i++) {
			double a = rng.nextDouble() * Mth.TWO_PI;
			double lift = (rng.nextDouble() - 0.3) * 1.2;
			Vec3 out = new Vec3(Math.cos(a), lift, Math.sin(a)).normalize();
			Vec3 end = corePos.add(out.scale(radius * (0.45 + rng.nextDouble() * 0.55)));
			SkillFxEngine.add(new BoltFx(VfxTextures.STREAK, true, corePos.x, corePos.y, corePos.z,
					end.x, end.y, end.z, 6 + rng.nextInt(4), 10, 0.10F, 0.42F,
					i % 2 == 0 ? ICE : WHITE, 0.9F, 0.0F));
		}
		SkillFxLibrary.crack(ev, feet, radius * 1.25F);
		SkillFxLibrary.dustWall(ev, ground, radius * 0.95F, 26);
		SkillFxLibrary.shards(ev, feet.add(0.0, 0.3, 0.0), 24, 0.46);
		SkillFxLibrary.smokeBurst(ev, feet.add(0.0, 0.3, 0.0), 6);
		SkillFxLibrary.motes(ev, feet.add(0.0, 0.2, 0.0), 18, radius * 0.6, new Vec3(0.0, 0.10, 0.0), 0.16, 0.7F);
		if (SkillFxLibrary.near(ev)) {
			CameraShake.add(feet, 1.5F, 20);
			ScreenHitFrameFx.trigger(0.62F, 4);
			ScreenImpactFx.trigger(0.38F, 4);
			ScreenFlash.trigger(ICE, 0.22F, 4);
			ScreenBloomFx.trigger(0.36F, 14);
			ScreenGradeFx.trigger(0.22F, 14, 0.42F, 0.58F, 1.0F, 0.65F);
		}
	}

	// ==================================================================
	// 命中点
	// ==================================================================

	private static void hit(SkillFxLibrary.Ev ev, String path) {
		Vec3 at = ev.at();
		Vec3 dir = ev.dir();
		float scale = ev.scale();
		switch (path) {
			case "vector_blast" -> {
				SkillFxEngine.add(SkillFxLibrary.ring(at, dir).facingCamera().life(7)
						.radius(0.25F, 1.7F * scale).thickness(0.22F, 0.02F).alpha(0.9F, 0.0F)
						.color(WHITE).turbulence(0.4F).spin(1.8F).build());
				SkillFxEngine.add(SkillFxLibrary.ring(at, dir).facingCamera().life(6)
						.radius(0.15F, 1.0F * scale).thickness(0.10F, 0.02F).alpha(0.8F, 0.0F)
						.color(ACCENT).spin(-2.2F).build());
				SkillFxLibrary.flash(at, 0.5F, 2.2F * scale, 5, WHITE, 0.85F);
				SkillFxLibrary.sparks(ev, at, dir, 8, 0.45);
				SkillFxLibrary.glow(at, 0.4F, 1.6F, 4, 6, ACCENT, 0.6F, 0.0F);
			}
			case "vector_accel" -> {
				SkillFxEngine.add(SkillFxLibrary.ring(at, dir).facingCamera().life(6)
						.radius(0.2F, 1.4F * scale).thickness(0.18F, 0.02F).alpha(0.85F, 0.0F)
						.color(ev.core()).turbulence(0.35F).spin(1.6F).build());
				SkillFxLibrary.streak(VfxTextures.STREAK, at.subtract(dir.scale(1.4F)).add(0.0, 0.15, 0.0),
						at.add(dir.scale(1.2F)), 0.02F, 0.13F * scale, ACCENT, WHITE, 0.85F, 5, dir.scale(0.22));
				SkillFxLibrary.flash(at, 0.35F, 1.6F * scale, 4, ev.core(), 0.7F);
				SkillFxLibrary.sparks(ev, at, dir, 6, 0.38);
			}
			case "dir_strike" -> {
				SkillFxEngine.add(SkillFxLibrary.ring(at, dir).facingCamera().life(7)
						.radius(0.25F, 1.5F * scale).thickness(0.18F, 0.02F).alpha(0.85F, 0.0F)
						.color(ev.core()).turbulence(0.4F).spin(1.8F).build());
				SkillFxLibrary.flash(at, 0.35F, 1.6F * scale, 4, ev.core(), 0.65F);
				SkillFxLibrary.sparks(ev, at, dir, 6, 0.32);
				SkillFxLibrary.shards(ev, at.subtract(0.0, 0.3, 0.0), 3, 0.26);
			}
			case "black_wing" -> {
				// 羽刃劈中：几片黑羽 + 赤红环 + 暗红闪光
				Vec3 right = ev.right();
				Vec3 up = ev.up();
				for (int i = 0; i < 5; i++) {
					Vec3 off = right.scale((i - 2) * 0.16).add(up.scale((i % 2 == 0 ? 1 : -1) * 0.10));
					Vec3 p = at.add(off);
					float roll = (float) (ev.rng().nextDouble() * 1.2 - 0.6);
					SkillFxEngine.add(new QuadFx(VfxTextures.VECTOR_WING, false, p.x, p.y, p.z, 7 + i)
							.size(0.35F, 1.6F + i * 0.12F, 5).roll(roll, roll + 0.25F).color(WHITE)
							.alpha(0.95F, 0.0F).fadeIn(1)
							.motion(dir.x * 0.4 + (ev.rng().nextDouble() - 0.5) * 0.3,
									dir.y * 0.4 + 0.12,
									dir.z * 0.4 + (ev.rng().nextDouble() - 0.5) * 0.3, 0.02, 0.88));
				}
				SkillFxEngine.add(SkillFxLibrary.ring(at, dir).facingCamera().life(7)
						.radius(0.2F, 1.6F * scale).thickness(0.18F, 0.02F).alpha(0.9F, 0.0F)
						.color(WING_ACCENT).turbulence(0.5F).spin(2.2F).build());
				SkillFxLibrary.flash(at, 0.5F, 2.0F * scale, 5, WING_ACCENT, 0.8F);
				SkillFxLibrary.embers(ev, at, up, 8, 0.3);
				SkillFxLibrary.sparks(ev, at, dir, 7, 0.42);
			}
			case "plasma_generation" -> {
				SkillFxEngine.add(new QuadFx(VfxTextures.PLASMA_CORE, true, at.x, at.y, at.z, 7)
						.size(0.6F, 3.0F * scale, 4).roll(0.0F, 1.2F).color(ICE, WHITE).alpha(0.0F, 0.9F).fadeIn(1));
				SkillFxEngine.add(SkillFxLibrary.ring(at, dir).facingCamera().life(7)
						.radius(0.2F, 1.8F * scale).thickness(0.20F, 0.02F).alpha(0.9F, 0.0F)
						.color(WHITE).turbulence(0.35F).spin(2.0F).build());
				SkillFxLibrary.flash(at, 0.6F, 2.6F * scale, 5, WHITE, 0.85F);
				for (int i = 0; i < 3; i++) {
					double a = ev.rng().nextDouble() * Mth.TWO_PI;
					Vec3 out = new Vec3(Math.cos(a), ev.rng().nextDouble() - 0.3, Math.sin(a)).normalize();
					Vec3 end = at.add(out.scale(1.2 + ev.rng().nextDouble() * 0.8));
					SkillFxEngine.add(new BoltFx(VfxTextures.STREAK, true, at.x, at.y, at.z, end.x, end.y, end.z,
							5, 8, 0.07F, 0.28F, ICE, 0.85F, 0.0F));
				}
				SkillFxLibrary.sparks(ev, at, dir, 8, 0.45);
			}
			default -> {
				SkillFxEngine.add(SkillFxLibrary.ring(at, dir).facingCamera().life(6)
						.radius(0.2F, 1.4F).thickness(0.16F, 0.02F).alpha(0.8F, 0.0F)
						.color(ev.core()).build());
				SkillFxLibrary.flash(at, 0.3F, 1.4F, 4, ev.core(), 0.6F);
			}
		}
		if (SkillFxLibrary.near(ev)) {
			if (path.equals("plasma_generation")) {
				ScreenHitFrameFx.trigger(0.48F, 3);
				ScreenFlash.trigger(ICE, 0.10F, 2);
			} else if (path.equals("black_wing")) {
				ScreenHitFrameFx.trigger(0.42F, 3);
			} else if (path.equals("vector_blast") || path.equals("dir_strike")) {
				ScreenHitFrameFx.trigger(0.28F, 2);
			}
		}
	}

	// ==================================================================
	// 坑位
	// ==================================================================

	private static void crater(SkillFxLibrary.Ev ev) {
		float radius = Math.max(0.8F, ev.radius());
		Vec3 ground = ev.ground(ev.at());
		float roll = ev.rng().nextFloat() * Mth.TWO_PI;
		SkillFxEngine.add(SkillFxLibrary.groundCrack(ground, radius * 2.4F, 120, roll, false, DARK)
				.alpha(0.95F, 0.0F));
		SkillFxEngine.add(SkillFxLibrary.groundCrack(ground.add(0.0, 0.004, 0.0), radius * 2.2F, 16, roll,
				true, ev.accent()).alpha(0.65F, 0.0F));
		SkillFxEngine.add(SkillFxLibrary.ring(ground, UP).life(10).radius(radius * 0.9F, radius * 2.1F)
				.thickness(0.6F, 0.18F).alpha(0.45F, 0.0F).color(ev.dust()).turbulence(0.8F).build());
		SkillFxLibrary.shards(ev, ev.at().subtract(0.0, 0.4, 0.0), 14, 0.34);
		SkillFxLibrary.motes(ev, ev.at().subtract(0.0, 0.6, 0.0), 10, radius, new Vec3(0.0, 0.10, 0.0), 0.14, 0.6F);
		SkillFxLibrary.smokeBurst(ev, ev.at().subtract(0.0, 0.3, 0.0), 4);
		CameraShake.add(ev.at(), 0.40F, 8);
	}

	// ==================================================================
	// 常驻矢量场（矢量偏移 / 矢量反射）—— 开关型：安静的常驻场 + 触发式折射环
	// ==================================================================

	private static void field(SkillFxLibrary.Ev ev, String path, float phase) {
		Vec3 ground = ev.ground(ev.at());
		float radius = Math.max(2.5F, (float) ev.radius());
		boolean reflection = path.equals("vector_reflection");
		boolean deviation = path.equals("vector_deviation");
		if (!reflection && !deviation) {
			return;
		}
		// 开 / 关状态同步给 HUD（FIELD ON 标签）：只有开（phase=2）与关（phase=0）改状态，
		// 每 4 tick 一次的 phase=1 脉冲保持原样。
		ResourceLocation fieldId = ResourceLocation.fromNamespaceAndPath("dushiyineng", path);
		if (phase >= 1.5F) {
			ClientVectorFieldState.set(fieldId, true);
		} else if (phase <= 0.0F) {
			ClientVectorFieldState.set(fieldId, false);
		}
		Vec3 center = ground.add(0.0, 0.06, 0.0);
		Vec3 chest = new Vec3(ground.x, ground.y + 1.15D, ground.z);
		float[] main = reflection ? WHITE : ACCENT;
		float[] dim = reflection ? CORE : LINE;
		if (phase >= 1.5F) {
			// 开启：一圈很薄的红 / 白边界从脚下推开 + 一次屏幕折射波纹（AC 的 distortion ring 观感）
			SkillFxEngine.add(SkillFxLibrary.ring(center, UP).life(11).radius(0.5F, radius)
					.thickness(0.16F, 0.02F).alpha(0.62F, 0.0F).color(main)
					.turbulence(0.45F).spin(1.5F).build());
			SkillFxEngine.add(SkillFxLibrary.ring(center.add(0.0, 0.02, 0.0), UP).life(10)
					.radius(0.2F, radius * 0.82F).thickness(0.05F, 0.012F).alpha(0.5F, 0.0F)
					.color(dim).spin(-1.9F).build());
			SkillFxEngine.add(SkillFxLibrary.ring(chest, UP).facingCamera().life(9)
					.radius(0.35F, radius * 0.9F).thickness(0.08F, 0.015F).alpha(0.42F, 0.0F)
					.color(dim).spin(1.2F).build());
			SkillFxLibrary.flash(chest, 0.3F, 1.5F, 5, dim, 0.30F);
			if (SkillFxLibrary.near(ev)) {
				SpatialWarpFx.trigger(0.16F, 5);
				CameraShake.add(chest, 0.18F, 5);
			}
			return;
		}
		if (phase <= 0.0F) {
			// 关闭：边界往回收
			SkillFxEngine.add(SkillFxLibrary.ring(center, UP).life(9).radius(radius, 0.4F)
					.thickness(0.12F, 0.06F).alpha(0.50F, 0.0F).color(main)
					.turbulence(0.4F).spin(-1.9F).build());
			SkillFxLibrary.flash(chest, radius * 0.5F, 0.3F, 5, dim, 0.25F);
			if (SkillFxLibrary.near(ev)) {
				SpatialWarpFx.trigger(0.10F, 4);
			}
			return;
		}
		// 持续状态：只留极淡的一圈矢量边界 + 一层几乎看不见的球壳；不抢镜、不刷屏。
		float spin = (ev.level().getGameTime() & 1L) == 0L ? 1.0F : -1.0F;
		SkillFxEngine.add(SkillFxLibrary.ring(center, UP).life(8).radius(radius * 0.985F, radius * 0.93F)
				.thickness(0.055F, 0.012F).alpha(0.22F, 0.0F).color(main)
				.turbulence(0.5F).spin(spin).build());
		SkillFxEngine.add(SkillFxLibrary.ring(center.add(0.0, 0.02, 0.0), UP).life(7)
				.radius(radius * 0.52F, radius * 0.58F).thickness(0.028F, 0.008F).alpha(0.14F, 0.0F)
				.color(dim).spin(-spin * 0.8F).build());
		SkillFxEngine.add(new SphereShellFx(VfxTextures.RING, ground.x, ground.y + 1.15D, ground.z, 6,
				radius * 0.70F, radius * 0.78F, 0.06F,
				reflection ? 0.24F : 0.26F, reflection ? 0.20F : 0.12F, reflection ? 0.19F : 0.11F));
	}

	// ==================================================================
	// 反射 / 偏转触发（一次折射环）
	// ==================================================================

	/**
	 * 一次反射（反射场反弹伤害 / 投射物，或偏移场把投射物折走）：
	 * 在触发点炸开一枚「折射环」—— 世界里的两层细环 + 星芒 + 一条回弹光带，
	 * 再加一层屏幕径向折射（AC 的 DISTORTION_RING 观感）。
	 */
	private static void reflect(SkillFxLibrary.Ev ev, SkillFxPayload payload) {
		Vec3 at = ev.at();
		Vec3 dir = ev.dir();
		float power = Math.max(1.0F, ev.power());
		float scale = Mth.clamp(0.80F + (float) Math.sqrt(power) / 16.0F, 0.85F, 1.45F);
		SkillFxEngine.add(SkillFxLibrary.ring(at, dir).facingCamera().life(8)
				.radius(0.15F, 1.65F * scale).thickness(0.14F, 0.02F).alpha(0.92F, 0.0F)
				.color(WHITE).turbulence(0.35F).spin(2.6F).build());
		final float innerScale = scale;
		SkillFxEngine.add(new ScheduledFx(at.x, at.y, at.z, 1, () ->
				SkillFxLibrary.ring(at, dir).facingCamera().life(8).radius(1.25F * innerScale, 0.12F)
						.thickness(0.06F, 0.015F).alpha(0.78F, 0.0F).color(ACCENT).spin(-3.2F).build()));
		SkillFxLibrary.flash(at, 0.35F, 1.9F * scale, 5, WHITE, 0.75F);
		SkillFxLibrary.streak(VfxTextures.STREAK, at.subtract(dir.scale(1.9F * scale)),
				at.add(dir.scale(0.7F)), 0.02F, 0.13F * scale, ACCENT, WHITE, 0.85F, 5, dir.scale(0.35));
		SkillFxLibrary.sparks(ev, at, dir, 6, 0.42);
		SkillFxLibrary.glow(at, 0.3F, 1.4F * scale, 4, 6, ACCENT, 0.45F, 0.0F);
		if (SkillFxLibrary.near(ev)) {
			SpatialWarpFx.trigger(Mth.clamp(0.16F + 0.04F * scale, 0.16F, 0.30F), 5);
			CameraShake.add(at, 0.16F, 4);
			ScreenFlash.trigger(WHITE, 0.055F, 2);
		}
	}

	// ==================================================================
	// 等离子体：发射（PLASMA_SHOT）与落点爆炸（PLASMA_BOOM）
	// ==================================================================

	/** 与 PlasmaStrike.focusOf 同一公式：水平视线前 4 格、脚下上方 11 格。 */
	private static Vec3 plasmaFocus(SkillFxLibrary.Ev ev) {
		Vec3 fwd = ev.dir();
		Vec3 flat = new Vec3(fwd.x, 0.0D, fwd.z);
		if (flat.lengthSqr() < 1.0E-6D) {
			flat = new Vec3(0.0D, 0.0D, 1.0D);
		}
		flat = flat.normalize();
		return ev.at().add(flat.scale(4.0D)).add(0.0D, 11.0D, 0.0D);
	}

	private static void plasmaShot(SkillFxLibrary.Ev ev, SkillFxPayload payload) {
		Vec3 start = ev.at();
		Vec3 target = new Vec3(payload.dx(), payload.dy(), payload.dz());
		int travel = Math.max(1, ev.windup());
		SkillFxEngine.add(new PlasmaShotFx(start, target, travel));
		// 起点：推出环 + 爆闪（核心离手的瞬间）
		SkillFxEngine.add(SkillFxLibrary.ring(start, ev.dir()).facingCamera().life(9)
				.radius(0.5F, 3.4F).thickness(0.40F, 0.03F).alpha(0.85F, 0.0F)
				.color(WHITE).turbulence(0.45F).spin(2.2F).build());
		SkillFxEngine.add(SkillFxLibrary.ring(start, ev.dir()).facingCamera().life(8)
				.radius(0.2F, 2.0F).thickness(0.10F, 0.02F).alpha(0.75F, 0.0F)
				.color(ICE).spin(-3.0F).build());
		SkillFxLibrary.glow(start, 1.0F, 5.0F, 5, 8, ICE, 0.60F, 0.0F);
		SkillFxLibrary.flash(start, 1.0F, 6.0F, 6, WHITE, 0.80F);
		// 轨迹：一根从起点连到落点的冰蓝光带（外紫蓝 + 内白热两层），飞多久亮多久
		SkillFxEngine.add(RibbonFx.segment(VfxTextures.STREAK, true,
				start.x, start.y, start.z, target.x, target.y, target.z)
				.width(0.16F, 0.34F)
				.tailColor(VIOLET[0], VIOLET[1], VIOLET[2])
				.headColor(WHITE[0], WHITE[1], WHITE[2])
				.alpha(0.72F, 0.0F).life(travel + 2).build());
		SkillFxEngine.add(RibbonFx.segment(VfxTextures.STREAK, true,
				start.x, start.y, start.z, target.x, target.y, target.z)
				.width(0.05F, 0.12F)
				.tailColor(ICE[0], ICE[1], ICE[2])
				.headColor(WHITE[0], WHITE[1], WHITE[2])
				.alpha(0.90F, 0.0F).life(travel + 1).build());
		// 沿途几道小电弧
		RandomSource rng = ev.rng();
		for (int i = 0; i < 5; i++) {
			double t = (i + 1) / 6.0D;
			final Vec3 at = start.add(target.subtract(start).scale(t));
			final Vec3 jitter = new Vec3((rng.nextDouble() - 0.5D) * 2.0D,
					(rng.nextDouble() - 0.5D) * 1.6D, (rng.nextDouble() - 0.5D) * 2.0D);
			final int delay = Math.max(1, (int) Math.round(travel * t));
			SkillFxEngine.add(new ScheduledFx(at.x, at.y, at.z, delay, () ->
					new BoltFx(VfxTextures.STREAK, true, at.x, at.y, at.z,
							at.x + jitter.x, at.y + jitter.y, at.z + jitter.z,
							4, 8, 0.07F, 0.30F, ICE, 0.8F, 0.0F)));
		}
		if (SkillFxLibrary.near(ev)) {
			ScreenBloomFx.trigger(0.08F, 5);
			CameraShake.add(start, 0.25F, 6);
		}
	}

	/** 等离子体落点爆炸：中心是目标点（不是施术者）；半径取事件带的 EXPLOSION_RADIUS。 */
	private static void plasmaBoom(SkillFxLibrary.Ev ev, SkillFxPayload payload) {
		Vec3 center = ev.at();
		float radius = Math.max(5.0F, ev.radius());
		RandomSource rng = ev.rng();
		Vec3 ground = ev.ground(center);
		SkillFxEngine.add(new QuadFx(VfxTextures.PLASMA_CORE, true, center.x, center.y, center.z, 14)
				.size(1.8F, radius * 2.1F, 8).roll(0.0F, 2.0F).color(ICE, WHITE).alpha(0.0F, 0.92F).fadeIn(1));
		SkillFxEngine.add(new QuadFx(VfxTextures.PLASMA_CORE, true, center.x, center.y, center.z, 10)
				.size(0.8F, radius * 1.05F, 4).roll(1.0F, 3.2F).color(VIOLET, ICE).alpha(0.0F, 0.62F).fadeIn(1));
		SkillFxLibrary.glow(center, 1.6F, radius * 1.7F, 8, 12, ICE, 0.55F, 0.0F);
		SkillFxLibrary.flash(center, 1.2F, Math.min(8.0F, radius * 1.25F), 7, WHITE, 0.66F);
		SkillFxEngine.add(SkillFxLibrary.ring(ground.add(0.0, 0.06, 0.0), UP).life(13)
				.radius(0.8F, radius * 1.2F).thickness(1.2F, 0.08F).alpha(1.0F, 0.0F)
				.color(WHITE).turbulence(0.5F).spin(1.6F).build());
		SkillFxEngine.add(new ScheduledFx(center.x, center.y, center.z, 1, () ->
				SkillFxLibrary.ring(ground.add(0.0, 0.08, 0.0), UP).life(14)
						.radius(0.5F, radius * 1.1F).thickness(0.6F, 0.05F).alpha(0.9F, 0.0F)
						.color(ICE).turbulence(0.7F).spin(-1.4F).build()));
		SkillFxEngine.add(new ScheduledFx(center.x, center.y, center.z, 2, () ->
				SkillFxLibrary.ring(center, UP).facingCamera().life(13)
						.radius(1.0F, radius * 1.0F).thickness(0.35F, 0.03F).alpha(0.8F, 0.0F)
						.color(VIOLET).turbulence(0.6F).spin(2.0F).build()));
		for (int i = 0; i < 12; i++) {
			double a = rng.nextDouble() * Mth.TWO_PI;
			double lift = (rng.nextDouble() - 0.3) * 1.2;
			Vec3 out = new Vec3(Math.cos(a), lift, Math.sin(a)).normalize();
			Vec3 end = center.add(out.scale(radius * (0.45 + rng.nextDouble() * 0.55)));
			SkillFxEngine.add(new BoltFx(VfxTextures.STREAK, true, center.x, center.y, center.z,
					end.x, end.y, end.z, 6 + rng.nextInt(4), 10, 0.10F, 0.42F,
					i % 2 == 0 ? ICE : WHITE, 0.9F, 0.0F));
		}
		SkillFxLibrary.crack(ev, center, radius * 1.25F);
		SkillFxLibrary.dustWall(ev, ground, radius * 0.95F, 26);
		SkillFxLibrary.shards(ev, center.add(0.0, -0.3, 0.0), 24, 0.46);
		SkillFxLibrary.smokeBurst(ev, center, 6);
		SkillFxLibrary.motes(ev, center, 18, radius * 0.6, new Vec3(0.0, 0.10, 0.0), 0.16, 0.7F);
		if (SkillFxLibrary.near(ev)) {
			CameraShake.add(center, 1.5F, 20);
			ScreenHitFrameFx.trigger(0.62F, 4);
			ScreenImpactFx.trigger(0.38F, 4);
			ScreenFlash.trigger(ICE, 0.22F, 4);
			ScreenBloomFx.trigger(0.36F, 14);
			ScreenGradeFx.trigger(0.22F, 14, 0.42F, 0.58F, 1.0F, 0.65F);
		}
	}
}
