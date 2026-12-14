package com.dushiyineng.combat;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

/**
 * 极速者「时缓」与「加速」的个人设置。只影响自己 —— 同样拥有这个异能的别的玩家用他们自己的设置。
 *
 * <p>流速下限随个人评定提升：E 只能压到 60%，S 可以压到 10%。
 * 评定越高，时间能压得越慢、领域半径也越大；「加速」倍率则不受评定限制，只吃能量。
 *
 * @param flowPercent  时间流速百分比：50 = 世界按 50% 跑
 * @param selfSlowed   公平模式：自己的移速也跟着 flow 变慢（只赚视野，不赚相对速度）
 * @param hastePercent 加速倍率百分比：200 = 移速翻倍
 */
public record SpeedsterSettings(int flowPercent, boolean selfSlowed, int hastePercent) {
	public static final int MIN_FLOW = 10;
	public static final int MAX_FLOW = 100;
	public static final int MIN_HASTE = 125;
	public static final int MAX_HASTE = 400;
	public static final SpeedsterSettings DEFAULT = new SpeedsterSettings(50, false, 200);

	/** E～S 能压到的最低流速（等级越高，时间能压得越慢）。 */
	private static final int[] MIN_FLOW_BY_GRADE = {60, 50, 40, 30, 20, 10};
	/** E～S 的领域半径上限（格）。 */
	private static final double[] RADIUS_BY_GRADE = {32.0D, 44.0D, 56.0D, 72.0D, 88.0D, 104.0D};

	public static final Codec<SpeedsterSettings> CODEC = RecordCodecBuilder.create(instance -> instance.group(
			Codec.intRange(MIN_FLOW, MAX_FLOW).optionalFieldOf("flow", 50).forGetter(SpeedsterSettings::flowPercent),
			Codec.BOOL.optionalFieldOf("self_slowed", false).forGetter(SpeedsterSettings::selfSlowed),
			Codec.intRange(MIN_HASTE, MAX_HASTE).optionalFieldOf("haste", 200)
					.forGetter(SpeedsterSettings::hastePercent)
	).apply(instance, SpeedsterSettings::new));

	public SpeedsterSettings {
		flowPercent = Math.max(MIN_FLOW, Math.min(MAX_FLOW, flowPercent));
		hastePercent = Math.max(MIN_HASTE, Math.min(MAX_HASTE, hastePercent));
	}

	public double flow() {
		return flowPercent / 100.0D;
	}

	public double haste() {
		return hastePercent / 100.0D;
	}

	public static int minFlowPercent(int grade) {
		int index = Math.max(0, Math.min(MIN_FLOW_BY_GRADE.length - 1, grade));
		return MIN_FLOW_BY_GRADE[index];
	}

	public static double radiusCap(int grade) {
		int index = Math.max(0, Math.min(RADIUS_BY_GRADE.length - 1, grade));
		return RADIUS_BY_GRADE[index];
	}

	/** 把低于当前评定下限的流速抬到下限；其余不变。 */
	public SpeedsterSettings forGrade(int grade) {
		int floor = minFlowPercent(grade);
		if (flowPercent >= floor) {
			return this;
		}
		return new SpeedsterSettings(floor, selfSlowed, hastePercent);
	}
}
