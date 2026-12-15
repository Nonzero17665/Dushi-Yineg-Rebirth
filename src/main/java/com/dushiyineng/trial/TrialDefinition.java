package com.dushiyineng.trial;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

/**
 * 一条试炼的定义。数据包驱动，{@code data/<命名空间>/trial/*.json}，id 来自文件名。
 *
 * @param name        显示名
 * @param kind        记分方式
 * @param duration    单轮时长（tick）
 * @param target      展示用的目标分；只用于页面进度，不参与判定
 * @param unit        分数单位（个/段/次/秒）
 * @param unlockGrade 需要觉醒且评定达到几级才能开始；0 表示随时可跑
 */
public record TrialDefinition(
		String name,
		TrialKind kind,
		int duration,
		int target,
		String unit,
		int unlockGrade
) {
	public static final Codec<TrialDefinition> CODEC = RecordCodecBuilder.create(instance -> instance.group(
			Codec.STRING.fieldOf("name").forGetter(TrialDefinition::name),
			TrialKind.CODEC.optionalFieldOf("kind", TrialKind.EIGHT_TARGET)
					.forGetter(TrialDefinition::kind),
			Codec.intRange(20, 6000).optionalFieldOf("duration", 1200)
					.forGetter(TrialDefinition::duration),
			Codec.intRange(1, 999).optionalFieldOf("target", 8).forGetter(TrialDefinition::target),
			Codec.STRING.optionalFieldOf("unit", "次").forGetter(TrialDefinition::unit),
			Codec.intRange(0, 5).optionalFieldOf("unlock_grade", 0)
					.forGetter(TrialDefinition::unlockGrade)
	).apply(instance, TrialDefinition::new));

	public TrialDefinition {
		name = name == null ? "" : name.trim();
		if (name.isBlank()) {
			throw new IllegalArgumentException("试炼名称不能为空");
		}
		kind = kind == null ? TrialKind.EIGHT_TARGET : kind;
		duration = Math.max(20, duration);
		target = Math.max(1, target);
		unit = unit == null || unit.isBlank() ? "次" : unit.trim();
		unlockGrade = Math.max(0, unlockGrade);
	}
}
