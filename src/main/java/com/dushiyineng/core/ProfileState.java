package com.dushiyineng.core;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

/**
 * 身体数据：四维加点。
 *
 * <p>体魄 → 生命与防御体力；反应 → 冷却与蓄力；负荷 → 能量与消耗；威力 → 伤害与击退。
 * 数值只做百分比修正，不重写技能基础值；具体公式在 {@link StageStats}。
 */
public final class ProfileState {
	public static final int BASE = 20;

	public static final Codec<ProfileState> CODEC = RecordCodecBuilder.create(instance -> instance.group(
			Codec.intRange(0, 100).optionalFieldOf("physique", BASE).forGetter(s -> s.physique),
			Codec.intRange(0, 100).optionalFieldOf("reaction", BASE).forGetter(s -> s.reaction),
			Codec.intRange(0, 100).optionalFieldOf("load", BASE).forGetter(s -> s.load),
			Codec.intRange(0, 100).optionalFieldOf("potency", BASE).forGetter(s -> s.potency),
			Codec.intRange(0, 999).optionalFieldOf("free_points", 0).forGetter(s -> s.freePoints)
	).apply(instance, (physique, reaction, load, potency, freePoints) -> {
		ProfileState state = new ProfileState();
		state.physique = physique;
		state.reaction = reaction;
		state.load = load;
		state.potency = potency;
		state.freePoints = freePoints;
		return state;
	}));

	private int physique = BASE;
	private int reaction = BASE;
	private int load = BASE;
	private int potency = BASE;
	private int freePoints;

	public int physique() {
		return physique;
	}

	public int reaction() {
		return reaction;
	}

	public int load() {
		return load;
	}

	public int potency() {
		return potency;
	}

	public int freePoints() {
		return freePoints;
	}

	public int value(ProfileStat stat) {
		return switch (stat) {
			case PHYSIQUE -> physique;
			case REACTION -> reaction;
			case LOAD -> load;
			case POTENCY -> potency;
		};
	}

	public void grantPoints(int points) {
		if (points > 0) {
			this.freePoints += points;
		}
	}

	/**
	 * 花自由点加一维。
	 *
	 * @param cap 当前个人评定允许的单项上限
	 * @return 是否成功
	 */
	public boolean allocate(ProfileStat stat, int points, int cap) {
		if (points <= 0 || points > freePoints) {
			return false;
		}
		int current = value(stat);
		if (current + points > cap) {
			return false;
		}
		int value = current + points;
		switch (stat) {
			case PHYSIQUE -> physique = value;
			case REACTION -> reaction = value;
			case LOAD -> load = value;
			case POTENCY -> potency = value;
		}
		freePoints -= points;
		return true;
	}

	/** 老存档迁移判断：四维还是初始值且没有自由点。 */
	public boolean isUntouched() {
		return physique == BASE && reaction == BASE && load == BASE && potency == BASE && freePoints == 0;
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

	public void setPotency(int value) {
		this.potency = Math.max(0, Math.min(100, value));
	}
}
