package com.dushiyineng.npc.faction;

import com.mojang.serialization.Codec;
import net.minecraft.util.StringRepresentable;
import org.jetbrains.annotations.Nullable;

/**
 * 一个 NPC 对某个玩家的有效态度。不是 NPC 的永久属性，而是“这一刻这个玩家”的判定结果。
 */
public enum NpcAttitude implements StringRepresentable {
	FRIENDLY("friendly", "友好"),
	NEUTRAL("neutral", "中立"),
	HOSTILE("hostile", "敌对");

	public static final Codec<NpcAttitude> CODEC = StringRepresentable.fromEnum(NpcAttitude::values);

	private final String name;
	private final String label;

	NpcAttitude(String name, String label) {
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

	@Nullable
	public static NpcAttitude parse(String value) {
		if (value == null || value.isBlank()) {
			return null;
		}
		for (NpcAttitude attitude : values()) {
			if (attitude.name.equalsIgnoreCase(value.trim())) {
				return attitude;
			}
		}
		return null;
	}
}
