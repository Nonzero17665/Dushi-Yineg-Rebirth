package com.dushiyineng.npc.enemy;

import com.dushiyineng.combat.SkillType;
import com.dushiyineng.core.SkillTable;
import com.dushiyineng.core.StageStats;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

/**
 * 敌人的纯计算部分：射程可达性、技能候选、能量回复。不读世界、不改实体，方便自测。
 *
 * <p>伤害技能必须满足「施法者眼睛到目标身体中心 <= 有效射程 + 目标半径 + 余量」。
 * 位移/增益/自身技能（damage <= 0）不做射程过滤——它们的 range 表示技能自身范围，
 * 不是「够不够得到目标」。命中帧仍由 SkillCaster 自己的 OBB 判定，这里是保守预筛。
 */
public final class EnemyCombatBrain {
	/** 朝向与命中盒的余量。宁保守一点，减少「够不太到却起手」的浪费。 */
	private static final double RANGE_MARGIN = 0.25D;

	private EnemyCombatBrain() {
	}

	/** 与 SkillCaster.contextFor 的射程加成保持一致。 */
	public static double effectiveRange(EnemyDefinition definition, SkillType type) {
		int bonus = StageStats.rangeBonus(definition.rank().skillGrade());
		return type.range() + Math.max(0, bonus);
	}

	public static boolean canReach(EnemyDefinition definition, SkillType type,
			double distance, double targetRadius) {
		if (type.damage() <= 0.0D) {
			return true;
		}
		return distance <= effectiveRange(definition, type) + Math.max(0.0D, targetRadius) + RANGE_MARGIN;
	}

	/**
	 * 当前距离下可尝试的技能，保持数据里的顺序。
	 *
	 * <p>不会因为技能在冷却或能量不够而过滤——那些属于 SkillCaster 的职责，
	 * 这里只解决「够不够得到」这一个维度。
	 */
	public static List<ResourceLocation> reachableSkills(EnemyDefinition definition,
			double distance, double targetRadius) {
		List<ResourceLocation> result = new ArrayList<>(definition.skills().size());
		for (ResourceLocation id : definition.skills()) {
			SkillType type = SkillTable.get().get(id);
			if (type != null && canReach(definition, type, distance, targetRadius)) {
				result.add(id);
			}
		}
		return result;
	}

	public static double targetRadius(LivingEntity target) {
		// 射程是沿瞄准方向的距离，只把目标半宽算进余量；半高由俯仰角解决。
		return target.getBbWidth() * 0.5D;
	}

	/** 施法者眼睛到目标身体中心的三维距离。 */
	public static double eyeDistance(LivingEntity attacker, LivingEntity target) {
		Vec3 eye = attacker.getEyePosition();
		return eye.distanceTo(target.getBoundingBox().getCenter());
	}

	/** 敌人每秒回复的能量绝对值（energy_regen 是最大能量的百分比/秒）。 */
	public static double energyRegenPerSecond(EnemyDefinition definition) {
		return definition.scaledEnergy() * definition.energyRegenPercent() / 100.0D;
	}

	public static float energyRegenPerTick(float maxEnergy, double percentPerSecond) {
		return (float) (maxEnergy * percentPerSecond / 100.0D / 20.0D);
	}
}
