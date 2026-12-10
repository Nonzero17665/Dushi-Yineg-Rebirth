package com.dushiyineng.combat;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

/**
 * 一个技能的时间骨架。只描述时序，不含伤害数值，也不含名字。
 *
 * <p>id 由数据包里的文件路径决定（{@code data/<命名空间>/dushiyineng/skill/<id>.json}），
 * 不写在 JSON 里 —— 避免"文件名"和"内部 id"两个真相来源。
 *
 * <p>时序单位是 tick（20 tick = 1 秒）。基线：轻击 0.7s（14 tick）、中技 1.1s（22 tick）、
 * 大招 1.8s（36 tick）；命中帧落在起手段的 55%–70%。
 *
 * <p>刻意不包含任何"战力"字段：五类本源各自结算，不存在统一的强度标量。
 */
public record SkillType(
		int windup,
		int impactWindow,
		int recovery
) {
	public static final Codec<SkillType> CODEC = RecordCodecBuilder.create(instance -> instance.group(
			Codec.intRange(0, 100).fieldOf("windup").forGetter(SkillType::windup),
			Codec.intRange(1, 100).fieldOf("impact_window").forGetter(SkillType::impactWindow),
			Codec.intRange(0, 100).fieldOf("recovery").forGetter(SkillType::recovery)
	).apply(instance, SkillType::new));

	public SkillType {
		if (windup + impactWindow + recovery <= 0) {
			throw new IllegalArgumentException("技能总时长为零");
		}
	}

	/** 总帧数。 */
	public int total() {
		return windup + impactWindow + recovery;
	}

	/** 当前 tick 所处的阶段。 */
	public SkillPhase phaseAt(int tick) {
		if (tick < 0 || tick >= total()) {
			return SkillPhase.IDLE;
		}
		if (tick < windup) {
			return SkillPhase.WINDUP;
		}
		if (tick < windup + impactWindow) {
			return SkillPhase.IMPACT;
		}
		return SkillPhase.RECOVERY;
	}

	/**
	 * 收招末段的取消窗口（tick 数）。
	 *
	 * <p>只允许同层级技能接续，避免"取消收招"变成免费取消全部后摇。
	 */
	public int cancelWindow() {
		return Math.min(4, recovery);
	}

	public boolean inCancelWindow(int tick) {
		return recovery > 0 && tick >= total() - cancelWindow() && tick < total();
	}
}
