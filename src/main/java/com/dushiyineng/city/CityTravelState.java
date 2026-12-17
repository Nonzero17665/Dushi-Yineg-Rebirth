package com.dushiyineng.city;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

/**
 * 玩家城际通勤状态：最近一次离开的主世界位置、冷却与终端发放标记。
 *
 * <p>只保存服务端可验证的数据；客户端只收到快照用于终端菜单显示。
 */
public final class CityTravelState {
	public static final Codec<CityTravelState> CODEC = RecordCodecBuilder.create(instance -> instance.group(
			Codec.BOOL.optionalFieldOf("has_return", false).forGetter(s -> s.hasReturn),
			Codec.STRING.optionalFieldOf("return_dimension", "minecraft:overworld").forGetter(s -> s.returnDimension),
			Codec.DOUBLE.optionalFieldOf("return_x", 0.0D).forGetter(s -> s.returnX),
			Codec.DOUBLE.optionalFieldOf("return_y", 64.0D).forGetter(s -> s.returnY),
			Codec.DOUBLE.optionalFieldOf("return_z", 0.0D).forGetter(s -> s.returnZ),
			Codec.LONG.optionalFieldOf("cooldown_until", 0L).forGetter(s -> s.cooldownUntil)
	).apply(instance, CityTravelState::fromCodec));

	private boolean hasReturn;
	private String returnDimension = "minecraft:overworld";
	private double returnX;
	private double returnY = 64.0D;
	private double returnZ;
	private long cooldownUntil;

	public CityTravelState() {
	}

	private static CityTravelState fromCodec(boolean hasReturn, String returnDimension, double x, double y,
			double z, long cooldownUntil) {
		CityTravelState state = new CityTravelState();
		state.hasReturn = hasReturn;
		state.returnDimension = returnDimension == null || returnDimension.isBlank()
				? "minecraft:overworld" : returnDimension;
		state.returnX = Double.isFinite(x) ? x : 0.0D;
		state.returnY = Double.isFinite(y) ? y : 64.0D;
		state.returnZ = Double.isFinite(z) ? z : 0.0D;
		state.cooldownUntil = Math.max(0L, cooldownUntil);
		return state;
	}

	public boolean hasReturn() {
		return hasReturn;
	}

	public String returnDimension() {
		return returnDimension;
	}

	public double returnX() {
		return returnX;
	}

	public double returnY() {
		return returnY;
	}

	public double returnZ() {
		return returnZ;
	}

	public void recordReturn(String dimension, double x, double y, double z) {
		this.hasReturn = true;
		this.returnDimension = dimension;
		this.returnX = x;
		this.returnY = y;
		this.returnZ = z;
	}

	public long cooldownUntil() {
		return cooldownUntil;
	}

	public void setCooldownUntil(long gameTime) {
		this.cooldownUntil = Math.max(0L, gameTime);
	}

	public long remainingCooldown(long gameTime) {
		return Math.max(0L, cooldownUntil - gameTime);
	}
}
