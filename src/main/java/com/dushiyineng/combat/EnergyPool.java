package com.dushiyineng.combat;

import com.dushiyineng.gear.GearService;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

/**
 * 通用能量池。全项目**只有这一条**。
 *
 * <p>设计上的一句话：本源不生产能量，只决定能量怎么花。
 * 五类本源仍然各自独立、不共用强度标量，但不会再退化成五条槽。
 *
 * <p>防御与出手共用同一条池子 —— "要不要举盾"才成为真正的取舍，
 * 而不是白送一份体力。
 */
public final class EnergyPool {
	public static final float BASE_MAX = 100.0F;

	/** 停手多久之后开始回能。 */
	private static final int REGEN_DELAY_TICKS = 60;
	private static final float REGEN_PER_TICK = 0.5F;

	/** 自测/面板用：停手后多久开始回能（tick）。 */
	public static int regenDelayTicks() {
		return REGEN_DELAY_TICKS;
	}

	public static final Codec<EnergyPool> CODEC = RecordCodecBuilder.create(instance -> instance.group(
			Codec.FLOAT.optionalFieldOf("current", BASE_MAX).forGetter(p -> p.current),
			Codec.FLOAT.optionalFieldOf("max", BASE_MAX).forGetter(p -> p.max),
			Codec.LONG.optionalFieldOf("last_spend", 0L).forGetter(p -> p.lastSpendTick)
	).apply(instance, (current, max, lastSpend) -> {
		EnergyPool pool = new EnergyPool();
		pool.max = Math.max(1.0F, max);
		pool.current = Math.max(0.0F, Math.min(pool.max, current));
		pool.lastSpendTick = lastSpend;
		return pool;
	}));

	private float current = BASE_MAX;
	private float max = BASE_MAX;
	private long lastSpendTick;

	public float current() {
		return current;
	}

	public float max() {
		return max;
	}

	public float ratio() {
		return max <= 0.0F ? 0.0F : current / max;
	}

	public void setCurrent(float value) {
		this.current = Math.max(0.0F, Math.min(max, value));
	}

	public void setMax(float value) {
		this.max = Math.max(1.0F, value);
		this.current = Math.min(this.current, this.max);
	}

	public void refill() {
		this.current = this.max;
	}

	public boolean has(float cost) {
		return current >= cost;
	}

	/** 扣费。不够就不扣、返回 false —— 调用方必须据此拒绝动作，不允许"欠费施法"。 */
	public boolean spend(float cost, long gameTime) {
		if (cost <= 0.0F) {
			lastSpendTick = gameTime;
			return true;
		}
		if (current < cost) {
			return false;
		}
		current -= cost;
		lastSpendTick = gameTime;
		return true;
	}

	/**
	 * 每 tick 恢复。
	 *
	 * @param defending 防御期间不回能：举着盾回气会让"消耗战"失效
	 * @param perTick   阶段表给出的回能速率，由个人评定与负荷四维决定
	 */
	public void tickRegen(long gameTime, boolean defending, float perTick) {
		if (defending || current >= max) {
			return;
		}
		if (gameTime - lastSpendTick < REGEN_DELAY_TICKS) {
			return;
		}
		current = Math.min(max, current + perTick);
	}

	/** 每 tick 给维度内玩家回能。防御中不回 —— 举着盾回气会让消耗战失效。 */
	public static void tickLevel(net.minecraft.server.level.ServerLevel level) {
		for (net.minecraft.server.level.ServerPlayer player : level.players()) {
			EnergyPool pool = player.getAttached(com.dushiyineng.core.DshAttachments.ENERGY);
			if (pool != null) {
				com.dushiyineng.core.AbilityState ability = player.getAttached(
						com.dushiyineng.core.DshAttachments.ABILITY);
				com.dushiyineng.core.ProfileState profile = player.getAttachedOrCreate(
						com.dushiyineng.core.DshAttachments.PROFILE);
				int grade = ability != null && ability.isAwakened() ? ability.grade() : -1;
				float perTick = grade >= 0
						? com.dushiyineng.core.StageStats.regenPerTick(grade, profile)
						: REGEN_PER_TICK;
				pool.tickRegen(level.getGameTime(), GuardController.isGuarding(player),
						perTick * GearService.energyRegenMultiplier(player)
								* com.dushiyineng.core.DevelopmentService.regenMultiplier(player));
			}
		}
	}
}
