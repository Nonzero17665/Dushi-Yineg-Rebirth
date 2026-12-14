package com.dushiyineng.combat;

import com.dushiyineng.Dushiyineng;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

/**
 * 命中反馈：击退、音效、以及"打中那一下的停顿"。
 *
 * <p>为什么击退要自己做：技能伤害类型挂了 {@code no_knockback} —— 那是为了不污染原版 AI 的
 * 仇恨与击退（否则原版击退方向会和技能朝向打架）。所以手感上的"打飞"必须由这里补，
 * 而不是放开原版击退。
 *
 * <p>为什么要把规划和施加拆成两步：命中停顿（{@link HitStop}）需要
 * "先算好这一下该推多远 → 把目标按住 2～4 tick → 再真正推出去"。
 * 规划与施加分开，停顿期间就不用重新算公式，也不会因为目标被按住而算错方向。
 *
 * <p>粒子不在这里：命中瞬间长什么样由客户端的技能特效引擎按事件现画
 * （见 {@link SkillFxBroadcast}），服务端只播声音 —— {@code playSound} 原版会自动广播给附近玩家。
 */
public final class ImpactFeedback {
	/** 临时排查用：加 -Ddsh.impact.debug=true 才会打日志。 */
	private static final boolean DEBUG = Boolean.getBoolean("dsh.impact.debug");

	private ImpactFeedback() {
	}

	/** 这一下"该推多远"。方向已经归一化，竖直上挑也已经算好（含举盾衰减）。 */
	public record Impact(double strength, double dx, double dz, double launch) {
	}

	public static void onHit(ServerLevel level, LivingEntity caster, LivingEntity victim, SkillType type,
			double damage, double knockbackMultiplier, double launchMultiplier) {
		Impact impact = plan(caster, victim, type, knockbackMultiplier, launchMultiplier);
		apply(victim, impact);
		type.fx().sound(level, victim, damage);
	}

	/**
	 * 规划一次击退。方向取"施法者 → 目标"的水平单位向量。
	 *
	 * <p><b>注意符号</b>：{@code LivingEntity#knockback} 内部算的是 {@code delta/2 - passed}，
	 * 也就是传进去的向量是<b>被减数</b>。想把人往外推，就得传"目标 → 施法者"的方向。
	 * 传反了会把人往怀里拽 —— 这个坑踩过一次。
	 *
	 * <p>用 {@code knockback} 而不是直接改速度：它会处理击退抗性并给玩家补 {@code hurtMarked}，
	 * 让位移在客户端也生效。
	 */
	public static Impact plan(LivingEntity caster, LivingEntity victim, SkillType type,
			double knockbackMultiplier, double launchMultiplier) {
		double dx = caster.getX() - victim.getX();
		double dz = caster.getZ() - victim.getZ();
		double length = Math.sqrt(dx * dx + dz * dz);
		if (length < 1.0E-4) {
			dx = 0.0;
			dz = -1.0;
			length = 1.0;
		}

		// 精确强度优先；没写 knockback 的技能沿用"伤害越大推得越远"的旧公式。
		// 蓄力档位同时放大水平推力与竖直上挑。
		// 举盾吃推力减到三成 —— 盾挡得住伤害，也该挡得住位移。
		double strength = (type.knockback() >= 0.0 ? type.knockback() : 0.25 + type.damage() * 0.075)
				* knockbackMultiplier;
		boolean guarding = GuardController.isGuarding(victim);
		if (guarding) {
			strength *= 0.3;
		}
		// 竖直上挑由数据包决定：轻击不浮空，重击才有明显击飞。
		// 用"不低于"而不是累加 —— 连击每一下都会规划一次，累加会把目标顶穿天花板。
		double launch = type.launch() > 0.0 ? type.launch() * launchMultiplier * (guarding ? 0.3 : 1.0) : 0.0;
		return new Impact(strength, dx / length, dz / length, launch);
	}

	/** 把规划好的击退真正施加出去。停顿结束时调的就是这一个。 */
	public static void apply(LivingEntity victim, Impact impact) {
		// 传"目标 → 施法者"的方向（见 plan 的说明），再取反才是往外推
		victim.knockback(impact.strength(), impact.dx(), impact.dz());
		if (impact.launch() > 0.0) {
			var motion = victim.getDeltaMovement();
			if (motion.y < impact.launch()) {
				victim.setDeltaMovement(motion.x, impact.launch(), motion.z);
			}
		}
		if (DEBUG) {
			Dushiyineng.LOGGER.info("[impact] 击退 目标={} delta={}", victim.position(), victim.getDeltaMovement());
		}
	}
}
