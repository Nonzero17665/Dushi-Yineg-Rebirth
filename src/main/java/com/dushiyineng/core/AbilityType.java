package com.dushiyineng.core;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import net.minecraft.resources.ResourceLocation;

/**
 * 一种异能的定义。数据包驱动：{@code data/<命名空间>/ability/<id>.json}。
 *
 * <ul>
 *   <li>{@code rarity} —— E～S 稀有度，觉醒时决定权重，也是面板上的公开评级。</li>
 *   <li>{@code skills} —— 觉醒时直接授予的专属技能。</li>
 *   <li>{@code unlocks} —— 个人评定达到某级时追加授予的技能，键是评定等级（0～7）。</li>
 * </ul>
 *
 * <p>技能 id 只是引用，具体数值仍然在技能表里。异能表和服务端技能表一样不下发客户端，
 * 客户端只会收到自己已拥有/已觉醒的那一份。
 */
public record AbilityType(
		AbilityRarity rarity,
		List<ResourceLocation> skills,
		Map<String, List<ResourceLocation>> unlocks,
		boolean selectable
) {
	public static final Codec<AbilityType> CODEC = RecordCodecBuilder.create(instance -> instance.group(
			AbilityRarity.CODEC.fieldOf("rarity").forGetter(AbilityType::rarity),
			ResourceLocation.CODEC.listOf().optionalFieldOf("skills", List.of()).forGetter(AbilityType::skills),
			Codec.unboundedMap(Codec.STRING, ResourceLocation.CODEC.listOf())
					.optionalFieldOf("unlocks", Map.of())
					.forGetter(AbilityType::unlocks),
			// false = 只留作开发/测试样本，不进随机池，也不在觉醒界面出现。
			Codec.BOOL.optionalFieldOf("selectable", true).forGetter(AbilityType::selectable)
	).apply(instance, AbilityType::new));

	public AbilityType {
		skills = List.copyOf(skills);
		unlocks = Map.copyOf(unlocks);
	}

	/** 觉醒时直接给的技能。 */
	public List<ResourceLocation> startingSkills() {
		return skills;
	}

	/**
	 * 个人评定正好到达某档时追加的技能；没有就返回空表。
	 * 键可以写序号 {@code "2"}，也可以直接写等级字母 {@code "c"}。
	 */
	public List<ResourceLocation> unlockedAt(int grade) {
		List<ResourceLocation> byIndex = unlocks.get(Integer.toString(grade));
		if (byIndex != null) {
			return byIndex;
		}
		return unlocks.getOrDefault(AbilityRarity.byOrdinal(grade).getSerializedName(), List.of());
	}

	/** 觉醒到当前等级为止应拥有的全部专属技能（含起始技能）。 */
	public List<ResourceLocation> allSkillsThrough(int grade) {
		List<ResourceLocation> result = new ArrayList<>(skills);
		for (int i = 0; i <= grade; i++) {
			result.addAll(unlockedAt(i));
		}
		return result;
	}
}
