package com.dushiyineng.quest;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

/**
 * 一条任务目标。
 *
 * <p>用一套通用字段而不是每种类型一个记录：目标类型先只有六种，通用字段足够表达；
 * 等出现真的需要专属字段的复杂目标（护送、竞速、对话）再拆成多态子类型。
 *
 * <p>字段约定：
 * <ul>
 *   <li>{@code kill} —— target 是实体 id（或 {@code *} 任意）</li>
 *   <li>{@code skill} —— target 是技能 id</li>
 *   <li>{@code interact} —— target 是方块 id</li>
 *   <li>{@code item} —— target 是物品 id，amount 是数量</li>
 *   <li>{@code coords} —— target 是 {@code x,y,z}，radius 是判定半径</li>
 *   <li>{@code survive} —— amount 是秒数</li>
 * </ul>
 */
public record QuestObjective(QuestObjectiveType type, String target, int amount, double radius) {
	public static final Codec<QuestObjective> CODEC = RecordCodecBuilder.create(instance -> instance.group(
			QuestObjectiveType.CODEC.fieldOf("type").forGetter(QuestObjective::type),
			Codec.STRING.optionalFieldOf("target", "").forGetter(QuestObjective::target),
			Codec.intRange(1, 1_000_000).optionalFieldOf("amount", 1).forGetter(QuestObjective::amount),
			Codec.doubleRange(1.0, 512.0).optionalFieldOf("radius", 32.0).forGetter(QuestObjective::radius)
	).apply(instance, QuestObjective::new));

	public QuestObjective {
		type = type == null ? QuestObjectiveType.KILL : type;
		target = target == null ? "" : target;
			if ((type == QuestObjectiveType.COORDS || type == QuestObjectiveType.SKILL
					|| type == QuestObjectiveType.KILL || type == QuestObjectiveType.INTERACT
					|| type == QuestObjectiveType.ITEM || type == QuestObjectiveType.TALK_TO)
					&& target.isBlank()) {
			throw new IllegalArgumentException(type.getSerializedName() + " 目标缺少 target");
		}
	}
}
