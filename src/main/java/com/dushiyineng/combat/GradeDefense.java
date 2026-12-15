package com.dushiyineng.combat;

import com.dushiyineng.Dushiyineng;
import com.dushiyineng.core.AbilityState;
import com.dushiyineng.core.DshAttachments;
import com.dushiyineng.gear.GearService;
import net.fabricmc.fabric.api.gamerule.v1.GameRuleFactory;
import net.fabricmc.fabric.api.gamerule.v1.GameRuleRegistry;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.level.GameRules;

/**
 * 个人评定防御：评定减伤 + 能量护盾。
 *
 * <p>伤害从 {@code LivingEntity#hurt} 的统一入口进来（项目自己的技能、原版、其他模组的自定义伤害
 * 都走这里），所以在 Mixin 里改一次 amount 就能覆盖绝大多数来源；只有直接改血/绕过 hurt 的极少数
 * 实现不在覆盖范围内。
 *
 * <p>顺序：闪避无敌（绝对，直接归零）→ 格挡 → 评定减伤 → 能量护盾 → 原版护甲/抗性。
 * 虚空、/kill 这类 {@code bypasses_invulnerability} 不参与，避免玩家变成永久免死；
 * 带 {@link #PIERCE_TAG} 的伤害（空间斩）视为破防，整层跳过。
 */
public final class GradeDefense {
	/** E～S 的固定减伤比例。 */
	private static final float[] MITIGATION = {0.0F, 0.04F, 0.08F, 0.12F, 0.16F, 0.20F};
	/** E～S 的能量护盾承担比例。 */
	private static final float[] SHIELD_RATIO = {0.15F, 0.17F, 0.19F, 0.21F, 0.23F, 0.25F};
	/** 1 点伤害要花多少能量来抵。 */
	private static final float ENERGY_PER_DAMAGE = 2.0F;

	public static final GameRules.Key<GameRules.BooleanValue> RULE =
			GameRuleRegistry.register("dushiyinengGradeDefense", GameRules.Category.MISC,
					GameRuleFactory.createBooleanRule(true));

	/** 破防：空间斩这类伤害无视评定减伤与能量护盾。 */
	public static final TagKey<DamageType> PIERCE_TAG = TagKey.create(Registries.DAMAGE_TYPE,
			ResourceLocation.fromNamespaceAndPath(Dushiyineng.MOD_ID, "pierces_grade_defense"));

	/** 自测/面板用：该评定档的固定减伤比例。 */
	public static float mitigation(int grade) {
		return MITIGATION[Math.max(0, Math.min(5, grade))];
	}

	/** 自测/面板用：该评定档的能量护盾承担比例。 */
	public static float shieldRatio(int grade) {
		return SHIELD_RATIO[Math.max(0, Math.min(5, grade))];
	}

	/** 自测/面板用：每吸收 1 点伤害要花多少能量。 */
	public static float energyPerDamage() {
		return ENERGY_PER_DAMAGE;
	}

	private GradeDefense() {
	}

	public static void init() {
		// 类加载即注册 gamerule。
	}

	/**
	 * 在 [{@code hurt}] 的入口改伤害。只处理服务端玩家；没有觉醒、规则关闭、即死/破防伤害原样返回。
	 */
	public static float modify(ServerPlayer player, DamageSource source, float amount) {
		if (amount <= 0.0F) {
			return amount;
		}
		if (!(player.level() instanceof ServerLevel level)) {
			return amount;
		}
		if (!level.getGameRules().getBoolean(RULE)) {
			return amount;
		}
		if (source.is(DamageTypeTags.BYPASSES_INVULNERABILITY) || source.is(PIERCE_TAG)) {
			return amount;
		}
		if (player.isInvulnerableTo(source)) {
			return amount;
		}
		// 装备减伤在评定减伤之前：它属于“衣服挡下来的”，不跟个人评定抢同一层预算。
		amount *= 1.0F - GearService.damageReduction(player);
		if (amount <= 0.0F) {
			return 0.0F;
		}
		AbilityState ability = player.getAttachedOrCreate(DshAttachments.ABILITY);
		if (!ability.isAwakened()) {
			return amount;
		}
		int grade = Math.max(0, Math.min(5, ability.grade()));

		float mitigated = amount * (1.0F - MITIGATION[grade]);
		if (mitigated <= 0.0F) {
			return 0.0F;
			}
		float desiredShield = mitigated * SHIELD_RATIO[grade];
		EnergyPool energy = player.getAttachedOrCreate(DshAttachments.ENERGY);
		float absorb = Math.min(desiredShield, energy.current() / ENERGY_PER_DAMAGE);
		if (absorb > 0.0F && energy.spend(absorb * ENERGY_PER_DAMAGE, level.getGameTime())) {
			mitigated -= absorb;
		}
		mitigated = Math.max(0.0F, mitigated);
		if (mitigated >= player.getHealth() && GearService.tryPrototypeSave(player)) {
			return 0.0F;
		}
		return mitigated;
	}

	/** 自测用：给定评定和伤害，返回最终掉血与护盾耗能。 */
	public static String describe(int grade, float amount) {
		int clamped = Math.max(0, Math.min(5, grade));
		float mitigated = amount * (1.0F - MITIGATION[clamped]);
		float shield = mitigated * SHIELD_RATIO[clamped];
		return "grade=" + clamped + " in=" + amount + " out=" + Math.max(0.0F, mitigated - shield)
				+ " shield=" + shield + " energy=" + (shield * ENERGY_PER_DAMAGE);
	}
}
