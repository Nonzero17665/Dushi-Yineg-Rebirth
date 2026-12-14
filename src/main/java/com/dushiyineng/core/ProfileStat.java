package com.dushiyineng.core;

import net.minecraft.util.StringRepresentable;

/**
 * 四维加点。每一维都必须映射到已有的战斗公式，不做“面板好看但没用”的属性。
 */
public enum ProfileStat implements StringRepresentable {
	PHYSIQUE("physique"),
	REACTION("reaction"),
	LOAD("load"),
	POTENCY("potency");

	private final String name;

	ProfileStat(String name) {
		this.name = name;
	}

	@Override
	public String getSerializedName() {
		return name;
	}

	public String translationKey() {
		return "stat.dushiyineng." + name;
	}

	public static ProfileStat byOrdinal(int ordinal) {
		ProfileStat[] values = values();
		return ordinal >= 0 && ordinal < values.length ? values[ordinal] : PHYSIQUE;
	}

	public static ProfileStat byName(String name) {
		for (ProfileStat stat : values()) {
			if (stat.name.equals(name)) {
				return stat;
			}
		}
		return PHYSIQUE;
	}
}
