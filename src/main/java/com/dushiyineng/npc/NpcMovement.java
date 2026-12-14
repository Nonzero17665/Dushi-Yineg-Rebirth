package com.dushiyineng.npc;

import com.mojang.serialization.Codec;
import net.minecraft.util.StringRepresentable;

/**
 * 服务 NPC 的活动方式。战斗 AI 不在这里，敌对 NPC 走独立的实体与目标系统。
 */
public enum NpcMovement implements StringRepresentable {
	STATIONARY("stationary"),
	WANDER("wander"),
	PATROL("patrol");

	public static final Codec<NpcMovement> CODEC = StringRepresentable.fromEnum(NpcMovement::values);

	private final String name;

	NpcMovement(String name) {
		this.name = name;
	}

	@Override
	public String getSerializedName() {
		return name;
	}
}
