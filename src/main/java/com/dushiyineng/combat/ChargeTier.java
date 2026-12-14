package com.dushiyineng.combat;

/**
 * 蓄力档位。
 *
 * <p>轻击/重击/连击以及任何 {@code damage > 0} 的技能都能蓄力。
 * 蓄力本身不额外扣能量；出手时按档位放大伤害、消耗、击退与上挑。
 *
 * <p>档位只看按住时长，不看技能种类：
 * <ul>
 *   <li>0～11 tick：不蓄力，1.0×；</li>
 *   <li>12～27 tick：小幅蓄力，1.6× 伤害；</li>
 *   <li>28～40 tick：满蓄力，2.4× 伤害。</li>
 * </ul>
 */
public enum ChargeTier {
	NONE(1.0, 1.0, 1.0, 1.0),
	MINOR(1.6, 1.2, 1.3, 1.2),
	MAJOR(2.4, 1.5, 1.6, 1.4);

	public static final int MINOR_TICKS = 12;
	public static final int MAJOR_TICKS = 28;

	private final double damageMultiplier;
	private final double costMultiplier;
	private final double knockbackMultiplier;
	private final double launchMultiplier;

	ChargeTier(double damageMultiplier, double costMultiplier, double knockbackMultiplier, double launchMultiplier) {
		this.damageMultiplier = damageMultiplier;
		this.costMultiplier = costMultiplier;
		this.knockbackMultiplier = knockbackMultiplier;
		this.launchMultiplier = launchMultiplier;
	}

	public double damageMultiplier() {
		return damageMultiplier;
	}

	public double costMultiplier() {
		return costMultiplier;
	}

	public double knockbackMultiplier() {
		return knockbackMultiplier;
	}

	public double launchMultiplier() {
		return launchMultiplier;
	}

	public static ChargeTier fromTicks(int ticks) {
		if (ticks >= MAJOR_TICKS) {
			return MAJOR;
		}
		if (ticks >= MINOR_TICKS) {
			return MINOR;
		}
		return NONE;
	}
}
