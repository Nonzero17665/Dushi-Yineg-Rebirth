package com.dushiyineng.npc;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 玩家与 NPC 世界之间的长期状态：阵营、声望、通缉、对话旗标。
 *
 * <p>任务进度不放在这里 —— 它已经有 {@code QuestState}。这里只记“你站在哪一边、
 * 黑市信不信你、哪个阵营在通缉你、某个一次性对话发生过没有”这类跨任务信息。
 */
public final class NpcPlayerState {
	public static final Codec<NpcPlayerState> CODEC = RecordCodecBuilder.create(instance -> instance.group(
			Codec.unboundedMap(Codec.STRING, Codec.INT).optionalFieldOf("reputation", Map.of())
					.forGetter(NpcPlayerState::reputationMap),
			Codec.STRING.listOf().optionalFieldOf("flags", List.of())
					.forGetter(NpcPlayerState::flagList),
			Codec.STRING.optionalFieldOf("primary_faction", "")
					.forGetter(NpcPlayerState::primaryFaction),
			Codec.STRING.listOf().optionalFieldOf("memberships", List.of())
					.forGetter(NpcPlayerState::membershipList),
			Codec.STRING.listOf().optionalFieldOf("wanted", List.of())
					.forGetter(NpcPlayerState::wantedList)
	).apply(instance, NpcPlayerState::from));

	private final Map<String, Integer> reputation;
	private final Set<String> flags;
	private String primaryFaction;
	private final Set<String> memberships;
	private final Set<String> wanted;

	private NpcPlayerState(Map<String, Integer> reputation, Set<String> flags, String primaryFaction,
			Set<String> memberships, Set<String> wanted) {
		this.reputation = new HashMap<>(reputation);
		this.flags = new HashSet<>(flags);
		this.primaryFaction = normal(primaryFaction);
		this.memberships = new HashSet<>(memberships);
		this.wanted = new HashSet<>(wanted);
		if (!this.primaryFaction.isBlank()) {
			this.memberships.add(this.primaryFaction);
		}
	}

	public NpcPlayerState() {
		this(Map.of(), Set.of(), "", Set.of(), Set.of());
	}

	private static NpcPlayerState from(Map<String, Integer> reputation, List<String> flags,
			String primaryFaction, List<String> memberships, List<String> wanted) {
		Map<String, Integer> normalizedReputation = new HashMap<>();
		if (reputation != null) {
			reputation.forEach((key, value) -> {
				if (key != null && !key.isBlank() && value != null) {
					normalizedReputation.put(key, value);
				}
			});
		}
		return new NpcPlayerState(normalizedReputation, normalizeSet(flags),
				primaryFaction, normalizeSet(memberships), normalizeSet(wanted));
	}

	private static Set<String> normalizeSet(List<String> values) {
		Set<String> result = new HashSet<>();
		if (values != null) {
			for (String value : values) {
				if (value != null && !value.isBlank()) {
					result.add(value.trim());
				}
			}
		}
		return result;
	}

	private static String normal(String value) {
		return value == null ? "" : value.trim();
	}

	private Map<String, Integer> reputationMap() {
		return Map.copyOf(reputation);
	}

	private List<String> flagList() {
		return List.copyOf(flags);
	}

	private List<String> membershipList() {
		return List.copyOf(memberships);
	}

	private List<String> wantedList() {
		return List.copyOf(wanted);
	}

	public String primaryFaction() {
		return primaryFaction;
	}

	public List<String> memberships() {
		return List.copyOf(memberships);
	}

	public void joinFaction(String faction) {
		if (faction == null || faction.isBlank()) {
			return;
		}
		String value = faction.trim();
		// 加入操作是“站队”而不是单纯记一笔：最新加入的阵营成为主阵营，
		// 这样对话里的“加入管理局/黑市”会立即影响守卫和商人态度。
		primaryFaction = value;
		memberships.add(value);
	}

	public int reputation(String faction) {
		return faction == null ? 0 : reputation.getOrDefault(faction, 0);
	}

	public void setReputation(String faction, int value) {
		if (faction == null || faction.isBlank()) {
			return;
		}
		reputation.put(faction.trim(), value);
	}

	public void addReputation(String faction, int amount) {
		if (faction == null || faction.isBlank() || amount == 0) {
			return;
		}
		reputation.merge(faction.trim(), amount, Integer::sum);
	}

	public boolean isWanted(String faction) {
		return faction != null && wanted.contains(faction);
	}

	public void setWanted(String faction, boolean value) {
		if (faction == null || faction.isBlank()) {
			return;
		}
		if (value) {
			wanted.add(faction.trim());
		} else {
			wanted.remove(faction.trim());
		}
	}

	public boolean hasFlag(String flag) {
		return flags.contains(flag);
	}

	public void setFlag(String flag, boolean value) {
		if (flag == null || flag.isBlank()) {
			return;
		}
		if (value) {
			flags.add(flag);
		} else {
			flags.remove(flag);
		}
	}

	public void clear() {
		reputation.clear();
		flags.clear();
		primaryFaction = "";
		memberships.clear();
		wanted.clear();
	}
}
