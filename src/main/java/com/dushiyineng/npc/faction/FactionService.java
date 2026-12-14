package com.dushiyineng.npc.faction;

import com.dushiyineng.core.DshAttachments;
import com.dushiyineng.gear.GearService;
import com.dushiyineng.net.DshNetworking;
import com.dushiyineng.npc.DshNpcEntity;
import com.dushiyineng.npc.NpcDefinition;
import com.dushiyineng.npc.NpcPlayerState;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.TextColor;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.Monster;

/**
 * 阵营/声望的中央判定。
 *
 * <p>态度永远按“这个玩家对这个 NPC”实时算，不把 NPC 永久标成友好或敌对：
 * 同一个管理局守卫，对普通市民中立，对黑市成员敌对，对高声望玩家友好。
 *
 * <p>多阵营 NPC 只认主阵营。次要阵营只参与任务/货架/对话标签，
 * 这样“管理局兼市民”不会因为市民关系被拖成中立。
 */
public final class FactionService {
	private static final int MIN_REP = -100;
	private static final int MAX_REP = 100;

	private FactionService() {
	}

	public static String primary(NpcDefinition definition) {
		if (definition == null) {
			return "civilian";
		}
		NpcFactions factions = definition.factions();
		if (factions != null && !factions.primary().isBlank()) {
			return factions.primary();
		}
		return definition.faction() == null || definition.faction().isBlank()
				? "civilian" : definition.faction();
	}

	public static List<String> members(NpcDefinition definition) {
		if (definition == null) {
			return List.of("civilian");
		}
		NpcFactions factions = definition.factions();
		if (factions != null && !factions.members().isEmpty()) {
			return factions.members();
		}
		return List.of(definition.faction() == null || definition.faction().isBlank()
				? "civilian" : definition.faction());
	}

	@org.jetbrains.annotations.Nullable
	public static NpcAttitude forcedAttitude(NpcDefinition definition) {
		return definition == null || definition.factions() == null
				? null : definition.factions().forcedAttitude();
	}

	public static NpcAttitude attitude(ServerPlayer player, FactionMember npc) {
		NpcPlayerState state = player.getAttachedOrCreate(DshAttachments.NPC_STATE);
		return attitude(state, npc);
	}

	public static NpcAttitude attitude(NpcPlayerState state, FactionMember npc) {
		NpcAttitude forced = npc.forcedAttitude();
		if (forced != null) {
			return forced;
		}
		String primary = npc.primaryFaction();
		if (primary == null || primary.isBlank()) {
			primary = "civilian";
		}
		FactionDefinition faction = FactionTable.get().get(primary);
		NpcAttitude defaultAttitude = faction == null
				? NpcAttitude.NEUTRAL : faction.defaultAttitude();
		int hostileBelow = faction == null ? -20 : faction.hostileBelow();
		int friendlyAt = faction == null ? 20 : faction.friendlyAt();

		if (state.isWanted(primary)) {
			return NpcAttitude.HOSTILE;
		}
		String playerFaction = state.primaryFaction();
		if (!playerFaction.isBlank() && !playerFaction.equals(primary)) {
			FactionDefinition playerFactionDefinition = FactionTable.get().get(playerFaction);
			if (playerFactionDefinition != null) {
				NpcAttitude relation = playerFactionDefinition.relationTo(primary);
				if (relation == NpcAttitude.HOSTILE) {
					return NpcAttitude.HOSTILE;
				}
			}
			if (faction != null) {
				NpcAttitude relation = faction.relationTo(playerFaction);
				if (relation == NpcAttitude.HOSTILE) {
					return NpcAttitude.HOSTILE;
				}
			}
		}
		int reputation = state.reputation(primary);
		if (reputation <= hostileBelow) {
			return NpcAttitude.HOSTILE;
		}
		if (reputation >= friendlyAt) {
			return NpcAttitude.FRIENDLY;
		}
		if (!playerFaction.isBlank() && !playerFaction.equals(primary)) {
			FactionDefinition playerFactionDefinition = FactionTable.get().get(playerFaction);
			if (playerFactionDefinition != null
					&& playerFactionDefinition.relationTo(primary) == NpcAttitude.FRIENDLY) {
				return NpcAttitude.FRIENDLY;
			}
			if (faction != null && faction.relationTo(playerFaction) == NpcAttitude.FRIENDLY) {
				return NpcAttitude.FRIENDLY;
			}
		}
		return defaultAttitude;
	}

	public static boolean isHostileTo(ServerPlayer player, FactionMember npc) {
		return attitude(player, npc) == NpcAttitude.HOSTILE;
	}

	/** NPC/敌人之间是否盟友。同主阵营或互为成员即视为盟友。 */
	public static boolean allied(FactionMember a, FactionMember b) {
		if (a.primaryFaction().equals(b.primaryFaction())) {
			return true;
		}
		return a.factionIds().contains(b.primaryFaction())
				|| b.factionIds().contains(a.primaryFaction());
	}

	/**
	 * 技能命中过滤：玩家技能不受限制；NPC 施法不伤同阵营；
	 * 敌对 NPC 对玩家按态度判定；对普通怪物默认可以打。
	 */
	public static boolean canHarm(LivingEntity attacker, LivingEntity target) {
		if (attacker == target) {
			return false;
		}
		if (attacker instanceof ServerPlayer) {
			return true;
		}
		if (target instanceof ServerPlayer player && attacker instanceof FactionMember member) {
			return isHostileTo(player, member);
		}
		if (attacker instanceof FactionMember attackerFaction && target instanceof FactionMember targetFaction) {
			return !allied(attackerFaction, targetFaction);
		}
		if (attacker instanceof FactionMember && target instanceof Monster) {
			return true;
		}
		return true;
	}

	private static final Map<String, Long> ATTACK_COOLDOWN = new ConcurrentHashMap<>();

	public static void init() {
		ServerLivingEntityEvents.ALLOW_DAMAGE.register((entity, source, amount) -> {
			if (entity instanceof DshNpcEntity npc && source.getEntity() instanceof ServerPlayer player) {
				recordHostileAct(player, npc, 3);
			}
			return true;
		});
		ServerLivingEntityEvents.AFTER_DEATH.register((entity, source) -> {
			if (entity instanceof DshNpcEntity npc && source.getEntity() instanceof ServerPlayer player) {
				recordHostileAct(player, npc, 10);
				player.getAttachedOrCreate(DshAttachments.NPC_STATE)
						.setWanted(npc.primaryFaction(), true);
				sync(player);
			}
		});
	}

	private static void recordHostileAct(ServerPlayer player, DshNpcEntity npc, int penalty) {
		if (npc.isProtectedNpc()) {
			return;
		}
		String faction = npc.primaryFaction();
		if (faction.isBlank() || "civilian".equals(faction)) {
			return;
		}
		String key = player.getUUID() + ":" + npc.getUUID();
		long now = player.level().getGameTime();
		long last = ATTACK_COOLDOWN.getOrDefault(key, -100L);
		if (now - last < 20L) {
			return;
		}
		ATTACK_COOLDOWN.put(key, now);
		NpcAttitude before = attitude(player, npc);
		addReputation(player, faction, -Math.abs(penalty));
		FactionDefinition definition = FactionTable.get().get(faction);
		if (before != NpcAttitude.HOSTILE && definition != null && definition.joinable()) {
			player.getAttachedOrCreate(DshAttachments.NPC_STATE).setWanted(faction, true);
			sync(player);
		}
	}

	public static void addReputation(ServerPlayer player, String faction, int delta) {
		if (faction == null || faction.isBlank() || delta == 0) {
			return;
		}
		NpcPlayerState state = player.getAttachedOrCreate(DshAttachments.NPC_STATE);
		int current = state.reputation(faction);
		delta = GearService.applyReputationGain(player, delta);
		state.setReputation(faction, Math.max(MIN_REP, Math.min(MAX_REP, current + delta)));
		sync(player);
	}

	public static void setWanted(ServerPlayer player, String faction, boolean wanted) {
		if (faction == null || faction.isBlank()) {
			return;
		}
		player.getAttachedOrCreate(DshAttachments.NPC_STATE).setWanted(faction, wanted);
		sync(player);
	}

	public static boolean join(ServerPlayer player, String factionId) {
		FactionDefinition faction = FactionTable.get().get(factionId);
		if (faction == null || !faction.joinable()) {
			return false;
		}
		NpcPlayerState state = player.getAttachedOrCreate(DshAttachments.NPC_STATE);
		state.joinFaction(factionId);
		state.setReputation(factionId, Math.max(state.reputation(factionId), 0));
		sync(player);
		return true;
	}

	/** 名字颜色：主阵营色，不影响服务端判定。 */
	public static Component colorName(Component name, String factionId) {
		FactionDefinition faction = FactionTable.get().get(factionId);
		if (faction == null) {
			return name;
		}
		try {
			int rgb = Integer.parseInt(faction.color().replace("#", ""), 16);
			return name.copy().withStyle(style -> style.withColor(TextColor.fromRgb(rgb)));
		} catch (NumberFormatException ignored) {
			return name;
		}
	}

	public static int selftest() {
		int errors = 0;
		for (var entry : FactionTable.get().snapshot().entrySet()) {
			String id = entry.getKey();
			FactionDefinition faction = entry.getValue();
			var encoded = FactionDefinition.CODEC.encodeStart(
					com.mojang.serialization.JsonOps.INSTANCE, faction);
			if (encoded.error().isPresent()) {
				errors++;
				com.dushiyineng.Dushiyineng.LOGGER.error("[faction-test] {} 编码失败：{}", id,
						encoded.error().get().message());
			} else if (FactionDefinition.CODEC.parse(com.mojang.serialization.JsonOps.INSTANCE,
					encoded.result().orElseThrow()).error().isPresent()) {
				errors++;
				com.dushiyineng.Dushiyineng.LOGGER.error("[faction-test] {} 回读失败", id);
			}
			for (String other : faction.relations().keySet()) {
				if (FactionTable.get().get(other) == null) {
					errors++;
					com.dushiyineng.Dushiyineng.LOGGER.error("[faction-test] {} 关系指向不存在的阵营：{}",
							id, other);
				}
			}
			if (faction.hostileBelow() >= faction.friendlyAt()) {
				errors++;
				com.dushiyineng.Dushiyineng.LOGGER.error("[faction-test] {} 声望阈值倒置：{} >= {}",
						id, faction.hostileBelow(), faction.friendlyAt());
			}
		}
		return errors;
	}

	public static void sync(ServerPlayer player) {
		NpcPlayerState state = player.getAttachedOrCreate(DshAttachments.NPC_STATE);
		List<DshNetworking.FactionView> views = new ArrayList<>();
		for (var entry : FactionTable.get().snapshot().entrySet()) {
			String id = entry.getKey();
			FactionDefinition faction = entry.getValue();
			boolean primary = id.equals(state.primaryFaction());
			views.add(new DshNetworking.FactionView(id, faction.display(), faction.color(),
					primary, state.reputation(id), state.isWanted(id), faction.joinable()));
		}
		DshNetworking.sendFactionSync(player, new DshNetworking.FactionSyncPayload(
				state.primaryFaction(), state.memberships(), views));
	}
}
