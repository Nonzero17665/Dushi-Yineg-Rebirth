package com.dushiyineng.npc.enemy;

import com.dushiyineng.combat.CombatState;
import com.dushiyineng.combat.SkillCaster;
import com.dushiyineng.combat.SkillType;
import com.dushiyineng.core.DshAttachments;
import com.dushiyineng.core.SkillTable;
import com.dushiyineng.core.StageStats;
import com.dushiyineng.npc.faction.FactionService;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

/**
 * 敌人防御用的「危险扫描」。
 *
 * <p>只读取已经进入起手、伤害 &gt; 0、射程够得到、能打到我方、且朝向大致对着我方的
 * 施法者。扫描当前目标 + 同维度所有玩家（所以多玩家时不是只防当前目标）；
 * 取最先命中者作为威胁。
 *
 * <p>本模组的技能是即时命中盒，没有独立弹道，所以这类扫描以「敌方起手」为主。
 */
public final class EnemyThreat {
	public record Threat(LivingEntity caster, ResourceLocation skillId,
			SkillType skill, int ticksToImpact) {
	}

	private EnemyThreat() {
	}

	@Nullable
	public static Threat find(DshHostileNpcEntity defender) {
		if (!(defender.level() instanceof ServerLevel level)) {
			return null;
		}
		Threat best = null;
		LivingEntity target = defender.getTarget();
		if (target != null) {
			best = threatFrom(defender, target);
		}
		for (ServerPlayer player : level.players()) {
			if (player == target) {
				continue;
			}
			Threat threat = threatFrom(defender, player);
			if (threat == null) {
				continue;
			}
			if (best == null || threat.ticksToImpact() < best.ticksToImpact()) {
				best = threat;
			}
		}
		return best;
	}

	@Nullable
	private static Threat threatFrom(DshHostileNpcEntity defender, LivingEntity caster) {
		if (caster == defender || !caster.isAlive() || !SkillCaster.isCasting(caster)) {
			return null;
		}
		CombatState state = caster.getAttached(DshAttachments.COMBAT);
		if (state == null || state.skillId() == null) {
			return null;
		}
		SkillType type = SkillTable.get().get(state.skillId());
		if (type == null || type.damage() <= 0.0D || state.tick() > type.windup()) {
			return null;
		}
		if (!FactionService.canHarm(caster, defender) || !caster.hasLineOfSight(defender)) {
			return null;
		}
		double distance = caster.getEyePosition().distanceTo(defender.getBoundingBox().getCenter());
		int grade = SkillCaster.stageGradeOf(caster);
		double range = type.range() + (grade >= 0 ? StageStats.rangeBonus(grade) : 0)
				+ EnemyCombatBrain.targetRadius(defender) + 0.25D;
		if (distance > range) {
			return null;
		}
		if (!type.isSpin() && !aimsAt(caster, defender)) {
			return null;
		}
		int ticks = Math.max(0, type.windup() - state.tick());
		return new Threat(caster, state.skillId(), type, ticks);
	}

	private static boolean aimsAt(LivingEntity caster, LivingEntity defender) {
		Vec3 look = caster.getLookAngle();
		Vec3 to = defender.getBoundingBox().getCenter().subtract(caster.getEyePosition());
		double horizontalLook = Math.hypot(look.x, look.z);
		double horizontalTo = Math.hypot(to.x, to.z);
		if (horizontalLook < 1.0E-4D || horizontalTo < 1.0E-4D) {
			return true;
		}
		double dot = (look.x * to.x + look.z * to.z) / (horizontalLook * horizontalTo);
		return dot >= 0.2D;
	}
}
