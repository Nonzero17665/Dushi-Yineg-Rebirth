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

	/** 单个异能的掌握度上限。 */
	public static final double MASTERY_MAX = 100.0D;

	/** 从未做过能力测定。 */
	public static final int UNASSESSED = -2;
	/** 做过测定，结论是"无能力者"（Level 0）。 */
	public static final int LEVEL_ZERO = -1;

	public static final Codec<AbilityState> CODEC = RecordCodecBuilder.create(instance -> instance.group(
			ResourceLocation.CODEC.optionalFieldOf("ability").forGetter(s -> Optional.ofNullable(s.ability)),
			// 不写 intRange：旧存档里若有超出范围的等级，读档时夹到合法区间，而不是整条状态解析失败。
			Codec.INT.optionalFieldOf("grade", 0).forGetter(s -> s.grade),
			Codec.DOUBLE.optionalFieldOf("progress", 0.0).forGetter(s -> s.progress),
			// 登记等级：-2 未测定、-1 无能力者、0～5 对应 E～S
			Codec.INT.optionalFieldOf("assessed", UNASSESSED).forGetter(s -> s.assessedGrade),
			Codec.LONG.optionalFieldOf("next_assess_at", 0L).forGetter(s -> s.nextAssessAt),
			// 异能掌握度：技能 id → 0～100。旧存档没有这一项，按空表处理。
			Codec.unboundedMap(Codec.STRING, Codec.DOUBLE).optionalFieldOf("mastery", java.util.Map.of())
					.forGetter(s -> java.util.Map.copyOf(s.mastery))
	).apply(instance, (ability, grade, progress, assessed, nextAssessAt, mastery) -> {
		AbilityState state = new AbilityState();
		state.ability = ability.orElse(null);
		state.grade = Math.max(0, Math.min(MAX_GRADE, grade));
		state.progress = Math.max(0.0, progress);
		state.assessedGrade = Math.max(UNASSESSED, Math.min(MAX_GRADE, assessed));
		state.nextAssessAt = Math.max(0L, nextAssessAt);
		mastery.forEach((key, value) -> {
			ResourceLocation id = ResourceLocation.tryParse(key);
			if (id != null && value != null) {
				state.mastery.put(key, Math.max(0.0, Math.min(MASTERY_MAX, value)));
			}
		});
		return state;
	}));

	@Nullable
	private ResourceLocation ability;
	private int grade;
	private double progress;
	private int assessedGrade = UNASSESSED;
	private long nextAssessAt;
	/** 技能 id 文本 → 掌握度 0～100。 */
	private final java.util.Map<String, Double> mastery = new java.util.HashMap<>();

	/**
	 * 该评定等级能承载的掌握度上限：E 20 → S 100。
	 *
	 * <p>低评定撑不起满掌握度，是「档内差距」的第二个来源；它也让等级森严保持单调。
	 */
	public static double masteryCap(int grade) {
		return 20.0D + 16.0D * Math.max(0, Math.min(MAX_GRADE, grade));
	}

	/** 某个技能的掌握度（0～100）。 */
	public double masteryOf(ResourceLocation id) {
		return mastery.getOrDefault(id.toString(), 0.0D);
	}

	/** 累计掌握度之和，供战力 PR 使用。 */
	public double masterySum() {
		double sum = 0.0D;
		for (double value : mastery.values()) {
			sum += value;
		}
		return sum;
	}

	/** 用一次技能加深掌握度；超出上限就夹住。 */
	public void addMastery(ResourceLocation id, double amount) {
		if (id == null || amount <= 0.0D) {
			return;
		}
		String key = id.toString();
		double cap = masteryCap(grade);
		double next = Math.min(cap, mastery.getOrDefault(key, 0.0D) + amount);
		mastery.put(key, next);
	}

	/**
	 * 迁移用：把旧技能 id 的掌握度挪到新技能 id 上（技能重做、旧 id 退役时用）。
	 * 目标已有更高值时保留更高的那一个。
	 */
	public void renameMastery(ResourceLocation from, ResourceLocation to) {
		if (from == null || to == null) {
			return;
		}
		Double value = mastery.remove(from.toString());
		if (value != null) {
			mastery.merge(to.toString(), value, Math::max);
		}
	}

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

	/** 最近一次测定登记的等级：{@link #UNASSESSED}、{@link #LEVEL_ZERO}，或 0～5。 */
	public int assessedGrade() {
		return assessedGrade;
	}

	/** 下一次可以做测定的游戏时间。0 表示随时可测。 */
	public long nextAssessAt() {
		return nextAssessAt;
	}

	/** 落一次测定结果。{@code grade} 传 {@link #LEVEL_ZERO} 表示判定为无能力者。 */
	public void markAssessed(int grade, long nextAssessAt) {
		this.assessedGrade = Math.max(LEVEL_ZERO, Math.min(MAX_GRADE, grade));
		this.nextAssessAt = Math.max(0L, nextAssessAt);
	}

	/** 清掉登记（重置觉醒时用），不影响个人评定本身。 */
	public void forgetAssessment() {
		this.assessedGrade = UNASSESSED;
		this.nextAssessAt = 0L;
	}

	/** 觉醒。重复觉醒由服务层拒绝，这里只负责落状态。 */
	public void awaken(ResourceLocation id) {
		this.ability = id;
		this.grade = 0;
		this.progress = 0.0;
		// 换了异能，旧登记作废：下次测定要按新异能重新评。
		this.assessedGrade = UNASSESSED;
		this.nextAssessAt = 0L;
	}

	/** 开发者重置用；清掉异能但保留已学会的技能。 */
	public void reset() {
		this.ability = null;
		this.grade = 0;
		this.progress = 0.0;
		this.assessedGrade = UNASSESSED;
		this.nextAssessAt = 0L;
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
