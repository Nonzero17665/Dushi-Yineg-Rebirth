package com.dushiyineng.npc.enemy;

import com.dushiyineng.npc.faction.FactionService;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.player.Player;

/** 敌对敌人的目标扫描：按阵营/声望实时判断玩家是否敌对。 */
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
		for (Player candidate : this.enemy.level().players()) {
			if (!(candidate instanceof ServerPlayer player) || !player.isAlive()
					|| player.isSpectator()) {
				continue;
			}
			if (this.enemy.distanceToSqr(player) > 32.0 * 32.0) {
				continue;
			}
			if (FactionService.isHostileTo(player, this.enemy)) {
				this.enemy.setTarget(player);
				return true;
			}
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
