package com.dushiyineng.core;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.Optional;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.Nullable;

/**
 * 玩家的异能状态。两条 E～S 分开存：
 * <ul>
 *   <li>{@code ability} —— 觉醒了哪一种异能；它的稀有度由 {@link AbilityType} 固定，</li>
 *   <li>{@code grade} / {@code progress} —— <b>个人评定</b>，独立成长，同样用 E～S 表示。</li>
 * </ul>
 *
 * <p>异能稀有度不构成个人上限。任何稀有度的持有者都能从个人 E 级成长到 S 级。
 */
public final class AbilityState {
	/** 个人评定 0～5，对应 E、D、C、B、A、S。 */
	public static final int MAX_GRADE = 5;

	public static final Codec<AbilityState> CODEC = RecordCodecBuilder.create(instance -> instance.group(
			ResourceLocation.CODEC.optionalFieldOf("ability").forGetter(s -> Optional.ofNullable(s.ability)),
			// 不写 intRange：旧存档里若有超出范围的等级，读档时夹到合法区间，而不是整条状态解析失败。
			Codec.INT.optionalFieldOf("grade", 0).forGetter(s -> s.grade),
			Codec.DOUBLE.optionalFieldOf("progress", 0.0).forGetter(s -> s.progress)
	).apply(instance, (ability, grade, progress) -> {
		AbilityState state = new AbilityState();
		state.ability = ability.orElse(null);
		state.grade = Math.max(0, Math.min(MAX_GRADE, grade));
		state.progress = Math.max(0.0, progress);
		return state;
	}));

	@Nullable
	private ResourceLocation ability;
	private int grade;
	private double progress;

	public boolean isAwakened() {
		return ability != null;
	}

	@Nullable
	public ResourceLocation abilityId() {
		return ability;
	}

	public int grade() {
		return grade;
	}

	public double progress() {
		return progress;
	}

	/** 觉醒。重复觉醒由服务层拒绝，这里只负责落状态。 */
	public void awaken(ResourceLocation id) {
		this.ability = id;
		this.grade = 0;
		this.progress = 0.0;
	}

	/** 开发者重置用；清掉异能但保留已学会的技能。 */
	public void reset() {
		this.ability = null;
		this.grade = 0;
		this.progress = 0.0;
	}

	/** E→D→C→B→A→S 的成长需求：后两档明显变慢，避免高武评级白给。 */
	private static final double[] REQUIREMENTS = {100.0, 160.0, 240.0, 340.0, 480.0};

	/** 升到下一级所需成长。等级越高越慢。 */
	public double requirementForNext() {
		return grade >= MAX_GRADE ? 0.0 : REQUIREMENTS[grade];
	}

	/**
	 * 累积成长。可一次跨多级。
	 *
	 * @return 本次升了几级
	 */
	public int addProgress(double amount) {
		if (amount <= 0.0 || grade >= MAX_GRADE) {
			return 0;
		}
		progress += amount;
		int gained = 0;
		while (grade < MAX_GRADE && progress >= requirementForNext()) {
			progress -= requirementForNext();
			grade++;
			gained++;
		}
		if (grade >= MAX_GRADE) {
			progress = 0.0;
		}
		return gained;
	}

	/** 开发者命令强制升一级；到顶返回 false。 */
	public boolean promote() {
		if (grade >= MAX_GRADE) {
			return false;
		}
		grade++;
		progress = 0.0;
		return true;
	}
}
