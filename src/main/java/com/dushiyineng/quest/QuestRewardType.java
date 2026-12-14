package com.dushiyineng.quest;

import com.mojang.serialization.Codec;
import net.minecraft.util.StringRepresentable;

/** 奖励类型。先接现有成长系统，不做独立经济。 */
public enum QuestRewardType implements StringRepresentable {
	GRADE_PROGRESS("grade_progress"),
	SKILL("skill"),
	ATTRIBUTE_POINTS("attribute_points"),
	COMMAND("command"),
	REPUTATION("reputation");

	public static final Codec<QuestRewardType> CODEC =
			StringRepresentable.fromEnum(QuestRewardType::values);

	private final String name;

	QuestRewardType(String name) {
		this.name = name;
	}

	@Override
	public String getSerializedName() {
		return name;
	}
}
