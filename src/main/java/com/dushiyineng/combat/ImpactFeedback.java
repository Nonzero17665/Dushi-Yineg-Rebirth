package com.dushiyineng.combat;

import com.dushiyineng.Dushiyineng;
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
	/** 临时排查用：加 -Ddsh.impact.debug=true 才会打日志。 */
	private static final boolean DEBUG = Boolean.getBoolean("dsh.impact.debug");

	private ImpactFeedback() {
	}

	public static void onHit(ServerLevel level, LivingEntity caster, LivingEntity victim, SkillType type) {
		applyKnockback(caster, victim, type);
		spawnParticles(level, victim, type);
		playSound(level, victim, type);
	}

	/**
	 * 朝"施法者 → 目标"的方向推。
	 *
	 * <p><b>注意符号</b>：{@code LivingEntity#knockback} 内部算的是 {@code delta/2 - passed}，
	 * 也就是传进去的向量是<b>被减数</b>。想把人往外推，就得传"目标 → 施法者"的方向。
	 * 传反了会把人往怀里拽 —— 这个坑踩过一次。
	 *
	 * <p>用 {@code knockback} 而不是直接改速度：它会处理击退抗性并给玩家补 {@code hurtMarked}，
	 * 让位移在客户端也生效。
	 */
	private static void applyKnockback(LivingEntity caster, LivingEntity victim, SkillType type) {
		double dx = caster.getX() - victim.getX();
		double dz = caster.getZ() - victim.getZ();
		double length = Math.sqrt(dx * dx + dz * dz);
		if (length < 1.0E-4) {
			dx = 0.0;
			dz = -1.0;
			length = 1.0;
		}

		// 伤害越大推得越远；举盾吃推力减到三成 —— 盾挡得住伤害，也该挡得住位移
		double strength = 0.25 + type.damage() * 0.075;
		if (GuardController.isGuarding(victim)) {
			strength *= 0.3;
		}
		victim.knockback(strength, dx / length, dz / length);
		// 重击以上补一点上挑：落地瞬间被击退不会有竖直分量，看着像"滑出去"而不是"打飞"。
		// 注意别叠加 —— 连段三段连着打会把 y 累到 0.32，人就飘起来了。
		if (type.damage() >= 7.0) {
			var motion = victim.getDeltaMovement();
			if (motion.y < 0.16) {
				victim.setDeltaMovement(motion.x, 0.16, motion.z);
			}
		}
		if (DEBUG) {
			Dushiyineng.LOGGER.info("[impact] 击退 施法者={} 目标={} delta={}", caster.position(), victim.position(),
					victim.getDeltaMovement());
		}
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
