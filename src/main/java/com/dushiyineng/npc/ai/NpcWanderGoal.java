package com.dushiyineng.npc.ai;

import com.dushiyineng.npc.DshNpcEntity;
import com.dushiyineng.npc.NpcMovement;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.phys.Vec3;

/**
 * 在 home 点附近随机走动。原版 {@code RandomStrollGoal} 不限制活动半径，
 * 服务 NPC 会慢慢走出城区，所以这里自己选点并限制在 wanderRadius 内。
 */
public class NpcWanderGoal extends Goal {
	private final DshNpcEntity npc;
	private int cooldown;
	private int ticks;

	public NpcWanderGoal(DshNpcEntity npc) {
		this.npc = npc;
	}

	@Override
	public boolean canUse() {
		// 城市行人由 CityPedestrianManager 沿道路节点图驾驶，随机漫游不能覆盖路线。
		net.minecraft.resources.ResourceLocation definitionId = this.npc.definitionId();
		if (definitionId != null && definitionId.getPath().startsWith("city_walker_")) {
			return false;
		}
		if (this.npc.movement() != NpcMovement.WANDER || this.npc.getTarget() != null
				|| this.npc.isPassenger() || !this.npc.getNavigation().isDone()) {
			return false;
		}
		if (this.cooldown > 0) {
			this.cooldown--;
			return false;
		}
		// 每 tick 都掷骰会让 NPC 一直处于“想走”的状态；低频抽样更像人在闲逛。
		return this.npc.getRandom().nextInt(35) == 0;
	}

	@Override
	public void start() {
		this.ticks = 0;
		BlockPos home = this.npc.homePosition();
		double radius = this.npc.wanderRadius();
		for (int attempt = 0; attempt < 8; attempt++) {
			double dx = (this.npc.getRandom().nextDouble() * 2.0 - 1.0) * radius;
			double dz = (this.npc.getRandom().nextDouble() * 2.0 - 1.0) * radius;
			Vec3 target = new Vec3(home.getX() + 0.5 + dx, home.getY() + 0.5, home.getZ() + 0.5 + dz);
			if (this.npc.getNavigation().moveTo(target.x, target.y, target.z, 0.6)) {
				this.cooldown = 20;
				return;
			}
		}
		this.cooldown = 40;
	}

	@Override
	public boolean canContinueToUse() {
		return this.npc.movement() == NpcMovement.WANDER && this.ticks < 160
				&& !this.npc.getNavigation().isDone();
	}

	@Override
	public void tick() {
		this.ticks++;
	}

	@Override
	public void stop() {
		this.npc.getNavigation().stop();
		this.cooldown = 30 + this.npc.getRandom().nextInt(40);
	}
}
