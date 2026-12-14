package com.dushiyineng.quest;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.List;
import java.util.Optional;

/**
 * 一条委托的静态定义。id 来自数据包文件名，不写在 JSON 里。
 *
 * <p>字段刻意对齐龙珠模组 DragonMineZ 的 Quest 模型：章节/SAGA、发布者、交付者、
 * 可重复与冷却、限时、并行目标、隐藏委托 —— 这些是长期内容运营真正会用到的字段。
 */
public record QuestDefinition(
		QuestKind kind,
		Optional<String> saga,
		String category,
		String title,
		String description,
		List<QuestObjective> objectives,
		List<QuestReward> rewards,
		QuestPrerequisites prerequisites,
		boolean repeatable,
		int repeatCooldownSeconds,
		int timeLimitSeconds,
		boolean parallel,
		boolean secret,
		Optional<String> giver,
		Optional<String> turnIn,
		int version) {

	public static final Codec<QuestDefinition> CODEC = RecordCodecBuilder.create(instance -> instance.group(
			QuestKind.CODEC.optionalFieldOf("kind", QuestKind.SIDE).forGetter(QuestDefinition::kind),
			Codec.STRING.optionalFieldOf("saga").forGetter(QuestDefinition::saga),
			Codec.STRING.optionalFieldOf("category", "misc").forGetter(QuestDefinition::category),
			Codec.STRING.fieldOf("title").forGetter(QuestDefinition::title),
			Codec.STRING.optionalFieldOf("description", "").forGetter(QuestDefinition::description),
			QuestObjective.CODEC.listOf().fieldOf("objectives").forGetter(QuestDefinition::objectives),
			QuestReward.CODEC.listOf().fieldOf("rewards").forGetter(QuestDefinition::rewards),
			QuestPrerequisites.CODEC.optionalFieldOf("prerequisites", QuestPrerequisites.EMPTY)
					.forGetter(QuestDefinition::prerequisites),
			Codec.BOOL.optionalFieldOf("repeatable", false).forGetter(QuestDefinition::repeatable),
			Codec.intRange(0, 1_000_000).optionalFieldOf("repeat_cooldown_seconds", 0)
					.forGetter(QuestDefinition::repeatCooldownSeconds),
			Codec.intRange(0, 86_400).optionalFieldOf("time_limit_seconds", 0)
					.forGetter(QuestDefinition::timeLimitSeconds),
			Codec.BOOL.optionalFieldOf("parallel", true).forGetter(QuestDefinition::parallel),
			Codec.BOOL.optionalFieldOf("secret", false).forGetter(QuestDefinition::secret),
			Codec.STRING.optionalFieldOf("giver").forGetter(QuestDefinition::giver),
			Codec.STRING.optionalFieldOf("turn_in").forGetter(QuestDefinition::turnIn),
			Codec.intRange(0, 1_000).optionalFieldOf("version", 1).forGetter(QuestDefinition::version)
	).apply(instance, QuestDefinition::new));

	public QuestDefinition {
		kind = kind == null ? QuestKind.SIDE : kind;
		saga = saga == null ? Optional.empty() : saga;
		category = category == null ? "misc" : category;
		title = title == null ? "" : title;
		description = description == null ? "" : description;
		objectives = objectives == null ? List.of() : List.copyOf(objectives);
		rewards = rewards == null ? List.of() : List.copyOf(rewards);
		prerequisites = prerequisites == null ? QuestPrerequisites.EMPTY : prerequisites;
		giver = giver == null ? Optional.empty() : giver;
		turnIn = turnIn == null ? Optional.empty() : turnIn;
		if (title.isBlank()) {
			throw new IllegalArgumentException("委托标题不能为空");
		}
		if (objectives.isEmpty()) {
			throw new IllegalArgumentException("委托至少需要一个目标");
		}
		if (rewards.isEmpty()) {
			throw new IllegalArgumentException("委托至少需要一个奖励");
		}
	}
}
