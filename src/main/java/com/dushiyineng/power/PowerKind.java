package com.dushiyineng.power;

/** 电力设施类型。所有设施共用一套方块实体与电网网络。 */
public enum PowerKind {
	WIND("wind_turbine", "风力涡轮机", Role.GENERATOR, 8_000L, 16.0D, 12.0D, 0),
	SOLAR("solar_array", "光伏阵列", Role.GENERATOR, 8_000L, 20.0D, 12.0D, 0),
	BATTERY("battery_bank", "储能电池组", Role.BATTERY, 160_000L, 0.0D, 12.0D, 4),
	RELAY("grid_relay", "城市电网中继塔", Role.RELAY, 4_000L, 0.0D, 24.0D, 9),
	DEVELOPER("ability_developer", "能力开发机", Role.CONSUMER, 0L, 32.0D, 12.0D, 11);

	public enum Role {
		GENERATOR, BATTERY, CONSUMER, RELAY
	}

	public final String id;
	public final String displayName;
	public final Role role;
	public final long capacity;
	public final double nominalRate;
	public final double linkRange;
	public final int light;

	PowerKind(String id, String displayName, Role role, long capacity, double nominalRate,
			double linkRange, int light) {
		this.id = id;
		this.displayName = displayName;
		this.role = role;
		this.capacity = capacity;
		this.nominalRate = nominalRate;
		this.linkRange = linkRange;
		this.light = light;
	}
}
