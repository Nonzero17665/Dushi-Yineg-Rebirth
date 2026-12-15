package com.dushiyineng.combat;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;

/**
 * 入伤统一入口：在伤害真正要结算之前改数值。
 *
 * <p>挂在 {@code actuallyHurt}，而不是 {@code hurt} 的 HEAD。{@code hurt} 在方法体里才依次检查
 * 死亡、火焰抗性、以及原版无敌帧（{@code invulnerableTime > 10} 且没有 {@code bypasses_cooldown}）；
 * 挂在 HEAD 改 amount 会把「本来会被忽略的伤害」也扣一遍格挡/护盾能量，还会改变基于
 * {@code lastHurt} 的残余伤害算法。{@code actuallyHurt} 只会被真正要结算的伤害调用。
 *
 * <p>{@link net.minecraft.world.entity.player.Player} 覆写了 {@code actuallyHurt} 且不调 super，
 * 所以 Player 与 LivingEntity 两处各挂一次，最终都进这里。
 *
 * <p>这里的覆盖口径是「所有经过 {@code hurt} 结算的伤害」：原版、其他模组、环境伤害都进入；
 * 硬豁免只在 {@link GradeDefense} 内（虚空/即死类、本模组空间斩）。
 */
public final class DamagePolicy {
	private DamagePolicy() {
	}

	/**
	 * 对即将结算的伤害依次应用：闪避无敌 → 格挡 → 评定减伤与能量护盾。
	 *
	 * @param target 受击者
	 * @param source 伤害来源
	 * @param amount 即将进入结算的伤害
	 * @return 减免后的伤害；0 表示本次不造成伤害
	 */
	public static float modifyIncoming(LivingEntity target, DamageSource source, float amount) {
		if (amount <= 0.0F) {
			return amount;
		}
		// 闪避的无敌帧：整段动作里完全不吃伤害
		if (DodgeState.isDodging(target)) {
			return 0.0F;
		}
		float guarded = GuardController.modifyIncoming(target, source, amount);
		if (guarded <= 0.0F) {
			return guarded;
		}
		// 评定减伤 + 能量护盾：放在格挡之后，格挡挡掉的部分不再扣能量
		if (target instanceof ServerPlayer player) {
			return GradeDefense.modify(player, source, guarded);
		}
		return guarded;
	}
}
