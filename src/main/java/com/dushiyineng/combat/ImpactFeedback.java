package com.dushiyineng.combat;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.LivingEntity;

/**
 * 命中反馈：击退、粒子、声音。
 *
 * <p>为什么击退要自己做：技能伤害类型挂了 {@code no_knockback} —— 那是为了不污染原版 AI 的
 * 仇恨与击退（否则原版击退方向会和技能朝向打架）。所以手感上的"打飞"必须由这里补，
 * 而不是放开原版击退。
 *
 * <p>全部服务端执行：{@code level.sendParticles} / {@code playSound} 原版会自动广播给附近玩家，
 * 不需要新增同步包。
 */
public final class ImpactFeedback {
	private ImpactFeedback() {
	}

	public static void onHit(ServerLevel level, LivingEntity caster, LivingEntity victim, SkillType type) {
		applyKnockback(caster, victim, type);
		spawnParticles(level, victim, type);
		playSound(level, victim, type);
	}

	/**
	 * 朝"施法者 → 目标"的水平方向推。
	 *
	 * <p>用 {@link LivingEntity#knockback} 而不是直接改速度：它会处理击退抗性并给玩家补 {@code hurtMarked}，
	 * 让位移在客户端也生效。
	 */
	private static void applyKnockback(LivingEntity caster, LivingEntity victim, SkillType type) {
		double dx = victim.getX() - caster.getX();
		double dz = victim.getZ() - caster.getZ();
		double length = Math.sqrt(dx * dx + dz * dz);
		if (length < 1.0E-4) {
			dx = 0.0;
			dz = 1.0;
			length = 1.0;
		}

		// 伤害越大推得越远；举盾吃推力减到三成 —— 盾挡得住伤害，也该挡得住位移
		double strength = 0.25 + type.damage() * 0.075;
		if (GuardController.isGuarding(victim)) {
			strength *= 0.3;
		}
		victim.knockback(strength, dx / length, dz / length);
	}

	private static void spawnParticles(ServerLevel level, LivingEntity victim, SkillType type) {
		double x = victim.getX();
		double y = victim.getY() + victim.getBbHeight() * 0.55;
		double z = victim.getZ();

		level.sendParticles(ParticleTypes.CRIT, x, y, z, 6, 0.22, 0.22, 0.22, 0.06);

		// 重击及以上多一道横扫弧，让"打了多重"一眼看得出
		if (type.damage() >= 7.0) {
			level.sendParticles(ParticleTypes.SWEEP_ATTACK, x, y, z, 1, 0.0, 0.0, 0.0, 0.0);
		}
		if (type.damage() >= 10.0) {
			level.sendParticles(ParticleTypes.ENCHANTED_HIT, x, y, z, 10, 0.3, 0.3, 0.3, 0.08);
		}
	}

	private static void playSound(ServerLevel level, LivingEntity victim, SkillType type) {
		var sound = type.damage() >= 7.0 ? SoundEvents.PLAYER_ATTACK_STRONG : SoundEvents.PLAYER_ATTACK_SWEEP;
		level.playSound(null, victim.getX(), victim.getY(), victim.getZ(),
				sound, SoundSource.PLAYERS, 1.0F, 1.0F);
	}
}
