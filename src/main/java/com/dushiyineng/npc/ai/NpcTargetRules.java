package com.dushiyineng.npc.ai;

import com.dushiyineng.npc.faction.FactionMember;
import com.dushiyineng.npc.faction.FactionService;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

/**
 * 目标合法性的唯一判定：选目标与运行时保持目标都走这里。
 *
 * <p>避免「找目标时看阵营、追起来之后不看了」的问题：
 * 目标变友军、切旁观/创造、跨维度、超过 40 格都会被清掉。
 */
public final class NpcTargetRules {
	/** 超过这个距离就丢掉目标，允许重新选最近的敌人。 */
	public static final double LOSE_DISTANCE = 40.0D;
	/** 失去视线后最多还能追多少 tick，避免隔墙永远卡住。 */
	public static final int LOST_SIGHT_TICKS = 80;

	private NpcTargetRules() {
	}

	public static boolean isEligiblePlayer(Player player) {
		return player != null && player.isAlive() && !player.isSpectator() && !player.isCreative();
	}

	/** 在给定半径内找最近的敌对玩家；找不到返回 null。 */
	public static ServerPlayer nearestHostilePlayer(ServerLevel level, FactionMember npc,
			Vec3 center, double radius) {
		ServerPlayer best = null;
		double bestDistSqr = radius * radius;
		for (ServerPlayer player : level.players()) {
			if (!isEligiblePlayer(player)) {
				continue;
			}
			double distSqr = player.distanceToSqr(center);
			if (distSqr > bestDistSqr) {
				continue;
			}
			if (!FactionService.isHostileTo(player, npc)) {
				continue;
			}
			best = player;
			bestDistSqr = distSqr;
		}
		return best;
	}

	/** 当前目标还在不在可交战的范围内。 */
	public static boolean isValidTarget(LivingEntity npc, LivingEntity target) {
		if (npc == null || target == null || npc == target) {
			return false;
		}
		if (!target.isAlive() || target.level() != npc.level()) {
			return false;
		}
		if (target instanceof Player player && !isEligiblePlayer(player)) {
			return false;
		}
		if (npc.distanceToSqr(target) > LOSE_DISTANCE * LOSE_DISTANCE) {
			return false;
		}
		return FactionService.canHarm(npc, target);
	}
}
