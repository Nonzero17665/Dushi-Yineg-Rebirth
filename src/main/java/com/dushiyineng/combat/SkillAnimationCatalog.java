package com.dushiyineng.combat;

import com.dushiyineng.Dushiyineng;
import net.minecraft.resources.ResourceLocation;

/**
 * 技能动作目录：决定「按住蓄力时摆什么姿态」。
 *
 * <p>参考 AcademyCraft-Reborn 的每个本源各自有蓄力/引导动作（电磁炮、气流蓄力、等离子聚能
 * 都是独立时间轴，而不是全员同一个蓄拳）。这里按技能 id 前缀归到本源：
 *
 * <ul>
 *   <li>蛮力 / 基础体术 → {@code charge_stance}（唯一保留的“蓄拳”姿态）；</li>
 *   <li>电气 → {@code charge_electricity}（单臂高举聚电）；</li>
 *   <li>气流 → {@code charge_gale}（双臂张风）；</li>
 *   <li>重力 → {@code charge_gravity}（双掌托举）；</li>
 *   <li>硬化 → {@code charge_hardening}（交臂沉腰）；</li>
 *   <li>共振 → {@code charge_resonance}（按耳调频）；</li>
 *   <li>空间 → {@code charge_spatial}（侧身切线）；</li>
 *   <li>极速 → {@code charge_speedster}（压低重心起跑）；</li>
 *   <li>暗影 → {@code charge_umbra}（蜷身拢影）；</li>
 *   <li>矢量 → {@code charge_vector}（侧身沉肩、掌心向前）；</li>
 *   <li>原子崩坏 → {@code charge_meltdowner}（双臂平举校准射界）；</li>
 *   <li>未元物质 → {@code charge_darkmatter}（双手在胸前拢塑未元物质）；</li>
 *   <li>心理掌握 → {@code charge_mentalout}（一手按太阳穴、一手前探）。</li>
 * </ul>
 *
 * <p>新增技能只要沿用对应前缀就会自动落到同一姿态；未知技能回退到体术姿态，保证不断档。
 * 释放动作仍由 {@link SkillType#pickAnimation(WeaponStyle, net.minecraft.util.RandomSource)}
 * 从技能的 {@code animations} 里选（12 个 W3.1 新技能已各自拥有独立动作）。
 */
public final class SkillAnimationCatalog {
	public static final ResourceLocation CHARGE_TAIJUTSU = id("charge_stance");
	public static final ResourceLocation CHARGE_ELECTRICITY = id("charge_electricity");
	public static final ResourceLocation CHARGE_GALE = id("charge_gale");
	public static final ResourceLocation CHARGE_GRAVITY = id("charge_gravity");
	public static final ResourceLocation CHARGE_HARDENING = id("charge_hardening");
	public static final ResourceLocation CHARGE_RESONANCE = id("charge_resonance");
	public static final ResourceLocation CHARGE_SPATIAL = id("charge_spatial");
	public static final ResourceLocation CHARGE_SPEEDSTER = id("charge_speedster");
	public static final ResourceLocation CHARGE_UMBRA = id("charge_umbra");
	public static final ResourceLocation CHARGE_VECTOR = id("charge_vector");
	public static final ResourceLocation CHARGE_MELTDOWNER = id("charge_meltdowner");
	public static final ResourceLocation CHARGE_DARKMATTER = id("charge_darkmatter");
	public static final ResourceLocation CHARGE_MENTALOUT = id("charge_mentalout");

	private SkillAnimationCatalog() {
	}

	private static ResourceLocation id(String path) {
		return ResourceLocation.fromNamespaceAndPath(Dushiyineng.MOD_ID, path);
	}

	/** 这个技能蓄力时该播的循环姿态。 */
	public static ResourceLocation chargeStance(ResourceLocation skill) {
		if (skill == null) {
			return CHARGE_TAIJUTSU;
		}
		String path = skill.getPath();
		if (path.startsWith("brute_") || path.equals("basic_strike") || path.equals("heavy_strike")
				|| path.equals("combo") || path.equals("basic_flip")) {
			return CHARGE_TAIJUTSU;
		}
		if (path.startsWith("electric_") || path.startsWith("arc_")) {
			return CHARGE_ELECTRICITY;
		}
		if (path.startsWith("gale_") || path.startsWith("wind_")) {
			return CHARGE_GALE;
		}
		if (path.startsWith("gravity_") || path.equals("anti_gravity") || path.equals("event_horizon")) {
			return CHARGE_GRAVITY;
		}
		if (path.startsWith("harden_")) {
			return CHARGE_HARDENING;
		}
		if (path.startsWith("sonic_") || path.startsWith("resonance_") || path.startsWith("echo_")) {
			return CHARGE_RESONANCE;
		}
		if (path.startsWith("space_") || path.startsWith("spatial_") || path.equals("blink_swap")) {
			return CHARGE_SPATIAL;
		}
		if (path.startsWith("speedster_")) {
			return CHARGE_SPEEDSTER;
		}
		if (path.startsWith("shadow_") || path.startsWith("night_") || path.startsWith("umbra_")) {
			return CHARGE_UMBRA;
		}
		// 矢量操作：AC 同名技能 dir_strike / black_wing / plasma_generation 没有 vector_ 前缀，单独列出。
		if (path.startsWith("vector_") || path.equals("dir_strike") || path.equals("black_wing")
				|| path.equals("plasma_generation")) {
			return CHARGE_VECTOR;
		}
		if (path.startsWith("meltdown_")) {
			return CHARGE_MELTDOWNER;
		}
		if (path.startsWith("darkmatter_")) {
			return CHARGE_DARKMATTER;
		}
		if (path.startsWith("mental_")) {
			return CHARGE_MENTALOUT;
		}
		return CHARGE_TAIJUTSU;
	}

	/** 自测：taijutsu 之外不得回退到蓄拳。 */
	public static boolean isTaijutsuStance(ResourceLocation stance) {
		return CHARGE_TAIJUTSU.equals(stance);
	}
}
