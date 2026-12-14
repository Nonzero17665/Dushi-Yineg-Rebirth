package com.dushiyineng.npc;

import com.mojang.serialization.Codec;
import net.minecraft.util.StringRepresentable;

/**
 * NPC 在城市里的职能。渲染不依赖它，任务/对话/后续商店再按它分流。
 */
public enum NpcRole implements StringRepresentable {
	QUEST_GIVER("quest_giver", "委托发布"),
	MERCHANT("merchant", "商人"),
	TRAINER("trainer", "教官"),
	INFORMANT("informant", "情报员"),
	CIVILIAN("civilian", "市民"),
	GUARD("guard", "守卫");

	public static final Codec<NpcRole> CODEC = StringRepresentable.fromEnum(NpcRole::values);

	private final String name;
	private final String label;

	NpcRole(String name, String label) {
		this.name = name;
		this.label = label;
	}

	@Override
	public String getSerializedName() {
		return name;
	}

	public String label() {
		return label;
	}
}
