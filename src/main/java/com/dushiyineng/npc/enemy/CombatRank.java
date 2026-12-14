package com.dushiyineng.npc.enemy;

import com.mojang.serialization.Codec;
import net.minecraft.util.StringRepresentable;

/**
 * 敌人等阶。与玩家个人评定共用 E～S 六档，但乘数独立配置；
 * 不要把玩家成长倍率直接套到敌人身上，否则 S 级会变成不可能击杀的数值怪。
 */
public enum CombatRank implements StringRepresentable {
	E("E", 1.0, 1.0, 1.0, 1.0),
	D("D", 1.2, 1.15, 1.15, 1.2),
	C("C", 1.5, 1.4, 1.3, 1.4),
	B("B", 1.8, 1.8, 1.5, 1.7),
	A("A", 2.2, 2.3, 1.8, 2.0),
	S("S", 2.6, 3.0, 2.2, 2.5);

	public static final Codec<CombatRank> CODEC = StringRepresentable.fromEnum(CombatRank::values);

	private final String name;
	private final double healthMultiplier;
	private final double damageMultiplier;
	private final double armorMultiplier;
	private final double energyMultiplier;

	CombatRank(String name, double healthMultiplier, double damageMultiplier,
			double armorMultiplier, double energyMultiplier) {
		this.name = name;
		this.healthMultiplier = healthMultiplier;
		this.damageMultiplier = damageMultiplier;
		this.armorMultiplier = armorMultiplier;
		this.energyMultiplier = energyMultiplier;
	}

	@Override
	public String getSerializedName() {
		return name;
	}

	public double healthMultiplier() {
		return healthMultiplier;
	}

	public double damageMultiplier() {
		return damageMultiplier;
	}

	public double armorMultiplier() {
		return armorMultiplier;
	}

	public double energyMultiplier() {
		return energyMultiplier;
	}

	public int skillGrade() {
		return ordinal();
	}
}
