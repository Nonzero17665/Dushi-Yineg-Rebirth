package com.dushiyineng.combat;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.Optional;
import net.minecraft.resources.ResourceLocation;

/**
 * 附着实体的战斗状态。玩家与生物共用同一套。
 *
 * <p>只记录"当前在做什么"以及做到第几帧 —— 不记录强度、不记录胜率、不记录评价。
 */
public final class CombatState {
	public static final Codec<CombatState> CODEC = RecordCodecBuilder.create(instance -> instance.group(
			ResourceLocation.CODEC.optionalFieldOf("skill").forGetter(s -> Optional.ofNullable(s.skillId)),
			Codec.INT.optionalFieldOf("tick", 0).forGetter(s -> s.tick),
			Codec.LONG.optionalFieldOf("cooldown_until", 0L).forGetter(s -> s.cooldownUntil)
	).apply(instance, (skill, tick, cd) -> {
		CombatState state = new CombatState();
		state.skillId = skill.orElse(null);
		state.tick = tick;
		state.cooldownUntil = cd;
		return state;
	}));

	private ResourceLocation skillId;
	private int tick;
	private long cooldownUntil;

	public boolean isIdle() {
		return skillId == null;
	}

	public ResourceLocation skillId() {
		return skillId;
	}

	public int tick() {
		return tick;
	}

	public void start(ResourceLocation id) {
		this.skillId = id;
		this.tick = 0;
	}

	public void advance() {
		this.tick++;
	}

	public void stop() {
		this.skillId = null;
		this.tick = 0;
	}

	/** 硬控：立即中断，不进入收招。 */
	public void interrupt() {
		stop();
	}

	public long cooldownUntil() {
		return cooldownUntil;
	}

	public void setCooldownUntil(long gameTime) {
		this.cooldownUntil = gameTime;
	}

	public boolean onCooldown(long gameTime) {
		return gameTime < cooldownUntil;
	}
}
