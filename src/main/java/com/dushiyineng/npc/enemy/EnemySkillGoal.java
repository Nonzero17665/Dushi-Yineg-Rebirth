package com.dushiyineng.npc.enemy;

import com.dushiyineng.combat.SkillCaster;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.goal.Goal;

/**
 * E～S 敌人的技能 AI：中远距离从技能组里挑一个能放的技能，交给现有 SkillCaster。
 * 技能命中/冷却/能量/伤害全部复用玩家技能管线，NPC 不另造一套。
 */
public class EnemySkillGoal extends Goal {
	private final DshHostileNpcEntity enemy;
	private int cooldown;

	public EnemySkillGoal(DshHostileNpcEntity enemy) {
		this.enemy = enemy;
	}

	@Override
	public boolean canUse() {
		if (this.enemy.getTarget() == null || !this.enemy.getTarget().isAlive()
				|| this.enemy.level().isClientSide || !this.enemy.hasLineOfSight(this.enemy.getTarget())) {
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
		double distance = this.enemy.distanceToSqr(this.enemy.getTarget());
		return distance > 9.0 && distance <= 24.0 * 24.0;
	}

	@Override
	public void start() {
		EnemyDefinition definition = this.enemy.enemyDefinition();
		if (definition == null || !(this.enemy.level() instanceof ServerLevel level)) {
			return;
		}
		LivingEntity target = this.enemy.getTarget();
		if (target != null) {
			this.enemy.getLookControl().setLookAt(target, 30.0F, 30.0F);
		}
		for (ResourceLocation skill : definition.skills()) {
			if (SkillCaster.cast(level, this.enemy, skill)) {
				this.cooldown = definition.skillInterval();
				return;
			}
		}
		this.cooldown = 20;
	}

	@Override
	public boolean canContinueToUse() {
		return false;
	}

	@Override
	public void tick() {
		if (this.cooldown > 0) {
			this.cooldown--;
		}
	}
}
