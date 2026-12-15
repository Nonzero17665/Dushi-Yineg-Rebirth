package com.dushiyineng.npc.enemy;

import com.dushiyineng.combat.SkillCaster;
import java.util.EnumSet;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.phys.Vec3;

/**
 * 有 {@code preferred_distance} 的敌人用它替代近战追击：太远就靠近，太近就后撤，
 * 在带内站定让 EnemySkillGoal 出手。寻路每 10 tick 才重下，避免目标移动时抖动。
 *
 * <p>只占 MOVE；防御（优先级 0）和施法（优先级 2）都可以抢占。没有配置
 * preferred_distance 的旧敌人完全不使用它，行为与第一版一致。
 */
public class EnemySpacingGoal extends Goal {
	private final DshHostileNpcEntity enemy;
	private int repathCooldown;

	public EnemySpacingGoal(DshHostileNpcEntity enemy) {
		this.enemy = enemy;
		this.setFlags(EnumSet.of(Goal.Flag.MOVE));
	}

	private double preferredDistance() {
		EnemyDefinition definition = this.enemy.enemyDefinition();
		return definition == null ? 0.0D : definition.ai().preferredDistance();
	}

	private boolean hasLiveTarget() {
		LivingEntity target = this.enemy.getTarget();
		return target != null && target.isAlive();
	}

	@Override
	public boolean canUse() {
		return preferredDistance() > 0.0D && this.enemy.isAlive()
				&& !this.enemy.level().isClientSide && !SkillCaster.isCasting(this.enemy)
				&& this.hasLiveTarget();
	}

	@Override
	public boolean canContinueToUse() {
		return preferredDistance() > 0.0D && this.enemy.isAlive()
				&& !this.enemy.level().isClientSide && !SkillCaster.isCasting(this.enemy)
				&& this.hasLiveTarget();
	}

	@Override
	public boolean requiresUpdateEveryTick() {
		return true;
	}

	@Override
	public void start() {
		this.repathCooldown = 0;
	}

	@Override
	public void stop() {
		this.enemy.getNavigation().stop();
		this.repathCooldown = 0;
	}

	@Override
	public void tick() {
		LivingEntity target = this.enemy.getTarget();
		if (target == null || !target.isAlive()) {
			return;
		}
		double preferred = preferredDistance();
		double distance = Math.sqrt(this.enemy.distanceToSqr(target));
		this.enemy.getLookControl().setLookAt(target, 60.0F, 60.0F);
		int direction = EnemyCombatBrain.spacingDirection(distance, preferred);
		if (direction == 0) {
			this.enemy.getNavigation().stop();
			this.repathCooldown = 0;
			return;
		}
		if (this.repathCooldown > 0) {
			this.repathCooldown--;
			return;
		}
		this.repathCooldown = 10;
		if (direction > 0) {
			this.enemy.getNavigation().moveTo(target, 1.0D);
			return;
		}
		Vec3 away = this.enemy.position().subtract(target.position());
		away = new Vec3(away.x, 0.0D, away.z);
		if (away.lengthSqr() < 1.0E-4D) {
			Vec3 look = target.getLookAngle();
			away = new Vec3(-look.x, 0.0D, -look.z);
			if (away.lengthSqr() < 1.0E-4D) {
				return;
			}
		}
		away = away.normalize();
		double retreat = Math.max(2.0D, preferred - distance + 1.5D);
		Vec3 point = this.enemy.position().add(away.scale(retreat));
		this.enemy.getNavigation().moveTo(point.x, point.y, point.z, 1.0D);
	}
}
