package com.dushiyineng.npc.enemy;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.Map;
import net.minecraft.resources.ResourceLocation;

/**
 * 每只敌人的 AI 性格参数；全部可选，缺省时保持「按技能表顺序出招、不防御」。
 *
 * <p>不加 {@code ai} 字段的旧数据完全兼容。
 *
 * @param guard          面对玩家施法时是否自动普通防御（AI 防御不吃完美窗口）
 * @param evade          面对玩家施法时是否优先用自带无敌帧/位移的防御技能闪避
 * @param guardTicks     一次自动防御持续多少 tick
 * @param guardCooldown  两次自动防御之间至少间隔多少 tick
 * @param preferredDistance 与目标保持的距离（格）；0 = 不保持距离，照常近战接近
 * @param skillWeights   技能 id → 权重（1～100）；写了权重表才启用随机选招
 * @param skillConditions 技能 id → 出招条件（血量比例/距离/概率）；没写技能的按无门槛处理
 */
public record EnemyAiProfile(
		boolean guard,
		boolean evade,
		int guardTicks,
		int guardCooldown,
		double preferredDistance,
		Map<ResourceLocation, Integer> skillWeights,
		Map<ResourceLocation, SkillCondition> skillConditions
) {
	/**
	 * 一个技能的可选出招条件。全部是"不满足就跳过"，没有副作用。
	 *
	 * @param minHpRatio 自身血量比例下限（0～1）
	 * @param maxHpRatio 自身血量比例上限（0～1；1 = 不看血量）
	 * @param minDistance 与目标的最小距离（格，眼睛到身体中心）
	 * @param maxDistance 与目标的最大距离（格；64 = 不额外限制）
	 * @param chance      每次出招被允许的概率（0～1）
	 */
	public record SkillCondition(double minHpRatio, double maxHpRatio,
			double minDistance, double maxDistance, double chance) {
		public static final SkillCondition NONE = new SkillCondition(0.0D, 1.0D, 0.0D, 64.0D, 1.0D);

		public static final Codec<SkillCondition> CODEC = RecordCodecBuilder.create(instance -> instance.group(
				Codec.doubleRange(0.0D, 1.0D).optionalFieldOf("min_hp_ratio", 0.0D)
						.forGetter(SkillCondition::minHpRatio),
				Codec.doubleRange(0.0D, 1.0D).optionalFieldOf("max_hp_ratio", 1.0D)
						.forGetter(SkillCondition::maxHpRatio),
				Codec.doubleRange(0.0D, 32.0D).optionalFieldOf("min_distance", 0.0D)
						.forGetter(SkillCondition::minDistance),
				Codec.doubleRange(0.0D, 64.0D).optionalFieldOf("max_distance", 64.0D)
						.forGetter(SkillCondition::maxDistance),
				Codec.doubleRange(0.0D, 1.0D).optionalFieldOf("chance", 1.0D)
						.forGetter(SkillCondition::chance)
		).apply(instance, SkillCondition::new));

		public SkillCondition {
			minHpRatio = Math.max(0.0D, minHpRatio);
			maxHpRatio = Math.min(1.0D, Math.max(minHpRatio, maxHpRatio));
			minDistance = Math.max(0.0D, minDistance);
			maxDistance = Math.max(minDistance, maxDistance);
			chance = Math.max(0.0D, Math.min(1.0D, chance));
		}

		/** 只有血量与距离两维；概率由调用方用随机数另行判定。 */
		public boolean allows(double hpRatio, double distance) {
			return hpRatio >= minHpRatio && hpRatio <= maxHpRatio
					&& distance >= minDistance && distance <= maxDistance;
		}
	}

	public static final EnemyAiProfile DEFAULT = new EnemyAiProfile(false, false, 20, 80, 0.0D,
			Map.of(), Map.of());

	public static final Codec<EnemyAiProfile> CODEC = RecordCodecBuilder.create(instance -> instance.group(
			Codec.BOOL.optionalFieldOf("guard", false).forGetter(EnemyAiProfile::guard),
			Codec.BOOL.optionalFieldOf("evade", false).forGetter(EnemyAiProfile::evade),
			Codec.intRange(5, 100).optionalFieldOf("guard_ticks", 20).forGetter(EnemyAiProfile::guardTicks),
			Codec.intRange(0, 1200).optionalFieldOf("guard_cooldown", 80)
					.forGetter(EnemyAiProfile::guardCooldown),
			Codec.doubleRange(0.0D, 32.0D).optionalFieldOf("preferred_distance", 0.0D)
					.forGetter(EnemyAiProfile::preferredDistance),
			Codec.unboundedMap(ResourceLocation.CODEC, Codec.intRange(1, 100))
					.optionalFieldOf("skill_weights", Map.of())
					.forGetter(EnemyAiProfile::skillWeights),
			Codec.unboundedMap(ResourceLocation.CODEC, SkillCondition.CODEC)
					.optionalFieldOf("skill_conditions", Map.of())
					.forGetter(EnemyAiProfile::skillConditions)
	).apply(instance, EnemyAiProfile::new));

	public EnemyAiProfile {
		guardTicks = Math.max(5, guardTicks);
		guardCooldown = Math.max(0, guardCooldown);
		preferredDistance = Math.max(0.0D, preferredDistance);
		skillWeights = skillWeights == null ? Map.of() : Map.copyOf(skillWeights);
		skillConditions = skillConditions == null ? Map.of() : Map.copyOf(skillConditions);
	}
}
