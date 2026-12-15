package com.dushiyineng.npc.enemy;

import com.dushiyineng.npc.ai.NpcTargetRules;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.ai.goal.Goal;

/** 敌对敌人的目标扫描：按阵营/声望实时判断玩家是否敌对，选最近的。 */
public class EnemyTargetGoal extends Goal {
	private final DshHostileNpcEntity enemy;
	private int cooldown;

	public EnemyTargetGoal(DshHostileNpcEntity enemy) {
		this.enemy = enemy;
	}

	@Override
	public boolean canUse() {
		if (this.enemy.getTarget() != null || this.enemy.level().isClientSide) {
			return false;
		}
		if (this.cooldown > 0) {
			this.cooldown--;
			return false;
		}
		this.cooldown = 10;
		if (!(this.enemy.level() instanceof ServerLevel level)) {
			return false;
		}
		ServerPlayer target = NpcTargetRules.nearestHostilePlayer(level, this.enemy,
				this.enemy.position(), 32.0D);
		if (target != null) {
			this.enemy.setTarget(target);
			return true;
		}
		return false;
	}

	@Override
	public boolean canContinueToUse() {
		return this.enemy.getTarget() != null && this.enemy.getTarget().isAlive();
	}

	@Override
	public void stop() {
		this.enemy.setTarget(null);
	}
}
