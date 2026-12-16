package com.dushiyineng.command;

import com.dushiyineng.Dushiyineng;
import com.dushiyineng.combat.CombatState;
import com.dushiyineng.combat.DodgeState;
import com.dushiyineng.combat.EnergyPool;
import com.dushiyineng.combat.GuardController;
import com.dushiyineng.combat.SkillCaster;
import com.dushiyineng.combat.SkillType;
import com.dushiyineng.core.DshAttachments;
import com.dushiyineng.core.SkillTable;
import com.dushiyineng.npc.ai.NpcTargetRules;
import com.dushiyineng.npc.ai.NpcTargetWatcher;
import com.dushiyineng.npc.enemy.DshHostileNpcEntity;
import com.dushiyineng.npc.enemy.EnemyCombatBrain;
import com.dushiyineng.npc.enemy.EnemyDefenseGoal;
import com.dushiyineng.npc.enemy.EnemyDefinition;
import com.dushiyineng.npc.enemy.EnemyService;
import com.dushiyineng.npc.enemy.EnemySkillGoal;
import com.dushiyineng.npc.enemy.EnemySpacingGoal;
import com.dushiyineng.npc.enemy.EnemyTable;
import com.dushiyineng.npc.enemy.EnemyThreat;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.ArrayList;
import java.util.Comparator;
import net.minecraft.commands.arguments.EntityAnchorArgument;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.phys.Vec3;

/**
 * AI 自测：先打印每个敌人在各距离带的可达技能，再用真实实体验证
 * 「12 格不施法、4 格施法且扣费/进入施法态」。
 */
public final class EnemyAiSelfTest {
	private static final double[] BANDS = {4.0D, 6.0D, 9.0D, 12.0D, 18.0D, 24.0D};
	/** 数据报表用的目标半宽（宽 0.6 的标准人形）。 */
	private static final double TEST_TARGET_RADIUS = 0.3D;

	private EnemyAiSelfTest() {
	}

	public static int selftest(ServerLevel level, Vec3 origin) {
		int errors = 0;
		Dushiyineng.LOGGER.info("[ai-test] 候选技能按射程过滤（targetRadius={}）；"
				+ "伤害技能够不到就不施法", TEST_TARGET_RADIUS);
		List<Map.Entry<ResourceLocation, EnemyDefinition>> entries =
				new ArrayList<>(EnemyTable.get().snapshot().entrySet());
		entries.sort(Comparator
				.comparingInt((Map.Entry<ResourceLocation, EnemyDefinition> entry) ->
						entry.getValue().rank().ordinal())
				.thenComparing(entry -> entry.getKey().getPath()));
		for (Map.Entry<ResourceLocation, EnemyDefinition> entry : entries) {
			EnemyDefinition definition = entry.getValue();
			StringBuilder bands = new StringBuilder();
			for (int i = 0; i < BANDS.length; i++) {
				if (i > 0) {
					bands.append(" | ");
				}
				double distance = BANDS[i];
				List<ResourceLocation> candidates = EnemyCombatBrain.reachableSkills(
						definition, distance, TEST_TARGET_RADIUS);
				bands.append(fmt(distance)).append("格:");
				if (candidates.isEmpty()) {
					bands.append("无");
				} else {
					for (int j = 0; j < candidates.size(); j++) {
						if (j > 0) {
							bands.append(',');
						}
						bands.append(candidates.get(j).getPath());
					}
				}
			}
			Dushiyineng.LOGGER.info(
					"[ai-test] {} {} energy={} regen={}/s interval={} pref={} guard={} evade={} weights={} | {}",
					entry.getKey().getPath(), definition.rank().getSerializedName(),
					fmt(definition.scaledEnergy()),
					fmt(EnemyCombatBrain.energyRegenPerSecond(definition)), definition.skillInterval(),
					fmt(definition.ai().preferredDistance()), definition.ai().guard(), definition.ai().evade(),
					definition.ai().skillWeights().size(), bands);
		}
		errors += conditionTest();
		errors += threatScoreTest();
		// 实体类测试放到高空：地面的建筑/树冠会挡住视线，而那与 AI 行为无关。
		// 同一高度带内高度一致、无任何方块，测试结果与场地无关。
		Vec3 sky = new Vec3(origin.x, level.getMaxBuildHeight() - 32.0D, origin.z);
		errors += hurtReactionTest(level, sky);
		errors += spacingTest();
		errors += liveRangeTest(level, sky);
		errors += defenseTest(level, sky);
		Dushiyineng.LOGGER.info("[ai-test] 错误数={}", errors);
		return errors;
	}

	private static int liveRangeTest(ServerLevel level, Vec3 origin) {
		ResourceLocation id = id("electric_d");
		EnemyDefinition definition = EnemyTable.get().get(id);
		if (definition == null) {
			Dushiyineng.LOGGER.error("[ai-test] 找不到测试敌人：{}", id);
			return 1;
		}
		double y = Math.min(level.getMaxBuildHeight() - 16.0D, origin.y + 24.0D);
		Vec3 enemyPos = new Vec3(origin.x, y, origin.z);
		DshHostileNpcEntity enemy = EnemyService.spawn(level, id, enemyPos, 0.0F);
		if (enemy == null) {
			Dushiyineng.LOGGER.error("[ai-test] 测试敌人生成失败");
			return 1;
		}
		Mob target = EntityType.ZOMBIE.create(level);
		if (target == null) {
			enemy.discard();
			Dushiyineng.LOGGER.error("[ai-test] 测试目标生成失败");
			return 1;
		}
		enemy.setNoAi(true);
		target.setNoAi(true);
		target.setPersistenceRequired();
		target.moveTo(enemyPos.x, enemyPos.y + 12.0D, enemyPos.z, 0.0F, 0.0F);
		level.addFreshEntity(target);
		enemy.setTarget(target);

		EnemySkillGoal goal = new EnemySkillGoal(enemy);
		boolean farLos = enemy.hasLineOfSight(target);
		boolean farCan = farLos && goal.canUse();

		target.moveTo(enemyPos.x, enemyPos.y + 4.0D, enemyPos.z, 0.0F, 0.0F);
		boolean nearLos = enemy.hasLineOfSight(target);
		double nearDistance = EnemyCombatBrain.eyeDistance(enemy, target);
		double nearRadius = EnemyCombatBrain.targetRadius(target);
		List<ResourceLocation> nearCandidates = EnemyCombatBrain.reachableSkills(
				definition, nearDistance, nearRadius);
		boolean nearCan = nearLos && goal.canUse();

		EnergyPool energy = enemy.getAttachedOrCreate(DshAttachments.ENERGY);
		float energyBefore = energy.current();
		if (nearCan) {
			goal.start();
		}
		boolean casting = SkillCaster.isCasting(enemy);
		CombatState state = enemy.getAttached(DshAttachments.COMBAT);
		ResourceLocation cast = state == null ? null : state.skillId();
		SkillType castType = cast == null ? null : SkillTable.get().get(cast);
		float energyAfter = energy.current();
		boolean holdsGoal = nearCan && goal.canContinueToUse();
		boolean hasCastFlags = goal.getFlags().contains(Goal.Flag.MOVE)
				&& goal.getFlags().contains(Goal.Flag.LOOK);
		boolean pickedReachable = cast != null && nearCandidates.contains(cast);
		boolean spent = energyAfter < energyBefore && castType != null;
		NpcTargetWatcher watcher = new NpcTargetWatcher();
		watcher.tick(enemy);
		boolean keptTarget = enemy.getTarget() == target;

		if (casting) {
			SkillCaster.interrupt(level, enemy);
		}
		target.moveTo(enemyPos.x + NpcTargetRules.LOSE_DISTANCE + 1.0D, enemyPos.y + 4.0D,
				enemyPos.z, 0.0F, 0.0F);
		watcher.tick(enemy);
		boolean clearedFar = enemy.getTarget() == null;
		boolean pass = farLos && !farCan && nearLos && nearCan && casting && holdsGoal && hasCastFlags
				&& pickedReachable && spent && keptTarget && clearedFar;

		Dushiyineng.LOGGER.info(
				"[ai-test] 12格 canUse={}(LOS={}) | 4格 canUse={}(LOS={}) candidates={} 施法={} 技能={} 耗能={} 保持Goal={} 占用Move/Look={} 近距目标保留={} 超距清除={} | {}",
				farCan, farLos, nearCan, nearLos, nearCandidates.size(), casting,
				cast == null ? "无" : cast.getPath(), energyBefore - energyAfter, holdsGoal, hasCastFlags,
				keptTarget, clearedFar,
				pass ? "通过" : "失败");
		enemy.discard();
		target.discard();
		return pass ? 0 : 1;
	}

	private static int defenseTest(ServerLevel level, Vec3 origin) {
		double y = Math.min(level.getMaxBuildHeight() - 20.0D, origin.y + 28.0D);
		Vec3 attackerPos = new Vec3(origin.x, y, origin.z);
		Mob attacker = EntityType.ZOMBIE.create(level);
		if (attacker == null) {
			Dushiyineng.LOGGER.error("[ai-test] 防御测试攻击者生成失败");
			return 1;
		}
		attacker.setNoAi(true);
		attacker.setPersistenceRequired();
		attacker.moveTo(attackerPos.x, attackerPos.y, attackerPos.z, 0.0F, 0.0F);
		level.addFreshEntity(attacker);
		boolean cast = SkillCaster.cast(level, attacker, id("electric_arc"));
		if (!cast) {
			attacker.discard();
			Dushiyineng.LOGGER.error("[ai-test] 防御测试：僵尸起手失败");
			return 1;
		}
		boolean guardOk = guardCase(level, attacker, attackerPos.add(0.0D, 4.0D, 0.0D));
		boolean evadeOk = evadeCase(level, attacker, attackerPos.add(0.0D, 4.0D, 0.0D),
				"shadow_a", "shadow_step", true, "闪避");
		boolean motionOk = evadeCase(level, attacker, attackerPos.add(0.0D, 4.0D, 0.0D),
				"gale_c", "gale_step", false, "位移闪避");
		boolean spacingOk = spacingGoalCase(level, attacker, attackerPos.add(0.0D, 4.0D, 0.0D));
		if (SkillCaster.isCasting(attacker)) {
			SkillCaster.interrupt(level, attacker);
		}
		attacker.discard();
		return guardOk && evadeOk && motionOk && spacingOk ? 0 : 1;
	}

	private static boolean spacingGoalCase(ServerLevel level, Mob target, Vec3 pos) {
		DshHostileNpcEntity ranged = EnemyService.spawn(level, id("spatial_s"), pos, 0.0F);
		if (ranged == null) {
			Dushiyineng.LOGGER.error("[ai-test] 走位测试：目标生成失败");
			return false;
		}
		ranged.setNoAi(true);
		ranged.setTarget(target);
		EnemySpacingGoal goal = new EnemySpacingGoal(ranged);
		boolean canUse = goal.canUse();
		goal.start();
		goal.tick();
		boolean holds = goal.canContinueToUse();
		goal.stop();
		boolean pass = canUse && holds && !SkillCaster.isCasting(ranged);
		Dushiyineng.LOGGER.info("[ai-test] 走位Goal canUse={} tick=ok 保持={} | {}",
				canUse, holds, pass ? "通过" : "失败");
		ranged.discard();
		return pass;
	}

	private static boolean guardCase(ServerLevel level, Mob attacker, Vec3 pos) {
		DshHostileNpcEntity guard = EnemyService.spawn(level, id("gravity_b"), pos, 0.0F);
		if (guard == null) {
			Dushiyineng.LOGGER.error("[ai-test] 防御测试：guard 目标生成失败");
			return false;
		}
		guard.setNoAi(true);
		guard.setTarget(attacker);
		attacker.lookAt(EntityAnchorArgument.Anchor.EYES, guard.getEyePosition());
		EnemyDefenseGoal goal = new EnemyDefenseGoal(guard);
		boolean canUse = goal.canUse();
		if (canUse) {
			goal.start();
		}
		EnergyPool energy = guard.getAttachedOrCreate(DshAttachments.ENERGY);
		float before = energy.current();
		boolean guarding = GuardController.isGuarding(guard);
		float reduced = GuardController.modifyIncoming(guard,
				level.damageSources().mobAttack(attacker), 10.0F);
		float after = energy.current();
		boolean normalGuard = Math.abs(reduced - 4.0F) < 0.01F;
		boolean spent = after < before;
		boolean holds = canUse && goal.canContinueToUse();
		goal.stop();
		boolean stopped = !GuardController.isGuarding(guard);
		boolean pass = canUse && guarding && normalGuard && spent && holds && stopped;
		Dushiyineng.LOGGER.info(
				"[ai-test] 防御 canUse={} guarding={} 受伤10→{} 耗能={} 保持Goal={} 已松手={} | {}",
				canUse, guarding, reduced, before - after, holds, stopped, pass ? "通过" : "失败");
		guard.discard();
		return pass;
	}

	private static boolean evadeCase(ServerLevel level, Mob attacker, Vec3 pos,
			String enemyPath, String expectedSkillPath, boolean requireIframe, String label) {
		DshHostileNpcEntity evade = EnemyService.spawn(level, id(enemyPath), pos, 0.0F);
		if (evade == null) {
			Dushiyineng.LOGGER.error("[ai-test] {}：目标 {} 生成失败", label, enemyPath);
			return false;
		}
		evade.setNoAi(true);
		evade.setTarget(attacker);
		attacker.lookAt(EntityAnchorArgument.Anchor.EYES, evade.getEyePosition());
		EnemyDefenseGoal goal = new EnemyDefenseGoal(evade);
		boolean canUse = goal.canUse();
		if (canUse) {
			goal.start();
		}
		boolean casting = SkillCaster.isCasting(evade);
		CombatState state = evade.getAttached(DshAttachments.COMBAT);
		ResourceLocation cast = state == null ? null : state.skillId();
		SkillType castType = cast == null ? null : SkillTable.get().get(cast);
		boolean iframe = DodgeState.isDodging(evade);
		boolean holds = canUse && goal.canContinueToUse();
		boolean expectedSkill = cast != null && expectedSkillPath.equals(cast.getPath());
		boolean defenseShape = castType != null && (requireIframe
				? castType.iframeTicks() > 0
				: castType.motion().active() && castType.damage() <= 0.0D);
		boolean pass = canUse && casting && expectedSkill && defenseShape && holds
				&& (!requireIframe || iframe);
		Dushiyineng.LOGGER.info(
				"[ai-test] {} canUse={} 施法={} 技能={} 预期={} iframe={} 保持Goal={} | {}",
				label, canUse, casting, cast == null ? "无" : cast.getPath(), expectedSkillPath,
				iframe, holds,
				pass ? "通过" : "失败");
		goal.stop();
		if (casting) {
			SkillCaster.interrupt(level, evade);
		}
		evade.discard();
		return pass;
	}

	private static String fmt(double value) {
		return String.format(Locale.ROOT, "%.1f", value);
	}

	private static int conditionTest() {
		int errors = 0;
		// 影刃：night_cloak 只在血量 ≤45% 且 5 格以上放；shadow_bind 要 3 格以上。
		EnemyDefinition shadow = EnemyTable.get().get(id("shadow_a"));
		if (shadow == null) {
			Dushiyineng.LOGGER.error("[ai-test] 条件测试找不到 shadow_a");
			return 1;
		}
		RandomSource random = RandomSource.create(7L);
		List<ResourceLocation> candidates = new java.util.ArrayList<>(shadow.skills());
		List<ResourceLocation> healthy = EnemyCombatBrain.filterByConditions(
				shadow, 1.0D, 4.0D, candidates, random);
		boolean cloakBlocked = !healthy.contains(id("night_cloak"));
		boolean bindAllowed = healthy.contains(id("shadow_bind"));
		List<ResourceLocation> lowHpFar = EnemyCombatBrain.filterByConditions(
				shadow, 0.3D, 6.0D, candidates, random);
		boolean cloakAllowed = lowHpFar.contains(id("night_cloak"));
		List<ResourceLocation> lowHpClose = EnemyCombatBrain.filterByConditions(
				shadow, 0.3D, 3.5D, candidates, random);
		boolean bindAllowedClose = lowHpClose.contains(id("shadow_bind"));

		// 重力暴徒：brute_quake 血量 ≤60% 且 70% 概率；抽 400 次看命中率。
		EnemyDefinition gravity = EnemyTable.get().get(id("gravity_b"));
		int allowed = 0;
		if (gravity != null) {
			for (int i = 0; i < 400; i++) {
				if (EnemyCombatBrain.filterByConditions(gravity, 0.5D, 5.0D,
						List.of(id("brute_quake")), random).contains(id("brute_quake"))) {
					allowed++;
				}
			}
		}
		double rate = allowed / 400.0D;
		boolean chanceOk = Math.abs(rate - 0.7D) <= 0.08D;
		boolean pass = cloakBlocked && bindAllowed && cloakAllowed && bindAllowedClose && chanceOk;
		Dushiyineng.LOGGER.info(
				"[ai-test] 条件 满血屏蔽隐身={} 3格上放束缚={} 低血6格放隐身={} 3.5格放束缚={} 概率={} | {}",
				cloakBlocked, bindAllowed, cloakAllowed, bindAllowedClose,
				String.format(java.util.Locale.ROOT, "%.3f", rate), pass ? "通过" : "失败");
		return pass ? 0 : 1;
	}

	private static int threatScoreTest() {
		double near = EnemyThreat.score(40.0D, 1, 3.0D);
		double far = EnemyThreat.score(20.0D, 4, 6.0D);
		double slowNear = EnemyThreat.score(40.0D, 4, 3.0D);
		boolean zero = EnemyThreat.score(0.0D, 1, 3.0D) == 0.0D;
		boolean ordered = near > slowNear && slowNear > far;
		boolean pass = ordered && zero;
		Dushiyineng.LOGGER.info("[ai-test] 威胁分 近/快={} 近/慢={} 远/快={} 零伤={} | {}",
				String.format(java.util.Locale.ROOT, "%.3f", near),
				String.format(java.util.Locale.ROOT, "%.3f", slowNear),
				String.format(java.util.Locale.ROOT, "%.3f", far), zero,
				pass ? "通过" : "失败");
		return pass ? 0 : 1;
	}

	private static int hurtReactionTest(ServerLevel level, Vec3 origin) {
		double y = Math.min(level.getMaxBuildHeight() - 16.0D, origin.y + 32.0D);
		DshHostileNpcEntity enemy = EnemyService.spawn(level, id("gravity_b"), new Vec3(origin.x, y, origin.z), 0.0F);
		Mob attacker = EntityType.ZOMBIE.create(level);
		if (enemy == null || attacker == null) {
			if (enemy != null) {
				enemy.discard();
			}
			Dushiyineng.LOGGER.error("[ai-test] 受击测试实体生成失败");
			return 1;
		}
		enemy.setNoAi(true);
		attacker.setNoAi(true);
		attacker.moveTo(origin.x + 1.0D, y, origin.z, 0.0F, 0.0F);
		level.addFreshEntity(attacker);
		boolean before = enemy.hurtWithin(10);
		enemy.hurt(level.damageSources().mobAttack(attacker), 4.0F);
		boolean after = enemy.hurtWithin(10);
		boolean pass = !before && after;
		Dushiyineng.LOGGER.info("[ai-test] 受击反应 受伤前={} 受伤后={} | {}",
				before, after, pass ? "通过" : "失败");
		enemy.discard();
		attacker.discard();
		return pass ? 0 : 1;
	}
	private static int spacingTest() {
		int approach = EnemyCombatBrain.spacingDirection(10.0D, 6.0D);
		int retreat = EnemyCombatBrain.spacingDirection(4.0D, 6.0D);
		int hold = EnemyCombatBrain.spacingDirection(6.0D, 6.0D);
		int noPreference = EnemyCombatBrain.spacingDirection(10.0D, 0.0D);
		boolean pass = approach == 1 && retreat == -1 && hold == 0 && noPreference == 0;
		Dushiyineng.LOGGER.info(
				"[ai-test] 走位带 10/6->{} 4/6->{} 6/6->{} 10/0->{} | {}",
				approach, retreat, hold, noPreference, pass ? "通过" : "失败");
		return pass ? 0 : 1;
	}

	private static ResourceLocation id(String path) {
		return ResourceLocation.fromNamespaceAndPath(Dushiyineng.MOD_ID, path);
	}
}
