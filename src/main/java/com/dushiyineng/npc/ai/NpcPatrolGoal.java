package com.dushiyineng.npc.ai;

import com.dushiyineng.npc.DshNpcEntity;
import com.dushiyineng.npc.NpcMovement;
import java.util.List;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.phys.Vec3;

/**
 * 巡逻：按数据里的坐标点循环。每到一个点停 40 tick，再走向下一个。
 * 没有巡逻点时不启用，定义里的 movement=patrol 会退化为站立。
 */
public class NpcPatrolGoal extends Goal {
	private static final int WAIT_TICKS = 40;
	private final DshNpcEntity npc;
	private int index;
	private int wait;
	private int ticks;

	public NpcPatrolGoal(DshNpcEntity npc) {
		this.npc = npc;
	}

	@Override
	public boolean canUse() {
		if (this.npc.movement() != NpcMovement.PATROL || this.npc.getTarget() != null
				|| this.npc.isPassenger() || !this.npc.getNavigation().isDone()) {
			return false;
		}
		return !this.npc.patrolPoints().isEmpty();
	}

	@Override
	public void start() {
		this.ticks = 0;
		this.wait = 0;
		List<Vec3> points = this.npc.patrolPoints();
		if (points.isEmpty()) {
			return;
		}
		if (this.index >= points.size()) {
			this.index = 0;
		}
		Vec3 point = points.get(this.index);
		this.npc.getNavigation().moveTo(point.x, point.y, point.z, 0.6);
	}

	@Override
	public boolean canContinueToUse() {
		return this.npc.movement() == NpcMovement.PATROL && this.ticks < 1200
				&& !this.npc.patrolPoints().isEmpty();
	}

	@Override
	public void tick() {
		this.ticks++;
		if (!this.npc.getNavigation().isDone()) {
			return;
		}
		if (this.wait < WAIT_TICKS) {
			this.wait++;
			return;
		}
		List<Vec3> points = this.npc.patrolPoints();
		if (points.isEmpty()) {
			return;
		}
		this.index = (this.index + 1) % points.size();
		Vec3 point = points.get(this.index);
		this.npc.getNavigation().moveTo(point.x, point.y, point.z, 0.6);
		this.wait = 0;
	}

	@Override
	public void stop() {
		this.npc.getNavigation().stop();
	}
}
