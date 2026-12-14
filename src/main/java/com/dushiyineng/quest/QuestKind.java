package com.dushiyineng.quest;

import com.mojang.serialization.Codec;
import net.minecraft.util.StringRepresentable;

/** 委托大类：主线章节 / 支线 / 每日 / 活动。 */
public enum QuestKind implements StringRepresentable {
	STORY("story"),
	SIDE("side"),
	DAILY("daily"),
	EVENT("event");

	public static final Codec<QuestKind> CODEC = StringRepresentable.fromEnum(QuestKind::values);

	private final String name;

	QuestKind(String name) {
		this.name = name;
	}

	@Override
	public String getSerializedName() {
		return name;
	}
}
