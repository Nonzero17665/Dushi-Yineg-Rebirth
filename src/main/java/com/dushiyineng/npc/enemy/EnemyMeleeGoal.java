package com.dushiyineng.npc.enemy;

import com.dushiyineng.combat.SkillCaster;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;

/**
 * 敌人在施法期间让出近战：不追击、不平A，技能结束（或被打断）后恢复。
 * 与 EnemySkillGoal 的 MOVE/LOOK flags 是双保险。
 * 配置了 preferred_distance 的敌人由 EnemySpacingGoal 接管走位，不使用近战追击。
 */
public class EnemyMeleeGoal extends MeleeAttackGoal {
	private final PathfinderMob enemy;

	public EnemyMeleeGoal(PathfinderMob enemy, double speedModifier, boolean followingTargetEvenIfNotSeen) {
		super(enemy, speedModifier, followingTargetEvenIfNotSeen);
		this.enemy = enemy;
	}

	private boolean usesSpacing() {
		return this.enemy instanceof DshHostileNpcEntity hostile
				&& hostile.enemyDefinition() != null
				&& hostile.enemyDefinition().ai().preferredDistance() > 0.0D;
	}

	@Override
	public boolean canUse() {
		return !this.usesSpacing() && !SkillCaster.isCasting(this.enemy) && super.canUse();
	}

	@Override
	public boolean canContinueToUse() {
		return !this.usesSpacing() && !SkillCaster.isCasting(this.enemy) && super.canContinueToUse();
	}
}
