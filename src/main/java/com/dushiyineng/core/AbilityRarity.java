package com.dushiyineng.core;

import com.mojang.serialization.Codec;
import net.minecraft.util.StringRepresentable;

/**
 * 异能稀有度。E 最低、S 最高，数值只决定随机觉醒时的权重与面板显示，
 * <b>不封顶个人评定</b> —— 任何稀有度的异能都能一路成长到个人 S 级。
 */
public enum AbilityRarity implements StringRepresentable {
	E("e", 40),
	D("d", 25),
	C("c", 16),
	B("b", 10),
	A("a", 6),
	S("s", 3);

	public static final Codec<AbilityRarity> CODEC = StringRepresentable.fromEnum(AbilityRarity::values);

	private final String name;
	private final int weight;

	AbilityRarity(String name, int weight) {
		this.name = name;
		this.weight = weight;
	}

	@Override
	public String getSerializedName() {
		return name;
	}

	/** 随机觉醒时的权重。E 多、S 少。 */
	public int weight() {
		return weight;
	}

	public String translationKey() {
		return "rarity.dushiyineng." + name;
	}

	public static AbilityRarity byOrdinal(int ordinal) {
		AbilityRarity[] values = values();
		return ordinal >= 0 && ordinal < values.length ? values[ordinal] : E;
	}
}
