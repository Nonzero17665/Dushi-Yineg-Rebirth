package com.dushiyineng.combat;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

/**
 * 防御状态。只存跨会话有意义的部分：体力与破防截止时间。
 *
 * <p>"是否正在防御"不落盘 —— 服务器重启后没人按着键，留着这个状态只会让人卡在防御姿态里。
 */
public final class GuardState {
	public static final float MAX_STAMINA = 100.0F;

	public static final Codec<GuardState> CODEC = RecordCodecBuilder.create(instance -> instance.group(
			Codec.FLOAT.optionalFieldOf("stamina", MAX_STAMINA).forGetter(s -> s.stamina),
			Codec.LONG.optionalFieldOf("broken_until", 0L).forGetter(s -> s.brokenUntil)
	).apply(instance, (stamina, brokenUntil) -> {
		GuardState state = new GuardState();
		state.stamina = stamina;
		state.brokenUntil = brokenUntil;
		return state;
	}));

	private float stamina = MAX_STAMINA;
	private long brokenUntil;

	public float stamina() {
		return stamina;
	}

	public void setStamina(float value) {
		this.stamina = Math.max(0.0F, Math.min(MAX_STAMINA, value));
	}

	public void consume(float cost) {
		setStamina(stamina - cost);
	}

	public long brokenUntil() {
		return brokenUntil;
	}

	public void breakUntil(long gameTime) {
		this.brokenUntil = gameTime;
		this.stamina = 0.0F;
	}

	public boolean isBroken(long gameTime) {
		return gameTime < brokenUntil;
	}

	/** 每 tick 恢复少量体力，脱战久了自然回满。 */
	public void regenerate() {
		if (stamina < MAX_STAMINA) {
			stamina = Math.min(MAX_STAMINA, stamina + 0.25F);
		}
	}
}
