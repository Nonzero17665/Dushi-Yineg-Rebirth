package com.dushiyineng.core;

import com.dushiyineng.Dushiyineng;
import com.dushiyineng.net.DshNetworking;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import java.util.List;
import java.util.Map;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import org.jetbrains.annotations.Nullable;

/**
 * 能力开发的唯一服务端入口。客户端只发“学哪个节点/重置”的意图，所有条件在这里重算。
 *
 * <p>开发点来源：觉醒 2 点、评定升级 D2/C2/B3/A3/S4、首次练满一个技能 +1（最多 4 次）。
 * 旧存档：已学技能对应的节点全部保留，并按当前评定补发全部 DP，不会回退玩家已有技能。
 */
public final class DevelopmentService {
	public static final int INITIAL_DP = 3;
	public static final int MAX_MASTERY_BONUS = 4;
	/** 能力开发机：每 4800 IF 研究进度可提取 1 DP；每个角色最多 6 点，避免电力被无限刷成开发点。 */
	public static final long RESEARCH_COST = 4800L;
	public static final int LAB_DP_CAP = 6;
	public static final long RESPEC_COOLDOWN_TICKS = 2400L;
	private static final Gson GSON = new GsonBuilder().disableHtmlEscaping().create();

	public enum Result {
		OK,
		NOT_READY,
		UNKNOWN_NODE,
		ALREADY_LEARNED,
		LEVEL_TOO_LOW,
		MISSING_REQUIREMENT,
		CHOICE_TAKEN,
		NO_DP,
		TOO_SOON
	}

	private DevelopmentService() {
	}

	public static DevelopmentState of(LivingEntity entity) {
		return entity.getAttachedOrCreate(DshAttachments.DEVELOPMENT);
	}

	/** 旧存档迁移或新角色初始化。可重复调用。 */
	public static DevelopmentState ensureInitialized(ServerPlayer player) {
		DevelopmentState state = of(player);
		AbilityState ability = player.getAttachedOrCreate(DshAttachments.ABILITY);
		if (!ability.isAwakened()) {
			return state;
		}
		if (state.initialized()) {
			return state;
		}
		DevelopmentTree.Tree tree = DevelopmentTree.forAbility(ability.abilityId());
		LoadoutState loadout = LoadoutService.of(player);
		state.setInitialized(true);
		state.setDp(INITIAL_DP + DevelopmentTree.rewardsThrough(ability.grade()));
		state.setSpent(0);
		for (DevelopmentTree.Node node : tree.nodes()) {
			if (!node.isActive() || node.skill().isEmpty()) {
				continue;
			}
			ResourceLocation skill = ResourceLocation.tryParse(node.skill());
			if (skill == null || SkillTable.get().get(skill) == null) {
				continue;
			}
			if (node.free() || loadout.knows(skill)) {
				state.grantLegacy(node.id());
				if (node.free()) {
					loadout.learn(skill);
				}
			}
		}
		// 旧存档里已经拥有、但不在当前树里的技能也保留；这里不剥夺任何已学内容。
		Dushiyineng.LOGGER.info("[development] {} 迁移：{} 节点，dp={}",
				player.getGameProfile().getName(), state.learned().size(), state.dp());
		return state;
	}

	public static void onJoin(ServerPlayer player) {
		AbilityState ability = player.getAttachedOrCreate(DshAttachments.ABILITY);
		if (!ability.isAwakened()) {
			clearClient(player);
			return;
		}
		ensureInitialized(player);
		repairMissingSkills(player, ability, of(player));
		sync(player);
	}

	/**
	 * 已点亮节点 → 技能 的一致性修复。
	 *
	 * <p>正常路径下 {@link #learn} 会同时写 {@code DevelopmentState.learned} 与
	 * {@code LoadoutState.known}；但旧存档 / 中途异常可能留下「节点已亮、技能没进 known」的残局，
	 * 玩家看到的就是「光点加了却没拿到对应的异能」。这里按已学节点把缺失技能补回 known，
	 * 不动 DP、不重复扣费，也不移除任何已有技能。
	 *
	 * @return 补回的技能数量
	 */
	public static int repairMissingSkills(ServerPlayer player, AbilityState ability, DevelopmentState state) {
		if (!ability.isAwakened()) {
			return 0;
		}
		LoadoutState loadout = LoadoutService.of(player);
		DevelopmentTree.Tree tree = DevelopmentTree.forAbility(ability.abilityId());
		int restored = 0;
		for (DevelopmentTree.Node node : tree.nodes()) {
			if (!node.isActive() || node.skill().isEmpty() || !state.knows(node.id())) {
				continue;
			}
			ResourceLocation skill = ResourceLocation.tryParse(node.skill());
			if (skill != null && SkillTable.get().get(skill) != null && loadout.learn(skill)) {
				restored++;
			}
		}
		if (restored > 0) {
			Dushiyineng.LOGGER.info("[development] {} 修复 {} 个已点亮节点缺失的技能",
					player.getGameProfile().getName(), restored);
			// 修复后立刻把 known/slots 推给客户端，避免“服务端知道、技能页看不见”。
			LoadoutService.sync(player);
		}
		return restored;
	}

	/** 觉醒成功：发放初始 DP，免费起始技能节点自动点亮。 */
	public static void onAwaken(ServerPlayer player) {
		DevelopmentState state = of(player);
		state.setInitialized(true);
		state.setDp(Math.max(INITIAL_DP, state.dp()));
		state.setSpent(0);
		for (String id : List.copyOf(state.learned())) {
			state.forget(id);
		}
		AbilityState ability = player.getAttachedOrCreate(DshAttachments.ABILITY);
		DevelopmentTree.Tree tree = DevelopmentTree.forAbility(ability.abilityId());
		LoadoutState loadout = LoadoutService.of(player);
		for (DevelopmentTree.Node node : tree.nodes()) {
			if (node.isActive() && node.free() && !node.skill().isEmpty()) {
				state.grantLegacy(node.id());
				ResourceLocation skill = ResourceLocation.tryParse(node.skill());
				if (skill != null && SkillTable.get().get(skill) != null) {
					loadout.learn(skill);
				}
			}
		}
		sync(player);
	}

	/** 评定升级时补 DP。旧玩家从旧等级迁移后同样适用。 */
	public static void grantGradeRewards(ServerPlayer player, int beforeGrade, int afterGrade) {
		if (afterGrade <= beforeGrade) {
			return;
		}
		DevelopmentState state = ensureInitialized(player);
		int reward = 0;
		for (int grade = beforeGrade + 1; grade <= afterGrade; grade++) {
			reward += DevelopmentTree.gradeReward(grade);
		}
		if (reward > 0) {
			state.addDp(reward);
			Dushiyineng.LOGGER.info("[development] {} 评定升至 {}，获得 {} DP",
					player.getGameProfile().getName(), afterGrade, reward);
			sync(player);
		}
	}

	/** 技能掌握度练满时发一次奖励；最多 4 次。 */
	public static void onMasteryGain(ServerPlayer player, ResourceLocation skillId) {
		AbilityState ability = player.getAttachedOrCreate(DshAttachments.ABILITY);
		if (!ability.isAwakened() || ability.masteryOf(skillId) < AbilityState.MASTERY_MAX) {
			return;
		}
		DevelopmentState state = ensureInitialized(player);
		if (state.awardMastery(skillId.toString())) {
			state.addDp(1);
			sync(player);
		}
	}

	public static Result learn(ServerPlayer player, String nodeId) {
		AbilityState ability = player.getAttachedOrCreate(DshAttachments.ABILITY);
		if (!ability.isAwakened()) {
			return Result.NOT_READY;
		}
		DevelopmentState state = ensureInitialized(player);
		DevelopmentTree.Tree tree = DevelopmentTree.forAbility(ability.abilityId());
		DevelopmentTree.Node node = tree.node(nodeId);
		if (node == null) {
			return Result.UNKNOWN_NODE;
		}
		if (state.knows(nodeId)) {
			return Result.ALREADY_LEARNED;
		}
		if (node.tier() > ability.grade()) {
			return Result.LEVEL_TOO_LOW;
		}
		for (String requirement : node.requires()) {
			if (!state.knows(requirement)) {
				return Result.MISSING_REQUIREMENT;
			}
		}
		if (node.group() != null) {
			for (DevelopmentTree.Node other : tree.nodes()) {
				if (node.group().equals(other.group()) && !other.id().equals(node.id()) && state.knows(other.id())) {
					return Result.CHOICE_TAKEN;
				}
			}
		}
		int cost = node.free() ? 0 : node.cost();
		if (state.dp() < cost) {
			return Result.NO_DP;
		}
		ResourceLocation skill = node.isActive() && !node.skill().isEmpty()
				? ResourceLocation.tryParse(node.skill()) : null;
		if (node.isActive() && (skill == null || SkillTable.get().get(skill) == null)) {
			return Result.UNKNOWN_NODE;
		}
		state.setDp(state.dp() - cost);
		state.setSpent(state.spent() + cost);
		state.learn(nodeId);
		if (skill != null) {
			LoadoutState loadout = LoadoutService.of(player);
			loadout.learn(skill);
			boolean equipped = false;
			for (int i = 0; i < LoadoutState.SLOTS; i++) {
				if (skill.equals(loadout.slot(i))) {
					equipped = true;
					break;
				}
			}
			if (!equipped) {
				for (int i = 0; i < LoadoutState.SLOTS; i++) {
					if (loadout.slot(i) == null) {
						loadout.put(i, skill);
						break;
					}
				}
			}
		}
		apply(player);
		sync(player);
		LoadoutService.sync(player);
		return Result.OK;
	}

	/** 重置：返还全部已花 DP，保留免费起始技能与全部掌握度；收费冷却防止副本内换 build。 */
	public static Result respec(ServerPlayer player) {
		AbilityState ability = player.getAttachedOrCreate(DshAttachments.ABILITY);
		if (!ability.isAwakened()) {
			return Result.NOT_READY;
		}
		DevelopmentState state = ensureInitialized(player);
		long now = player.level().getGameTime();
		if (state.lastRespecAt() > 0L && now < state.lastRespecAt() + RESPEC_COOLDOWN_TICKS) {
			return Result.TOO_SOON;
		}
		DevelopmentTree.Tree tree = DevelopmentTree.forAbility(ability.abilityId());
		LoadoutState loadout = LoadoutService.of(player);
		int refund = 0;
		for (String id : List.copyOf(state.learned())) {
			DevelopmentTree.Node node = tree.node(id);
			if (node == null) {
				continue;
			}
			// 通用素养是跨能力共享的长期训练，重置专精时不退、不清。
			if (node.isCommon()) {
				continue;
			}
			state.forget(id);
			if (!node.free()) {
				refund += node.cost();
			}
			if (node.isActive() && !node.free() && !node.skill().isEmpty()) {
				ResourceLocation skill = ResourceLocation.tryParse(node.skill());
				if (skill != null && !basicSkill(skill)) {
					loadout.forget(skill);
				}
			}
		}
		for (DevelopmentTree.Node node : tree.nodes()) {
			if (node.isActive() && node.free() && !node.skill().isEmpty()) {
				state.grantLegacy(node.id());
				ResourceLocation skill = ResourceLocation.tryParse(node.skill());
				if (skill != null && SkillTable.get().get(skill) != null) {
					loadout.learn(skill);
				}
			}
		}
		int keptSpent = 0;
		for (String id : state.learned()) {
			DevelopmentTree.Node node = tree.node(id);
			if (node != null && node.isCommon() && !node.free()) {
				keptSpent += node.cost();
			}
		}
		state.setDp(state.dp() + refund);
		state.setSpent(keptSpent);
		state.setLastRespecAt(now);
		state.setRespecCount(state.respecCount() + 1);
		apply(player);
		sync(player);
		LoadoutService.sync(player);
		return Result.OK;
	}

	private static boolean basicSkill(ResourceLocation skill) {
		return skill.equals(SkillIds.BASIC_STRIKE) || skill.equals(SkillIds.HEAVY_STRIKE)
				|| skill.equals(SkillIds.COMBO) || skill.equals(SkillIds.FLIP);
	}

	/** 节点变化后统一刷新阶段属性、回能/生命上限与面板。 */
	public static void apply(ServerPlayer player) {
		StageStats.apply(player, false);
		DshNetworking.sendProfile(player);
	}

	// ------------------------------------------------------------------
	// 被动修正查询：可被战斗/能量公式安全调用。
	// ------------------------------------------------------------------

	public static float modifier(LivingEntity entity, String type) {
		if (!(entity instanceof ServerPlayer player)) {
			return 0.0F;
		}
		DevelopmentState state = ensureInitialized(player);
		AbilityState ability = player.getAttachedOrCreate(DshAttachments.ABILITY);
		if (!ability.isAwakened()) {
			return 0.0F;
		}
		float sum = 0.0F;
		DevelopmentTree.Tree tree = DevelopmentTree.forAbility(ability.abilityId());
		for (DevelopmentTree.Node node : tree.nodes()) {
			if (node.modifiers().isEmpty() || !state.knows(node.id())) {
				continue;
			}
			for (DevelopmentTree.Modifier modifier : node.modifiers()) {
				if (modifier.type().equals(type)) {
					sum += modifier.value();
				}
			}
		}
		return sum;
	}

	/** 技能掌握等级 0～4：每 25 掌握度一档。 */
	public static int masteryRank(LivingEntity entity, @Nullable ResourceLocation skillId) {
		if (!(entity instanceof ServerPlayer player) || skillId == null) {
			return 0;
		}
		AbilityState ability = player.getAttachedOrCreate(DshAttachments.ABILITY);
		double mastery = ability.masteryOf(skillId);
		return Math.max(0, Math.min(4, (int) Math.floor(mastery / 25.0D)));
	}

	public static double damageMultiplier(LivingEntity caster) {
		if (!(caster instanceof ServerPlayer player)) {
			return 1.0D;
		}
		ResourceLocation active = LoadoutService.of(player).activeSkill();
		double value = 1.0D + modifier(player, "damage") + masteryRank(player, active) * 0.02D;
		return Math.max(0.50D, Math.min(2.50D, value));
	}

	public static double costMultiplier(LivingEntity caster) {
		if (!(caster instanceof ServerPlayer player)) {
			return 1.0D;
		}
		ResourceLocation active = LoadoutService.of(player).activeSkill();
		double value = 1.0D + modifier(player, "cost") - masteryRank(player, active) * 0.02D;
		return Math.max(0.35D, Math.min(2.0D, value));
	}

	public static double cooldownMultiplier(LivingEntity caster, @Nullable ResourceLocation skillId) {
		double value = 1.0D + modifier(caster, "cooldown") - masteryRank(caster, skillId) * 0.02D;
		return Math.max(0.35D, Math.min(2.0D, value));
	}

	public static float maxHealthMultiplier(ServerPlayer player) {
		return 1.0F + modifier(player, "max_health");
	}

	public static float maxEnergyMultiplier(ServerPlayer player) {
		return 1.0F + modifier(player, "max_energy");
	}

	public static float regenMultiplier(ServerPlayer player) {
		return 1.0F + modifier(player, "regen");
	}

	public static float masteryGainMultiplier(ServerPlayer player) {
		return Math.max(0.5F, 1.0F + modifier(player, "mastery_gain"));
	}

	// ------------------------------------------------------------------
	// 网络快照
	// ------------------------------------------------------------------

	public static void sync(ServerPlayer player) {
		DshNetworking.sendDevelopment(player, snapshotJson(player));
	}

	public static void clearClient(ServerPlayer player) {
		DshNetworking.sendDevelopment(player, GSON.toJson(emptySnapshot()));
	}

	private static JsonObject emptySnapshot() {
		JsonObject root = new JsonObject();
		root.addProperty("abilityId", "");
		root.addProperty("grade", 0);
		root.addProperty("dp", 0);
		root.addProperty("spent", 0);
		root.addProperty("respecReadyIn", 0);
		root.add("nodes", new JsonArray());
		root.add("mastery", new JsonObject());
		return root;
	}

	public static String snapshotJson(ServerPlayer player) {
		AbilityState ability = player.getAttachedOrCreate(DshAttachments.ABILITY);
		if (!ability.isAwakened()) {
			return GSON.toJson(emptySnapshot());
		}
		DevelopmentState state = ensureInitialized(player);
		DevelopmentTree.Tree tree = DevelopmentTree.forAbility(ability.abilityId());
		JsonObject root = new JsonObject();
		root.addProperty("abilityId", ability.abilityId().toString());
		root.addProperty("grade", ability.grade());
		root.addProperty("dp", state.dp());
		root.addProperty("spent", state.spent());
		long now = player.level().getGameTime();
		long readyIn = state.lastRespecAt() <= 0L ? 0L
				: Math.max(0L, state.lastRespecAt() + RESPEC_COOLDOWN_TICKS - now);
		root.addProperty("respecReadyIn", readyIn);
		root.addProperty("respecReadyAt", state.lastRespecAt() <= 0L ? 0L
				: state.lastRespecAt() + RESPEC_COOLDOWN_TICKS);
		JsonArray nodes = new JsonArray();
		for (DevelopmentTree.Node node : tree.nodes()) {
			JsonObject out = new JsonObject();
			out.addProperty("id", node.id());
			out.addProperty("kind", node.kind());
			out.addProperty("skill", node.skill());
			out.addProperty("name", node.name());
			out.addProperty("desc", node.desc());
			out.addProperty("tier", node.tier());
			out.addProperty("x", node.x());
			out.addProperty("y", node.y());
			out.addProperty("cost", node.cost());
			out.addProperty("free", node.free());
			out.addProperty("group", node.group() == null ? "" : node.group());
			out.addProperty("learned", state.knows(node.id()));
			out.addProperty("page", node.page());
			JsonArray requires = new JsonArray();
			for (String requirement : node.requires()) {
				requires.add(requirement);
			}
			out.add("requires", requires);
			nodes.add(out);
		}
		root.add("nodes", nodes);
		JsonObject mastery = new JsonObject();
		for (Dropdown skill : activeSkills(tree)) {
			mastery.addProperty(skill.id(), ability.masteryOf(ResourceLocation.tryParse(skill.id())));
		}
		root.add("mastery", mastery);
		return GSON.toJson(root);
	}

	private record Dropdown(String id) {
	}

	private static List<Dropdown> activeSkills(DevelopmentTree.Tree tree) {
		return tree.nodes().stream().filter(DevelopmentTree.Node::isActive)
				.map(DevelopmentTree.Node::skill).filter(s -> !s.isEmpty()).distinct()
				.map(Dropdown::new).toList();
	}

	/** 调试/自测用。 */
	public static void debugGrantDp(ServerPlayer player, int amount) {
		DevelopmentState state = ensureInitialized(player);
		state.addDp(amount);
		sync(player);
	}

	public static int labDpCount(ServerPlayer player) {
		return ensureInitialized(player).labDpCount();
	}

	/**
	 * 从能力开发机提取研究进度对应的 DP。
	 *
	 * @param availableResearch 开发机当前累计的研究点（IF）
	 * @return 本次实际发放并消耗的 DP 数
	 */
	public static int claimLabDp(ServerPlayer player, long availableResearch) {
		if (!player.getAttachedOrCreate(DshAttachments.ABILITY).isAwakened()) {
			return 0;
		}
		DevelopmentState state = ensureInitialized(player);
		int remaining = Math.max(0, LAB_DP_CAP - state.labDpCount());
		int affordable = (int) Math.min(Integer.MAX_VALUE, Math.max(0L, availableResearch) / RESEARCH_COST);
		int granted = Math.min(remaining, affordable);
		if (granted <= 0) {
			return 0;
		}
		state.addDp(granted);
		state.setLabDpCount(state.labDpCount() + granted);
		sync(player);
		return granted;
	}
}
