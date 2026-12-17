package com.dushiyineng.npc.enemy;

import com.dushiyineng.combat.EnergyPool;
import com.dushiyineng.combat.SkillCaster;
import com.dushiyineng.combat.SkillType;
import com.dushiyineng.core.DshAttachments;
import com.dushiyineng.core.SkillTable;
import com.dushiyineng.npc.ai.NpcTargetRules;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.goal.Goal;

/**
 * E～S 敌人的技能 AI。
 *
 * <p>候选先按射程过滤：伤害技能的射程够不到目标时绝不 cast，避免在 8～24 格
 * 白放技能、白扣能量与冷却。真正的命中/伤害/费用仍由 SkillCaster 统一处理；
 * 位移/增益/自身技能（damage <= 0）不做距离过滤。
 *
 * <p>施法期间占用 MOVE/LOOK：技能起手后 Goal 保持运行直到本次施法结束，
 * 期间不追击、不平A，并持续把朝向对准目标；技能结束或被打断后释放近战。
 */
public class EnemySkillGoal extends Goal {
	private final DshHostileNpcEntity enemy;
	private int cooldown;
	private boolean casting;

	public EnemySkillGoal(DshHostileNpcEntity enemy) {
		this.enemy = enemy;
		// 施法期间抢占移动与朝向，让 MeleeAttackGoal 让位
		this.setFlags(EnumSet.of(Goal.Flag.MOVE, Goal.Flag.LOOK));
	}

	@Override
	public boolean canUse() {
		if (SkillCaster.isCasting(this.enemy) || !this.enemy.isAlive()) {
			return false;
		}
		LivingEntity target = this.enemy.getTarget();
		if (target == null || !target.isAlive() || this.enemy.level().isClientSide
				|| !this.enemy.hasLineOfSight(target)) {
			return false;
		}
		if (!NpcTargetRules.isValidTarget(this.enemy, target)) {
			return false;
		}
		EnemyDefinition definition = this.enemy.enemyDefinition();
		if (definition == null || definition.skills().isEmpty()) {
			return false;
		}
		if (this.cooldown > 0) {
			this.cooldown--;
			return false;
		}
		double distanceSqr = this.enemy.distanceToSqr(target);
		// 基础招式收回近战后，旧的「3 格内不施法」会把近战敌人挡在自己射程之外：
		// 只在贴脸（<1.5 格）时让出施法，其余交给 reachableSkills 的射程过滤。
		double keepOut = definition.ai().preferredDistance() > 0.0D ? 0.0D : 1.5D;
		if (distanceSqr <= keepOut * keepOut || distanceSqr > 24.0 * 24.0) {
			return false;
		}
		// 没有能付得起费用的技能就不占着攻击位，让近战继续接近
		return !affordableCandidates(definition, target).isEmpty();
	}

	private List<ResourceLocation> candidates(EnemyDefinition definition, LivingEntity target) {
		double distance = EnemyCombatBrain.eyeDistance(this.enemy, target);
		List<ResourceLocation> reachable = EnemyCombatBrain.reachableSkills(definition, distance,
				EnemyCombatBrain.targetRadius(target));
		double hpRatio = this.enemy.getHealth() / Math.max(1.0F, this.enemy.getMaxHealth());
		// 条件在射程之后、费用之前：先排除「够得到但此刻不该放」的招。
		return EnemyCombatBrain.filterByConditions(definition, hpRatio, distance, reachable,
				this.enemy.getRandom());
	}

	private List<ResourceLocation> affordableCandidates(EnemyDefinition definition, LivingEntity target) {
		List<ResourceLocation> candidates = candidates(definition, target);
		if (candidates.isEmpty()) {
			return List.of();
		}
		EnergyPool energy = this.enemy.getAttachedOrCreate(DshAttachments.ENERGY);
		List<ResourceLocation> affordable = new ArrayList<>(candidates.size());
		for (ResourceLocation id : candidates) {
			SkillType type = SkillTable.get().get(id);
			if (type != null && energy.has((float) type.cost())) {
				affordable.add(id);
			}
		}
		return affordable;
	}

	@Override
	public void start() {
		this.casting = false;
		EnemyDefinition definition = this.enemy.enemyDefinition();
		if (definition == null || !(this.enemy.level() instanceof ServerLevel level)) {
			return;
		}
		LivingEntity target = this.enemy.getTarget();
		if (target == null || !NpcTargetRules.isValidTarget(this.enemy, target)) {
			return;
		}
		this.enemy.getLookControl().setLookAt(target, 180.0F, 180.0F);
		List<ResourceLocation> ordered = EnemyCombatBrain.weightedOrder(definition,
				affordableCandidates(definition, target), this.enemy.getRandom());
		for (ResourceLocation skill : ordered) {
			if (SkillCaster.cast(level, this.enemy, skill)) {
				this.casting = true;
				this.cooldown = definition.skillInterval();
				this.enemy.getNavigation().stop();
				return;
			}
		}
		this.cooldown = 20;
	}

	@Override
	public boolean canContinueToUse() {
		return this.casting && SkillCaster.isCasting(this.enemy);
	}

	@Override
	public void stop() {
		this.casting = false;
	}

	@Override
	public boolean requiresUpdateEveryTick() {
		return true;
	}

	@Override
	public void tick() {
		if (!this.casting) {
			return;
		}
		LivingEntity target = this.enemy.getTarget();
		if (target != null && target.isAlive()) {
			this.enemy.getLookControl().setLookAt(target, 180.0F, 180.0F);
		}
	}
}
