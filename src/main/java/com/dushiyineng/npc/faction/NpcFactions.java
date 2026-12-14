package com.dushiyineng.npc.faction;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.ArrayList;
import java.util.List;

/**
 * NPC 的多阵营声明。
 *
 * <p>{@code primary} 决定态度、名字颜色和商店主货架；{@code members} 参与任务标签、
 * 对话条件和货物权限。次要阵营不参与态度判定，避免“管理局兼市民”被市民关系拖成中立。
 */
public record NpcFactions(String primary, List<String> members, String attitudeOverride) {
	public static final NpcFactions EMPTY = new NpcFactions("", List.of(), "");

	public static final Codec<NpcFactions> CODEC = RecordCodecBuilder.create(instance -> instance.group(
			Codec.STRING.optionalFieldOf("primary", "").forGetter(NpcFactions::primary),
			Codec.STRING.listOf().optionalFieldOf("members", List.of()).forGetter(NpcFactions::members),
			Codec.STRING.optionalFieldOf("attitude_override", "").forGetter(NpcFactions::attitudeOverride)
	).apply(instance, NpcFactions::new));

	public NpcFactions {
		primary = primary == null ? "" : primary.trim();
		attitudeOverride = attitudeOverride == null ? "" : attitudeOverride.trim();
		List<String> normalized = new ArrayList<>();
		if (members != null) {
			for (String member : members) {
				if (member != null && !member.isBlank() && !normalized.contains(member.trim())) {
					normalized.add(member.trim());
				}
			}
		}
		if (!primary.isBlank() && !normalized.contains(primary)) {
			normalized.add(0, primary);
		}
		members = List.copyOf(normalized);
	}

	public boolean has(String faction) {
		return members.contains(faction);
	}

	public NpcAttitude forcedAttitude() {
		return NpcAttitude.parse(attitudeOverride);
	}
}
