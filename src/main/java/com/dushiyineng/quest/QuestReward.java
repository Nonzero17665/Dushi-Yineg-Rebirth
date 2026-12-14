package com.dushiyineng.quest;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

/**
 * 一条任务奖励。
 *
 * <ul>
 *   <li>{@code grade_progress} —— amount 是评定进度</li>
 *   <li>{@code attribute_points} —— amount 是自由属性点</li>
 *   <li>{@code skill} —— value 是技能 id</li>
 *   <li>{@code command} —— value 是要以玩家身份执行的命令（不带前导 /）</li>
 *   <li>{@code reputation} —— value 是阵营 id，amount 是声望变化</li>
 * </ul>
 */
public record QuestReward(QuestRewardType type, double amount, String value) {
	public static final Codec<QuestReward> CODEC = RecordCodecBuilder.create(instance -> instance.group(
			QuestRewardType.CODEC.fieldOf("type").forGetter(QuestReward::type),
			Codec.DOUBLE.optionalFieldOf("amount", 0.0).forGetter(QuestReward::amount),
			Codec.STRING.optionalFieldOf("value", "").forGetter(QuestReward::value)
	).apply(instance, QuestReward::new));

	public QuestReward {
		type = type == null ? QuestRewardType.GRADE_PROGRESS : type;
		value = value == null ? "" : value;
		if ((type == QuestRewardType.SKILL || type == QuestRewardType.COMMAND
				|| type == QuestRewardType.REPUTATION) && value.isBlank()) {
			throw new IllegalArgumentException(type.getSerializedName() + " 奖励缺少 value");
		}
		if ((type == QuestRewardType.GRADE_PROGRESS || type == QuestRewardType.ATTRIBUTE_POINTS)
				&& amount <= 0.0) {
			throw new IllegalArgumentException(type.getSerializedName() + " 奖励 amount 必须为正");
		}
	}
}
