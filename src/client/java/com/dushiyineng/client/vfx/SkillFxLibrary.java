package com.dushiyineng.client.vfx;

import com.dushiyineng.Dushiyineng;
import com.dushiyineng.client.particle.DshParticlesClient;
import com.dushiyineng.client.particle.DustMoteParticle;
import com.dushiyineng.client.particle.EmberParticle;
import com.dushiyineng.client.particle.StoneShardParticle;
import com.dushiyineng.combat.SkillFx;
import com.dushiyineng.combat.WeaponStyle;
import com.dushiyineng.client.config.DshClientConfig;
import com.dushiyineng.core.DshParticles;
import com.dushiyineng.net.DshNetworking.SkillFxPayload;
import net.fabricmc.fabric.api.client.particle.v1.FabricSpriteProvider;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.ParticleStatus;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

/**
 * 技能配方：每种事件长什么样。这是"每个技能有自己的样子"唯一的落点。
 *
 * <p>结构是"家族通用 + 技能加料"：先按 {@code style}（蛮力/硬化/基础）画出这一族共有的部分 ——
 * 冲击环、爆闪、火星、扬尘，再对有专属配方的技能叠上它自己的东西：
 * 冲拳多一条拳风，震地多一片地裂，震荡多一层球形冲击罩，不坏多三面脱手飞出的甲片。
 * 没有专属配方的技能自动落到家族通用，不会没有特效。
 *
 * <p>所有时间单位是 tick，长度单位是格。规模随事件带的伤害量缩放（{@code scale}）：
 * 同样是命中，12 点伤害的冲拳和 60 点伤害的裂山不是一个动静。
 */
final class SkillFxLibrary {
	private static final Vec3 UP = new Vec3(0.0, 1.0, 0.0);
	/** 裂纹的暗色。 */
	private static final float[] DARK = {0.07F, 0.06F, 0.05F};

	/** 蛮力：白热核心、赤橙强调、土黄尘、暖金气流线。 */
	private static final float[] BRUTE_CORE = {1.00F, 0.96F, 0.88F};
	private static final float[] BRUTE_ACCENT = {1.00F, 0.52F, 0.16F};
	private static final float[] BRUTE_DUST = {0.60F, 0.54F, 0.46F};
	private static final float[] BRUTE_LINE = {1.00F, 0.70F, 0.34F};

	/** 硬化：象牙白核心、鎏金强调、石灰、淡金。 */
	private static final float[] STONE_CORE = {1.00F, 0.98F, 0.90F};
	private static final float[] STONE_ACCENT = {1.00F, 0.80F, 0.38F};
	private static final float[] STONE_DUST = {0.58F, 0.58F, 0.62F};
	private static final float[] STONE_LINE = {1.00F, 0.88F, 0.56F};

	/** 基础招式：白核心、冷白强调。 */
	private static final float[] BASIC_CORE = {1.00F, 1.00F, 1.00F};
	private static final float[] BASIC_ACCENT = {0.62F, 0.78F, 1.00F};
	private static final float[] BASIC_DUST = {0.62F, 0.62F, 0.64F};
	private static final float[] BASIC_LINE = {0.86F, 0.93F, 1.00F};

	/** 电流：冷白核心、电蓝强调、灰白尘、冰蓝线。 */
	private static final float[] ELECTRIC_CORE = {0.90F, 0.97F, 1.00F};
	private static final float[] ELECTRIC_ACCENT = {0.42F, 0.76F, 1.00F};
	private static final float[] ELECTRIC_DUST = {0.55F, 0.60F, 0.68F};
	private static final float[] ELECTRIC_LINE = {0.70F, 0.90F, 1.00F};

	/** 气流：近白核心、青绿强调、淡灰尘、浅青线。 */
	private static final float[] GALE_CORE = {0.96F, 1.00F, 1.00F};
	private static final float[] GALE_ACCENT = {0.50F, 0.92F, 0.84F};
	private static final float[] GALE_DUST = {0.62F, 0.66F, 0.64F};
	private static final float[] GALE_LINE = {0.78F, 1.00F, 0.94F};

	/** 极速：冷白核心、青蓝强调、浅灰蓝尘、近白线 —— 时间被拉长时的冷色。 */
	private static final float[] SPEED_CORE = {0.92F, 0.99F, 1.00F};
	private static final float[] SPEED_ACCENT = {0.40F, 0.82F, 1.00F};
	private static final float[] SPEED_DUST = {0.62F, 0.72F, 0.80F};
	private static final float[] SPEED_LINE = {0.80F, 0.95F, 1.00F};

	/** 重力：淡紫核心、深紫强调、冷灰尘、近白紫线。 */
	private static final float[] GRAVITY_CORE = {0.80F, 0.68F, 1.00F};
	private static final float[] GRAVITY_ACCENT = {0.52F, 0.32F, 0.92F};
	private static final float[] GRAVITY_DUST = {0.40F, 0.38F, 0.48F};
	private static final float[] GRAVITY_LINE = {0.86F, 0.78F, 1.00F};

	/** 共振：近白核心、紫罗兰强调、冷灰尘、浅紫线 —— 比重力更亮、更"薄"。 */
	private static final float[] SONIC_CORE = {0.94F, 0.90F, 1.00F};
	private static final float[] SONIC_ACCENT = {0.66F, 0.42F, 1.00F};
	private static final float[] SONIC_DUST = {0.52F, 0.50F, 0.60F};
	private static final float[] SONIC_LINE = {0.86F, 0.80F, 1.00F};

	/** 暗影：暗紫核心、靛黑强调、冷灰尘、近白紫线 —— 暗的用黑烟，亮的用加法环。 */
	private static final float[] SHADOW_CORE = {0.58F, 0.46F, 0.78F};
	private static final float[] SHADOW_ACCENT = {0.40F, 0.26F, 0.70F};
	private static final float[] SHADOW_DUST = {0.22F, 0.20F, 0.28F};
	private static final float[] SHADOW_LINE = {0.74F, 0.62F, 1.00F};

	/** 空间：近白玻璃核心、青色强调、冷灰尘、近白线 —— 干净、锐利、像碎玻璃。 */
	private static final float[] SPATIAL_CORE = {0.92F, 0.99F, 1.00F};
	private static final float[] SPATIAL_ACCENT = {0.55F, 0.85F, 1.00F};
	private static final float[] SPATIAL_DUST = {0.62F, 0.72F, 0.80F};
	private static final float[] SPATIAL_LINE = {0.90F, 1.00F, 1.00F};
	/** 矢量：白热核心、赤红强调、暖灰尘、浅桃线 —— 像被撞开空气的动能冲击。 */
	private static final float[] VECTOR_CORE = {1.00F, 0.94F, 0.89F};
	private static final float[] VECTOR_ACCENT = {1.00F, 0.38F, 0.30F};
	private static final float[] VECTOR_DUST = {0.56F, 0.44F, 0.42F};
	private static final float[] VECTOR_LINE = {1.00F, 0.72F, 0.62F};
	/** 原子崩坏：电子黄绿核心、酸绿强调、冷灰尘、亮绿线 —— 高能电子束。 */
	private static final float[] MELTDOWNER_CORE = {0.94F, 1.00F, 0.80F};
	private static final float[] MELTDOWNER_ACCENT = {0.54F, 0.96F, 0.30F};
	private static final float[] MELTDOWNER_DUST = {0.48F, 0.58F, 0.42F};
	private static final float[] MELTDOWNER_LINE = {0.82F, 1.00F, 0.56F};
	/** 未元物质：粉白核心、品红强调、紫灰尘、亮粉线 —— 不属于此世的物质。 */
	private static final float[] DARKMATTER_CORE = {1.00F, 0.88F, 0.98F};
	private static final float[] DARKMATTER_ACCENT = {0.92F, 0.28F, 0.72F};
	private static final float[] DARKMATTER_DUST = {0.42F, 0.32F, 0.44F};
	private static final float[] DARKMATTER_LINE = {1.00F, 0.68F, 0.90F};
	/** 心理掌握：冷白核心、长春花蓝强调、蓝灰尘、淡紫蓝线 —— 安静但不容置疑。 */
	private static final float[] MENTALOUT_CORE = {0.94F, 0.96F, 1.00F};
	private static final float[] MENTALOUT_ACCENT = {0.50F, 0.66F, 1.00F};
	private static final float[] MENTALOUT_DUST = {0.46F, 0.49F, 0.62F};
	private static final float[] MENTALOUT_LINE = {0.78F, 0.86F, 1.00F};
	/** 暗紫残影用的颜色（玩家模型着色器乘色）。 */
	private static final int SHADOW_GHOST_TINT = 0x8C72C8;

	private static final ResourceLocation JAB = id("brute_jab");
	private static final ResourceLocation QUAKE = id("brute_quake");
	private static final ResourceLocation SHOCK = id("harden_shock");
	private static final ResourceLocation GUARD = id("harden_guard");
	private static final ResourceLocation BASIC = id("basic_strike");
	private static final ResourceLocation FLIP = id("basic_flip");
	private static final ResourceLocation HEAVY = id("heavy_strike");
	private static final ResourceLocation COMBO = id("combo");
	private static final ResourceLocation SHOULDER = id("brute_shoulder");
	private static final ResourceLocation SLAM = id("brute_slam");
	private static final ResourceLocation RIFT = id("brute_rift");
	private static final ResourceLocation SAVAGE = id("brute_savage");
	private static final ResourceLocation BODY = id("harden_body");
	private static final ResourceLocation BONE = id("harden_bone");
	private static final ResourceLocation BREAK = id("harden_break");
	private static final ResourceLocation SKIN = id("harden_skin");
	private static final ResourceLocation E_ARC = id("electric_arc");
	private static final ResourceLocation E_LANCE = id("electric_lance");
	private static final ResourceLocation E_CHAIN = id("electric_chain");
	private static final ResourceLocation E_CAGE = id("electric_cage");
	private static final ResourceLocation E_FIELD = id("electric_field");
	private static final ResourceLocation E_STORM = id("electric_storm");
	private static final ResourceLocation G_SLASH = id("gale_slash");
	private static final ResourceLocation G_WALL = id("gale_wall");
	private static final ResourceLocation G_FLURRY = id("gale_flurry");
	private static final ResourceLocation G_STEP = id("gale_step");
	private static final ResourceLocation G_BIND = id("gale_bind");
	private static final ResourceLocation G_VACUUM = id("gale_vacuum");
	private static final ResourceLocation S_DASH = id("speedster_dash");
	private static final ResourceLocation S_FLURRY = id("speedster_flurry");
	private static final ResourceLocation S_STOP = id("speedster_stop");
	private static final ResourceLocation S_DODGE = id("speedster_dodge");
	private static final ResourceLocation G_WELL = id("gravity_well");
	private static final ResourceLocation G_HAMMER = id("gravity_hammer");
	private static final ResourceLocation G_ANTI = id("anti_gravity");
	private static final ResourceLocation G_CRUSH = id("gravity_crush");
	private static final ResourceLocation G_EVENT = id("event_horizon");
	private static final ResourceLocation S_LANCE = id("sonic_lance");
	private static final ResourceLocation S_ECHO = id("echo_step");
	private static final ResourceLocation S_MARK = id("resonance_mark");
	private static final ResourceLocation S_BURST = id("resonance_burst");
	private static final ResourceLocation U_STEP = id("shadow_step");
	private static final ResourceLocation U_BIND = id("shadow_bind");
	private static final ResourceLocation U_BLADES = id("shadow_blades");
	private static final ResourceLocation U_CLOAK = id("night_cloak");
	private static final ResourceLocation U_DOMAIN = id("shadow_domain");
	private static final ResourceLocation SP_CUT = id("space_cut");
	private static final ResourceLocation SP_SWAP = id("blink_swap");
	private static final ResourceLocation SP_LOCK = id("space_lock");
	private static final ResourceLocation SP_DOMAIN = id("spatial_domain");

	private SkillFxLibrary() {
	}

	static void play(ClientLevel level, SkillFxPayload payload, LocalPlayer local) {
		Entity caster = level.getEntity(payload.entityId());
		Vec3 dir = new Vec3(payload.dx(), payload.dy(), payload.dz());
		dir = dir.lengthSqr() < 1.0E-8 ? new Vec3(0.0, 0.0, 1.0) : dir.normalize();
		boolean self = local != null && local.getId() == payload.entityId();
		// 命中事件里"施法者胸口"要单独算：电弧是从施法者身上连到目标身上的
		Vec3 casterAt = caster != null
				? caster.getEyePosition().add(0.0, -0.25, 0.0)
				: new Vec3(payload.x(), payload.y(), payload.z());
		Ev ev = new Ev(level, new Vec3(payload.x(), payload.y(), payload.z()), dir,
				caster != null ? caster.getEyeHeight() : 1.62F, palette(payload.style()),
				// 平方根缩放：伤害翻四倍，动静大约翻一倍
				Mth.clamp(0.70F + Mth.sqrt(payload.power()) / 7.5F, 0.85F, 2.40F),
				payload.radius(), payload.windup(), WeaponStyle.byOrdinal(VfxLab.weapon(payload.weapon())),
				payload.style() == SkillFx.ELECTRIC.ordinal()
						|| payload.style() == SkillFx.MELTDOWNER.ordinal(), casterAt, self,
				self && Minecraft.getInstance().options.getCameraType().isFirstPerson(),
				level.random, payload.power());

		switch (payload.kind()) {
			case SkillFxPayload.CAST -> cast(ev, payload.skill());
			case SkillFxPayload.STRIKE -> strike(ev, payload.skill());
			case SkillFxPayload.BURST -> burst(ev, payload.skill());
			case SkillFxPayload.HIT -> hit(ev, payload.skill());
			case SkillFxPayload.CRATER -> crater(ev);
			case SkillFxPayload.BLINK -> blink(ev, payload.skill());
			case SkillFxPayload.STOP -> timeStop(ev, payload.power());
			case SkillFxPayload.FIELD -> gravityField(ev, payload.skill(), payload.power());
			case SkillFxPayload.MARK -> sonicMark(ev, payload.power());
			case SkillFxPayload.SWAP -> swap(ev, payload);
			default -> {
			}
		}
		signature(ev, payload.skill(), payload.kind());
		signatureScreen(ev, payload.skill(), payload.kind());
		addFamilySprite(ev, payload);
		impactParticles(level, payload, ev);
		screenFor(ev, payload);
	}

	/**
	 * 命中点的"实体粒子层"：血滴、碎片、能量点、烟团。
	 *
	 * <p>技能特效引擎画的是加法发光的环/带/光；这些原版管线粒子负责实心、受光、
	 * 会落地的那一层。两者叠起来，命中点才有"实体打中"和"能量爆发"两种质感。
	 */
	private static void impactParticles(ClientLevel level, SkillFxPayload payload, Ev ev) {
		int kind = payload.kind();
		if (kind != SkillFxPayload.HIT && kind != SkillFxPayload.BURST) {
			return;
		}
		Vec3 at = kind == SkillFxPayload.HIT
				? ev.at()
				: ev.chest().add(ev.dir().scale(1.1F * ev.scale()));
		RandomSource rng = ev.rng();
		int style = payload.style();
		boolean burst = kind == SkillFxPayload.BURST;

		// 格挡火花是最容易在团战里糊屏的一层，给玩家一个关掉的开关。
		if (GUARD.equals(payload.skill())) {
			if (!com.dushiyineng.client.config.DshClientConfig.guardSpark()) {
				return;
			}
			for (int i = 0; i < 10; i++) {
				spawn(level, DshParticles.GUARD_SPARK, at, 0.30, ev.dir(), 0.30, 0.18, rng, burst);
			}
			return;
		}

		if (style == SkillFx.BRUTE.ordinal() || style == SkillFx.STONE.ordinal()) {
			for (int i = 0; i < 7; i++) {
				spawn(level, DshParticles.BLOOD_DROP, at, 0.22, ev.dir(), 0.22, 0.14, rng, burst);
			}
			for (int i = 0; i < 4; i++) {
				spawn(level, DshParticles.SMOKE_PUFF, at, 0.32, ev.dir(), 0.05, 0.08, rng, burst);
			}
			for (int i = 0; i < 5; i++) {
				spawn(level, DshParticles.IMPACT_SPARK, at, 0.18, ev.dir(), 0.34, 0.20, rng, burst);
			}
		} else if (style == SkillFx.ELECTRIC.ordinal()) {
			for (int i = 0; i < 7; i++) {
				spawn(level, DshParticles.CURSE_MOTE_CYAN, at, 0.28, ev.dir(), 0.20, 0.16, rng, burst);
			}
			for (int i = 0; i < 4; i++) {
				spawn(level, DshParticles.IMPACT_SPARK, at, 0.20, ev.dir(), 0.40, 0.22, rng, burst);
			}
			for (int i = 0; i < 2; i++) {
				spawn(level, DshParticles.SMOKE_PUFF, at, 0.26, ev.dir(), 0.04, 0.06, rng, burst);
			}
		} else if (style == SkillFx.GALE.ordinal()) {
			for (int i = 0; i < 5; i++) {
				spawn(level, DshParticles.CURSE_MOTE_CYAN, at, 0.34, ev.dir(), 0.16, 0.12, rng, burst);
			}
			for (int i = 0; i < 5; i++) {
				spawn(level, DshParticles.SMOKE_PUFF, at, 0.38, ev.dir(), 0.06, 0.10, rng, burst);
			}
			for (int i = 0; i < 2; i++) {
				spawn(level, DshParticles.IMPACT_SPARK, at, 0.22, ev.dir(), 0.30, 0.16, rng, burst);
			}
		} else if (style == SkillFx.SPEED.ordinal()) {
			for (int i = 0; i < 6; i++) {
				spawn(level, DshParticles.IMPACT_SPARK, at, 0.22, ev.dir(), 0.50, 0.18, rng, burst);
			}
			for (int i = 0; i < 2; i++) {
				spawn(level, DshParticles.SMOKE_PUFF, at, 0.24, ev.dir(), 0.04, 0.06, rng, burst);
			}
		} else if (style == SkillFx.GRAVITY.ordinal()) {
			for (int i = 0; i < 8; i++) {
				spawn(level, DshParticles.CURSE_MOTE_VIOLET, at, 0.34, ev.dir(), 0.12, -0.02, rng, burst);
			}
			for (int i = 0; i < 3; i++) {
				spawn(level, DshParticles.SMOKE_PUFF, at, 0.30, ev.dir(), 0.04, 0.04, rng, burst);
			}
		} else if (style == SkillFx.SONIC.ordinal()) {
			for (int i = 0; i < 6; i++) {
				spawn(level, DshParticles.CURSE_MOTE_CYAN, at, 0.30, ev.dir(), 0.22, 0.14, rng, burst);
			}
			for (int i = 0; i < 3; i++) {
				spawn(level, DshParticles.IMPACT_SPARK, at, 0.18, ev.dir(), 0.38, 0.16, rng, burst);
			}
		} else if (style == SkillFx.SHADOW.ordinal()) {
			for (int i = 0; i < 8; i++) {
				spawn(level, DshParticles.CURSE_MOTE_DARK, at, 0.34, ev.dir(), 0.10, 0.10, rng, burst);
			}
			for (int i = 0; i < 3; i++) {
				spawn(level, DshParticles.SMOKE_PUFF, at, 0.32, ev.dir(), 0.04, 0.08, rng, burst);
			}
		} else if (style == SkillFx.SPATIAL.ordinal()) {
			for (int i = 0; i < 7; i++) {
				spawn(level, DshParticles.GLASS_SHARD, at, 0.26, ev.dir(), 0.26, 0.16, rng, burst);
			}
			for (int i = 0; i < 4; i++) {
				spawn(level, DshParticles.CURSE_MOTE_CYAN, at, 0.28, ev.dir(), 0.16, 0.12, rng, burst);
			}
		} else if (style == SkillFx.VECTOR.ordinal()) {
			for (int i = 0; i < 6; i++) {
				spawn(level, DshParticles.IMPACT_SPARK, at, 0.24, ev.dir(), 0.52, 0.20, rng, burst);
			}
			for (int i = 0; i < 4; i++) {
				spawn(level, DshParticles.SMOKE_PUFF, at, 0.34, ev.dir(), 0.08, 0.10, rng, burst);
			}
			for (int i = 0; i < 3; i++) {
				spawn(level, DshParticles.EMBER, at, 0.20, ev.dir(), 0.32, 0.18, rng, burst);
			}
		} else if (style == SkillFx.MELTDOWNER.ordinal()) {
			for (int i = 0; i < 6; i++) {
				spawn(level, DshParticles.CURSE_MOTE_CYAN, at, 0.26, ev.dir(), 0.28, 0.16, rng, burst);
			}
			for (int i = 0; i < 5; i++) {
				spawn(level, DshParticles.IMPACT_SPARK, at, 0.20, ev.dir(), 0.44, 0.20, rng, burst);
			}
			for (int i = 0; i < 2; i++) {
				spawn(level, DshParticles.SMOKE_PUFF, at, 0.26, ev.dir(), 0.05, 0.06, rng, burst);
			}
		} else if (style == SkillFx.DARKMATTER.ordinal()) {
			for (int i = 0; i < 7; i++) {
				spawn(level, DshParticles.CURSE_MOTE_VIOLET, at, 0.30, ev.dir(), 0.16, 0.12, rng, burst);
			}
			for (int i = 0; i < 4; i++) {
				spawn(level, DshParticles.IMPACT_SPARK, at, 0.18, ev.dir(), 0.36, 0.16, rng, burst);
			}
			for (int i = 0; i < 2; i++) {
				spawn(level, DshParticles.SMOKE_PUFF, at, 0.26, ev.dir(), 0.04, 0.08, rng, burst);
			}
		} else if (style == SkillFx.MENTALOUT.ordinal()) {
			for (int i = 0; i < 6; i++) {
				spawn(level, DshParticles.CURSE_MOTE_CYAN, at, 0.30, ev.dir(), 0.18, 0.10, rng, burst);
			}
			for (int i = 0; i < 4; i++) {
				spawn(level, DshParticles.IMPACT_SPARK, at, 0.18, ev.dir(), 0.30, 0.14, rng, burst);
			}
			for (int i = 0; i < 2; i++) {
				spawn(level, DshParticles.SMOKE_PUFF, at, 0.28, ev.dir(), 0.04, 0.06, rng, burst);
			}
		} else {
			for (int i = 0; i < 4; i++) {
				spawn(level, DshParticles.IMPACT_SPARK, at, 0.20, ev.dir(), 0.30, 0.16, rng, burst);
			}
			for (int i = 0; i < 2; i++) {
				spawn(level, DshParticles.SMOKE_PUFF, at, 0.26, ev.dir(), 0.04, 0.06, rng, burst);
			}
		}
	}

	private static void spawn(ClientLevel level, net.minecraft.core.particles.SimpleParticleType type,
			Vec3 at, double spread, Vec3 dir, double speed, double lift, RandomSource rng, boolean burst) {
		double rx = (rng.nextDouble() - 0.5) * 2.0 * spread;
		double ry = (rng.nextDouble() - 0.5) * 2.0 * spread;
		double rz = (rng.nextDouble() - 0.5) * 2.0 * spread;
		Vec3 d = burst
				? new Vec3(rng.nextDouble() - 0.5, 0.35, rng.nextDouble() - 0.5).normalize()
				: dir;
		double vx = d.x * speed + (rng.nextDouble() - 0.5) * speed;
		double vy = lift * (0.4 + rng.nextDouble()) + d.y * speed * 0.3;
		double vz = d.z * speed + (rng.nextDouble() - 0.5) * speed;
		level.addParticle(type, at.x + rx, at.y + ry, at.z + rz, vx, vy, vz);
	}

	private static void screenFor(Ev ev, SkillFxPayload payload) {
		if (!near(ev)) {
			return;
		}
		ResourceLocation skill = payload.skill();
		int kind = payload.kind();
		String path = skill.getPath();
		if (path.startsWith("speedster_") && (kind == SkillFxPayload.CAST
				|| kind == SkillFxPayload.BURST || kind == SkillFxPayload.STOP)) {
			SpatialWarpFx.trigger(0.10F + 0.05F * ev.scale(), kind == SkillFxPayload.STOP ? 6 : 4);
			if (kind == SkillFxPayload.STOP) {
				ScreenGradeFx.trigger(0.20F + 0.06F * ev.scale(), 7, 0.62F, 0.82F, 1.00F, 0.65F);
			}
			return;
		}
		if (kind != SkillFxPayload.CAST) {
			return;
		}
		// 起手也要有环境级反馈：不是每个技能都等到打中才让画面发生变化。
		if (U_DOMAIN.equals(skill) || U_CLOAK.equals(skill)) {
			ScreenGradeFx.trigger(0.16F + 0.04F * ev.scale(), 9, 0.34F, 0.14F, 0.58F, 0.82F);
			ScreenBloomFx.trigger(0.14F + 0.04F * ev.scale(), 6);
		} else if (path.startsWith("electric_")) {
			ScreenGlitchFx.trigger(0.08F + 0.03F * ev.scale(), 4);
		} else if (path.startsWith("gale_")) {
			SpatialWarpFx.trigger(0.06F + 0.03F * ev.scale(), 4);
		} else if (path.startsWith("space_") || SP_DOMAIN.equals(skill)) {
			SpatialWarpFx.trigger(0.09F + 0.04F * ev.scale(), 4);
		} else if (path.startsWith("gravity_") || G_EVENT.equals(skill)) {
			ScreenGradeFx.trigger(0.14F + 0.04F * ev.scale(), 7, 0.36F, 0.12F, 0.68F, 0.78F);
		}
	}

	/**
	 * 每个技能都有的“签名印记”：由技能 id 的稳定 hash 决定符文纹理、辐条数、
	 * 旋转相位与延迟回声。它不是替代原有的逐技能配方，而是在那之上补一层
	 * 可复用的个人识别度，避免大量技能只靠同一套家族特效区分。
	 */
	private static void signature(Ev ev, ResourceLocation skill, int kind) {
		if (kind != SkillFxPayload.CAST && kind != SkillFxPayload.STRIKE
				&& kind != SkillFxPayload.BURST && kind != SkillFxPayload.HIT
				&& kind != SkillFxPayload.FIELD) {
			return;
		}
		int hash = skill.getPath().hashCode();
		int variant = Math.floorMod(hash, 4);
		int spokes = 4 + Math.floorMod(hash >>> 7, 8);
		float phase = Math.floorMod(hash >>> 3, 6283) / 1000.0F;
		float scale = ev.scale();
		float power = Mth.clamp(0.45F + ev.power() * 0.045F, 0.50F, 1.70F);
		boolean ground = kind == SkillFxPayload.CAST || kind == SkillFxPayload.BURST
				|| kind == SkillFxPayload.FIELD;
		Vec3 center;
		float radius;
		int life;
		if (kind == SkillFxPayload.CAST) {
			center = ev.at();
			radius = (1.10F + spokes * 0.055F) * scale;
			life = Math.max(7, ev.windup() + 3);
		} else if (kind == SkillFxPayload.STRIKE) {
			center = ev.chest().add(ev.dir().scale(1.35 * scale));
			radius = (0.75F + spokes * 0.035F) * scale;
			life = 5;
		} else if (kind == SkillFxPayload.BURST) {
			center = ev.at();
			radius = (1.55F + spokes * 0.075F) * scale;
			life = 9;
		} else if (kind == SkillFxPayload.FIELD) {
			center = ev.at();
			radius = (2.0F + spokes * 0.075F) * scale;
			life = 12;
		} else {
			center = ev.at().add(ev.dir().scale(0.08));
			radius = (0.62F + spokes * 0.035F) * scale;
			life = 6;
		}
		ResourceLocation sigil = switch (variant) {
			case 0 -> VfxTextures.SIGIL_A;
			case 1 -> VfxTextures.SIGIL_B;
			case 2 -> VfxTextures.SIGIL_C;
			default -> VfxTextures.SIGIL_D;
		};
		Vec3 seal = ground ? ev.ground(center).add(0.0, 0.035, 0.0) : center;
		QuadFx mark = new QuadFx(sigil, true, seal.x, seal.y, seal.z, life)
				.size(radius * 0.22F, radius, 4)
				.roll(phase, phase + (variant % 2 == 0 ? 0.55F : -0.55F))
				.color(ev.core(), ev.accent())
				.alpha(0.0F, Mth.clamp(0.34F + 0.07F * power, 0.34F, 0.58F));
		if (ground) {
			mark.ground();
		}
		SkillFxEngine.add(mark);

		// 完整同心光环：每个技能用不同的环数/半径/旋向区分。
		// 不用分段扇扫——扇扫会在某一侧留下缺口，视觉上就像“左边的波比右边大”。
		int halos = 1 + Math.floorMod(hash >>> 11, 2);
		for (int i = 0; i < halos; i++) {
			RingFx.Builder halo = ring(center, ground ? UP : ev.dir())
					.life(life - i).radius(radius * (0.70F + i * 0.16F), radius * (1.04F + i * 0.10F))
					.thickness((0.055F - i * 0.012F) * scale, 0.012F * scale)
					.alpha(0.0F, 0.30F + 0.08F * power - i * 0.06F)
					.color(i == 0 ? ev.core() : ev.accent())
					.turbulence(0.0F).spin((i % 2 == 0 ? 0.55F : -0.45F));
			if (!ground) {
				halo.facingCamera();
			}
			SkillFxEngine.add(halo.build());
		}

		// 放射辐条：把签名从“圆环”变成每把武器/技能不同的星形。
		for (int i = 0; i < spokes; i++) {
			double angle = phase + Mth.TWO_PI * i / spokes;
			Vec3 outward = ground
					? new Vec3(Math.cos(angle), 0.0, Math.sin(angle))
					: ev.right().scale(Math.cos(angle)).add(ev.up().scale(Math.sin(angle)));
			Vec3 from = center.add(outward.scale(radius * 0.24));
			Vec3 to = center.add(outward.scale(radius * (0.72 + 0.20 * Math.sin(phase + i))));
			streak(VfxTextures.STREAK, from, to, 0.006F, 0.026F,
					ev.accent(), ev.core(), 0.45F + 0.06F * power, 3, outward.scale(0.015));
		}

		// 两 tick 后的回声：主印记先立住，第二层晚到，时间轴不是“一帧全出”。
		final Vec3 echoCenter = center;
		final Vec3 echoSeal = seal;
		final ResourceLocation echoSigil = sigil;
		final float echoRadius = radius;
		final int echoLife = Math.max(4, life - 2);
		SkillFxEngine.add(new ScheduledFx(center.x, center.y, center.z, 2, () -> {
			QuadFx echo = new QuadFx(echoSigil, true, echoSeal.x, echoSeal.y + 0.005, echoSeal.z, echoLife)
					.size(echoRadius * 0.12F, echoRadius * 0.72F, 3)
					.roll(phase + 0.5F, phase - 0.3F)
					.color(ev.accent(), ev.core())
					.alpha(0.0F, 0.22F);
			if (ground) {
				echo.ground();
			}
			return echo;
		}));
	}

	private static void signatureScreen(Ev ev, ResourceLocation skill, int kind) {
		if (!near(ev) || !DshClientConfig.screenShake()) {
			return;
		}
		if (kind != SkillFxPayload.CAST && kind != SkillFxPayload.STRIKE
				&& kind != SkillFxPayload.BURST && kind != SkillFxPayload.FIELD) {
			return;
		}
		String path = skill.getPath();
		float amount = 0.025F + 0.018F * ev.scale()
				+ (kind == SkillFxPayload.BURST ? 0.02F : 0.0F);
		if (ev.electric()) {
			ScreenGlitchFx.trigger(amount, 3);
		} else if (path.startsWith("space_") || "blink_swap".equals(path)
				|| "spatial_domain".equals(path)) {
			SpatialWarpFx.trigger(amount, 3);
			ScreenGradeFx.trigger(amount * 0.45F, 4, 0.15F, 0.55F, 0.95F, 0.45F);
		} else if (path.startsWith("gale_") || path.startsWith("speedster_")) {
			SpatialWarpFx.trigger(amount * 0.85F, 3);
		} else if (path.startsWith("gravity_") || "anti_gravity".equals(path)
				|| "event_horizon".equals(path)) {
			float[] a = ev.accent();
			ScreenGradeFx.trigger(amount * 0.75F, 5, a[0], a[1], a[2], 0.42F);
		} else if (path.startsWith("shadow_") || "night_cloak".equals(path)
				|| "umbra_bolt".equals(path)) {
			float[] a = ev.accent();
			ScreenGradeFx.trigger(amount * 0.65F, 5, a[0], a[1], a[2], 0.46F);
		} else if (path.startsWith("sonic_") || "resonance_burst".equals(path)
				|| "resonance_mark".equals(path) || "echo_step".equals(path)) {
			ScreenBloomFx.trigger(amount * 0.70F, 4);
			ScreenGlitchFx.trigger(amount * 0.45F, 2);
		} else if (kind == SkillFxPayload.BURST || kind == SkillFxPayload.FIELD) {
			ScreenImpactFx.trigger(amount, 3);
			CameraShake.add(ev.at(), 0.13F + 0.04F * ev.scale(), kind == SkillFxPayload.FIELD ? 8 : 6);
		}
		if (kind == SkillFxPayload.BURST || kind == SkillFxPayload.FIELD) {
			ScreenBloomFx.trigger(amount * 0.55F, 4);
		}
	}

	private static void addFamilySprite(Ev ev, SkillFxPayload payload) {
		int kind = payload.kind();
		if (kind != SkillFxPayload.STRIKE
				&& kind != SkillFxPayload.BURST
				&& kind != SkillFxPayload.HIT
				&& kind != SkillFxPayload.FIELD) {
			return;
		}
		ResourceLocation skill = payload.skill();
		ResourceLocation texture = null;
		if (ev.electric()) {
			texture = VfxTextures.ELECTRIC_SHEET;
		} else if (SP_CUT.equals(skill) || SP_SWAP.equals(skill) || SP_LOCK.equals(skill)
				|| SP_DOMAIN.equals(skill)) {
			texture = VfxTextures.SPACE_SHEET;
		} else if (G_SLASH.equals(skill) || G_WALL.equals(skill) || G_FLURRY.equals(skill)
				|| G_STEP.equals(skill) || G_BIND.equals(skill) || G_VACUUM.equals(skill)) {
			texture = VfxTextures.GALE_SHEET;
		} else if (G_WELL.equals(skill) || G_HAMMER.equals(skill) || G_ANTI.equals(skill)
				|| G_CRUSH.equals(skill) || G_EVENT.equals(skill)) {
			texture = VfxTextures.GRAVITY_SHEET;
		} else if (S_DASH.equals(skill) || S_FLURRY.equals(skill) || S_STOP.equals(skill)
				|| S_DODGE.equals(skill)) {
			texture = VfxTextures.SPEED_SHEET;
		} else if (U_STEP.equals(skill) || U_BIND.equals(skill) || U_BLADES.equals(skill)
				|| U_CLOAK.equals(skill) || U_DOMAIN.equals(skill)) {
			texture = VfxTextures.SHADOW_SHEET;
		} else if (S_LANCE.equals(skill) || S_ECHO.equals(skill) || S_MARK.equals(skill)
				|| S_BURST.equals(skill)) {
			texture = VfxTextures.SONIC_SHEET;
		}
		if (texture == null) {
			return;
		}
		// 屏幕后处理也只给镜头附近的事件，远处别人的战斗不该改变本地画面。
		if (near(ev) && DshClientConfig.screenShake()) {
			if (texture == VfxTextures.SPACE_SHEET) {
				SpatialWarpFx.trigger(0.24F + 0.12F * ev.scale(), 7);
			} else if (texture == VfxTextures.ELECTRIC_SHEET) {
				ScreenGlitchFx.trigger(0.14F + 0.08F * ev.scale(), 5);
			}
			if (kind == SkillFxPayload.FIELD || SP_CUT.equals(skill) || G_EVENT.equals(skill)
					|| G_HAMMER.equals(skill)) {
				ScreenBloomFx.trigger(0.18F + 0.10F * ev.scale(), 8);
			}
			if (texture == VfxTextures.GRAVITY_SHEET) {
				ScreenGradeFx.trigger(0.15F + 0.05F * ev.scale(), 9, 0.35F, 0.12F, 0.65F, 0.75F);
			} else if (texture == VfxTextures.SPACE_SHEET) {
				ScreenGradeFx.trigger(0.10F + 0.04F * ev.scale(), 7, 0.15F, 0.55F, 0.95F, 0.55F);
			} else if (texture == VfxTextures.SPEED_SHEET) {
				SpatialWarpFx.trigger(0.08F + 0.035F * ev.scale(), 5);
				ScreenGradeFx.trigger(0.10F + 0.03F * ev.scale(), 6, 0.48F, 0.78F, 1.00F, 0.58F);
			} else if (texture == VfxTextures.SHADOW_SHEET) {
				ScreenGradeFx.trigger(0.12F + 0.04F * ev.scale(), 7, 0.28F, 0.06F, 0.52F, 0.82F);
				ScreenBloomFx.trigger(0.10F + 0.04F * ev.scale(), 5);
			} else if (texture == VfxTextures.SONIC_SHEET) {
				ScreenBloomFx.trigger(0.14F + 0.05F * ev.scale(), 6);
				ScreenGlitchFx.trigger(0.07F + 0.03F * ev.scale(), 3);
			}
		}
		Vec3 at = kind == SkillFxPayload.HIT ? ev.at()
				: ev.chest().add(ev.dir().scale((kind == SkillFxPayload.STRIKE ? 1.5 : 0.7) * ev.scale()));
		float size = (kind == SkillFxPayload.FIELD ? 2.6F : 1.8F) * ev.scale();
		int life = kind == SkillFxPayload.FIELD ? 10 : 8;
		boolean spriteAdditive = texture != VfxTextures.SHADOW_SHEET;
		SkillFxEngine.add(SpriteFx.at(texture, spriteAdditive, at.x, at.y, at.z)
				.life(life).size(0.35F * ev.scale(), size, 4).ratio(1.0F)
				.color(ev.core(), ev.accent()).alpha(0.0F, 0.82F).fadeIn(1).build());
		// 网格层延后一 tick出生：主爆点先立住，下一 tick 变形场再撑开，时间轴才有先后。
		int meshSegments = VfxQuality.meshSegments(10);
		if (texture == VfxTextures.SPACE_SHEET) {
			SkillFxEngine.add(new ScheduledFx(at.x, at.y, at.z, 1, () ->
					MorphMeshFx.at(VfxTextures.SPACE_SHEET, true, at.x, at.y, at.z)
							.life(life).size(size * 1.9F, size * 1.75F).segments(meshSegments)
							.sheet(4, 4).amplitude(0.16F * ev.scale()).dissolve(0.58F)
							.color(ev.core(), ev.accent()).alpha(0.0F, 0.30F).build()));
		} else if (texture == VfxTextures.GRAVITY_SHEET) {
			Vec3 base = ev.ground(at).add(0.0, 0.10, 0.0);
			SkillFxEngine.add(new ScheduledFx(base.x, base.y, base.z, 1, () ->
					MorphMeshFx.at(VfxTextures.GRAVITY_SHEET, true, base.x, base.y, base.z)
							.life(life + 1).size(size * 2.5F, size * 2.5F).segments(meshSegments)
							.sheet(4, 4).amplitude(0.10F * ev.scale()).dissolve(0.62F).normal(0.0F, 1.0F, 0.0F)
							.color(ev.accent(), ev.core()).alpha(0.0F, 0.22F).build()));
		} else if (texture == VfxTextures.GALE_SHEET) {
			SkillFxEngine.add(new ScheduledFx(at.x, at.y, at.z, 1, () ->
					MorphMeshFx.at(VfxTextures.GALE_SHEET, true, at.x, at.y, at.z)
							.life(life).size(size * 2.1F, size * 1.8F).segments(meshSegments)
							.sheet(4, 4).amplitude(0.12F * ev.scale()).dissolve(0.55F)
							.color(ev.line(), ev.core()).alpha(0.0F, 0.20F).build()));
		} else if (texture == VfxTextures.ELECTRIC_SHEET) {
			SkillFxEngine.add(new ScheduledFx(at.x, at.y, at.z, 1, () ->
					MorphMeshFx.at(VfxTextures.ELECTRIC_SHEET, true, at.x, at.y, at.z)
							.life(life).size(size * 1.7F, size * 1.6F).segments(meshSegments)
							.sheet(4, 4).amplitude(0.08F * ev.scale()).dissolve(0.50F)
							.color(ev.accent(), ev.core()).alpha(0.0F, 0.18F).build()));
		} else if (texture == VfxTextures.SPEED_SHEET) {
			SkillFxEngine.add(new ScheduledFx(at.x, at.y, at.z, 1, () ->
					MorphMeshFx.at(VfxTextures.SPEED_SHEET, true, at.x, at.y, at.z)
							.life(life).size(size * 2.0F, size * 1.7F).segments(meshSegments)
							.sheet(4, 4).amplitude(0.14F * ev.scale()).dissolve(0.52F)
							.color(ev.core(), ev.accent()).alpha(0.0F, 0.16F).build()));
		} else if (texture == VfxTextures.SHADOW_SHEET) {
			SkillFxEngine.add(new ScheduledFx(at.x, at.y, at.z, 1, () ->
					MorphMeshFx.at(VfxTextures.SHADOW_SHEET, false, at.x, at.y, at.z)
							.life(life + 1).size(size * 2.2F, size * 2.0F).segments(meshSegments)
							.sheet(4, 4).amplitude(0.18F * ev.scale()).dissolve(0.60F)
							.color(ev.accent(), ev.dust()).alpha(0.0F, 0.26F).build()));
		} else if (texture == VfxTextures.SONIC_SHEET) {
			SkillFxEngine.add(new ScheduledFx(at.x, at.y, at.z, 1, () ->
					MorphMeshFx.at(VfxTextures.SONIC_SHEET, true, at.x, at.y, at.z)
							.life(life).size(size * 2.3F, size * 2.0F).segments(meshSegments)
							.sheet(4, 4).amplitude(0.10F * ev.scale()).dissolve(0.56F)
							.color(ev.line(), ev.core()).alpha(0.0F, 0.16F).build()));
		}
		// 余波层：延迟几 tick 后再开一张更小、更慢的序列，让主爆点有衰减过程。
		ResourceLocation sheet = texture;
		Vec3 echo = at;
		float echoSize = size * 0.62F;
		SkillFxEngine.add(new ScheduledFx(at.x, at.y, at.z, 3, () ->
				SpriteFx.at(sheet, spriteAdditive, echo.x, echo.y, echo.z)
						.life(Math.max(4, life - 2)).size(echoSize * 0.35F, echoSize, 3)
						.color(ev.accent(), ev.core()).alpha(0.0F, 0.38F).fadeIn(1).build()));
	}

	private static Palette palette(int style) {
		return switch (style) {
			case 1 -> new Palette(BRUTE_CORE, BRUTE_ACCENT, BRUTE_DUST, BRUTE_LINE, false);
			case 2 -> new Palette(STONE_CORE, STONE_ACCENT, STONE_DUST, STONE_LINE, true);
			case 3 -> new Palette(ELECTRIC_CORE, ELECTRIC_ACCENT, ELECTRIC_DUST, ELECTRIC_LINE, false);
			case 4 -> new Palette(GALE_CORE, GALE_ACCENT, GALE_DUST, GALE_LINE, false);
			case 5 -> new Palette(SPEED_CORE, SPEED_ACCENT, SPEED_DUST, SPEED_LINE, false);
			case 6 -> new Palette(GRAVITY_CORE, GRAVITY_ACCENT, GRAVITY_DUST, GRAVITY_LINE, false);
			case 7 -> new Palette(SONIC_CORE, SONIC_ACCENT, SONIC_DUST, SONIC_LINE, false);
			case 8 -> new Palette(SHADOW_CORE, SHADOW_ACCENT, SHADOW_DUST, SHADOW_LINE, false);
			case 9 -> new Palette(SPATIAL_CORE, SPATIAL_ACCENT, SPATIAL_DUST, SPATIAL_LINE, false);
			case 10 -> new Palette(VECTOR_CORE, VECTOR_ACCENT, VECTOR_DUST, VECTOR_LINE, false);
			case 11 -> new Palette(MELTDOWNER_CORE, MELTDOWNER_ACCENT, MELTDOWNER_DUST, MELTDOWNER_LINE, false);
			case 12 -> new Palette(DARKMATTER_CORE, DARKMATTER_ACCENT, DARKMATTER_DUST, DARKMATTER_LINE, false);
			case 13 -> new Palette(MENTALOUT_CORE, MENTALOUT_ACCENT, MENTALOUT_DUST, MENTALOUT_LINE, false);
			default -> new Palette(BASIC_CORE, BASIC_ACCENT, BASIC_DUST, BASIC_LINE, false);
		};
	}

	private static ResourceLocation id(String path) {
		return ResourceLocation.fromNamespaceAndPath(Dushiyineng.MOD_ID, path);
	}

	// ------------------------------------------------------------------
	// 起手
	// ------------------------------------------------------------------

	private static void cast(Ev ev, ResourceLocation skill) {
		Vec3 feet = ev.at();
		float scale = ev.scale();
		int windup = Math.max(1, ev.windup());

		// 蹬地：脚下踩实的一圈
		SkillFxEngine.add(ring(feet.add(0.0, 0.04, 0.0), UP).life(6).radius(0.12F, 0.85F * scale)
				.thickness(0.30F, 0.06F).alpha(0.40F, 0.0F).color(ev.dust()).turbulence(0.45F).build());
		motes(ev, feet.add(0.0, 0.10, 0.0), 5, 0.5, new Vec3(0.0, 0.03, 0.0), 0.10, 0.5F);

		if (ev.electric()) {
			// 蓄电：手边几道小电弧绕着手心，起手就能看出是哪一系
			Vec3 fist = ev.chest().add(ev.dir().scale(0.45)).add(0.0, 0.15, 0.0);
			for (int i = 0; i < 3; i++) {
				Vec3 end = fist.add(jitter(ev.rng(), 0.5D)).add(0.0, 0.25, 0.0);
				bolt(ev, fist, end, 0.06F, windup + 1, 6, 0.10F);
			}
			SkillFxEngine.add(new QuadFx(VfxTextures.SOFT_GLOW, true, fist.x, fist.y, fist.z, windup + 1)
					.size(0.15F * scale, 0.85F * scale, windup).color(ev.accent()).alpha(0.0F, 0.55F));
		}

		if (FLIP.equals(skill)) {
			// 起跳只留向后拖的残影。后空翻没有攻击性，不画地面冲击环。
			streak(VfxTextures.SOFT_GLOW, feet.add(0.0, 0.4, 0.0),
					feet.add(ev.dir().scale(-2.0)).add(0.0, 1.3, 0.0), 0.05F, 0.20F,
					ev.dust(), ev.core(), 0.45F, 6, new Vec3(0.0, 0.05, 0.0));
		}

		if (isGale(skill)) {
			// 聚风：脚下一圈风往回收，手心聚一团青白气流
			vortex(ev, feet.add(0.0, 0.10, 0.0), UP, 1.9F * scale, 0.35F * scale, windup + 1, 0.30F, ev.dust());
			Vec3 fist = ev.chest().add(ev.dir().scale(0.5)).add(0.0, 0.1, 0.0);
			SkillFxEngine.add(new QuadFx(VfxTextures.SOFT_GLOW, true, fist.x, fist.y, fist.z, windup + 1)
					.size(0.12F * scale, 0.75F * scale, windup).color(ev.line()).alpha(0.0F, 0.50F));
			motes(ev, fist, 5, 0.35, ev.dir().scale(0.03), 0.0, 0.45F);
		}

		if (QUAKE.equals(skill)) {
			// 蓄势：外圈的尘往脚下收，像把力气踩进地里
			SkillFxEngine.add(ring(feet.add(0.0, 0.05, 0.0), UP).life(windup + 1).radius(2.8F * scale, 0.5F)
					.thickness(0.5F, 1.0F).alpha(0.0F, 0.42F).color(ev.dust()).turbulence(0.6F).spin(0.15F)
					.build());
			motes(ev, feet.add(0.0, 0.15, 0.0), 12, 2.4, new Vec3(0.0, 0.02, 0.0), -0.16, 0.55F);
		} else if (SHOCK.equals(skill)) {
			// 聚气：胸口一点金光涨起来，一圈六边甲片绕身立起
			glow(ev.chest(), 0.3F * scale, 1.4F * scale, windup, windup + 1, ev.accent(), 0.0F, 0.6F);
			int plates = 8;
			for (int i = 0; i < plates; i++) {
				double angle = Mth.TWO_PI * i / plates + 0.3;
				Vec3 side = new Vec3(Math.cos(angle), 0.0, Math.sin(angle));
				Vec3 at = ev.chest().add(side.scale(0.80));
				SkillFxEngine.add(new QuadFx(VfxTextures.SHIELD, true, at.x, at.y, at.z, windup + 1)
						.size(0.16F * scale, 0.36F * scale, windup).alpha(0.0F, 0.85F)
						.color(ev.line()).normal(side.x, 0.0, side.z)
						.roll(0.0F, i % 2 == 0 ? 0.8F : -0.8F));
			}
			// 石灰簌簌往下掉
			motes(ev, ev.chest(), 6, 0.7, new Vec3(0.0, -0.04, 0.0), 0.03, 0.5F);
		} else if (GUARD.equals(skill)) {
			// 三面甲片在身前叠起来
			glow(ev.chest(), 0.4F * scale, 1.6F * scale, windup, windup + 1, ev.accent(), 0.0F, 0.45F);
			// 自己第一人称时甲片要推远一点，不然直接糊在镜头上
			double base = ev.firstPerson() ? 1.4 : 0.55;
			// 左右两面微微向外撇：正面看是一叠盾，侧面也看得出立起了东西
			for (int i = 0; i < 3; i++) {
				float grow = 1.0F + i * 0.22F;
				double fan = (i - 1) * 0.45D;
				Vec3 at = ev.chest().add(ev.dir().scale(base + i * 0.30))
						.add(ev.right().scale((i - 1) * 0.42D));
				SkillFxEngine.add(new QuadFx(VfxTextures.SHIELD, true, at.x, at.y, at.z, windup + 1)
						.size(0.85F * scale * grow, 1.05F * scale * grow, windup)
						.alpha(0.0F, 0.55F - i * 0.12F).color(ev.line())
						.normal(ev.dir().x, 0.0, ev.dir().z).fan((float) fan));
			}
		} else if (HEAVY.equals(skill)) {
			// 沉肩：一圈尘往脚下收紧，像把力气踩实
			SkillFxEngine.add(ring(feet.add(0.0, 0.05, 0.0), UP).life(windup + 1).radius(1.5F * scale, 0.35F * scale)
					.thickness(0.35F, 0.8F).alpha(0.0F, 0.38F).color(ev.dust()).turbulence(0.5F).build());
			glow(ev.chest().add(ev.dir().scale(0.9)).add(0.0, -0.2, 0.0), 0.2F * scale, 0.7F * scale, windup,
					windup + 1, ev.core(), 0.0F, 0.5F);
		} else if (SLAM.equals(skill)) {
			// 举锤：拳头上方拉一条竖光，落下来才有"砸"的准备
			Vec3 fist = ev.chest().add(ev.dir().scale(0.6)).add(0.0, 0.6, 0.0);
			streak(VfxTextures.SOFT_GLOW, fist.add(0.0, 1.2, 0.0), fist, 0.02F, 0.16F * scale,
					ev.dust(), ev.core(), 0.45F, windup + 1, new Vec3(0.0, -0.04, 0.0));
			glow(fist, 0.25F * scale, 1.0F * scale, windup, windup + 1, ev.accent(), 0.0F, 0.5F);
		} else if (RIFT.equals(skill)) {
			// 抓空：手前一团暗色先裂开一道小口，正片在后面
			Vec3 at = ev.chest().add(ev.dir().scale(1.1 * scale));
			SkillFxEngine.add(new QuadFx(VfxTextures.CRACK, false, at.x, at.y, at.z, windup + 2)
					.size(0.25F * scale, 0.75F * scale, windup).ratio(0.8F).color(DARK).alpha(0.0F, 0.75F));
			SkillFxEngine.add(new QuadFx(VfxTextures.CRACK, true, at.x, at.y, at.z, windup + 1)
					.size(0.2F * scale, 0.65F * scale, windup).ratio(0.8F).color(ev.accent()).alpha(0.0F, 0.6F));
			motes(ev, at, 4, 0.4, ev.dir().scale(0.02), -0.05, 0.4F);
		} else if (BODY.equals(skill)) {
			// 缩肌：六面甲片往身体里收，说明"硬"是从里面撑起来的
			int plates = 6;
			for (int i = 0; i < plates; i++) {
				double angle = Mth.TWO_PI * i / plates + 0.2;
				Vec3 side = new Vec3(Math.cos(angle), 0.0, Math.sin(angle));
				SkillFxEngine.add(new QuadFx(VfxTextures.SHIELD, true,
						ev.chest().x + side.x * 1.0, ev.chest().y, ev.chest().z + side.z * 1.0, windup + 1)
						.size(0.30F * scale, 0.22F * scale, windup).alpha(0.0F, 0.7F).color(ev.line())
						.normal(side.x, 0.0, side.z).roll(0.6F, -0.4F)
						.motion(-side.x * 0.06, 0.0, -side.z * 0.06, 0.0, 1.0));
			}
		} else if (BREAK.equals(skill)) {
			// 举甲：三面大甲片立在身前，出手时正好崩碎
			for (int i = 0; i < 3; i++) {
				Vec3 at = ev.chest().add(ev.dir().scale(0.5 + i * 0.28)).add(ev.right().scale((i - 1) * 0.4D));
				SkillFxEngine.add(new QuadFx(VfxTextures.SHIELD, true, at.x, at.y, at.z, windup + 1)
						.size(0.9F * scale, 1.4F * scale * (1.0F + i * 0.12F), windup)
						.alpha(0.0F, 0.6F).color(ev.line()).normal(ev.dir().x, 0.0, ev.dir().z)
						.fan((float) ((i - 1) * 0.35D)).roll(0.0F, 0.3F));
			}
		} else if (S_DASH.equals(skill)) {
			// 疾影：脚下一圈被踩扁的尘环，身后三股被扯断的气流
			SkillFxEngine.add(ring(feet.add(0.0, 0.04, 0.0), UP).life(5).radius(0.18F, 1.15F * scale)
					.thickness(0.24F, 0.05F).alpha(0.55F, 0.0F).color(ev.dust()).turbulence(0.6F).build());
			for (int i = 0; i < 3; i++) {
				Vec3 lane = feet.add(ev.right().scale((i - 1) * 0.26D)).add(0.0, 0.55 + i * 0.22, 0.0);
				Vec3 from = lane.add(ev.dir().scale(0.5));
				Vec3 to = lane.add(ev.dir().scale(-1.9 - i * 0.55));
				streak(VfxTextures.STREAK, from, to, 0.012F, 0.07F, ev.accent(), ev.core(), 0.90F, 4,
						ev.dir().scale(0.02));
				streak(VfxTextures.SOFT_GLOW, from, to, 0.05F * scale, 0.16F * scale,
						ev.accent(), ev.core(), 0.35F, 5, ev.dir().scale(0.02));
			}
		} else if (S_FLURRY.equals(skill)) {
			// 超频：拳面提前闪两下，告诉对面"要挨的不止一下"
			Vec3 fist = ev.chest().add(ev.dir().scale(0.55 * scale));
			flash(fist, 0.22F * scale, 0.90F * scale, 3, ev.accent(), 0.55F);
			SkillFxEngine.add(ring(fist, ev.dir()).life(4).radius(0.12F * scale, 0.55F * scale)
					.thickness(0.10F, 0.03F).alpha(0.55F, 0.0F).color(ev.line())
					.turbulence(0.2F).build());
		} else if (S_STOP.equals(skill)) {
			// 刹那：三道面向镜头的细环往胸口挤，像把时间吸进来
			for (int i = 0; i < 3; i++) {
				SkillFxEngine.add(ring(ev.chest(), ev.dir()).facingCamera().life(3 + i)
						.radius((1.5F - i * 0.3F) * scale, 0.10F).thickness(0.05F, 0.14F)
						.alpha(0.0F, 0.60F).color(ev.accent()).turbulence(0.25F).spin(1.4F).build());
			}
			SkillFxEngine.add(MorphMeshFx.at(VfxTextures.SPEED_SHEET, true,
					ev.chest().x, ev.chest().y, ev.chest().z)
					.life(windup + 3).size(3.4F * scale, 2.8F * scale)
					.segments(VfxQuality.meshSegments(8)).sheet(4, 4).amplitude(0.12F * scale)
					.dissolve(0.48F).color(ev.core(), ev.accent()).alpha(0.0F, 0.20F).build());
			glow(ev.chest().add(0.0, 0.15, 0.0), 0.20F * scale, 1.10F * scale, windup, windup + 2,
					ev.core(), 0.15F, 0.65F);
			motes(ev, ev.chest(), 10, 1.1, new Vec3(0.0, 0.02, 0.0), -0.04, 0.50F);
		} else if (G_WELL.equals(skill)) {
			// 重力井：脚下向内收的尘环，掌心向下压
			SkillFxEngine.add(ring(feet.add(0.0, 0.04, 0.0), UP).life(6).radius(1.5F * scale, 0.30F)
					.thickness(0.30F, 0.05F).alpha(0.50F, 0.0F).color(ev.dust()).turbulence(0.5F).build());
			Vec3 palm = ev.chest().add(ev.dir().scale(0.6)).add(0.0, 0.35, 0.0);
			flash(palm, 0.20F * scale, 0.70F * scale, 4, ev.accent(), 0.45F);
			motes(ev, palm, 8, 1.0, new Vec3(0.0, -0.02, 0.0), -0.06, 0.45F);
			SkillFxEngine.add(MorphMeshFx.at(VfxTextures.GRAVITY_SHEET, true,
					feet.x, feet.y + 0.10, feet.z)
					.life(windup + 4).size(4.2F * scale, 4.2F * scale)
					.segments(VfxQuality.meshSegments(10)).sheet(4, 4).amplitude(0.10F * scale)
					.dissolve(0.54F).normal(0.0F, 1.0F, 0.0F)
					.color(ev.accent(), ev.core()).alpha(0.0F, 0.20F).build());
		} else if (G_HAMMER.equals(skill)) {
			// 重力锤：双臂举高，脚下尘土被压出一圈
			SkillFxEngine.add(ring(feet.add(0.0, 0.05, 0.0), UP).life(7).radius(0.20F, 1.7F * scale)
					.thickness(0.28F, 0.05F).alpha(0.55F, 0.0F).color(ev.dust()).turbulence(0.7F).build());
			glow(feet.add(0.0, 1.2, 0.0), 0.3F * scale, 1.0F * scale, windup, windup + 2,
					ev.accent(), 0.10F, 0.55F);
			sparks(ev, feet.add(0.0, 0.1, 0.0), UP, 4, 0.15);
		} else if (G_ANTI.equals(skill)) {
			// 反重力：脚下一圈向上翻的环
			for (int i = 0; i < 3; i++) {
				SkillFxEngine.add(ring(feet.add(0.0, 0.10 + i * 0.18, 0.0), UP).life(5 + i)
						.radius(0.20F, (1.1F - i * 0.22F) * scale).thickness(0.10F, 0.02F)
						.alpha(0.55F, 0.0F).color(i == 0 ? ev.core() : ev.accent())
						.turbulence(0.3F).spin(0.6F).build());
			}
			streak(VfxTextures.SOFT_GLOW, feet, feet.add(0.0, 2.2, 0.0), 0.10F * scale, 0.03F,
					ev.accent(), ev.core(), 0.45F, 5, new Vec3(0.0, 0.10, 0.0));
		} else if (G_CRUSH.equals(skill)) {
			// 重力碾压：掌前一圈被压扁的环
			Vec3 palm = ev.chest().add(ev.dir().scale(0.7 * scale));
			SkillFxEngine.add(ring(palm, ev.dir()).facingCamera().life(5)
					.radius(0.75F * scale, 0.18F).thickness(0.08F, 0.26F)
					.alpha(0.60F, 0.0F).color(ev.accent()).turbulence(0.4F).spin(0.9F).build());
			flash(palm, 0.18F * scale, 0.65F * scale, 3, ev.core(), 0.5F);
		} else if (G_EVENT.equals(skill)) {
			// 事件视界：四周细环往胸口收，像把空间捏成一个点
			for (int i = 0; i < 4; i++) {
				SkillFxEngine.add(ring(ev.chest(), ev.dir()).facingCamera().life(3 + i)
						.radius((2.0F - i * 0.35F) * scale, 0.12F).thickness(0.05F, 0.16F)
						.alpha(0.0F, 0.55F).color(ev.accent()).turbulence(0.3F).spin(1.6F).build());
			}
			glow(ev.chest().add(0.0, 0.2, 0.0), 0.25F * scale, 1.3F * scale, windup, windup + 3,
					ev.core(), 0.15F, 0.70F);
			SkillFxEngine.add(MorphMeshFx.at(VfxTextures.GRAVITY_SHEET, true,
					ev.chest().x, ev.chest().y, ev.chest().z)
					.life(windup + 4).size(4.6F * scale, 4.0F * scale)
					.segments(VfxQuality.meshSegments(10)).sheet(4, 4).amplitude(0.14F * scale)
					.dissolve(0.50F).color(ev.accent(), ev.core()).alpha(0.0F, 0.22F).build());
		} else if (S_LANCE.equals(skill)) {
			// 音矛：掌前收束三圈声环
			Vec3 palm = ev.chest().add(ev.dir().scale(0.6 * scale));
			for (int i = 0; i < 3; i++) {
				SkillFxEngine.add(ring(palm, ev.dir()).facingCamera().life(3 + i)
						.radius((0.95F - i * 0.24F) * scale, 0.10F).thickness(0.06F, 0.15F)
						.alpha(0.0F, 0.60F).color(ev.accent()).turbulence(0.2F).spin(1.8F).build());
			}
			glow(palm, 0.20F * scale, 0.95F * scale, windup, windup + 2, ev.core(), 0.10F, 0.60F);
		} else if (S_ECHO.equals(skill)) {
			// 回声步：脚下声环，身后两道声带
			SkillFxEngine.add(ring(feet.add(0.0, 0.05, 0.0), UP).life(5).radius(0.20F, 1.2F * scale)
					.thickness(0.20F, 0.04F).alpha(0.55F, 0.0F).color(ev.line()).turbulence(0.5F).build());
			for (int i = 0; i < 2; i++) {
				Vec3 lane = feet.add(0.0, 0.6 + i * 0.4, 0.0).add(ev.right().scale((i - 0.5) * 0.4));
				streak(VfxTextures.STREAK, lane.add(ev.dir().scale(0.3)),
						lane.add(ev.dir().scale(-1.6 - i * 0.4)), 0.015F, 0.06F,
						ev.accent(), ev.core(), 0.75F, 4, ev.dir().scale(0.02));
			}
		} else if (S_MARK.equals(skill)) {
			// 共振标记：掌心一枚转动的符文环
			Vec3 palm = ev.chest().add(ev.dir().scale(0.55 * scale)).add(0.0, 0.15, 0.0);
			SkillFxEngine.add(ring(palm, ev.dir()).facingCamera().life(5)
					.radius(0.12F, 0.65F * scale).thickness(0.05F, 0.10F)
					.alpha(0.35F, 0.0F).color(ev.accent()).spin(2.0F).build());
			SkillFxEngine.add(ring(palm, ev.dir()).facingCamera().life(4)
					.radius(0.55F * scale, 0.15F).thickness(0.06F, 0.16F)
					.alpha(0.0F, 0.55F).color(ev.core()).spin(-1.4F).build());
			glow(palm, 0.12F * scale, 0.55F * scale, windup, windup + 1, ev.accent(), 0.05F, 0.45F);
		} else if (S_BURST.equals(skill)) {
			// 共振爆破：胸口三圈越收越紧
			for (int i = 0; i < 3; i++) {
				SkillFxEngine.add(ring(ev.chest(), ev.dir()).facingCamera().life(3 + i)
						.radius((1.6F - i * 0.32F) * scale, 0.12F).thickness(0.06F, 0.18F)
						.alpha(0.0F, 0.55F).color(ev.accent()).spin(1.5F).build());
			}
			glow(ev.chest().add(0.0, 0.2, 0.0), 0.20F * scale, 1.0F * scale, windup, windup + 2,
					ev.core(), 0.10F, 0.55F);
		} else if (U_STEP.equals(skill)) {
			// 影步：脚下黑烟收束，准备挪走
			SkillFxEngine.add(new QuadFx(VfxTextures.SMOKE, false, feet.x, feet.y + 0.8, feet.z, 4)
					.size(0.5F * scale, 1.2F * scale, 4).color(0.20F, 0.16F, 0.30F)
					.alpha(0.55F, 0.0F));
			SkillFxEngine.add(ring(feet.add(0.0, 0.05, 0.0), UP).life(4)
					.radius(0.9F * scale, 0.2F).thickness(0.25F, 0.05F)
					.alpha(0.60F, 0.0F).color(ev.accent()).turbulence(0.5F).build());
		} else if (U_BIND.equals(skill)) {
			// 影缚：掌心一枚暗色符文环，地上先缠出两圈
			Vec3 palm = ev.chest().add(ev.dir().scale(0.55 * scale));
			SkillFxEngine.add(ring(palm, ev.dir()).facingCamera().life(4)
					.radius(0.65F * scale, 0.12F).thickness(0.06F, 0.16F)
					.alpha(0.0F, 0.55F).color(ev.accent()).spin(1.4F).build());
			for (int i = 0; i < 2; i++) {
				SkillFxEngine.add(ring(feet.add(0.0, 0.04 + i * 0.03, 0.0), UP).life(5 + i)
						.radius(0.3F, (1.2F - i * 0.3F) * scale).thickness(0.10F, 0.03F)
						.alpha(0.45F, 0.0F).color(ev.dust()).turbulence(0.5F).build());
			}
			SkillFxEngine.add(new QuadFx(VfxTextures.SMOKE, false, feet.x, feet.y + 0.7, feet.z, 4)
					.size(0.4F * scale, 1.0F * scale, 4).color(0.16F, 0.13F, 0.24F).alpha(0.45F, 0.0F));
		} else if (U_BLADES.equals(skill)) {
			// 影刃：身体两侧浮出两道暗紫月牙
			for (int i = 0; i < 2; i++) {
				Vec3 at = ev.chest().add(ev.right().scale((i == 0 ? -0.55 : 0.55) * scale));
				SkillFxEngine.add(ring(at, ev.dir()).facingCamera().life(4 + i)
						.radius(0.5F * scale, 0.9F * scale).thickness(0.06F, 0.16F)
						.alpha(0.0F, 0.50F).color(i == 0 ? ev.accent() : ev.line())
						.sweep(-1.2F, 1.2F).arcOffset(i == 0 ? -0.5F : 0.5F).taper().spin(1.2F).build());
			}
			SkillFxEngine.add(new QuadFx(VfxTextures.SMOKE, false, feet.x, feet.y + 1.0, feet.z, 4)
					.size(0.5F * scale, 1.2F * scale, 4).color(0.16F, 0.13F, 0.24F).alpha(0.40F, 0.0F));
		} else if (U_CLOAK.equals(skill)) {
			// 夜幕：黑雾从外向内裹住身体
			Vec3 chest = ev.chest();
			SkillFxEngine.add(new SphereShellFx(VfxTextures.SMOKE, chest.x, chest.y, chest.z, 7,
					1.5F * scale, 0.4F * scale, 0.45F, 0.16F, 0.13F, 0.24F));
			for (int i = 0; i < 6; i++) {
				double angle = Mth.TWO_PI * i / 6 + ev.rng().nextDouble() * 0.4;
				Vec3 side = new Vec3(Math.cos(angle), 0.0, Math.sin(angle)).scale(1.2 * scale);
				SkillFxEngine.add(new QuadFx(VfxTextures.SMOKE, false,
						chest.x + side.x, chest.y + 0.4 * scale, chest.z + side.z, 5 + i)
						.size(0.5F * scale, 0.9F * scale, 5)
						.color(0.18F, 0.14F, 0.26F).alpha(0.55F, 0.0F)
						.motion(-side.x * 0.10, 0.0, -side.z * 0.10, 0.0, 1.0));
			}
			SkillFxEngine.add(ring(feet.add(0.0, 0.05, 0.0), UP).life(6).radius(0.3F, 1.4F * scale)
					.thickness(0.20F, 0.04F).alpha(0.35F, 0.0F).color(ev.dust()).turbulence(0.6F).build());
		} else if (U_DOMAIN.equals(skill)) {
			// 暗域：脚下暗环向外压，黑雾从边缘升起
			SkillFxEngine.add(ring(feet.add(0.0, 0.06, 0.0), UP).life(7).radius(0.3F, 3.0F * scale)
					.thickness(0.30F, 0.05F).alpha(0.50F, 0.0F).color(ev.accent()).turbulence(0.7F).build());
			SkillFxEngine.add(new SphereShellFx(VfxTextures.SMOKE, ev.chest().x, ev.chest().y,
					ev.chest().z, 6, 0.5F, 2.0F * scale, 0.28F, 0.16F, 0.13F, 0.24F));
			SkillFxEngine.add(MorphMeshFx.at(VfxTextures.SHADOW_SHEET, false,
					feet.x, feet.y + 0.10, feet.z)
					.life(windup + 5).size(5.4F * scale, 5.4F * scale)
					.segments(VfxQuality.meshSegments(10)).sheet(4, 4).amplitude(0.14F * scale)
					.dissolve(0.52F).normal(0.0F, 1.0F, 0.0F)
					.color(ev.accent(), ev.dust()).alpha(0.0F, 0.24F).build());
		} else if (SP_CUT.equals(skill)) {
			// 空间斩：手里凝出一道竖直的空间裂缝，前方沿瞄准线预先裂开三处。
			// 裂缝中间是虚空、两侧是发光裂边 —— 阅读上是"空间被撕开"，不是弯月牙。
			Vec3 hand = ev.chest().add(ev.dir().scale(0.7 * scale)).add(0.0, 0.1, 0.0);
			for (int i = 0; i < 3; i++) {
				Vec3 at = hand.add(ev.dir().scale((4.0F + i * 5.0F) * scale));
				SkillFxEngine.add(new QuadFx(VfxTextures.SPACE_SLASH, true, at.x, at.y, at.z,
						4 + i).size(0.45F * scale, 0.55F * scale, 3).ratio(2.4F)
						.color(i == 1 ? ev.accent() : ev.core()).alpha(0.0F, 0.22F)
						.roll(-0.55F, -0.45F));
			}
			SkillFxEngine.add(new QuadFx(VfxTextures.SPACE_SLASH, true, hand.x, hand.y, hand.z, 5)
					.size(0.65F * scale, 0.85F * scale, 4).ratio(2.8F).color(ev.core())
					.alpha(0.0F, 0.75F).roll(-0.58F, -0.50F));
			SkillFxEngine.add(new QuadFx(VfxTextures.SPACE_SLASH, true, hand.x, hand.y, hand.z, 5)
					.size(0.90F * scale, 1.10F * scale, 4).ratio(2.8F).color(ev.accent())
					.alpha(0.0F, 0.28F).roll(-0.58F, -0.50F));
			glow(hand, 0.10F * scale, 0.55F * scale, windup, windup + 1, ev.core(), 0.05F, 0.45F);
			glassShards(ev, hand, 3, 0.28);
		} else if (SP_SWAP.equals(skill)) {
			// 换位：脚下与胸口两圈反向旋转的细环
			for (int i = 0; i < 2; i++) {
				Vec3 at = i == 0 ? feet.add(0.0, 0.08, 0.0) : ev.chest();
				SkillFxEngine.add(ring(at, UP).life(4 + i)
						.radius((1.1F - i * 0.3F) * scale, (1.6F - i * 0.3F) * scale)
						.thickness(0.05F, 0.01F).alpha(0.55F, 0.0F).color(ev.line())
						.spin(i == 0 ? 1.2F : -1.2F).build());
			}
			glow(ev.chest(), 0.20F * scale, 0.80F * scale, windup, windup + 1, ev.core(), 0.10F, 0.40F);
			glassShards(ev, feet.add(0.0, 0.4, 0.0), 5, 0.32);
		} else if (SP_LOCK.equals(skill)) {
			// 空间锁：六面空间棱从身边浮起
			for (int i = 0; i < 6; i++) {
				double angle = Mth.TWO_PI * i / 6.0;
				Vec3 side = new Vec3(Math.cos(angle), 0.0, Math.sin(angle));
				Vec3 at = ev.chest().add(side.scale(1.0 * scale));
				SkillFxEngine.add(new QuadFx(VfxTextures.SHIELD, true, at.x, at.y, at.z, windup + 3)
						.size(0.35F * scale, 0.50F * scale, windup).alpha(0.0F, 0.50F)
						.color(ev.line()).normal(side.x, 0.0, side.z).roll(0.2F, -0.3F));
			}
			glassShards(ev, ev.chest(), 6, 0.34);
		} else if (SP_DOMAIN.equals(skill)) {
			// 空间域：脚下玻璃白细环向外铺开，随机几道裂片
			SkillFxEngine.add(ring(feet.add(0.0, 0.06, 0.0), UP).life(7).radius(0.4F, 3.2F * scale)
					.thickness(0.06F, 0.02F).alpha(0.45F, 0.0F).color(ev.core()).spin(0.6F).build());
			for (int i = 0; i < 5; i++) {
				double angle = Mth.TWO_PI * i / 5.0 + ev.rng().nextDouble() * 0.4;
				Vec3 at = feet.add(new Vec3(Math.cos(angle), 0.0, Math.sin(angle)).scale(2.2 * scale))
						.add(0.0, 0.10, 0.0);
				SkillFxEngine.add(new QuadFx(VfxTextures.CRACK, true, at.x, at.y, at.z, 5 + i)
						.ground().size(0.4F * scale, 1.2F * scale, 4).color(ev.line())
						.alpha(0.0F, 0.45F).roll((float) angle, (float) angle));
			}
			glassShards(ev, feet.add(0.0, 0.4, 0.0), 7, 0.38);
			SkillFxEngine.add(MorphMeshFx.at(VfxTextures.SPACE_SHEET, true,
					feet.x, feet.y + 0.10, feet.z)
					.life(windup + 5).size(6.0F * scale, 6.0F * scale)
					.segments(VfxQuality.meshSegments(12)).sheet(4, 4).amplitude(0.12F * scale)
					.dissolve(0.50F).normal(0.0F, 1.0F, 0.0F)
					.color(ev.core(), ev.accent()).alpha(0.0F, 0.24F).build());
		}
	}

	// ------------------------------------------------------------------
	// 出手（定向）
	// ------------------------------------------------------------------

	private static void strike(Ev ev, ResourceLocation skill) {
		float scale = ev.scale();
		Vec3 chest = ev.chest();
		boolean guard = GUARD.equals(skill);
		// 自己第一人称时出手点往前推、尺寸收一点，不然爆闪糊在镜头上
		double ahead = (ev.firstPerson() ? 2.0 : 1.0) * scale;
		float shrink = ev.firstPerson() ? 0.75F : 1.0F;
		Vec3 hit = chest.add(ev.dir().scale(ahead));

		flash(hit, 0.5F * scale * shrink, 1.7F * scale * shrink, 2, ev.core(), 1.0F);
		SkillFxEngine.add(ring(hit, ev.dir()).life(5).radius(0.15F * scale, 1.35F * scale)
				.thickness(0.22F * scale, 0.05F).alpha(0.95F, 0.0F).color(ev.accent())
				.turbulence(0.45F).spin(0.25F)
				.motion(ev.dir().x * 0.10, ev.dir().y * 0.10, ev.dir().z * 0.10).build());
		// 面向镜头的一圈：有朝向的那一圈从侧面看只是一条线，这一层保证任何角度都看得出"推开了一团空气"
		SkillFxEngine.add(ring(hit, ev.dir()).facingCamera().life(4).radius(0.10F * scale, 0.95F * scale * shrink)
				.thickness(0.22F * scale, 0.05F).alpha(0.85F, 0.0F).color(ev.core()).turbulence(0.3F).build());
		glow(hit, 0.3F * scale, 1.3F * scale * shrink, 3, 3, ev.core(), 0.75F, 0.0F);
		speedLines(ev, chest.add(ev.dir().scale(0.5)), guard ? 11 : 7, (guard ? 1.9F : 1.3F) * scale, 0.55F, 0.9F);
		embers(ev, hit, ev.dir(), 5, 0.22);

		if (JAB.equals(skill)) {
			// 拳风：从肩到拳一条被拉直的气流，外面一层柔光、里面一道亮芯
			Vec3 shoulder = chest.add(ev.right().scale(-0.22));
			Vec3 fist = chest.add(ev.dir().scale(1.95 * scale));
			streak(VfxTextures.SOFT_GLOW, shoulder, fist, 0.03F, 0.24F * scale,
					ev.accent(), ev.core(), 0.40F, 4, ev.dir().scale(0.10));
			streak(VfxTextures.STREAK, shoulder, fist, 0.010F, 0.075F * scale,
					ev.accent(), ev.core(), 1.0F, 3, ev.dir().scale(0.16));
			sparks(ev, fist, ev.dir(), 6, 0.30);
		} else if (guard) {
			// 三面甲片脱手，顺着拳路飞出去
			// 甲片面向镜头、边飞边转：顺着拳路摆的平面从侧面看是一条线，等于没画
			for (int i = 0; i < 3; i++) {
				float size = 0.95F * scale * (1.0F + i * 0.22F);
				double speed = 0.55 + i * 0.12;
				float roll = ev.rng().nextFloat() * Mth.TWO_PI;
				Vec3 at = chest.add(ev.dir().scale(0.9 + i * 0.3));
				SkillFxEngine.add(new QuadFx(VfxTextures.SHIELD, true, at.x, at.y, at.z, 5 + i)
						.size(size, size * 0.82F, 5).alpha(0.95F, 0.0F).color(ev.line())
						.roll(roll, roll + (i - 1) * 1.4F)
						.motion(ev.dir().x * speed, 0.0, ev.dir().z * speed, 0.0, 1.0));
			}
				sparks(ev, hit, ev.dir(), 8, 0.36);
		}

		// ---- 以下是每个技能自己的那一笔 ----

		if (BASIC.equals(skill)) {
			// 轻击：三圈小环顺着拳路排开，一眼看出这一拳推出去多远
			for (int i = 0; i < 3; i++) {
				Vec3 at = chest.add(ev.dir().scale((0.55 + i * 0.5) * scale));
				SkillFxEngine.add(ring(at, ev.dir()).life(2 + i).radius(0.16F * scale, (0.5F - i * 0.1F) * scale)
						.thickness(0.14F * scale, 0.03F).alpha(0.70F, 0.0F).color(ev.core())
						.turbulence(0.25F).build());
			}
			sparks(ev, hit, ev.dir(), 4, 0.18);
		} else if (HEAVY.equals(skill)) {
			// 重击：一圈圈缩小的环排成一条通道，落点再把地皮掀起来
			for (int i = 0; i < 4; i++) {
				Vec3 at = chest.add(ev.dir().scale((0.8 + i * 0.62) * scale));
				float taper = 1.0F - i * 0.15F;
				SkillFxEngine.add(ring(at, ev.dir()).life(3 + i).radius(0.85F * scale * taper,
						(1.05F - i * 0.2F) * scale * taper)
						.thickness(0.22F * scale, 0.05F).alpha(0.85F, 0.0F).color(ev.accent())
						.turbulence(0.4F).spin(0.2F).build());
			}
			Vec3 ground = ev.ground(chest.add(ev.dir().scale(1.2 * scale)));
			smokeBurst(ev, ground.add(0.0, 0.15, 0.0), 3);
			shards(ev, ground, 5, 0.16);
		} else if (COMBO.equals(skill)) {
			// 连击：每一拳两道交叉的拳影 —— 三拳连着放就是一张网
			Vec3 at = chest.add(ev.dir().scale(1.3 * scale));
			for (int i = 0; i < 2; i++) {
				double tilt = (i == 0 ? 1.0 : -1.0) * 0.45;
				Vec3 from = chest.add(ev.right().scale(tilt)).add(ev.up().scale(0.4));
				Vec3 to = at.add(ev.right().scale(-tilt * 0.6)).add(ev.up().scale(-0.5));
				streak(VfxTextures.STREAK, from, to, 0.012F, 0.06F * scale, ev.accent(), ev.core(),
						0.9F, 3, ev.dir().scale(0.1));
			}
			SkillFxEngine.add(ring(at, ev.dir()).life(3).radius(0.2F * scale, 0.7F * scale)
					.thickness(0.16F * scale, 0.04F).alpha(0.7F, 0.0F).color(ev.core()).build());
		} else if (SHOULDER.equals(skill)) {
			// 肩撞：一面低而宽的风墙推出去（墙朝前，另补一片面向镜头的，侧面看也不至于成一条线）
			Vec3 wall = chest.add(ev.dir().scale(1.0 * scale)).add(0.0, -0.3, 0.0);
			SkillFxEngine.add(new QuadFx(VfxTextures.SMOKE, false, wall.x, wall.y, wall.z, 12)
					.size(1.5F * scale, 2.6F * scale, 9).ratio(0.45F).color(ev.dust())
					.alpha(0.55F, 0.0F).fadeIn(2)
					.normal(ev.dir().x, 0.0, ev.dir().z).fan((float) ((ev.rng().nextDouble() - 0.5D) * 0.3D))
					.motion(ev.dir().x * 0.05, 0.0, ev.dir().z * 0.05, 0.0, 0.95));
			SkillFxEngine.add(new QuadFx(VfxTextures.SOFT_GLOW, true, wall.x, wall.y, wall.z, 6)
					.size(0.5F * scale, 2.2F * scale, 6).ratio(0.5F).color(ev.accent()).alpha(0.6F, 0.0F));
			SkillFxEngine.add(ring(wall, ev.dir()).life(6).radius(0.25F * scale, 1.7F * scale)
					.thickness(0.30F * scale, 0.07F).alpha(0.9F, 0.0F).color(ev.core())
					.turbulence(0.45F).build());
			// 蹬地那一下
			SkillFxEngine.add(ring(ev.ground(ev.at()), UP).life(7).radius(0.3F, 1.6F * scale)
					.thickness(0.45F, 0.12F).alpha(0.55F, 0.0F).color(ev.dust()).turbulence(0.6F).build());
			motes(ev, ev.ground(ev.at()).add(0.0, 0.1, 0.0), 6, 1.0, new Vec3(0.0, 0.04, 0.0), 0.12, 0.5F);
		} else if (SLAM.equals(skill)) {
			// 砸地：从天而降的一条竖线，落点炸出一圈地环和石屑
			Vec3 above = chest.add(ev.up().scale(2.6 * scale)).add(ev.dir().scale(0.9 * scale));
			Vec3 low = chest.add(ev.dir().scale(0.9 * scale)).add(0.0, -0.9, 0.0);
			streak(VfxTextures.STREAK, above, low, 0.03F, 0.12F * scale, ev.accent(), ev.core(), 1.0F, 4,
					new Vec3(0.0, -0.25, 0.0));
			Vec3 ground = ev.ground(chest.add(ev.dir().scale(1.4 * scale)));
			SkillFxEngine.add(ring(ground, UP).life(9).radius(0.2F, 2.1F * scale).thickness(0.5F, 0.14F)
					.alpha(0.85F, 0.0F).color(ev.accent()).turbulence(0.55F).build());
			smokeBurst(ev, ground, 3);
			shards(ev, ground, 8, 0.24);
		} else if (RIFT.equals(skill)) {
			// 裂空：半空中拉开一道口子 —— 暗芯加亮边两层，共用地面裂纹那张贴图
			Vec3 tear = chest.add(ev.dir().scale(2.3 * scale));
			float roll = (ev.rng().nextFloat() - 0.5F) * 0.8F;
			SkillFxEngine.add(new QuadFx(VfxTextures.CRACK, false, tear.x, tear.y, tear.z, 16)
					.size(1.6F * scale, 3.1F * scale, 7).ratio(0.7F).color(DARK).alpha(0.92F, 0.0F)
					.roll(roll, roll + 0.1F));
			SkillFxEngine.add(new QuadFx(VfxTextures.CRACK, true, tear.x, tear.y, tear.z, 10)
					.size(1.5F * scale, 2.9F * scale, 7).ratio(0.7F).color(ev.accent()).alpha(0.75F, 0.0F)
					.roll(roll, roll + 0.1F));
			// 口子两侧的空气被拽进去
			for (int i = 0; i < 2; i++) {
				Vec3 side = ev.right().scale(i == 0 ? -1.0 : 1.0);
				streak(VfxTextures.SOFT_GLOW, tear.add(side.scale(1.0 * scale)), tear, 0.02F, 0.18F * scale,
						ev.dust(), ev.core(), 0.5F, 5, side.scale(-0.1));
			}
			CameraShake.add(tear, 0.5F * scale, 6);
		} else if (SAVAGE.equals(skill)) {
			// 爪痕：三道斜斩错开叠在一起（三连打各来一次，叠出乱抓的网）
			Vec3 at = chest.add(ev.dir().scale(1.7 * scale));
			float base = (ev.rng().nextFloat() - 0.5F) * 1.2F;
			for (int i = 0; i < 3; i++) {
				float roll = base + i * 0.36F;
				Vec3 offset = ev.up().scale((i - 1) * 0.55 * scale).add(ev.right().scale((i - 1) * 0.3 * scale));
				SkillFxEngine.add(new QuadFx(VfxTextures.SLASH, true, at.x + offset.x, at.y + offset.y,
						at.z + offset.z, 5)
						.size(2.1F * scale, 2.8F * scale, 3).ratio(1.1F).color(ev.core(), ev.accent())
						.alpha(0.95F, 0.0F).roll(roll, roll + 0.14F));
				// 外面再罩一层柔光：单层细痕在远处只剩一像素
				SkillFxEngine.add(new QuadFx(VfxTextures.SLASH, true, at.x + offset.x, at.y + offset.y,
						at.z + offset.z, 4)
						.size(2.4F * scale, 2.6F * scale, 3).ratio(1.1F).color(ev.accent())
						.alpha(0.35F, 0.0F).roll(roll, roll + 0.14F));
			}
			sparks(ev, at, ev.dir(), 6, 0.3);
		} else if (BONE.equals(skill)) {
			// 骨刺：一根细亮线捅出去，尖端立一面六边当骨节
			Vec3 tip = chest.add(ev.dir().scale(2.4 * scale));
			streak(VfxTextures.STREAK, chest.add(ev.dir().scale(0.3)), tip, 0.03F, 0.16F * scale,
					ev.accent(), ev.core(), 1.0F, 4, ev.dir().scale(0.2));
			SkillFxEngine.add(new QuadFx(VfxTextures.SHIELD, true, tip.x, tip.y, tip.z, 5)
					.size(0.55F * scale, 1.05F * scale, 3).ratio(1.25F).color(ev.line())
					.alpha(0.95F, 0.0F).normal(ev.dir().x, 0.0, ev.dir().z).roll(0.0F, 0.7F));
			shards(ev, tip, 4, 0.12);
		} else if (BREAK.equals(skill)) {
			// 碎甲：五面大甲片从身体里炸出去，边飞边转
			Vec3 center = chest.add(ev.dir().scale(0.8 * scale));
			for (int i = 0; i < 5; i++) {
				double angle = Mth.TWO_PI * i / 5.0 + ev.rng().nextDouble() * 0.4;
				Vec3 side = ev.right().scale(Math.cos(angle)).add(ev.up().scale(Math.sin(angle)));
				float roll = ev.rng().nextFloat() * Mth.TWO_PI;
				SkillFxEngine.add(new QuadFx(VfxTextures.SHIELD, true,
						center.x + side.x * 0.4, center.y + side.y * 0.4, center.z + side.z * 0.4, 10)
						.size(0.9F * scale, 1.5F * scale, 8).alpha(0.95F, 0.0F).color(ev.line())
						.normal(ev.dir().x + side.x, side.y, ev.dir().z + side.z).roll(roll, roll + 2.2F)
						.motion(side.x * 0.22, side.y * 0.22, side.z * 0.22, 0.03, 0.92));
			}
			// 这一圈必须面向镜头：立环的平面由拳路决定，侧面看会缩成一根竖线
			SkillFxEngine.add(ring(center, ev.dir()).facingCamera().life(7).radius(1.0F * scale, 2.6F * scale)
					.thickness(0.5F * scale, 0.1F).alpha(0.9F, 0.0F).color(ev.accent())
					.turbulence(0.5F).build());
			sparks(ev, center, ev.dir(), 8, 0.34);
		} else if (SKIN.equals(skill)) {
			// 皮下硬化：两片薄甲贴在身上闪一下 —— 便宜、干脆，不抢连招的视线
			for (int i = 0; i < 2; i++) {
				Vec3 side = ev.right().scale(i == 0 ? -0.6D : 0.6D);
				SkillFxEngine.add(new QuadFx(VfxTextures.SHIELD, true,
						chest.x + side.x + ev.dir().x * 0.3, chest.y + 0.25, chest.z + side.z + ev.dir().z * 0.3, 6)
						.size(0.5F * scale, 0.85F * scale, 5).ratio(1.2F).alpha(0.6F, 0.0F).color(ev.line())
						.roll(-0.5F, 0.4F));
			}
			SkillFxEngine.add(ring(hit, ev.dir()).facingCamera().life(4).radius(0.12F * scale, 0.8F * scale)
					.thickness(0.18F * scale, 0.04F).alpha(0.75F, 0.0F).color(ev.core()).build());
		} else if (E_ARC.equals(skill)) {
			// 电弧鞭：一条从拳面抽到落点的长电弧，外面再套一条更松的
			Vec3 from = chest.add(ev.right().scale(-0.25));
			Vec3 to = hit.add(ev.right().scale(0.7)).add(0.0, 0.1, 0.0);
			bolt(ev, from, to, 0.11F * scale, 4, 12, 0.30F);
			bolt(ev, from.add(0.0, 0.35, 0.0), to.add(0.0, -0.15, 0.0), 0.06F * scale, 3, 9, 0.24F);
			sparks(ev, hit, ev.dir(), 8, 0.30);
		} else if (E_LANCE.equals(skill)) {
			// 电击突刺：一条笔直的雷矛，尖端炸开
			Vec3 from = chest.add(ev.dir().scale(0.35));
			Vec3 tip = chest.add(ev.dir().scale(3.6 * scale));
			bolt(ev, from, tip, 0.10F * scale, 4, 14, 0.14F);
			flash(tip, 0.5F * scale, 2.1F * scale, 2, ev.core(), 1.0F);
			SkillFxEngine.add(ring(tip, ev.dir()).facingCamera().life(4).radius(0.2F * scale, 1.2F * scale)
					.thickness(0.28F * scale, 0.05F).alpha(0.90F, 0.0F).color(ev.line()).build());
			sparks(ev, tip, ev.dir(), 10, 0.36);
		} else if (G_SLASH.equals(skill)) {
			// 风刃：一道又薄又长的弯月横切过去，后面拖一层更宽的风
			Vec3 center = chest.add(ev.dir().scale(1.4 * scale));
			windCrescent(ev, center, 2.0F * scale, 2.6F, (float) ((ev.rng().nextDouble() - 0.5D) * 0.7D), 4);
			speedLines(ev, center.add(ev.dir().scale(-0.6)), 6, 1.6F * scale, 0.5F, 0.75F);
			SkillFxEngine.add(ring(hit, ev.dir()).facingCamera().life(4).radius(0.2F * scale, 1.0F * scale)
					.thickness(0.22F * scale, 0.05F).alpha(0.80F, 0.0F).color(ev.line()).build());
		} else if (G_WALL.equals(skill)) {
			// 风压墙：一整面低而宽的风推出去（墙朝前 + 一片面向镜头的）
			Vec3 wall = chest.add(ev.dir().scale(1.1 * scale)).add(0.0, -0.25, 0.0);
			SkillFxEngine.add(new QuadFx(VfxTextures.SMOKE, false, wall.x, wall.y, wall.z, 12)
					.size(1.8F * scale, 3.2F * scale, 10).ratio(0.42F).color(ev.dust())
					.alpha(0.50F, 0.0F).fadeIn(2)
					.normal(ev.dir().x, 0.0, ev.dir().z).fan((float) ((ev.rng().nextDouble() - 0.5D) * 0.2D))
					.motion(ev.dir().x * 0.12, 0.0, ev.dir().z * 0.12, 0.0, 0.95));
			SkillFxEngine.add(new QuadFx(VfxTextures.SOFT_GLOW, true, wall.x, wall.y, wall.z, 7)
					.size(0.6F * scale, 1.4F * scale, 7).ratio(0.5F).color(ev.line()).alpha(0.50F, 0.0F));
			SkillFxEngine.add(ring(wall, ev.dir()).facingCamera().life(7).radius(0.3F * scale, 2.2F * scale)
					.thickness(0.40F * scale, 0.08F).alpha(0.85F, 0.0F).color(ev.core()).turbulence(0.4F).build());
			smokeBurst(ev, ev.ground(chest.add(ev.dir().scale(1.2 * scale))), 3);
		} else if (G_FLURRY.equals(skill)) {
			// 旋风连斩：每一下的风刃角度都不一样（三下叠起来像绞肉机），身上绕着旋尘
			Vec3 center = chest.add(ev.dir().scale(1.3 * scale));
			float tilt = (ev.rng().nextFloat() - 0.5F) * 1.1F;
			windCrescent(ev, center, 1.8F * scale, 2.2F, tilt, 3);
			vortex(ev, chest, UP, 1.6F * scale, 0.5F * scale, 6, 0.28F, ev.line());
			sparks(ev, center, ev.dir(), 5, 0.24);
		} else if (G_VACUUM.equals(skill)) {
			// 真空斩：几乎透明的一条长切线 + 切口处一道暗缝，两侧空气往缝里灌
			Vec3 seam = chest.add(ev.dir().scale(2.6 * scale));
			float roll = (ev.rng().nextFloat() - 0.5F) * 0.5F;
			// 暗缝：非加法、吃光照，看起来是真的被切开
			SkillFxEngine.add(new QuadFx(VfxTextures.CRACK, false, seam.x, seam.y, seam.z, 12)
					.size(2.6F * scale, 6.4F * scale, 3).ratio(0.22F).color(DARK).alpha(0.85F, 0.0F)
					.roll(roll, roll + 0.05F));
			SkillFxEngine.add(new QuadFx(VfxTextures.CRACK, true, seam.x, seam.y, seam.z, 8)
					.size(2.4F * scale, 6.0F * scale, 3).ratio(0.22F).color(ev.core()).alpha(0.75F, 0.0F)
					.roll(roll, roll + 0.05F));
			streak(VfxTextures.STREAK, seam.subtract(ev.right().scale(3.2F * scale)),
					seam.add(ev.right().scale(3.2F * scale)), 0.010F, 0.10F * scale,
					ev.dust(), ev.core(), 1.0F, 4, ev.dir().scale(0.05));
			intake(ev, seam, 2.4F * scale, 3, 5);
			flash(seam, 0.6F * scale, 2.6F * scale, 2, ev.core(), 1.0F);
			sparks(ev, seam, ev.dir(), 10, 0.34);
		}

		// 打得到的地方就要看得到：射程够远的技能在尽头补一个爆点，别只在近身闪一下
		if (ev.radius() >= 4.0F) {
			Vec3 far = chest.add(ev.dir().scale(Math.min(ev.radius(), 8.0F)));
			flash(far, 0.4F * scale, 1.8F * scale, 2, ev.core(), 0.90F);
			SkillFxEngine.add(ring(far, ev.dir()).facingCamera().life(4).radius(0.3F * scale, 1.4F * scale)
					.thickness(0.25F * scale, 0.05F).alpha(0.80F, 0.0F).color(ev.line()).build());
		}

		// 手持武器：刀光/风压/穿刺 —— 空手没有这一层，这是"拿不拿武器"最直白的区别
		if (ev.weapon() != WeaponStyle.UNARMED) {
			weaponStrike(ev, chest, hit);
		}

		if (G_HAMMER.equals(skill)) {
			// 重力锤：落点砸出一圈向外的重环 + 地面裂缝
			Vec3 ground = ev.ground(ev.at());
			crack(ev, ground, 2.4F * scale);
			SkillFxEngine.add(ring(ground, UP).life(10).radius(0.30F, 3.2F * scale)
					.thickness(0.60F, 0.10F).alpha(0.75F, 0.0F).color(ev.dust())
					.turbulence(0.8F).spin(0.4F).build());
			SkillFxEngine.add(ring(ground, UP).life(7).radius(0.20F, 2.2F * scale)
					.thickness(0.20F, 0.04F).alpha(0.85F, 0.0F).color(ev.accent())
					.turbulence(0.4F).build());
			shards(ev, ground, 10, 0.28);
			CameraShake.add(ground, 0.7F, 10);
		}
		if (G_CRUSH.equals(skill)) {
			// 碾压：冲击面上压出一圈向内塌缩的环
			SkillFxEngine.add(ring(hit, ev.dir()).life(5).radius(1.4F * scale, 0.25F)
					.thickness(0.10F, 0.30F).alpha(0.75F, 0.0F).color(ev.accent())
					.turbulence(0.5F).spin(1.2F).build());
		}

		if (SP_CUT.equals(skill)) {
			// 空间斩：三道直线裂缝沿视线飞出去，末端撕成 X 形裂口。
			float reach = Math.min(24.0F, (float) ev.radius());
			Vec3 end = chest.add(ev.dir().scale(reach));
			for (int i = 0; i < 3; i++) {
				Vec3 start = chest.add(ev.dir().scale((1.0 + i * 3.6) * scale));
				float roll = -0.55F + i * 0.10F;
				double speed = 1.20 - i * 0.16D;
				int life = 6 + i;
				float width = (0.9F + i * 0.28F) * scale;
				SkillFxEngine.add(new QuadFx(VfxTextures.SPACE_SLASH, true, start.x, start.y, start.z, life)
						.size(width, width * 1.15F, 4).ratio(2.8F).color(ev.core())
						.alpha(0.95F - i * 0.12F, 0.0F).roll(roll, roll + 0.10F)
						.motion(ev.dir().x * speed, ev.dir().y * speed, ev.dir().z * speed,
								0.0D, 1.0D));
				SkillFxEngine.add(new QuadFx(VfxTextures.SPACE_SLASH, true, start.x, start.y, start.z, life)
						.size(width * 1.30F, width * 1.50F, 4).ratio(2.8F).color(ev.accent())
						.alpha(0.28F - i * 0.04F, 0.0F).roll(roll, roll + 0.10F)
						.motion(ev.dir().x * speed, ev.dir().y * speed, ev.dir().z * speed,
								0.0D, 1.0D));
			}
			// 沿切开的空间留三处裂痕：强调"空间被撕开"，而不是飞过去一团光
			for (int i = 0; i < 3; i++) {
				Vec3 at = chest.add(ev.dir().scale(reach * (0.30F + i * 0.22F)));
				SkillFxEngine.add(new QuadFx(VfxTextures.CRACK, true, at.x, at.y, at.z, 5)
						.size(0.35F * scale, 1.2F * scale, 4).color(ev.line())
						.normal(ev.dir().x, ev.dir().y, ev.dir().z)
						.alpha(0.45F, 0.0F).roll(ev.rng().nextFloat() * Mth.TWO_PI,
								ev.rng().nextFloat() * Mth.TWO_PI));
			}
			// 末端：X 形撕口 + 中央竖裂 + 一层暗腔
			for (int i = 0; i < 2; i++) {
				float roll = i == 0 ? 0.62F : -0.62F;
				SkillFxEngine.add(new QuadFx(VfxTextures.SPACE_SLASH, true, end.x, end.y, end.z, 7)
						.size(1.2F * scale, 1.5F * scale, 5).ratio(3.0F).color(ev.core())
						.alpha(0.92F, 0.0F).roll(roll, roll + 0.15F));
			}
			SkillFxEngine.add(new QuadFx(VfxTextures.SPACE_SLASH, true, end.x, end.y, end.z, 8)
					.size(1.35F * scale, 1.70F * scale, 5).ratio(3.4F).color(ev.accent())
					.alpha(0.45F, 0.0F).roll(0.0F, 0.0F));
			SkillFxEngine.add(new QuadFx(VfxTextures.SMOKE, false, end.x, end.y, end.z, 7)
					.size(1.5F * scale, 1.9F * scale, 4).ratio(3.2F)
					.color(0.03F, 0.03F, 0.06F).alpha(0.55F, 0.0F).roll(0.0F, 0.0F));
			flash(end, 0.5F * scale, 2.0F * scale, 4, ev.core(), 0.85F);
			glassShards(ev, end, 14, 0.46);
			motes(ev, end, 14, 1.5, new Vec3(0.0, 0.05, 0.0), -0.05, 0.55F);
			if (ev.self()) {
				ScreenFlash.trigger(ev.accent(), 0.09F, 3);
			}
			CameraShake.add(chest, 0.55F, 9);
		}


		if (U_BIND.equals(skill)) {
			// 影缚：地面伸出数条暗触须，缠向目标方向
			Vec3 ground = ev.ground(ev.at());
			for (int i = 0; i < 5; i++) {
				double angle = Mth.TWO_PI * i / 5 + ev.rng().nextDouble() * 0.5;
				Vec3 side = new Vec3(Math.cos(angle), 0.0, Math.sin(angle)).scale(0.35 * scale);
				streak(VfxTextures.SOFT_GLOW, ground.add(side),
						hit.subtract(side.scale(0.6)), 0.02F, 0.10F * scale,
						ev.accent(), ev.core(), 0.70F, 4, side.scale(0.05));
			}
			SkillFxEngine.add(ring(ground, UP).life(6).radius(0.4F, 1.6F * scale)
					.thickness(0.16F, 0.03F).alpha(0.55F, 0.0F).color(ev.dust())
					.turbulence(0.7F).build());
		}
		if (U_BLADES.equals(skill)) {
			// 影刃：四道暗紫月牙前后叠着斩
			for (int i = 0; i < 4; i++) {
				Vec3 at = chest.add(ev.dir().scale((0.6 + i * 0.55) * scale));
				SkillFxEngine.add(ring(at, ev.dir()).facingCamera().life(3 + i % 2)
						.radius(0.5F * scale, (0.9F + i * 0.18F) * scale)
						.thickness(0.18F * scale, 0.03F)
						.alpha(0.80F - i * 0.14F, 0.0F)
						.color(i % 2 == 0 ? ev.accent() : ev.core())
						.sweep(-1.1F, 1.1F).arcOffset(i % 2 == 0 ? -0.4F : 0.4F)
						.taper().spin(1.0F).build());
			}
			SkillFxEngine.add(new QuadFx(VfxTextures.SMOKE, false, hit.x, hit.y, hit.z, 4)
					.size(0.4F * scale, 1.0F * scale, 4).color(0.16F, 0.13F, 0.24F).alpha(0.40F, 0.0F));
		}

		if (S_LANCE.equals(skill)) {
			// 音矛：四道声波前压着推出去，越远越淡
			for (int i = 0; i < 4; i++) {
				Vec3 at = chest.add(ev.dir().scale((1.0 + i * 1.7) * scale));
				float reach = (0.45F + i * 0.85F) * scale;
				SkillFxEngine.add(ring(at, ev.dir()).life(3 + i % 2)
						.radius(reach * 0.35F, reach).thickness(0.20F * scale, 0.03F)
						.alpha(0.85F - i * 0.13F, 0.0F)
						.color(i % 2 == 0 ? ev.core() : ev.accent())
						.turbulence(0.30F).spin(0.6F).build());
				SkillFxEngine.add(ring(at, ev.dir()).facingCamera().life(3)
						.radius(reach * 0.25F, reach * 0.95F).thickness(0.08F * scale, 0.02F)
						.alpha(0.40F, 0.0F).color(ev.line()).build());
			}
			speedLines(ev, chest.add(ev.dir().scale(0.6)), 8, 2.2F * scale, 0.4F, 0.70F);
		}

		if (S_FLURRY.equals(skill)) {
			// 超频连打：五道横向月牙叠着推出去，越远越薄 —— 一眼看出这是"很多下"而不是一拳
			for (int i = 0; i < 5; i++) {
				Vec3 at = chest.add(ev.dir().scale((0.7 + i * 0.36) * scale));
				float reach = (0.55F + i * 0.16F) * scale;
				SkillFxEngine.add(ring(at, ev.dir()).facingCamera()
						.life(3 + i % 2).radius(0.24F * scale, reach)
						.thickness(0.20F * scale, 0.04F)
						.alpha(0.85F - i * 0.09F, 0.0F)
						.color(i % 2 == 0 ? ev.core() : ev.accent())
						.sweep(-1.1F, 1.1F).arcOffset(i % 2 == 0 ? -0.35F : 0.35F)
						.taper().spin(0.8F).build());
				Vec3 across = ev.right().scale((i % 2 == 0 ? -1.0 : 1.0) * 0.55);
				streak(VfxTextures.STREAK, at.add(across), at.subtract(across),
						0.010F, 0.05F, ev.accent(), ev.core(), 0.80F, 3, ev.dir().scale(0.20));
			}
			speedLines(ev, chest.add(ev.dir().scale(0.4)), 9, 2.0F * scale, 0.45F, 0.75F);
		}

		if (ev.self()) {
			ScreenFlash.trigger(ev.accent(), (guard ? 0.22F : 0.12F) * Math.min(scale, 1.5F), 3);
		}
		CameraShake.add(hit, (guard ? 0.40F : 0.20F) * scale, 4, ev.dir());
	}

	// ------------------------------------------------------------------
	// 出手（周身）
	// ------------------------------------------------------------------

	private static void burst(Ev ev, ResourceLocation skill) {
		float scale = ev.scale();
		float radius = Math.max(1.5F, ev.radius());
		Vec3 feet = ev.at();
		Vec3 chest = ev.chest();
		boolean quake = QUAKE.equals(skill);
		boolean shock = SHOCK.equals(skill);
		float shrink = ev.firstPerson() ? 0.7F : 1.0F;

		if (near(ev)) {
			ScreenImpactFx.trigger(0.22F + 0.08F * Math.min(scale, 1.6F), 4);
		}

		// 地皮上的冲击环：主环快而亮，外圈慢而厚（扬起的尘）
		SkillFxEngine.add(ring(feet.add(0.0, 0.05, 0.0), UP).life(8).radius(0.3F, radius)
				.thickness(0.50F, 0.16F).alpha(0.95F, 0.0F).color(ev.accent()).turbulence(0.55F).spin(0.12F)
				.build());
		SkillFxEngine.add(ring(feet.add(0.0, 0.14, 0.0), UP).life(13).radius(0.2F, radius * 0.78F)
				.thickness(0.9F, 0.45F).alpha(0.36F, 0.0F).color(ev.dust()).turbulence(0.75F).spin(-0.09F)
				.build());
		flash(chest, 0.7F * scale * shrink, 2.5F * scale * shrink, 2, ev.core(), 1.0F);
		glow(chest, 0.5F * scale, 2.1F * scale * shrink, 3, 4, ev.accent(), 0.55F, 0.0F);
		dustWall(ev, feet, radius, 22);
		embers(ev, chest.subtract(0.0, 0.6, 0.0), UP, 10, 0.30);

		if (quake) {
			// 地裂：暗缝留很久，烧红的那一层很快熄掉；再贴地铺一层爆闪
			crack(ev, feet, radius * 0.92F);
			SkillFxEngine.add(new QuadFx(VfxTextures.FLASH, true, feet.x, feet.y + 0.08, feet.z, 3)
					.ground().size(1.2F * scale, 3.2F * scale, 3).color(ev.core()).alpha(0.85F, 0.0F));
			shards(ev, feet, 26, 0.34);
			motes(ev, feet.add(0.0, 0.2, 0.0), 16, 1.2, new Vec3(0.0, 0.05, 0.0), 0.22, 0.6F);
		} else if (shock) {
			// 球形冲击罩从身体里撑出去
			SkillFxEngine.add(new SphereShellFx(VfxTextures.SMOKE, chest.x, chest.y, chest.z, 8,
					0.5F, radius, 0.85F, ev.accent()[0], ev.accent()[1], ev.accent()[2]));
			// 胸口高度的一圈 + 一圈面向镜头的（立环的平面由施法朝向决定，侧面看是一条线，不画面向镜头就没有那一圈）
			SkillFxEngine.add(ring(chest, UP).life(9).radius(0.3F, radius * 0.82F).thickness(0.34F, 0.08F)
					.alpha(0.60F, 0.0F).color(ev.line()).turbulence(0.5F).build());
			SkillFxEngine.add(ring(chest, ev.dir()).facingCamera().life(7).radius(0.3F, radius * 0.45F)
					.thickness(0.3F, 0.08F).alpha(0.80F, 0.0F).color(ev.accent()).turbulence(0.4F).build());
			// 碎裂的甲片四散
			hexShards(ev, chest, 12);
			shards(ev, chest, 10, 0.30);
		} else if (BODY.equals(skill)) {
			// 甲壳三连震：每一下都从身体里撑出一层硬壳，甲片崩出去，脚下细裂
			SkillFxEngine.add(new SphereShellFx(VfxTextures.SMOKE, chest.x, chest.y, chest.z, 8,
					0.6F, radius * 0.95F, 0.80F, ev.core()[0], ev.core()[1], ev.core()[2]));
			SkillFxEngine.add(ring(chest, UP).life(7).radius(0.3F, radius * 0.86F).thickness(0.30F, 0.08F)
					.alpha(0.55F, 0.0F).color(ev.line()).turbulence(0.5F).build());
			hexShards(ev, chest, 12);
			shards(ev, chest, 8, 0.26);
			crack(ev, feet, radius * 0.62F);
		}

		// 气流一系：周身技能是"卷"而不是"炸"
		if (isGale(skill)) {
			if (G_STEP.equals(skill)) {
				// 踏风：脚下风炸开，再向上抽起三道气柱
				Vec3 base = ev.ground(feet);
				SkillFxEngine.add(ring(base, UP).life(8).radius(0.2F, 2.6F * scale).thickness(0.5F, 0.1F)
						.alpha(0.90F, 0.0F).color(ev.line()).turbulence(0.5F).spin(1.4F).build());
				for (int i = 0; i < 3; i++) {
					double angle = Mth.TWO_PI * i / 3.0;
					Vec3 side = new Vec3(Math.cos(angle), 0.0, Math.sin(angle)).scale(0.5);
					streak(VfxTextures.SOFT_GLOW, base.add(side), base.add(side).add(0.0, 2.2, 0.0),
							0.03F, 0.18F * scale, ev.dust(), ev.line(), 0.50F, 6, new Vec3(0.0, 0.22, 0.0));
				}
				SkillFxEngine.add(new SphereShellFx(VfxTextures.SMOKE, chest.x, chest.y, chest.z, 6,
						0.5F, radius, 0.50F, ev.line()[0], ev.line()[1], ev.line()[2]));
				motes(ev, base, 12, 1.0, new Vec3(0.0, 0.12, 0.0), 0.10, 0.55F);
			} else if (G_BIND.equals(skill)) {
				// 风缚：三层反向旋转的涡环从外往内收，地上一圈尘被拎起来
				Vec3 base = ev.ground(feet);
				vortex(ev, chest.add(0.0, 0.35, 0.0), UP, radius * 1.1F, radius * 0.55F, 9, 0.55F, ev.line());
				vortex(ev, chest.subtract(0.0, 0.45, 0.0), UP, radius * 0.95F, radius * 0.45F, 9, 0.45F,
						ev.accent());
				vortex(ev, base.add(0.0, 0.06, 0.0), UP, radius * 1.25F, radius * 0.7F, 10, 0.40F, ev.dust());
				intake(ev, chest, radius * 1.1F, 5, 7);
				dustWall(ev, feet, radius, 16);
			}
		}

		// 电流一系：周身形技能各有各的放电方式
		if (ev.electric()) {
			if (E_CAGE.equals(skill)) {
				// 静电屏障：一圈雷柱围住自己，壳从身体里撑出来
				Vec3 base = ev.ground(feet);
				int pillars = 8;
				for (int i = 0; i < pillars; i++) {
					double angle = Mth.TWO_PI * i / pillars + ev.rng().nextDouble() * 0.25;
					Vec3 side = new Vec3(Math.cos(angle), 0.0, Math.sin(angle)).scale(radius * 0.62);
					bolt(ev, base.add(side).add(0.0, 0.05, 0.0), base.add(side).add(0.0, 2.0, 0.0),
							0.06F * scale, 6, 6, 0.10F);
				}
				SkillFxEngine.add(new SphereShellFx(VfxTextures.SMOKE, chest.x, chest.y, chest.z, 7,
						0.4F, radius * 0.9F, 0.55F, ev.line()[0], ev.line()[1], ev.line()[2]));
			} else if (E_FIELD.equals(skill)) {
				// 麻痹场：贴地一圈电环，再从脚下抽出电弧扫向圈上
				Vec3 base = ev.ground(feet);
				SkillFxEngine.add(ring(base, UP).life(9).radius(0.3F, radius * 0.95F).thickness(0.55F, 0.12F)
						.alpha(0.85F, 0.0F).color(ev.accent()).turbulence(0.8F).build());
				for (int i = 0; i < 7; i++) {
					double angle = Mth.TWO_PI * i / 7.0 + ev.rng().nextDouble() * 0.3;
					Vec3 side = new Vec3(Math.cos(angle), 0.0, Math.sin(angle)).scale(radius * 0.85);
					bolt(ev, base.add(0.0, 0.15, 0.0), base.add(side).add(0.0, 0.05, 0.0),
							0.05F * scale, 5, 8, 0.18F);
				}
				sparks(ev, chest, UP, 12, 0.22);
			} else if (E_STORM.equals(skill)) {
				// 雷暴：天上五道雷柱砸下来，每道落点炸一圈
				for (int i = 0; i < 5; i++) {
					double angle = Mth.TWO_PI * i / 5.0 + ev.rng().nextDouble() * 0.4;
					double dist = radius * (0.25 + ev.rng().nextDouble() * 0.75);
					Vec3 side = new Vec3(Math.cos(angle), 0.0, Math.sin(angle)).scale(dist);
					Vec3 ground = ev.ground(feet.add(side));
					bolt(ev, ground.add(0.0, 9.0, 0.0), ground, 0.22F * scale, 5, 16, 0.55F);
					SkillFxEngine.add(ring(ground, UP).life(7).radius(0.2F, 2.3F).thickness(0.4F, 0.12F)
							.alpha(0.85F, 0.0F).color(ev.core()).turbulence(0.5F).build());
					flash(ground.add(0.0, 0.3, 0.0), 0.6F, 2.4F, 2, ev.core(), 1.0F);
					embers(ev, ground.add(0.0, 0.2, 0.0), UP, 4, 0.2);
				}
				CameraShake.add(feet, 0.8F * Math.min(scale, 1.8F), 10);
			}
		}

		if (SP_LOCK.equals(skill)) {
			// 空间锁：周身六面棱片排成一圈，向中心合拢
			float reach = Math.min(5.0F, radius);
			for (int i = 0; i < 6; i++) {
				double angle = Mth.TWO_PI * i / 6.0;
				Vec3 side = new Vec3(Math.cos(angle), 0.0, Math.sin(angle));
				Vec3 at2 = feet.add(side.scale(reach * 0.78)).add(0.0, 1.0, 0.0);
				SkillFxEngine.add(new QuadFx(VfxTextures.SHIELD, true, at2.x, at2.y, at2.z, 7)
						.size(0.7F * scale, 1.1F * scale, 6).color(ev.line()).alpha(0.70F, 0.0F)
						.normal(side.x, 0.0, side.z).roll(0.1F, -0.2F)
						.motion(-side.x * 0.06, 0.0, -side.z * 0.06, 0.0, 1.0));
			}
			SkillFxEngine.add(ring(feet.add(0.0, 0.06, 0.0), UP).life(8).radius(0.3F, reach)
					.thickness(0.12F, 0.02F).alpha(0.60F, 0.0F).color(ev.core()).spin(0.6F).build());
			glassShards(ev, feet.add(0.0, 0.6, 0.0), 10, 0.40);
			if (ev.self()) {
				ScreenFlash.trigger(ev.accent(), 0.12F, 3);
			}
			CameraShake.add(feet, 0.35F, 7);
		}

		if (S_BURST.equals(skill)) {
			// 共振爆破：三重声环 + 声波球壳
			float reach = Math.min(8.0F, radius);
			for (int i = 0; i < 3; i++) {
				SkillFxEngine.add(ring(feet.add(0.0, 0.06 + i * 0.05, 0.0), UP).life(8 + i)
						.radius(0.30F, reach * (0.65F + i * 0.15F))
						.thickness(0.55F - i * 0.13F, 0.05F)
						.alpha(0.85F - i * 0.18F, 0.0F)
						.color(i == 0 ? ev.core() : ev.accent())
						.turbulence(0.6F).spin(1.1F).build());
			}
			SkillFxEngine.add(new SphereShellFx(VfxTextures.SOFT_GLOW, chest.x, chest.y, chest.z, 9,
					0.4F, reach * 0.75F, 0.22F, ev.accent()[0], ev.accent()[1], ev.accent()[2]));
			if (ev.self()) {
				ScreenFlash.trigger(ev.accent(), 0.16F, 4);
			}
			CameraShake.add(feet, 0.60F, 10);
		}

		// 周身类技能也吃武器外观：横扫一圈时刀光跟着扫出去
		if (ev.weapon() != WeaponStyle.UNARMED) {
			weaponStrike(ev, chest, chest.add(ev.dir().scale(radius * 0.5)));
		}

		if (ev.self()) {
			ScreenFlash.trigger(ev.accent(), (quake ? 0.24F : 0.18F) * Math.min(scale, 1.5F), 3);
		}
		CameraShake.add(feet, 0.60F * Math.min(scale, 1.6F), 9);
	}

	// ------------------------------------------------------------------
	// 命中
	// ------------------------------------------------------------------

	private static void hit(Ev ev, ResourceLocation skill) {
		float scale = ev.scale();
		Vec3 at = ev.at();
		Vec3 dir = ev.dir();
		boolean stone = SHOCK.equals(skill) || GUARD.equals(skill) || ev.isStone();
		// 连击热度：本地玩家连着打中时，这一下更重、更亮。别的玩家的命中不涨本地热度。
		float heat = 0.0F;
		if (ev.self()) {
			ComboHeat.pulse(ev.level().getGameTime());
			heat = ComboHeat.heat();
		}

		if (near(ev)) {
			ScreenImpactFx.trigger(0.18F + 0.10F * Math.min(scale, 1.8F), 3);
			// 冲击帧：白闪 + 放射速度线，按伤害与连击热度决定强度
			float weight = Mth.clamp(0.30F + 0.055F * ev.power() + 0.18F * heat, 0.0F, 0.92F);
			ScreenHitFrameFx.trigger(weight, ev.power() >= 9.0F ? 4 : 3);
			// 镜头推一下：全项目唯一改 FOV 的地方，只在命中时
			if (DshClientConfig.hitStop()) {
				FovPunch.kick(Mth.clamp(0.45F + 0.060F * ev.power() + 0.24F * heat, 0.40F, 1.35F),
						ev.power() >= 9.0F ? 4 : 3);
				ScreenFlash.trigger(ev.core(), 0.07F + 0.05F * heat, 2);
				// 命中方向上的镜头被推一下：正面吃拳时镜头往后缩
				CameraShake.add(at, 0.26F + 0.14F * heat, ev.power() >= 9.0F ? 6 : 4, dir);
			}
		}

		// 核心爆闪 + 垂直于击退方向的冲击环，外面再套一圈尘
		flash(at, 0.6F * scale, (1.9F + 0.35F * heat) * scale, 2, ev.core(), 1.0F);
		SkillFxEngine.add(ring(at, dir).life(6).radius(0.25F * scale, 1.9F * scale)
				.thickness((0.24F + 0.06F * heat) * scale, 0.06F).alpha(0.95F, 0.0F).color(ev.accent())
				.turbulence(0.16F).spin(0.3F)
				.motion(dir.x * 0.12, dir.y * 0.12, dir.z * 0.12).build());
		SkillFxEngine.add(ring(at, dir).life(10).radius(0.15F * scale, 1.25F * scale)
				.thickness(0.5F * scale, 0.25F).alpha(0.30F, 0.0F).color(ev.dust()).turbulence(0.8F).build());
		// 面向镜头的一圈：这是"打中了"最直白的那一笔，任何角度都得是正圆
		SkillFxEngine.add(ring(at, dir).facingCamera().life(6).radius(0.20F * scale, 1.55F * scale)
				.thickness(0.26F * scale, 0.07F).alpha(0.95F, 0.0F).color(ev.core()).turbulence(0.10F).build());

		// 放射状的速度线：贴着冲击面往外炸
		int spokes = Math.max(1, Math.round(7 * density()));
		for (int i = 0; i < spokes; i++) {
			double angle = Mth.TWO_PI * i / spokes + ev.rng().nextDouble() * 0.5;
			Vec3 outward = ev.right().scale(Math.cos(angle)).add(ev.up().scale(Math.sin(angle)));
			Vec3 from = at.add(outward.scale(0.12)).add(dir.scale(0.05));
			Vec3 to = at.add(outward.scale((0.85 + ev.rng().nextDouble() * 0.5) * scale));
			streak(VfxTextures.STREAK, from, to, 0.012F, 0.05F, ev.core(), ev.accent(), 0.95F, 3,
					outward.scale(0.07));
		}

		// 火星：会落地的小火花 + 一束加法发光的拖尾
		embers(ev, at, dir, 9, 0.26);
		sparks(ev, at, dir, 8, 0.34);
		smokeBurst(ev, at, 4);
		motes(ev, at, 6, 0.35, new Vec3(dir.x * 0.08, 0.03, dir.z * 0.08), 0.10, 0.55F);

		if (stone) {
			shards(ev, at, 10, 0.26);
		}
		if (QUAKE.equals(skill)) {
			// 被震起的人脚下扬起一圈土
			Vec3 low = ev.ground(at);
			SkillFxEngine.add(ring(low, UP).life(8).radius(0.2F, 1.5F * scale).thickness(0.35F, 0.10F)
					.alpha(0.55F, 0.0F).color(ev.dust()).turbulence(0.6F).build());
			motes(ev, low, 8, 0.6, new Vec3(0.0, 0.06, 0.0), 0.14, 0.6F);
		}
		if (GUARD.equals(skill)) {
			// 落点下面的地面也裂开
			float roll = ev.rng().nextFloat() * Mth.TWO_PI;
			Vec3 ground = ev.ground(at);
			SkillFxEngine.add(groundCrack(ground, 2.0F * scale, 70, roll, false, DARK).alpha(0.85F, 0.0F));
			SkillFxEngine.add(groundCrack(ground.add(0.0, 0.005, 0.0), 2.0F * scale, 12, roll, true, ev.accent())
					.alpha(0.70F, 0.0F));
		}
		if (SLAM.equals(skill)) {
			// 被砸起来的人：脚下一圈地环，尘土往上扬
			Vec3 ground = ev.ground(at);
			SkillFxEngine.add(ring(ground, UP).life(8).radius(0.2F, 1.7F * scale).thickness(0.4F, 0.1F)
					.alpha(0.6F, 0.0F).color(ev.dust()).turbulence(0.6F).build());
			motes(ev, ground, 10, 0.6, new Vec3(0.0, 0.10, 0.0), 0.10, 0.6F);
			streak(VfxTextures.SOFT_GLOW, at.add(0.0, -0.6, 0.0), at.add(0.0, 1.0, 0.0), 0.04F, 0.22F * scale,
					ev.dust(), ev.core(), 0.55F, 5, new Vec3(0.0, 0.2, 0.0));
		}
		if (RIFT.equals(skill)) {
			// 裂口正好开在目标身上：胸前再来一道，碎石跟着掉
			float roll = (ev.rng().nextFloat() - 0.5F) * 1.2F;
			SkillFxEngine.add(new QuadFx(VfxTextures.CRACK, true, at.x, at.y, at.z, 8)
					.size(0.8F * scale, 1.7F * scale, 5).ratio(0.75F).color(ev.accent()).alpha(0.8F, 0.0F)
					.roll(roll, roll + 0.2F));
			shards(ev, at, 8, 0.30);
		}
		if (SAVAGE.equals(skill)) {
			// 爪痕留在身上
			float base = (ev.rng().nextFloat() - 0.5F) * 1.4F;
			for (int i = 0; i < 3; i++) {
				float roll = base + i * 0.3F;
				SkillFxEngine.add(new QuadFx(VfxTextures.SLASH, true, at.x, at.y, at.z, 6)
						.size(0.7F * scale, 1.1F * scale, 4).ratio(1.1F).color(ev.core(), ev.accent())
						.alpha(0.95F, 0.0F).roll(roll, roll + 0.2F));
			}
		}
		if (BREAK.equals(skill)) {
			// 破甲：甲片从被打的地方崩开，地上留一道裂
			hexShards(ev, at, 8);
			Vec3 ground = ev.ground(at);
			SkillFxEngine.add(groundCrack(ground, 2.6F * scale, 70, ev.rng().nextFloat() * Mth.TWO_PI, false, DARK)
					.alpha(0.80F, 0.0F));
		}

		// 气流命中：一道短切口 + 一小圈风，把"被切开"读出来
		if (isGale(skill)) {
			SkillFxEngine.add(new QuadFx(VfxTextures.SLASH, true, at.x, at.y, at.z, 4)
					.size(0.9F * scale, 1.7F * scale, 3).ratio(1.0F).color(ev.core(), ev.line())
					.alpha(0.95F, 0.0F).roll(ev.rng().nextFloat() * 1.2F, 0.0F));
			SkillFxEngine.add(ring(at, dir).facingCamera().life(3).radius(0.2F * scale, 1.0F * scale)
					.thickness(0.20F * scale, 0.05F).alpha(0.80F, 0.0F).color(ev.line()).build());
			sparks(ev, at, dir, 4, 0.20);
		}

		// 电流命中：一道电弧从施法者身上连到目标身上（连锁闪电的"连着打"就是靠这个读出来的）
		if (ev.electric()) {
			bolt(ev, ev.casterAt(), at, 0.08F * scale, 3, 10, 0.22F);
			sparks(ev, at, dir, 5, 0.22);
			SkillFxEngine.add(ring(at, dir).facingCamera().life(3).radius(0.2F * scale, 0.95F * scale)
					.thickness(0.22F * scale, 0.05F).alpha(0.80F, 0.0F).color(ev.line()).build());
		}

		// 武器自带的命中签名：刃是交叉刀光，钝是闷震，柄是穿透
		switch (ev.weapon()) {
			case BLADE -> {
				float base = (ev.rng().nextFloat() - 0.5F) * 1.4F;
				for (int i = 0; i < 2; i++) {
					float roll = base + i * 0.9F;
					SkillFxEngine.add(new QuadFx(VfxTextures.SLASH, true, at.x, at.y, at.z, 4)
							.size(1.1F * scale, 1.9F * scale, 3).ratio(1.0F).color(ev.core(), ev.line())
							.alpha(0.95F, 0.0F).roll(roll, roll + 0.2F));
				}
			}
			case BLUNT -> {
				SkillFxEngine.add(ring(at, dir).life(5).radius(0.3F * scale, 1.7F * scale)
						.thickness(0.4F * scale, 0.12F).alpha(0.45F, 0.0F).color(ev.dust())
						.turbulence(0.5F).build());
				shards(ev, at, 4, 0.20);
			}
			case POLEARM -> {
				Vec3 through = at.add(dir.scale(1.1 * scale));
				streak(VfxTextures.STREAK, at.subtract(dir.scale(0.8)), through, 0.02F, 0.12F * scale,
						ev.accent(), ev.core(), 1.0F, 3, dir.scale(0.35));
			}
			case UNARMED -> {
			}
		}

		if (G_HAMMER.equals(skill)) {
			// 被砸中的目标脚下再补一圈压力环
			Vec3 ground = ev.ground(at);
			SkillFxEngine.add(ring(ground, UP).life(8).radius(0.25F, 2.0F * scale)
					.thickness(0.40F, 0.08F).alpha(0.60F, 0.0F).color(ev.dust())
					.turbulence(0.7F).build());
			motes(ev, ground, 8, 1.4, new Vec3(0.0, 0.08, 0.0), 0.12, 0.55F);
		}
		if (G_CRUSH.equals(skill)) {
			// 重力碾压：从地面升起一道下压的柱子
			Vec3 ground = ev.ground(at);
			for (int i = 0; i < 3; i++) {
				SkillFxEngine.add(ring(ground, UP).life(4 + i)
						.radius((0.3F + i * 0.32F) * scale, (1.4F + i * 0.2F) * scale)
						.thickness(0.26F, 0.05F).alpha(0.70F - i * 0.15F, 0.0F)
						.color(i == 0 ? ev.core() : ev.accent()).turbulence(0.5F).spin(0.6F).build());
			}
			streak(VfxTextures.SOFT_GLOW, ground, at.add(0.0, 0.4, 0.0), 0.07F * scale, 0.02F,
					ev.accent(), ev.core(), 0.55F, 4, new Vec3(0.0, 0.18, 0.0));
			SkillFxEngine.add(ring(at, UP).life(6).radius(0.15F, 1.7F * scale)
					.thickness(0.36F, 0.06F).alpha(0.75F, 0.0F).color(ev.accent())
					.turbulence(0.6F).build());
		}

		if (SP_CUT.equals(skill)) {
			// 空间斩命中：目标身上被撕开两道交叉裂口，中央是一道竖直暗腔。
			for (int i = 0; i < 2; i++) {
				float roll = i == 0 ? 0.60F : -0.60F;
				SkillFxEngine.add(new QuadFx(VfxTextures.SPACE_SLASH, true, at.x, at.y, at.z, 5 + i)
						.size(1.0F * scale, 1.25F * scale, 4).ratio(2.8F).color(ev.core())
						.alpha(0.95F, 0.0F).roll(roll, roll + 0.12F));
				SkillFxEngine.add(new QuadFx(VfxTextures.SPACE_SLASH, true, at.x, at.y, at.z, 5 + i)
						.size(1.25F * scale, 1.50F * scale, 4).ratio(2.8F).color(ev.accent())
						.alpha(0.30F, 0.0F).roll(roll, roll + 0.12F));
			}
			SkillFxEngine.add(new QuadFx(VfxTextures.SMOKE, false, at.x, at.y, at.z, 6)
					.size(1.3F * scale, 1.6F * scale, 4).ratio(2.8F)
					.color(0.03F, 0.03F, 0.06F).alpha(0.50F, 0.0F));
			flash(at, 0.45F * scale, 1.6F * scale, 3, ev.core(), 0.80F);
			SkillFxEngine.add(new QuadFx(VfxTextures.CRACK, true, at.x, at.y, at.z, 6)
					.size(0.5F * scale, 1.9F * scale, 4).color(ev.core())
					.normal(dir.x, dir.y, dir.z).alpha(0.85F, 0.0F)
					.roll(ev.rng().nextFloat() * Mth.TWO_PI,
							ev.rng().nextFloat() * Mth.TWO_PI));
			SkillFxEngine.add(ring(at, UP).life(7).radius(0.25F, 1.8F * scale)
					.thickness(0.12F, 0.02F).alpha(0.55F, 0.0F).color(ev.core())
					.turbulence(0.4F).build());
			glassShards(ev, at, 16, 0.40);
			sparks(ev, at, dir, 8, 0.28);
			if (ev.self()) {
				ScreenFlash.trigger(ev.accent(), 0.08F, 2);
			}
			CameraShake.add(at, 0.60F, 8);
		}

		if (U_BIND.equals(skill)) {
			// 影缚命中：目标脚下升起暗触须，身上再套一圈暗环
			Vec3 ground = ev.ground(at);
			for (int i = 0; i < 6; i++) {
				double angle = Mth.TWO_PI * i / 6 + ev.rng().nextDouble() * 0.4;
				Vec3 side = new Vec3(Math.cos(angle), 0.0, Math.sin(angle)).scale(0.45 * scale);
				streak(VfxTextures.SOFT_GLOW, ground.add(side), at.add(0.0, 0.2, 0.0),
						0.02F, 0.09F * scale, ev.accent(), ev.core(), 0.65F, 4, new Vec3(0.0, 0.14, 0.0));
			}
			SkillFxEngine.add(ring(ground, UP).life(6).radius(0.3F, 1.8F * scale)
					.thickness(0.18F, 0.04F).alpha(0.55F, 0.0F).color(ev.dust()).turbulence(0.7F).build());
			SkillFxEngine.add(new QuadFx(VfxTextures.SMOKE, false, ground.x, ground.y + 0.5, ground.z, 5)
					.size(0.5F * scale, 1.4F * scale, 5).color(0.16F, 0.13F, 0.24F).alpha(0.45F, 0.0F));
		}
		if (U_BLADES.equals(skill)) {
			// 影刃命中：暗紫月牙炸开 + 黑烟
			SkillFxEngine.add(ring(at, ev.dir()).facingCamera().life(5)
					.radius(0.3F * scale, 1.6F * scale).thickness(0.20F, 0.03F)
					.alpha(0.85F, 0.0F).color(ev.accent()).sweep(-1.2F, 1.2F).taper().build());
			SkillFxEngine.add(new QuadFx(VfxTextures.SMOKE, false, at.x, at.y, at.z, 5)
					.size(0.4F * scale, 1.3F * scale, 5).color(0.16F, 0.13F, 0.24F).alpha(0.55F, 0.0F));
			sparks(ev, at, dir, 5, 0.22);
		}

		if (S_LANCE.equals(skill)) {
			for (int i = 0; i < 2; i++) {
				SkillFxEngine.add(ring(at, ev.dir()).facingCamera().life(4 + i)
						.radius(0.25F * scale, (1.1F + i * 0.5F) * scale)
						.thickness(0.18F, 0.03F).alpha(0.8F - i * 0.2F, 0.0F)
						.color(i == 0 ? ev.core() : ev.accent()).spin(1.0F).build());
			}
		}
		if (S_MARK.equals(skill)) {
			// 只补一下命中闪光；层数由 MARK 事件单独画，避免"每层都画成三层"
			glow(at, 0.20F * scale, 0.80F * scale, 3, 4, ev.accent(), 0.40F, 0.0F);
			streak(VfxTextures.SOFT_GLOW, at.subtract(0.0, 0.6, 0.0), at.add(0.0, 0.5, 0.0),
					0.05F, 0.02F, ev.accent(), ev.core(), 0.45F, 4, new Vec3(0.0, 0.12, 0.0));
		}
		if (S_BURST.equals(skill)) {
			SkillFxEngine.add(ring(at, UP).life(7).radius(0.2F, 1.8F * scale)
					.thickness(0.35F, 0.06F).alpha(0.85F, 0.0F).color(ev.core())
					.turbulence(0.5F).spin(0.8F).build());
			flash(at, 0.5F * scale, 1.6F * scale, 3, ev.core(), 0.80F);
			CameraShake.add(at, 0.50F, 8);
		}

		if (S_FLURRY.equals(skill)) {
			// 每一下都补两道横向拉丝：连续命中时像一片被打散的光
			for (int i = 0; i < 2; i++) {
				Vec3 side = ev.right().scale((i == 0 ? -1.0 : 1.0) * 0.55 * scale);
				streak(VfxTextures.STREAK, at.add(side.scale(-0.6)), at.add(side.scale(0.6)),
						0.012F, 0.06F, ev.accent(), ev.core(), 0.90F, 3, dir.scale(0.12));
			}
			flash(at, 0.25F * scale, 1.0F * scale, 3, ev.accent(), 0.50F);
		}

		// 镜头震动在内部按离本地玩家的距离衰减
		CameraShake.add(at, 0.45F * Math.min(scale, 1.6F), 6, dir);
	}

	// ------------------------------------------------------------------
	// 重力场
	// ------------------------------------------------------------------

	/**
	 * 重力井/事件视界的持续脉冲。
	 *
	 * <p>持续力场没有"一次画完"这种东西，所以服务端每 4 tick 报一次脉冲：
	 * 贴地漩涡向里收、外围光带向中心扯、中心一颗暗核。
	 * 事件视界多一层黑紫球壳；{@code phase <= 0} 是坍缩结束的爆发。
	 */
	private static void gravityField(Ev ev, ResourceLocation skill, float phase) {
		float radius = Math.max(2.0F, ev.radius());
		Vec3 at = ev.at();
		boolean collapse = G_EVENT.equals(skill);
		boolean shadow = U_DOMAIN.equals(skill);
		boolean spatial = SP_DOMAIN.equals(skill);

		if (phase <= 0.0F) {
			SkillFxEngine.add(ring(at.add(0.0, 0.05, 0.0), UP).life(10).radius(radius * 0.2F, radius * 1.05F)
					.thickness(0.70F, 0.06F).alpha(0.90F, 0.0F).color(ev.core())
					.turbulence(0.7F).spin(1.4F).build());
			SkillFxEngine.add(ring(at.add(0.0, 0.4, 0.0), ev.dir()).facingCamera().life(8)
					.radius(radius * 0.4F, radius * 1.2F).thickness(0.30F, 0.05F)
					.alpha(0.70F, 0.0F).color(ev.line()).build());
			flash(at.add(0.0, 1.0, 0.0), 1.0F, Math.min(radius * 0.6F, 12.0F), 5, ev.core(), 0.90F);
			motes(ev, at.add(0.0, 0.6, 0.0), 26, radius * 0.6F, new Vec3(0.0, 0.08, 0.0), 0.16, 0.70F);
			if (ev.self()) {
				ScreenFlash.trigger(ev.accent(), 0.18F, 5);
			}
			CameraShake.add(at, 0.8F, 14);
			return;
		}

		if (spatial) {
			// 空间域脉冲：边界玻璃环 + 内层反向环 + 一层球形玻璃壳 + 向外的裂面光束。
			SkillFxEngine.add(ring(at.add(0.0, 0.07, 0.0), UP).life(7)
					.radius(radius * 0.98F, radius * 0.91F).thickness(0.14F, 0.03F)
					.alpha(0.52F, 0.0F).color(ev.core()).spin(0.55F).build());
			SkillFxEngine.add(ring(at.add(0.0, 0.50, 0.0), UP).life(6)
					.radius(radius * 0.55F, radius * 0.75F).thickness(0.05F, 0.01F)
					.alpha(0.30F, 0.0F).color(ev.accent()).spin(-0.7F).build());
			SkillFxEngine.add(new SphereShellFx(VfxTextures.RING, at.x, at.y + 1.1, at.z, 7,
					radius * 0.82F, radius * 0.99F, 0.18F, ev.accent()[0], ev.accent()[1],
					ev.accent()[2]));
			for (int i = 0; i < 2; i++) {
				double angle = ev.rng().nextDouble() * Mth.TWO_PI;
				Vec3 edge = at.add(new Vec3(Math.cos(angle), 0.0, Math.sin(angle))
						.scale(radius * 0.94F)).add(0.0, 0.45, 0.0);
				streak(VfxTextures.STREAK, at.add(0.0, 0.45, 0.0), edge, 0.010F, 0.06F,
						ev.accent(), ev.core(), 0.55F, 4, new Vec3(0.0, 0.0, 0.0));
				Vec3 ground = new Vec3(edge.x, at.y + 0.08, edge.z);
				SkillFxEngine.add(new QuadFx(VfxTextures.CRACK, true, ground.x, ground.y,
						ground.z, 4).ground().size(0.5F, 1.9F, 3).color(ev.line())
						.alpha(0.40F, 0.0F).roll((float) angle, (float) angle));
			}
			glassShards(ev, at.add(0.0, 0.5, 0.0), 3, radius * 0.35F);
			return;
		}

		if (shadow) {
			// 暗域脉冲：边界暗环 + 贴地黑雾 + 缓慢转动的暗带
			SkillFxEngine.add(ring(at.add(0.0, 0.06, 0.0), UP).life(7)
					.radius(radius * 0.97F, radius * 0.90F).thickness(0.26F, 0.08F)
					.alpha(0.35F, 0.0F).color(ev.accent()).turbulence(0.7F).spin(0.5F).build());
			SkillFxEngine.add(new SphereShellFx(VfxTextures.SMOKE, at.x, at.y + 1.2, at.z, 7,
					radius * 0.80F, radius * 0.98F, 0.18F, 0.16F, 0.12F, 0.28F));
			for (int i = 0; i < 3; i++) {
				double angle = ev.rng().nextDouble() * Mth.TWO_PI;
				Vec3 side = new Vec3(Math.cos(angle), 0.0, Math.sin(angle))
						.scale(radius * (0.40 + ev.rng().nextDouble() * 0.40));
				SkillFxEngine.add(new QuadFx(VfxTextures.SMOKE, false,
						at.x + side.x, at.y + 0.6 + ev.rng().nextDouble() * 0.8, at.z + side.z, 5)
						.size(0.8F, 1.8F, 5).color(0.16F, 0.13F, 0.24F).alpha(0.40F, 0.0F));
			}
			return;
		}

		SkillFxEngine.add(ring(at.add(0.0, 0.06, 0.0), UP).life(6).radius(radius * 0.98F, radius * 0.80F)
				.thickness(collapse ? 0.28F : 0.16F, 0.04F)
				.alpha(collapse ? 0.55F : 0.38F, 0.0F).color(ev.accent())
				.turbulence(0.9F).spin(collapse ? 1.8F : 1.2F).build());
		SkillFxEngine.add(ring(at.add(0.0, 0.9, 0.0), ev.dir()).facingCamera().life(5)
				.radius(radius * 0.85F, radius * 0.45F).thickness(0.06F, 0.02F)
				.alpha(0.25F, 0.0F).color(ev.line()).spin(-1.1F).build());
		for (int i = 0; i < 7; i++) {
			double angle = ev.rng().nextDouble() * Mth.TWO_PI;
			Vec3 side = new Vec3(Math.cos(angle), 0.0, Math.sin(angle))
					.scale(radius * (0.55 + ev.rng().nextDouble() * 0.35));
			streak(VfxTextures.STREAK, at.add(side).add(0.0, 0.4 + ev.rng().nextDouble() * 0.8, 0.0),
					at.add(0.0, 0.7, 0.0), 0.02F, 0.07F, ev.accent(), ev.core(), 0.55F, 5,
					side.scale(-0.22));
		}
		glow(at.add(0.0, 1.0, 0.0), radius * 0.10F, radius * 0.22F, 4, 5, ev.accent(), 0.35F, 0.0F);
		if (collapse) {
			SkillFxEngine.add(new SphereShellFx(VfxTextures.SMOKE, at.x, at.y + 1.2, at.z, 8,
					radius * 0.35F, radius * 0.95F, 0.26F, 0.22F, 0.16F, 0.38F));
			SkillFxEngine.add(new SphereShellFx(VfxTextures.SOFT_GLOW, at.x, at.y + 1.2, at.z, 6,
					radius * 0.20F, radius * 0.55F, 0.18F, 0.45F, 0.30F, 0.85F));
		}
	}

	/**
	 * 换位：两端各一圈收束环，中间拉一条极细的白线。
	 * 终点坐标由服务端直接放在 payload 的 dx/dy/dz 里，所以线一定接在真实落点上。
	 */
	private static void swap(Ev ev, SkillFxPayload payload) {
		Vec3 from = ev.at();
		Vec3 to = new Vec3(payload.dx(), payload.dy(), payload.dz());
		float scale = ev.scale();
		for (Vec3 at : new Vec3[] {from, to}) {
			for (int i = 0; i < 3; i++) {
				SkillFxEngine.add(ring(at.add(0.0, 1.0, 0.0), ev.dir()).facingCamera()
						.life(4 + i).radius((1.4F - i * 0.32F) * scale, (0.18F + i * 0.10F) * scale)
						.thickness(0.05F, 0.15F).alpha(0.0F, 0.60F)
						.color(i == 1 ? ev.core() : ev.accent()).spin(i % 2 == 0 ? 1.2F : -1.2F)
						.build());
			}
			SkillFxEngine.add(ring(at.add(0.0, 1.0, 0.0), UP).life(5)
					.radius(1.0F * scale, 0.2F).thickness(0.30F, 0.05F)
					.alpha(0.80F, 0.0F).color(ev.accent()).turbulence(0.4F).build());
			flash(at.add(0.0, 1.0, 0.0), 0.4F * scale, 1.8F * scale, 4, ev.core(), 0.75F);
			glassShards(ev, at.add(0.0, 0.8, 0.0), 7, 0.34);
			SkillFxEngine.add(new QuadFx(VfxTextures.SOFT_GLOW, true, at.x, at.y + 1.0, at.z, 5)
					.size(0.40F * scale, 1.2F * scale, 4).color(ev.core()).alpha(0.55F, 0.0F));
		}
		Vec3 a = from.add(0.0, 1.0, 0.0);
		Vec3 b = to.add(0.0, 1.0, 0.0);
		streak(VfxTextures.SOFT_GLOW, a, b, 0.06F * scale, 0.16F * scale,
				ev.accent(), ev.core(), 0.28F, 5, new Vec3(0.0, 0.0, 0.0));
		streak(VfxTextures.STREAK, a, b, 0.010F, 0.045F, ev.accent(), ev.core(),
				0.85F, 4, new Vec3(0.0, 0.0, 0.0));
		Vec3 mid = from.add(to).scale(0.5D).add(0.0, 1.0, 0.0);
		flash(mid, 0.35F * scale, 1.4F * scale, 4, ev.core(), 0.55F);
		CameraShake.add(mid, 0.55F, 9);
		if (ev.self()) {
			ScreenFlash.trigger(ev.accent(), 0.10F, 3);
		}
	}

	/**
	 * 共振标记的符文环：一层的环最亮、三层的环最外，层数一眼能数出来。
	 * 位置是目标胸口，环平铺在水平面上绕着身体转。
	 */
	private static void sonicMark(Ev ev, float layersRaw) {
		int layers = Math.max(1, Math.min(3, (int) layersRaw));
		Vec3 at = ev.at();
		for (int i = 0; i < layers; i++) {
			SkillFxEngine.add(ring(at, UP).life(6 + i * 2)
					.radius((0.35F + i * 0.18F) * ev.scale(), (0.55F + i * 0.20F) * ev.scale())
					.thickness(0.05F, 0.02F).alpha(0.75F - i * 0.15F, 0.0F)
					.color(i % 2 == 0 ? ev.accent() : ev.core()).spin(1.6F + i * 0.5F).build());
		}
		flash(at, 0.15F * ev.scale(), 0.50F * ev.scale(), 3, ev.core(), 0.50F);
	}

	// ------------------------------------------------------------------
	// 时停
	// ------------------------------------------------------------------

	/**
	 * 时停的客户端表现：脚下炸开一圈撑到半径的环、一层掠视线的球壳，
	 * 外加一圈在整个冻结期间都滞留的淡环 —— 时间恢复时它正好淡完。
	 * 半径与持续时长都由服务端随包发来，所以领域的实际大小永远画得对。
	 */
	private static void timeStop(Ev ev, float durationRaw) {
		int duration = Math.max(1, (int) durationRaw);
		float radius = Math.max(2.0F, ev.radius());
		Vec3 feet = ev.at();

		SkillFxEngine.add(ring(feet.add(0.0, 0.06, 0.0), UP).life(8).radius(0.2F, radius)
				.thickness(0.45F, 0.08F).alpha(0.85F, 0.0F).color(ev.core())
				.turbulence(0.25F).spin(0.5F).build());
		SkillFxEngine.add(new SphereShellFx(VfxTextures.RING, feet.x, feet.y + 1.0, feet.z, 12,
				0.4F, radius, 0.30F, ev.accent()[0], ev.accent()[1], ev.accent()[2]));
		SkillFxEngine.add(ring(feet.add(0.0, 0.05, 0.0), UP).life(duration)
				.radius(radius, radius * 0.985F).thickness(0.10F, 0.02F)
				.alpha(0.22F, 0.0F).color(ev.line()).turbulence(0.08F).build());
		for (int i = 0; i < 3; i++) {
			SkillFxEngine.add(ring(ev.chest(), ev.dir()).facingCamera().life(4 + i)
					.radius((1.6F - i * 0.35F) * ev.scale(), 0.15F).thickness(0.06F, 0.18F)
					.alpha(0.0F, 0.55F).color(ev.accent()).spin(1.6F).build());
		}
		motes(ev, feet.add(0.0, 0.8, 0.0), 18, radius * 0.45, new Vec3(0.0, 0.01, 0.0), 0.03, 0.45F);
		flash(feet.add(0.0, 1.2, 0.0), 0.8F, Math.min(radius * 0.5F, 9.0F), 4, ev.core(), 0.80F);
		if (ev.self()) {
			ScreenFlash.trigger(ev.accent(), 0.16F, 4);
		}
		CameraShake.add(feet, 0.55F, 12);
	}

	// ------------------------------------------------------------------
	// 原语的组合件
	// ------------------------------------------------------------------

	/** 空间系玻璃碎片：用独立碎片贴图，带自旋、飞散和轻微重力。 */
	private static void glassShards(Ev ev, Vec3 at, int count, double spread) {
		count = Math.max(1, Math.round(count * density()));
		for (int i = 0; i < count; i++) {
			double angle = ev.rng().nextDouble() * Mth.TWO_PI;
			double lift = (ev.rng().nextDouble() - 0.25D) * 0.30D;
			Vec3 dir = new Vec3(Math.cos(angle), lift, Math.sin(angle))
					.scale(spread * (0.35 + ev.rng().nextDouble() * 0.65D));
			float size = (0.12F + ev.rng().nextFloat() * 0.22F) * ev.scale();
			SkillFxEngine.add(new QuadFx(VfxTextures.GLASS, true, at.x, at.y, at.z,
					5 + ev.rng().nextInt(4))
					.size(size, size * 0.82F, 4)
					.color(i % 2 == 0 ? ev.core() : ev.accent())
					.alpha(0.85F, 0.0F)
					.roll(ev.rng().nextFloat() * Mth.TWO_PI,
							ev.rng().nextFloat() * Mth.TWO_PI)
					.motion(dir.x, dir.y + 0.10D, dir.z, 0.08D, 0.90D));
		}
		// 体积碎片：给空间系补真正有厚度的玻璃块，避免全是纸片。
		int chunks = Math.min(3, Math.max(1, count / 3));
		for (int i = 0; i < chunks; i++) {
			double angle = ev.rng().nextDouble() * Mth.TWO_PI;
			Vec3 dir = new Vec3(Math.cos(angle), 0.2 + ev.rng().nextDouble() * 0.25,
					Math.sin(angle)).scale(spread * 0.55);
			float size = (0.10F + ev.rng().nextFloat() * 0.16F) * ev.scale();
			SkillFxEngine.add(DebrisFx.at(VfxTextures.GLASS, true, at.x, at.y, at.z)
					.life(8 + ev.rng().nextInt(5))
					.size(size)
					.color(i % 2 == 0 ? ev.core() : ev.accent())
					.alpha(0.88F)
					.motion(dir.x, dir.y, dir.z, 0.08D, 0.92D)
					.spin((ev.rng().nextFloat() - 0.5F) * 2.0F,
							(ev.rng().nextFloat() - 0.5F) * 2.0F,
							(ev.rng().nextFloat() - 0.5F) * 2.0F)
					.build());
		}
	}

	/** 星芒爆闪。 */
	private static void flash(Vec3 at, float from, float to, int life, float[] rgb, float alpha) {
		SkillFxEngine.add(new QuadFx(VfxTextures.FLASH, true, at.x, at.y, at.z, life)
				.size(from, to, life).color(rgb).alpha(alpha, 0.0F));
	}

	/** 柔光晕。 */
	private static void glow(Vec3 at, float from, float to, int grow, int life, float[] rgb,
			float alphaFrom, float alphaTo) {
		SkillFxEngine.add(new QuadFx(VfxTextures.SOFT_GLOW, true, at.x, at.y, at.z, life)
				.size(from, to, grow).color(rgb).alpha(alphaFrom, alphaTo));
	}

	private static RingFx.Builder ring(Vec3 at, Vec3 normal) {
		return RingFx.at(VfxTextures.RING, true, at.x, at.y, at.z).normal(normal.x, normal.y, normal.z);
	}

	/** 贴在地面的裂纹方片。{@code glowing} 为真是烧红的一层，否则是吃光照的暗缝。 */
	private static QuadFx groundCrack(Vec3 at, float size, int life, float roll, boolean glowing, float[] rgb) {
		QuadFx crack = new QuadFx(VfxTextures.CRACK, glowing, at.x, at.y, at.z, life)
				.ground().size(0.4F, size, 3).roll(roll, roll).color(rgb);
		return glowing ? crack : crack.lit();
	}

	private static void crack(Ev ev, Vec3 feet, float size) {
		float roll = ev.rng().nextFloat() * Mth.TWO_PI;
		Vec3 ground = ev.ground(feet);
		SkillFxEngine.add(groundCrack(ground, size, 110, roll, false, DARK).alpha(0.92F, 0.0F));
		SkillFxEngine.add(groundCrack(ground.add(0.0, 0.005, 0.0), size, 12, roll, true, ev.accent())
				.alpha(0.85F, 0.0F));
	}

	// ------------------------------------------------------------------
	// 电流
	// ------------------------------------------------------------------
	/**
	 * 一道电弧：外层青色辉光 + 内层白色亮芯。
	 *
	 * <p>两层分开画而不是一层：电的观感来自"亮芯被包在一团更淡的光里"，
	 * 单层纯白只会像一根白线。两层各自抖动，叠起来才有噼啪的碎感。
	 */
	private static void bolt(Ev ev, Vec3 from, Vec3 to, float halfWidth, int life, int segments, float amplitude) {
		SkillFxEngine.add(new BoltFx(VfxTextures.STREAK, true, from.x, from.y, from.z, to.x, to.y, to.z,
				life, segments, halfWidth, amplitude, ev.line(), 0.55F, 0.0F));
		SkillFxEngine.add(new BoltFx(VfxTextures.STREAK, true, from.x, from.y, from.z, to.x, to.y, to.z,
				life + 1, segments, halfWidth * 0.42F, amplitude, ev.core(), 1.0F, 0.0F));
	}

	// ------------------------------------------------------------------
	// 破坏与瞬移
	// ------------------------------------------------------------------

	/** 被打出来的坑：坑底暗裂 + 坑沿慢尘 + 碎石飞起 + 镜头一震。 */
	private static void crater(Ev ev) {
		float radius = Math.max(0.8F, ev.radius());
		Vec3 ground = ev.ground(ev.at());
		float roll = ev.rng().nextFloat() * Mth.TWO_PI;
		// 暗裂留很久（160 tick），灼红那层只亮一下
		SkillFxEngine.add(groundCrack(ground, radius * 2.4F, 160, roll, false, DARK).alpha(0.95F, 0.0F));
		SkillFxEngine.add(groundCrack(ground.add(0.0, 0.004, 0.0), radius * 2.2F, 16, roll, true, ev.accent())
				.alpha(0.65F, 0.0F));
		// 坑沿：一圈往外推的慢尘
		SkillFxEngine.add(ring(ground, UP).life(12).radius(radius * 0.9F, radius * 2.1F)
				.thickness(0.6F, 0.18F).alpha(0.45F, 0.0F).color(ev.dust()).turbulence(0.8F).build());
		// 碎石、扬尘、几团近处的烟
		shards(ev, ev.at().subtract(0.0, 0.4, 0.0), 18, 0.34);
		motes(ev, ev.at().subtract(0.0, 0.6, 0.0), 14, radius, new Vec3(0.0, 0.10, 0.0), 0.14, 0.6F);
		smokeBurst(ev, ev.at().subtract(0.0, 0.3, 0.0), 4);
		CameraShake.add(ev.at(), 0.45F, 8);
	}

	/** 瞬移残影：起落两端各一圈收束的环 + 一团光。 */
		private static void blink(Ev ev, ResourceLocation skill) {
		Vec3 at = ev.at();
		SkillFxEngine.add(ring(at, UP).life(5).radius(0.9F, 0.12F).thickness(0.35F, 0.08F)
				.alpha(0.75F, 0.0F).color(ev.line()).turbulence(0.5F).spin(0.9F).build());
		SkillFxEngine.add(new QuadFx(VfxTextures.SOFT_GLOW, true, at.x, at.y, at.z, 4)
				.size(0.35F, 1.1F, 4).color(ev.core()).alpha(0.55F, 0.0F));
		sparks(ev, at, ev.up(), 5, 0.18);
		if (U_STEP.equals(skill)) {
			// 影步：旧位置留一道暗紫残影，起落两端各炸一团黑烟。
			// 瞬移会报起点和落点两次 BLINK：只在离当前位置远的那一端留残影，
			// 否则落点也会多出一道人影。
			if (ev.self()) {
				var local = Minecraft.getInstance().player;
				if (local != null && at.distanceToSqr(local.position()) > 0.7D) {
					SpeedAfterimage.spawnAt(at, SHADOW_GHOST_TINT);
				}
			}
			SkillFxEngine.add(new QuadFx(VfxTextures.SMOKE, false, at.x, at.y + 0.9, at.z, 5)
					.size(0.6F * ev.scale(), 1.6F * ev.scale(), 5).color(0.18F, 0.14F, 0.26F)
					.alpha(0.60F, 0.0F));
			SkillFxEngine.add(ring(at, UP).life(6).radius(1.1F * ev.scale(), 0.2F)
					.thickness(0.32F, 0.06F).alpha(0.70F, 0.0F).color(ev.accent())
					.turbulence(0.6F).build());
		}
		if (S_DODGE.equals(skill)) {
			// 被动闪避：自己的视角在旧位置补一道玩家模型残影；所有人都会看到一道横向掠光
			if (ev.self()) {
				SpeedAfterimage.spawnAt(at);
			}
			Vec3 side = ev.right().scale(0.55);
			streak(VfxTextures.STREAK, at.add(side.scale(-1.0)), at.add(side.scale(1.0)),
					0.010F, 0.05F, ev.accent(), ev.core(), 0.90F, 3, ev.up().scale(0.02));
		}
	}

	// ------------------------------------------------------------------
	// 气流
	// ------------------------------------------------------------------

	/**
	 * 一道细长的风刃。两层：里层近白、外层青绿更宽更淡 ——
	 * 风刃在远处会缩成一像素，外面那层柔光是用来"撑住形状"的。
	 */
	private static void windCrescent(Ev ev, Vec3 center, float radius, float sweep, float tilt, int life) {
		float scale = ev.scale();
		float offset = arcOffsetFor(center, ev.dir(), sweep) + tilt;
		SkillFxEngine.add(ring(center, UP).facingCamera().arcOffset(offset).sweep(sweep * 0.35F, sweep).taper()
				.life(life).radius(radius * 0.7F, radius).thickness(0.10F * scale, 0.30F * scale)
				.alpha(0.95F, 0.0F).color(ev.core()).turbulence(0.15F).build());
		SkillFxEngine.add(ring(center, UP).facingCamera().arcOffset(offset).sweep(sweep * 0.2F, sweep * 1.08F).taper()
				.life(life + 2).radius(radius * 0.6F, radius * 1.15F).thickness(0.24F * scale, 0.55F * scale)
				.alpha(0.40F, 0.0F).color(ev.line()).turbulence(0.25F).build());
	}

	/** 涡旋：一圈转得很快、沿圆周明暗起伏很大的环。收缩用负的半径差，扩散用正的。 */
	private static void vortex(Ev ev, Vec3 center, Vec3 normal, float from, float to, int life, float alpha,
			float[] rgb) {
		float scale = ev.scale();
		SkillFxEngine.add(ring(center, normal).life(life).radius(from, to).thickness(0.32F * scale, 0.06F)
				.alpha(alpha, 0.0F).color(rgb).turbulence(0.9F).spin(1.1F).build());
	}

	/** 被吸进去的气：两条从外侧收回中心的光带。 */
	private static void intake(Ev ev, Vec3 center, float distance, int count, int life) {
		float scale = ev.scale();
		for (int i = 0; i < count; i++) {
			double angle = Mth.TWO_PI * i / count + ev.rng().nextDouble() * 0.6;
			Vec3 side = new Vec3(Math.cos(angle), 0.0, Math.sin(angle)).scale(distance);
			streak(VfxTextures.SOFT_GLOW, center.add(side), center, 0.02F, 0.16F * scale,
					ev.dust(), ev.line(), 0.55F, life, side.scale(-0.12));
		}
	}

	/** 这一下是不是气流系技能。起手的"聚风"要不要画就看它。 */
	private static boolean isGale(ResourceLocation skill) {
		return G_SLASH.equals(skill) || G_WALL.equals(skill) || G_FLURRY.equals(skill)
				|| G_STEP.equals(skill) || G_BIND.equals(skill) || G_VACUUM.equals(skill);
	}

	// ------------------------------------------------------------------
	// 持械外观
	// ------------------------------------------------------------------

	/**
	 * 手里有武器时的出手痕迹。
	 *
	 * <p>和空手的区别不是"多几个粒子"，而是完全不同的形状语言：
	 * 刃是一段朝目标鼓出去的月牙刀光，钝器是一团更宽更慢的风压，长柄是一条直线穿刺。
	 */
	private static void weaponStrike(Ev ev, Vec3 chest, Vec3 hit) {
		float scale = ev.scale();
		float heat = ev.self() ? ComboHeat.heat() : 0.0F;
		// 刀光半径按"武器够得着"算，不跟着技能射程跑到天边
		float radius = Mth.clamp(1.2F + 0.35F * scale, 1.3F, 2.4F) * (1.0F + 0.10F * heat);
		Vec3 center = chest.add(ev.dir().scale(radius * 0.55)).add(ev.up().scale(0.15));
		float angle = screenAngle(center, ev.dir());
		if (angle <= -999.0F) {
			angle = 0.0F;
		}
		switch (ev.weapon()) {
			case BLADE -> {
				float sweep = 2.1F + 0.2F * scale;
				bladeArc(ev, center, radius, sweep, ev.line(), ev.core(), 4);
				bladeArc(ev, center.add(ev.dir().scale(0.25)), radius * 0.80F, sweep * 0.85F, ev.core(),
						ev.line(), 3);
				// 抹痕：4 片同形状弧带先后展开，从手边一路扫到刀尖
				if (VfxQuality.slashSmear()) {
					swingSmear(ev, center, radius * 2.4F, angle + 0.34F, 4, 6, ev.core(), ev.line(), 0.11D);
				}
				// 刃口本身留一道薄而直的高光，让"刀光"与钝器的风团区分开。
				float roll = (ev.rng().nextFloat() - 0.5F) * 0.45F;
				SkillFxEngine.add(new QuadFx(VfxTextures.SLASH, true, hit.x, hit.y, hit.z, 4)
						.size(radius * 1.15F, radius * 1.55F, 3).ratio(1.05F)
						.color(ev.core(), ev.line()).alpha(0.82F, 0.0F)
						.roll(roll, roll + 0.12F));
				sparks(ev, hit, ev.dir(), 4, 0.24);
			}
			case BLUNT -> {
				// 钝器没有刃：扫出来的是一团风，更宽、更慢、带尘土；命中处再压一圈短冲击环。
				bladeArc(ev, center, radius * 0.95F, 2.9F, ev.dust(), ev.core(), 6);
				// 风压抹痕更宽更慢，颜色走尘而不是亮芯：钝器的"重"来自面积不是亮度
				if (VfxQuality.slashSmear()) {
					swingSmear(ev, center, radius * 2.9F, angle - 0.06F, 3, 8, ev.core(), ev.dust(), 0.06D);
				}
				Vec3 ground = ev.ground(chest.add(ev.dir().scale(1.1 * scale)));
				smokeBurst(ev, ground, 3);
				SkillFxEngine.add(ring(hit, ev.dir()).facingCamera().life(3)
						.radius(0.20F * scale, 0.90F * scale).thickness(0.28F * scale, 0.06F)
						.alpha(0.85F, 0.0F).color(ev.line()).build());
				flash(hit, 0.28F * scale, 0.95F * scale, 2, ev.core(), 0.75F);
			}
			case POLEARM -> {
				// 长柄是直线：外层柔光 + 内层极细亮芯，尖端再补一个小环。
				Vec3 tip = chest.add(ev.dir().scale(2.1 * scale));
				Vec3 shaft = chest.add(ev.dir().scale(0.5));
				// 长柄的弧很窄、推得最远：扫过去是一条长直线而不是一个大月牙
				if (VfxQuality.slashSmear()) {
					swingSmear(ev, center.add(ev.dir().scale(0.35)), radius * 2.0F, angle, 2, 5, ev.core(),
							ev.line(), 0.16D);
				}
				streak(VfxTextures.SOFT_GLOW, shaft, tip, 0.03F, 0.16F * scale,
						ev.dust(), ev.core(), 0.7F, 4, ev.dir().scale(0.12));
				streak(VfxTextures.STREAK, shaft, tip, 0.012F, 0.055F * scale,
						ev.accent(), ev.core(), 0.95F, 3, ev.dir().scale(0.18));
				SkillFxEngine.add(ring(tip, ev.dir()).facingCamera().life(3).radius(0.15F * scale, 0.75F * scale)
						.thickness(0.2F * scale, 0.05F).alpha(0.80F, 0.0F).color(ev.line()).build());
			}
			case UNARMED -> {
			}
		}
		// 残影：弧带本体几 tick 就散了，再留一道更淡更宽的痕慢慢推出去 —— 速度的余韵
		if (VfxQuality.slashSmear()) {
			lingerSmear(ev, center, radius * 2.7F, angle, ev.line(), 0.16F + 0.10F * heat);
		}
	}

	/**
	 * 挥击抹痕：几片同形状的弧带，先后 1 tick 出生、各自沿出手方向推一段、边推边放大。
	 *
	 * <p>单层弧带只是一条痕；多层错开才有"挥过去"的展开。参考模组的斩击实体用的是
	 * "多片零厚度平面 + 逐片延迟"，这里换成面向镜头的加法贴片：
	 * 任意角度都不会侧成一条线，也不需要额外实体与同步。
	 */
	private static void swingSmear(Ev ev, Vec3 pivot, float size, float roll, int layers, int life,
			float[] head, float[] tail, double speed) {
		float scale = ev.scale();
		for (int i = 0; i < layers; i++) {
			final int index = i;
			final Vec3 at = pivot.add(ev.dir().scale(0.10 * i * scale));
			final float layerRoll = roll + (ev.rng().nextFloat() - 0.5F) * 0.08F + index * 0.07F;
			final float alpha = 0.92F - 0.17F * index;
			final float from = size * (0.92F + 0.10F * index);
			final float to = size * (1.18F + 0.16F * index);
			int layerLife = Math.max(3, life - index);
			QuadFx quad = smear(ev, at, layerRoll, from, to, layerLife, alpha, head, tail, speed);
			if (index == 0) {
				SkillFxEngine.add(quad);
			} else {
				SkillFxEngine.add(new ScheduledFx(at.x, at.y, at.z, index,
						() -> smear(ev, at, layerRoll, from, to, layerLife, alpha, head, tail, speed)));
			}
		}
	}

	private static QuadFx smear(Ev ev, Vec3 at, float roll, float from, float to, int life, float alpha,
			float[] head, float[] tail, double speed) {
		return new QuadFx(VfxTextures.SWING_SMEAR, true, at.x, at.y, at.z, life)
				.size(from, to, 4).ratio(0.92F).color(head, tail).alpha(alpha, 0.0F)
				.roll(roll, roll + 0.06F)
				.motion(ev.dir().x * speed, ev.dir().y * speed, ev.dir().z * speed, 0.0D, 0.88D);
	}

	/** 残影层：出生晚、活得久、更宽更淡，方向已经固定不再转。 */
	private static void lingerSmear(Ev ev, Vec3 pivot, float size, float roll, float[] rgb, float alpha) {
		Vec3 at = pivot.add(ev.dir().scale(0.35));
		SkillFxEngine.add(new ScheduledFx(at.x, at.y, at.z, 4,
				() -> new QuadFx(VfxTextures.SWING_SMEAR, true, at.x, at.y, at.z, 12)
						.size(size * 0.95F, size * 1.22F, 8).ratio(0.92F).color(rgb, rgb)
						.alpha(alpha, 0.0F).roll(roll + 0.20F, roll + 0.34F)
						.motion(ev.dir().x * 0.045D, ev.dir().y * 0.045D, ev.dir().z * 0.045D,
								0.0D, 0.93D)));
	}

	/**
	 * 一段朝出手方向鼓起来的月牙。内层亮芯短促收得快，外层柔光更宽更慢，
	 * 两层叠起来才像"挥过去的一道痕"，而不是一个发光的扇形。
	 */
	private static void bladeArc(Ev ev, Vec3 center, float radius, float sweep, float[] inner, float[] outer,
			int life) {
		float scale = ev.scale();
		float offset = arcOffsetFor(center, ev.dir(), sweep);
		SkillFxEngine.add(RingFx.at(VfxTextures.RING, true, center.x, center.y, center.z).life(life)
				.facingCamera().arcOffset(offset).sweep(sweep * 0.25F, sweep).taper()
				.radius(radius * 0.60F, radius).thickness(0.12F * scale, 0.34F * scale)
				.alpha(0.95F, 0.0F).color(inner).turbulence(0.2F).build());
		SkillFxEngine.add(RingFx.at(VfxTextures.RING, true, center.x, center.y, center.z).life(life + 2)
				.facingCamera().arcOffset(offset).sweep(sweep * 0.18F, sweep * 1.06F).taper()
				.radius(radius * 0.50F, radius * 1.14F).thickness(0.26F * scale, 0.55F * scale)
				.alpha(0.35F, 0.0F).color(outer).turbulence(0.3F).build());
	}

	/**
	 * 出手方向在镜头平面上的角度。
	 *
	 * <p>刀光永远朝屏幕右边鼓的话，背身出手就露馅了 —— 这里用和 {@link RingFx} 同一套基向量
	 * 把方向换算成镜头平面里的角度，让月牙朝目标那边张开。
	 */
	private static float arcOffsetFor(Vec3 center, Vec3 dir, float sweep) {
		float angle = screenAngle(center, dir);
		return angle <= -999.0F ? -sweep * 0.5F : angle - sweep * 0.5F;
	}

	/**
	 * 出手方向在镜头平面上的角度。
	 *
	 * <p>刀光永远朝屏幕右边鼓的话，背身出手就露馅了 —— 这里用和 {@link RingFx} 同一套基向量
	 * 把方向换算成镜头平面里的角度，让月牙朝目标那边张开。
	 *
	 * @return 弧度；镜头退化（法线与视线平行）时返回 -999 作为"算不出来"的哨兵
	 */
	private static float screenAngle(Vec3 center, Vec3 dir) {
		Camera camera = Minecraft.getInstance().gameRenderer.getMainCamera();
		Vec3 normal = center.subtract(camera.getPosition());
		if (normal.lengthSqr() < 1.0E-6) {
			return -999.0F;
		}
		normal = normal.normalize();
		Vec3 right = normal.cross(UP);
		if (right.lengthSqr() < 1.0E-6) {
			return -999.0F;
		}
		right = right.normalize();
		Vec3 up = right.cross(normal).normalize();
		float angle = (float) Mth.atan2(dir.dot(up), dir.dot(right));
		return angle;
	}

	/** 一条面向镜头的光带。 */
	private static void streak(ResourceLocation texture, Vec3 from, Vec3 to, float tailHalf, float headHalf,
			float[] tailRgb, float[] headRgb, float alpha, int life, Vec3 velocity) {
		SkillFxEngine.add(RibbonFx.segment(texture, true, from.x, from.y, from.z, to.x, to.y, to.z)
				.width(tailHalf, headHalf)
				.tailColor(tailRgb[0], tailRgb[1], tailRgb[2])
				.headColor(headRgb[0], headRgb[1], headRgb[2])
				.alpha(alpha, 0.0F).life(life)
				.motion(velocity.x, velocity.y, velocity.z).build());
	}

	/** 气流线：沿视线向前喷出的一束细长光条。 */
	private static void speedLines(Ev ev, Vec3 origin, int count, float length, float spread, float alpha) {
		Vec3 right = ev.right();
		Vec3 up = ev.up();
		count = Math.max(1, Math.round(count * density()));
		for (int i = 0; i < count; i++) {
			double angle = ev.rng().nextFloat() * Mth.TWO_PI;
			double offset = ev.rng().nextDouble() * spread;
			Vec3 sideways = right.scale(Math.cos(angle)).add(up.scale(Math.sin(angle))).scale(offset);
			Vec3 from = origin.add(ev.dir().scale(ev.rng().nextDouble() * 0.5)).add(sideways);
			Vec3 to = from.add(ev.dir().scale(length * (0.7 + ev.rng().nextDouble() * 0.6)));
			streak(VfxTextures.STREAK, from, to, 0.008F, 0.035F, ev.accent(), ev.line(), alpha, 3,
					ev.dir().scale(0.18 + ev.rng().nextDouble() * 0.1));
		}
	}

	/** 加法发光的拖尾火星：沿运动方向拉长、边飞边烧短。 */
	private static void sparks(Ev ev, Vec3 at, Vec3 dir, int count, double speed) {
		RandomSource rng = ev.rng();
		count = Math.max(1, Math.round(count * density()));
		for (int i = 0; i < count; i++) {
			Vec3 velocity = dir.scale(speed * (0.6D + rng.nextDouble() * 0.8D))
					.add(jitter(rng, speed * 0.55D));
			Vec3 offset = jitter(rng, 0.12D);
			SkillFxEngine.add(new QuadFx(VfxTextures.STREAK, true,
					at.x + offset.x, at.y + offset.y, at.z + offset.z, 5 + rng.nextInt(4))
					.size(0.42F, 0.10F, 6).ratio(0.16F).color(ev.core(), ev.accent()).alpha(1.0F, 0.0F)
					.motion(velocity.x, velocity.y, velocity.z, 0.035, 0.90).alongMotion());
		}
	}

	/** 四散的六边甲片。 */
	private static void hexShards(Ev ev, Vec3 at, int count) {
		RandomSource rng = ev.rng();
		float scale = ev.scale();
		count = Math.max(1, Math.round(count * density()));
		for (int i = 0; i < count; i++) {
			double angle = Mth.TWO_PI * i / count + rng.nextDouble() * 0.4;
			Vec3 side = new Vec3(Math.cos(angle), 0.0, Math.sin(angle));
			double speed = 0.30D + rng.nextDouble() * 0.30D;
			float roll = rng.nextFloat() * Mth.TWO_PI;
			SkillFxEngine.add(new QuadFx(VfxTextures.SHIELD, true,
					at.x + side.x * 0.5, at.y, at.z + side.z * 0.5, 10)
					.size(0.30F * scale, 0.14F * scale, 10).alpha(0.90F, 0.0F).color(ev.line())
					.normal(side.x, 0.0, side.z).roll(roll, roll + 1.2F)
					.motion(side.x * speed, 0.04D + rng.nextDouble() * 0.08D, side.z * speed, 0.012, 0.95));
		}
	}

	/** 贴着地皮往外推的一圈尘墙。 */
	private static void dustWall(Ev ev, Vec3 feet, float radius, int count) {
		RandomSource rng = ev.rng();
		float scale = ev.scale();
		count = Math.max(1, Math.round(count * density()));
		double speed = radius * 0.035D;
		for (int i = 0; i < count; i++) {
			double angle = Mth.TWO_PI * i / count + rng.nextDouble() * 0.3;
			Vec3 side = new Vec3(Math.cos(angle), 0.0, Math.sin(angle));
			Vec3 at = feet.add(0.0, 0.25, 0.0).add(side.scale(0.9));
			float roll = rng.nextFloat() * Mth.TWO_PI;
			SkillFxEngine.add(new QuadFx(VfxTextures.SMOKE, false, at.x, at.y, at.z, 22 + rng.nextInt(8))
					.size(0.7F * scale, 2.8F * scale, 22).color(ev.dust()).alpha(0.38F, 0.0F).fadeIn(2)
					.roll(roll, roll + 0.5F)
					.motion(side.x * speed, 0.012D, side.z * speed, 0.0, 0.97).lit());
		}
	}

	/** 命中点扬起的几团尘。 */
	private static void smokeBurst(Ev ev, Vec3 at, int count) {
		RandomSource rng = ev.rng();
		float scale = ev.scale();
		for (int i = 0; i < count; i++) {
			Vec3 offset = jitter(rng, 0.22D);
			Vec3 velocity = jitter(rng, 0.05D).add(ev.dir().scale(0.05D)).add(0.0, 0.02D, 0.0);
			float roll = rng.nextFloat() * Mth.TWO_PI;
			SkillFxEngine.add(new QuadFx(VfxTextures.SMOKE, false, at.x + offset.x, at.y + offset.y,
					at.z + offset.z, 14 + rng.nextInt(5))
					.size(0.3F * scale, 1.25F * scale, 14).color(ev.dust()).alpha(0.50F, 0.0F).fadeIn(2)
					.roll(roll, roll + 0.4F)
					.motion(velocity.x, velocity.y, velocity.z, 0.0, 0.95).lit());
		}
	}

	// ------------------------------------------------------------------
	// 原版粒子（受光照、带碰撞的碎屑）
	// ------------------------------------------------------------------

	private static void motes(Ev ev, Vec3 at, int count, double ringRadius, Vec3 bias, double radialSpeed,
			float alpha) {
		FabricSpriteProvider sprites = DshParticlesClient.dustSprites();
		if (sprites == null) {
			return;
		}
		RandomSource rng = ev.rng();
		float[] dust = ev.dust();
		count = Math.max(1, Math.round(count * density()));
		for (int i = 0; i < count; i++) {
			double angle = rng.nextDouble() * Mth.TWO_PI;
			double radius = ringRadius * rng.nextDouble();
			double cosine = Math.cos(angle);
			double sine = Math.sin(angle);
			double speed = radialSpeed * (0.4D + rng.nextDouble() * 0.9D);
			DustMoteParticle mote = new DustMoteParticle(ev.level(), sprites,
					at.x + cosine * radius, at.y + rng.nextDouble() * 0.15D, at.z + sine * radius)
					.velocity(bias.x + cosine * speed, bias.y, bias.z + sine * speed)
					.peakAlpha(alpha);
			mote.setColor(dust[0], dust[1], dust[2]);
			Minecraft.getInstance().particleEngine.add(mote);
		}
	}

	private static void shards(Ev ev, Vec3 at, int count, double speed) {
		FabricSpriteProvider sprites = DshParticlesClient.shardSprites();
		if (sprites == null) {
			return;
		}
		RandomSource rng = ev.rng();
		count = Math.max(1, Math.round(count * density()));
		for (int i = 0; i < count; i++) {
			double angle = rng.nextDouble() * Mth.TWO_PI;
			double outward = speed * (0.4D + rng.nextDouble() * 0.9D);
			StoneShardParticle shard = new StoneShardParticle(ev.level(), sprites,
					at.x + Math.cos(angle) * 0.3, at.y + 0.05, at.z + Math.sin(angle) * 0.3)
					.velocity(Math.cos(angle) * outward, speed * (0.7D + rng.nextDouble() * 1.2D),
							Math.sin(angle) * outward);
			Minecraft.getInstance().particleEngine.add(shard);
		}
	}

	private static void embers(Ev ev, Vec3 at, Vec3 dir, int count, double speed) {
		FabricSpriteProvider sprites = DshParticlesClient.emberSprites();
		if (sprites == null) {
			return;
		}
		RandomSource rng = ev.rng();
		count = Math.max(1, Math.round(count * density()));
		for (int i = 0; i < count; i++) {
			Vec3 velocity = dir.scale(speed * (0.5D + rng.nextDouble()))
					.add(jitter(rng, speed * 0.5D)).add(0.0, speed * 0.25D, 0.0);
			EmberParticle ember = new EmberParticle(ev.level(), sprites, at.x, at.y, at.z)
					.velocity(velocity.x, velocity.y, velocity.z);
			Minecraft.getInstance().particleEngine.add(ember);
		}
	}

	private static Vec3 jitter(RandomSource rng, double amount) {
		return new Vec3((rng.nextDouble() - 0.5D) * 2.0D * amount,
				(rng.nextDouble() - 0.5D) * 2.0D * amount,
				(rng.nextDouble() - 0.5D) * 2.0D * amount);
	}

	/** 原版"粒子效果"设置：越低，碎屑越少。发光体不受影响 —— 它们是技能的样子，不是环境装饰。 */
	private static float density() {
		ParticleStatus status = Minecraft.getInstance().options.particles().get();
		return switch (status) {
			case MINIMAL -> 0.2F;
			case DECREASED -> 0.5F;
			default -> 1.0F;
		};
	}

	/** 远处别人的命中不该推本地玩家的屏幕；只给镜头附近的事件上冲击帧。 */
	private static boolean near(Ev ev) {
		return Minecraft.getInstance().player != null
				&& Minecraft.getInstance().player.position().distanceToSqr(ev.at()) < 14.0 * 14.0;
	}

	// ------------------------------------------------------------------

	/** 一个家族的配色。{@code stone} 为真时命中多溅石屑。 */
	private record Palette(float[] core, float[] accent, float[] dust, float[] line, boolean stone) {
	}

	/**
	 * 一次事件的全部上下文。
	 *
	 * @param at 施法者事件里是脚底，命中事件里是目标胸口
	 * @param scale 规模，由伤害量换算
	 */
	private record Ev(ClientLevel level, Vec3 at, Vec3 dir, float eye, Palette palette, float scale, float radius,
			int windup, WeaponStyle weapon, boolean electric, Vec3 casterAt, boolean self, boolean firstPerson,
			RandomSource rng, float power) {
		/** 施法者胸口。只对施法者自己的事件有意义。 */
		Vec3 chest() {
			return at.add(0.0, eye * 0.74D, 0.0);
		}

		/** 与 {@code dir} 垂直的右方向（顺着 dir 看过去的右手边）。 */
		Vec3 right() {
			Vec3 right = dir.cross(UP);
			return right.lengthSqr() < 1.0E-8 ? new Vec3(1.0, 0.0, 0.0) : right.normalize();
		}

		Vec3 up() {
			return right().cross(dir).normalize();
		}

		float[] core() {
			return palette.core();
		}

		float[] accent() {
			return palette.accent();
		}

		float[] dust() {
			return palette.dust();
		}

		float[] line() {
			return palette.line();
		}

		/**
		 * 从 {@code near} 往下找第一块实心方块的上表面（再抬高 2 cm 防与地面 z-fighting）。
		 * 贴地的环、裂纹不能按"目标胸口往下减一格"拍脑袋定高度 —— 铁傀儡两格七高，
		 * 按胸口减一格会浮在半空，按脚底减一格又会埋进地里。
		 */
		Vec3 ground(Vec3 near) {
			BlockPos.MutableBlockPos pos = BlockPos.containing(near.x, near.y, near.z).mutable();
			for (int i = 0; i < 10; i++) {
				pos.setY(pos.getY() - 1);
				if (!level.getBlockState(pos).getCollisionShape(level, pos).isEmpty()) {
					return new Vec3(near.x, pos.getY() + 1.02, near.z);
				}
			}
			return near;
		}

		boolean isStone() {
			return palette.stone();
		}
	}
}
