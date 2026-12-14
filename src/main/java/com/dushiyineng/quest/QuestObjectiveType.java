package com.dushiyineng.quest;

import com.mojang.serialization.Codec;
import net.minecraft.util.StringRepresentable;

/**
 * 目标类型。当前七种；Biome/Dimension/Structure/Spar 等后续按需加。
 *
 * <p>{@code talk_to} 的 target 可以是 NPC 定义 id（带或不带命名空间），
 * 也可以是 {@code tag:<阵营标签>}，例如 {@code tag:bureau}。
 */
public enum QuestObjectiveType implements StringRepresentable {
	KILL("kill"),
	SKILL("skill"),
	COORDS("coords"),
	INTERACT("interact"),
	SURVIVE("survive"),
	ITEM("item"),
	TALK_TO("talk_to");

	public static final Codec<QuestObjectiveType> CODEC =
			StringRepresentable.fromEnum(QuestObjectiveType::values);

	private final String name;

	QuestObjectiveType(String name) {
		this.name = name;
	}

	@Override
	public String getSerializedName() {
		return name;
	}
}
