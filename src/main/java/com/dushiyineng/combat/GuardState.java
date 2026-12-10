package com.dushiyineng.combat;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

/**
 * 防御状态。
 *
 * <p>体力已经并入 {@link EnergyPool}，这里只剩"破防到什么时候"。
 * 是否正在防御不落盘 —— 服务器重启后没人按着键，留着这个状态只会让人卡在防御姿态里。
 */
public final class GuardState {
	public static final Codec<GuardState> CODEC = RecordCodecBuilder.create(instance -> instance.group(
			Codec.LONG.optionalFieldOf("broken_until", 0L).forGetter(s -> s.brokenUntil)
	).apply(instance, brokenUntil -> {
		GuardState state = new GuardState();
		state.brokenUntil = brokenUntil;
		return state;
	}));

	private long brokenUntil;

	public long brokenUntil() {
		return brokenUntil;
	}

	public void breakUntil(long gameTime) {
		this.brokenUntil = gameTime;
	}

	public boolean isBroken(long gameTime) {
		return gameTime < brokenUntil;
	}
}
