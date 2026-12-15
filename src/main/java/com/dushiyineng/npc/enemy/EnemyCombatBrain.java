package com.dushiyineng.npc.enemy;

import com.dushiyineng.combat.SkillType;
import com.dushiyineng.core.SkillTable;
import com.dushiyineng.core.StageStats;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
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
	private static final double SPACING_BAND = 1.0D;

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

	/**
	 * 按 profile 里的 {@code skill_conditions} 过滤候选。
	 *
	 * <p>纯函数：只吃「血量比例 + 距离 + 随机源」，不读实体也不改世界，自测可以直接喂数据。
	 * 没有写条件的技能无条件保留；{@code chance} 只有一次判定机会，不重试。
	 */
	public static List<ResourceLocation> filterByConditions(EnemyDefinition definition,
			double hpRatio, double distance, List<ResourceLocation> candidates,
			RandomSource random) {
		Map<ResourceLocation, EnemyAiProfile.SkillCondition> conditions =
				definition.ai().skillConditions();
		if (conditions.isEmpty() || candidates.isEmpty()) {
			return candidates;
		}
		List<ResourceLocation> allowed = new ArrayList<>(candidates.size());
		for (ResourceLocation id : candidates) {
			EnemyAiProfile.SkillCondition condition = conditions.get(id);
			if (condition == null) {
				allowed.add(id);
				continue;
			}
			if (!condition.allows(hpRatio, distance)) {
				continue;
			}
			if (condition.chance() < 1.0D && random.nextDouble() >= condition.chance()) {
				continue;
			}
			allowed.add(id);
		}
		return allowed;
	}

	/**
	 * 只对候选列表做加权洗牌；没有写权重表时保持数据顺序，行为与第一版一致。
	 * 权重表里没列出的技能按 1 计。
	 */
	public static List<ResourceLocation> weightedOrder(EnemyDefinition definition,
			List<ResourceLocation> candidates, RandomSource random) {
		Map<ResourceLocation, Integer> weights = definition.ai().skillWeights();
		if (weights.isEmpty() || candidates.size() <= 1) {
			return candidates;
		}
		List<ResourceLocation> pool = new ArrayList<>(candidates);
		List<ResourceLocation> ordered = new ArrayList<>(candidates.size());
		while (!pool.isEmpty()) {
			int total = 0;
			for (ResourceLocation id : pool) {
				total += weightOf(weights, id);
			}
			int roll = random.nextInt(total);
			int chosen = 0;
			int consumed = 0;
			for (; chosen < pool.size(); chosen++) {
				consumed += weightOf(weights, pool.get(chosen));
				if (roll < consumed) {
					break;
				}
			}
			ordered.add(pool.remove(chosen));
		}
		return ordered;
	}

	private static int weightOf(Map<ResourceLocation, Integer> weights, ResourceLocation id) {
		return Math.max(1, weights.getOrDefault(id, 1));
	}

	public static double targetRadius(LivingEntity target) {
		// 射程是沿瞄准方向的距离，只把目标半宽算进余量；半高由俯仰角解决。
		return target.getBbWidth() * 0.5D;
	}

	/** 可作为防御反应的无伤位移/无敌帧技能。 */
	public static boolean isEvadeSkill(SkillType type) {
		return type.damage() <= 0.0D
				&& (type.iframeTicks() > 0 || (type.motion().active() && type.motion().speed() > 0.0D));
	}

	/** 防御技能能覆盖多少 tick：无敌帧优先，否则按位移距离/速度估算。 */
	public static int evadeCoverTicks(SkillType type) {
		if (type.iframeTicks() > 0) {
			return type.iframeTicks();
		}
		if (type.motion().active() && type.motion().speed() > 0.0D) {
			return (int) Math.ceil(type.motion().distance() / type.motion().speed());
		}
		return 0;
	}

	/**
	 * 走位方向：+1 = 需要接近，-1 = 需要退开，0 = 已在偏好距离带内。
	 * 带内不重新下发寻路，避免每 tick 抖动。
	 */
	public static int spacingDirection(double distance, double preferredDistance) {
		if (preferredDistance <= 0.0D) {
			return 0;
		}
		if (distance > preferredDistance + SPACING_BAND) {
			return 1;
		}
		if (distance < preferredDistance - SPACING_BAND) {
			return -1;
		}
		return 0;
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
