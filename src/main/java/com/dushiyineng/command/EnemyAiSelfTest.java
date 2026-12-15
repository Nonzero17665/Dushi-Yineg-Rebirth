package com.dushiyineng.command;

import com.dushiyineng.Dushiyineng;
import com.dushiyineng.combat.CombatState;
import com.dushiyineng.combat.EnergyPool;
import com.dushiyineng.combat.SkillCaster;
import com.dushiyineng.combat.SkillType;
import com.dushiyineng.core.DshAttachments;
import com.dushiyineng.core.SkillTable;
import com.dushiyineng.npc.ai.NpcTargetRules;
import com.dushiyineng.npc.ai.NpcTargetWatcher;
import com.dushiyineng.npc.enemy.DshHostileNpcEntity;
import com.dushiyineng.npc.enemy.EnemyCombatBrain;
import com.dushiyineng.npc.enemy.EnemyDefinition;
import com.dushiyineng.npc.enemy.EnemyService;
import com.dushiyineng.npc.enemy.EnemySkillGoal;
import com.dushiyineng.npc.enemy.EnemyTable;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.ArrayList;
import java.util.Comparator;
import net.minecraft.resources.ResourceLocation;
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
			Dushiyineng.LOGGER.info("[ai-test] {} {} energy={} regen={}/s interval={} | {}",
					entry.getKey().getPath(), definition.rank().getSerializedName(),
					fmt(definition.scaledEnergy()),
					fmt(EnemyCombatBrain.energyRegenPerSecond(definition)), definition.skillInterval(), bands);
		}
		errors += liveRangeTest(level, origin);
		Dushiyineng.LOGGER.info("[ai-test] 错误数={}", errors);
		return errors;
	}

	private static int liveRangeTest(ServerLevel level, Vec3 origin) {
		ResourceLocation id = ResourceLocation.fromNamespaceAndPath(Dushiyineng.MOD_ID, "electric_d");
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

	private static String fmt(double value) {
		return String.format(Locale.ROOT, "%.1f", value);
	}
}
