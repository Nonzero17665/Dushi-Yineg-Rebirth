package com.dushiyineng.npc.ai;

import com.dushiyineng.npc.DshNpcEntity;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.ai.goal.Goal;

/**
 * 只把“当前态度为敌对”的玩家设为目标。
 *
 * <p>不用原版 NearestAttackableTargetGoal 的固定类过滤：同一个玩家可能因为阵营/声望/
 * 通缉在几分钟内从友好变成敌对；每次目标扫描都走 FactionService 的实时判定。
 */
public class NpcHostileTargetGoal extends Goal {
	private final DshNpcEntity npc;
	private int cooldown;

	public NpcHostileTargetGoal(DshNpcEntity npc) {
		this.npc = npc;
	}

	@Override
	public boolean canUse() {
		if (this.npc.isProtectedNpc() || this.npc.getTarget() != null
				|| this.npc.level().isClientSide || !this.npc.isAlive()) {
			return false;
		}
		if (this.cooldown > 0) {
			this.cooldown--;
			return false;
		}
		this.cooldown = 10;
		if (!(this.npc.level() instanceof ServerLevel level)) {
			return false;
		}
		ServerPlayer target = NpcTargetRules.nearestHostilePlayer(level, this.npc,
				this.npc.position(), 24.0D);
		if (target != null) {
			this.npc.setTarget(target);
			return true;
		}
		return false;
	}

	@Override
	public boolean canContinueToUse() {
		return this.npc.getTarget() != null && this.npc.getTarget().isAlive()
				&& !this.npc.isProtectedNpc();
	}

	@Override
	public void stop() {
		this.npc.setTarget(null);
	}
}
