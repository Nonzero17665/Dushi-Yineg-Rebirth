package com.dushiyineng.gear;

import com.dushiyineng.core.AbilityRarity;

/**
 * 单件装备的静态数值。
 *
 * <p>全部用百分比小数存储，最终在 {@link GearService} 里累加并夹取上限。
 * 这样“套装 + 饰品 + 武器”叠起来也不会突破设计预算。
 */
public record GearProfile(
		GearKind kind,
		AbilityRarity rarity,
		String set,
		String slot,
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
		String passiveKey) {

	public static Builder builder(GearKind kind, AbilityRarity rarity) {
		return new Builder(kind, rarity);
	}

	public boolean hasSet() {
		return set != null && !set.isBlank();
	}

	public boolean hasPassive() {
		return passiveKey != null && !passiveKey.isBlank();
	}

	public GearProfile withSlot(String value) {
		return new GearProfile(kind, rarity, set, value, skillPower, costReduction,
				cooldownReduction, energyMax, energyRegen, guardCostReduction, guardWindow,
				dodge, damageReduction, movement, reputation, passiveKey);
	}

	public static final class Builder {
		private final GearKind kind;
		private final AbilityRarity rarity;
		private String set;
		private String slot;
		private float skillPower;
		private float costReduction;
		private float cooldownReduction;
		private float energyMax;
		private float energyRegen;
		private float guardCostReduction;
		private int guardWindow;
		private float dodge;
		private float damageReduction;
		private float movement;
		private float reputation;
		private String passiveKey;

		private Builder(GearKind kind, AbilityRarity rarity) {
			this.kind = kind;
			this.rarity = rarity;
		}

		public Builder set(String value) {
			this.set = value;
			return this;
		}

		public Builder slot(String value) {
			this.slot = value;
			return this;
		}

		public Builder skillPower(float value) {
			this.skillPower = value;
			return this;
		}

		public Builder costReduction(float value) {
			this.costReduction = value;
			return this;
		}

		public Builder cooldownReduction(float value) {
			this.cooldownReduction = value;
			return this;
		}

		public Builder energyMax(float value) {
			this.energyMax = value;
			return this;
		}

		public Builder energyRegen(float value) {
			this.energyRegen = value;
			return this;
		}

		public Builder guardCostReduction(float value) {
			this.guardCostReduction = value;
			return this;
		}

		public Builder guardWindow(int value) {
			this.guardWindow = value;
			return this;
		}

		public Builder dodge(float value) {
			this.dodge = value;
			return this;
		}

		public Builder damageReduction(float value) {
			this.damageReduction = value;
			return this;
		}

		public Builder movement(float value) {
			this.movement = value;
			return this;
		}

		public Builder reputation(float value) {
			this.reputation = value;
			return this;
		}

		public Builder passive(String value) {
			this.passiveKey = value;
			return this;
		}

		public GearProfile build() {
			return new GearProfile(kind, rarity, set, slot, skillPower, costReduction,
					cooldownReduction, energyMax, energyRegen, guardCostReduction, guardWindow,
					dodge, damageReduction, movement, reputation, passiveKey);
		}
	}
}
