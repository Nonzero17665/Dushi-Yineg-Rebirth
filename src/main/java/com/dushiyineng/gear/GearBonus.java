package com.dushiyineng.gear;

import java.util.Map;

/**
 * 玩家当前所有装备累加后的最终值。已夹取上限，其他系统直接使用。
 */
public record GearBonus(
		float skillPower,
		float costReduction,
		float cooldownReduction,
		float energyMax,
		float energyRegen,
		float guardCostReduction,
		int guardWindow,
		float dodge,
		float damageReduction,
		float movement,
		float reputation,
		Map<String, Integer> setCounts) {

	public static final GearBonus EMPTY = new GearBonus(0.0F, 0.0F, 0.0F, 0.0F, 0.0F,
			0.0F, 0, 0.0F, 0.0F, 0.0F, 0.0F, Map.of());

	public float skillMultiplier() {
		return 1.0F + skillPower;
	}

	public float costMultiplier() {
		return 1.0F - costReduction;
	}

	public float cooldownMultiplier() {
		return 1.0F - cooldownReduction;
	}

	public float energyMaxMultiplier() {
		return 1.0F + energyMax;
	}

	public float energyRegenMultiplier() {
		return 1.0F + energyRegen;
	}

	public float guardCostMultiplier() {
		return 1.0F - guardCostReduction;
	}

	public float reputationMultiplier() {
		return 1.0F + reputation;
	}
}
