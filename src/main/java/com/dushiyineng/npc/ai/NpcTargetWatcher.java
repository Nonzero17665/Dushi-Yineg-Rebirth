package com.dushiyineng.npc.ai;

import java.util.UUID;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;

/**
 * 每个 NPC/敌人持有一份；由实体每 5 tick 调一次。
 * 同一个目标的合法性和视线记忆都放这里，HurtByTargetGoal 抓来的目标也会被检查。
 */
public final class NpcTargetWatcher {
	private UUID targetId;
	private long lastSeenTick;

	public void tick(Mob npc) {
		if (npc.level().isClientSide) {
			return;
		}
		LivingEntity target = npc.getTarget();
		if (target == null) {
			this.targetId = null;
			return;
		}
		long now = npc.level().getGameTime();
		if (!target.getUUID().equals(this.targetId)) {
			this.targetId = target.getUUID();
			this.lastSeenTick = now;
		}
		if (!NpcTargetRules.isValidTarget(npc, target)) {
			npc.setTarget(null);
			this.targetId = null;
			return;
		}
		if (npc.hasLineOfSight(target)) {
			this.lastSeenTick = now;
		} else if (now - this.lastSeenTick > NpcTargetRules.LOST_SIGHT_TICKS) {
			npc.setTarget(null);
			this.targetId = null;
		}
	}
}
