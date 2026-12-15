package com.dushiyineng.realm;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.List;

/**
 * 一个秘境的模板。id 来自数据文件名。
 *
 * <p>模板只描述"这个秘境长什么样、有几波、给什么"，不描述坐标 ——
 * 同一个模板可以被多个玩家同时进，每人分到一个闲置的场地号。
 */
public record RealmTemplate(
		String name,
		String description,
		int minAssessed,
		int durationSeconds,
		List<List<String>> waves,
		List<ItemReward> rewards,
		double gradeProgress,
		int attributePoints,
		int cooldownSeconds
) {
	/** 一件物品奖励。{@code item} 是完整物品 id。 */
	public record ItemReward(String item, int amount) {
		public static final Codec<ItemReward> CODEC = RecordCodecBuilder.create(instance -> instance.group(
				Codec.STRING.fieldOf("item").forGetter(ItemReward::item),
				Codec.intRange(1, 64_000).optionalFieldOf("amount", 1).forGetter(ItemReward::amount)
		).apply(instance, ItemReward::new));
	}

	public static final Codec<RealmTemplate> CODEC = RecordCodecBuilder.create(instance -> instance.group(
		Codec.STRING.fieldOf("name").forGetter(RealmTemplate::name),
		Codec.STRING.optionalFieldOf("description", "").forGetter(RealmTemplate::description),
			Codec.intRange(0, 5).optionalFieldOf("min_assessed", 0).forGetter(RealmTemplate::minAssessed),
			Codec.intRange(30, 1800).optionalFieldOf("duration_seconds", 180)
					.forGetter(RealmTemplate::durationSeconds),
			Codec.STRING.listOf().listOf().fieldOf("waves").forGetter(RealmTemplate::waves),
			ItemReward.CODEC.listOf().optionalFieldOf("rewards", List.of())
					.forGetter(RealmTemplate::rewards),
			Codec.DOUBLE.optionalFieldOf("grade_progress", 0.0).forGetter(RealmTemplate::gradeProgress),
			Codec.intRange(0, 100).optionalFieldOf("attribute_points", 0)
					.forGetter(RealmTemplate::attributePoints),
			Codec.intRange(0, 3600).optionalFieldOf("cooldown_seconds", 60)
					.forGetter(RealmTemplate::cooldownSeconds)
	).apply(instance, RealmTemplate::new));

	public RealmTemplate {
		name = name == null || name.isBlank() ? "秘境" : name.trim();
		description = description == null ? "" : description.trim();
		waves = waves == null ? List.of()
				: waves.stream().map(wave -> wave == null ? List.<String>of() : List.copyOf(wave)).toList();
		rewards = rewards == null ? List.of() : List.copyOf(rewards);
		if (waves.stream().allMatch(List::isEmpty)) {
			throw new IllegalArgumentException("waves 至少要有一波敌人");
		}
		if (gradeProgress < 0.0) {
			throw new IllegalArgumentException("grade_progress 不能为负");
		}
	}

	public int waveCount() {
		return (int) waves.stream().filter(wave -> !wave.isEmpty()).count();
	}
}
