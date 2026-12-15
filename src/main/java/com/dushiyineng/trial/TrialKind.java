package com.dushiyineng.trial;

import com.mojang.serialization.Codec;
import net.minecraft.util.StringRepresentable;

/**
 * 试炼的记分方式。分数一律"越高越好"，这样存档里只需要一个 best。
 */
public enum TrialKind implements StringRepresentable {
	/** 八格靶：一轮里命中过的不同目标数。 */
	EIGHT_TARGET("eight_target"),
	/** 连段：最长连续出手段数（两次起手间隔 ≤ {@link TrialService#CHAIN_GAP_TICKS}）。 */
	COMBO_CHAIN("combo_chain"),
	/** 格挡：一轮里的完美防御次数。 */
	PERFECT_GUARD("perfect_guard"),
	/** 对撞：一轮里保持存活的时间（tick）；中途倒下记 0。 */
	DUEL_SURVIVE("duel_survive");

	public static final Codec<TrialKind> CODEC = StringRepresentable.fromEnum(TrialKind::values);

	private final String name;

	TrialKind(String name) {
		this.name = name;
	}

	@Override
	public String getSerializedName() {
		return name;
	}
}
