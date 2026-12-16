package com.dushiyineng.quest;

import com.dushiyineng.Dushiyineng;
import com.dushiyineng.core.AbilityState;
import com.dushiyineng.core.AwakeningService;
import com.dushiyineng.core.DshAttachments;
import com.dushiyineng.core.LoadoutService;
import com.dushiyineng.core.ProfileService;
import com.dushiyineng.net.DshNetworking;
import com.dushiyineng.npc.faction.FactionService;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

/**
 * 委托服务：接取/放弃/交付、目标推进、奖励发放。
 *
 * <p>所有进度只在服务端记；事件来自击杀、技能起手、方块交互与每 20 tick 的位置/物品检查。
 * 一条委托同时最多 {@value #MAX_ACTIVE} 个，布告板阶段够用。
 */
public final class QuestService {
	public static final int MAX_ACTIVE = 3;

	public enum Result {
		OK,
		UNKNOWN,
		ACTIVE,
		COMPLETED,
		COOLDOWN,
		MAX_ACTIVE,
		LOCKED,
		NOT_ACTIVE,
		INCOMPLETE,
		CLAIMED;

		public String message() {
			return switch (this) {
				case OK -> "已接取";
				case UNKNOWN -> "委托不存在";
				case ACTIVE -> "该委托已经在进行中";
				case COMPLETED -> "该委托已经完成过（不可重复）";
				case COOLDOWN -> "该委托还在冷却中";
				case MAX_ACTIVE -> "进行中的委托已达上限（" + MAX_ACTIVE + "）";
				case LOCKED -> "前置条件不满足";
				case NOT_ACTIVE -> "没有进行中的该委托";
				case INCOMPLETE -> "目标还没完成";
				case CLAIMED -> "奖励已经领取";
			};
		}
	}

	private record Active(ResourceLocation id, QuestDefinition definition, QuestProgress progress) {
	}

	private QuestService() {
	}

	public static void init() {
		// 击杀归属：只认直接造成死亡的玩家（弹射物会带 shooter）。
		ServerLivingEntityEvents.AFTER_DEATH.register((entity, source) -> {
			if (source.getEntity() instanceof ServerPlayer player) {
				onKill(player, entity.getType());
			}
		});
		// 方块交互：右键方块即可推进 interact 目标。
		UseBlockCallback.EVENT.register((player, level, hand, hitResult) -> {
			if (player instanceof ServerPlayer serverPlayer && level instanceof ServerLevel serverLevel) {
				onInteract(serverPlayer, serverLevel.getBlockState(hitResult.getBlockPos()));
			}
			return InteractionResult.PASS;
		});
	}

	public static QuestState state(ServerPlayer player) {
		return player.getAttachedOrCreate(DshAttachments.QUESTS);
	}

	/** 不改状态，只判断“现在能不能接”。NPC 对话、委托板、命令共用。 */
	public static Result checkAccept(ServerPlayer player, ResourceLocation id) {
		QuestDefinition definition = QuestTable.get().get(id);
		if (definition == null) {
			return Result.UNKNOWN;
		}
		return checkAccept(player, state(player), definition, id, player.level().getGameTime());
	}

	/** available / active / claimable / completed / cooldown / locked。 */
	public static String status(ServerPlayer player, ResourceLocation id) {
		QuestDefinition definition = QuestTable.get().get(id);
		if (definition == null) {
			return "locked";
		}
		QuestState state = state(player);
		return statusOf(player, state, definition, id, state.progress(id), player.level().getGameTime());
	}

	public static Result accept(ServerPlayer player, ResourceLocation id) {
		QuestDefinition definition = QuestTable.get().get(id);
		QuestState state = state(player);
		long now = player.level().getGameTime();
		Result check = checkAccept(player, state, definition, id, now);
		if (check != Result.OK) {
			return check;
		}
		state.put(id, QuestProgress.fresh(definition, now,
				player.level().dimension().location().toString()));
		sync(player);
		return Result.OK;
	}

	/** 不改状态，只判断"现在能不能接"。UI 的可用状态也用它。 */
	private static Result checkAccept(ServerPlayer player, QuestState state, QuestDefinition definition,
			ResourceLocation id, long now) {
		if (definition == null) {
			return Result.UNKNOWN;
		}
		QuestProgress existing = state.progress(id);
		if (existing != null && existing.acceptedGameTime() > 0 && !existing.completed()) {
			return Result.ACTIVE;
		}
		if (existing != null && existing.completed()) {
			if (!definition.repeatable()) {
				return Result.COMPLETED;
			}
			long cooldownTicks = Math.max(0L, (long) definition.repeatCooldownSeconds() * 20L);
			if (now - existing.lastCompletedGameTime() < cooldownTicks) {
				return Result.COOLDOWN;
			}
		}
		if (state.activeCount() >= MAX_ACTIVE) {
			return Result.MAX_ACTIVE;
		}
		if (!prerequisitesMet(player, state, definition)) {
			return Result.LOCKED;
		}
		return Result.OK;
	}

	public static Result abandon(ServerPlayer player, ResourceLocation id) {
		QuestState state = state(player);
		QuestProgress progress = state.progress(id);
		if (progress == null || progress.acceptedGameTime() <= 0 || progress.completed()) {
			return Result.NOT_ACTIVE;
		}
		state.remove(id);
		sync(player);
		return Result.OK;
	}

	/** 交付。目标未完成/已领奖都会被拒绝。 */
	public static Result claim(ServerPlayer player, ResourceLocation id) {
		QuestDefinition definition = QuestTable.get().get(id);
		if (definition == null) {
			return Result.UNKNOWN;
		}
		QuestState state = state(player);
		QuestProgress progress = state.progress(id);
		if (progress == null || progress.acceptedGameTime() <= 0) {
			return Result.NOT_ACTIVE;
		}
		if (progress.claimed()) {
			return Result.CLAIMED;
		}
		if (!allDone(definition, progress)) {
			return Result.INCOMPLETE;
		}
		grantRewards(player, definition);
		long now = player.level().getGameTime();
		state.put(id, new QuestProgress(progress.objectiveProgress(), true, true,
				progress.acceptedGameTime(), now, progress.timesCompleted() + 1,
				progress.acceptedDimension()));
		sync(player);
		return Result.OK;
	}

	public static boolean allDone(QuestDefinition definition, QuestProgress progress) {
		for (int i = 0; i < definition.objectives().size(); i++) {
			if (progress.progressAt(i) < definition.objectives().get(i).amount()) {
				return false;
			}
		}
		return true;
	}

	// ------------------------------------------------------------------
	// 事件
	// ------------------------------------------------------------------

	private static void onKill(ServerPlayer player, EntityType<?> type) {
		String key = BuiltInRegistries.ENTITY_TYPE.getKey(type).toString();
		boolean changed = false;
		for (Active active : active(player)) {
			for (int i = 0; i < active.definition().objectives().size(); i++) {
				QuestObjective objective = active.definition().objectives().get(i);
				if (objective.type() == QuestObjectiveType.KILL
						&& ("*".equals(objective.target()) || objective.target().equals(key))) {
					changed |= add(player, active, i, 1);
				}
			}
		}
		if (changed) {
			sync(player);
		}
	}

	public static void onSkillUsed(ServerPlayer player, ResourceLocation skill) {
		String key = skill.toString();
		boolean changed = false;
		for (Active active : active(player)) {
			for (int i = 0; i < active.definition().objectives().size(); i++) {
				QuestObjective objective = active.definition().objectives().get(i);
				if (objective.type() == QuestObjectiveType.SKILL && objective.target().equals(key)) {
					changed |= add(player, active, i, 1);
				}
			}
		}
		if (changed) {
			sync(player);
		}
	}

	/**
	 * 对话目标。target 支持 NPC 定义 id（带/不带命名空间）以及 {@code tag:阵营}。
	 * 只在服务端由 {@link com.dushiyineng.npc.dialogue.DialogueService} 调用。
	 */
	public static void onTalk(ServerPlayer player, ResourceLocation npcId,
			java.util.Collection<String> tags) {
		if (npcId == null) {
			return;
		}
		String full = npcId.toString();
		String path = npcId.getPath();
		boolean changed = false;
		for (Active active : active(player)) {
			for (int i = 0; i < active.definition().objectives().size(); i++) {
				QuestObjective objective = active.definition().objectives().get(i);
				if (objective.type() != QuestObjectiveType.TALK_TO) {
					continue;
				}
				String target = objective.target();
				boolean match = target.equals(full) || target.equals(path);
				if (!match && target.startsWith("tag:")) {
					match = tags != null && tags.contains(target.substring(4).trim());
				}
				if (match) {
					changed |= add(player, active, i, 1);
				}
			}
		}
		if (changed) {
			sync(player);
		}
	}

	private static void onInteract(ServerPlayer player, BlockState state) {
		String key = BuiltInRegistries.BLOCK.getKey(state.getBlock()).toString();
		boolean changed = false;
		for (Active active : active(player)) {
			for (int i = 0; i < active.definition().objectives().size(); i++) {
				QuestObjective objective = active.definition().objectives().get(i);
				if (objective.type() == QuestObjectiveType.INTERACT && objective.target().equals(key)) {
					changed |= add(player, active, i, 1);
				}
			}
		}
		if (changed) {
			sync(player);
		}
	}

	/** 每 20 tick 检查位置/存活/物品；比每 tick 扫描省得多。 */
	public static void tickLevel(ServerLevel level) {
		if (level.getGameTime() % 20L != 0L) {
			return;
		}
		for (ServerPlayer player : level.players()) {
			onTick(player);
		}
	}

	private static void onTick(ServerPlayer player) {
		long now = player.level().getGameTime();
		boolean changed = false;
		for (Active active : active(player)) {
			if (active.definition().timeLimitSeconds() > 0
					&& now - active.progress().acceptedGameTime()
							> (long) active.definition().timeLimitSeconds() * 20L) {
				state(player).remove(active.id());
				player.sendSystemMessage(net.minecraft.network.chat.Component.literal(
						"委托超时：" + active.definition().title()));
				changed = true;
				continue;
			}
			for (int i = 0; i < active.definition().objectives().size(); i++) {
				QuestObjective objective = active.definition().objectives().get(i);
				switch (objective.type()) {
					case SURVIVE -> changed |= add(player, active, i, 1);
					case COORDS -> {
						Vec3 center = parseCoords(objective.target());
						if (center != null && player.position().distanceToSqr(center)
								<= objective.radius() * objective.radius()) {
							changed |= add(player, active, i, 1);
						}
					}
					case ITEM -> {
						int count = countItem(player, objective.target());
						changed |= set(player, active, i, Math.max(active.progress().progressAt(i), count));
					}
					default -> {
					}
				}
			}
		}
		if (changed) {
			sync(player);
		}
	}

	private static boolean add(ServerPlayer player, Active active, int index, int delta) {
		QuestProgress progress = state(player).progress(active.id());
		if (progress == null) {
			return false;
		}
		int required = active.definition().objectives().get(index).amount();
		int value = Math.min(required, progress.progressAt(index) + delta);
		if (value != progress.progressAt(index)) {
			state(player).put(active.id(), progress.withProgress(index, value));
			return true;
		}
		return false;
	}

	private static boolean set(ServerPlayer player, Active active, int index, int value) {
		QuestProgress progress = state(player).progress(active.id());
		if (progress == null) {
			return false;
		}
		int required = active.definition().objectives().get(index).amount();
		int clamped = Math.min(required, Math.max(0, value));
		if (clamped != progress.progressAt(index)) {
			state(player).put(active.id(), progress.withProgress(index, clamped));
			return true;
		}
		return false;
	}

	private static List<Active> active(ServerPlayer player) {
		QuestState state = state(player);
		List<Active> result = new ArrayList<>();
		String dimension = player.level().dimension().location().toString();
		for (String key : state.ids()) {
			ResourceLocation id = ResourceLocation.tryParse(key);
			if (id == null) {
				continue;
			}
			QuestDefinition definition = QuestTable.get().get(id);
			QuestProgress progress = state.progress(id);
			if (definition == null || progress == null || progress.acceptedGameTime() <= 0
					|| progress.completed()) {
				continue;
			}
			if (!progress.acceptedDimension().isBlank() && !progress.acceptedDimension().equals(dimension)) {
				continue;
			}
			// 旧存档/改过目标数量时把进度列表补齐，避免下标越界
			if (progress.objectiveProgress().size() < definition.objectives().size()) {
				int last = definition.objectives().size() - 1;
				progress = progress.withProgress(last, progress.progressAt(last));
				state.put(id, progress);
			}
			result.add(new Active(id, definition, progress));
		}
		return result;
	}

	// ------------------------------------------------------------------
	// 条件与奖励
	// ------------------------------------------------------------------

	private static boolean prerequisitesMet(ServerPlayer player, QuestState state, QuestDefinition definition) {
		QuestPrerequisites prerequisites = definition.prerequisites();
		AbilityState ability = player.getAttached(DshAttachments.ABILITY);
		int grade = ability == null ? 0 : ability.grade();
		if (grade < prerequisites.minGrade()) {
			return false;
		}
		if (prerequisites.ability().isPresent()) {
			if (ability == null || ability.abilityId() == null
					|| !prerequisites.ability().get().equals(ability.abilityId())) {
				return false;
			}
		}
		for (ResourceLocation required : prerequisites.completed()) {
			if (!state.isCompleted(required)) {
				return false;
			}
		}
		// Level 0 专线：只对"被制度认定为无能力者"开放，觉醒者看不到也接不了。
		if (prerequisites.levelZero() && !com.dushiyineng.core.AssessmentService.isLevelZero(player)) {
			return false;
		}
		// 登记等级门槛：这是"社会准不准你接"，和上面 minGrade（你实际多强）是两条独立的线。
		// 没测过（-2）的人在任何门槛面前都算不达标 —— 先去做测定。
		if (prerequisites.hasAssessedFloor()) {
			int assessed = ability == null
					? com.dushiyineng.core.AbilityState.UNASSESSED : ability.assessedGrade();
			if (assessed < prerequisites.minAssessed()) {
				return false;
			}
		}
		return true;
	}

	private static void grantRewards(ServerPlayer player, QuestDefinition definition) {
		for (QuestReward reward : definition.rewards()) {
			switch (reward.type()) {
				case GRADE_PROGRESS -> AwakeningService.onSkillUsed(player, reward.amount());
				case SKILL -> {
					ResourceLocation id = ResourceLocation.tryParse(reward.value());
					if (id != null) {
						LoadoutService.learn(player, id);
						LoadoutService.sync(player);
					}
				}
				case ATTRIBUTE_POINTS -> {
					ProfileService.of(player).grantPoints((int) Math.round(reward.amount()));
					DshNetworking.sendProfile(player);
				}
				case COMMAND -> {
					String command = reward.value().startsWith("/") ? reward.value().substring(1) : reward.value();
					if (player.getServer() != null) {
						player.getServer().getCommands().performPrefixedCommand(
								player.createCommandSourceStack(), command);
					}
				}
				case REPUTATION -> FactionService.addReputation(player, reward.value(),
						(int) Math.round(reward.amount()));
			}
		}
	}

	// ------------------------------------------------------------------
	// 同步
	// ------------------------------------------------------------------

	/** 给客户端推一份整板快照。数据量很小（当前 6 条），每次变化直接推即可。 */
	public static void sync(ServerPlayer player) {
		QuestState state = state(player);
		long now = player.level().getGameTime();
		java.util.List<DshNetworking.QuestView> views = new java.util.ArrayList<>();
		for (var entry : QuestTable.get().snapshot().entrySet()) {
			ResourceLocation id = entry.getKey();
			QuestDefinition definition = entry.getValue();
			QuestProgress progress = state.progress(id);
			if (definition.secret() && progress == null) {
				continue;
			}
			String status = statusOf(player, state, definition, id, progress, now);
			int remaining = -1;
			if (progress != null && progress.acceptedGameTime() > 0 && !progress.completed()
					&& definition.timeLimitSeconds() > 0) {
				long elapsed = (now - progress.acceptedGameTime()) / 20L;
				remaining = (int) Math.max(0L, definition.timeLimitSeconds() - elapsed);
			}
			java.util.List<DshNetworking.QuestObjectiveView> objectives = new java.util.ArrayList<>();
			for (int i = 0; i < definition.objectives().size(); i++) {
				QuestObjective objective = definition.objectives().get(i);
				objectives.add(new DshNetworking.QuestObjectiveView(objectiveLabel(objective),
						progress == null ? 0 : progress.progressAt(i), objective.amount()));
			}
			java.util.List<String> rewards = new java.util.ArrayList<>();
			for (QuestReward reward : definition.rewards()) {
				rewards.add(rewardLabel(reward));
			}
			views.add(new DshNetworking.QuestView(id.toString(), definition.title(),
					definition.kind().getSerializedName(), definition.category(), definition.description(),
					status, definition.giver().orElse(""), definition.turnIn().orElse(""), remaining,
					objectives, rewards));
		}
		DshNetworking.sendQuestSync(player, views);
	}

	private static String statusOf(ServerPlayer player, QuestState state, QuestDefinition definition,
			ResourceLocation id, QuestProgress progress, long now) {
		if (progress != null && progress.acceptedGameTime() > 0 && !progress.completed()) {
			return allDone(definition, progress) ? "claimable" : "active";
		}
		if (progress != null && progress.completed()) {
			Result check = checkAccept(player, state, definition, id, now);
			return check == Result.OK ? "available" : (check == Result.COOLDOWN ? "cooldown" : "completed");
		}
		return checkAccept(player, state, definition, id, now) == Result.OK ? "available" : "locked";
	}

	private static String rewardLabel(QuestReward reward) {
		return switch (reward.type()) {
			case GRADE_PROGRESS -> "评定 +" + (int) reward.amount();
			case ATTRIBUTE_POINTS -> "属性点 +" + (int) reward.amount();
			case SKILL -> "解锁技能 " + reward.value();
			case COMMAND -> "特殊奖励";
			case REPUTATION -> "声望 " + (int) reward.amount() + "（" + reward.value() + "）";
		};
	}

	// ------------------------------------------------------------------
	// 查询/调试
	// ------------------------------------------------------------------

	@Nullable
	private static Vec3 parseCoords(String target) {
		String[] parts = target.split(",");
		if (parts.length != 3) {
			return null;
		}
		try {
			return new Vec3(Double.parseDouble(parts[0].trim()), Double.parseDouble(parts[1].trim()),
					Double.parseDouble(parts[2].trim()));
		} catch (NumberFormatException exception) {
			return null;
		}
	}

	private static int countItem(ServerPlayer player, String itemId) {
		int count = 0;
		for (int i = 0; i < player.getInventory().getContainerSize(); i++) {
			ItemStack stack = player.getInventory().getItem(i);
			if (stack.isEmpty()) {
				continue;
			}
			if (BuiltInRegistries.ITEM.getKey(stack.getItem()).toString().equals(itemId)) {
				count += stack.getCount();
			}
		}
		return count;
	}

	public static String describe(QuestDefinition definition, QuestProgress progress) {
		StringBuilder builder = new StringBuilder();
		for (int i = 0; i < definition.objectives().size(); i++) {
			QuestObjective objective = definition.objectives().get(i);
			if (i > 0) {
				builder.append(" · ");
			}
			builder.append(objectiveLabel(objective)).append(' ')
					.append(progress == null ? 0 : progress.progressAt(i)).append('/')
					.append(objective.amount());
		}
		return builder.toString();
	}

	private static String talkTargetLabel(String target) {
		String value = target.startsWith("tag:") ? target.substring(4) : target;
		int colon = value.indexOf(':');
		return colon >= 0 ? value.substring(colon + 1) : value;
	}

	private static String objectiveLabel(QuestObjective objective) {
		return switch (objective.type()) {
			case KILL -> "击杀 " + objective.target();
			case SKILL -> "使用 " + objective.target();
			case COORDS -> "前往 " + objective.target() + "（半径 " + (int) objective.radius() + "）";
			case INTERACT -> "交互 " + objective.target();
				case SURVIVE -> "存活 " + objective.amount() + " 秒";
				case ITEM -> "收集 " + objective.target();
				case TALK_TO -> "找 " + talkTargetLabel(objective.target()) + " 对话";
			};
	}

	/** 开发自测：把表里每条定义、以及一份玩家状态 encode → parse 一遍，返回错误数。 */
	public static int selftest() {
		int errors = 0;
		// 加上 QuestState 的存档编解码：这条路径踩过 null getter 的坑，必须每次自测都跑。
		QuestState sample = new QuestState();
		if (!QuestTable.get().snapshot().isEmpty()) {
			var first = QuestTable.get().snapshot().entrySet().iterator().next();
			sample.put(first.getKey(), QuestProgress.fresh(first.getValue(), 0L, "minecraft:overworld"));
		}
		sample.setTracked(null);
		var stateEncoded = QuestState.CODEC.encodeStart(com.mojang.serialization.JsonOps.INSTANCE, sample);
		if (stateEncoded.error().isPresent()) {
			errors++;
			Dushiyineng.LOGGER.error("[questtest] QuestState 编码失败：{}", stateEncoded.error().get().message());
		} else {
			var stateDecoded = QuestState.CODEC.parse(com.mojang.serialization.JsonOps.INSTANCE,
					stateEncoded.result().orElseThrow());
			if (stateDecoded.error().isPresent()) {
				errors++;
				Dushiyineng.LOGGER.error("[questtest] QuestState 回读失败：{}", stateDecoded.error().get().message());
			}
		}
		for (var entry : QuestTable.get().snapshot().entrySet()) {
			var encoded = QuestDefinition.CODEC.encodeStart(
					com.mojang.serialization.JsonOps.INSTANCE, entry.getValue());
			if (encoded.error().isPresent()) {
				errors++;
				Dushiyineng.LOGGER.error("[questtest] {} 编码失败：{}", entry.getKey(),
						encoded.error().get().message());
				continue;
			}
			var decoded = QuestDefinition.CODEC.parse(com.mojang.serialization.JsonOps.INSTANCE,
					encoded.result().orElseThrow());
			if (decoded.error().isPresent()) {
				errors++;
				Dushiyineng.LOGGER.error("[questtest] {} 回读失败：{}", entry.getKey(),
						decoded.error().get().message());
			}
			errors += QuestReferenceCheck.run(entry.getKey(), entry.getValue());
		}
		// 负向对照：故意写一个不存在的技能 id，引用检查必须报出来。
		// 没有这条，检查器本身写错也会一直"通过"。
		var bad = com.google.gson.JsonParser.parseString("{\"title\":\"坏委托\","
				+ "\"objectives\":[{\"type\":\"skill\",\"target\":\"dushiyineng:no_such_skill\"}],"
				+ "\"rewards\":[{\"type\":\"attribute_points\",\"amount\":1}]}");
		var badParsed = QuestDefinition.CODEC.parse(com.mojang.serialization.JsonOps.INSTANCE, bad);
		if (badParsed.error().isEmpty()) {
			int badErrors = QuestReferenceCheck.run(
					ResourceLocation.fromNamespaceAndPath(Dushiyineng.MOD_ID, "negative_control"),
					badParsed.result().orElseThrow(), false);
			Dushiyineng.LOGGER.info("[questtest] 负向对照按预期报出 {} 条引用错误", badErrors);
			if (badErrors == 0) {
				errors++;
				Dushiyineng.LOGGER.error("[questtest] 负向对照没有报错：引用检查失效");
			}
		} else {
			errors++;
			Dushiyineng.LOGGER.error("[questtest] 负向对照自身解析失败：{}",
					badParsed.error().get().message());
		}
		return errors;
	}

	/** 用于命令输出：所有委托 id + 当前状态。 */
	public static List<String> listLines(ServerPlayer player) {
		List<String> lines = new ArrayList<>();
		for (var entry : QuestTable.get().snapshot().entrySet()) {
			QuestState state = state(player);
			QuestProgress progress = state.progress(entry.getKey());
			String status;
			if (progress == null || progress.acceptedGameTime() <= 0) {
				status = "可接取";
			} else if (progress.completed()) {
				status = "已完成";
			} else if (progress.claimed()) {
				status = "已领取";
			} else if (allDone(entry.getValue(), progress)) {
				status = "可交付";
			} else {
				status = "进行中";
			}
			lines.add(entry.getKey() + " [" + entry.getValue().kind().getSerializedName() + "] "
					+ entry.getValue().title() + " — " + status + " — "
					+ describe(entry.getValue(), progress));
		}
		return lines;
	}
}
