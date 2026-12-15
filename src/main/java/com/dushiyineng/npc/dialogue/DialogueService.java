package com.dushiyineng.npc.dialogue;

import com.dushiyineng.Dushiyineng;
import com.dushiyineng.core.AbilityState;
import com.dushiyineng.core.DshAttachments;
import com.dushiyineng.net.DshNetworking;
import com.dushiyineng.npc.DshNpcEntity;
import com.dushiyineng.npc.NpcDefinition;
import com.dushiyineng.npc.NpcPlayerState;
import com.dushiyineng.npc.NpcQuestBridge;
import com.dushiyineng.npc.faction.FactionDefinition;
import com.dushiyineng.npc.faction.FactionService;
import com.dushiyineng.npc.faction.FactionTable;
import com.dushiyineng.npc.faction.NpcAttitude;
import com.dushiyineng.quest.QuestProgress;
import com.dushiyineng.quest.QuestService;
import com.dushiyineng.quest.QuestState;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

/**
 * 服务端对话状态机。
 *
 * <p>会话只活在内存里：玩家打开对话时建立一个 30 秒会话，选项列表在服务端解析并保存；
 * 客户端每次只回传下标，服务端用自己的那份选项执行动作。这样客户端无法伪造任务 id、
 * 奖励或动作文本，也不会出现“改包直接交任务”。
 *
 * <p>条件在服务端重新算，任务动作直接复用 {@link QuestService}，所以对话接取/交付
 * 与面板接取/交付走的是同一套上限、冷却、前置和奖励逻辑。
 */
public final class DialogueService {
	private static final int SESSION_TIMEOUT_TICKS = 20 * 30;
	private static final double MAX_DISTANCE_SQR = 10.0 * 10.0;

	private static final Map<UUID, Session> SESSIONS = new ConcurrentHashMap<>();

	private DialogueService() {
	}

	public static void init() {
		// 对话中挨打立即关闭，避免一边被打一边站桩聊任务。
		ServerLivingEntityEvents.ALLOW_DAMAGE.register((entity, source, amount) -> {
			if (entity instanceof ServerPlayer player) {
				close(player, true);
			}
			return true;
		});
		ServerPlayConnectionEvents.DISCONNECT.register((handler, server) ->
				close(handler.getPlayer(), false));
	}

	/** 右键 NPC 时由实体调用。 */
	public static void open(ServerPlayer player, DshNpcEntity npc) {
		if (player.isSpectator()) {
			return;
		}
		NpcDefinition definition = npc.definition();
		if (definition == null || !definition.hasDialogue()) {
			player.sendSystemMessage(Component.literal("这个 NPC 还没有配置对话。"));
			return;
		}
		ResourceLocation dialogueId = resolve(definition.dialogue());
		DialogueDefinition dialogue = dialogueId == null ? null : DialogueTable.get().get(dialogueId);
		if (dialogue == null) {
			player.sendSystemMessage(Component.literal("对话数据不存在：" + definition.dialogue()));
			return;
		}

		close(player, false);
		Session session = new Session(player, npc.getId(), npc.definitionId(), dialogue,
				dialogue.start(), player.level().getGameTime() + SESSION_TIMEOUT_TICKS);
		SESSIONS.put(player.getUUID(), session);
		FactionService.sync(player);
		// 打开对话本身就算一次“见到这个人”，让 talk_to 目标不必再多开一次界面。
		QuestService.onTalk(player, npc.definitionId(), tagsOf(npc));
		if (!showNode(player, npc, session, dialogue.start(), true)) {
			close(player, true);
		}
	}

	/** 客户端选择某个选项。 */
	public static void choose(ServerPlayer player, int entityId, int optionIndex) {
		Session session = SESSIONS.get(player.getUUID());
		if (session == null || session.entityId != entityId) {
			return;
		}
		if (player.level().getGameTime() > session.expiresAt) {
			close(player, true);
			return;
		}
		DshNpcEntity npc = findNpc(player, entityId);
		if (npc == null || player.distanceToSqr(npc) > MAX_DISTANCE_SQR) {
			close(player, true);
			return;
		}
		if (optionIndex < 0 || optionIndex >= session.options.size()) {
			close(player, true);
			return;
			}

		ResolvedOption option = session.options.get(optionIndex);
		session.expiresAt = player.level().getGameTime() + SESSION_TIMEOUT_TICKS;
		boolean applied = applyActions(player, npc, option.actions());
		if (!applied) {
			// 接取失败/目标未完成等情况：不跳节点，回到当前节点让玩家重新选。
			showNode(player, npc, session, session.nodeId, false);
			return;
		}
		if (option.end()) {
			close(player, true);
			return;
		}
		if (option.next() != null) {
			showNode(player, npc, session, option.next(), true);
			return;
		}
		// 自动委托选项没有 next：动作执行后留在本节点，刷新可接/可交列表。
		showNode(player, npc, session, session.nodeId, false);
	}

	/** 玩家主动关闭。 */
	public static void requestClose(ServerPlayer player, int entityId) {
		Session session = SESSIONS.get(player.getUUID());
		if (session != null && session.entityId == entityId) {
			close(player, false);
		}
	}

	public static void close(ServerPlayer player, boolean notifyClient) {
		Session session = SESSIONS.remove(player.getUUID());
		if (session != null && notifyClient && !player.hasDisconnected()) {
			DshNetworking.sendDialogueClose(player, session.entityId);
		}
	}

	/** 每 20 tick 清一次超时/走远/实体消失的会话。 */
	public static void tickLevel(ServerLevel level) {
		if (level.getGameTime() % 20L != 0L || SESSIONS.isEmpty()) {
			return;
		}
		long now = level.getGameTime();
		List<UUID> stale = new ArrayList<>();
		for (Map.Entry<UUID, Session> entry : SESSIONS.entrySet()) {
			Session session = entry.getValue();
			if (session.player.level() != level) {
				continue;
			}
			if (now > session.expiresAt || session.player.hasDisconnected()) {
				stale.add(entry.getKey());
				continue;
			}
			DshNpcEntity npc = findNpc(session.player, session.entityId);
			if (npc == null || session.player.distanceToSqr(npc) > MAX_DISTANCE_SQR * 1.5) {
				stale.add(entry.getKey());
			}
		}
		for (UUID id : stale) {
			Session session = SESSIONS.remove(id);
			if (session != null && !session.player.hasDisconnected()) {
				DshNetworking.sendDialogueClose(session.player, session.entityId);
			}
		}
	}

	/** 进入节点、执行节点动作、构建选项并下发。 */
	private static boolean showNode(ServerPlayer player, DshNpcEntity npc, Session session,
			String nodeId, boolean runEntryActions) {
		DialogueNode node = session.dialogue.node(nodeId);
		if (node == null) {
			return false;
		}
		if (!matchesAll(player, npc, node.conditions())) {
			return false;
		}
		if (runEntryActions && !applyActions(player, npc, node.actions())) {
			// 节点动作失败（例如自动交任务但目标未完成）仍然显示节点，让玩家看到原因。
			// 这里不直接关闭：失败提示已经发给客户端。
		}

		List<ResolvedOption> options = new ArrayList<>();
		for (DialogueOption option : node.options()) {
			if (!matchesAll(player, npc, option.conditions())) {
				continue;
			}
			options.add(new ResolvedOption(option.text(), "", option.tone(),
					option.next().orElse(null), option.end(), option.actions()));
		}
		NpcDefinition definition = npc.definition();
		if (definition != null && definition.autoQuests() && node.quests()) {
			for (NpcQuestBridge.Offer offer : NpcQuestBridge.autoOffers(player, npc)) {
				if (offer.claim()) {
					options.add(new ResolvedOption("【交付】" + offer.title(), "交付", 2, null, false,
							List.of(DialogueAction.claimQuest(offer.id().toString()))));
				} else {
					options.add(new ResolvedOption("【委托】" + offer.title(), "委托", 1, null, false,
							List.of(DialogueAction.acceptQuest(offer.id().toString()))));
				}
			}
		}
		options.add(new ResolvedOption("离开。", "", 0, null, true, List.of()));

		session.nodeId = nodeId;
		session.options = List.copyOf(options);
		session.expiresAt = player.level().getGameTime() + SESSION_TIMEOUT_TICKS;

		String npcName = npc.getName().getString();
		String role = npc.roleKey();
		String faction = npc.factionKey();
		String factionDisplay = faction;
		String factionColor = "B8C8B8";
		FactionDefinition factionDefinition = FactionTable.get().get(npc.primaryFaction());
		if (factionDefinition != null) {
			factionDisplay = factionDefinition.display();
			factionColor = factionDefinition.color();
		}
		NpcAttitude attitude = FactionService.attitude(player, npc);
		int reputation = player.getAttachedOrCreate(DshAttachments.NPC_STATE)
				.reputation(npc.primaryFaction());
		List<DshNetworking.DialogueOptionView> views = new ArrayList<>(options.size());
		for (ResolvedOption option : options) {
			views.add(new DshNetworking.DialogueOptionView(option.text(), option.hint(), option.tone()));
		}
		DshNetworking.sendDialogueOpen(player, new DshNetworking.DialogueOpenPayload(
				npc.getId(), npcName, role, faction, factionDisplay, factionColor,
				attitude.getSerializedName(), reputation, npc.skinTexture(), npc.slim(),
				node.text(), views));
		return true;
	}

	/** 返回 false 表示“这次动作被拒绝”，调用方留在原节点。 */
	private static boolean applyActions(ServerPlayer player, DshNpcEntity npc, List<DialogueAction> actions) {
		for (DialogueAction action : actions) {
			switch (action.type()) {
				case "accept_quest" -> {
					ResourceLocation quest = resolve(action.quest());
					if (quest == null) {
						notice(player, "委托 id 非法：" + action.quest(), false);
						return false;
					}
					QuestService.Result result = QuestService.accept(player, quest);
					String title = titleOf(quest);
					notice(player, action.message().isBlank()
							? title + " · " + result.message() : action.message(), result == QuestService.Result.OK);
					QuestService.sync(player);
					if (result != QuestService.Result.OK) {
						return false;
					}
					// 接取发生在当前 NPC 身上时，“去和这个人谈谈”应立即记一次。
					QuestService.onTalk(player, npc.definitionId(), tagsOf(npc));
				}
				case "claim_quest" -> {
					ResourceLocation quest = resolve(action.quest());
					if (quest == null) {
						notice(player, "委托 id 非法：" + action.quest(), false);
						return false;
					}
					QuestService.Result result = QuestService.claim(player, quest);
					String title = titleOf(quest);
					notice(player, action.message().isBlank()
							? title + " · " + result.message() : action.message(), result == QuestService.Result.OK);
					QuestService.sync(player);
					if (result != QuestService.Result.OK) {
						return false;
					}
				}
				case "give_item" -> {
					ResourceLocation itemId = resolve(action.item());
					var item = itemId == null ? null : BuiltInRegistries.ITEM.get(itemId);
					if (item == null || item == net.minecraft.world.item.Items.AIR) {
						notice(player, "物品不存在：" + action.item(), false);
						return false;
					}
					int count = Math.max(1, action.amount());
					ItemStack stack = new ItemStack(item, count);
					if (!player.getInventory().add(stack)) {
						player.drop(stack, false);
					}
					notice(player, "获得 " + stack.getHoverName().getString() + " ×" + count, true);
				}
				case "set_flag" -> {
					player.getAttachedOrCreate(DshAttachments.NPC_STATE)
							.setFlag(action.flag(), action.value());
					if (!action.message().isBlank()) {
						notice(player, action.message(), true);
					}
				}
				case "rep_add" -> {
					FactionService.addReputation(player, action.faction(), action.amount());
					if (!action.message().isBlank()) {
						notice(player, action.message(), true);
					}
				}
				case "join_faction" -> {
					if (!FactionService.join(player, action.faction())) {
						notice(player, "无法加入阵营：" + action.faction(), false);
						return false;
					}
					notice(player, action.message().isBlank()
							? "已加入阵营：" + factionDisplay(action.faction()) : action.message(), true);
				}
				case "open_shop" -> {
					if (!com.dushiyineng.npc.merchant.MerchantService.open(player, npc)) {
						notice(player, "对方现在不打算做生意。", false);
						return false;
					}
				}
				case "heal" -> {
					player.setHealth(player.getMaxHealth());
					if (!action.message().isBlank()) {
						notice(player, action.message(), true);
					}
				}
				case "message" -> notice(player, action.message(), true);
				case "assess" -> {
					com.dushiyineng.core.AssessmentService.Result result =
							com.dushiyineng.core.AssessmentService.assessAndNotify(player);
					if (result.outcome() == com.dushiyineng.core.AssessmentService.Outcome.COOLDOWN) {
						notice(player, result.describe(), false);
						return false;
					}
				}
				case "enter_realm" -> {
					ResourceLocation template = resolve(action.target());
					if (template == null) {
						notice(player, "秘境 id 非法：" + action.target(), false);
						return false;
					}
					if (!com.dushiyineng.realm.RealmService.enter(player, template)) {
						notice(player, "无法进入秘境。", false);
						return false;
					}
				}
				default -> {
					notice(player, "未知对话动作：" + action.type(), false);
					return false;
				}
			}
		}
		return true;
	}

	/** 条件判断。所有分支都在服务端执行，客户端拿不到条件本身。 */
	private static boolean matchesAll(ServerPlayer player, DshNpcEntity npc,
			List<DialogueCondition> conditions) {
		for (DialogueCondition condition : conditions) {
			if (!matches(player, npc, condition)) {
				return false;
			}
		}
		return true;
	}

	private static boolean matches(ServerPlayer player, DshNpcEntity npc, DialogueCondition condition) {
		switch (condition.type()) {
			case "quest_state" -> {
				ResourceLocation quest = resolve(condition.quest());
				if (quest == null) {
					return false;
				}
				QuestState state = QuestService.state(player);
				QuestProgress progress = state.progress(quest);
				return switch (condition.state()) {
					case "not_started" -> progress == null || progress.acceptedGameTime() <= 0;
					case "completed" -> progress != null && progress.completed();
					default -> condition.state().equals(QuestService.status(player, quest));
				};
			}
			case "grade_min" -> {
				return grade(player) >= condition.grade();
			}
			case "grade_max" -> {
				return grade(player) <= condition.grade();
			}
			case "flag" -> {
				return player.getAttachedOrCreate(DshAttachments.NPC_STATE)
						.hasFlag(condition.flag()) == condition.value();
			}
			case "rep_min" -> {
				return player.getAttachedOrCreate(DshAttachments.NPC_STATE)
						.reputation(condition.faction()) >= condition.amount();
			}
			case "item" -> {
				return countItem(player, condition.item()) >= condition.amount();
			}
			case "permission" -> {
				return player.hasPermissions(condition.permission());
			}
			case "time" -> {
				long dayTime = player.level().getDayTime() % 24000L;
				boolean night = dayTime >= 13000L && dayTime <= 23000L;
				return "night".equals(condition.state()) == night;
			}
			case "player_faction" -> {
				NpcPlayerState state = player.getAttachedOrCreate(DshAttachments.NPC_STATE);
				boolean member = condition.faction().equals(state.primaryFaction())
						|| state.memberships().contains(condition.faction());
				return "not_member".equals(condition.state()) ? !member : member;
			}
			case "npc_attitude" -> {
				return condition.state().equals(FactionService.attitude(player, npc).getSerializedName());
			}
			case "wanted" -> {
				return player.getAttachedOrCreate(DshAttachments.NPC_STATE)
						.isWanted(condition.faction()) == condition.value();
			}
			case "assessed" -> {
				return (com.dushiyineng.core.AssessmentService
						.assessedOrNot(player)) == condition.value();
			}
			case "level_zero" -> {
				return com.dushiyineng.core.AssessmentService.isLevelZero(player) == condition.value();
			}
			case "wanted_value" -> {
				return player.getAttachedOrCreate(DshAttachments.WANTED).value() >= condition.amount();
			}
			case "assessed_min" -> {
				int assessed = player.getAttachedOrCreate(DshAttachments.ABILITY).assessedGrade();
				// 未测定（-2）与无能力者（-1）都低于任何 E～S 门槛，天然不通过。
				return assessed >= condition.grade();
			}
			case "assessed_max" -> {
				int assessed = player.getAttachedOrCreate(DshAttachments.ABILITY).assessedGrade();
				return assessed <= condition.grade();
			}
			default -> {
				return false;
			}
		}
	}

	private static int grade(ServerPlayer player) {
		AbilityState ability = player.getAttached(DshAttachments.ABILITY);
		return ability == null ? 0 : ability.grade();
	}

	private static int countItem(ServerPlayer player, String itemId) {
		ResourceLocation id = resolve(itemId);
		if (id == null) {
			return 0;
		}
		int count = 0;
		for (int slot = 0; slot < player.getInventory().getContainerSize(); slot++) {
			ItemStack stack = player.getInventory().getItem(slot);
			if (!stack.isEmpty() && BuiltInRegistries.ITEM.getKey(stack.getItem()).equals(id)) {
				count += stack.getCount();
			}
		}
		return count;
	}

	private static void notice(ServerPlayer player, String message, boolean success) {
		if (message == null || message.isBlank()) {
			return;
		}
		DshNetworking.sendDialogueNotice(player, message, success);
	}

	private static String titleOf(ResourceLocation questId) {
		var definition = com.dushiyineng.quest.QuestTable.get().get(questId);
		return definition == null ? questId.toString() : definition.title();
	}

	private static String factionDisplay(String faction) {
		FactionDefinition definition = FactionTable.get().get(faction);
		return definition == null ? faction : definition.display();
	}

	/** 对话 id/任务 id 允许省略命名空间，默认落到本模组。 */
	@Nullable
	private static ResourceLocation resolve(String raw) {
		if (raw == null || raw.isBlank()) {
			return null;
		}
		String value = raw.trim();
		if (value.contains(":")) {
			return ResourceLocation.tryParse(value);
		}
		return ResourceLocation.fromNamespaceAndPath(Dushiyineng.MOD_ID, value);
	}

	private static Set<String> tagsOf(DshNpcEntity npc) {
		java.util.LinkedHashSet<String> tags = new java.util.LinkedHashSet<>();
		ResourceLocation id = npc.definitionId();
		if (id != null) {
			tags.add(id.toString());
			tags.add(id.getPath());
		}
		NpcDefinition definition = npc.definition();
		if (definition != null) {
			if (definition.faction() != null && !definition.faction().isBlank()) {
				tags.add(definition.faction());
			}
			tags.addAll(definition.questTags());
		}
		return tags;
	}

	@Nullable
	private static DshNpcEntity findNpc(ServerPlayer player, int entityId) {
		if (player.level() instanceof ServerLevel level) {
			var entity = level.getEntity(entityId);
			if (entity instanceof DshNpcEntity npc) {
				return npc;
			}
		}
		return null;
	}

	private record ResolvedOption(String text, String hint, int tone, @Nullable String next,
			boolean end, List<DialogueAction> actions) {
	}

	private static final class Session {
		private final ServerPlayer player;
		private final int entityId;
		@Nullable
		private final ResourceLocation npcDefinitionId;
		private final DialogueDefinition dialogue;
		private String nodeId;
		private List<ResolvedOption> options = List.of();
		private long expiresAt;

		private Session(ServerPlayer player, int entityId, @Nullable ResourceLocation npcDefinitionId,
				DialogueDefinition dialogue, String nodeId, long expiresAt) {
			this.player = player;
			this.entityId = entityId;
			this.npcDefinitionId = npcDefinitionId;
			this.dialogue = dialogue;
			this.nodeId = nodeId;
			this.expiresAt = expiresAt;
		}
	}
}
