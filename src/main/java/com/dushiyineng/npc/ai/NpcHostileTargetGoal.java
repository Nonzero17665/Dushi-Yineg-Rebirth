package com.dushiyineng.npc.ai;

import com.dushiyineng.npc.DshNpcEntity;
import com.dushiyineng.npc.faction.FactionService;
import com.dushiyineng.npc.faction.NpcAttitude;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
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
		for (Player candidate : this.npc.level().players()) {
			if (!(candidate instanceof ServerPlayer player)) {
				continue;
			}
			if (!player.isAlive() || player.isSpectator()) {
				continue;
			}
			if (this.npc.distanceToSqr(player) > 24.0 * 24.0) {
				continue;
			}
			if (FactionService.attitude(player, this.npc) == NpcAttitude.HOSTILE) {
				this.npc.setTarget(player);
				return true;
			}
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
