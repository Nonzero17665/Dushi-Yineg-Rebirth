package com.dushiyineng.npc;

import com.dushiyineng.npc.faction.FactionService;
import com.dushiyineng.quest.QuestDefinition;
import com.dushiyineng.quest.QuestService;
import com.dushiyineng.quest.QuestState;
import com.dushiyineng.quest.QuestTable;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;

/**
 * NPC 与现有委托系统的桥。任务 JSON 里的 {@code giver}/{@code turn_in}
 * 继续用 {@code bureau}/{@code school}/{@code black_market} 这类标签；
 * NPC 用 {@code quest_tags} 匹配，因此不改任何已有任务数据。
 */
public final class NpcQuestBridge {
	private NpcQuestBridge() {
	}

	/** 一条可自动列进对话的委托。 */
	public record Offer(ResourceLocation id, String title, boolean claim) {
	}

	/** 该 NPC 现在能发布的委托（不含已接、已完成、未解锁、冷却中）。 */
	public static List<Offer> available(ServerPlayer player, DshNpcEntity npc) {
		List<Offer> offers = new ArrayList<>();
		QuestState state = QuestService.state(player);
		for (var entry : QuestTable.get().snapshot().entrySet()) {
			QuestDefinition definition = entry.getValue();
			String giver = definition.giver().orElse("");
			if (!matches(npc, giver)) {
				continue;
			}
			// 秘密委托没接之前不该在对话里被看见
			if (definition.secret() && state.progress(entry.getKey()) == null) {
				continue;
			}
			if (QuestService.checkAccept(player, entry.getKey()) == QuestService.Result.OK) {
				offers.add(new Offer(entry.getKey(), definition.title(), false));
			}
		}
		offers.sort(Comparator.comparing(offer -> offer.id().toString()));
		return List.copyOf(offers);
	}

	/** 该 NPC 现在能收的委托。turn_in 为空时按 giver 算。 */
	public static List<Offer> claimable(ServerPlayer player, DshNpcEntity npc) {
		List<Offer> offers = new ArrayList<>();
		for (var entry : QuestTable.get().snapshot().entrySet()) {
			QuestDefinition definition = entry.getValue();
			Optional<String> turnIn = definition.turnIn().or(() -> definition.giver());
			if (turnIn.isEmpty() || !matches(npc, turnIn.get())) {
				continue;
			}
			if ("claimable".equals(QuestService.status(player, entry.getKey()))) {
				offers.add(new Offer(entry.getKey(), definition.title(), true));
			}
		}
		offers.sort(Comparator.comparing(offer -> offer.id().toString()));
		return List.copyOf(offers);
	}

	/** 自动对话选项用：先列可交的，再列可接的；同一委托不会重复。 */
	public static List<Offer> autoOffers(ServerPlayer player, DshNpcEntity npc) {
		List<Offer> claims = claimable(player, npc);
		List<Offer> available = available(player, npc);
		List<Offer> result = new ArrayList<>(claims.size() + available.size());
		result.addAll(claims);
		java.util.Set<ResourceLocation> seen = new java.util.HashSet<>();
		seen.addAll(claims.stream().map(Offer::id).toList());
		for (Offer offer : available) {
			if (seen.add(offer.id())) {
				result.add(offer);
			}
		}
		return List.copyOf(result);
	}

	/**
	 * giver 标签匹配：定义 id（带/不带命名空间）、quest_tags、faction 三者任一命中。
	 * faction 作为兜底，方便“所有管理局的人都发管理局委托”这种配置。
	 */
	public static boolean matches(DshNpcEntity npc, String giver) {
		if (giver == null || giver.isBlank()) {
			return false;
		}
		String tag = giver.trim();
		ResourceLocation id = npc.definitionId();
		if (id != null && (tag.equals(id.toString()) || tag.equals(id.getPath()))) {
			return true;
		}
		NpcDefinition definition = npc.definition();
		if (definition == null) {
			return false;
		}
		// 多阵营：主阵营、成员阵营、显式 quest_tags 任一命中即可。
		return definition.questTags().contains(tag)
				|| FactionService.primary(definition).equals(tag)
				|| FactionService.members(definition).contains(tag);
	}
}
