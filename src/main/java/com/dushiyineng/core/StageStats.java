package com.dushiyineng.core;

import com.dushiyineng.combat.EnergyPool;
import com.dushiyineng.gear.GearService;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;

/**
 * 个人评定 E～S 的阶段数值，以及四维加点的百分比修正。
 *
 * <p>高武定标：E 级已经是超人（60 血 / 300 能量），S 级是 210 血 / 1000 能量。
 * 伤害、能量、生命、射程都按阶段成长；四维只做百分比修正，避免把基础值写成两套。
 */
public final class StageStats {
	private static final ResourceLocation HEALTH_MODIFIER =
			ResourceLocation.fromNamespaceAndPath("dushiyineng", "stage_health");

	/** E / D / C / B / A / S。 */
	private static final int[] MAX_HEALTH = {60, 80, 105, 135, 170, 210};
	private static final int[] ENERGY_MAX = {300, 400, 520, 660, 820, 1000};
	private static final int[] REGEN_PER_10 = {15, 18, 22, 26, 30, 35};
	private static final double[] DAMAGE_MULT = {1.00, 1.18, 1.38, 1.62, 1.88, 2.20};
	private static final int[] RANGE_BONUS = {0, 1, 2, 3, 4, 5};
	private static final int[] STAT_CAP = {40, 50, 60, 75, 90, 100};

	private StageStats() {
	}

	public static int grade(AbilityState ability) {
		return ability != null && ability.isAwakened() ? Math.max(0, Math.min(5, ability.grade())) : 0;
	}

	public static int maxHealth(int grade) {
		return MAX_HEALTH[clamp(grade)];
	}

	public static int energyMax(int grade) {
		return ENERGY_MAX[clamp(grade)];
	}

	public static double regenPer10(int grade) {
		return REGEN_PER_10[clamp(grade)];
	}

	public static double damageMultiplier(int grade) {
		return DAMAGE_MULT[clamp(grade)];
	}

	public static int rangeBonus(int grade) {
		return RANGE_BONUS[clamp(grade)];
	}

	public static int statCap(int grade) {
		return STAT_CAP[clamp(grade)];
	}

	/** 体魄：生命百分比。 */
	public static double healthFactor(ProfileState profile) {
		return 1.0 + effectivePoints(profile.physique()) * 0.0035;
	}

	/** 体魄：防御体力消耗折扣。 */
	public static double staminaFactor(ProfileState profile) {
		return Math.max(0.5, 1.0 - effectivePoints(profile.physique()) * 0.003);
	}

	/** 反应：额外冷却折扣。 */
	public static double cooldownFactor(ProfileState profile) {
		return Math.max(0.5, 1.0 - effectivePoints(profile.reaction()) * 0.004);
	}

	/** 反应：蓄力时间折扣。 */
	public static double chargeFactor(ProfileState profile) {
		return Math.max(0.5, 1.0 - effectivePoints(profile.reaction()) * 0.005);
	}

	/** 负荷：能量上限加成。 */
	public static double energyFactor(ProfileState profile) {
		return 1.0 + effectivePoints(profile.load()) * 0.004;
	}

	/** 负荷：回能加成。 */
	public static double regenFactor(ProfileState profile) {
		return 1.0 + effectivePoints(profile.load()) * 0.003;
	}

	/** 负荷：技能消耗折扣。 */
	public static double costFactor(ProfileState profile) {
		return Math.max(0.5, 1.0 - effectivePoints(profile.load()) * 0.002);
	}

	/** 威力：伤害加成。 */
	public static double damageFactor(ProfileState profile) {
		return 1.0 + effectivePoints(profile.potency()) * 0.004;
	}

	/** 威力：击退/上挑加成。 */
	public static double knockbackFactor(ProfileState profile) {
		return 1.0 + effectivePoints(profile.potency()) * 0.003;
	}

	/** 蓄力上限：基础 40 tick，反应越高越短。 */
	public static int chargeTicks(ProfileState profile) {
		return Math.max(16, (int) Math.round(40.0 * chargeFactor(profile)));
	}

	/** 回能按 tick 摊开：阶段值 × 负荷加成 / 10。 */
	public static float regenPerTick(int grade, ProfileState profile) {
		return (float) (regenPer10(grade) * regenFactor(profile) / 10.0);
	}

	/**
	 * 把阶段数值落到玩家身上：MAX_HEALTH 修饰符 + 能量上限。
	 *
	 * @param refill 觉醒/升阶时补满生命与能量；普通同步时传 false
	 */
	public static void apply(ServerPlayer player, boolean refill) {
		AbilityState ability = player.getAttachedOrCreate(DshAttachments.ABILITY);
		ProfileState profile = player.getAttachedOrCreate(DshAttachments.PROFILE);
		EnergyPool energy = player.getAttachedOrCreate(DshAttachments.ENERGY);
		float oldMax = player.getMaxHealth();
		float oldHealth = player.getHealth();
		float oldEnergyMax = energy.max();
		float oldEnergyCurrent = energy.current();
		AttributeInstance healthAttribute = player.getAttribute(Attributes.MAX_HEALTH);
		if (healthAttribute != null) {
			healthAttribute.removeModifier(HEALTH_MODIFIER);
			if (ability.isAwakened()) {
				double target = Math.round(maxHealth(ability.grade()) * healthFactor(profile)
						* DevelopmentService.maxHealthMultiplier(player));
				double base = healthAttribute.getBaseValue();
				healthAttribute.addOrReplacePermanentModifier(new AttributeModifier(
						HEALTH_MODIFIER, target - base, AttributeModifier.Operation.ADD_VALUE));
			}
		}

		if (ability.isAwakened()) {
			energy.setMax((float) (energyMax(ability.grade()) * energyFactor(profile)
					* DevelopmentService.maxEnergyMultiplier(player)
					* GearService.energyMaxMultiplier(player)));
		} else {
			energy.setMax((float) (EnergyPool.BASE_MAX * GearService.energyMaxMultiplier(player)));
		}

		float newMax = player.getMaxHealth();
		if (refill) {
			energy.refill();
			player.setHealth(newMax);
		} else {
			if (oldEnergyMax > 0.0F) {
				energy.setCurrent(energy.max() * (oldEnergyCurrent / oldEnergyMax));
			}
		}
		if (!refill && oldHealth > 0.0F && oldMax > 0.0F) {
			// 保持生命比例：从原版 20 血迁到高武 60 血时不会只留 20/60。
			float scaled = newMax * (oldHealth / oldMax);
			player.setHealth(Math.max(1.0F, Math.min(newMax, scaled)));
		}
	}

	/** 超过 60 后每点效果减半，满 100 约等于 60 点的效果。 */
	private static double effectivePoints(int value) {
		int over = Math.max(0, value - ProfileState.BASE);
		return over <= 40 ? over : 40 + (over - 40) * 0.5;
	}

	private static int clamp(int grade) {
		return Math.max(0, Math.min(5, grade));
	}
	/**
	 * 自检修复：死亡重生、维度切换或其他模组重置属性后，把阶段生命修饰符补回去。
	 * 只检查我们自己的修饰符，不动其他模组的生命/护甲加成；每 20 tick 调一次，成本很低。
	 */
	public static void ensureApplied(ServerPlayer player) {
		AbilityState ability = player.getAttachedOrCreate(DshAttachments.ABILITY);
		ProfileState profile = player.getAttachedOrCreate(DshAttachments.PROFILE);
		AttributeInstance healthAttribute = player.getAttribute(Attributes.MAX_HEALTH);
		if (healthAttribute == null) {
			return;
		}
		if (!ability.isAwakened()) {
			healthAttribute.removeModifier(HEALTH_MODIFIER);
			return;
		}
		double target = Math.round(maxHealth(ability.grade()) * healthFactor(profile)
				* DevelopmentService.maxHealthMultiplier(player));
		double expected = target - healthAttribute.getBaseValue();
		AttributeModifier current = healthAttribute.getModifier(HEALTH_MODIFIER);
		if (current == null || Math.abs(current.amount() - expected) > 0.01D) {
			healthAttribute.removeModifier(HEALTH_MODIFIER);
			healthAttribute.addOrReplacePermanentModifier(new AttributeModifier(
					HEALTH_MODIFIER, expected, AttributeModifier.Operation.ADD_VALUE));
		}
		EnergyPool energy = player.getAttachedOrCreate(DshAttachments.ENERGY);
		float expectedEnergy = (float) (energyMax(ability.grade()) * energyFactor(profile)
				* DevelopmentService.maxEnergyMultiplier(player)
				* GearService.energyMaxMultiplier(player));
		if (Math.abs(energy.max() - expectedEnergy) > 0.01F) {
			energy.setMax(expectedEnergy);
			if (energy.current() > expectedEnergy) {
				energy.setCurrent(expectedEnergy);
			}
		}
	}

}
