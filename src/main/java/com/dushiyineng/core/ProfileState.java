package com.dushiyineng.core;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

/**
 * 身体数据。三项都只影响位移、衔接与能量上限，**不参与伤害结算**。
 *
 * <p>伤害不随任何属性成长 —— 这是本项目的一条设计底线：
 * 强不强取决于你怎么打，不取决于面板上的数字。
 */
public final class ProfileState {
	public static final Codec<ProfileState> CODEC = RecordCodecBuilder.create(instance -> instance.group(
			Codec.intRange(0, 100).optionalFieldOf("physique", 20).forGetter(s -> s.physique),
			Codec.intRange(0, 100).optionalFieldOf("reaction", 20).forGetter(s -> s.reaction),
			Codec.intRange(0, 100).optionalFieldOf("load", 20).forGetter(s -> s.load)
	).apply(instance, (physique, reaction, load) -> {
		ProfileState state = new ProfileState();
		state.physique = physique;
		state.reaction = reaction;
		state.load = load;
		return state;
	}));

	private int physique = 20;
	private int reaction = 20;
	private int load = 20;

	public int physique() {
		return physique;
	}

	public int reaction() {
		return reaction;
	}

	public int load() {
		return load;
	}

	public void setPhysique(int value) {
		this.physique = Math.max(0, Math.min(100, value));
	}

	public void setReaction(int value) {
		this.reaction = Math.max(0, Math.min(100, value));
	}

	public void setLoad(int value) {
		this.load = Math.max(0, Math.min(100, value));
	}
}
