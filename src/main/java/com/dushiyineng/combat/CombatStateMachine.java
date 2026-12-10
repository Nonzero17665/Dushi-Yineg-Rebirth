package com.dushiyineng.combat;

import org.jetbrains.annotations.Nullable;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;

/**
 * 战斗状态机。玩家与生物共用，服务端唯一权威。
 *
 * <p>职责边界很窄：按 tick 推进阶段、在正确的时间点调用 {@link SkillBehavior}。
 * 它不决定"该放哪个技能"（那是决策层），也不碰动画（那是客户端）。
 */
public final class CombatStateMachine {
	private CombatStateMachine() {
	}

	/**
	 * 推进一帧。
	 *
	 * @param target 可为空；无目标技能（自爆、位移、范围）允许空目标
	 */
	public static void tick(
			ServerLevel level,
			LivingEntity caster,
			@Nullable LivingEntity target,
			CombatState state,
			SkillType type,
			SkillBehavior behavior
	) {
		if (state.isIdle()) {
			return;
		}
		int tick = state.tick();
		SkillPhase phase = type.phaseAt(tick);

		if (phase == SkillPhase.IMPACT) {
			behavior.onImpactTick(level, caster, target, tick - type.windup());
		} else if (phase == SkillPhase.RECOVERY && tick == type.windup() + type.impactWindow()) {
			behavior.onEnd(level, caster, false);
		}

		state.advance();

		if (state.tick() >= type.total()) {
			state.stop();
		}
	}

	/**
	 * 当前阶段是否禁止自主移动与转向。
	 *
	 * <p>起手与命中段锁死是打击感的来源；收招段放开移动但不放开新的技能。
	 */
	public static boolean locksMovement(SkillType type, int tick) {
		SkillPhase phase = type.phaseAt(tick);
		return phase == SkillPhase.WINDUP || phase == SkillPhase.IMPACT;
	}

	/** 当前阶段是否允许接续下一段（仅收招末段的取消窗口）。 */
	public static boolean allowsChaining(SkillType type, int tick) {
		return type.inCancelWindow(tick);
	}
}
