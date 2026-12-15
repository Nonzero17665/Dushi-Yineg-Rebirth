package com.dushiyineng.npc.enemy;

import com.dushiyineng.combat.CombatState;
import com.dushiyineng.combat.SkillCaster;
import com.dushiyineng.combat.SkillType;
import com.dushiyineng.core.DshAttachments;
import com.dushiyineng.core.SkillTable;
import com.dushiyineng.core.StageStats;
import com.dushiyineng.npc.faction.FactionService;
import java.util.List;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

/**
 * 敌人防御用的「危险扫描」。
 *
 * <p>扫描半径 {@link #SCAN_RADIUS} 内**所有**正在起手、能伤到自己、射程够得到、
 * 朝向大致对着自己的施法者（玩家、NPC、其它敌人都在内），按威胁分取最高者：
 *
 * <p>{@code score = damage / (1 + 距命中帧 tick) / (1 + 距离)}
 *
 * <p>三项相乘的含义：越疼、越快、越近的招优先防。参考项目也是这个形状
 * （每 5 tick 扫一次、按「正在出招 + 伤害 > 0」筛选），只是它按距离固定取最近，
 * 这里多给了「还剩几 tick 命中」一项 —— 长前摇的招可以晚一点再躲。
 */
public final class EnemyThreat {
	/** 扫描半径（格）。与参考项目 24～36 的取值对齐，取小的那个。 */
	public static final double SCAN_RADIUS = 24.0D;

	public record Threat(LivingEntity caster, ResourceLocation skillId,
			SkillType skill, int ticksToImpact, double score) {
	}

	private EnemyThreat() {
	}

	/** 纯函数：威胁分。距离/剩余 tick 越小的越危险。 */
	public static double score(double damage, int ticksToImpact, double distance) {
		if (damage <= 0.0D) {
			return 0.0D;
		}
		return damage / (1.0D + Math.max(0, ticksToImpact)) / (1.0D + Math.max(0.0D, distance));
	}

	@Nullable
	public static Threat find(DshHostileNpcEntity defender) {
		if (!(defender.level() instanceof ServerLevel level)) {
			return null;
		}
		AABB area = defender.getBoundingBox().inflate(SCAN_RADIUS);
		List<LivingEntity> casters = level.getEntitiesOfClass(LivingEntity.class, area,
				candidate -> candidate != defender && candidate.isAlive()
						&& SkillCaster.isCasting(candidate)
						&& FactionService.canHarm(candidate, defender));
		Threat best = null;
		for (LivingEntity caster : casters) {
			Threat threat = threatFrom(defender, caster);
			if (threat != null && (best == null || threat.score() > best.score())) {
				best = threat;
			}
		}
		return best;
	}

	@Nullable
	private static Threat threatFrom(DshHostileNpcEntity defender, LivingEntity caster) {
		CombatState state = caster.getAttached(DshAttachments.COMBAT);
		if (state == null || state.skillId() == null) {
			return null;
		}
		SkillType type = SkillTable.get().get(state.skillId());
		if (type == null || type.damage() <= 0.0D || state.tick() > type.windup()) {
			return null;
		}
		if (!caster.hasLineOfSight(defender)) {
			return null;
		}
		double distance = caster.getEyePosition().distanceTo(defender.getBoundingBox().getCenter());
		int grade = SkillCaster.stageGradeOf(caster);
		// 已经过了命中帧的技能不算威胁；剩下的按施法者自己的射程加成算。
		if (distance > type.range() + (grade >= 0 ? StageStats.rangeBonus(grade) : 0)
				+ EnemyCombatBrain.targetRadius(defender) + 0.25D) {
			return null;
		}
		if (!type.isSpin() && !aimsAt(caster, defender)) {
			return null;
		}
		int ticks = Math.max(0, type.windup() - state.tick());
		return new Threat(caster, state.skillId(), type, ticks,
				score(type.damage(), ticks, distance));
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
