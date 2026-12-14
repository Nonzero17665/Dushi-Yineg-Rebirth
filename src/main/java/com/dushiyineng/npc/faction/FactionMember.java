package com.dushiyineng.npc.faction;

import java.util.List;
import org.jetbrains.annotations.Nullable;

/**
 * 任何能参与阵营判定的实体：城市 NPC、敌对 NPC、E～S 人形敌人。
 *
 * <p>主阵营决定态度；成员阵营用于任务、货架和对话标签。
 */
public interface FactionMember {
	String primaryFaction();

	List<String> factionIds();

	@Nullable
	NpcAttitude forcedAttitude();

	default boolean belongsTo(String faction) {
		return faction != null && (primaryFaction().equals(faction) || factionIds().contains(faction));
	}
}
